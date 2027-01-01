package com.zyro.compress;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.StatFs;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 07 Video Merger screen: timeline cards with real
 * thumbnails, drag reorder plus 48dp arrows, output size /
 * aspect and fit choice, total length and labelled size
 * estimate, join-point preview, retained order/settings/
 * scroll, sticky Merge bar. Audio Merger keeps its own
 * screen in Screens.mergeList, untouched.
 */
final class VideoMergeScreen {
    private VideoMergeScreen() {}

    static final class State {
        List<Uri> uris = new ArrayList<>();
        List<VideoMergeEngine.ClipProbe> probes;
        int canvas = Logic.MERGE_CANVAS_AUTO;
        int fit = Logic.MERGE_FIT_BLUR;
        int scrollY = 0;
        boolean probing = false;
    }

    private static State retained;
    private static float dragStartY = -1;

    static void show(MainActivity a, List<Uri> initial) {
        State state;
        if (retained != null && initial != null
                && retained.uris.equals(initial)) {
            state = retained;
        } else {
            state = new State();
            if (initial != null) state.uris.addAll(initial);
            retained = state;
            PresetsScreen.applyDefault(a, "videoMerger",
                preset -> applyPreset(a, state, preset));
        }
        build(a, state);
    }

    private static void rebuild(MainActivity a, State state) {
        build(a, state);
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("canvas", String.valueOf(state.canvas));
        v.put("fit", String.valueOf(state.fit));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.canvas = p.getInt("canvas", state.canvas);
        state.fit = p.getInt("fit", state.fit);
    }


