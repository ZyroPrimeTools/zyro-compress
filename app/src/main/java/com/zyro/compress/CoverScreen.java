package com.zyro.compress;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.StatFs;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Step 19 Cover screen: current and new cover side by
 * side, square crop with drag/pinch and accessible
 * sliders (same Logic crop maths as the saved JPEG),
 * remove cover with undo, title/artist/album/year/
 * genre/track fields, conversion choice for formats
 * that cannot hold cover/tags, sticky Save bar with
 * visible blocked reason. Same-file reopen retains
 * picture, crop, fields and scroll.
 */
final class CoverScreen {
    private CoverScreen() {}

    static final int ACTION_KEEP = 0;
    static final int ACTION_REPLACE = 1;
    static final int ACTION_REMOVE = 2;

    static final class State {
        String key;
        boolean probing = true;
        CoverTagEngine.ProbeData probe;
        String title = "";
        String artist = "";
        String album = "";
        String year = "";
        String genre = "";
        String track = "";
        String origTitle = "";
        String origArtist = "";
        String origAlbum = "";
        String origYear = "";
        String origGenre = "";
        String origTrack = "";
        int coverAction = ACTION_KEEP;
        Uri imageUri;
        Bitmap imageBitmap;
        int imageOrigW;
        int imageOrigH;
        boolean imageLoading;
        String imageError;
        int zoomPermille = 1000;
        int panX;
        int panY;
        int convertFormat = Logic.EXTRACT_M4A;
        int scrollY;
        transient TextView planView;
        transient TextView blockedView;
        transient TextView summaryView;
        transient TextView saveView;
        transient TextView detailErrorView;
        transient CropView cropView;
    }

    private static State retained;

    static void show(MainActivity a, Store.VideoInfo info) {
        String key = (info.uri == null ? ""
            : info.uri.toString()) + "|" + info.sizeBytes
            + "|" + info.dateModifiedMs;
        State state;
        if (retained != null && key.equals(retained.key)) {
            state = retained;
        } else {
            state = new State();
            state.key = key;
            if (retained != null) {
                state.convertFormat = retained.convertFormat;
            }
            retained = state;
            PresetsScreen.applyDefault(a, "cover",
                preset -> applyPreset(a, state, preset));
            state.probing = true;
            a.thumbExecutor.execute(() -> {
                CoverTagEngine.ProbeData probe =
                    CoverTagEngine.probeSource(a, info);
                a.main.post(() -> {
                    if (retained != state) return;
                    state.probe = probe;
                    state.probing = false;
                    state.title = state.origTitle =
                        probe.tags.title;
                    state.artist = state.origArtist =
                        probe.tags.artist;
                    state.album = state.origAlbum =
                        probe.tags.album;
                    state.year = state.origYear =
                        probe.tags.year;
                    state.genre = state.origGenre =
                        probe.tags.genre;
                    state.track = state.origTrack =
                        probe.tags.track;
                    rebuild(a, info, state);
                });
            });
        }
        build(a, info, state);
    }

    private static void rebuild(MainActivity a,
            Store.VideoInfo info, State state) {
        a.markRefresh();
        build(a, info, state);
    }

    private static TextView sectionLabel(MainActivity a,
            String text) {
        TextView label = Ui.text(a, text, 14.5f,
            a.palette.text, true);
        label.setPadding(0, 0, 0, Ui.dp(a, 8));
        return label;
    }

    private static int format(State state) {
        return state.probe == null
            ? Logic.COVER_FMT_UNKNOWN : state.probe.format;
    }

    private static boolean needsConversion(State state) {
        return state.probe != null
            && Logic.coverNeedsConversion(format(state));
    }

    private static int kbps(Store.VideoInfo info) {
        int cap = Engine.maxAacBitrate() / 1000;
        int source = info.bitrate > 0
            ? info.bitrate / 1000 : 192;
        return Logic.snapAudioKbps(source, cap);
    }

    private static long estimate(Store.VideoInfo info,
            State state) {
        long oldCover = state.probe != null
                && state.probe.tags.cover != null
            ? state.probe.tags.cover.length : 0;
        long newCover = 0;
        if (state.coverAction == ACTION_REPLACE
                && state.imageBitmap != null) {
            int[] rect = Logic.coverCropRect(
                state.imageBitmap.getWidth(),
                state.imageBitmap.getHeight(),
                state.zoomPermille, state.panX, state.panY);
            int side = Logic.coverOutputSide(rect[2]);
            newCover = Math.max(8192L, (long) side * side
                / 4);
        }
        return Logic.coverEstimateBytes(info.sizeBytes,
            oldCover, newCover, needsConversion(state),
            kbps(info), info.durationMs);
    }

