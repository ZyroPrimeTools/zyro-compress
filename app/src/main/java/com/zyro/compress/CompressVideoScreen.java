package com.zyro.compress;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool 01 A1: Compress Video, rebuilt inside to the owner
 * video frames, in Zyro's own blue / dark + white style.
 *
 * Flow: empty (big soft circle, gear, saved line) -> picker
 * bottom sheet (Videos | Collections, grid, Preview, Done)
 * -> setup (Original vs Estimated, Presets | Video | Audio,
 * Start Compression pill always at the bottom) -> progress
 * (measured MB so far, red Cancel) -> complete (Share,
 * Saved, Delete Original with real consent, Compress
 * Another). No faltu lines, 48dp targets.
 *
 * Every control is real and shares one Logic.A1Plan with the
 * estimate card: presets, target chips (exact, never above,
 * through the existing calibration job path), advanced
 * slider, H.264/H.265, resolution, framerate, remove audio,
 * audio bitrate and volume gain (Engine.VolumeProcessor).
 */
final class CompressVideoScreen {
    private CompressVideoScreen() {}

    static final class State {
        Store.VideoInfo info;
        int tab = 0; // 0 Presets 1 Video 2 Audio
        int preset = Logic.A1_PRESET_MEDIUM;
        int targetChip = -1;
        int slider = 1; // Less / Balanced / Higher
        boolean h265;
        int resolutionChoice = 1;
        int fpsChoice = 2;
        int audioChoice = 0; // Original
        boolean removeAudio;
        int volumePercent = 100;
        String error;
        boolean running;
        long runningEstimate;
        MainActivity.ResultData result;
        boolean originalDeleted;
        boolean deleteBusy;
        Bitmap thumbCache;
        String thumbCacheUri;
    }

    private static State state;
    private static final java.util.LinkedHashMap<String, Bitmap>
        THUMB_CACHE = new java.util.LinkedHashMap<String, Bitmap>(
            64, 0.75f, true) {
            @Override protected boolean removeEldestEntry(
                    Map.Entry<String, Bitmap> eldest) {
                return size() > 90;
            }
        };

    private static State stateFor(MainActivity a,
                                  Store.VideoInfo info) {
        if (state == null || state.info == null || info == null
                || state.info.uri == null || info.uri == null
                || !state.info.uri.equals(info.uri)) {
            state = new State();
            state.h265 = a.prefs.h265()
                && CompressVideoEngine.h265Offered();
        }
        if (info != null) state.info = info;
        return state;
    }

    // ------------------------------------------------------ empty

