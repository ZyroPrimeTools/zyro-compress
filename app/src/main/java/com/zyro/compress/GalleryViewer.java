package com.zyro.compress;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.media.ExifInterface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.view.SurfaceView;
import android.widget.ProgressBar;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Samsung Gallery-grade full-screen image + video viewer
 * (v1.14.6, owner screenshots): pure black stage, media centred,
 * circular back button, one round menu button top-right,
 * filmstrip of neighbours at the bottom, tap toggles the
 * chrome with a soft fade, swipe moves between items, images
 * pinch / double-tap zoom and pan. Step 29: video runs on
 * its own VideoPlayerEngine (Media3 ExoPlayer) with a centre
 * time pill, seek thumbnail preview, frame-step, speed,
 * mute, rotate + rotation lock, fit/fill/zoom, brightness
 * and volume gestures, hold for 2x, audio/subtitle tracks,
 * an Info panel with Make smaller, Cut/GIF from here with
 * the real position, and resume position. Playback starts
 * only when the user opens or swipes to a video; background,
 * call and headphone-unplug pause it and it never resumes
 * by itself. Every button is real: Share, Open, Delete (host
 * confirms), Details, and this kind's tools with full names
 * in the top menu only (v1.14.34: the duplicate bottom tool
 * strip with cut-off labels is gone; v1.14.35: the duplicate
 * bottom Share/Open/Delete bar and the top info button are
 * gone too, everything lives once, in the menu). No fake
 * edit or AI buttons. Audio keeps its own player elsewhere.
 */
public final class GalleryViewer {
    private GalleryViewer() {}

    // v1.14.26: the open viewer, so MainActivity.onPause can rest
    // its stage animator before backgrounding. A frozen half-slide
    // resumed over the settled media on reopen as a double image.
    private static Viewer attached;

    static void resetAttachedMotion() {
        if (attached != null && attached.stage != null) {
            Ui.resetView(attached.stage);
        }
    }

    // v1.14.27: background pause for the open viewer. The
    // viewer autoplays on prepared; without this, leaving the
    // app kept the video's music playing and the returning
    // surface restarted it by itself on reopen.
    static void pauseAttached() {
        if (attached != null) attached.pauseForBackground();
    }

    /** v1.14.38: only one full-screen window at a time. The
     *  audio player calls this before opening so the viewer
     *  filmstrip/name can never ghost over the player. */
    static void closeAttached() {
        Viewer v = attached;
        attached = null;
        if (v != null && v.dialog != null) {
            try { v.dialog.dismiss(); } catch (Exception ignored) {}
        }
    }

    public static final class Entry {
        public Uri uri;
        public String name;
        public String meta;
        public boolean video;
        /** "video" or "image"; tools are per kind. */
        public String kind;
        public long durationMs;
        public Object ref;
        public Entry(Uri uri, String name, String meta,
                     boolean video, long durationMs, Object ref) {
            this.uri = uri;
            this.name = name == null ? "" : name;
            this.meta = meta == null ? "" : meta;
            this.video = video;
            this.kind = video ? "video" : "image";
            this.durationMs = durationMs;
            this.ref = ref;
        }
    }

    /** One real tool for the top menu. Only tools of the
     *  media kind being viewed, full label, never cut off. */
    public static final class ToolItem {
        public final String icon;
        public final String label;
        /** Return true to close the viewer after the action. */
        public final java.util.function.BooleanSupplier action;
        public ToolItem(String icon, String label,
                        java.util.function.BooleanSupplier action) {
            this.icon = icon;
            this.label = label;
            this.action = action;
        }
    }

    public interface Host {
        /** Background thread. Small neighbour thumbnail. */
        Bitmap loadThumb(Entry entry);
        /** Background thread. Large image for the stage. */
        Bitmap loadFull(Entry entry);
        void share(Entry entry);
        void open(Entry entry);
        /** Label for the tool action, or null to hide it. */
        String toolLabel(Entry entry);
        /** Return true to close the viewer after the action. */
        boolean useTool(Entry entry);
        boolean showDelete(Entry entry);
        /** Host confirms; call onDeleted only after real delete. */
        void delete(Entry entry, Runnable onDeleted);
        /** Tools of this entry's kind, in menu order. */
        default java.util.List<ToolItem> tools(Entry entry) {
            return java.util.Collections.emptyList();
        }
        /** Step 29: tools with the real playback position, so
         *  Video Cutter and GIF open at the moment on screen.
         *  Default keeps the old file-only behaviour. */
        default java.util.List<ToolItem> tools(Entry entry,
                                               long positionMs) {
            return tools(entry);
        }
        /** Step 29: Cut from here / GIF from here rows. */
        default java.util.List<ToolItem> positionTools(
                Entry entry, long positionMs) {
            return java.util.Collections.emptyList();
        }
        /** Step 29 Info panel Make smaller shortcut. */
        default boolean supportsMakeSmaller() { return false; }
        default boolean makeSmaller(Entry entry,
                                    long positionMs) {
            return false;
        }
    }

    public static void show(MainActivity a, List<Entry> entries,
                            int index, Host host, Runnable onClose) {
        if (a == null || entries == null || entries.isEmpty()
                || host == null) return;
        // v1.14.38: never stack full-screen windows.
        AudioPlayer.closeAttached();
        closeAttached();
        new Viewer(a, new ArrayList<>(entries),
            Math.max(0, Math.min(index, entries.size() - 1)),
            host, onClose).open();
    }