    private static boolean dirty(State state) {
        return state.coverAction != ACTION_KEEP
            || !state.title.trim().equals(state.origTitle)
            || !state.artist.trim().equals(state.origArtist)
            || !state.album.trim().equals(state.origAlbum)
            || !state.year.trim().equals(state.origYear)
            || !state.genre.trim().equals(state.origGenre)
            || !state.track.trim().equals(state.origTrack);
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("convertFormat", String.valueOf(state.convertFormat));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.convertFormat = p.getInt("convertFormat", state.convertFormat);
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Cover", a::goBack));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "cover",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, info, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        fileCard(a, col, info, state);
        if (state.probing) {
            col.addView(Ui.text(a, "Reading file...",
                13, a.palette.muted, false));
            col.addView(Ui.spacer(a, 14));
        } else if (state.probe != null
                && state.probe.error != null) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, state.probe.error,
                13.5f, Ui.ERROR, true));
            col.addView(card);
            col.addView(Ui.spacer(a, 14));
        } else {
            if (needsConversion(state)) {
                convertCard(a, col, info, state);
            }
            coverCard(a, col, info, state);
            if (state.coverAction == ACTION_REPLACE
                    && state.imageBitmap != null) {
                cropCard(a, col, info, state);
            }
            detailsCard(a, col, info, state);
            planLine(a, col, info, state);
        }

        page.addView(scroll);
        String reason = blockedReason(a, info, state);
        TextView blocked = Ui.text(a,
            reason == null ? "" : reason, 12.5f,
            Ui.ERROR, true);
        blocked.setPadding(Ui.dp(a, 16), Ui.dp(a, 8),
            Ui.dp(a, 16), 0);
        blocked.setVisibility(
            reason != null && !a.jobRunning
                ? View.VISIBLE : View.GONE);
        state.blockedView = blocked;
        page.addView(blocked);
        if (a.jobError != null && !a.jobRunning) {
            TextView err = Ui.text(a, a.jobError, 13,
                Ui.ERROR, true);
            err.setPadding(Ui.dp(a, 16), Ui.dp(a, 8),
                Ui.dp(a, 16), Ui.dp(a, 8));
            page.addView(err);
        }
        if (a.jobRunning) {
            page.addView(Screens.jobStrip(a,
                () -> rebuild(a, info, state)));
        }
        page.addView(bottomBar(a, info, state, reason));
        a.enterSubScreen("Cover:" + state.key,
            () -> rebuild(a, info, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    // ------------------------------------------------ file

    private static Bitmap currentCoverBitmap(State state) {
        if (state.probe == null
                || state.probe.tags.cover == null) {
            return null;
        }
        byte[] art = state.probe.tags.cover;
        BitmapFactory.Options bounds =
            new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(art, 0, art.length,
            bounds);
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight)
                / (sample * 2) >= 512) {
            sample *= 2;
        }
        BitmapFactory.Options opts =
            new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(art, 0,
            art.length, opts);
    }

    private static void fileCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView thumb = new ImageView(a);
        Bitmap cover = currentCoverBitmap(state);
        thumb.setImageBitmap(cover != null ? cover
            : Artwork.forFile(info.name, "audio",
                Ui.dp(a, 112)));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(Ui.solid(a, a.palette.chip,
            14));
        thumb.setClipToOutline(true);
        thumb.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 56), Ui.dp(a, 56)));
        thumb.setContentDescription("Current cover");
        row.addView(thumb);
        LinearLayout texts = Ui.column(a);
        texts.setPadding(Ui.dp(a, 12), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 15,
            a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        String meta = Logic.coverFormatLabel(format(state))
            + " · " + Logic.formatDuration(info.durationMs)
            + " · " + Logic.formatBytes(info.sizeBytes)
            + (info.bitrate > 0
                ? " · " + (info.bitrate / 1000) + " kbps"
                : "");
        texts.addView(Ui.text(a, meta, 12,
            a.palette.muted, false));
        row.addView(texts);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void convertCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            "This file needs converting first"));
        card.addView(Ui.text(a,
            "Cover and details can be saved in M4A or "
                + "MP3. Converting re-encodes the audio "
                + "once, in the same job. Your cover and "
                + "details below are kept.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        TextView m4a = Ui.chip(a, a.palette,
            "Convert to M4A",
            state.convertFormat == Logic.EXTRACT_M4A,
            v -> {
                state.convertFormat = Logic.EXTRACT_M4A;
                rebuild(a, info, state);
            });
        m4a.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(m4a);
        row.addView(Ui.spacer(a, 8));
        TextView mp3 = Ui.chip(a, a.palette,
            "Convert to MP3",
            state.convertFormat == Logic.EXTRACT_MP3,
            v -> {
                state.convertFormat = Logic.EXTRACT_MP3;
                rebuild(a, info, state);
            });
        mp3.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(mp3);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ cover

    private static void coverCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Cover"));
        LinearLayout row = Ui.row(a);
        LinearLayout left = Ui.column(a);
        left.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(Ui.text(a, "Current", 13.5f,
            a.palette.text, true));
        left.addView(Ui.spacer(a, 6));
        ImageView current = new ImageView(a);
        Bitmap cover = currentCoverBitmap(state);
        current.setImageBitmap(cover != null ? cover
            : Artwork.forFile(info.name, "audio",
                Ui.dp(a, 276)));
        current.setScaleType(
            ImageView.ScaleType.CENTER_CROP);
        current.setBackground(Ui.solid(a, a.palette.chip,
            18));
        current.setClipToOutline(true);
        current.setLayoutParams(
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 138)));
        current.setContentDescription(cover != null
            ? "Current cover" : "No cover in this file");
        left.addView(current);
        left.addView(Ui.spacer(a, 6));
        left.addView(Ui.text(a, cover != null
            ? "Inside this file"
            : "App artwork. This file has no cover.",
            12, a.palette.muted, false));
        row.addView(left);
        row.addView(Ui.spacer(a, 12));

        LinearLayout right = Ui.column(a);
        right.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        right.addView(Ui.text(a, "New", 13.5f,
            a.palette.text, true));
        right.addView(Ui.spacer(a, 6));
        if (state.coverAction == ACTION_REPLACE
                && state.imageBitmap != null) {
            CropView crop = new CropView(a, state);
            state.cropView = crop;
            crop.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 138)));
            crop.setContentDescription(
                "New cover preview. Drag to move, or "
                    + "use the sliders below.");
            right.addView(crop);
        } else {
            ImageView next = new ImageView(a);
            boolean removed =
                state.coverAction == ACTION_REMOVE;
            next.setImageBitmap(!removed && cover != null
                ? cover
                : Artwork.forFile(info.name, "audio",
                    Ui.dp(a, 276)));
            next.setScaleType(
                ImageView.ScaleType.CENTER_CROP);
            next.setBackground(Ui.solid(a,
                a.palette.chip, 18));
            next.setClipToOutline(true);
            next.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 138)));
            next.setContentDescription(removed
                ? "No cover will be saved"
                : "New cover, same as current");
            right.addView(next);
        }
        right.addView(Ui.spacer(a, 6));
        String caption;
        if (state.imageLoading) {
            caption = "Reading picture...";
        } else if (state.imageError != null) {
            caption = state.imageError;
        } else if (state.coverAction == ACTION_REPLACE) {
            caption = "Saved as a square picture, up to "
                + "1024 × 1024.";
        } else if (state.coverAction == ACTION_REMOVE) {
            caption = "No cover will be saved.";
        } else {
            caption = "Same as current";
        }
        right.addView(Ui.text(a, caption, 12,
            state.imageError != null
                ? Ui.ERROR : a.palette.muted, false));
        row.addView(right);
        card.addView(row);
        card.addView(Ui.spacer(a, 12));

        LinearLayout actions = Ui.row(a);
        TextView choose = Ui.tonalButton(a, a.palette,
            state.coverAction == ACTION_REPLACE
                ? "Change picture" : "Choose picture",
            v -> pickPicture(a, info, state));
        choose.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        actions.addView(choose);
        boolean hasCover = cover != null
            || state.coverAction == ACTION_REPLACE;
        if (state.coverAction == ACTION_REMOVE) {
            actions.addView(Ui.spacer(a, 8));
            TextView undo = Ui.tonalButton(a, a.palette,
                "Undo remove", v -> {
                    state.coverAction = state.imageBitmap
                            != null
                        ? ACTION_REPLACE : ACTION_KEEP;
                    rebuild(a, info, state);
                });
            undo.setLayoutParams(
                new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            actions.addView(undo);
        } else if (hasCover) {
            actions.addView(Ui.spacer(a, 8));
            TextView remove = Ui.tonalButton(a, a.palette,
                "Remove cover", v -> {
                    state.coverAction = ACTION_REMOVE;
                    rebuild(a, info, state);
                });
            remove.setLayoutParams(
                new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            actions.addView(remove);
        }
        card.addView(actions);
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, needsConversion(state)
            ? "Converting re-encodes the audio once. "
                + "Cover and details are then saved "
                + "inside the new file."
            : "Audio is not re-encoded. Only the cover "
                + "and details change, and the saved "
                + "file is read back to prove it.",
            12.5f, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void pickPicture(MainActivity a,
            Store.VideoInfo info, State state) {
        a.pickImage(uri -> {
            if (uri == null) return;
            state.imageLoading = true;
            state.imageError = null;
            rebuild(a, info, state);
            a.thumbExecutor.execute(() -> {
                Bitmap bitmap = null;
                int origW = 0;
                int origH = 0;
                String error = null;
                try {
                    BitmapFactory.Options bounds =
                        new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    try (InputStream in = a
                            .getContentResolver()
                            .openInputStream(uri)) {
                        if (in == null) {
                            throw new Exception("open");
                        }
                        BitmapFactory.decodeStream(in, null,
                            bounds);
                    }
                    origW = bounds.outWidth;
                    origH = bounds.outHeight;
                    if (origW <= 0 || origH <= 0) {
                        throw new Exception("decode");
                    }
                    int sample = 1;
                    while (Math.max(origW, origH)
                            / (sample * 2) >= 1024) {
                        sample *= 2;
                    }
                    BitmapFactory.Options opts =
                        new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    try (InputStream in = a
                            .getContentResolver()
                            .openInputStream(uri)) {
                        bitmap = BitmapFactory.decodeStream(
                            in, null, opts);
                    }
                    if (bitmap == null) {
                        throw new Exception("decode");
                    }
                    bitmap = applyExifRotation(a, uri,
                        bitmap);
                } catch (Exception e) {
                    error = "That picture could not be "
                        + "read. Pick another one.";
                }
                Bitmap shown = bitmap;
                int w = origW;
                int h = origH;
                String finalError = error;
                a.main.post(() -> {
                    if (retained != state) return;
                    state.imageLoading = false;
                    if (finalError != null) {
                        state.imageError = finalError;
                    } else {
                        state.imageUri = uri;
                        state.imageBitmap = shown;
                        state.imageOrigW = w;
                        state.imageOrigH = h;
                        state.coverAction = ACTION_REPLACE;
                        state.zoomPermille = 1000;
                        state.panX = 0;
                        state.panY = 0;
                        state.imageError = null;
                    }
                    rebuild(a, info, state);
                });
            });
        });
    }

    private static Bitmap applyExifRotation(MainActivity a,
            Uri uri, Bitmap bitmap) {
        try (InputStream in = a.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) return bitmap;
            ExifInterface exif = new ExifInterface(in);
            int orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                    matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                    matrix.postScale(1, -1); break;
                default:
                    return bitmap;
            }
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0,
                0, bitmap.getWidth(), bitmap.getHeight(),
                matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (Exception e) {
            return bitmap;
        }
    }

    /** Exact crop preview: same Logic rect as export. */
    static final class CropView extends View {
        private final State state;
        private final Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint grid = new Paint();
        private float lastX;
        private float lastY;
        private final ScaleGestureDetector scaler;

        CropView(MainActivity a, State state) {
            super(a);
            this.state = state;
            grid.setColor(0x59FFFFFF);
            grid.setStrokeWidth(Ui.dp(a, 1));
            scaler = new ScaleGestureDetector(a,
                new ScaleGestureDetector
                    .SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(
                            ScaleGestureDetector d) {
                        state.zoomPermille =
                            Logic.clampCoverZoom(Math.round(
                                state.zoomPermille
                                    * d.getScaleFactor()));
                        if (state.zoomPermille > 3000) {
                            state.zoomPermille = 3000;
                        }
                        invalidate();
                        return true;
                    }
                });
            setBackground(Ui.solid(a, a.palette.chip, 18));
            setClipToOutline(true);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Bitmap bitmap = state.imageBitmap;
            if (bitmap == null) return;
            canvas.drawColor(Color.WHITE);
            int[] rect = Logic.coverCropRect(
                bitmap.getWidth(), bitmap.getHeight(),
                state.zoomPermille, state.panX, state.panY);
            Rect src = new Rect(rect[0], rect[1],
                rect[0] + rect[2], rect[1] + rect[2]);
            RectF dst = new RectF(0, 0, getWidth(),
                getHeight());
            canvas.drawBitmap(bitmap, src, dst, paint);
            for (int i = 1; i <= 2; i++) {
                float x = getWidth() * i / 3f;
                float y = getHeight() * i / 3f;
                canvas.drawLine(x, 0, x, getHeight(), grid);
                canvas.drawLine(0, y, getWidth(), y, grid);
            }
        }

        @Override public boolean onTouchEvent(
                MotionEvent event) {
            scaler.onTouchEvent(event);
            Bitmap bitmap = state.imageBitmap;
            if (bitmap == null) return true;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    getParent().requestDisallowInterceptTouchEvent(
                        true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (event.getPointerCount() == 1
                            && getWidth() > 0) {
                        int[] rect = Logic.coverCropRect(
                            bitmap.getWidth(),
                            bitmap.getHeight(),
                            state.zoomPermille, state.panX,
                            state.panY);
                        int slackX = bitmap.getWidth()
                            - rect[2];
                        int slackY = bitmap.getHeight()
                            - rect[2];
                        float dx = event.getX() - lastX;
                        float dy = event.getY() - lastY;
                        if (slackX > 0) {
                            state.panX = clampPan(state.panX
                                - Math.round(dx / getWidth()
                                    * rect[2] * 2000f
                                    / slackX));
                        }
                        if (slackY > 0) {
                            state.panY = clampPan(state.panY
                                - Math.round(dy / getHeight()
                                    * rect[2] * 2000f
                                    / slackY));
                        }
                        lastX = event.getX();
                        lastY = event.getY();
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(
                        false);
                    performClick();
                    return true;
                default:
                    return true;
            }
        }

        @Override public boolean performClick() {
            return super.performClick();
        }
    }

    private static int clampPan(int pan) {
        return Math.max(-1000, Math.min(1000, pan));
    }

    // ------------------------------------------------ crop

    private static void cropCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Crop"));
        Bitmap bitmap = state.imageBitmap;
        int[] rect = Logic.coverCropRect(bitmap.getWidth(),
            bitmap.getHeight(), state.zoomPermille,
            state.panX, state.panY);
        int side = Logic.coverOutputSide(rect[2]);
        card.addView(Ui.text(a,
            "Picture " + state.imageOrigW + " × "
                + state.imageOrigH + " · Saved cover "
                + side + " × " + side + " JPEG."
                + (side < 500
                    ? " This picture is small and may "
                        + "look soft in music apps."
                    : ""),
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 8));
        sliderRow(a, card, info, state, "Zoom",
            state.zoomPermille / 10 + "%",
            100f, state.zoomPermille / 10f, 300f,
            v -> {
                state.zoomPermille = Math.round(v) * 10;
                rebuild(a, info, state);
            },
            v -> {
                state.zoomPermille = Math.round(v) * 10;
                if (state.cropView != null) {
                    state.cropView.invalidate();
                }
            },
            () -> {
                state.zoomPermille = Math.max(1000,
                    state.zoomPermille - 50);
                rebuild(a, info, state);
            },
            () -> {
                state.zoomPermille = Math.min(3000,
                    state.zoomPermille + 50);
                rebuild(a, info, state);
            });
        boolean canMoveX = bitmap.getWidth() > rect[2];
        boolean canMoveY = bitmap.getHeight() > rect[2];
        sliderRow(a, card, info, state, "Move left–right",
            String.valueOf(state.panX / 10),
            -100f, state.panX / 10f, 100f,
            v -> {
                state.panX = Math.round(v) * 10;
                rebuild(a, info, state);
            },
            v -> {
                state.panX = Math.round(v) * 10;
                if (state.cropView != null) {
                    state.cropView.invalidate();
                }
            },
            () -> {
                state.panX = clampPan(state.panX - 100);
                rebuild(a, info, state);
            },
            () -> {
                state.panX = clampPan(state.panX + 100);
                rebuild(a, info, state);
            });
        sliderRow(a, card, info, state, "Move up–down",
            String.valueOf(state.panY / 10),
            -100f, state.panY / 10f, 100f,
            v -> {
                state.panY = Math.round(v) * 10;
                rebuild(a, info, state);
            },
            v -> {
                state.panY = Math.round(v) * 10;
                if (state.cropView != null) {
                    state.cropView.invalidate();
                }
            },
            () -> {
                state.panY = clampPan(state.panY - 100);
                rebuild(a, info, state);
            },
            () -> {
                state.panY = clampPan(state.panY + 100);
                rebuild(a, info, state);
            });
        if (!canMoveX && !canMoveY) {
            card.addView(Ui.text(a,
                "Zoom in to move the picture.",
                12, a.palette.muted, false));
            card.addView(Ui.spacer(a, 6));
        }
        LinearLayout resetRow = Ui.row(a);
        resetRow.setGravity(Gravity.END);
        TextView reset = Ui.tonalButton(a, a.palette,
            "Reset crop", v -> {
                state.zoomPermille = 1000;
                state.panX = 0;
                state.panY = 0;
                rebuild(a, info, state);
            });
        reset.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        resetRow.addView(reset);
        card.addView(resetRow);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private interface ValueSink {
        void accept(float value);
    }

    private static void sliderRow(MainActivity a,
            LinearLayout card, Store.VideoInfo info,
            State state, String label, String value,
            float min, float current, float max,
            ValueSink done, ValueSink live,
            Runnable minus, Runnable plus) {
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(a, label, 13.5f,
            a.palette.text, true);
        name.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(name);
        head.addView(Ui.text(a, value, 13.5f,
            a.palette.muted, false));
        card.addView(head);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minusBtn = Ui.tonalButton(a, a.palette,
            "−", v -> minus.run());
        minusBtn.setContentDescription(label + " less");
        minusBtn.setLayoutParams(
            new LinearLayout.LayoutParams(Ui.dp(a, 52),
                Ui.dp(a, Ui.TOUCH_MIN)));
        row.addView(minusBtn);
        android.widget.SeekBar bar = Screens.sliderRange(
            a, min, current, max, Ui.ACCENT,
            done::accept, live::accept);
        bar.setContentDescription(label);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP), 1f));
        row.addView(bar);
        TextView plusBtn = Ui.tonalButton(a, a.palette,
            "+", v -> plus.run());
        plusBtn.setContentDescription(label + " more");
        plusBtn.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 52), Ui.dp(a, Ui.TOUCH_MIN)));
        row.addView(plusBtn);
        card.addView(row);
    }

    // ------------------------------------------------ details

    private interface TextSink {
        void accept(String text);
    }

    private static TextWatcher watcher(TextSink sink) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int st, int c, int after) {}
            @Override public void onTextChanged(
                    CharSequence s, int st, int b, int c) {
                sink.accept(s.toString());
            }
            @Override public void afterTextChanged(
                    Editable s) {}
        };
    }

    private static EditText field(MainActivity a,
            LinearLayout card, String label, String value,
            String hint, boolean numeric, TextSink sink) {
        card.addView(Ui.sectionLabel(a, a.palette, label));
        EditText input = Screens.smallInput(a, value, hint);
        input.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        if (numeric) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
        }
        input.addTextChangedListener(watcher(sink));
        card.addView(input);
        card.addView(Ui.spacer(a, 10));
        return input;
    }

    private static void detailsCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Details"));
        boolean noTags = state.origTitle.isEmpty()
            && state.origArtist.isEmpty()
            && state.origAlbum.isEmpty()
            && (state.probe == null
                || state.probe.tags.cover == null);
        card.addView(Ui.text(a, noTags
            ? "This file has no details yet. Add them "
                + "below. Empty a field to remove that "
                + "detail from the saved file."
            : "Empty a field to remove that detail "
                + "from the saved file.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        field(a, card, "Title", state.title, "Title",
            false, text -> {
                state.title = text;
                refreshPlan(a, info, state);
            });
        field(a, card, "Artist", state.artist,
            "Artist (optional)", false, text -> {
                state.artist = text;
                refreshPlan(a, info, state);
            });
        field(a, card, "Album", state.album,
            "Album (optional)", false, text -> {
                state.album = text;
                refreshPlan(a, info, state);
            });
        LinearLayout row = Ui.row(a);
        LinearLayout yearCol = Ui.column(a);
        yearCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        field(a, yearCol, "Year", state.year, "2024",
            true, text -> {
                state.year = text;
                refreshPlan(a, info, state);
            });
        row.addView(yearCol);
        row.addView(Ui.spacer(a, 12));
        LinearLayout trackCol = Ui.column(a);
        trackCol.setLayoutParams(
            new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        field(a, trackCol, "Track", state.track, "3/12",
            false, text -> {
                state.track = text;
                refreshPlan(a, info, state);
            });
        row.addView(trackCol);
        card.addView(row);
        field(a, card, "Genre", state.genre,
            "Genre (optional)", false, text -> {
                state.genre = text;
                refreshPlan(a, info, state);
            });
        String yearError = Logic.coverYearError(state.year);
        String trackError = Logic.coverTrackError(
            state.track);
        String error = yearError != null
            ? yearError : trackError;
        TextView errorView = Ui.text(a,
            error == null ? "" : error, 12, Ui.ERROR,
            true);
        errorView.setVisibility(error == null
            ? View.GONE : View.VISIBLE);
        state.detailErrorView = errorView;
        card.addView(errorView);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String planSummary(Store.VideoInfo info,
            State state) {
        String cover = state.coverAction == ACTION_REPLACE
            ? "New cover"
            : state.coverAction == ACTION_REMOVE
                ? "Cover removed" : "Cover kept";
        int changed = 0;
        if (!state.title.trim().equals(state.origTitle)) {
            changed++;
        }
        if (!state.artist.trim().equals(state.origArtist)) {
            changed++;
        }
        if (!state.album.trim().equals(state.origAlbum)) {
            changed++;
        }
        if (!state.year.trim().equals(state.origYear)) {
            changed++;
        }
        if (!state.genre.trim().equals(state.origGenre)) {
            changed++;
        }
        if (!state.track.trim().equals(state.origTrack)) {
            changed++;
        }
        String ext = Logic.coverExtension(format(state),
            needsConversion(state)
                ? state.convertFormat : -1);
        return cover + " · " + changed
            + " detail(s) changed · Saved as "
            + ext.toUpperCase(java.util.Locale.US)
            + " in Music/ZyroCompress. Original is "
            + "never overwritten.";
    }

    /** Live refresh while typing: plan, inline error,
     *  blocked line and sticky bar update in place.
     *  No rebuild, so the field keeps focus/cursor. */
    private static void refreshPlan(MainActivity a,
            Store.VideoInfo info, State state) {
        if (state.planView != null) {
            state.planView.setText(
                planSummary(info, state));
        }
        String yearError = Logic.coverYearError(state.year);
        String trackError = Logic.coverTrackError(
            state.track);
        String error = yearError != null
            ? yearError : trackError;
        if (state.detailErrorView != null) {
            state.detailErrorView.setText(
                error == null ? "" : error);
            state.detailErrorView.setVisibility(
                error == null ? View.GONE : View.VISIBLE);
        }
        String reason = blockedReason(a, info, state);
        if (state.blockedView != null) {
            state.blockedView.setText(
                reason == null ? "" : reason);
            state.blockedView.setVisibility(
                reason != null && !a.jobRunning
                    ? View.VISIBLE : View.GONE);
        }
        if (state.summaryView != null) {
            state.summaryView.setText(
                summaryText(info, state));
        }
        if (state.saveView != null) {
            String label = saveLabel(a, state);
            state.saveView.setText(label);
            state.saveView.setBackground(Ui.solid(a,
                reason == null ? Ui.ACCENT_DEEP
                    : a.palette.muted, 999));
            state.saveView.setContentDescription(
                reason == null ? label : reason);
        }
    }

    private static String saveLabel(MainActivity a,
            State state) {
        return a.jobRunning ? "Queue: Save cover"
            : needsConversion(state)
                ? "Convert and save" : "Save cover";
    }

    private static String summaryText(
            Store.VideoInfo info, State state) {
        long est = estimate(info, state);
        return (state.coverAction == ACTION_REPLACE
            ? "New cover"
            : state.coverAction == ACTION_REMOVE
                ? "No cover" : "Details")
            + (est > 0 ? " · About "
                + Logic.formatBytes(est) : "");
    }

    private static void planLine(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        TextView plan = Ui.text(a,
            planSummary(info, state), 12.5f,
            a.palette.muted, false);
        state.planView = plan;
        col.addView(plan);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ save

    private static String blockedReason(MainActivity a,
            Store.VideoInfo info, State state) {
        if (state.probing) return "Reading file...";
        if (state.probe != null
                && state.probe.error != null) {
            return state.probe.error;
        }
        if (state.imageLoading) {
            return "Reading picture...";
        }
        if (state.coverAction == ACTION_REPLACE
                && state.imageBitmap == null) {
            return "Choose a picture first.";
        }
        String yearError = Logic.coverYearError(state.year);
        if (yearError != null) return yearError;
        String trackError = Logic.coverTrackError(
            state.track);
        if (trackError != null) return trackError;
        if (!dirty(state)) {
            return "Change the cover or a detail first.";
        }
        long est = estimate(info, state);
        if (est > 0) {
            try {
                long free = new StatFs(
                    a.getCacheDir().getAbsolutePath())
                    .getAvailableBytes();
                if (!Logic.hasFreeSpace(free, est)) {
                    return "Not enough free space. Free "
                        + "up about "
                        + Logic.formatBytes(est * 3)
                        + " and try again.";
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static View bottomBar(MainActivity a,
            Store.VideoInfo info, State state,
            String reason) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a,
            a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        TextView summary = Ui.text(a,
            summaryText(info, state),
            13, a.palette.muted, false);
        state.summaryView = summary;
        summary.setMaxLines(2);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        String label = saveLabel(a, state);
        TextView save = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setMinHeight(Ui.dp(a, 52));
        save.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        save.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP
                : a.palette.muted, 999));
        Ui.ripple(save, a.palette, 999);
        save.setContentDescription(
            reason == null ? label : reason);
        state.saveView = save;
        save.setOnClickListener(v -> {
            // Revalidate at tap time; never trust the
            // reason captured when the bar was built.
            String now = blockedReason(a, info, state);
            if (now != null) {
                refreshPlan(a, info, state);
                a.toast(now);
                return;
            }
            a.hapticTick(v);
            startSave(a, info, state);
        });
        bar.addView(save);
        return bar;
    }

    private static File stageCoverJpeg(MainActivity a,
            State state) throws Exception {
        Bitmap bitmap = state.imageBitmap;
        int[] rect = Logic.coverCropRect(bitmap.getWidth(),
            bitmap.getHeight(), state.zoomPermille,
            state.panX, state.panY);
        Bitmap cropped = Bitmap.createBitmap(bitmap,
            rect[0], rect[1], rect[2], rect[2]);
        int side = Logic.coverOutputSide(rect[2]);
        Bitmap scaled = side == rect[2] ? cropped
            : Bitmap.createScaledBitmap(cropped, side,
                side, true);
        Bitmap flat = Bitmap.createBitmap(side, side,
            Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(flat);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(scaled, null,
            new RectF(0, 0, side, side),
            new Paint(Paint.FILTER_BITMAP_FLAG));
        File dir = new File(a.getFilesDir(), "cover_stage");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File out = new File(dir, "cover_"
            + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream fos =
                new FileOutputStream(out)) {
            if (!flat.compress(Bitmap.CompressFormat.JPEG,
                    90, fos)) {
                throw new Exception(
                    "Cover picture could not be prepared.");
            }
        } finally {
            flat.recycle();
            if (scaled != cropped) scaled.recycle();
            cropped.recycle();
        }
        return out;
    }

    private static void startSave(MainActivity a,
            Store.VideoInfo info, State state) {
        String coverPath = null;
        if (state.coverAction == ACTION_REPLACE) {
            try {
                coverPath = stageCoverJpeg(a, state)
                    .getAbsolutePath();
            } catch (Exception e) {
                a.toast("Cover picture could not be "
                    + "prepared. Choose it again.");
                return;
            }
        }
        CoverTagEngine.Request req =
            new CoverTagEngine.Request(info, format(state),
                needsConversion(state)
                    ? state.convertFormat : -1,
                coverPath,
                state.coverAction == ACTION_REMOVE,
                state.title, state.artist, state.album,
                state.year, state.genre, state.track,
                kbps(info), null);
        Engine.JobSpec spec = CoverTagEngine.specFor(req);
        String editKey = state.coverAction + "|"
            + state.title + "|" + state.artist + "|"
            + state.album + "|" + state.year + "|"
            + state.genre + "|" + state.track + "|"
            + state.convertFormat;
        if (coverPath != null) {
            try {
                byte[] staged = java.nio.file.Files
                    .readAllBytes(new File(coverPath)
                        .toPath());
                editKey += "|" + staged.length + "|"
                    + java.util.Arrays.hashCode(staged);
            } catch (Exception ignored) {
                editKey += "|" + coverPath;
            }
        }
        String outName = Logic.coverOutputName(info.name,
            format(state), needsConversion(state)
                ? state.convertFormat : -1, editKey);
        a.executeJob(spec, info, "Cover", outName,
            null, true, new MainActivity.JobCallback() {
                @Override public void onDone(
                        MainActivity.ResultData data) {
                    Screens.result(a, data);
                }
                @Override public void onError(String msg) {
                    rebuild(a, info, state);
                }
            });
        rebuild(a, info, state);
    }
}