    static void showEmpty(MainActivity a) {
        State s = stateFor(a, null);
        if (s.running && a.jobRunning) {
            showProgress(a, s);
            return;
        }
        s.result = null;
        s.error = null;
        LinearLayout page = Ui.column(a);
        page.addView(header(a, true));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(Ui.spacer(a, 72));

        FrameLayout circle = new FrameLayout(a);
        int circleDp = 168;
        circle.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, circleDp), Ui.dp(a, circleDp)));
        GradientDrawable soft = new GradientDrawable();
        soft.setShape(GradientDrawable.OVAL);
        soft.setColor(a.palette.dark ? 0xFF1B2A52 : 0xFFDCEBFF);
        circle.setBackground(soft);
        TextView plus = Ui.text(a, "+", 72,
            Ui.SELECTION_BLUE, false);
        plus.setGravity(Gravity.CENTER);
        plus.setIncludeFontPadding(false);
        circle.addView(plus, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        circle.setContentDescription("Select a video to compress");
        Ui.ripple(circle, a.palette, 999);
        Ui.pressable(circle);
        circle.setClickable(true);
        circle.setOnClickListener(v -> {
            a.haptic(v);
            showPicker(a);
        });
        col.addView(circle);
        col.addView(Ui.spacer(a, 28));
        TextView title = Ui.text(a, "Select a video to compress",
            19, a.palette.text, true);
        title.setGravity(Gravity.CENTER);
        title.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        Ui.pressable(title);
        title.setOnClickListener(v -> showPicker(a));
        col.addView(title);

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        TextView footer = Ui.text(a, savedLine(a), 12.5f,
            a.palette.muted, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 18));
        page.addView(footer);
        a.enterSubScreen("CompressVideoA1:empty",
            () -> showEmpty(a));
        a.setScreen(page);
    }

    private static String savedLine(MainActivity a) {
        try {
            long saved = 0;
            for (Store.HistoryEntry e : HistoryStore.load(a)) {
                if (e != null && e.inputBytes > 0
                        && e.outputBytes > 0) {
                    saved += e.inputBytes - e.outputBytes;
                }
            }
            if (saved > 0) {
                return "You saved " + Logic.formatBytes(saved)
                    + " so far";
            }
        } catch (Exception ignored) {}
        return "Compressed videos are saved to "
            + a.prefs.saveFolder() + "/ZyroCompress";
    }

    /** Centre title, back left (setup) or empty slot, gear
     *  right, exactly the frame header. */
    private static View header(MainActivity a, boolean empty) {
        FrameLayout bar = new FrameLayout(a);
        bar.setPadding(Ui.dp(a, 8), Ui.dp(a, 8),
            Ui.dp(a, 8), Ui.dp(a, 4));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!empty) {
            Ui.BackButton back = new Ui.BackButton(a, a.palette);
            Ui.foregroundRipple(back, 999);
            Ui.pressable(back);
            back.setOnClickListener(v -> {
                a.hapticTick(v);
                showEmpty(a);
            });
            FrameLayout.LayoutParams backLp =
                new FrameLayout.LayoutParams(
                    Ui.dp(a, 48), Ui.dp(a, 48));
            backLp.gravity = Gravity.START
                | Gravity.CENTER_VERTICAL;
            bar.addView(back, backLp);
        }
        TextView title = Ui.text(a, "Compress Video", 19,
            a.palette.text, true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        FrameLayout.LayoutParams titleLp =
            new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 48));
        titleLp.setMargins(Ui.dp(a, 56), 0, Ui.dp(a, 56), 0);
        bar.addView(title, titleLp);
        FrameLayout gear = Ui.iconAction(a, a.palette,
            "settings", "Settings", a.palette.muted,
            v -> Screens.openSettings(a));
        FrameLayout.LayoutParams gearLp =
            new FrameLayout.LayoutParams(
                Ui.dp(a, 48), Ui.dp(a, 48));
        gearLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        bar.addView(gear, gearLp);
        return bar;
    }

    // ----------------------------------------------------- picker

    static void showPicker(MainActivity a) {
        if (!a.hasScanPermission()) {
            LinearLayout body = Ui.column(a);
            body.addView(Ui.text(a,
                "Allow video access to choose from your "
                    + "videos here, or pick a file instead.",
                13.5f, a.palette.muted, false));
            body.addView(Ui.spacer(a, 14));
            body.addView(Ui.primaryButton(a, "Allow access",
                v -> a.requestScanPermission(() -> {
                    if (a.hasScanPermission()) showPicker(a);
                    else a.toast("Video access was not allowed.");
                })));
            body.addView(Ui.spacer(a, 10));
            TextView files = Ui.tonalButtonFull(a, a.palette,
                "Choose from files", v -> a.pickVideoInfo(
                    info -> show(a, info)));
            body.addView(files);
            Screens.sheetDialog(a, "Select a video", body,
                "Close", null);
            return;
        }
        Picker picker = new Picker(a);
        picker.show();
    }

    private static final class Picker {
        final MainActivity a;
        Dialog dialog;
        LinearLayout body;
        LinearLayout bottomBar;
        TextView countText;
        TextView previewBtn;
        TextView doneBtn;
        List<MediaRepository.Row> rows = new ArrayList<>();
        MediaRepository.Row selected;
        boolean collectionsTab;
        String collectionFilter;
        int shown = 90;
        boolean loading = true;
        boolean loadComplete = true;
        int generation;
        final java.util.Map<String, FrameLayout> cells =
            new java.util.HashMap<>();
        LinearLayout segmentedBar;
        FrameLayout clearBtn;

        Picker(MainActivity a) { this.a = a; }

        void show() {
            dialog = new Dialog(a);
            dialog.setCancelable(true);
            LinearLayout sheet = Ui.column(a);
            sheet.setBackground(Ui.sheetSurface(a, a.palette));
            sheet.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
                Ui.dp(a, 16), Ui.dp(a, 12));
            View handle = new View(a);
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setColor(a.palette.cardBorder);
            handleBg.setCornerRadius(Ui.dp(a, 999));
            handle.setBackground(handleBg);
            LinearLayout.LayoutParams handleLp =
                new LinearLayout.LayoutParams(
                    Ui.dp(a, 40), Ui.dp(a, 4));
            handleLp.gravity = Gravity.CENTER_HORIZONTAL;
            sheet.addView(handle, handleLp);
            sheet.addView(Ui.spacer(a, 12));
            segmentedBar = (LinearLayout) segmented();
            sheet.addView(segmentedBar);
            sheet.addView(Ui.spacer(a, 12));
            body = Ui.column(a);
            ScrollView scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            int heightDp = Math.round(a.getResources()
                .getDisplayMetrics().heightPixels
                / a.getResources().getDisplayMetrics().density
                * 0.58f);
            scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, Math.max(280, heightDp))));
            scroll.addView(body);
            sheet.addView(scroll);
            sheet.addView(Ui.spacer(a, 10));
            bottomBar = bottomBar();
            sheet.addView(bottomBar);
            dialog.setContentView(sheet);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                dialog.getWindow().setGravity(Gravity.BOTTOM);
                android.view.WindowManager.LayoutParams attrs =
                    dialog.getWindow().getAttributes();
                attrs.dimAmount = Logic.SHEET_DIM;
                // No window animation: default fade/scale read
                // as ghost/double over the empty screen.
                attrs.windowAnimations = 0;
                dialog.getWindow().setAttributes(attrs);
                dialog.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams
                        .FLAG_DIM_BEHIND);
            }
            dialog.show();
            load();
        }

        View segmented() {
            LinearLayout seg = Ui.row(a);
            seg.setBackground(Ui.glass(a, a.palette, 999));
            seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4),
                Ui.dp(a, 4), Ui.dp(a, 4));
            String[] names = {"Videos", "Collections"};
            for (int i = 0; i < names.length; i++) {
                final boolean collections = i == 1;
                boolean sel = collectionsTab == collections;
                TextView tab = Ui.text(a, names[i], 14,
                    sel ? Color.WHITE : a.palette.muted, true);
                tab.setGravity(Gravity.CENTER);
                if (sel) {
                    tab.setBackground(Ui.solid(a,
                        Ui.SELECTION_BLUE, 999));
                }
                tab.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
                tab.setContentDescription(names[i] + " tab");
                Ui.pressable(tab);
                tab.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (collectionsTab == collections) return;
                    collectionsTab = collections;
                    shown = 90;
                    rebuild();
                });
                seg.addView(tab);
            }
            return seg;
        }

        LinearLayout bottomBar() {
            LinearLayout bar = Ui.row(a);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout clear = clearBtn = Ui.iconAction(a, a.palette,
                "close", "Clear selection", a.palette.muted,
                v -> {
                    MediaRepository.Row old = selected;
                    selected = null;
                    paintSelection(old, null);
                });
            bar.addView(clear);
            countText = Ui.text(a, "0 selected", 13.5f,
                a.palette.muted, true);
            countText.setLayoutParams(
                new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bar.addView(countText);
            previewBtn = Ui.tonalButton(a, a.palette, "Preview",
                v -> preview());
            bar.addView(previewBtn);
            bar.addView(Ui.hSpacer(a, 10));
            doneBtn = Ui.text(a, "Done", 15, Color.WHITE, true);
            doneBtn.setGravity(Gravity.CENTER);
            doneBtn.setBackground(Ui.solid(a,
                Ui.SELECTION_BLUE, 999));
            doneBtn.setPadding(Ui.dp(a, 24), 0,
                Ui.dp(a, 24), 0);
            doneBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(a, Ui.TOUCH_MIN)));
            Ui.ripple(doneBtn, a.palette, 999);
            Ui.pressable(doneBtn);
            doneBtn.setOnClickListener(v -> done());
            bar.addView(doneBtn);
            return bar;
        }

        void load() {
            final int gen = ++generation;
            loading = true;
            rebuild();
            a.thumbExecutor.execute(() -> {
                List<MediaRepository.Row> found =
                    new ArrayList<>();
                MediaRepository.LoadResult result;
                try {
                    result = MediaRepository.loadKindEx(a,
                        MediaRepository.KIND_VIDEO,
                        row -> {
                            if (row != null && row.uri != null
                                    && row.durationMs > 0) {
                                found.add(row);
                            }
                        }, null, null);
                } catch (Exception e) {
                    result = new MediaRepository.LoadResult();
                    result.complete = false;
                }
                final boolean complete = result.complete;
                a.main.post(() -> {
                    if (gen != generation || dialog == null
                            || !dialog.isShowing()) return;
                    rows = found;
                    loading = false;
                    loadComplete = complete;
                    rebuild();
                });
            });
        }

        List<MediaRepository.Row> visibleRows() {
            if (collectionFilter == null) return rows;
            List<MediaRepository.Row> out = new ArrayList<>();
            for (MediaRepository.Row row : rows) {
                if (collectionFilter.equals(
                        Logic.a1CollectionLabel(row.bucket,
                            row.relPath))) {
                    out.add(row);
                }
            }
            return out;
        }

        void rebuild() {
            if (body == null) return;
            // Segmented repaint in place: replacing the view
            // mid-tap painted old+new tabs together (ghost).
            paintSegmented();
            cells.clear();
            body.removeAllViews();
            if (a.isPartialScanAccess()) {
                body.addView(Ui.text(a,
                    "Showing only the videos you allowed.",
                    12.5f, a.palette.muted, false));
                body.addView(Ui.spacer(a, 10));
            }
            if (loading) {
                TextView loadingText = Ui.text(a,
                    "Loading videos...", 14, a.palette.muted,
                    false);
                loadingText.setGravity(Gravity.CENTER);
                loadingText.setPadding(0, Ui.dp(a, 40), 0,
                    Ui.dp(a, 40));
                body.addView(loadingText);
            } else if (collectionsTab) {
                rebuildCollections();
            } else {
                rebuildGrid();
            }
            updateBottomBar();
        }

        void paintSegmented() {
            if (segmentedBar == null) return;
            for (int i = 0; i < segmentedBar.getChildCount(); i++) {
                View child = segmentedBar.getChildAt(i);
                if (!(child instanceof TextView)) continue;
                boolean sel = collectionsTab == (i == 1);
                TextView tab = (TextView) child;
                tab.setTextColor(sel ? Color.WHITE
                    : a.palette.muted);
                tab.setBackground(sel
                    ? Ui.solid(a, Ui.SELECTION_BLUE, 999) : null);
            }
            updateBottomBar();
        }

        void updateBottomBar() {
            boolean has = selected != null;
            if (countText != null) {
                countText.setText(has ? "1 selected"
                    : "0 selected");
            }
            if (previewBtn != null) {
                previewBtn.setEnabled(has);
                previewBtn.setClickable(has);
                previewBtn.setAlpha(has ? 1f : 0.4f);
            }
            if (clearBtn != null) {
                clearBtn.setEnabled(has);
                clearBtn.setClickable(has);
                clearBtn.setAlpha(has ? 1f : 0.4f);
            }
            if (doneBtn != null) {
                doneBtn.setEnabled(has);
                doneBtn.setClickable(has);
                doneBtn.setAlpha(has ? 1f : 0.4f);
            }
        }

        /** Selection paint in place: only the old and new cell
         *  ring/check change. Rebuilding the whole grid on tap
         *  reloaded every thumbnail and flickered two checks. */
        void paintSelection(MediaRepository.Row oldRow,
                            MediaRepository.Row newRow) {
            paintCell(oldRow, false);
            paintCell(newRow, true);
            updateBottomBar();
        }

        void paintCell(MediaRepository.Row row, boolean sel) {
            if (row == null || row.uri == null) return;
            FrameLayout cell = cells.get(row.uri.toString());
            if (cell == null) return;
            // Remove any existing ring/check (tagged views).
            for (int i = cell.getChildCount() - 1; i >= 0; i--) {
                View child = cell.getChildAt(i);
                if ("a1ring".equals(child.getTag())
                        || "a1check".equals(child.getTag())) {
                    cell.removeViewAt(i);
                }
            }
            if (!sel) return;
            View ring = new View(a);
            ring.setTag("a1ring");
            GradientDrawable ringBg = new GradientDrawable();
            ringBg.setColor(Color.TRANSPARENT);
            ringBg.setCornerRadius(Ui.dp(a, 14));
            ringBg.setStroke(Ui.dp(a, 3), Ui.SELECTION_BLUE);
            ring.setBackground(ringBg);
            cell.addView(ring, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            FrameLayout check = new FrameLayout(a);
            check.setTag("a1check");
            GradientDrawable checkBg = new GradientDrawable();
            checkBg.setShape(GradientDrawable.OVAL);
            checkBg.setColor(Ui.SELECTION_BLUE);
            check.setBackground(checkBg);
            Ui.IconView checkIcon = Ui.icon(a, "check", 16,
                Color.WHITE);
            check.addView(checkIcon, new FrameLayout.LayoutParams(
                Ui.dp(a, 16), Ui.dp(a, 16), Gravity.CENTER));
            FrameLayout.LayoutParams checkLp =
                new FrameLayout.LayoutParams(
                    Ui.dp(a, 26), Ui.dp(a, 26));
            checkLp.gravity = Gravity.TOP | Gravity.END;
            checkLp.setMargins(0, Ui.dp(a, 6), Ui.dp(a, 6), 0);
            cell.addView(check, checkLp);
        }

        void rebuildGrid() {
            if (collectionFilter != null) {
                LinearLayout head = Ui.row(a);
                TextView name = Ui.text(a, collectionFilter,
                    15, a.palette.text, true);
                name.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(name);
                head.addView(Ui.tonalButton(a, a.palette,
                    "All videos", v -> {
                        collectionFilter = null;
                        shown = 90;
                        rebuild();
                    }));
                body.addView(head);
                body.addView(Ui.spacer(a, 10));
            }
            List<MediaRepository.Row> visible = visibleRows();
            if (visible.isEmpty()) {
                TextView empty = Ui.text(a, loadComplete
                    ? "No videos found on this phone."
                    : "Could not read all videos. "
                        + "Choose from files instead.",
                    14, a.palette.muted, false);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(Ui.dp(a, 16), Ui.dp(a, 36),
                    Ui.dp(a, 16), Ui.dp(a, 12));
                body.addView(empty);
                body.addView(Ui.tonalButtonFull(a, a.palette,
                    "Choose from files", v -> {
                        dialog.dismiss();
                        a.pickVideoInfo(info -> CompressVideoScreen.show(a, info));
                    }));
                return;
            }
            int count = Math.min(shown, visible.size());
            for (int i = 0; i < count; i += 3) {
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.TOP);
                for (int j = 0; j < 3; j++) {
                    if (j > 0) row.addView(Ui.hSpacer(a, 8));
                    if (i + j < count) {
                        row.addView(cell(visible.get(i + j)));
                    } else {
                        View filler = new View(a);
                        filler.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                0, 1, 1f));
                        row.addView(filler);
                    }
                }
                body.addView(row);
                body.addView(Ui.spacer(a, 8));
            }
            if (count < visible.size()) {
                body.addView(Ui.tonalButtonFull(a, a.palette,
                    "Show more (" + (visible.size() - count)
                        + " more)", v -> {
                        shown += 90;
                        rebuild();
                    }));
            }
        }

        View cell(MediaRepository.Row row) {
            FrameLayout cell = new FrameLayout(a);
            int screenDp = Math.round(a.getResources()
                .getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
            int cellDp = Math.max(84,
                (screenDp - 32 - 16) / 3);
            cell.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, cellDp), 1f));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(a.palette.secondary);
            bg.setCornerRadius(Ui.dp(a, 14));
            cell.setBackground(bg);
            cell.setClipToOutline(true);
            cell.setOutlineProvider(
                new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View view,
                            android.graphics.Outline outline) {
                        outline.setRoundRect(0, 0,
                            view.getWidth(), view.getHeight(),
                            Ui.dp(a, 14));
                    }
                });
            ImageView thumb = new ImageView(a);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cell.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            loadThumb(a, row.uri, thumb);
            Ui.IconView play = Ui.icon(a, "play", 22,
                Color.WHITE);
            FrameLayout.LayoutParams playLp =
                new FrameLayout.LayoutParams(
                    Ui.dp(a, 22), Ui.dp(a, 22));
            playLp.gravity = Gravity.CENTER;
            cell.addView(play, playLp);
            TextView duration = Ui.text(a,
                Logic.formatDuration(row.durationMs), 11,
                Color.WHITE, true);
            duration.setBackground(Ui.solid(a, 0xB3000000, 999));
            duration.setPadding(Ui.dp(a, 7), Ui.dp(a, 2),
                Ui.dp(a, 7), Ui.dp(a, 2));
            FrameLayout.LayoutParams durLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            durLp.gravity = Gravity.BOTTOM | Gravity.END;
            durLp.setMargins(0, 0, Ui.dp(a, 6), Ui.dp(a, 6));
            cell.addView(duration, durLp);
            cells.put(row.uri.toString(), cell);
            boolean sel = selected != null
                && row.uri.equals(selected.uri);
            if (sel) {
                View ring = new View(a);
                ring.setTag("a1ring");
                GradientDrawable ringBg = new GradientDrawable();
                ringBg.setColor(Color.TRANSPARENT);
                ringBg.setCornerRadius(Ui.dp(a, 14));
                ringBg.setStroke(Ui.dp(a, 3),
                    Ui.SELECTION_BLUE);
                ring.setBackground(ringBg);
                cell.addView(ring, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
                FrameLayout check = new FrameLayout(a);
                check.setTag("a1check");
                GradientDrawable checkBg = new GradientDrawable();
                checkBg.setShape(GradientDrawable.OVAL);
                checkBg.setColor(Ui.SELECTION_BLUE);
                check.setBackground(checkBg);
                Ui.IconView checkIcon = Ui.icon(a, "check", 16,
                    Color.WHITE);
                check.addView(checkIcon,
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 16), Ui.dp(a, 16),
                        Gravity.CENTER));
                FrameLayout.LayoutParams checkLp =
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 26), Ui.dp(a, 26));
                checkLp.gravity = Gravity.TOP | Gravity.END;
                checkLp.setMargins(0, Ui.dp(a, 6),
                    Ui.dp(a, 6), 0);
                cell.addView(check, checkLp);
            }
            cell.setContentDescription(row.name + ", "
                + Logic.formatDuration(row.durationMs)
                + (sel ? ", selected" : ""));
            Ui.pressable(cell);
            cell.setClickable(true);
            cell.setOnClickListener(v -> {
                a.hapticTick(v);
                MediaRepository.Row old = selected;
                boolean nowSel = old == null
                    || !row.uri.equals(old.uri);
                selected = nowSel ? row : null;
                paintSelection(old, selected);
            });
            return cell;
        }

        void rebuildCollections() {
            Map<String, List<MediaRepository.Row>> groups =
                new LinkedHashMap<>();
            for (MediaRepository.Row row : rows) {
                String label = Logic.a1CollectionLabel(
                    row.bucket, row.relPath);
                List<MediaRepository.Row> list =
                    groups.get(label);
                if (list == null) {
                    list = new ArrayList<>();
                    groups.put(label, list);
                }
                list.add(row);
            }
            if (groups.isEmpty()) {
                TextView empty = Ui.text(a,
                    "No collections found.", 14,
                    a.palette.muted, false);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, Ui.dp(a, 36), 0,
                    Ui.dp(a, 36));
                body.addView(empty);
                return;
            }
            for (Map.Entry<String, List<MediaRepository.Row>> e
                    : groups.entrySet()) {
                LinearLayout row = Ui.row(a);
                row.setMinimumHeight(Ui.dp(a, 64));
                row.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
                    Ui.dp(a, 6), Ui.dp(a, 6));
                FrameLayout thumbBox = new FrameLayout(a);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(a.palette.secondary);
                bg.setCornerRadius(Ui.dp(a, 12));
                thumbBox.setBackground(bg);
                thumbBox.setClipToOutline(true);
                thumbBox.setOutlineProvider(
                    new android.view.ViewOutlineProvider() {
                        @Override public void getOutline(
                                View view,
                                android.graphics.Outline outline) {
                            outline.setRoundRect(0, 0,
                                view.getWidth(),
                                view.getHeight(),
                                Ui.dp(a, 12));
                        }
                    });
                thumbBox.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        Ui.dp(a, 56), Ui.dp(a, 56)));
                ImageView thumb = new ImageView(a);
                thumb.setScaleType(
                    ImageView.ScaleType.CENTER_CROP);
                thumbBox.addView(thumb,
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                if (!e.getValue().isEmpty()) {
                    loadThumb(a, e.getValue().get(0).uri, thumb);
                }
                row.addView(thumbBox);
                row.addView(Ui.hSpacer(a, 12));
                LinearLayout texts = Ui.column(a);
                texts.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                texts.addView(Ui.text(a, e.getKey(), 15,
                    a.palette.text, true));
                texts.addView(Ui.text(a,
                    e.getValue().size()
                        + (e.getValue().size() == 1
                            ? " video" : " videos"),
                    12.5f, a.palette.muted, false));
                row.addView(texts);
                row.setContentDescription(e.getKey() + ", "
                    + e.getValue().size() + " videos");
                Ui.ripple(row, a.palette, 14);
                Ui.pressable(row);
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    collectionFilter = e.getKey();
                    collectionsTab = false;
                    shown = 90;
                    rebuild();
                });
                body.addView(row);
            }
        }

        void preview() {
            if (selected == null) return;
            LinearLayout bodyCol = Ui.column(a);
            Ui.PlayerView player = new Ui.PlayerView(a,
                a.palette, selected.uri, 220);
            bodyCol.addView(player);
            bodyCol.addView(Ui.spacer(a, 10));
            bodyCol.addView(Ui.text(a, selected.name, 13.5f,
                a.palette.muted, false));
            Dialog preview = Screens.sheetDialog(a, "Preview",
                bodyCol, "Close", null);
            if (preview != null) {
                preview.setOnDismissListener(d -> {
                    try {
                        player.pauseNow();
                        player.releasePlayer();
                    } catch (Exception ignored) {}
                });
                player.post(() -> {
                    try {
                        player.playRange(0,
                            Math.max(1, selected.durationMs));
                    } catch (Exception ignored) {}
                });
            }
        }

        void done() {
            if (selected == null) return;
            final Uri uri = selected.uri;
            dialog.dismiss();
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                a.main.post(() -> {
                    if (info == null || info.durationMs <= 0
                            || info.width <= 0
                            || info.height <= 0) {
                        a.toast("Could not read that video. "
                            + "Try another file.");
                        return;
                    }
                    CompressVideoScreen.show(a, info);
                    // One-tap Quick setting stays real: start
                    // at once with the shown Medium preset.
                    if (a.prefs.quickAutoStart()
                            && state != null
                            && state.info != null
                            && info.uri.equals(state.info.uri)) {
                        start(a, state, plan(a, state));
                    }
                });
            });
        }
    }

    private static void loadThumb(MainActivity a, Uri uri,
                                  ImageView into) {
        loadThumb(a, uri, into, null);
    }

    private static void loadThumb(MainActivity a, Uri uri,
            ImageView into,
            java.util.function.Consumer<Bitmap> onLoaded) {
        if (uri == null || into == null) return;
        into.setTag(uri.toString());
        Bitmap cached;
        synchronized (THUMB_CACHE) {
            cached = THUMB_CACHE.get(uri.toString());
        }
        if (cached != null) {
            into.setImageBitmap(cached);
            if (onLoaded != null) onLoaded.accept(cached);
            return;
        }
        a.thumbExecutor.execute(() -> {
            Bitmap bmp = null;
            try {
                bmp = Store.thumbnail(a, uri);
            } catch (Exception ignored) {}
            final Bitmap found = bmp;
            if (found == null) return;
            synchronized (THUMB_CACHE) {
                THUMB_CACHE.put(uri.toString(), found);
            }
            a.main.post(() -> {
                if (uri.toString().equals(into.getTag())) {
                    into.setImageBitmap(found);
                    if (onLoaded != null) onLoaded.accept(found);
                }
            });
        });
    }

    // ------------------------------------------------------ setup

    static void show(MainActivity a, Store.VideoInfo info) {
        if (info == null || info.uri == null) {
            showEmpty(a);
            return;
        }
        State s = stateFor(a, info);
        if (s.running && a.jobRunning) {
            showProgress(a, s);
            return;
        }
        renderSetup(a, s);
    }

    private static Logic.A1Plan plan(MainActivity a, State s) {
        Store.VideoInfo info = s.info;
        boolean hasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        return Logic.a1Plan(info.width, info.height, info.fps,
            info.durationMs, info.sizeBytes, info.bitrate,
            info.audioBitrate, hasAudio, s.preset,
            Logic.a1TargetBytes(s.targetChip), s.slider,
            s.h265, s.resolutionChoice, s.fpsChoice,
            s.audioChoice, s.removeAudio);
    }

    private static void renderSetup(MainActivity a, State s) {
        Store.VideoInfo info = s.info;
        Logic.A1Plan plan = plan(a, s);
        LinearLayout page = Ui.column(a);
        page.addView(header(a, false));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 6),
            Ui.dp(a, 20), Ui.dp(a, 48));

        if (s.error != null) {
            LinearLayout errorCard = Ui.card(a, a.palette);
            errorCard.addView(Ui.text(a, s.error, 13.5f,
                Ui.ERROR, true));
            col.addView(errorCard);
            col.addView(Ui.spacer(a, 14));
        }

        col.addView(estimateCard(a, s, plan));
        col.addView(Ui.spacer(a, 16));
        col.addView(segmentedTabs(a, s));
        col.addView(Ui.spacer(a, 18));
        if (s.tab == 0) {
            presetsTab(a, s, col);
        } else if (s.tab == 1) {
            videoTab(a, s, plan, col);
        } else {
            audioTab(a, s, col);
        }
        if (Logic.a1TargetWarning(plan,
                Logic.a1Fps(s.fpsChoice, info.fps))
                && s.tab != 1) {
            col.addView(Ui.spacer(a, 16));
            col.addView(impossibleWarning(a, s, plan));
        }

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        page.addView(startBar(a, s, plan));
        a.enterSubScreen("CompressVideoA1:setup:" + info.uri,
            () -> renderSetup(a, s));
        a.setScreen(page);
    }

    private static View estimateCard(MainActivity a, State s,
                                     Logic.A1Plan plan) {
        Store.VideoInfo info = s.info;
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout thumbBox = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.secondary);
        bg.setCornerRadius(Ui.dp(a, 14));
        thumbBox.setBackground(bg);
        thumbBox.setClipToOutline(true);
        thumbBox.setOutlineProvider(
            new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 14));
                }
            });
        thumbBox.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, 72)));
        ImageView thumb = new ImageView(a);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(thumb, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        if (s.thumbCache != null && info.uri != null
                && info.uri.toString().equals(s.thumbCacheUri)) {
            thumb.setImageBitmap(s.thumbCache);
        } else {
            loadThumb(a, info.uri, thumb, bmp -> {
                s.thumbCache = bmp;
                s.thumbCacheUri = info.uri == null ? null
                    : info.uri.toString();
            });
        }
        Ui.IconView play = Ui.icon(a, "play", 20, Color.WHITE);
        thumbBox.addView(play, new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
        thumbBox.setContentDescription("Preview " + info.name);
        Ui.pressable(thumbBox);
        thumbBox.setClickable(true);
        thumbBox.setOnClickListener(v -> {
            LinearLayout bodyCol = Ui.column(a);
            Ui.PlayerView player = new Ui.PlayerView(a,
                a.palette, info.uri, 220);
            bodyCol.addView(player);
            Dialog preview = Screens.sheetDialog(a, "Preview",
                bodyCol, "Close", null);
            if (preview != null) {
                preview.setOnDismissListener(d -> {
                    try {
                        player.pauseNow();
                        player.releasePlayer();
                    } catch (Exception ignored) {}
                });
                player.post(() -> {
                    try {
                        player.playRange(0,
                            Math.max(1, info.durationMs));
                    } catch (Exception ignored) {}
                });
            }
        });
        row.addView(thumbBox);
        row.addView(Ui.hSpacer(a, 14));
        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 14,
            a.palette.text, true);
        name.setMaxLines(1);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils
            .TruncateAt.MIDDLE);
        texts.addView(name);
        texts.addView(Ui.spacer(a, 4));
        texts.addView(Ui.text(a,
            info.width + "x" + info.height + " · "
                + Logic.formatDuration(info.durationMs)
                + (info.fps > 0 ? " · " + info.fps + "fps" : ""),
            12.5f, a.palette.muted, false));
        row.addView(texts);
        card.addView(row);
        card.addView(Ui.spacer(a, 16));
        LinearLayout sizes = Ui.row(a);
        sizes.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout original = Ui.column(a);
        original.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        original.addView(Ui.text(a, "Original", 12,
            a.palette.muted, true));
        original.addView(Ui.text(a,
            Logic.formatBytes(info.sizeBytes), 20,
            a.palette.text, true));
        sizes.addView(original);
        TextView arrow = Ui.text(a, "→", 18,
            a.palette.muted, true);
        arrow.setGravity(Gravity.CENTER);
        arrow.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 36), ViewGroup.LayoutParams.WRAP_CONTENT));
        sizes.addView(arrow);
        LinearLayout estimated = Ui.column(a);
        estimated.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView estLabel = Ui.text(a, "Estimated", 12,
            a.palette.muted, true);
        estLabel.setGravity(Gravity.END);
        estimated.addView(estLabel);
        TextView estValue = Ui.text(a, plan.estimateBytes > 0
            ? Logic.formatBytes(plan.estimateBytes) : "—",
            20, Ui.accentText(a.palette), true);
        estValue.setGravity(Gravity.END);
        estimated.addView(estValue);
        sizes.addView(estimated);
        card.addView(sizes);
        if (info.sizeBytes > 0 && plan.estimateBytes > 0) {
            int pct = Logic.smallerPercent(info.sizeBytes,
                plan.estimateBytes);
            TextView pctText = Ui.text(a, plan.alreadySmaller
                ? "Already smaller than this target"
                : pct > 0 ? pct + "% smaller"
                : pct < 0 ? (-pct) + "% bigger (Higher Quality)"
                : "About the same size", 12.5f,
                Ui.accentText(a.palette), true);
            pctText.setGravity(Gravity.CENTER);
            card.addView(Ui.spacer(a, 6));
            card.addView(pctText);
        }
        card.addView(Ui.spacer(a, 8));
        String detail = plan.outWidth + "x" + plan.outHeight
            + " · " + plan.outFps + "fps · "
            + (s.h265 ? "H.265" : "H.264")
            + (plan.audioBitrate > 0
                ? " · " + (plan.audioBitrate / 1000) + "k audio"
                : " · no audio")
            + (plan.targetBytes > 0
                ? " · under " + Logic.formatBytes(
                    plan.targetBytes)
                : "");
        TextView detailText = Ui.text(a, detail, 12.5f,
            a.palette.muted, false);
        detailText.setGravity(Gravity.CENTER);
        card.addView(detailText);
        if (plan.audioLowered && plan.audioBitrate > 0) {
            card.addView(Ui.spacer(a, 4));
            TextView lowered = Ui.text(a,
                "Audio lowered to fit the target.", 12,
                a.palette.muted, false);
            lowered.setGravity(Gravity.CENTER);
            card.addView(lowered);
        }
        return card;
    }

    private static View segmentedTabs(MainActivity a, State s) {
        LinearLayout seg = Ui.row(a);
        seg.setBackground(Ui.glass(a, a.palette, 999));
        seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4),
            Ui.dp(a, 4), Ui.dp(a, 4));
        String[] names = {"Presets", "Video", "Audio"};
        for (int i = 0; i < names.length; i++) {
            final int tab = i;
            boolean sel = s.tab == i;
            TextView view = Ui.text(a, names[i], 14,
                sel ? Color.WHITE : a.palette.muted, true);
            view.setGravity(Gravity.CENTER);
            if (sel) {
                view.setBackground(Ui.solid(a,
                    Ui.SELECTION_BLUE, 999));
            }
            view.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            view.setContentDescription(names[i] + " tab");
            Ui.pressable(view);
            view.setOnClickListener(v -> {
                a.hapticTick(v);
                if (s.tab == tab) return;
                s.tab = tab;
                // No markRefresh: tab switch starts at top, so
                // Framerate never lands half-clipped by Start.
                renderSetup(a, s);
            });
            seg.addView(view);
        }
        return seg;
    }

    private static void presetsTab(MainActivity a, State s,
                                   LinearLayout col) {
        String[][] presets = {
            {"High", "Optimized bitrate only"},
            {"Medium", "1080p · 30fps"},
            {"Low", "720p · 30fps"}};
        for (int i = 0; i < presets.length; i++) {
            final int preset = i;
            boolean sel = s.preset == i && s.targetChip < 0;
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 14));
            if (sel) {
                Ui.setBackgroundKeepPadding(card,
                    Ui.solid(a, Ui.ACCENT_DEEP, 22));
            }
            LinearLayout row = Ui.row(a);
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            texts.addView(Ui.text(a, presets[i][0], 15.5f,
                sel ? Color.WHITE : a.palette.text, true));
            texts.addView(Ui.spacer(a, 2));
            texts.addView(Ui.text(a, presets[i][1], 12.5f,
                sel ? 0xFFDCEBFF : a.palette.muted, false));
            row.addView(texts);
            if (sel) {
                FrameLayout check = new FrameLayout(a);
                GradientDrawable checkBg = new GradientDrawable();
                checkBg.setShape(GradientDrawable.OVAL);
                checkBg.setColor(Color.WHITE);
                check.setBackground(checkBg);
                Ui.IconView checkIcon = Ui.icon(a, "check", 16,
                    Ui.ACCENT_DEEP);
                check.addView(checkIcon,
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 16), Ui.dp(a, 16),
                        Gravity.CENTER));
                check.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        Ui.dp(a, 28), Ui.dp(a, 28)));
                row.addView(check);
            }
            card.addView(row);
            card.setContentDescription(presets[i][0]
                + (sel ? ", selected" : ""));
            Ui.ripple(card, a.palette, 22);
            card.setOnClickListener(v -> {
                a.hapticTick(v);
                s.preset = preset;
                s.targetChip = -1;
                s.resolutionChoice =
                    Logic.a1PresetResolutionChoice(preset);
                s.fpsChoice = Logic.a1PresetFpsChoice(preset);
                s.error = null;
                a.markRefresh();
                renderSetup(a, s);
            });
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(Ui.spacer(a, 8));
        col.addView(Ui.text(a, "Target Size Presets", 15,
            a.palette.text, true));
        col.addView(Ui.spacer(a, 10));
        HorizontalScrollView hscroll =
            new HorizontalScrollView(a);
        hscroll.setHorizontalScrollBarEnabled(false);
        hscroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hscroll.setClipToPadding(false);
        hscroll.setPadding(0, 0, Ui.dp(a, 20), 0);
        LinearLayout chips = Ui.row(a);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Logic.A1_TARGET_NAMES.length; i++) {
            final int chipIndex = i;
            boolean sel = s.targetChip == i;
            LinearLayout chip = Ui.column(a);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
                Ui.dp(a, 16), Ui.dp(a, 10));
            chip.setBackground(sel
                ? Ui.solid(a, Ui.SELECTION_BLUE, 18)
                : Ui.glass(a, a.palette, 18));
            chip.setMinimumHeight(Ui.dp(a, 56));
            TextView size = Ui.text(a,
                Logic.A1_TARGET_MB[i] + " MB", 15,
                sel ? Color.WHITE : a.palette.text, true);
            size.setGravity(Gravity.CENTER);
            size.setSingleLine(true);
            chip.addView(size);
            TextView name = Ui.text(a,
                Logic.A1_TARGET_NAMES[i], 12,
                sel ? 0xFFDCEBFF : a.palette.muted, false);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            chip.addView(name);
            chip.setContentDescription("Target "
                + Logic.A1_TARGET_MB[i] + " MB for "
                + Logic.A1_TARGET_NAMES[i]
                + (sel ? ", selected" : ""));
            Ui.ripple(chip, a.palette, 18);
            Ui.pressable(chip);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                a.hapticTick(v);
                s.targetChip = sel ? -1 : chipIndex;
                s.error = null;
                a.markRefresh();
                renderSetup(a, s);
            });
            if (i > 0) chips.addView(Ui.hSpacer(a, 10));
            chips.addView(chip);
        }
        hscroll.addView(chips);
        col.addView(hscroll);
    }

    private static void videoTab(MainActivity a, State s,
                                 Logic.A1Plan plan,
                                 LinearLayout col) {
        col.addView(Ui.text(a, "Advanced Options", 15,
            a.palette.text, true));
        col.addView(Ui.spacer(a, 14));
        LinearLayout targetHead = Ui.row(a);
        TextView targetLabel = Ui.text(a, "Target Size", 13.5f,
            a.palette.muted, true);
        targetLabel.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        targetHead.addView(targetLabel);
        Logic.A1Plan headPlan = plan(a, s);
        targetHead.addView(Ui.text(a,
            headPlan.estimateBytes > 0
                ? Logic.formatBytes(headPlan.estimateBytes)
                : "", 14, Ui.accentText(a.palette), true));
        col.addView(targetHead);
        SeekBar slider = new SeekBar(a);
        slider.setMax(2);
        slider.setProgress(s.slider);
        slider.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        Ui.styleSeekBar(slider, a.palette);
        slider.setContentDescription("Target size balance");
        slider.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(
                        SeekBar bar, int progress,
                        boolean fromUser) {
                    if (fromUser) s.slider = progress;
                }
                @Override public void onStartTrackingTouch(
                        SeekBar bar) {}
                @Override public void onStopTrackingTouch(
                        SeekBar bar) {
                    a.markRefresh();
                    renderSetup(a, s);
                }
            });
        col.addView(slider);
        LinearLayout sliderLabels = Ui.row(a);
        String[] labels = {"Less Space", "Balanced",
            "Higher Quality"};
        for (int i = 0; i < labels.length; i++) {
            TextView label = Ui.text(a, labels[i], 12.5f,
                s.slider == i ? Ui.accentText(a.palette)
                    : a.palette.muted,
                s.slider == i);
            label.setSingleLine(true);
            label.setGravity(i == 0 ? Gravity.START
                : i == 2 ? Gravity.END : Gravity.CENTER);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sliderLabels.addView(label);
        }
        col.addView(sliderLabels);
        col.addView(Ui.spacer(a, 20));

        col.addView(Ui.text(a, "Encoding", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        LinearLayout encoding = Ui.row(a);
        encoding.addView(choiceCard(a, "H.264", "Compatibility",
            !s.h265, () -> {
                s.h265 = false;
                a.markRefresh();
                renderSetup(a, s);
            }));
        encoding.addView(Ui.hSpacer(a, 10));
        boolean h265Available =
            CompressVideoEngine.h265Offered();
        View h265Card = choiceCard(a, "H.265", h265Available
            ? "Efficient" : "Not on this phone", s.h265, () -> {
                if (!h265Available) {
                    a.toast("This phone has no H.265 encoder.");
                    return;
                }
                s.h265 = true;
                a.markRefresh();
                renderSetup(a, s);
            });
        if (!h265Available) h265Card.setAlpha(0.5f);
        encoding.addView(h265Card);
        col.addView(encoding);
        col.addView(Ui.spacer(a, 20));

        col.addView(Ui.text(a, "Resolution", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        col.addView(chipRow(a,
            new String[]{"Original", "1080p", "3/4", "720p"},
            s.resolutionChoice, choice -> {
                s.resolutionChoice = choice;
                s.preset = Logic.A1_PRESET_CUSTOM;
                a.markRefresh();
                renderSetup(a, s);
            }));
        col.addView(Ui.spacer(a, 20));

        col.addView(Ui.text(a, "Framerate", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        col.addView(chipRow(a,
            new String[]{"Original", "60", "30"},
            s.fpsChoice, choice -> {
                s.fpsChoice = choice;
                s.preset = Logic.A1_PRESET_CUSTOM;
                a.markRefresh();
                renderSetup(a, s);
            }));
        if (Logic.a1TargetWarning(plan,
                Logic.a1Fps(s.fpsChoice,
                    s.info == null ? 0 : s.info.fps))) {
            col.addView(Ui.spacer(a, 18));
            col.addView(impossibleWarning(a, s, plan));
        }
    }

    private static View choiceCard(MainActivity a, String title,
            String sub, boolean sel, Runnable onTap) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        card.setMinimumHeight(Ui.dp(a, 64));
        if (sel) {
            Ui.setBackgroundKeepPadding(card,
                Ui.solid(a, Ui.ACCENT_DEEP, 20));
        }
        card.addView(Ui.text(a, title, 15,
            sel ? Color.WHITE : a.palette.text, true));
        card.addView(Ui.spacer(a, 2));
        card.addView(Ui.text(a, sub, 12,
            sel ? 0xFFDCEBFF : a.palette.muted, false));
        card.setContentDescription(title + ", " + sub
            + (sel ? ", selected" : ""));
        Ui.ripple(card, a.palette, 20);
        card.setOnClickListener(v -> {
            a.hapticTick(v);
            onTap.run();
        });
        return card;
    }

    private static View chipRow(MainActivity a, String[] names,
            int selected,
            java.util.function.IntConsumer onTap) {
        return chipRow(a, names, selected, false, onTap);
    }

    private static View chipRow(MainActivity a, String[] names,
            int selected, boolean disabled,
            java.util.function.IntConsumer onTap) {
        LinearLayout row = Ui.row(a);
        for (int i = 0; i < names.length; i++) {
            final int choice = i;
            boolean sel = selected == i;
            TextView chip = Ui.text(a, names[i], 13.5f,
                sel ? Color.WHITE : a.palette.text, true);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setBackground(sel
                ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                : Ui.glass(a, a.palette, 999));
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
            if (i > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
            chip.setLayoutParams(lp);
            chip.setContentDescription(names[i]
                + (sel ? ", selected" : ""));
            if (disabled) {
                // Truly disabled: no ripple, no press, no tap.
                chip.setEnabled(false);
                chip.setClickable(false);
                chip.setFocusable(false);
            } else {
                Ui.ripple(chip, a.palette, 999);
                Ui.pressable(chip);
                chip.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (!sel) onTap.accept(choice);
                });
            }
            row.addView(chip);
        }
        return row;
    }

    private static View impossibleWarning(MainActivity a,
            State s, Logic.A1Plan plan) {
        LinearLayout card = Ui.column(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.dark ? 0xFF3A2E14 : 0xFFFFF3D6);
        bg.setCornerRadius(Ui.dp(a, 18));
        bg.setStroke(Math.max(1, Ui.dp(a, 1)),
            a.palette.dark ? 0xFF8A6D2F : 0xFFE8C877);
        card.setBackground(bg);
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        card.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        LinearLayout row = Ui.row(a);
        Ui.IconView info = Ui.icon(a, "info", 22, 0xFFB7791F);
        row.addView(info);
        row.addView(Ui.hSpacer(a, 10));
        TextView text = Ui.text(a, plan.impossible
            ? "This target is too small for this video."
            : "Quality will drop to fit this target.",
            13.5f, a.palette.dark ? 0xFFFFE1A8 : 0xFF7A5410,
            true);
        text.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);
        card.addView(row);
        card.setContentDescription(plan.impossible
            ? "This target is too small. Tap for details."
            : "Quality will drop to fit. Tap for details.");
        Ui.ripple(card, a.palette, 18);
        Ui.pressable(card);
        card.setClickable(true);
        card.setOnClickListener(v -> {
            a.hapticTick(v);
            String body = !plan.impossible
                ? "To fit under "
                    + Logic.formatBytes(plan.targetBytes)
                    + ", the video will be encoded at "
                    + plan.outWidth + "x" + plan.outHeight
                    + " and " + plan.outFps + "fps. Choose a "
                    + "bigger target to keep more quality. "
                    + "Nothing over your target is ever saved."
                : "Even at the smallest settings this "
                + "video needs about "
                + Logic.formatBytes(plan.estimateBytes)
                + ". The smallest sensible target is "
                + plan.smallestMb + " MB. Choose a bigger "
                + "target, or trim the video first. Nothing "
                + "over your target is ever saved.";
            Screens.sheetDialog(a, plan.impossible
                ? "Target too small" : "Quality will drop",
                Ui.text(a, body, 13.5f, a.palette.muted, false),
                "Close", null);
        });
        return card;
    }

    private static void audioTab(MainActivity a, State s,
                                 LinearLayout col) {
        Store.VideoInfo info = s.info;
        boolean hasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        LinearLayout removeRow = Ui.row(a);
        removeRow.setMinimumHeight(Ui.dp(a, 56));
        LinearLayout removeTexts = Ui.column(a);
        removeTexts.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        removeTexts.addView(Ui.text(a, "Remove Audio", 15.5f,
            a.palette.text, true));
        removeTexts.addView(Ui.text(a, hasAudio
            ? "Output video will have no sound"
            : "This video has no audio", 12.5f,
            a.palette.muted, false));
        removeRow.addView(removeTexts);
        Ui.ToggleView toggle = new Ui.ToggleView(a, a.palette,
            s.removeAudio && hasAudio);
        toggle.setContentDescription("Remove Audio");
        if (!hasAudio) {
            toggle.setAlpha(0.45f);
            toggle.setEnabled(false);
        }
        toggle.setOnClickListener(v -> {
            if (!hasAudio) return;
            a.hapticTick(v);
            s.removeAudio = !s.removeAudio;
            a.markRefresh();
            renderSetup(a, s);
        });
        removeRow.addView(toggle);
        col.addView(removeRow);
        col.addView(Ui.spacer(a, 20));

        boolean dim = s.removeAudio || !hasAudio;
        LinearLayout controls = Ui.column(a);
        controls.setAlpha(dim ? 0.45f : 1f);
        controls.addView(Ui.text(a, "Audio Bitrate", 13.5f,
            a.palette.muted, true));
        controls.addView(Ui.spacer(a, 10));
        controls.addView(chipRow(a,
            new String[]{"Original", "160", "128", "96", "64"},
            s.audioChoice, dim, choice -> {
                if (dim) return;
                s.audioChoice = choice;
                a.markRefresh();
                renderSetup(a, s);
            }));
        controls.addView(Ui.spacer(a, 6));
        TextView kbps = Ui.text(a, "kbps", 11.5f,
            a.palette.muted, false);
        kbps.setGravity(Gravity.END);
        controls.addView(kbps);
        controls.addView(Ui.spacer(a, 16));
        LinearLayout volumeHead = Ui.row(a);
        TextView volumeLabel = Ui.text(a, "Volume", 13.5f,
            a.palette.muted, true);
        volumeLabel.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        volumeHead.addView(volumeLabel);
        TextView volumeValue = Ui.text(a,
            s.volumePercent + "%", 14,
            Ui.accentText(a.palette), true);
        volumeHead.addView(volumeValue);
        controls.addView(volumeHead);
        SeekBar volume = new SeekBar(a);
        volume.setMax(200);
        volume.setProgress(s.volumePercent);
        volume.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        volume.setEnabled(!dim);
        volume.setFocusable(!dim);
        Ui.styleSeekBar(volume, a.palette);
        volume.setContentDescription("Volume percent");
        volume.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(
                        SeekBar bar, int progress,
                        boolean fromUser) {
                    if (!fromUser || dim) return;
                    s.volumePercent =
                        Logic.a1VolumePercent(progress);
                    volumeValue.setText(s.volumePercent + "%");
                }
                @Override public void onStartTrackingTouch(
                        SeekBar bar) {}
                @Override public void onStopTrackingTouch(
                        SeekBar bar) {}
            });
        controls.addView(volume);
        LinearLayout ticks = Ui.row(a);
        String[] tickNames = {"0%", "100%", "200%"};
        for (int i = 0; i < tickNames.length; i++) {
            TextView tick = Ui.text(a, tickNames[i], 11.5f,
                a.palette.muted, false);
            tick.setGravity(i == 0 ? Gravity.START
                : i == 2 ? Gravity.END : Gravity.CENTER);
            tick.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ticks.addView(tick);
        }
        controls.addView(ticks);
        col.addView(controls);
    }

    private static View startBar(MainActivity a, State s,
                                 Logic.A1Plan plan) {
        LinearLayout bar = Ui.column(a);
        bar.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 16));
        TextView start = Ui.text(a, "Start Compression", 16,
            a.palette.dark ? Color.WHITE : 0xFF1557B8, true);
        start.setGravity(Gravity.CENTER);
        start.setBackground(Ui.solid(a,
            a.palette.dark ? 0xFF1D3A66 : 0xFFD9E9FF, 999));
        start.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 56)));
        start.setContentDescription("Start Compression");
        Ui.ripple(start, a.palette, 999);
        Ui.pressable(start);
        start.setOnClickListener(v -> {
            a.haptic(v);
            start(a, s, plan);
        });
        bar.addView(start);
        return bar;
    }

    private static void start(MainActivity a, State s,
                              Logic.A1Plan plan) {
        Store.VideoInfo info = s.info;
        if (info == null || info.uri == null
                || info.durationMs <= 0) {
            a.toast("Could not read that video. "
                + "Try another file.");
            return;
        }
        if (a.jobRunning || !a.jobQueue.isEmpty()) {
            a.toast("A job is already running. "
                + "Check Activity, then try again.");
            return;
        }
        if (plan.impossible) {
            a.toast("Target too small. Smallest sensible is "
                + plan.smallestMb + " MB.");
            return;
        }
        if (Logic.thermalBlocksEncode(
                CompressVideoEngine.thermalStatus(a))) {
            a.toast(Logic.thermalWarning(
                CompressVideoEngine.thermalStatus(a)));
            return;
        }
        if (!CompressVideoEngine.hasFreeSpace(a,
                Math.max(plan.estimateBytes, info.sizeBytes))) {
            a.toast("Low free space. Free up space before "
                + "compressing.");
            return;
        }
        s.error = null;
        s.result = null;
        s.originalDeleted = false;
        boolean hasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        boolean edits = s.removeAudio && hasAudio
            || s.volumePercent != 100 && hasAudio
                && !s.removeAudio
            || plan.capShortSide > 0
            || plan.outFps < (info.fps > 0 ? info.fps : 30);
        // Already inside the exact target with no edit asked:
        // save a verified copy unchanged, never re-encode.
        if (plan.targetBytes > 0
                && info.sizeBytes <= plan.targetBytes
                && !edits) {
            saveCopy(a, s, plan);
            return;
        }
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.videoBitrate = plan.videoBitrate;
        spec.audioBitrate = plan.audioBitrate > 0
            ? plan.audioBitrate : 128_000;
        spec.h265 = s.h265;
        spec.capShortSide = plan.capShortSide;
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        spec.targetWidth = plan.capShortSide > 0
            ? plan.outWidth : 0;
        spec.targetHeight = plan.capShortSide > 0
            ? plan.outHeight : 0;
        spec.frameRate = s.fpsChoice == 0 ? 0 : plan.outFps;
        spec.mute = s.removeAudio || !hasAudio
            || plan.audioBitrate == 0;
        spec.volumePercent = Logic.a1VolumePercent(
            s.volumePercent);
        spec.platformName = s.targetChip >= 0
            ? Logic.A1_TARGET_NAMES[s.targetChip]
            : null;
        spec.neverBigger = true;
        spec.exactLimit = plan.targetBytes > 0;
        spec.vbr = Logic.compressUsesVbr(plan.targetBytes > 0);
        spec.expectedOutputBytes = plan.estimateBytes;
        String presetName = s.targetChip >= 0
            ? Logic.A1_TARGET_NAMES[s.targetChip]
            : s.preset == Logic.A1_PRESET_HIGH ? "High"
            : s.preset == Logic.A1_PRESET_LOW ? "Low"
            : "Medium";
        String outName = a.buildOutputName(info, presetName,
            "mp4", plan.videoBitrate / 1000,
            plan.audioBitrate / 1000, spec.mute, s.h265,
            plan.outHeight, plan.outFps);
        s.running = true;
        s.runningEstimate = plan.estimateBytes;
        a.executeJob(spec, info, "Compress Video", outName,
            plan.targetBytes > 0 ? plan.targetBytes : null,
            false, new MainActivity.JobCallback() {
                @Override public void onDone(
                        MainActivity.ResultData data) {
                    s.running = false;
                    s.result = data;
                    showComplete(a, s);
                }
                @Override public void onError(String msg) {
                    s.running = false;
                    s.error = msg;
                    renderSetup(a, s);
                }
            });
        showProgress(a, s);
    }

    private static void saveCopy(MainActivity a, State s,
                                 Logic.A1Plan plan) {
        Store.VideoInfo info = s.info;
        s.running = true;
        s.runningEstimate = info.sizeBytes;
        a.jobRunning = true;
        a.jobTitle = info.name;
        a.jobStatus = "Saving copy";
        a.jobProgress = 0;
        a.notifyJobUi();
        // No progress flash for a fast copy: stay on setup,
        // then land on complete in one clean swap.
        String outName = a.buildOutputName(info,
            Logic.A1_TARGET_NAMES[s.targetChip], "mp4",
            plan.videoBitrate / 1000,
            plan.audioBitrate / 1000, false, s.h265,
            info.height, plan.outFps);
        a.executor.execute(() -> {
            SaveVerify.Saved saved =
                SaveVerify.copyOriginalVerified(a, info.uri,
                    outName, a.prefs.saveFolder());
            a.jobRunning = false;
            a.main.post(() -> {
                s.running = false;
                if (!saved.verified || saved.uri == null) {
                    s.error = "Could not save the copy.";
                    renderSetup(a, s);
                    return;
                }
                Store.HistoryEntry entry =
                    new Store.HistoryEntry();
                entry.id = System.currentTimeMillis();
                entry.timeMs = System.currentTimeMillis();
                entry.title = outName;
                entry.tool = "Compress Video";
                entry.inputBytes = info.sizeBytes;
                entry.outputBytes = saved.bytes;
                entry.outputUri = saved.uri.toString();
                entry.pass = Logic.isPass(saved.bytes,
                    plan.targetBytes);
                entry.note = "Already inside the limit, "
                    + "saved unchanged, measured.";
                HistoryStore.add(a, entry);
                MainActivity.ResultData data =
                    new MainActivity.ResultData();
                data.title = outName;
                data.tool = "Compress Video";
                data.inputBytes = info.sizeBytes;
                data.outputBytes = saved.bytes;
                data.outputUri = saved.uri;
                data.inputUri = info.uri;
                data.pass = entry.pass;
                data.note = entry.note;
                data.saved = true;
                data.limitBytes = plan.targetBytes;
                s.result = data;
                showComplete(a, s);
            });
        });
    }

    // --------------------------------------------------- progress

    private static void showProgress(MainActivity a, State s) {
        LinearLayout page = Ui.column(a);
        // No back while compressing: Cancel is the way out,
        // back never lands on setup mid-job.
        page.addView(header(a, true));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 6),
            Ui.dp(a, 20), Ui.dp(a, 24));
        col.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        FrameLayout thumbBox = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.secondary);
        bg.setCornerRadius(Ui.dp(a, 14));
        thumbBox.setBackground(bg);
        thumbBox.setClipToOutline(true);
        thumbBox.setOutlineProvider(
            new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 14));
                }
            });
        thumbBox.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 64), Ui.dp(a, 64)));
        ImageView thumb = new ImageView(a);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(thumb, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        if (s.info != null) loadThumb(a, s.info.uri, thumb);
        row.addView(thumbBox);
        row.addView(Ui.hSpacer(a, 14));
        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a,
            s.info == null ? "Video" : s.info.name, 14,
            a.palette.text, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils
            .TruncateAt.MIDDLE);
        texts.addView(name);
        texts.addView(Ui.spacer(a, 4));
        texts.addView(Ui.text(a, s.info == null ? ""
            : Logic.formatBytes(s.info.sizeBytes)
                + " · " + Logic.formatDuration(
                    s.info.durationMs),
            12.5f, a.palette.muted, false));
        row.addView(texts);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 44));

        TextView liveSize = Ui.text(a, "", 34,
            Ui.accentText(a.palette), true);
        liveSize.setGravity(Gravity.CENTER);
        col.addView(liveSize);
        col.addView(Ui.spacer(a, 10));
        TextView label = Ui.text(a, "COMPRESSING VIDEO", 12,
            a.palette.muted, true);
        label.setLetterSpacing(0.18f);
        label.setGravity(Gravity.CENTER);
        col.addView(label);
        col.addView(Ui.spacer(a, 22));
        ProgressBar bar = new ProgressBar(a, null,
            android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(a.jobProgress);
        bar.setMinimumHeight(Ui.dp(a, 8));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 8)));
        col.addView(bar);
        col.addView(Ui.spacer(a, 12));
        TextView status = Ui.text(a, "", 13.5f,
            a.palette.muted, false);
        status.setGravity(Gravity.CENTER);
        col.addView(status);
        col.addView(Ui.spacer(a, 36));
        TextView cancel = Ui.text(a, "Cancel", 15,
            Ui.ERROR, true);
        cancel.setGravity(Gravity.CENTER);
        GradientDrawable cancelBg = new GradientDrawable();
        cancelBg.setColor(Color.TRANSPARENT);
        cancelBg.setCornerRadius(Ui.dp(a, 999));
        cancelBg.setStroke(Math.max(1, Ui.dp(a, 1)), Ui.ERROR);
        cancel.setBackground(cancelBg);
        cancel.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        cancel.setContentDescription("Cancel compression");
        Ui.ripple(cancel, a.palette, 999);
        Ui.pressable(cancel);
        cancel.setOnClickListener(v -> {
            a.haptic(v);
            cancel.setText("Cancelling...");
            cancel.setEnabled(false);
            a.cancelJob();
        });
        col.addView(cancel);

        Runnable update = () -> {
            long tempBytes = 0;
            try {
                java.io.File temp = a.currentJobTempFile;
                if (temp != null && temp.exists()) {
                    tempBytes = temp.length();
                }
            } catch (Exception ignored) {}
            liveSize.setText(Logic.a1ProgressSizeLabel(
                tempBytes, s.runningEstimate));
            bar.setProgress(Math.max(0,
                Math.min(100, a.jobProgress)));
            String jobStatus = a.jobStatus == null
                ? "Compressing" : a.jobStatus;
            status.setText(a.jobProgress + "% · " + jobStatus);
        };
        update.run();
        a.pendingJobUiListener = () -> a.main.post(update);
        // Temp file grows between percent ticks; poll the
        // measured size while this screen is attached.
        final boolean[] attached = {true};
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (!attached[0] || !s.running) return;
                update.run();
                a.main.postDelayed(this, 600);
            }
        };
        page.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(
                        View v) {
                    attached[0] = true;
                    a.main.postDelayed(poll, 600);
                }
                @Override public void onViewDetachedFromWindow(
                        View v) {
                    attached[0] = false;
                }
            });

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        a.enterSubScreen("CompressVideoA1:progress",
            () -> showProgress(a, s));
        a.markRefresh();
        a.setScreen(page);
    }

    // --------------------------------------------------- complete

    private static void showComplete(MainActivity a, State s) {
        a.pendingJobUiListener = null;
        MainActivity.ResultData data = s.result;
        if (data == null) {
            renderSetup(a, s);
            return;
        }
        LinearLayout page = Ui.column(a);
        page.addView(header(a, false));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 6),
            Ui.dp(a, 20), Ui.dp(a, 24));
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(Ui.spacer(a, 36));

        FrameLayout check = new FrameLayout(a);
        GradientDrawable checkBg = new GradientDrawable();
        checkBg.setShape(GradientDrawable.OVAL);
        checkBg.setColor(Ui.SELECTION_BLUE);
        check.setBackground(checkBg);
        check.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 84), Ui.dp(a, 84)));
        Ui.IconView checkIcon = Ui.icon(a, "check", 44,
            Color.WHITE);
        check.addView(checkIcon, new FrameLayout.LayoutParams(
            Ui.dp(a, 44), Ui.dp(a, 44), Gravity.CENTER));
        col.addView(check);
        col.addView(Ui.spacer(a, 22));
        TextView title = Ui.text(a, "Compression Complete!",
            21, a.palette.text, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        col.addView(Ui.spacer(a, 10));
        TextView line = Ui.text(a, Logic.a1CompleteLine(
            data.inputBytes, data.outputBytes), 15,
            a.palette.muted, true);
        line.setGravity(Gravity.CENTER);
        col.addView(line);
        if (data.note != null && !data.note.isEmpty()) {
            col.addView(Ui.spacer(a, 8));
            TextView note = Ui.text(a, data.note, 12.5f,
                a.palette.muted, false);
            note.setGravity(Gravity.CENTER);
            col.addView(note);
        }
        col.addView(Ui.spacer(a, 32));

        LinearLayout actions = Ui.row(a);
        TextView share = Ui.text(a, "Share", 15.5f,
            Color.WHITE, true);
        share.setGravity(Gravity.CENTER);
        share.setBackground(Ui.solid(a, Ui.SELECTION_BLUE, 999));
        share.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 54), 1f));
        Ui.ripple(share, a.palette, 999);
        Ui.pressable(share);
        share.setOnClickListener(v -> {
            a.haptic(v);
            shareResult(a, data);
        });
        actions.addView(share);
        actions.addView(Ui.hSpacer(a, 12));
        TextView saved = Ui.text(a, data.saved ? "Saved"
            : "Save", 15.5f, a.palette.text, true);
        saved.setGravity(Gravity.CENTER);
        saved.setBackground(Ui.glass(a, a.palette, 999));
        saved.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 54), 1f));
        saved.setContentDescription(data.saved
            ? "Saved. Tap to open the video."
            : "Save the video");
        Ui.ripple(saved, a.palette, 999);
        Ui.pressable(saved);
        saved.setOnClickListener(v -> {
            a.haptic(v);
            if (!data.saved) {
                a.executor.execute(() -> {
                    Uri uri = a.saveResultNow(data);
                    a.main.post(() -> {
                        if (uri != null) {
                            a.toast("Saved to "
                                + a.prefs.saveFolder()
                                + "/ZyroCompress");
                            showComplete(a, s);
                        } else {
                            a.toast("Could not save the video.");
                        }
                    });
                });
                return;
            }
            openResult(a, data);
        });
        actions.addView(saved);
        col.addView(actions);
        col.addView(Ui.spacer(a, 14));

        boolean canDelete = data.inputUri != null
            && !s.originalDeleted
            && (data.outputUri == null
                || !data.inputUri.equals(data.outputUri));
        TextView delete = Ui.text(a, s.originalDeleted
            ? "Original deleted" : "Delete Original Video", 15,
            canDelete ? Ui.ERROR : a.palette.muted, true);
        delete.setGravity(Gravity.CENTER);
        GradientDrawable deleteBg = new GradientDrawable();
        deleteBg.setColor(Color.TRANSPARENT);
        deleteBg.setCornerRadius(Ui.dp(a, 999));
        deleteBg.setStroke(Math.max(1, Ui.dp(a, 1)),
            canDelete ? Ui.ERROR : a.palette.cardBorder);
        delete.setBackground(deleteBg);
        delete.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        delete.setEnabled(canDelete && !s.deleteBusy);
        Ui.ripple(delete, a.palette, 999);
        Ui.pressable(delete);
        delete.setOnClickListener(v -> {
            a.haptic(v);
            Screens.confirmDialog(a, "Delete original?",
                "The original video will be deleted from "
                    + "your phone. The compressed video "
                    + "stays saved.",
                "Delete", () -> deleteOriginal(a, s, data));
        });
        col.addView(delete);
        col.addView(Ui.spacer(a, 18));
        TextView another = Ui.text(a, "Compress Another Video",
            15, Ui.accentText(a.palette), true);
        another.setGravity(Gravity.CENTER);
        another.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        another.setGravity(Gravity.CENTER);
        Ui.pressable(another);
        another.setOnClickListener(v -> {
            a.hapticTick(v);
            s.result = null;
            s.info = null;
            showEmpty(a);
        });
        col.addView(another);

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        a.enterSubScreen("CompressVideoA1:complete",
            () -> showComplete(a, s));
        a.markRefresh();
        a.setScreen(page);
    }

    private static void shareResult(MainActivity a,
            MainActivity.ResultData data) {
        if (data.outputUri == null) {
            a.toast("Save the video first, then share it.");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("video/mp4");
            intent.putExtra(Intent.EXTRA_STREAM,
                data.outputUri);
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(intent,
                "Share video"));
        } catch (Exception e) {
            a.toast("No app found to share with.");
        }
    }

    private static void openResult(MainActivity a,
            MainActivity.ResultData data) {
        if (data.outputUri == null) {
            a.toast("Saved to " + a.prefs.saveFolder()
                + "/ZyroCompress");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(data.outputUri, "video/mp4");
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(intent);
        } catch (Exception e) {
            a.toast("Saved to " + a.prefs.saveFolder()
                + "/ZyroCompress");
        }
    }

    private static void deleteOriginal(MainActivity a, State s,
            MainActivity.ResultData data) {
        if (data.inputUri == null || s.deleteBusy) return;
        s.deleteBusy = true;
        a.thumbExecutor.execute(() -> {
            boolean deleted = MediaRepository.tryDelete(a,
                data.inputUri);
            a.main.post(() -> {
                if (deleted) {
                    s.deleteBusy = false;
                    s.originalDeleted = true;
                    a.toast("Original deleted.");
                    showComplete(a, s);
                    return;
                }
                // Android 11+: system consent deletes it.
                List<Uri> uris = new ArrayList<>();
                uris.add(data.inputUri);
                android.app.PendingIntent pending =
                    MediaRepository.deleteRequest(a, uris);
                if (pending == null) {
                    s.deleteBusy = false;
                    a.toast("Could not delete the original.");
                    showComplete(a, s);
                    return;
                }
                a.requestMediaConsent(pending, granted -> {
                    s.deleteBusy = false;
                    if (granted) {
                        s.originalDeleted = true;
                        a.toast("Original deleted.");
                    } else {
                        a.toast("Original was not deleted.");
                    }
                    showComplete(a, s);
                });
            });
        });
    }
}