    /**
     * v1.14.7 original quality: decode the REAL file at full
     * resolution, never a thumbnail. The old loadFull used
     * ContentResolver.loadThumbnail(1440dp), which is a
     * downsampled preview: soft on the stage and blurry on
     * pinch zoom. Now the original stream is decoded whole;
     * Logic.originalSampleSize only steps in for a truly huge
     * image (over 8192px / ~20MP) so the viewer cannot OOM.
     * EXIF orientation is applied so camera photos are upright.
     * Background thread only. Returns null on failure so the
     * caller can fall back to a thumbnail.
     */
    public static Bitmap decodeOriginal(Context context, Uri uri) {
        if (context == null || uri == null) return null;
        try {
            int[] bounds = imageBounds(context, uri);
            int sample = bounds == null ? 1
                : Logic.originalSampleSize(bounds[0], bounds[1]);
            if (Build.VERSION.SDK_INT >= 28) {
                try {
                    ImageDecoder.Source source = ImageDecoder
                        .createSource(context.getContentResolver(),
                            uri);
                    Bitmap bmp = ImageDecoder.decodeBitmap(source,
                        (decoder, info, src) -> {
                            decoder.setTargetSampleSize(sample);
                            decoder.setAllocator(
                                ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                    if (bmp != null) return bmp;
                } catch (Exception ignored) {}
            }
            BitmapFactory.Options options =
                new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                bmp = BitmapFactory.decodeStream(in, null, options);
            }
            if (bmp == null) {
                // Last real chance: sampled direct decode, so a
                // stage image shows even when full decode is
                // refused (v1.14.9 black viewer).
                return Store.decodeSampled(context, uri, 2048);
            }
            return applyExifOrientation(context, uri, bmp);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private static int[] imageBounds(Context context, Uri uri) {
        try {
            BitmapFactory.Options options =
                new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, options);
            }
            if (options.outWidth > 0 && options.outHeight > 0) {
                return new int[]{options.outWidth,
                    options.outHeight};
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static Bitmap applyExifOrientation(Context context,
                                               Uri uri, Bitmap bmp) {
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) return bmp;
            int orientation = new ExifInterface(in).getAttributeInt(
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
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    matrix.postRotate(90);
                    matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    matrix.postRotate(270);
                    matrix.postScale(-1, 1); break;
                default:
                    return bmp;
            }
            Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0,
                bmp.getWidth(), bmp.getHeight(), matrix, true);
            if (rotated != bmp) bmp.recycle();
            return rotated;
        } catch (Exception | OutOfMemoryError e) {
            return bmp;
        }
    }

    private static final int CHROME_BG = 0xFF23262E;
    private static final int CHROME_TEXT = 0xFFFFFFFF;
    private static final int CHROME_MUTED = 0xFFC8CEDE;

    private static final class Viewer {
        private final MainActivity a;
        private final List<Entry> entries;
        private final Host host;
        private final Runnable onClose;
        private final Handler main = new Handler(Looper.getMainLooper());
        private int index;
        private Dialog dialog;
        private FrameLayout stage;
        private LinearLayout topBar;
        private LinearLayout bottomCol;
        private TextView nameText;
        private TextView metaText;
        private HorizontalScrollView stripScroll;
        private LinearLayout stripRow;
        private final List<FrameLayout> stripCells = new ArrayList<>();
        // v1.14.31 audit: filmstrip is a WINDOW around the
        // current entry (current +/- 30), never one view per
        // library item. stripStart = entries index of the
        // first built cell; thumbs load only near current.
        private static final int STRIP_WINDOW = 30;
        private static final int STRIP_THUMB_NEAR = 10;
        private int stripStart = 0;
        private final List<ImageView> stripThumbs =
            new ArrayList<>();
        private final java.util.Set<String> stripThumbAsked =
            new java.util.HashSet<>();
        private FrameLayout centreBtn;
        private Ui.IconView centreIcon;
        private TextView scrubPill;
        private TextView speedBtn;
        private float speed = 1f;
        private final Runnable hideChromeLater =
            () -> hideChromeTick();
        private LinearLayout videoRow;
        private SeekBar seekBar;
        private TextView timePill;
        private Ui.IconView timeIcon;
        private Ui.IconView volumeIcon;
        private boolean chrome = true;
        private boolean closed = false;
        private boolean rotated = false;
        private ZoomImageView zoomView;
        // Step 29: one ExoPlayer engine for the whole viewer,
        // reused across entries; surface is per-entry.
        private VideoPlayerEngine engine;
        private SurfaceView videoSurface;
        private TextView subtitleText;
        private ProgressBar bufferingSpinner;
        private LinearLayout errorCard;
        private TextView errorText;
        private LinearLayout seekPreview;
        private ImageView seekThumb;
        private TextView seekThumbTime;
        private FrameLayout prevFrameBtn;
        private FrameLayout nextFrameBtn;
        private TextView fitBtn;
        private int fitMode = 0;
        private boolean rotationLocked = false;
        private int videoFps = 0;
        private VideoPlayerEngine.Info videoInfo;
        private String videoInfoKey = "";
        private long lastSeekThumbMs = 0;
        private boolean muted = false;
        // v1.14.27: true after a background pause; prepared /
        // surface return must not autoplay again until the
        // user taps play.
        private boolean backgroundPaused = false;
        private boolean seeking = false;
        private boolean stripScrubbing = false;
        private float stripDownX = 0f;
        private long lastScrubSeekMs = 0;
        private int generation = 0;
        // Stage loads never queue behind grid/filmstrip thumbs
        // on the shared thumbExecutor (v1.14.9: a busy thumbnail
        // queue left the viewer stage black).
        private final java.util.concurrent.ExecutorService
            stageExecutor = java.util.concurrent.Executors
                .newSingleThreadExecutor();
        private ImageView videoPoster;
        private FrameLayout videoStage;

        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (closed) return;
                updateVideoProgress();
                main.postDelayed(this, 100);
            }
        };

        Viewer(MainActivity a, List<Entry> entries, int index,
               Host host, Runnable onClose) {
            this.a = a;
            this.entries = entries;
            this.index = index;
            this.host = host;
            this.onClose = onClose;
        }

        private Entry current() { return entries.get(index); }

        void open() {
            dialog = new Dialog(a,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            dialog.setCancelable(true);
            FrameLayout root = new FrameLayout(a);
            root.setBackgroundColor(Color.BLACK);
            stage = new FrameLayout(a);
            stage.setBackgroundColor(Color.BLACK);
            root.addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            root.addView(buildTopBar());
            root.addView(buildBottom());
            root.addView(buildCentreOverlay());
            dialog.setContentView(root);
            root.setKeepScreenOn(true);
            // Chrome stays clear of the camera cutout in both
            // orientations; the media itself runs edge-to-edge
            // under it, like Samsung Gallery.
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets cut = insets.getInsets(
                        WindowInsets.Type.displayCutout());
                    topBar.setPadding(Ui.dp(a, 14) + cut.left,
                        Ui.dp(a, 14) + cut.top,
                        Ui.dp(a, 14) + cut.right, Ui.dp(a, 6));
                    bottomCol.setPadding(Ui.dp(a, 14) + cut.left,
                        Ui.dp(a, 6), Ui.dp(a, 14) + cut.right,
                        Ui.dp(a, 16) + cut.bottom);
                }
                return WindowInsets.CONSUMED;
            });
            Ui.fullScreenDialogWindow(dialog.getWindow(),
                Color.BLACK, true);
            Window window = dialog.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams
                    .FLAG_KEEP_SCREEN_ON);
            }
            attached = this;
            Ui.PlaybackGuard.register(this,
                this::pauseForBackground);
            dialog.setOnDismissListener(d -> cleanup());
            buildStrip();
            showEntry(index, 0);
            dialog.show();
            applyImmersive();
            // Re-assert after the first frame: some OEM skins
            // restore the bars when the dialog window attaches.
            root.post(this::applyImmersive);
            main.postDelayed(ticker, 250);
        }

        /**
         * v1.14.7 true full screen: the dialog theme alone left
         * the status/navigation bars visible, so media never
         * used the whole display. Now the viewer window is
         * edge-to-edge (decor does not fit system windows,
         * transparent bars, short-edges cutout) and both bars
         * are hidden immersive-sticky: a swipe from the edge
         * reveals them transiently, exactly like Gallery.
         * cleanup() restores the activity bars on exit.
         */
        private void applyImmersive() {
            if (closed || dialog == null) return;
            Window window = dialog.getWindow();
            if (window == null) return;
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 29) {
                window.setStatusBarContrastEnforced(false);
                window.setNavigationBarContrastEnforced(false);
            }
            View decor = window.getDecorView();
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
                WindowInsetsController controller =
                    window.getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(
                        WindowInsetsController
                            .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.systemBars());
                }
            } else {
                decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        }

        /** Give the activity its bars back exactly as the app
         *  had them: edge-to-edge with transparent bars and the
         *  theme appearance (MainActivity.applyTheme). */
        private void restoreSystemBars() {
            try {
                Window window = a.getWindow();
                if (Build.VERSION.SDK_INT >= 30) {
                    window.setDecorFitsSystemWindows(false);
                    WindowInsetsController controller =
                        window.getInsetsController();
                    if (controller != null) {
                        controller.setSystemBarsBehavior(
                            WindowInsetsController
                                .BEHAVIOR_DEFAULT);
                        controller.show(
                            WindowInsets.Type.systemBars());
                    }
                } else {
                    window.getDecorView().setSystemUiVisibility(0);
                }
                a.applyTheme();
                if (a.root != null) a.root.requestApplyInsets();
            } catch (Exception ignored) {}
        }

        // -------------------------------------------------- chrome

        private FrameLayout circleButton(String icon, String desc,
                                         View.OnClickListener click) {
            FrameLayout btn = new FrameLayout(a);
            btn.setBackground(Ui.solid(a, CHROME_BG, 999));
            btn.setContentDescription(desc);
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                click.onClick(v);
            });
            Ui.IconView iv = Ui.icon(a, icon, 22, CHROME_TEXT);
            btn.addView(iv, new FrameLayout.LayoutParams(
                Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
            btn.setTag(iv);
            return btn;
        }

        private LinearLayout buildTopBar() {
            topBar = Ui.row(a);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.setPadding(Ui.dp(a, 14), Ui.dp(a, 14),
                Ui.dp(a, 14), Ui.dp(a, 6));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
            topBar.setLayoutParams(lp);
            FrameLayout back = circleButton("back", "Back",
                v -> dialog.dismiss());
            back.setLayoutParams(Ui.lp(Ui.dp(a, 48), Ui.dp(a, 48)));
            topBar.addView(back);
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            topBar.addView(spacer);
            topBar.addView(moreButton());
            return topBar;
        }

        /** The one top-right button: a round menu circle.
         *  Details, Share, Open, Delete and this kind's tools
         *  live once, inside this menu (v1.14.35). */
        private FrameLayout moreButton() {
            FrameLayout btn = new FrameLayout(a);
            btn.setLayoutParams(Ui.lp(Ui.dp(a, 48), Ui.dp(a, 48)));
            btn.setBackground(Ui.solid(a, CHROME_BG, 999));
            btn.setContentDescription("More actions");
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                showMoreMenu(v);
            });
            TextView dots = Ui.text(a, "\u22EE", 22,
                CHROME_TEXT, true);
            dots.setGravity(Gravity.CENTER);
            btn.addView(dots, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            return btn;
        }

        private LinearLayout buildBottom() {
            bottomCol = Ui.column(a);
            bottomCol.setPadding(Ui.dp(a, 14), Ui.dp(a, 6),
                Ui.dp(a, 14), Ui.dp(a, 16));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            bottomCol.setLayoutParams(lp);

            nameText = Ui.text(a, "", 13.5f, CHROME_TEXT, true);
            nameText.setSingleLine(true);
            nameText.setEllipsize(TextUtils.TruncateAt.END);
            nameText.setGravity(Gravity.CENTER);
            bottomCol.addView(nameText);
            metaText = Ui.text(a, "", 12, CHROME_MUTED, false);
            metaText.setSingleLine(true);
            metaText.setEllipsize(TextUtils.TruncateAt.END);
            metaText.setGravity(Gravity.CENTER);
            metaText.setPadding(0, Ui.dp(a, 2), 0, Ui.dp(a, 8));
            bottomCol.addView(metaText);

            videoRow = Ui.row(a);
            videoRow.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout rotate = circleButton("fullscreen",
                "Rotate screen", v -> toggleRotate());
            rotate.setLayoutParams(Ui.lp(Ui.dp(a, 48), Ui.dp(a, 48)));
            videoRow.addView(rotate);
            fitBtn = Ui.text(a, "Fit", 13.5f, CHROME_TEXT, true);
            fitBtn.setGravity(Gravity.CENTER);
            fitBtn.setBackground(Ui.solid(a, CHROME_BG, 999));
            fitBtn.setContentDescription("Fit, fill or zoom");
            fitBtn.setClickable(true);
            Ui.pressable(fitBtn);
            fitBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                fitMode = Logic.nextFitMode(fitMode);
                fitBtn.setText(Logic.fitModeLabel(fitMode));
                applySurfaceSize();
                showScrubPill(Logic.fitModeLabel(fitMode), false);
                armChromeHide();
            });
            LinearLayout.LayoutParams fitLp =
                Ui.lp(Ui.dp(a, 52), Ui.dp(a, 48));
            fitLp.setMargins(0, 0, Ui.dp(a, 8), 0);
            fitBtn.setLayoutParams(fitLp);
            // Top bar, not the bottom row: rotate + pill +
            // speed + volume already fill a 360dp row, and
            // nothing may cut off.
            topBar.addView(fitBtn, topBar.getChildCount() - 1);
            View sp1 = new View(a);
            sp1.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            videoRow.addView(sp1);
            LinearLayout pill = Ui.row(a);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(Ui.solid(a, CHROME_BG, 999));
            pill.setPadding(Ui.dp(a, 18), Ui.dp(a, 10),
                Ui.dp(a, 18), Ui.dp(a, 10));
            pill.setContentDescription("Play or pause");
            pill.setClickable(true);
            Ui.pressable(pill);
            pill.setOnClickListener(v -> {
                a.hapticTick(v);
                togglePlay();
            });
            timeIcon = Ui.icon(a, "pause", 18, CHROME_TEXT);
            pill.addView(timeIcon);
            timePill = Ui.text(a, "  0:00 / 0:00", 14.5f,
                CHROME_TEXT, true);
            pill.addView(timePill);
            videoRow.addView(pill);
            View sp2 = new View(a);
            sp2.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            videoRow.addView(sp2);
            speedBtn = Ui.text(a, "1x", 13.5f, CHROME_TEXT, true);
            speedBtn.setGravity(Gravity.CENTER);
            speedBtn.setBackground(Ui.solid(a, CHROME_BG, 999));
            speedBtn.setContentDescription("Playback speed");
            speedBtn.setClickable(true);
            Ui.pressable(speedBtn);
            speedBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                speed = Logic.nextPlayerSpeed(speed);
                speedBtn.setText(Logic.playerSpeedLabel(speed));
                applySpeed();
                armChromeHide();
            });
            LinearLayout.LayoutParams speedLp =
                Ui.lp(Ui.dp(a, 52), Ui.dp(a, 48));
            speedLp.setMargins(0, 0, Ui.dp(a, 10), 0);
            speedBtn.setLayoutParams(speedLp);
            videoRow.addView(speedBtn);
            FrameLayout volume = circleButton("volume",
                "Mute or unmute", v -> toggleMute());
            volume.setLayoutParams(Ui.lp(Ui.dp(a, 48), Ui.dp(a, 48)));
            volumeIcon = (Ui.IconView) volume.getTag();
            videoRow.addView(volume);
            bottomCol.addView(videoRow);

            seekBar = new SeekBar(a);
            seekBar.setMax(1000);
            seekBar.setContentDescription("Seek");
            Ui.styleSeekBar(seekBar, Ui.DARK);
            LinearLayout.LayoutParams seekLp = Ui.matchWrap();
            seekLp.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 2));
            seekBar.setLayoutParams(seekLp);
            seekBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar bar, int progress,
                            boolean fromUser) {
                        if (fromUser) {
                            paintTime(progress);
                            long dur = engine == null ? 0
                                : engine.durationMs();
                            long at = (long) progress * dur / 1000;
                            showScrubPill(Logic.formatDuration(at)
                                + " / "
                                + Logic.formatDuration(dur), true);
                            showSeekPreview(at);
                        }
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar bar) {
                        seeking = true;
                        main.removeCallbacks(hideChromeLater);
                    }
                    @Override public void onStopTrackingTouch(
                            SeekBar bar) {
                        seeking = false;
                        seekToFraction(bar.getProgress() / 1000f);
                        hideSeekPreview();
                        main.postDelayed(hideScrubPill, 500);
                        armChromeHide();
                    }
                });
            bottomCol.addView(seekBar);

            stripScroll = new HorizontalScrollView(a);
            stripScroll.setHorizontalScrollBarEnabled(false);
            stripScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            stripRow = Ui.row(a);
            stripRow.setPadding(Ui.dp(a, 2), Ui.dp(a, 6),
                Ui.dp(a, 2), Ui.dp(a, 6));
            stripScroll.addView(stripRow);
            LinearLayout.LayoutParams stripLp = Ui.matchWrap();
            stripLp.setMargins(-Ui.dp(a, 14), 0, -Ui.dp(a, 14), 0);
            stripScroll.setLayoutParams(stripLp);
            stripScroll.setOnTouchListener((v, event) -> {
                if (!current().video) return false;
                if (event.getActionMasked()
                        == MotionEvent.ACTION_DOWN) {
                    stripDownX = event.getX();
                    stripScrubbing = false;
                } else if (event.getActionMasked()
                        == MotionEvent.ACTION_MOVE
                        && Math.abs(event.getX() - stripDownX)
                            > Ui.dp(a, 12)) {
                    stripScrubbing = true;
                } else if (event.getActionMasked()
                        == MotionEvent.ACTION_UP
                        || event.getActionMasked()
                            == MotionEvent.ACTION_CANCEL) {
                    main.postDelayed(() -> stripScrubbing = false,
                        120);
                }
                return false;
            });
            stripScroll.setOnScrollChangeListener(
                (v, scrollX, scrollY, oldX, oldY) -> {
                    // Filmstrip scrub: dragging the strip seeks
                    // the video by the same fraction.
                    if (!stripScrubbing || closed
                            || !current().video) return;
                    long now = System.currentTimeMillis();
                    if (now - lastScrubSeekMs < 120) return;
                    int max = Math.max(1, stripRow.getWidth()
                        - stripScroll.getWidth());
                    // Strip is navigation only; seekbar seeks.
                });
            bottomCol.addView(stripScroll);
            return bottomCol;
        }

        /** Big centre play/pause + scrub/skip pill, Samsung
         *  Gallery style. The pill is one view reused for the
         *  scrub time and the -10s/+10s label, so no ghost
         *  copy can stack. */
        private FrameLayout buildCentreOverlay() {
            FrameLayout wrap = new FrameLayout(a);
            wrap.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            centreBtn = new FrameLayout(a);
            centreBtn.setBackground(Ui.solid(a, 0xCC23262E, 999));
            centreBtn.setContentDescription("Play or pause");
            centreBtn.setClickable(true);
            Ui.pressable(centreBtn);
            centreBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                togglePlay();
                armChromeHide();
            });
            centreIcon = Ui.icon(a, "pause", 34, CHROME_TEXT);
            centreBtn.addView(centreIcon,
                new FrameLayout.LayoutParams(Ui.dp(a, 34),
                    Ui.dp(a, 34), Gravity.CENTER));
            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                Ui.dp(a, 74), Ui.dp(a, 74), Gravity.CENTER);
            centreBtn.setLayoutParams(cLp);
            centreBtn.setVisibility(View.GONE);
            wrap.addView(centreBtn);
            scrubPill = Ui.text(a, "", 17, CHROME_TEXT, true);
            scrubPill.setGravity(Gravity.CENTER);
            scrubPill.setBackground(Ui.solid(a, 0xCC23262E, 999));
            scrubPill.setPadding(Ui.dp(a, 22), Ui.dp(a, 12),
                Ui.dp(a, 22), Ui.dp(a, 12));
            FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
            sLp.setMargins(0, 0, 0, Ui.dp(a, 120));
            scrubPill.setLayoutParams(sLp);
            scrubPill.setVisibility(View.GONE);
            wrap.addView(scrubPill);
            // Frame-step buttons flanking the centre play,
            // visible with the chrome on video only.
            prevFrameBtn = frameButton("rewind",
                "Previous frame", -1);
            FrameLayout.LayoutParams pfLp =
                new FrameLayout.LayoutParams(Ui.dp(a, 48),
                    Ui.dp(a, 48), Gravity.CENTER);
            pfLp.setMargins(0, 0, Ui.dp(a, 150), 0);
            prevFrameBtn.setLayoutParams(pfLp);
            prevFrameBtn.setVisibility(View.GONE);
            wrap.addView(prevFrameBtn);
            nextFrameBtn = frameButton("forward",
                "Next frame", 1);
            FrameLayout.LayoutParams nfLp =
                new FrameLayout.LayoutParams(Ui.dp(a, 48),
                    Ui.dp(a, 48), Gravity.CENTER);
            nfLp.setMargins(Ui.dp(a, 150), 0, 0, 0);
            nextFrameBtn.setLayoutParams(nfLp);
            nextFrameBtn.setVisibility(View.GONE);
            wrap.addView(nextFrameBtn);
            // Subtitle overlay, real cues from the engine.
            subtitleText = Ui.text(a, "", 16, CHROME_TEXT, true);
            subtitleText.setGravity(Gravity.CENTER);
            subtitleText.setBackground(
                Ui.solid(a, 0xB3000000, 10));
            subtitleText.setPadding(Ui.dp(a, 14), Ui.dp(a, 8),
                Ui.dp(a, 14), Ui.dp(a, 8));
            FrameLayout.LayoutParams subLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            subLp.setMargins(Ui.dp(a, 24), 0, Ui.dp(a, 24),
                Ui.dp(a, 190));
            subtitleText.setLayoutParams(subLp);
            subtitleText.setVisibility(View.GONE);
            wrap.addView(subtitleText);
            bufferingSpinner = new ProgressBar(a);
            bufferingSpinner.setIndeterminate(true);
            bufferingSpinner.getIndeterminateDrawable()
                .setColorFilter(Ui.ACCENT,
                    android.graphics.PorterDuff.Mode.SRC_IN);
            bufferingSpinner.setContentDescription("Loading");
            FrameLayout.LayoutParams spinLp =
                new FrameLayout.LayoutParams(Ui.dp(a, 52),
                    Ui.dp(a, 52), Gravity.CENTER);
            bufferingSpinner.setLayoutParams(spinLp);
            bufferingSpinner.setVisibility(View.GONE);
            wrap.addView(bufferingSpinner);
            // Seek thumbnail preview above the controls.
            seekPreview = Ui.column(a);
            seekPreview.setGravity(Gravity.CENTER_HORIZONTAL);
            seekPreview.setBackground(
                Ui.solid(a, 0xE623262E, 14));
            seekPreview.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
                Ui.dp(a, 6), Ui.dp(a, 4));
            seekThumb = new ImageView(a);
            seekThumb.setScaleType(
                ImageView.ScaleType.CENTER_CROP);
            seekThumb.setLayoutParams(Ui.lp(Ui.dp(a, 128),
                Ui.dp(a, 72)));
            seekPreview.addView(seekThumb);
            seekThumbTime = Ui.text(a, "", 12.5f,
                CHROME_TEXT, true);
            seekThumbTime.setGravity(Gravity.CENTER);
            seekPreview.addView(seekThumbTime);
            FrameLayout.LayoutParams prevLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            prevLp.setMargins(0, 0, 0, Ui.dp(a, 205));
            seekPreview.setLayoutParams(prevLp);
            seekPreview.setVisibility(View.GONE);
            wrap.addView(seekPreview);
            // Error state: plain reason + real Retry, never a
            // silent black stage.
            errorCard = Ui.column(a);
            errorCard.setGravity(Gravity.CENTER_HORIZONTAL);
            errorCard.setBackground(Ui.solid(a, 0xF2171A21, 22));
            errorCard.setPadding(Ui.dp(a, 22), Ui.dp(a, 20),
                Ui.dp(a, 22), Ui.dp(a, 18));
            errorText = Ui.text(a, "", 14.5f, CHROME_TEXT,
                false);
            errorText.setGravity(Gravity.CENTER);
            errorCard.addView(errorText);
            errorCard.addView(Ui.spacer(a, 14));
            TextView retry = Ui.text(a, "Try again", 14.5f,
                Color.WHITE, true);
            retry.setGravity(Gravity.CENTER);
            retry.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 999));
            retry.setPadding(Ui.dp(a, 26), Ui.dp(a, 13),
                Ui.dp(a, 26), Ui.dp(a, 13));
            retry.setContentDescription("Try again");
            retry.setClickable(true);
            Ui.pressable(retry);
            retry.setOnClickListener(v -> {
                a.hapticTick(v);
                errorCard.setVisibility(View.GONE);
                showEntry(index, 0);
            });
            errorCard.addView(retry);
            FrameLayout.LayoutParams errLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER);
            errLp.setMargins(Ui.dp(a, 32), 0, Ui.dp(a, 32), 0);
            errorCard.setLayoutParams(errLp);
            errorCard.setVisibility(View.GONE);
            wrap.addView(errorCard);
            return wrap;
        }

        private void showScrubPill(String text, boolean sticky) {
            scrubPill.setText(text);
            scrubPill.setVisibility(View.VISIBLE);
            main.removeCallbacks(hideScrubPill);
            if (!sticky) main.postDelayed(hideScrubPill, 700);
        }

        private final Runnable hideScrubPill = () -> {
            if (scrubPill != null) {
                scrubPill.setVisibility(View.GONE);
            }
        };

        private FrameLayout frameButton(String icon, String desc,
                                        int direction) {
            FrameLayout btn = new FrameLayout(a);
            btn.setBackground(Ui.solid(a, 0xCC23262E, 999));
            btn.setContentDescription(desc);
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                if (engine != null) {
                    engine.frameStep(direction, videoFps);
                    updateVideoProgress();
                    showScrubPill(direction < 0
                        ? "Previous frame" : "Next frame", false);
                }
                armChromeHide();
            });
            btn.addView(Ui.icon(a, icon, 22, CHROME_TEXT),
                new FrameLayout.LayoutParams(Ui.dp(a, 22),
                    Ui.dp(a, 22), Gravity.CENTER));
            return btn;
        }

        private void paintCentre() {
            boolean video = current().video && engine != null;
            boolean show = video && chrome && !engine.isPlaying()
                && errorCard.getVisibility() != View.VISIBLE;
            centreBtn.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) centreIcon.setIconName("play");
            int frameVis = video && chrome
                ? View.VISIBLE : View.GONE;
            if (prevFrameBtn != null) {
                prevFrameBtn.setVisibility(frameVis);
                nextFrameBtn.setVisibility(frameVis);
            }
        }

        private void armChromeHide() {
            main.removeCallbacks(hideChromeLater);
            if (current().video && engine != null
                    && engine.isPlaying()) {
                main.postDelayed(hideChromeLater, 3000);
            }
        }

        private void showSeekPreview(long atMs) {
            if (!current().video) return;
            seekPreview.setVisibility(View.VISIBLE);
            seekThumbTime.setText(Logic.formatDuration(atMs));
            long now = System.currentTimeMillis();
            if (now - lastSeekThumbMs < 180) return;
            lastSeekThumbMs = now;
            Entry e = current();
            int gen = generation;
            try {
                stageExecutor.execute(() -> {
                    Bitmap bmp = Store.frameAt(a, e.uri, atMs,
                        320);
                    if (bmp == null) return;
                    main.post(() -> {
                        if (!closed && gen == generation
                                && seekPreview.getVisibility()
                                    == View.VISIBLE) {
                            seekThumb.setImageBitmap(bmp);
                        }
                    });
                });
            } catch (Exception ignored) {}
        }

        private void hideSeekPreview() {
            if (seekPreview != null) {
                seekPreview.setVisibility(View.GONE);
            }
        }

        // --------------------------------------------------- strip

        private void buildStrip() {
            stripRow.removeAllViews();
            stripCells.clear();
            stripThumbs.clear();
            stripThumbAsked.clear();
            stripStart = Math.max(0, index - STRIP_WINDOW);
            int stripEnd = Math.min(entries.size(),
                index + STRIP_WINDOW + 1);
            for (int i = stripStart; i < stripEnd; i++) {
                Entry e = entries.get(i);
                FrameLayout cell = new FrameLayout(a);
                LinearLayout.LayoutParams lp = Ui.lp(
                    Ui.dp(a, 52), Ui.dp(a, 52));
                lp.setMargins(Ui.dp(a, 2), 0, Ui.dp(a, 2), 0);
                cell.setLayoutParams(lp);
                cell.setBackground(Ui.solid(a, 0xFF1B1E26, 8));
                cell.setClipToOutline(true);
                cell.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View view,
                            Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(),
                            view.getHeight(), Ui.dp(a, 8));
                    }
                });
                cell.setContentDescription(e.name);
                cell.setClickable(true);
                // Position resolved at tap time from the entry
                // itself, so a delete shifting positions can
                // never make a cell open the wrong file.
                cell.setOnClickListener(v -> {
                    a.hapticTick(v);
                    int pos = entries.indexOf(e);
                    if (pos >= 0 && pos != index) showEntry(pos,
                        pos > index ? 1 : -1);
                });
                ImageView thumb = new ImageView(a);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setTag(e.uri.toString());
                cell.addView(thumb, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
                if (e.video) {
                    TextView play = Ui.text(a, "\u25B6", 10,
                        Color.WHITE, true);
                    play.setBackground(Ui.solid(a, 0x99000000, 6));
                    play.setPadding(Ui.dp(a, 4), Ui.dp(a, 1),
                        Ui.dp(a, 4), Ui.dp(a, 1));
                    FrameLayout.LayoutParams pLp =
                        new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM | Gravity.START);
                    pLp.setMargins(Ui.dp(a, 4), 0, 0, Ui.dp(a, 4));
                    cell.addView(play, pLp);
                }
                View outline = new View(a);
                outline.setTag("stripOutline");
                GradientDrawable od = new GradientDrawable();
                od.setColor(Color.TRANSPARENT);
                od.setCornerRadius(Ui.dp(a, 8));
                od.setStroke(Math.max(2, Ui.dp(a, 2.5f)),
                    Color.WHITE);
                outline.setBackground(od);
                outline.setVisibility(View.GONE);
                cell.addView(outline, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
                stripRow.addView(cell);
                stripCells.add(cell);
                stripThumbs.add(thumb);
                if (Math.abs(i - index) <= STRIP_THUMB_NEAR) {
                    askStripThumb(e, thumb);
                }
            }
            paintStrip();
        }

        private void askStripThumb(Entry e, ImageView thumb) {
            if (!stripThumbAsked.add(e.uri.toString())) return;
            loadStripThumb(e, thumb);
        }

        private void loadStripThumb(Entry e, ImageView thumb) {
            try {
                a.thumbExecutor.execute(() -> {
                    Bitmap bmp = null;
                    try { bmp = host.loadThumb(e); }
                    catch (Exception ignored) {}
                    Bitmap shown = bmp;
                    main.post(() -> {
                        if (!closed && shown != null
                                && e.uri.toString()
                                    .equals(thumb.getTag())) {
                            thumb.setImageBitmap(shown);
                        }
                    });
                });
            } catch (Exception ignored) {}
        }

        private void paintStrip() {
            // Walked to the window edge with more library
            // beyond: rebuild the window centred on current.
            if (index < stripStart
                    || index >= stripStart + stripCells.size()
                    || (index - stripStart <= 2 && stripStart > 0)
                    || (stripStart + stripCells.size() - 1 - index
                            <= 2
                        && stripStart + stripCells.size()
                            < entries.size())) {
                if (!stripCells.isEmpty()
                        && entries.size() > stripCells.size()) {
                    buildStrip();
                    return;
                }
            }
            for (int i = 0; i < stripCells.size(); i++) {
                FrameLayout cell = stripCells.get(i);
                boolean sel = stripStart + i == index;
                if (Math.abs(stripStart + i - index)
                        <= STRIP_THUMB_NEAR
                        && i < stripThumbs.size()) {
                    askStripThumb(entries.get(stripStart + i),
                        stripThumbs.get(i));
                }
                View outline = cell.findViewWithTag("stripOutline");
                if (outline != null) {
                    outline.setVisibility(
                        sel ? View.VISIBLE : View.GONE);
                }
                cell.setAlpha(1f);
                cell.setScaleX(1f);
                cell.setScaleY(1f);
            }
            stripScroll.post(() -> {
                int cellIdx = index - stripStart;
                if (closed || cellIdx < 0
                        || cellIdx >= stripCells.size()) return;
                FrameLayout cell = stripCells.get(cellIdx);
                int target = cell.getLeft()
                    - (stripScroll.getWidth() - cell.getWidth()) / 2;
                stripScroll.smoothScrollTo(Math.max(0, target), 0);
            });
        }

        // --------------------------------------------------- entry

        private void showEntry(int pos, int direction) {
            // Save the outgoing video's place under ITS uri,
            // before index moves to the next entry.
            saveResume();
            index = Math.max(0, Math.min(pos, entries.size() - 1));
            generation++;
            Entry e = current();
            stopVideo();
            stage.removeAllViews();
            zoomView = null;
            videoSurface = null;
            videoStage = null;
            videoPoster = null;
            videoFps = 0;
            videoInfo = null;
            videoInfoKey = "";
            if (subtitleText != null) {
                subtitleText.setText("");
                subtitleText.setVisibility(View.GONE);
            }
            if (errorCard != null) {
                errorCard.setVisibility(View.GONE);
            }
            if (bufferingSpinner != null) {
                bufferingSpinner.setVisibility(View.GONE);
            }
            hideSeekPreview();
            nameText.setText(e.name);
            metaText.setText(e.meta);
            boolean video = e.video;
            videoRow.setVisibility(video ? View.VISIBLE : View.GONE);
            if (fitBtn != null) {
                fitBtn.setVisibility(
                    video ? View.VISIBLE : View.GONE);
            }
            seekBar.setVisibility(video ? View.VISIBLE : View.GONE);
            paintStrip();
            speed = 1f;
            if (speedBtn != null) speedBtn.setText("1x");
            scrubPill.setVisibility(View.GONE);
            paintCentre();
            if (video) showVideo(e);
            else showImage(e);
            // v1.14.42: media swaps at rest, no stage
            // slide painting the previous item beside it.
            stage.animate().cancel();
            stage.setAlpha(1f);
            stage.setTranslationX(0f);
            stage.setTranslationY(0f);
            if (!chrome) setChrome(true);
        }

        private void showImage(Entry e) {
            ZoomImageView view = new ZoomImageView(a);
            zoomView = view;
            view.setBackgroundColor(Color.BLACK);
            view.setContentDescription(e.name);
            view.onTap = () -> setChrome(!chrome);
            view.onSwipe = dir -> step(dir);
            stage.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            int gen = generation;
            try {
                stageExecutor.execute(() -> {
                    // Instant preview first so the stage is never
                    // blank, then the ORIGINAL replaces it at
                    // full quality (v1.14.7). The thumbnail is
                    // only a placeholder, never the final image
                    // when the original decodes.
                    Bitmap preview = null;
                    try { preview = host.loadThumb(e); }
                    catch (Exception ignored) {}
                    if (preview != null) {
                        Bitmap shownPreview = preview;
                        main.post(() -> {
                            if (!closed && gen == generation
                                    && zoomView == view
                                    && !view.hasBitmap()) {
                                view.setBitmap(shownPreview);
                            }
                        });
                    }
                    // Step 23: a GIF plays animated in the
                    // viewer (Output Folder included), not
                    // as a still first frame.
                    if (android.os.Build.VERSION.SDK_INT >= 28
                            && e.name != null
                            && e.name.toLowerCase(
                                java.util.Locale.US)
                                .endsWith(".gif")) {
                        try {
                            android.graphics.drawable.Drawable
                                drawable = android.graphics
                                    .ImageDecoder.decodeDrawable(
                                        android.graphics
                                            .ImageDecoder
                                            .createSource(
                                                a.getContentResolver(),
                                                e.uri));
                            if (drawable instanceof
                                    android.graphics.drawable
                                        .AnimatedImageDrawable) {
                                main.post(() -> {
                                    if (!closed
                                            && gen == generation
                                            && zoomView == view) {
                                        view.setAnimated(
                                            drawable);
                                        ((android.graphics
                                            .drawable
                                            .AnimatedImageDrawable)
                                            drawable).start();
                                    }
                                });
                                return;
                            }
                        } catch (Exception ignored) {}
                    }
                    Bitmap bmp = null;
                    try { bmp = host.loadFull(e); }
                    catch (Exception ignored) {}
                    if (bmp == null) bmp = preview;
                    Bitmap shown = bmp;
                    main.post(() -> {
                        if (!closed && gen == generation
                                && shown != null
                                && zoomView == view) {
                            view.setBitmap(shown);
                        }
                    });
                });
            } catch (Exception ignored) {}
        }

        private void showVideo(Entry e) {
            // Step 29 engine: one ExoPlayer for the viewer,
            // reused across entries. Surface is per-entry and
            // sized by fit mode from the real video size.
            if (engine == null) {
                engine = new VideoPlayerEngine(a);
                engine.setListener(engineListener());
            }
            FrameLayout holder = new FrameLayout(a);
            videoStage = holder;
            holder.setBackgroundColor(Color.BLACK);
            stage.addView(holder, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            // NEVER set a background on the surface view:
            // the stage behind it is already black, and an
            // opaque background paints over the video hole
            // (v1.14.9 black-video root cause).
            SurfaceView surface = new SurfaceView(a);
            videoSurface = surface;
            surface.setContentDescription(e.name);
            holder.addView(surface, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));
            holder.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, orr, ob) -> {
                    if (r - l != orr - ol
                            || b - t != ob - ot) {
                        applySurfaceSize();
                    }
                });
            engine.attachSurface(surface);
            // Poster frame above the surface until the first
            // real frame renders, then it leaves for good.
            ImageView poster = new ImageView(a);
            videoPoster = poster;
            poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
            poster.setBackgroundColor(Color.BLACK);
            stage.addView(poster, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            int gen = generation;
            try {
                stageExecutor.execute(() -> {
                    Bitmap bmp = null;
                    try { bmp = host.loadThumb(e); }
                    catch (Exception ignored) {}
                    VideoPlayerEngine.Info info =
                        VideoPlayerEngine.probeInfo(a, e.uri, 0);
                    main.post(() -> {
                        if (closed || gen != generation) return;
                        videoInfo = info;
                        videoInfoKey = e.uri.toString();
                        if (info.fps > 0) videoFps = info.fps;
                    });
                    if (bmp == null) return;
                    Bitmap shown = bmp;
                    main.post(() -> {
                        if (!closed && gen == generation
                                && videoPoster == poster) {
                            poster.setImageBitmap(shown);
                        }
                    });
                });
            } catch (Exception ignored) {}
            installVideoGestures(holder);
            timeIcon.setIconName("pause");
            long knownDur = e.durationMs;
            long resume = Logic.resumePositionMs(
                a.prefs.resumePosition(e.uri.toString()),
                knownDur);
            timePill.setText("  "
                + Logic.formatDuration(resume) + " / "
                + Logic.formatDuration(knownDur));
            seekBar.setProgress(knownDur > 0
                ? (int) (resume * 1000 / knownDur) : 0);
            boolean playIntent = !backgroundPaused;
            if (playIntent) Ui.PlaybackGuard.claim(this);
            engine.setMuted(muted);
            engine.setSpeed(speed);
            engine.load(e.uri, resume, playIntent);
            if (resume > 0) {
                showScrubPill("Resumed at "
                    + Logic.formatDuration(resume), false);
            }
            if (!playIntent) timeIcon.setIconName("play");
            updateVideoProgress();
            paintCentre();
        }

        private VideoPlayerEngine.Listener engineListener() {
            return new VideoPlayerEngine.Listener() {
                @Override public void onBuffering(
                        boolean buffering) {
                    if (closed || !current().video) return;
                    bufferingSpinner.setVisibility(buffering
                        && engine != null && engine.playWhenReady()
                        ? View.VISIBLE : View.GONE);
                }
                @Override public void onFirstFrame() {
                    if (videoPoster != null) {
                        videoPoster.setVisibility(View.GONE);
                    }
                    bufferingSpinner.setVisibility(View.GONE);
                    applySurfaceSize();
                }
                @Override public void onPlayingChanged(
                        boolean playing) {
                    if (closed || !current().video) return;
                    timeIcon.setIconName(
                        playing ? "pause" : "play");
                    if (playing) armChromeHide();
                    paintCentre();
                }
                @Override public void onEnded() {
                    if (closed || !current().video) return;
                    a.prefs.clearResume(
                        current().uri.toString());
                    timeIcon.setIconName("play");
                    setChrome(true);
                    updateVideoProgress();
                }
                @Override public void onError(String plainText) {
                    if (closed || !current().video) return;
                    bufferingSpinner.setVisibility(View.GONE);
                    if (videoPoster != null) {
                        videoPoster.setVisibility(View.GONE);
                    }
                    errorText.setText(plainText);
                    errorCard.setVisibility(View.VISIBLE);
                    setChrome(true);
                    paintCentre();
                }
                @Override public void onVideoSize(int w, int h) {
                    applySurfaceSize();
                }
                @Override public void onTracksChanged() {
                    // Menu reads tracks live when opened.
                }
                @Override public void onCues(String text) {
                    if (closed) return;
                    if (text == null || text.isEmpty()) {
                        subtitleText.setVisibility(View.GONE);
                    } else {
                        subtitleText.setText(text);
                        subtitleText.setVisibility(View.VISIBLE);
                    }
                }
            };
        }

        private void applySurfaceSize() {
            if (videoStage == null || videoSurface == null
                    || engine == null) return;
            int stageW = videoStage.getWidth();
            int stageH = videoStage.getHeight();
            if (stageW <= 0 || stageH <= 0) return;
            int[] size = Logic.playerSurfaceSize(stageW, stageH,
                engine.videoWidth(), engine.videoHeight(),
                fitMode);
            FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(size[0], size[1],
                    Gravity.CENTER);
            videoSurface.setLayoutParams(lp);
        }

        private void saveResume() {
            if (engine == null || entries.isEmpty()
                    || !current().video) return;
            try {
                a.prefs.resumePosition(
                    current().uri.toString(),
                    engine.positionMs(), engine.durationMs());
            } catch (Exception ignored) {}
        }

        /** Gestures on the stage holder: tap chrome, double
         *  tap +-10s, horizontal fling next/previous, vertical
         *  drag brightness (left) / volume (right), long
         *  press hold for 2x. One touch handler decides by
         *  movement, so gestures never fight each other. */
        private void installVideoGestures(View holder) {
            final float[] down = new float[4];
            final boolean[] mode = new boolean[3];
            final float[] startLevel = new float[1];
            final float[] speedBeforeHold = new float[1];
            final Runnable hold2x = () -> {
                if (closed || engine == null
                        || !engine.isPlaying()) return;
                mode[2] = true;
                speedBeforeHold[0] = speed;
                engine.setSpeed(2f);
                showScrubPill("2x", true);
            };
            GestureDetector gestures = new GestureDetector(a,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDown(MotionEvent ev) {
                        return true;
                    }
                    public boolean onSingleTapConfirmed(
                            MotionEvent ev) {
                        setChrome(!chrome);
                        armChromeHide();
                        return true;
                    }
                    @Override public boolean onDoubleTap(
                            MotionEvent ev) {
                        boolean forward = ev.getX()
                            > holder.getWidth() / 2f;
                        seekBy(forward ? 10000 : -10000);
                        showScrubPill(forward ? "+10s" : "-10s",
                            false);
                        if (!chrome) setChrome(true);
                        armChromeHide();
                        return true;
                    }
                });
            holder.setOnTouchListener((v, event) -> {
                gestures.onTouchEvent(event);
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down[0] = event.getX();
                        down[1] = event.getY();
                        down[2] = event.getX();
                        down[3] = event.getY();
                        mode[0] = mode[1] = mode[2] = false;
                        main.postDelayed(hold2x, 450);
                        break;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = event.getX() - down[0];
                        float dy = event.getY() - down[1];
                        if (!mode[0] && !mode[1]
                                && Math.abs(dy) > Ui.dp(a, 24)
                                && Math.abs(dy)
                                    > Math.abs(dx) * 1.4f) {
                            mode[0] = true;
                            main.removeCallbacks(hold2x);
                            boolean left = down[0]
                                < holder.getWidth() / 2f;
                            mode[1] = left;
                            startLevel[0] = left
                                ? currentBrightness()
                                : currentVolumeLevel();
                            down[3] = event.getY();
                        }
                        if (mode[0]) {
                            float fraction = (down[3]
                                - event.getY())
                                / Math.max(1f,
                                    holder.getHeight());
                            float level = Logic.gestureLevel(
                                startLevel[0], fraction);
                            if (mode[1]) {
                                applyBrightness(level);
                                showScrubPill("Brightness "
                                    + Math.round(level * 100)
                                    + "%", true);
                            } else {
                                applyVolumeLevel(level);
                                showScrubPill("Volume "
                                    + Math.round(level * 100)
                                    + "%", true);
                            }
                        }
                        break;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        main.removeCallbacks(hold2x);
                        if (mode[2]) {
                            mode[2] = false;
                            if (engine != null) {
                                engine.setSpeed(
                                    speedBeforeHold[0]);
                            }
                            main.postDelayed(hideScrubPill, 400);
                        } else if (mode[0]) {
                            main.postDelayed(hideScrubPill, 500);
                        } else {
                            float dx = event.getX() - down[0];
                            float dy = event.getY() - down[1];
                            if (Math.abs(dx) > Ui.dp(a, 70)
                                    && Math.abs(dx)
                                        > Math.abs(dy) * 1.4f) {
                                step(dx < 0 ? 1 : -1);
                            }
                        }
                        mode[0] = mode[1] = false;
                        break;
                    }
                    default:
                        break;
                }
                return true;
            });
        }

        private float currentBrightness() {
            Window w = dialog == null ? null : dialog.getWindow();
            if (w != null
                    && w.getAttributes().screenBrightness >= 0) {
                return w.getAttributes().screenBrightness;
            }
            try {
                int sys = android.provider.Settings.System
                    .getInt(a.getContentResolver(),
                        android.provider.Settings.System
                            .SCREEN_BRIGHTNESS);
                return Math.max(0.05f,
                    Math.min(1f, sys / 255f));
            } catch (Exception e) {
                return 0.5f;
            }
        }

        private void applyBrightness(float level) {
            Window w = dialog == null ? null : dialog.getWindow();
            if (w == null) return;
            WindowManager.LayoutParams attrs = w.getAttributes();
            attrs.screenBrightness =
                Math.max(0.02f, Math.min(1f, level));
            w.setAttributes(attrs);
        }

        private AudioManager audioManager() {
            return (AudioManager) a.getSystemService(
                Context.AUDIO_SERVICE);
        }

        private float currentVolumeLevel() {
            AudioManager am = audioManager();
            if (am == null) return 0.5f;
            int max = am.getStreamMaxVolume(
                AudioManager.STREAM_MUSIC);
            int cur = am.getStreamVolume(
                AudioManager.STREAM_MUSIC);
            return max <= 0 ? 0.5f : cur / (float) max;
        }

        private void applyVolumeLevel(float level) {
            AudioManager am = audioManager();
            if (am == null) return;
            int max = am.getStreamMaxVolume(
                AudioManager.STREAM_MUSIC);
            am.setStreamVolume(AudioManager.STREAM_MUSIC,
                Math.round(level * max), 0);
            if (level > 0 && muted) {
                muted = false;
                applyMute();
                volumeIcon.setIconName("volume");
            }
        }

        private void step(int dir) {
            int next = index + dir;
            if (next < 0 || next >= entries.size()) return;
            // A user swipe/tap to another item is a fresh play
            // intent; only reopen/background return stays paused.
            backgroundPaused = false;
            a.hapticTick(stage);
            showEntry(next, dir);
        }

        private void hideChromeTick() {
            if (!closed && current().video && engine != null
                    && engine.isPlaying() && !seeking) {
                setChrome(false);
            }
        }

        private void setChrome(boolean show) {
            chrome = show;
            Ui.fadeVisibility(topBar, show, a.motionEnabled());
            Ui.fadeVisibility(bottomCol, show, a.motionEnabled());
            paintCentre();
        }

        // --------------------------------------------------- video

        /** v1.14.27: pause and stay paused across reopen. */
        void pauseForBackground() {
            backgroundPaused = true;
            saveResume();
            if (engine != null) engine.pause();
            timeIcon.setIconName("play");
            main.removeCallbacks(hideChromeLater);
            if (!chrome) setChrome(true);
            updateVideoProgress();
        }

        private void applySpeed() {
            if (engine != null) engine.setSpeed(speed);
        }

        private void togglePlay() {
            if (engine == null) return;
            try {
                if (engine.isPlaying()) {
                    engine.pause();
                    saveResume();
                    timeIcon.setIconName("play");
                } else {
                    backgroundPaused = false;
                    Ui.PlaybackGuard.claim(this);
                    // At the end, play means watch again.
                    long dur = engine.durationMs();
                    if (dur > 0 && engine.positionMs()
                            >= dur - 300) {
                        engine.seekTo(0);
                    }
                    engine.play();
                    timeIcon.setIconName("pause");
                }
                updateVideoProgress();
                paintCentre();
            } catch (Exception ignored) {}
        }

        private void seekBy(int deltaMs) {
            if (engine == null) return;
            engine.seekBy(deltaMs);
            updateVideoProgress();
        }

        private void seekToFraction(float fraction) {
            if (engine == null) return;
            long dur = engine.durationMs();
            if (dur <= 0) return;
            engine.seekTo(Math.round(
                Math.max(0f, Math.min(1f, fraction)) * dur));
            updateVideoProgress();
        }

        private void paintTime(int progress1000) {
            if (engine == null) return;
            long dur = engine.durationMs();
            long pos = (long) progress1000 * dur / 1000;
            timePill.setText("  " + Logic.formatDuration(pos)
                + " / " + Logic.formatDuration(dur));
        }

        private void updateVideoProgress() {
            if (closed || engine == null
                    || !current().video) return;
            long dur = engine.durationMs();
            if (dur <= 0) dur = current().durationMs;
            long pos = engine.positionMs();
            if (!seeking && dur > 0) {
                seekBar.setProgress((int) (pos * 1000 / dur));
            }
            if (!seeking) {
                timePill.setText("  "
                    + Logic.formatDuration(pos) + " / "
                    + Logic.formatDuration(dur));
            }
            timeIcon.setIconName(engine.isPlaying()
                ? "pause" : "play");
            paintCentre();
        }

        private void toggleMute() {
            muted = !muted;
            applyMute();
            volumeIcon.setIconName(muted ? "x" : "volume");
            a.toast(muted ? "Muted." : "Sound on.");
        }

        private void applyMute() {
            if (engine != null) engine.setMuted(muted);
        }

        private void toggleRotate() {
            if (rotationLocked) {
                a.toast("Rotation is locked.");
                return;
            }
            try {
                if (rotated) {
                    a.setRequestedOrientation(
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                    rotated = false;
                } else {
                    a.setRequestedOrientation(
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                    rotated = true;
                }
            } catch (Exception ignored) {}
        }

        /** Entry change: detach the surface; the one engine
         *  stays alive for the next video. Release happens
         *  once, in cleanup(). */
        private void stopVideo() {
            if (engine != null) {
                engine.pause();
                if (videoSurface != null) {
                    engine.detachSurface(videoSurface);
                }
            }
        }

        // -------------------------------------------------- actions

        private void confirmDelete(Entry e) {
            boolean wasPlaying = engine != null
                && engine.isPlaying();
            if (wasPlaying) engine.pause();
            host.delete(e, () -> {
                if (closed) return;
                int removedPos = entries.indexOf(e);
                entries.remove(e);
                if (entries.isEmpty()) {
                    dialog.dismiss();
                    return;
                }
                // v1.14.31: remove the ONE cell, never rebuild
                // the whole strip for a single delete.
                int cellIdx = removedPos - stripStart;
                if (cellIdx >= 0
                        && cellIdx < stripCells.size()) {
                    stripRow.removeViewAt(cellIdx);
                    stripCells.remove(cellIdx);
                    if (cellIdx < stripThumbs.size()) {
                        stripThumbs.remove(cellIdx);
                    }
                    stripThumbAsked.remove(e.uri.toString());
                } else if (removedPos >= 0
                        && removedPos < stripStart) {
                    stripStart--;
                }
                index = Math.min(index, entries.size() - 1);
                showEntry(index, 0);
            });
        }

        private void showDetails() {
            Entry e = current();
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, 0xFF171A21, 22));
            card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
                Ui.dp(a, 20), Ui.dp(a, 16));
            card.addView(Ui.text(a,
                e.video ? "Video info" : "Details", 16,
                CHROME_TEXT, true));
            card.addView(Ui.spacer(a, 10));
            TextView name = Ui.text(a, e.name, 14.5f,
                CHROME_TEXT, true);
            card.addView(name);
            TextView meta = Ui.text(a, e.meta, 13,
                CHROME_MUTED, false);
            meta.setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 10));
            card.addView(meta);
            LinearLayout facts = Ui.column(a);
            card.addView(facts);
            if (e.video) {
                facts.addView(Ui.text(a, "Reading file...",
                    13, CHROME_MUTED, false));
                int gen = generation;
                try {
                    stageExecutor.execute(() -> {
                        VideoPlayerEngine.Info info =
                            videoInfo != null
                                && e.uri.toString()
                                    .equals(videoInfoKey)
                            ? videoInfo
                            : VideoPlayerEngine.probeInfo(a,
                                e.uri, 0);
                        main.post(() -> {
                            if (closed || gen != generation) {
                                return;
                            }
                            videoInfo = info;
                            videoInfoKey = e.uri.toString();
                            if (info.fps > 0) {
                                videoFps = info.fps;
                            }
                            facts.removeAllViews();
                            addFact(facts, "Codec",
                                info.codec.isEmpty()
                                    ? "Unknown" : info.codec);
                            addFact(facts, "Resolution",
                                info.width > 0
                                    ? info.width + " x "
                                        + info.height
                                    : "Unknown");
                            addFact(facts, "Frame rate",
                                info.fps > 0
                                    ? info.fps + " fps"
                                    : "Unknown");
                            addFact(facts, "Bitrate",
                                info.bitrate > 0
                                    ? Logic.formatBytes(
                                        info.bitrate / 8)
                                        + "/s"
                                    : "Unknown");
                            addFact(facts, "Size",
                                info.sizeBytes > 0
                                    ? Logic.formatBytes(
                                        info.sizeBytes)
                                    : "Unknown");
                            addFact(facts, "Duration",
                                Logic.formatDuration(
                                    info.durationMs > 0
                                        ? info.durationMs
                                        : e.durationMs));
                            if (!info.hdr.isEmpty()) {
                                addFact(facts, "HDR", info.hdr);
                            }
                            addFact(facts, "Audio tracks",
                                info.audioTracks.isEmpty()
                                    ? "None"
                                    : joinNames(
                                        info.audioTracks));
                            if (!info.subtitleTracks.isEmpty()) {
                                addFact(facts, "Subtitles",
                                    joinNames(
                                        info.subtitleTracks));
                            }
                        });
                    });
                } catch (Exception ignored) {}
                if (host.supportsMakeSmaller()) {
                    card.addView(Ui.spacer(a, 6));
                    TextView smaller = Ui.text(a, "Make smaller",
                        14.5f, Color.WHITE, true);
                    smaller.setGravity(Gravity.CENTER);
                    smaller.setBackground(
                        Ui.solid(a, Ui.ACCENT_DEEP, 999));
                    smaller.setPadding(0, Ui.dp(a, 13), 0,
                        Ui.dp(a, 13));
                    smaller.setContentDescription("Make smaller");
                    smaller.setClickable(true);
                    Ui.pressable(smaller);
                    smaller.setOnClickListener(v -> {
                        a.hapticTick(v);
                        sheet.dismiss();
                        long pos = engine == null ? 0
                            : engine.positionMs();
                        saveResume();
                        if (host.makeSmaller(e, pos)) {
                            dialog.dismiss();
                        }
                    });
                    card.addView(smaller);
                    card.addView(Ui.spacer(a, 10));
                }
            }
            TextView close = Ui.text(a, "Close", 14.5f,
                CHROME_TEXT, true);
            close.setGravity(Gravity.CENTER);
            close.setBackground(Ui.solid(a, CHROME_BG, 999));
            close.setPadding(0, Ui.dp(a, 13), 0, Ui.dp(a, 13));
            close.setClickable(true);
            Ui.pressable(close);
            close.setOnClickListener(v -> sheet.dismiss());
            card.addView(close);
            android.widget.ScrollView scroll =
                new android.widget.ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(card);
            sheet.setContentView(scroll);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                window.setLayout((int) (a.getResources()
                        .getDisplayMetrics().widthPixels * 0.88),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        private void addFact(LinearLayout facts, String label,
                             String value) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5));
            TextView l = Ui.text(a, label, 13, CHROME_MUTED,
                false);
            l.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(a, 118),
                ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(l);
            TextView v = Ui.text(a, value, 13.5f, CHROME_TEXT,
                true);
            v.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(v);
            facts.addView(row);
        }

        private String joinNames(java.util.List<String> names) {
            StringBuilder sb = new StringBuilder();
            for (String n : names) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(n);
            }
            return sb.toString();
        }

        /** Audio / subtitle track picker, real selection. */
        private void showTrackMenu(boolean audio) {
            if (engine == null) return;
            java.util.List<VideoPlayerEngine.TrackChoice> list =
                engine.tracks(audio);
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, 0xFF171A21,
                Logic.MENU_RADIUS_DP));
            card.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP));
            card.addView(Ui.text(a,
                audio ? "Audio track" : "Subtitles", 15,
                CHROME_TEXT, true));
            card.addView(Ui.spacer(a, 8));
            if (!audio) {
                boolean off = engine.subtitlesDisabled()
                    || list.stream().noneMatch(t -> t.selected);
                card.addView(menuRow("x",
                    "Off" + (off ? "  (current)" : ""), () -> {
                        sheet.dismiss();
                        engine.disableSubtitles();
                        subtitleText.setVisibility(View.GONE);
                    }));
            }
            for (VideoPlayerEngine.TrackChoice choice : list) {
                card.addView(menuRow(audio ? "music" : "menu",
                    choice.label
                        + (choice.selected ? "  (current)" : ""),
                    () -> {
                        sheet.dismiss();
                        engine.selectTrack(choice);
                        a.toast(choice.label);
                    }));
            }
            android.widget.ScrollView scroll =
                new android.widget.ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(card);
            sheet.setContentView(scroll);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                window.setLayout((int) (a.getResources()
                        .getDisplayMetrics().widthPixels * 0.82),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        private void showMoreMenu(View anchor) {
            Entry e = current();
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, 0xFF171A21,
                Logic.MENU_RADIUS_DP));
            card.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP));
            long posMs = e.video && engine != null
                ? engine.positionMs() : 0;
            card.addView(menuRow("info",
                e.video ? "Video info" : "Details", () -> {
                sheet.dismiss();
                showDetails();
            }));
            if (e.video) {
                for (ToolItem item
                        : host.positionTools(e, posMs)) {
                    card.addView(menuRow(item.icon, item.label,
                        () -> {
                            sheet.dismiss();
                            saveResume();
                            if (item.action != null
                                    && item.action
                                        .getAsBoolean()) {
                                dialog.dismiss();
                            }
                        }));
                }
                if (engine != null && engine.hasTracks(true)) {
                    card.addView(menuRow("music", "Audio track",
                        () -> {
                            sheet.dismiss();
                            showTrackMenu(true);
                        }));
                }
                if (engine != null && engine.hasTracks(false)) {
                    card.addView(menuRow("menu", "Subtitles",
                        () -> {
                            sheet.dismiss();
                            showTrackMenu(false);
                        }));
                }
                card.addView(menuRow("lock",
                    rotationLocked
                        ? "Unlock rotation" : "Lock rotation",
                    () -> {
                        sheet.dismiss();
                        toggleRotationLock();
                    }));
            }
            card.addView(menuRow("share", "Share", () -> {
                sheet.dismiss();
                host.share(e);
            }));
            card.addView(menuRow("open", "Open", () -> {
                sheet.dismiss();
                host.open(e);
            }));
            java.util.List<ToolItem> tools =
                host.tools(e, posMs);
            if (tools != null) {
                for (ToolItem tool : tools) {
                    card.addView(menuRow(tool.icon, tool.label,
                        () -> {
                            sheet.dismiss();
                            saveResume();
                            if (tool.action != null
                                    && tool.action
                                        .getAsBoolean()) {
                                dialog.dismiss();
                            }
                        }));
                }
            }
            if (host.showDelete(e)) {
                card.addView(menuRow("trash", "Delete", () -> {
                    sheet.dismiss();
                    confirmDelete(e);
                }));
            }
            android.widget.ScrollView menuScroll =
                new android.widget.ScrollView(a);
            menuScroll.setVerticalScrollBarEnabled(false);
            menuScroll.addView(card);
            sheet.setContentView(menuScroll);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int screenW = a.getResources()
                    .getDisplayMetrics().widthPixels;
                int screenH = a.getResources()
                    .getDisplayMetrics().heightPixels;
                java.util.List<String> menuLabels =
                    new java.util.ArrayList<>();
                menuLabels.add(e.video
                    ? "Video info" : "Details");
                if (e.video) {
                    for (GalleryViewer.ToolItem item
                            : host.positionTools(e, posMs)) {
                        menuLabels.add(item.label);
                    }
                    menuLabels.add("Audio track");
                    menuLabels.add("Subtitles");
                    menuLabels.add("Unlock rotation");
                }
                menuLabels.add("Share");
                menuLabels.add("Open");
                if (tools != null) {
                    for (GalleryViewer.ToolItem tool : tools) {
                        menuLabels.add(tool.label);
                    }
                }
                menuLabels.add("Delete");
                int widthPx = Ui.menuWidthPx(a,
                    menuLabels.toArray(new String[0]),
                    true, false);
                card.measure(
                    View.MeasureSpec.makeMeasureSpec(widthPx,
                        View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,
                        View.MeasureSpec.UNSPECIFIED));
                int[] loc = new int[2];
                if (anchor != null) {
                    anchor.getLocationOnScreen(loc);
                }
                int menuH = Math.min(
                    card.getMeasuredHeight(),
                    Ui.menuMaxHeightPx(a));
                int[] place = Logic.menuPlacement(loc[0],
                    loc[1],
                    anchor == null ? 0 : anchor.getWidth(),
                    anchor == null ? 0 : anchor.getHeight(),
                    widthPx, menuH,
                    screenW, screenH, Ui.dp(a, 12),
                    Ui.dp(a, 6), true);
                window.setLayout(widthPx, menuH);
                window.setGravity(Gravity.TOP | Gravity.LEFT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.x = place[0];
                attrs.y = place[1];
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        private LinearLayout menuRow(String icon, String label,
                                     Runnable action) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 10), 0,
                Ui.dp(a, 10), 0);
            row.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, Logic.MENU_ROW_DP)));
            row.setContentDescription(label);
            row.setClickable(true);
            Ui.pressable(row);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                action.run();
            });
            row.addView(Ui.icon(a, icon,
                Logic.MENU_ICON_DP, CHROME_TEXT));
            row.addView(Ui.hSpacer(a, 12));
            TextView text = Ui.text(a, label,
                Logic.MENU_TEXT_SP, CHROME_TEXT, false);
            text.setSingleLine(true);
            row.addView(text);
            return row;
        }

        private void toggleRotationLock() {
            rotationLocked = !rotationLocked;
            try {
                if (rotationLocked) {
                    boolean landscape = a.getResources()
                        .getConfiguration().orientation
                        == android.content.res.Configuration
                            .ORIENTATION_LANDSCAPE;
                    a.setRequestedOrientation(landscape
                        ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                    a.toast("Rotation locked.");
                } else {
                    a.setRequestedOrientation(ActivityInfo
                        .SCREEN_ORIENTATION_UNSPECIFIED);
                    rotated = false;
                    a.toast("Rotation unlocked.");
                }
            } catch (Exception ignored) {}
        }

        private void cleanup() {
            if (closed) return;
            closed = true;
            Ui.PlaybackGuard.unregister(this);
            if (attached == this) attached = null;
            generation++;
            stageExecutor.shutdownNow();
            main.removeCallbacks(ticker);
            main.removeCallbacks(hideChromeLater);
            main.removeCallbacks(hideScrubPill);
            saveResume();
            stopVideo();
            if (engine != null) {
                engine.release();
                engine = null;
            }
            if (rotated || rotationLocked) {
                try {
                    a.setRequestedOrientation(
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                } catch (Exception ignored) {}
                rotated = false;
                rotationLocked = false;
            }
            restoreSystemBars();
            if (onClose != null) onClose.run();
        }
    }

    /** Real pinch / double-tap zoom + pan image stage. Swipe to
     *  the next item only at fit scale, like Gallery. */
    private static final class ZoomImageView extends ImageView {
        Runnable onTap;
        java.util.function.IntConsumer onSwipe;
        private final Matrix matrix = new Matrix();
        private final float[] values = new float[9];
        private float fitScale = 1f;
        private float scale = 1f;
        private Bitmap bitmap;
        private int contentW;
        private int contentH;
        private float downX, downY, lastX, lastY;
        private boolean moved = false;
        private final ScaleGestureDetector pinch;
        private final GestureDetector gestures;

        ZoomImageView(MainActivity a) {
            super(a);
            setScaleType(ScaleType.MATRIX);
            pinch = new ScaleGestureDetector(a,
                new ScaleGestureDetector
                    .SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(
                            ScaleGestureDetector detector) {
                        // Sharp original pixels: zoom may reach
                        // 1:1 even when fit is far below it.
                        float target = Math.max(fitScale,
                            Math.min(Math.max(fitScale * 5f, 1f),
                                scale * detector.getScaleFactor()));
                        float factor = target / scale;
                        matrix.postScale(factor, factor,
                            detector.getFocusX(),
                            detector.getFocusY());
                        scale = target;
                        clampPan();
                        setImageMatrix(matrix);
                        return true;
                    }
                });
            gestures = new GestureDetector(a,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDown(MotionEvent e) {
                        return true;
                    }
                    @Override public boolean onSingleTapConfirmed(
                            MotionEvent e) {
                        if (onTap != null) onTap.run();
                        return true;
                    }
                    @Override public boolean onDoubleTap(
                            MotionEvent e) {
                        toggleZoom(e.getX(), e.getY());
                        return true;
                    }
                });
        }

        boolean hasBitmap() { return bitmap != null; }

        void setBitmap(Bitmap bmp) {
            // Keep the user's zoom/pan when the original
            // replaces the preview placeholder.
            boolean keepView = bitmap != null
                && scale > fitScale * 1.05f;
            float oldRatio = fitScale > 0 ? scale / fitScale : 1f;
            bitmap = bmp;
            contentW = bmp == null ? 0 : bmp.getWidth();
            contentH = bmp == null ? 0 : bmp.getHeight();
            setImageBitmap(bmp);
            fit();
            if (keepView && oldRatio > 0) {
                float target = fitScale * oldRatio;
                float factor = scale > 0 ? target / scale : 1f;
                matrix.postScale(factor, factor,
                    getWidth() / 2f, getHeight() / 2f);
                scale = target;
                clampPan();
                setImageMatrix(matrix);
            }
        }

        /** Animated GIF: same fit/zoom maths, drawable
         *  frames instead of one bitmap. */
        void setAnimated(
                android.graphics.drawable.Drawable drawable) {
            bitmap = null;
            contentW = Math.max(1,
                drawable.getIntrinsicWidth());
            contentH = Math.max(1,
                drawable.getIntrinsicHeight());
            setImageDrawable(drawable);
            fit();
        }

        @Override protected void onSizeChanged(int w, int h,
                int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            if (contentW > 0) fit();
        }

        private void fit() {
            if (contentW <= 0 || contentH <= 0
                    || getWidth() == 0
                    || getHeight() == 0) return;
            fitScale = Math.min(
                getWidth() / (float) contentW,
                getHeight() / (float) contentH);
            scale = fitScale;
            matrix.reset();
            matrix.postScale(fitScale, fitScale);
            matrix.postTranslate(
                (getWidth() - contentW * fitScale) / 2f,
                (getHeight() - contentH * fitScale) / 2f);
            setImageMatrix(matrix);
        }

        private android.animation.ValueAnimator zoomAnim;

        private void toggleZoom(float x, float y) {
            if (contentW <= 0) return;
            float from = scale;
            float target = scale > fitScale * 1.05f
                ? fitScale : fitScale * 2.5f;
            if (zoomAnim != null) zoomAnim.cancel();
            // Soft Samsung zoom: scale eases around the tap
            // point frame by frame, never a hard jump.
            zoomAnim = android.animation.ValueAnimator
                .ofFloat(from, target);
            zoomAnim.setDuration(240);
            zoomAnim.setInterpolator(new android.view.animation
                .DecelerateInterpolator());
            final float[] last = {from};
            zoomAnim.addUpdateListener(anim -> {
                float now = (Float) anim.getAnimatedValue();
                if (last[0] > 0) {
                    matrix.postScale(now / last[0],
                        now / last[0], x, y);
                }
                scale = now;
                last[0] = now;
                clampPan();
                setImageMatrix(matrix);
            });
            zoomAnim.start();
        }

        private void clampPan() {
            if (contentW <= 0) return;
            matrix.getValues(values);
            float w = contentW * scale;
            float h = contentH * scale;
            float tx = values[Matrix.MTRANS_X];
            float ty = values[Matrix.MTRANS_Y];
            float wantX = w <= getWidth()
                ? (getWidth() - w) / 2f
                : Math.max(getWidth() - w, Math.min(0f, tx));
            float wantY = h <= getHeight()
                ? (getHeight() - h) / 2f
                : Math.max(getHeight() - h, Math.min(0f, ty));
            matrix.postTranslate(wantX - tx, wantY - ty);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            pinch.onTouchEvent(event);
            gestures.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = event.getX();
                    downY = lastY = event.getY();
                    moved = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (event.getPointerCount() == 1) {
                        float dx = event.getX() - lastX;
                        float dy = event.getY() - lastY;
                        if (Math.abs(event.getX() - downX) > 12
                                || Math.abs(event.getY() - downY)
                                    > 12) {
                            moved = true;
                        }
                        if (scale > fitScale * 1.05f && moved) {
                            matrix.postTranslate(dx, dy);
                            clampPan();
                            setImageMatrix(matrix);
                        }
                        lastX = event.getX();
                        lastY = event.getY();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    float totalDx = event.getX() - downX;
                    float totalDy = event.getY() - downY;
                    if (scale <= fitScale * 1.05f
                            && Math.abs(totalDx)
                                > getResources()
                                    .getDisplayMetrics().density * 70
                            && Math.abs(totalDx)
                                > Math.abs(totalDy) * 1.4f
                            && onSwipe != null) {
                        onSwipe.accept(totalDx < 0 ? 1 : -1);
                    }
                    break;
                default:
                    break;
            }
            return true;
        }
    }
}