    private static void build(MainActivity a, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Video Merger",
            () -> a.goBack()));

        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "videoMerger",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        if (state.probes == null && !state.probing) {
            state.probing = true;
            List<Uri> snapshot = new ArrayList<>(state.uris);
            a.thumbExecutor.execute(() -> {
                List<VideoMergeEngine.ClipProbe> probes =
                    VideoMergeEngine.probeAll(a, snapshot);
                a.main.post(() -> {
                    state.probing = false;
                    if (retained == state
                            && state.uris.equals(snapshot)) {
                        state.probes = probes;
                        rebuild(a, state);
                    }
                });
            });
        }

        VideoMergeEngine.Plan plan = state.probes == null
            ? null : VideoMergeEngine.plan(state.probes,
                state.canvas);
        long[] durations = new long[state.uris.size()];
        if (state.probes != null) {
            for (int i = 0; i < durations.length
                    && i < state.probes.size(); i++) {
                durations[i] = state.probes.get(i).durationMs;
            }
        }
        long[] joins = Logic.mergeJoinPointsMs(durations);

        // Output size / aspect choice.
        col.addView(sectionLabel(a, "Output size"));
        HorizontalScrollView canvasScroll =
            new HorizontalScrollView(a);
        canvasScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout canvasRow = Ui.row(a);
        int[] choices = {Logic.MERGE_CANVAS_AUTO,
            Logic.MERGE_CANVAS_FIRST, Logic.MERGE_CANVAS_WIDE,
            Logic.MERGE_CANVAS_TALL, Logic.MERGE_CANVAS_SQUARE,
            Logic.MERGE_CANVAS_HD};
        for (int choice : choices) {
            canvasRow.addView(Ui.chip(a, a.palette,
                Logic.mergeCanvasLabel(choice),
                state.canvas == choice, v -> {
                    state.canvas = choice;
                    rebuild(a, state);
                }));
        }
        canvasScroll.addView(canvasRow);
        col.addView(canvasScroll);
        col.addView(Ui.spacer(a, 12));

        col.addView(sectionLabel(a, "Fit clips"));
        LinearLayout fitRow = Ui.row(a);
        fitRow.addView(Ui.chip(a, a.palette, "Blurred fill",
            state.fit == Logic.MERGE_FIT_BLUR, v -> {
                state.fit = Logic.MERGE_FIT_BLUR;
                rebuild(a, state);
            }));
        fitRow.addView(Ui.chip(a, a.palette, "Bars",
            state.fit == Logic.MERGE_FIT_BARS, v -> {
                state.fit = Logic.MERGE_FIT_BARS;
                rebuild(a, state);
            }));
        col.addView(fitRow);
        col.addView(Ui.spacer(a, 8));
        col.addView(Ui.text(a,
            "Whole clip stays visible. Nothing is cropped.",
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 18));

        col.addView(sectionLabel(a,
            state.uris.size() + " clips in order"));
        LinearLayout cards = Ui.column(a);
        for (int i = 0; i < state.uris.size(); i++) {
            LinearLayout unit = Ui.column(a);
            unit.setTag(i);
            unit.addView(clipCard(a, state, cards, unit, i));
            if (i < joins.length) {
                unit.addView(joinRow(a, state, i, joins[i]));
            }
            cards.addView(unit);
        }
        col.addView(cards);
        col.addView(Ui.spacer(a, 14));

        TextView add = Ui.text(a, "Add videos", 15,
            a.palette.text, true);
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(Ui.dp(a, 48));
        add.setBackground(Ui.cardSurface(a, a.palette, 999));
        Ui.ripple(add, a.palette, 999);
        add.setContentDescription("Add videos");
        add.setOnClickListener(v -> {
            a.hapticTick(v);
            Screens.openPickerVideo(a, "Video Merger", true,
                picked -> {
                    state.uris.addAll(picked);
                    state.probes = null;
                    rebuild(a, state);
                });
        });
        col.addView(add);
        col.addView(Ui.spacer(a, 14));

        if (plan != null) {
            col.addView(planCard(a, state, plan));
        } else {
            col.addView(Ui.text(a, "Reading clips...",
                13.5f, a.palette.muted, false));
        }

        page.addView(scroll);
        page.addView(bottomBar(a, state, plan));
        a.enterSubScreen("VideoMerger",
            () -> rebuild(a, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    private static TextView sectionLabel(MainActivity a,
                                         String text) {
        TextView label = Ui.text(a, text, 14.5f,
            a.palette.text, true);
        label.setPadding(0, 0, 0, Ui.dp(a, 8));
        return label;
    }

    private static View clipCard(MainActivity a, State state,
            LinearLayout cards, View unit, int index) {
        Uri uri = state.uris.get(index);
        VideoMergeEngine.ClipProbe probe =
            state.probes != null && index < state.probes.size()
                ? state.probes.get(index) : null;
        LinearLayout card = Ui.row(a);
        card.setTag(index);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 4), Ui.dp(a, 8),
            Ui.dp(a, 4), Ui.dp(a, 8));
        card.setMinimumHeight(Ui.dp(a, 104));

        // Drag handle, full 48dp.
        FrameLayout handle = new FrameLayout(a);
        handle.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 96)));
        handle.setContentDescription("Drag clip " + (index + 1)
            + " to reorder");
        Ui.IconView grip = Ui.icon(a, "menu", 22,
            a.palette.muted);
        handle.addView(grip, new FrameLayout.LayoutParams(
            Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
        handle.setOnTouchListener(
            (v, e) -> dragCard(a, state, cards, unit, e));
        card.addView(handle);

        // Real thumbnail with duration badge.
        FrameLayout thumbBox = new FrameLayout(a);
        thumbBox.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, 54)));
        ImageView thumb = new ImageView(a);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(Ui.solid(a, a.palette.chip, 12));
        thumb.setTag(uri.toString());
        thumbBox.addView(thumb, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        if (probe != null && probe.durationMs > 0) {
            TextView badge = Ui.text(a,
                Logic.formatDuration(probe.durationMs), 10,
                Color.WHITE, true);
            badge.setBackground(Ui.solid(a, 0x99000000, 999));
            badge.setPadding(Ui.dp(a, 6), Ui.dp(a, 2),
                Ui.dp(a, 6), Ui.dp(a, 2));
            FrameLayout.LayoutParams bp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.END);
            bp.setMargins(0, 0, Ui.dp(a, 4), Ui.dp(a, 4));
            thumbBox.addView(badge, bp);
        }
        card.addView(thumbBox);
        a.thumbExecutor.execute(() -> {
            Bitmap bmp = Store.thumbnail(a, uri);
            if (bmp == null) return;
            a.main.post(() -> {
                if (uri.toString().equals(thumb.getTag())
                        && thumb.isAttachedToWindow()) {
                    thumb.setImageBitmap(bmp);
                }
            });
        });
        card.addView(Ui.hSpacer(a, 10));

        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String name = probe != null && probe.name != null
            ? probe.name : uri.getLastPathSegment();
        TextView title = Ui.text(a,
            (index + 1) + ". " + name, 13.5f,
            a.palette.text, false);
        title.setMaxLines(2);
        title.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        String meta;
        if (probe == null) {
            meta = "Reading...";
        } else if (probe.error != null) {
            meta = probe.error;
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append(probe.width).append("x")
                .append(probe.height);
            if (probe.fps > 0) {
                sb.append(" · ").append(probe.fps)
                    .append("fps");
            }
            sb.append(" · ")
                .append(Logic.codecLabel(probe.videoMime));
            sb.append(" · ")
                .append(Logic.formatBytes(probe.sizeBytes));
            if (probe.hdr) sb.append(" · HDR");
            if (!probe.hasAudio) sb.append(" · No audio");
            int dupes = 0;
            for (Uri u : state.uris) {
                if (u.equals(uri)) dupes++;
            }
            if (dupes > 1) sb.append(" · Same clip again");
            meta = sb.toString();
        }
        TextView metaView = Ui.text(a, meta, 12,
            probe != null && probe.error != null
                ? 0xFFD92D20 : a.palette.muted, false);
        texts.addView(metaView);
        card.addView(texts);

        // Stacked 48dp arrows + remove, accessibility path.
        LinearLayout actions = Ui.column(a);
        actions.addView(arrowButton(a, state, index, -1));
        actions.addView(arrowButton(a, state, index, 1));
        card.addView(actions);
        FrameLayout remove = new FrameLayout(a);
        remove.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 48)));
        remove.setContentDescription(
            "Remove clip " + (index + 1));
        Ui.IconView x = Ui.icon(a, "x", 20, a.palette.muted);
        remove.addView(x, new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
        Ui.ripple(remove, a.palette, 999);
        remove.setOnClickListener(v -> {
            a.hapticTick(v);
            state.uris.remove(index);
            state.probes = null;
            rebuild(a, state);
        });
        card.addView(remove);
        return card;
    }

    private static View arrowButton(MainActivity a, State state,
                                    int index, int dir) {
        FrameLayout btn = new FrameLayout(a);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 48)));
        boolean enabled = dir < 0
            ? index > 0 : index < state.uris.size() - 1;
        btn.setContentDescription((dir < 0 ? "Move clip "
            : "Move clip ") + (index + 1)
            + (dir < 0 ? " up" : " down"));
        Ui.IconView icon = Ui.icon(a, "chevron", 22,
            enabled ? a.palette.text : a.palette.muted);
        icon.setRotation(dir < 0 ? 270 : 90);
        icon.setAlpha(enabled ? 1f : 0.35f);
        btn.addView(icon, new FrameLayout.LayoutParams(
            Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
        Ui.ripple(btn, a.palette, 999);
        btn.setOnClickListener(v -> {
            int target = index + dir;
            if (target < 0 || target >= state.uris.size()) {
                return;
            }
            a.hapticTick(v);
            moveClip(state, index, target);
            rebuild(a, state);
        });
        return btn;
    }

    private static void moveClip(State state, int from, int to) {
        Uri moved = state.uris.remove(from);
        state.uris.add(to, moved);
        if (state.probes != null
                && state.probes.size() == state.uris.size()) {
            VideoMergeEngine.ClipProbe p =
                state.probes.remove(from);
            state.probes.add(to, p);
        }
    }

    /** Drag with live unit reorder: the dragged unit follows
     *  the finger and swaps slots as it crosses neighbours,
     *  as many as needed in one drag. Order syncs to state
     *  on release; scroll position is retained. */
    private static boolean dragCard(MainActivity a, State state,
            LinearLayout cards, View unit, MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                cards.requestDisallowInterceptTouchEvent(true);
                dragStartY = e.getRawY();
                unit.setElevation(Ui.dp(a, 6));
                unit.bringToFront();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (dragStartY < 0) return true;
                float dy = e.getRawY() - dragStartY;
                unit.setTranslationY(dy);
                int index = cards.indexOfChild(unit);
                float center = unit.getTop() + dy
                    + unit.getHeight() / 2f;
                for (int i = 0; i < cards.getChildCount(); i++) {
                    if (i == index) continue;
                    View other = cards.getChildAt(i);
                    float otherCenter = other.getTop()
                        + other.getHeight() / 2f;
                    boolean crossed = index < i
                        ? center > otherCenter
                        : center < otherCenter;
                    if (crossed) {
                        cards.removeView(unit);
                        cards.addView(unit, i);
                        // Rest in the new slot; the finger
                        // drags on from here.
                        dragStartY = e.getRawY();
                        unit.setTranslationY(0);
                        a.hapticTick(unit);
                        break;
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                dragStartY = -1;
                unit.setTranslationY(0);
                unit.setElevation(0);
                // Sync state order from unit tags.
                List<Uri> ordered = new ArrayList<>();
                List<VideoMergeEngine.ClipProbe> orderedProbes =
                    state.probes == null ? null
                        : new ArrayList<>();
                for (int i = 0; i < cards.getChildCount(); i++) {
                    int at = (Integer) cards.getChildAt(i)
                        .getTag();
                    ordered.add(state.uris.get(at));
                    if (orderedProbes != null) {
                        orderedProbes.add(state.probes.get(at));
                    }
                }
                state.uris = ordered;
                state.probes = orderedProbes;
                rebuild(a, state);
                return true;
            }
            default:
                return false;
        }
    }

    private static View joinRow(MainActivity a, State state,
                                int index, long joinMs) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, 48));
        row.setPadding(Ui.dp(a, 56), 0, Ui.dp(a, 8), 0);
        TextView label = Ui.text(a, "Join at "
            + Logic.formatDuration(joinMs)
            + " · Preview join", 12.5f, Ui.ACCENT, true);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);
        Ui.IconView chev = Ui.icon(a, "chevron", 18,
            a.palette.muted);
        row.addView(chev, new LinearLayout.LayoutParams(
            Ui.dp(a, 18), Ui.dp(a, 18)));
        row.setContentDescription("Preview join after clip "
            + (index + 1) + " at "
            + Logic.formatDuration(joinMs));
        Ui.ripple(row, a.palette, 12);
        row.setOnClickListener(v -> {
            a.hapticTick(v);
            joinPreview(a, state, index, joinMs);
        });
        return row;
    }

    /** Real last frame of clip N beside first frame of N+1. */
    private static void joinPreview(MainActivity a, State state,
                                    int index, long joinMs) {
        if (state.probes == null
                || index + 1 >= state.probes.size()) return;
        VideoMergeEngine.ClipProbe before =
            state.probes.get(index);
        VideoMergeEngine.ClipProbe after =
            state.probes.get(index + 1);
        Dialog dialog = new Dialog(a);
        LinearLayout box = Ui.column(a);
        box.setBackground(Ui.cardSurface(a, a.palette, 24));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 20),
            Ui.dp(a, 20), Ui.dp(a, 20));
        box.addView(Ui.text(a, "Join at "
            + Logic.formatDuration(joinMs), 17,
            a.palette.text, true));
        box.addView(Ui.spacer(a, 6));
        box.addView(Ui.text(a,
            "End of clip " + (index + 1) + " and start of clip "
                + (index + 2) + ", fitted to the output size.",
            13, a.palette.muted, false));
        box.addView(Ui.spacer(a, 14));
        LinearLayout frames = Ui.row(a);
        ImageView left = frameView(a);
        ImageView right = frameView(a);
        frames.addView(left, new LinearLayout.LayoutParams(0,
            Ui.dp(a, 110), 1f));
        frames.addView(Ui.hSpacer(a, 8));
        frames.addView(right, new LinearLayout.LayoutParams(0,
            Ui.dp(a, 110), 1f));
        box.addView(frames);
        box.addView(Ui.spacer(a, 14));
        TextView close = Ui.text(a, "Close", 15,
            Color.WHITE, true);
        close.setGravity(Gravity.CENTER);
        close.setMinHeight(Ui.dp(a, 48));
        close.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 999));
        Ui.ripple(close, a.palette, 999);
        close.setOnClickListener(v -> dialog.dismiss());
        box.addView(close);
        dialog.setContentView(box);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(
                    Color.TRANSPARENT));
        }
        dialog.show();
        loadFrame(a, left, before.uri,
            Math.max(0, before.durationMs - 500));
        loadFrame(a, right, after.uri, 0);
    }

    private static ImageView frameView(MainActivity a) {
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(Ui.solid(a, a.palette.chip, 14));
        return img;
    }

    private static void loadFrame(MainActivity a, ImageView img,
                                  Uri uri, long atMs) {
        a.thumbExecutor.execute(() -> {
            Bitmap bmp = null;
            MediaMetadataRetriever r =
                new MediaMetadataRetriever();
            try {
                r.setDataSource(a, uri);
                bmp = r.getFrameAtTime(atMs * 1000,
                    MediaMetadataRetriever.OPTION_CLOSEST);
            } catch (Exception ignored) {
            } finally {
                try { r.release(); } catch (Exception ignored) {}
            }
            Bitmap frame = bmp;
            if (frame != null) {
                a.main.post(() -> {
                    if (img.isAttachedToWindow()) {
                        img.setImageBitmap(frame);
                    }
                });
            }
        });
    }

    private static View planCard(MainActivity a, State state,
            VideoMergeEngine.Plan plan) {
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        StringBuilder sb = new StringBuilder();
        sb.append("Output ").append(plan.outWidth).append("x")
            .append(plan.outHeight).append(" · ")
            .append(plan.fps).append("fps");
        if (plan.anyAudio) {
            sb.append(" · AAC ").append(plan.sampleRate / 1000)
                .append("kHz");
        } else {
            sb.append(" · No audio");
        }
        sb.append("\nTotal length ")
            .append(Logic.formatDuration(plan.totalMs));
        if (plan.estimateBytes > 0) {
            sb.append(" · About ")
                .append(Logic.formatBytes(plan.estimateBytes))
                .append(" (estimate)");
        }
        card.addView(Ui.text(a, sb.toString(), 13.5f,
            a.palette.text, false));
        String mode = plan.fastJoin()
            ? "Fast join: clips are identical, copied without "
                + "re-encoding. Original quality kept."
            : "Re-encode: " + plan.fastBlocker;
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a, mode, 12.5f,
            a.palette.muted, false));
        if (plan.silenceNeeded) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "Silence will be added where a clip has no "
                    + "audio, so sound stays in sync.",
                12.5f, a.palette.muted, false));
        }
        if (plan.anyHdr && !plan.allHdr) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "HDR clips will be converted to standard "
                    + "colour to match the rest.",
                12.5f, a.palette.muted, false));
        } else if (plan.allHdr) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a, "HDR will be kept.",
                12.5f, a.palette.muted, false));
        }
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            "Clean joins keep every frame. No crossfade.",
            12.5f, a.palette.muted, false));
        return card;
    }

    private static View bottomBar(MainActivity a, State state,
            VideoMergeEngine.Plan plan) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        String reason = null;
        if (state.uris.size() < 2) {
            reason = "Pick at least 2 videos";
        } else if (state.probes == null) {
            reason = "Reading clips...";
        } else {
            for (VideoMergeEngine.ClipProbe p : state.probes) {
                if (p.error != null) { reason = p.error; break; }
            }
        }
        TextView summary = Ui.text(a, plan == null
            ? state.uris.size() + " clips"
            : Logic.formatDuration(plan.totalMs)
                + (plan.estimateBytes > 0
                    ? " · About " + Logic.formatBytes(
                        plan.estimateBytes) : ""),
            13, a.palette.muted, false);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        TextView merge = Ui.text(a, "Merge videos", 15.5f,
            Color.WHITE, true);
        merge.setGravity(Gravity.CENTER);
        merge.setMinHeight(Ui.dp(a, 52));
        merge.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        merge.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(merge, a.palette, 999);
        merge.setContentDescription(reason == null
            ? "Merge videos" : reason);
        final String blockReason = reason;
        merge.setOnClickListener(v -> {
            if (blockReason != null) {
                a.toast(blockReason);
                return;
            }
            a.hapticTick(v);
            startMerge(a, state, plan);
        });
        bar.addView(merge);
        return bar;
    }

    private static void startMerge(MainActivity a, State state,
            VideoMergeEngine.Plan plan) {
        long totalBytes = 0;
        for (VideoMergeEngine.ClipProbe p : state.probes) {
            totalBytes += Math.max(0, p.sizeBytes);
        }
        // Free-space check before starting, clear message.
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            long need = Math.max(plan.estimateBytes,
                totalBytes / 2);
            if (need > 0 && free < need * 2) {
                a.toast("Not enough free space. Free up about "
                    + Logic.formatBytes(need * 2)
                    + " and try again.");
                return;
            }
        } catch (Exception ignored) {}
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = state.uris.get(0);
        spec.mergeInputs = new ArrayList<>(state.uris);
        spec.mergeCanvas = state.canvas;
        spec.mergeFit = state.fit;
        spec.targetWidth = plan.outWidth;
        spec.targetHeight = plan.outHeight;
        spec.frameRate = plan.fps;
        spec.h265 = plan.h265;
        spec.videoBitrate = plan.videoBitrate;
        spec.audioBitrate = plan.audioBitrate;
        Store.VideoInfo info = new Store.VideoInfo(
            state.uris.get(0),
            state.uris.size() + " videos",
            totalBytes, plan.totalMs,
            plan.outWidth, plan.outHeight, plan.videoBitrate,
            plan.fps, plan.h265 ? "video/hevc" : "video/avc");
        String outputName = "MergedVideo_"
            + System.currentTimeMillis() + ".mp4";
        a.executeJob(spec, info, "Video Merger", outputName,
            null, false, new MainActivity.JobCallback() {
                @Override public void onDone(
                        MainActivity.ResultData data) {
                    Screens.result(a, data);
                }
                @Override public void onError(String msg) {
                    rebuild(a, state);
                }
            });
    }
}
