package com.zyro.compress;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ListView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.EditText;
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

    enum Phase { EMPTY, SETUP, RUNNING, COMPLETE, FAILED }

    /** Single UiState: every Tool 1 screen renders from
     *  this one object, so repaint can never disagree with
     *  itself (ghost-proof by design, audit learning). */
    static final class UiState {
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
        Phase phase = Phase.EMPTY;
        Logic.A1Plan plan;
        long customTargetBytes;
        boolean customTargetGb;
        boolean running;
        boolean cancelling;
        long runningEstimate;
        MainActivity.ResultData result;
        boolean originalDeleted;
        boolean deleteBusy;
        Bitmap thumbCache;
        String thumbCacheUri;
        int pendingDir;
        boolean animateContent;
        int popPreset = -1;
        int popChip = -1;
        boolean audioJustToggled;
        TextView liveEstValue;
        TextView livePctText;
        TextView liveDetailText;
    }

    private static UiState state;
    private static final java.util.LinkedHashMap<String, Bitmap>
        THUMB_CACHE = new java.util.LinkedHashMap<String, Bitmap>(
            64, 0.75f, true) {
            @Override protected boolean removeEldestEntry(
                    Map.Entry<String, Bitmap> eldest) {
                return size() > 90;
            }
        };

    private static UiState stateFor(MainActivity a,
                                  Store.VideoInfo info) {
        if (state == null || state.info == null || info == null
                || state.info.uri == null || info.uri == null
                || !state.info.uri.equals(info.uri)) {
            state = new UiState();
            state.h265 = a.prefs.h265()
                && CompressVideoEngine.h265Offered();
        }
        if (info != null) state.info = info;
        return state;
    }


    // ---- soft smoothness, single layer only: the old view
    // is already removed by setScreen/rebuild, so animating
    // the new content can never paint old+new (no ghost).
    private static void softIn(MainActivity a, View v, int dir) {
        // Ghost-proof (owner video 2027-01-02): Tool 1 has
        // NO alpha/translation/scale animation anywhere.
        // Every frame paints exactly one resting layer over
        // an opaque background, so scroll/tab/slider/chip
        // can never leave a trail. Smoothness = instant
        // swap + haptic + ripple only.
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationX(0);
        v.setTranslationY(0);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    private static void popIn(View v) {
        if (v == null) return;
        v.animate().cancel();
        // Alpha untouched: intentional dimming (audio
        // controls 0.45) must survive flatten.
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    /** One opaque Tool 1 surface: the page paints the theme
     *  background once; column/scroll stay transparent so a
     *  scroll frame is not three full-screen fills stacked
     *  (overdraw jank) and no previous layer shows through. */
    private static void opaque(MainActivity a, View... views) {
        for (int i = 0; i < views.length; i++) {
            if (views[i] == null) continue;
            if (i == 0) {
                views[i].setBackgroundColor(a.palette.bgBottom);
            } else {
                views[i].setBackgroundColor(Color.TRANSPARENT);
            }
        }
    }

    /** Ghost root fix (owner 4-min video): elevation shadows
     *  and ripple expansions paint outside a child's bounds;
     *  inside a ScrollView those pixels are not invalidated
     *  with the child, leaving double/ghost trails on scroll,
     *  drag, tab and slider. Tool 1 is one flat opaque layer:
     *  zero elevation, clipped padding, no ripple anywhere. */
    private static void flatten(View v) {
        if (v == null) return;
        v.setElevation(0f);
        v.setTranslationZ(0f);
        v.animate().cancel();
        v.setAlpha(1f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            g.setClipChildren(true);
            g.setClipToPadding(true);
            for (int i = 0; i < g.getChildCount(); i++) {
                flatten(g.getChildAt(i));
            }
        }
        if (v instanceof ScrollView) {
            ScrollView sv = (ScrollView) v;
            sv.setClipToPadding(true);
            sv.setFadingEdgeLength(0);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        }
    }

    private static Dialog flattenDialog(Dialog d) {
        if (d != null && d.getWindow() != null) {
            flatten(d.getWindow().getDecorView());
        }
        return d;
    }

    // ---- One Tool 1 dialog at a time (owner v85 video root
    // cause): the permission sheet stayed alive under the
    // picker, so closing the picker showed "Allow access"
    // again and every tap stacked another window layer =
    // double/ghost. Every Tool 1 dialog (picker, permission,
    // preview, exact target, warning, gear settings) goes
    // through this registry: showing one dismisses the last,
    // and dismiss always clears the shared sheetOpen flag
    // (preview used to overwrite that listener, leaving
    // sheetOpen stuck true and later sheets silently dead).
    private static Dialog toolDialog;

    private static void dismissToolDialog(MainActivity a) {
        Dialog old = toolDialog;
        toolDialog = null;
        if (old != null && old.isShowing()) old.dismiss();
        if (a != null) a.sheetOpen = false;
    }

    private static Dialog registerToolDialog(MainActivity a,
            Dialog d, Runnable onDismiss) {
        if (d == null) return null;
        toolDialog = d;
        a.sheetOpen = true;
        d.setOnDismissListener(x -> {
            if (toolDialog == d) toolDialog = null;
            a.sheetOpen = false;
            if (onDismiss != null) onDismiss.run();
        });
        return flattenDialog(d);
    }

    /** Preview is the one honest stack: it sits over the
     *  picker/setup and Close returns to exactly that layer.
     *  The registry tracks the parent so sheetOpen and the
     *  one-dialog rule survive the preview closing. */
    private static Dialog registerStackedDialog(
            MainActivity a, Dialog d, Runnable onDismiss) {
        if (d == null) return null;
        final Dialog parent = toolDialog;
        toolDialog = d;
        a.sheetOpen = true;
        d.setOnDismissListener(x -> {
            toolDialog = parent != null && parent.isShowing()
                ? parent : null;
            a.sheetOpen = toolDialog != null;
            if (onDismiss != null) onDismiss.run();
        });
        return flattenDialog(d);
    }

    private static Dialog toolPreviewSheet(MainActivity a,
            View body, Runnable onDismiss) {
        // sheetDialog refuses while sheetOpen; the picker is
        // the tracked parent, so clear the flag for this one
        // stacked sheet and let the registry restore it.
        a.sheetOpen = false;
        Dialog d = Screens.sheetDialog(a, "Preview", body,
            "Close", null);
        return registerStackedDialog(a, d, onDismiss);
    }

    private static Dialog toolSheet(MainActivity a, String title,
            View body, String positiveLabel, Runnable onPositive) {
        dismissToolDialog(a);
        return registerToolDialog(a,
            Screens.sheetDialog(a, title, body, positiveLabel,
                onPositive), null);
    }

    private static Dialog toolSheetValidated(MainActivity a,
            String title, View body, String positiveLabel,
            java.util.function.BooleanSupplier onPositive) {
        dismissToolDialog(a);
        return registerToolDialog(a,
            Screens.sheetDialogValidated(a, title, body,
                positiveLabel, onPositive), null);
    }

    // ------------------------------------------------------ empty

    static void showEmpty(MainActivity a) {
        UiState s = stateFor(a, null);
        if (s.running && a.jobRunning) {
            showProgress(a, s);
            return;
        }
        s.result = null;
        s.error = null;
        s.phase = Phase.EMPTY;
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
        Ui.pressable(circle);
        circle.setClickable(true);
        circle.setOnClickListener(v -> {
            a.haptic(v);
            showPicker(a);
        });
        col.addView(circle);
        softIn(a, circle, 0);
        col.addView(Ui.spacer(a, 28));
        TextView title = Ui.text(a, "Select a video to compress",
            19, a.palette.text, true);
        title.setGravity(Gravity.CENTER);
        title.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        Ui.pressable(title);
        title.setOnClickListener(v -> {
            a.haptic(v);
            showPicker(a);
        });
        col.addView(title);

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        TextView footer = Ui.text(a, savedLine(a), 12.5f,
            a.palette.muted, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 18));
        page.addView(footer);
        opaque(a, page, col, scroll);
        a.enterSubScreen("CompressVideoA1:empty",
            () -> showEmpty(a));
        flatten(page);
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
        bar.setBackgroundColor(a.palette.bgBottom);
        bar.setPadding(Ui.dp(a, 8), Ui.dp(a, 8),
            Ui.dp(a, 8), Ui.dp(a, 4));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!empty) {
            Ui.BackButton back = new Ui.BackButton(a, a.palette);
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
            v -> showToolSettings(a));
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
                v -> {
                    // This sheet dies before the system prompt
                    // and the picker: never two windows stacked.
                    dismissToolDialog(a);
                    a.requestScanPermission(() -> {
                        if (a.hasScanPermission()) showPicker(a);
                        else a.toast(
                            "Video access was not allowed.");
                    });
                }));
            body.addView(Ui.spacer(a, 10));
            TextView files = Ui.tonalButtonFull(a, a.palette,
                "Choose from files", v -> {
                    dismissToolDialog(a);
                    a.pickVideoInfo(info -> show(a, info));
                });
            body.addView(files);
            toolSheet(a, "Select a video", body, "Close", null);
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
        int shown = 45;
        boolean loading = true;
        boolean loadComplete = true;
        int generation;
        final java.util.Map<String, FrameLayout> cells =
            new java.util.HashMap<>();
        LinearLayout segmentedBar;
        FrameLayout clearBtn;
        LinearLayout sheet;
        AbsListView listView;
        int collapsedPx;
        int expandedPx;
        android.animation.ValueAnimator settleAnimator;

        void settleSheet(float fromHeightDp, float toHeightDp,
                float fromTranslationDp) {
            final float density = a.getResources()
                .getDisplayMetrics().density;
            if (settleAnimator != null) settleAnimator.cancel();
            if (fromHeightDp == toHeightDp
                    && fromTranslationDp == 0f) {
                sheet.setTranslationY(0f);
                sheet.setLayerType(View.LAYER_TYPE_NONE, null);
                return;
            }
            settleAnimator = android.animation.ValueAnimator
                .ofFloat(0f, 1f);
            settleAnimator.setDuration(200);
            settleAnimator.setInterpolator(
                new android.view.animation
                    .DecelerateInterpolator(1.6f));
            settleAnimator.addUpdateListener(anim -> {
                float f = (Float) anim.getAnimatedValue();
                float h = fromHeightDp
                    + (toHeightDp - fromHeightDp) * f;
                ViewGroup.LayoutParams lp =
                    sheet.getLayoutParams();
                lp.height = Math.round(h * density);
                sheet.setLayoutParams(lp);
                sheet.setTranslationY(
                    fromTranslationDp * (1f - f) * density);
            });
            settleAnimator.addListener(
                new android.animation.AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(
                            android.animation.Animator anim) {
                        sheet.setLayerType(
                            View.LAYER_TYPE_NONE, null);
                    }
                });
            settleAnimator.start();
        }

        Picker(MainActivity a) { this.a = a; }

        void show() {
            // One dialog at a time, always.
            dismissToolDialog(a);
            dialog = new Dialog(a);
            dialog.setCancelable(true);
            // Fixed full-screen window (owner v85 ghost root
            // cause): the old WRAP_CONTENT bottom window was
            // resized on every drag MOVE while the sheet also
            // translated, so the compositor presented the old
            // and new window buffers together = double layer,
            // and expanded height pushed the footer off-screen.
            // Now the window never resizes: one scrim + one
            // bottom sheet inside it; drag changes only the
            // sheet height/translation inside that one layer,
            // scroll takes the leftover height (weight), so
            // Preview/Done footer is always on screen.
            FrameLayout root = new FrameLayout(a);
            View scrim = new View(a);
            scrim.setBackgroundColor(0x9E000000);
            scrim.setContentDescription("Close video picker");
            scrim.setOnClickListener(v -> dialog.dismiss());
            root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            sheet = Ui.column(a);
            sheet.setBackground(Ui.sheetSurface(a, a.palette));
            sheet.setPadding(Ui.dp(a, 16), Ui.dp(a, 2),
                Ui.dp(a, 16), Ui.dp(a, 12));
            // Real drag handle (owner 2027-01-01 marked it:
            // drag down did nothing). Full-width grab zone;
            // drag down dismisses, drag up expands the grid.
            FrameLayout handle = Ui.sheetHandle(a, a.palette);
            sheet.addView(handle);
            sheet.addView(Ui.spacer(a, 4));
            segmentedBar = (LinearLayout) segmented();
            sheet.addView(segmentedBar);
            sheet.addView(Ui.spacer(a, 12));
            // Recycling list area (owner: main masla smooth
            // scroll): GridView/ListView reuse cells and fling
            // with native physics; the old ScrollView held all
            // 45 thumbnail cells in one huge LinearLayout and
            // remeasured/redrew them on every scroll frame.
            body = Ui.column(a);
            body.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            sheet.addView(body);
            sheet.addView(Ui.spacer(a, 10));
            bottomBar = bottomBar();
            sheet.addView(bottomBar);
            float screenDp = a.getResources()
                .getDisplayMetrics().heightPixels
                / a.getResources().getDisplayMetrics().density;
            collapsedPx = Ui.dp(a, Math.max(360,
                Math.round(screenDp * 0.80f)));
            expandedPx = Ui.dp(a, Math.max(420,
                Math.round(screenDp * 0.94f)));
            FrameLayout.LayoutParams sheetLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    collapsedPx);
            sheetLp.gravity = Gravity.BOTTOM;
            root.addView(sheet, sheetLp);
            dialog.setContentView(root);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
                android.view.WindowManager.LayoutParams attrs =
                    dialog.getWindow().getAttributes();
                attrs.dimAmount = 0f;
                // No window animation: default fade/scale read
                // as ghost/double over the empty screen.
                attrs.windowAnimations = 0;
                dialog.getWindow().setAttributes(attrs);
                dialog.getWindow().clearFlags(
                    android.view.WindowManager.LayoutParams
                        .FLAG_DIM_BEHIND);
            }
            flatten(root);
            attachPickerDrag(handle);
            registerToolDialog(a, dialog, null);
            dialog.show();
            // Instant opaque sheet: no rise/fade ghost.
            load();
        }

        /** Tool 1-local sheet drag inside the fixed window:
         *  height and translation only, window never resizes,
         *  exactly one layer paints during the whole drag. */
        void attachPickerDrag(View handle) {
            final float density = a.getResources()
                .getDisplayMetrics().density;
            View.OnTouchListener drag =
                new View.OnTouchListener() {
                private float downY;
                private float lastY;
                private long lastTime;
                private float velocity;
                private float startHeightDp;
                private boolean active;

                @Override public boolean onTouch(View v,
                        MotionEvent e) {
                    float y = e.getRawY();
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            if (settleAnimator != null) {
                                settleAnimator.cancel();
                                settleAnimator = null;
                            }
                            sheet.setLayerType(
                                View.LAYER_TYPE_HARDWARE, null);
                            downY = y;
                            lastY = y;
                            lastTime = e.getEventTime();
                            velocity = 0f;
                            active = true;
                            startHeightDp = sheet
                                .getLayoutParams().height
                                / density;
                            if (v.getParent() != null) {
                                v.getParent()
                                    .requestDisallowInterceptTouchEvent(
                                        true);
                            }
                            return true;
                        case MotionEvent.ACTION_MOVE: {
                            if (!active) return false;
                            long now = e.getEventTime();
                            if (now > lastTime) {
                                float inst = (y - lastY)
                                    / density * 1000f
                                    / (now - lastTime);
                                velocity = velocity * 0.6f
                                    + inst * 0.4f;
                                lastY = y;
                                lastTime = now;
                            }
                            float dyDp = (y - downY) / density;
                            float collapsedDp =
                                collapsedPx / density;
                            float expandedDp =
                                expandedPx / density;
                            float h = Logic.sheetDragHeightDp(
                                startHeightDp, dyDp,
                                collapsedDp, expandedDp);
                            ViewGroup.LayoutParams lp =
                                sheet.getLayoutParams();
                            int newH = Math.round(h * density);
                            if (lp.height != newH) {
                                lp.height = newH;
                                sheet.setLayoutParams(lp);
                            }
                            sheet.setTranslationY(
                                Logic.sheetDragTranslationDp(
                                    startHeightDp, dyDp,
                                    collapsedDp) * density);
                            return true;
                        }
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL: {
                            if (!active) return false;
                            active = false;
                            float translationDp =
                                sheet.getTranslationY() / density;
                            int outcome = e.getActionMasked()
                                    == MotionEvent.ACTION_CANCEL
                                ? Logic.SHEET_SETTLE
                                : Logic.sheetDragOutcome(
                                    translationDp, velocity);
                            if (outcome
                                    == Logic.SHEET_DISMISS) {
                                dialog.dismiss();
                            } else {
                                // Settle as one layer: height
                                // and translation ease together
                                // in a single animator, never an
                                // instant jump of two values.
                                float collapsedDp =
                                    collapsedPx / density;
                                float expandedDp =
                                    expandedPx / density;
                                float curDp = sheet
                                    .getLayoutParams().height
                                    / density;
                                float targetDp =
                                    Logic.sheetSnapHeightDp(
                                        curDp, velocity,
                                        collapsedDp, expandedDp);
                                settleSheet(curDp, targetDp,
                                    sheet.getTranslationY()
                                        / density);
                            }
                            return true;
                        }
                        default:
                            return false;
                    }
                }
            };
            handle.setOnTouchListener(drag);
            pickerDrag = drag;
            if (listView != null) attachListDrag(listView);
        }

        View.OnTouchListener pickerDrag;

        /** Grid/list scroll conflict, Samsung-style: list
         *  scrolls/flings normally; a downward pull at its
         *  very top hands over to the sheet drag. */
        void attachListDrag(AbsListView list) {
            final View.OnTouchListener drag = pickerDrag;
            if (drag == null) return;
            list.setOnTouchListener(
                new View.OnTouchListener() {
                private float downY;
                private float downX;
                private boolean sheetDrag;

                @Override public boolean onTouch(View v,
                        MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downY = e.getRawY();
                            downX = e.getRawX();
                            sheetDrag = false;
                            return false;
                        case MotionEvent.ACTION_MOVE: {
                            if (sheetDrag) {
                                return drag.onTouch(v, e);
                            }
                            float dy = e.getRawY() - downY;
                            float dx = e.getRawX() - downX;
                            if (listAtTop(list)
                                    && dy > Ui.dp(a, 10)
                                    && dy > Math.abs(dx)) {
                                sheetDrag = true;
                                // Pressed cell/scroll must let
                                // go before the sheet moves.
                                MotionEvent cancel =
                                    MotionEvent.obtain(e);
                                cancel.setAction(
                                    MotionEvent.ACTION_CANCEL);
                                list.dispatchTouchEvent(cancel);
                                cancel.recycle();
                                MotionEvent rebased =
                                    MotionEvent.obtain(e);
                                rebased.setAction(
                                    MotionEvent.ACTION_DOWN);
                                drag.onTouch(v, rebased);
                                rebased.recycle();
                                return drag.onTouch(v, e);
                            }
                            return false;
                        }
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            if (sheetDrag) {
                                sheetDrag = false;
                                return drag.onTouch(v, e);
                            }
                            return false;
                        default:
                            return false;
                    }
                }
            });
        }

        View segmented() {
            LinearLayout seg = Ui.row(a);
            seg.setBackground(segmentTrack(a));
            seg.setPadding(Ui.dp(a, 3), Ui.dp(a, 3),
                Ui.dp(a, 3), Ui.dp(a, 3));
            String[] names = {"Videos", "Collections"};
            for (int i = 0; i < names.length; i++) {
                final boolean collections = i == 1;
                boolean sel = collectionsTab == collections;
                TextView tab = Ui.text(a, names[i], 13.5f,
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
                    shown = 45;
                    rebuild();
                    // New list starts at top: retained scrollY
                    // into a shorter list overlapped rows.
                    scrollListTop();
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
            Ui.pressable(doneBtn);
            doneBtn.setOnClickListener(v -> done());
            bar.addView(doneBtn);
            return bar;
        }

        void load() {
            final int gen = ++generation;
            loading = true;
            rebuild();
            a.scanExecutor.execute(() -> {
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

        boolean listAtTop(AbsListView list) {
            if (list.getFirstVisiblePosition() > 0) return false;
            View first = list.getChildAt(0);
            return first == null
                || first.getTop() >= list.getPaddingTop();
        }

        void scrollListTop() {
            if (listView != null) listView.setSelection(0);
        }

        void rebuild() {
            if (body == null) return;
            // Segmented repaint in place: replacing the view
            // mid-tap painted old+new tabs together (ghost).
            paintSegmented();
            cells.clear();
            body.removeAllViews();
            listView = null;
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
            body.setBackgroundColor(a.palette.dark
                ? 0xFF1D2240 : Color.WHITE);
            flatten(body);
            softIn(a, body, collectionsTab ? 1 : -1);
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
                    ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                    : null);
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
                doneBtn.setAlpha(1f);
                // 0 selected: grey disabled look, never a
                // faded-but-blue active-looking pill.
                doneBtn.setBackground(Ui.solid(a, has
                    ? Ui.SELECTION_BLUE
                    : (a.palette.dark ? 0xFF2A2F4A
                        : 0xFFD8DCE8), 999));
                doneBtn.setTextColor(has ? Color.WHITE
                    : a.palette.muted);
            }
        }

        /** Selection paint in place: only the old and new cell
         *  ring/check change. Rebuilding the whole grid on tap
         *  reloaded every thumbnail and flickered two checks. */

        /** Selection paint in place on visible recycled
         *  cells only: ring/check visibility toggles, the
         *  list never rebuilds or reloads thumbnails. */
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
            for (int i = 0; i < cell.getChildCount(); i++) {
                View child = cell.getChildAt(i);
                if ("a1ring".equals(child.getTag())
                        || "a1check".equals(child.getTag())) {
                    child.setVisibility(sel
                        ? View.VISIBLE : View.GONE);
                }
            }
        }

        /** Smooth-scroll list setup: native fling physics,
         *  recycled cells, no bitmap scrolling cache (that
         *  cache is a classic ghost source), no edge glow,
         *  no fading edge, transparent cache hint. */
        void smoothList(AbsListView list) {
            list.setVerticalScrollBarEnabled(false);
            list.setOverScrollMode(View.OVER_SCROLL_NEVER);
            list.setFadingEdgeLength(0);
            list.setCacheColorHint(Color.TRANSPARENT);
            list.setScrollingCacheEnabled(false);
            list.setClipToPadding(true);
            list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            listView = list;
            attachListDrag(list);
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
                        rebuild();
                        scrollListTop();
                    }));
                body.addView(head);
                body.addView(Ui.spacer(a, 10));
            }
            final List<MediaRepository.Row> visible =
                visibleRows();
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
                        a.pickVideoInfo(info ->
                            CompressVideoScreen.show(a, info));
                    }));
                return;
            }
            // Every video in one recycling grid: no 45-cell
            // cap, no Show more rebuild, fling stays smooth
            // however long the library is.
            GridView grid = new GridView(a);
            grid.setNumColumns(3);
            grid.setHorizontalSpacing(Ui.dp(a, 8));
            grid.setVerticalSpacing(Ui.dp(a, 8));
            grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
            grid.setSelector(new ColorDrawable(
                Color.TRANSPARENT));
            smoothList(grid);
            grid.setAdapter(new BaseAdapter() {
                @Override public int getCount() {
                    return visible.size();
                }
                @Override public Object getItem(int pos) {
                    return visible.get(pos);
                }
                @Override public long getItemId(int pos) {
                    return pos;
                }
                @Override public View getView(int pos,
                        View convert, ViewGroup parent) {
                    return cell(visible.get(pos), convert);
                }
            });
            body.addView(grid);
        }

        static final class CellHolder {
            ImageView thumb;
            TextView duration;
            View ring;
            FrameLayout check;
        }

        View cell(MediaRepository.Row row, View convert) {
            FrameLayout cell;
            CellHolder holder;
            if (convert instanceof FrameLayout
                    && convert.getTag() instanceof CellHolder) {
                cell = (FrameLayout) convert;
                holder = (CellHolder) convert.getTag();
            } else {
                cell = new FrameLayout(a);
                int screenDp = Math.round(a.getResources()
                    .getDisplayMetrics().widthPixels
                    / a.getResources()
                        .getDisplayMetrics().density);
                int cellDp = Math.max(84,
                    (screenDp - 32 - 16) / 3);
                cell.setLayoutParams(
                    new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, cellDp)));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(a.palette.secondary);
                bg.setCornerRadius(Ui.dp(a, 14));
                cell.setBackground(bg);
                cell.setClipToOutline(true);
                cell.setOutlineProvider(
                    new android.view.ViewOutlineProvider() {
                        @Override public void getOutline(
                                View view,
                                android.graphics.Outline outline) {
                            outline.setRoundRect(0, 0,
                                view.getWidth(),
                                view.getHeight(),
                                Ui.dp(a, 14));
                        }
                    });
                holder = new CellHolder();
                holder.thumb = new ImageView(a);
                holder.thumb.setScaleType(
                    ImageView.ScaleType.CENTER_CROP);
                cell.addView(holder.thumb,
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                Ui.IconView play = Ui.icon(a, "play", 22,
                    Color.WHITE);
                FrameLayout.LayoutParams playLp =
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 22), Ui.dp(a, 22));
                playLp.gravity = Gravity.CENTER;
                cell.addView(play, playLp);
                holder.duration = Ui.text(a, "", 11,
                    Color.WHITE, true);
                holder.duration.setBackground(
                    Ui.solid(a, 0xB3000000, 999));
                holder.duration.setPadding(Ui.dp(a, 7),
                    Ui.dp(a, 2), Ui.dp(a, 7), Ui.dp(a, 2));
                FrameLayout.LayoutParams durLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                durLp.gravity = Gravity.BOTTOM | Gravity.END;
                durLp.setMargins(0, 0, Ui.dp(a, 6),
                    Ui.dp(a, 6));
                cell.addView(holder.duration, durLp);
                holder.ring = new View(a);
                holder.ring.setTag("a1ring");
                GradientDrawable ringBg =
                    new GradientDrawable();
                ringBg.setColor(Color.TRANSPARENT);
                ringBg.setCornerRadius(Ui.dp(a, 14));
                ringBg.setStroke(Ui.dp(a, 3),
                    Ui.SELECTION_BLUE);
                holder.ring.setBackground(ringBg);
                cell.addView(holder.ring,
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                holder.check = new FrameLayout(a);
                holder.check.setTag("a1check");
                GradientDrawable checkBg =
                    new GradientDrawable();
                checkBg.setShape(GradientDrawable.OVAL);
                checkBg.setColor(Color.WHITE);
                holder.check.setBackground(checkBg);
                Ui.IconView checkIcon = Ui.icon(a, "check",
                    14, Ui.SELECTION_BLUE);
                holder.check.addView(checkIcon,
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 14), Ui.dp(a, 14),
                        Gravity.CENTER));
                FrameLayout.LayoutParams checkLp =
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 26), Ui.dp(a, 26));
                checkLp.gravity = Gravity.TOP | Gravity.END;
                checkLp.setMargins(0, Ui.dp(a, 6),
                    Ui.dp(a, 6), 0);
                cell.addView(holder.check, checkLp);
                cell.setTag(holder);
                Ui.pressable(cell);
                cell.setClickable(true);
            }
            boolean sel = selected != null
                && row.uri.equals(selected.uri);
            holder.thumb.setImageBitmap(null);
            loadThumb(a, row.uri, holder.thumb);
            holder.duration.setText(
                Logic.formatDuration(row.durationMs));
            holder.ring.setVisibility(sel
                ? View.VISIBLE : View.GONE);
            holder.check.setVisibility(sel
                ? View.VISIBLE : View.GONE);
            cells.put(row.uri.toString(), cell);
            cell.setContentDescription(row.name + ", "
                + Logic.formatDuration(row.durationMs)
                + (sel ? ", selected" : ""));
            cell.setOnClickListener(v -> {
                a.hapticTick(v);
                MediaRepository.Row old = selected;
                // Reference feel: tapping the chosen video
                // again goes straight to setup. Preview
                // stays on the bottom bar.
                if (old != null && row.uri.equals(old.uri)) {
                    done();
                    return;
                }
                selected = row;
                paintSelection(old, selected);
            });
            return cell;
        }

        static final class CollHolder {
            ImageView thumb;
            TextView name;
            TextView count;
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
            final List<Map.Entry<String,
                List<MediaRepository.Row>>> entries =
                new ArrayList<>(groups.entrySet());
            ListView list = new ListView(a);
            list.setDivider(null);
            list.setDividerHeight(0);
            list.setSelector(new ColorDrawable(
                Color.TRANSPARENT));
            smoothList(list);
            list.setAdapter(new BaseAdapter() {
                @Override public int getCount() {
                    return entries.size();
                }
                @Override public Object getItem(int pos) {
                    return entries.get(pos);
                }
                @Override public long getItemId(int pos) {
                    return pos;
                }
                @Override public View getView(int pos,
                        View convert, ViewGroup parent) {
                    Map.Entry<String,
                        List<MediaRepository.Row>> e =
                        entries.get(pos);
                    LinearLayout rowView;
                    CollHolder holder;
                    if (convert instanceof LinearLayout
                            && convert.getTag()
                                instanceof CollHolder) {
                        rowView = (LinearLayout) convert;
                        holder = (CollHolder)
                            convert.getTag();
                    } else {
                        rowView = Ui.row(a);
                        rowView.setMinimumHeight(
                            Ui.dp(a, 64));
                        rowView.setGravity(
                            Gravity.CENTER_VERTICAL);
                        rowView.setPadding(Ui.dp(a, 6),
                            Ui.dp(a, 6), Ui.dp(a, 6),
                            Ui.dp(a, 6));
                        FrameLayout thumbBox =
                            new FrameLayout(a);
                        GradientDrawable bg =
                            new GradientDrawable();
                        bg.setColor(a.palette.secondary);
                        bg.setCornerRadius(Ui.dp(a, 12));
                        thumbBox.setBackground(bg);
                        thumbBox.setClipToOutline(true);
                        thumbBox.setOutlineProvider(
                            new android.view
                                .ViewOutlineProvider() {
                                @Override public void
                                        getOutline(View view,
                                        android.graphics
                                            .Outline outline) {
                                    outline.setRoundRect(0, 0,
                                        view.getWidth(),
                                        view.getHeight(),
                                        Ui.dp(a, 12));
                                }
                            });
                        thumbBox.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                Ui.dp(a, 56), Ui.dp(a, 56)));
                        holder = new CollHolder();
                        holder.thumb = new ImageView(a);
                        holder.thumb.setScaleType(
                            ImageView.ScaleType.CENTER_CROP);
                        thumbBox.addView(holder.thumb,
                            new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                    .MATCH_PARENT));
                        rowView.addView(thumbBox);
                        rowView.addView(Ui.hSpacer(a, 12));
                        LinearLayout texts = Ui.column(a);
                        texts.setLayoutParams(
                            new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
                        holder.name = Ui.text(a, "", 15,
                            a.palette.text, true);
                        holder.name.setSingleLine(true);
                        holder.name.setEllipsize(
                            android.text.TextUtils
                                .TruncateAt.END);
                        texts.addView(holder.name);
                        holder.count = Ui.text(a, "", 12.5f,
                            a.palette.muted, false);
                        texts.addView(holder.count);
                        rowView.addView(texts);
                        rowView.setTag(holder);
                        Ui.pressable(rowView);
                    }
                    holder.name.setText(e.getKey());
                    holder.count.setText(e.getValue().size()
                        + (e.getValue().size() == 1
                            ? " video" : " videos"));
                    holder.thumb.setImageBitmap(null);
                    if (!e.getValue().isEmpty()) {
                        loadThumb(a,
                            e.getValue().get(0).uri,
                            holder.thumb);
                    }
                    rowView.setContentDescription(e.getKey()
                        + ", " + e.getValue().size()
                        + " videos");
                    rowView.setOnClickListener(v -> {
                        a.hapticTick(v);
                        collectionFilter = e.getKey();
                        collectionsTab = false;
                        rebuild();
                        scrollListTop();
                    });
                    return rowView;
                }
            });
            body.addView(list);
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
            Dialog preview = toolPreviewSheet(a, bodyCol, () -> {
                try {
                    player.pauseNow();
                    player.releasePlayer();
                } catch (Exception ignored) {}
            });
            if (preview != null) {
                player.post(() -> {
                    try {
                        player.playRange(0,
                            Math.max(1, selected.durationMs));
                    } catch (Exception ignored) {}
                });
            }
        }

        void closeSheet() {
            // Instant dismiss: slide/fade out painted the
            // sheet over setup (ghost in owner video).
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        }

        void done() {
            if (selected == null) return;
            final Uri uri = selected.uri;
            closeSheet();
            a.scanExecutor.execute(() -> {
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
        UiState s = stateFor(a, info);
        if (s.running && a.jobRunning) {
            showProgress(a, s);
            return;
        }
        renderSetup(a, s);
    }

    /** Single CompressionPlan: estimate card, warning,
     *  suggestion and encode spec all read this one plan
     *  object cached in UiState. */
    private static Logic.A1Plan plan(MainActivity a, UiState s) {
        Store.VideoInfo info = s.info;
        if (info == null) {
            Logic.A1Plan empty = new Logic.A1Plan();
            empty.feasible = false;
            empty.impossible = true;
            s.plan = empty;
            return empty;
        }
        boolean hasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        long target = s.customTargetBytes > 0
            ? s.customTargetBytes
            : s.targetChip >= 0
            ? (long) a.prefs.a1TargetMb()[Math.max(0,
                    Math.min(Logic.A1_TARGET_MB.length - 1,
                        s.targetChip))]
                * Logic.DECIMAL_MB : 0;
        s.plan = Logic.a1Plan(info.width, info.height, info.fps,
            info.durationMs, info.sizeBytes, info.bitrate,
            info.audioBitrate, hasAudio, s.preset,
            target, target > 0 ? 2 : 1,
            s.h265, s.resolutionChoice, s.fpsChoice,
            s.audioChoice, s.removeAudio);
        return s.plan;
    }

    /** Candidate plan for a typed target, without mutating
     *  state: the custom sheet previews estimate/warning
     *  live and Cancel leaves nothing stale behind. */
    private static Logic.A1Plan planForTarget(MainActivity a,
            UiState s, long targetBytes) {
        Store.VideoInfo info = s.info;
        if (info == null) {
            Logic.A1Plan empty = new Logic.A1Plan();
            empty.feasible = false;
            empty.impossible = true;
            return empty;
        }
        boolean hasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        return Logic.a1Plan(info.width, info.height, info.fps,
            info.durationMs, info.sizeBytes, info.bitrate,
            info.audioBitrate, hasAudio, s.preset,
            targetBytes, targetBytes > 0 ? 2 : 1,
            s.h265, s.resolutionChoice, s.fpsChoice,
            s.audioChoice, s.removeAudio);
    }

    /** Exact target size sheet: user types own MB/GB like
     *  the reference Compress app. Saved file is never
     *  above the typed ceiling (exact-limit encode path);
     *  it may be smaller to keep quality. Impossible sizes
     *  stay in the sheet with a one-tap sensible fill. */
    private static void showCustomTargetSheet(MainActivity a,
                                              UiState s) {
        LinearLayout body = Ui.column(a);
        final Dialog[] sheetRef = new Dialog[1];
        final boolean[] gb = {s.customTargetGb};
        EditText input = new EditText(a);
        input.setSingleLine(true);
        input.setGravity(Gravity.CENTER);
        input.setTextSize(34);
        input.setTextColor(a.palette.text);
        input.setHintTextColor(a.palette.muted);
        input.setHint("12.5");
        input.setInputType(android.text.InputType
            .TYPE_CLASS_NUMBER
            | android.text.InputType
                .TYPE_NUMBER_FLAG_DECIMAL);
        input.setBackground(Ui.glass(a, a.palette, 18));
        input.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        input.setMinimumHeight(Ui.dp(a, 72));
        input.setContentDescription("Exact target size value");
        long prefill = s.customTargetBytes > 0
            ? s.customTargetBytes
            : s.plan != null && s.plan.targetBytes > 0
            ? s.plan.targetBytes
            : s.plan != null ? s.plan.estimateBytes : 0;
        if (prefill > 0) {
            input.setText(Logic.a1ExactInputText(prefill,
                gb[0]));
            input.setSelection(input.getText().length());
        }
        LinearLayout unitRow = Ui.row(a);
        TextView[] unitBtns = new TextView[2];
        String[] units = {"MB", "GB"};
        TextView byteLine = Ui.text(a, "", 13,
            a.palette.muted, false);
        byteLine.setGravity(Gravity.CENTER);
        byteLine.setMinimumHeight(Ui.dp(a, 24));
        TextView planLine = Ui.text(a, "", 13.5f,
            a.palette.text, true);
        planLine.setGravity(Gravity.CENTER);
        planLine.setMinimumHeight(Ui.dp(a, 44));
        TextView suggest = Ui.text(a, "", 14,
            Ui.accentText(a.palette), true);
        suggest.setGravity(Gravity.CENTER);
        suggest.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        suggest.setVisibility(View.GONE);
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            for (int i = 0; i < 2; i++) {
                boolean sel = gb[0] == (i == 1);
                unitBtns[i].setBackground(sel
                    ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                    : Ui.glass(a, a.palette, 999));
                unitBtns[i].setTextColor(sel ? Color.WHITE
                    : a.palette.text);
            }
            long bytes = Logic.a1ExactTargetBytes(
                input.getText().toString(), gb[0]);
            if (bytes <= 0) {
                byteLine.setText("Enter a size above zero, "
                    + "up to 100 GB.");
                byteLine.setTextColor(Ui.ERROR);
                planLine.setText("");
                suggest.setVisibility(View.GONE);
                return;
            }
            byteLine.setTextColor(a.palette.muted);
            byteLine.setText(Logic.exactTargetLabel(bytes));
            Logic.A1Plan cand = planForTarget(a, s, bytes);
            if (cand.impossible) {
                planLine.setText("Too small for this video. "
                    + "Smallest sensible about "
                    + cand.smallestMb + " MB.");
                planLine.setTextColor(Ui.ERROR);
            } else if (cand.alreadySmaller) {
                planLine.setText("Already smaller than this "
                    + "target. Best quality is kept.");
                planLine.setTextColor(a.palette.text);
            } else {
                planLine.setText("Estimated "
                    + Logic.formatBytes(cand.estimateBytes)
                    + " \u00b7 " + cand.outWidth + "x"
                    + cand.outHeight + " \u00b7 "
                    + cand.outFps + "fps"
                    + (cand.steppedDown
                        ? ". Quality will drop to fit."
                        : ""));
                planLine.setTextColor(a.palette.text);
            }
            if (cand.suggestedTargetMb > 0) {
                suggest.setText("Use "
                    + cand.suggestedTargetMb + " MB instead");
                suggest.setVisibility(View.VISIBLE);
                suggest.setOnClickListener(v -> {
                    a.hapticTick(v);
                    gb[0] = false;
                    input.setText(Long.toString(
                        cand.suggestedTargetMb));
                    input.setSelection(
                        input.getText().length());
                    refresh[0].run();
                });
            } else {
                suggest.setVisibility(View.GONE);
            }
        };
        for (int i = 0; i < 2; i++) {
            final boolean isGb = i == 1;
            TextView b = Ui.text(a, units[i], 15,
                a.palette.text, true);
            b.setGravity(Gravity.CENTER);
            b.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            b.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            b.setContentDescription(units[i] + " unit");
            Ui.pressable(b);
            b.setOnClickListener(v -> {
                a.hapticTick(v);
                long cur = Logic.a1ExactTargetBytes(
                    input.getText().toString(), gb[0]);
                gb[0] = isGb;
                if (cur > 0) {
                    input.setText(Logic.a1ExactInputText(
                        cur, gb[0]));
                    input.setSelection(
                        input.getText().length());
                }
                refresh[0].run();
            });
            unitBtns[i] = b;
            if (i > 0) unitRow.addView(Ui.hSpacer(a, 10));
            unitRow.addView(b);
        }
        input.addTextChangedListener(
            new android.text.TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence c, int st, int n,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence c, int st, int b,
                        int n) { refresh[0].run(); }
                @Override public void afterTextChanged(
                        android.text.Editable e) {}
            });
        body.addView(input);
        body.addView(Ui.spacer(a, 12));
        body.addView(unitRow);
        body.addView(Ui.spacer(a, 10));
        body.addView(byteLine);
        body.addView(planLine);
        body.addView(suggest);
        TextView helper = Ui.text(a,
            "Saved file is never above this size. "
            + "It may be smaller to keep quality.",
            12.5f, a.palette.muted, false);
        helper.setGravity(Gravity.CENTER);
        body.addView(Ui.spacer(a, 6));
        body.addView(helper);
        if (s.customTargetBytes > 0) {
            body.addView(Ui.spacer(a, 14));
            body.addView(Ui.tonalButtonFull(a, a.palette,
                "Clear custom target", v -> {
                    a.hapticTick(v);
                    s.customTargetBytes = 0;
                    s.error = null;
                    if (sheetRef[0] != null) {
                        sheetRef[0].dismiss();
                    }
                    a.markRefresh();
                    renderSetup(a, s);
                }));
        }
        refresh[0].run();
        sheetRef[0] = toolSheetValidated(a,
            "Exact target size",
            body, "Use target", () -> {
                long bytes = Logic.a1ExactTargetBytes(
                    input.getText().toString(), gb[0]);
                if (bytes <= 0) {
                    a.hapticError();
                    refresh[0].run();
                    return false;
                }
                Logic.A1Plan cand =
                    planForTarget(a, s, bytes);
                if (cand.impossible) {
                    a.hapticError();
                    refresh[0].run();
                    return false;
                }
                s.customTargetBytes = bytes;
                s.customTargetGb = gb[0];
                s.targetChip = -1;
                s.error = null;
                // Render after the sheet dismisses, never
                // rebuild under the dim (flash/ghost).
                body.post(() -> {
                    a.markRefresh();
                    renderSetup(a, s);
                });
                return true;
            });
        input.post(() -> {
            input.requestFocus();
            android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod
                    .InputMethodManager) a.getSystemService(
                    android.content.Context
                        .INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(input,
                    android.view.inputmethod
                        .InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    private static void renderSetup(MainActivity a, UiState s) {
        if (s.info == null) { showEmpty(a); return; }
        s.phase = Phase.SETUP;
        Store.VideoInfo info = s.info;
        Logic.A1Plan plan = plan(a, s);
        LinearLayout page = Ui.column(a);
        page.addView(header(a, false));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        // v1.14.78 proportions (owner: that design was cool):
        // 20dp sides, roomy spacers, no oversized cards.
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
        LinearLayout tabCol = Ui.column(a);
        if (s.tab == 0) {
            presetsTab(a, s, tabCol);
        } else if (s.tab == 1) {
            videoTab(a, s, plan, tabCol);
        } else {
            audioTab(a, s, tabCol);
        }
        col.addView(tabCol);
        if (s.animateContent) {
            s.animateContent = false;
            softIn(a, tabCol, s.pendingDir);
        }

        ScrollView scroll = a.scroll(col);
        opaque(a, page, col, scroll);
        page.addView(scroll);
        page.addView(startBar(a, s, plan));
        a.enterSubScreen("CompressVideoA1:setup:" + info.uri,
            () -> renderSetup(a, s));
        flatten(page);
        a.setScreen(page);
    }

    private static View estimateCard(MainActivity a, UiState s,
                                     Logic.A1Plan plan) {
        // v1.14.77 owner-approved design restored exactly:
        // thumbnail + filename card, Original -> Estimated,
        // "% smaller" centred, one detail line under.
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
        loadThumb(a, info.uri, thumb);
        Ui.IconView play = Ui.icon(a, "play", 20, Color.WHITE);
        thumbBox.addView(play, new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
        thumbBox.setContentDescription("Preview " + info.name);
        Ui.pressable(thumbBox);
        thumbBox.setClickable(true);
        thumbBox.setOnClickListener(v -> {
            a.hapticTick(v);
            LinearLayout bodyCol = Ui.column(a);
            Ui.PlayerView player = new Ui.PlayerView(a,
                a.palette, info.uri, 220);
            bodyCol.addView(player);
            Dialog preview = toolPreviewSheet(a, bodyCol, () -> {
                try {
                    player.pauseNow();
                    player.releasePlayer();
                } catch (Exception ignored) {}
            });
            if (preview != null) {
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
        name.setMaxLines(2);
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
        TextView estValue = Ui.text(a, plan.impossible
            ? "—" : plan.estimateBytes > 0
            ? Logic.formatBytes(plan.estimateBytes) : "—",
            20, Ui.accentText(a.palette), true);
        estValue.setGravity(Gravity.END);
        s.liveEstValue = estValue;
        estimated.addView(estValue);
        sizes.addView(estimated);
        card.addView(sizes);
        if (info.sizeBytes > 0 && plan.estimateBytes > 0) {
            int pct = Logic.smallerPercent(info.sizeBytes,
                plan.estimateBytes);
            TextView pctText = Ui.text(a, plan.impossible
                ? "Smallest sensible about "
                    + plan.smallestMb + " MB"
                : plan.alreadySmaller
                ? "Already smaller than this target"
                : pct > 0 ? pct + "% smaller"
                : pct < 0 ? (-pct) + "% bigger (Higher Quality)"
                : "About the same size", 12.5f,
                Ui.accentText(a.palette), true);
            pctText.setGravity(Gravity.CENTER);
            s.livePctText = pctText;
            card.addView(Ui.spacer(a, 6));
            card.addView(pctText);
        }
        card.addView(Ui.spacer(a, 8));
        String detail = plan.outWidth + "x" + plan.outHeight
            + " · " + Logic.formatDuration(info.durationMs)
            + " · " + plan.outFps + "fps · "
            + (s.h265 ? "H.265" : "H.264")
            + (plan.audioBitrate > 0
                ? " · " + (plan.audioBitrate / 1000) + "k audio"
                : " · no audio");
        TextView detailText = Ui.text(a, detail, 12.5f,
            a.palette.muted, false);
        detailText.setGravity(Gravity.CENTER);
        s.liveDetailText = detailText;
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

    /** Grey segmented track so the selected segment is
     *  visible in both themes (never white on white). */
    private static GradientDrawable segmentTrack(MainActivity a) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(a.palette.dark ? 0xFF1D2240 : 0xFFE8EBF3);
        d.setCornerRadius(Ui.dp(a, 999));
        d.setStroke(Math.max(1, Ui.dp(a, 1)),
            a.palette.cardBorder);
        return d;
    }

    /** Reference slim slider: 3dp track, 14dp thumb,
     *  inside the full 48dp touch height. */
    private static void styleSlimSeekBar(MainActivity a,
            SeekBar bar) {
        int trackH = Ui.dp(a, 3);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.dark ? 0xFF3A4066 : 0xFFCBD3E6);
        bg.setCornerRadius(trackH / 2f);
        bg.setSize(0, trackH);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(Ui.SELECTION_BLUE);
        fill.setCornerRadius(trackH / 2f);
        fill.setSize(0, trackH);
        android.graphics.drawable.ClipDrawable clip =
            new android.graphics.drawable.ClipDrawable(fill,
                Gravity.LEFT,
                android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers =
            new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(Ui.SELECTION_BLUE);
        thumb.setStroke(Math.max(1, Ui.dp(a, 2)), Color.WHITE);
        thumb.setSize(Ui.dp(a, 14), Ui.dp(a, 14));
        bar.setThumb(thumb);
        bar.setPadding(Ui.dp(a, 10), Ui.dp(a, 8),
            Ui.dp(a, 10), Ui.dp(a, 8));
    }

    /** Reference Compressor target slider: thick rounded
     *  bar with a vertical line handle extending above and
     *  below the track. Own drawing, v77 colours. */
    private static void styleReferenceTargetSeekBar(
            MainActivity a, SeekBar bar) {
        int trackH = Ui.dp(a, 16);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.dark ? 0xFF343B5E : 0xFFCBD3E6);
        bg.setCornerRadius(trackH / 2f);
        bg.setSize(0, trackH);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(a.palette.dark ? 0xFF8FB8FF
            : Ui.SELECTION_BLUE);
        fill.setCornerRadius(trackH / 2f);
        fill.setSize(0, trackH);
        android.graphics.drawable.ClipDrawable clip =
            new android.graphics.drawable.ClipDrawable(fill,
                Gravity.LEFT,
                android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers =
            new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        int inset = Ui.dp(a, 16);
        layers.setLayerInset(0, 0, inset, 0, inset);
        layers.setLayerInset(1, 0, inset, 0, inset);
        bar.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setColor(a.palette.dark ? 0xFF8FB8FF
            : Ui.SELECTION_BLUE);
        thumb.setCornerRadius(Ui.dp(a, 3));
        thumb.setSize(Ui.dp(a, 5), Ui.dp(a, 44));
        bar.setThumb(thumb);
        bar.setThumbOffset(Ui.dp(a, 2));
        bar.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
        bar.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
    }

    private static View segmentedTabs(MainActivity a, UiState s) {
        LinearLayout seg = Ui.row(a);
        seg.setBackground(Ui.glass(a, a.palette, 999));
        seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4),
            Ui.dp(a, 4), Ui.dp(a, 4));
        String[] names = {"Presets", "Video", "Audio"};
        for (int i = 0; i < names.length; i++) {
            final int tab = i;
            boolean sel = s.tab == i;
            // v1.14.77: blue filled selected tab, no icons.
            TextView item = Ui.text(a, names[i], 14,
                sel ? Color.WHITE : a.palette.muted, true);
            item.setGravity(Gravity.CENTER);
            if (sel) {
                item.setBackground(Ui.solid(a,
                    Ui.SELECTION_BLUE, 999));
            }
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            item.setContentDescription(names[i] + " tab");
            Ui.pressable(item);
            item.setOnClickListener(v -> {
                a.hapticTick(v);
                if (s.tab == tab) return;
                s.pendingDir = tab > s.tab ? 1 : -1;
                s.tab = tab;
                s.animateContent = false;
                // No markRefresh: tab switch starts at top
                // (v1.14.78). Restoring old scrollY into
                // different-height tab content clipped rows
                // under header/Start = overlap in video.
                renderSetup(a, s);
            });
            seg.addView(item);
        }
        return seg;
    }

    private static void presetsTab(MainActivity a, UiState s,
                                   LinearLayout col) {
        String[][] presets = {
            {"High", "Optimized bitrate only"},
            {"Medium", "1080p · 30fps"},
            {"Low", "720p · 30fps"}};
        for (int i = 0; i < presets.length; i++) {
            final int preset = i;
            boolean sel = s.preset == i && s.targetChip < 0
                && s.customTargetBytes <= 0;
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
                    Ui.SELECTION_BLUE);
                check.addView(checkIcon,
                    new FrameLayout.LayoutParams(
                        Ui.dp(a, 16), Ui.dp(a, 16),
                        Gravity.CENTER));
                check.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        Ui.dp(a, 28), Ui.dp(a, 28)));
                row.addView(check);
                if (s.popPreset == preset) {
                    s.popPreset = -1;
                    popIn(check);
                }
            }
            card.addView(row);
            card.setContentDescription(presets[i][0]
                + (sel ? ", selected" : ""));
            card.setOnClickListener(v -> {
                a.hapticTick(v);
                s.popPreset = preset;
                s.preset = preset;
                s.targetChip = -1;
                s.customTargetBytes = 0;
                s.resolutionChoice =
                    Logic.a1PresetResolutionChoice(preset);
                s.fpsChoice = Logic.a1PresetFpsChoice(preset);
                s.error = null;
                a.markRefresh();
                renderSetup(a, s);
            });
            col.addView(card);
            col.addView(Ui.spacer(a, 8));
        }
        col.addView(Ui.spacer(a, 6));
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
            TextView label = Ui.text(a,
                a.prefs.a1TargetMb()[i] + " MB", 15,
                sel ? Color.WHITE : a.palette.text, true);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            chip.addView(label);
            TextView chipName = Ui.text(a,
                Logic.A1_TARGET_NAMES[i], 12,
                sel ? 0xFFDCEBFF : a.palette.muted, false);
            chipName.setGravity(Gravity.CENTER);
            chipName.setSingleLine(true);
            chip.addView(chipName);
            chip.setContentDescription("Target "
                + a.prefs.a1TargetMb()[i] + " MB for "
                + Logic.A1_TARGET_NAMES[i]
                + (sel ? ", selected" : ""));
            Ui.pressable(chip);
            chip.setClickable(true);
            if (sel && s.popChip == chipIndex) {
                s.popChip = -1;
                popIn(chip);
            }
            chip.setOnClickListener(v -> {
                a.hapticTick(v);
                s.popChip = chipIndex;
                s.targetChip = sel ? -1 : chipIndex;
                s.customTargetBytes = 0;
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

    private static void videoTab(MainActivity a, UiState s,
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
        // Tap the MB value to type your own exact size.
        long srcBytes = s.info == null ? 0 : s.info.sizeBytes;
        long exactTarget = s.customTargetBytes > 0
            ? s.customTargetBytes
            : s.targetChip >= 0
            ? (long) a.prefs.a1TargetMb()[Math.max(0,
                    Math.min(Logic.A1_TARGET_MB.length - 1,
                        s.targetChip))] * Logic.DECIMAL_MB : 0;
        // Thumb and MB are one value: exact target (capped
        // at original) or the live estimate. Never mismatch.
        long displayBytes = exactTarget > 0
            ? exactTarget : headPlan.estimateBytes;
        TextView targetValue = Ui.text(a,
            displayBytes > 0
                ? Logic.formatBytes(displayBytes)
                : "Custom", 14,
            Ui.accentText(a.palette), true);
        targetValue.setGravity(Gravity.CENTER);
        targetValue.setSingleLine(true);
        targetValue.setPadding(Ui.dp(a, 14), Ui.dp(a, 8),
            0, Ui.dp(a, 8));
        targetValue.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        targetValue.setContentDescription(
            "Exact target size, tap to type MB or GB");
        Ui.pressable(targetValue);
        targetValue.setClickable(true);
        targetValue.setOnClickListener(v -> {
            a.hapticTick(v);
            showCustomTargetSheet(a, s);
        });
        targetHead.addView(targetValue);
        col.addView(targetHead);
        SeekBar slider = new SeekBar(a);
        // Full control: thumb = exact target bytes, log
        // range smallest feasible -> original size.
        final int sliderMax = 10000;
        final long rangeMin = Logic.a1TargetSliderMinBytes(
            srcBytes, s.info == null ? 0 : s.info.durationMs);
        final long rangeMax = Math.max(
            Math.max(srcBytes, displayBytes), rangeMin);
        slider.setMax(sliderMax);
        slider.setProgress(Logic.a1TargetProgressForBytes(
            displayBytes, sliderMax, rangeMin, rangeMax));
        slider.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        Ui.styleSeekBar(slider, a.palette);
        styleReferenceTargetSeekBar(a, slider);
        slider.setContentDescription("Target size");
        LinearLayout sliderLabels = Ui.row(a);
        String[] labels = {"Less Space", "Balanced",
            "Higher Quality"};
        TextView[] labelViews = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView label = Ui.text(a, labels[i], 12.5f,
                a.palette.muted, false);
            label.setSingleLine(true);
            label.setGravity(i == 0 ? Gravity.START
                : i == 2 ? Gravity.END : Gravity.CENTER);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            labelViews[i] = label;
            sliderLabels.addView(label);
        }
        java.util.function.IntConsumer paintLabels = progress -> {
            for (TextView labelView : labelViews) {
                labelView.setTextColor(a.palette.muted);
            }
        };
        paintLabels.accept(slider.getProgress());
        LinearLayout warningSlot = Ui.column(a);
        final String[] warningKey = {""};
        java.util.function.Consumer<Logic.A1Plan> paintWarning =
            livePlan -> {
                // Reference small warning only when the
                // target is impossible, only in Video tab.
                // Stepped-down quality is normal compressing,
                // never a huge warning in Audio/Presets.
                boolean show = livePlan.impossible;
                String key = show ? livePlan.impossible + ":"
                    + livePlan.suggestedTargetMb + ":"
                    + livePlan.smallestMb : "";
                if (key.equals(warningKey[0])) return;
                warningKey[0] = key;
                warningSlot.removeAllViews();
                if (show) {
                    warningSlot.addView(Ui.spacer(a, 14));
                    warningSlot.addView(
                        impossibleWarning(a, s, livePlan));
                }
            };
        paintWarning.accept(headPlan);
        slider.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(
                        SeekBar bar, int progress,
                        boolean fromUser) {
                    if (!fromUser) return;
                    long bytes = Logic
                        .a1TargetBytesForProgress(progress,
                            sliderMax, rangeMin, rangeMax);
                    s.customTargetBytes = bytes;
                    s.customTargetGb = false;
                    s.targetChip = -1;
                    paintLabels.accept(progress);
                    targetValue.setText(
                        Logic.formatBytes(bytes));
                    Logic.A1Plan live = plan(a, s);
                    if (s.liveEstValue != null) {
                        s.liveEstValue.setText(live.impossible
                            ? "\u2014"
                            : Logic.formatBytes(
                                live.estimateBytes));
                    }
                    if (s.livePctText != null
                            && srcBytes > 0
                            && live.estimateBytes > 0) {
                        int pct = Logic.smallerPercent(
                            srcBytes, live.estimateBytes);
                        s.livePctText.setText(live.impossible
                            ? "Smallest sensible about "
                                + live.smallestMb + " MB"
                            : live.alreadySmaller
                            ? "Already smaller than this target"
                            : pct > 0 ? pct + "% smaller"
                            : pct < 0 ? (-pct)
                                + "% bigger (Higher Quality)"
                            : "About the same size");
                    }
                    if (s.liveDetailText != null) {
                        s.liveDetailText.setText(live.outWidth
                            + "x" + live.outHeight + " \u00b7 "
                            + Logic.formatDuration(
                                s.info.durationMs)
                            + " \u00b7 " + live.outFps
                            + "fps \u00b7 "
                            + (s.h265 ? "H.265" : "H.264")
                            + (live.audioBitrate > 0
                                ? " \u00b7 "
                                    + (live.audioBitrate / 1000)
                                    + "k audio"
                                : " \u00b7 no audio"));
                    }
                    paintWarning.accept(live);
                }
                @Override public void onStartTrackingTouch(
                        SeekBar bar) {}
                @Override public void onStopTrackingTouch(
                        SeekBar bar) {
                    bar.animate().cancel();
                    a.hapticTick(bar);
                    a.markRefresh();
                    renderSetup(a, s);
                }
            });
        col.addView(slider);
        col.addView(sliderLabels);
        col.addView(warningSlot);
        col.addView(Ui.spacer(a, 16));

        col.addView(Ui.text(a, "Encoding", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        boolean h265Available =
            CompressVideoEngine.h265Offered();
        col.addView(chipRow(a,
            new String[]{"H.264 (Compat)",
                h265Available ? "H.265 (Efficient)"
                    : "H.265 (Not on this phone)"},
            s.h265 ? 1 : 0, choice -> {
                if (choice == 1 && !h265Available) {
                    a.toast("This phone has no H.265 encoder.");
                    return;
                }
                s.h265 = choice == 1;
                a.markRefresh();
                renderSetup(a, s);
            }));
        col.addView(Ui.spacer(a, 20));

        col.addView(Ui.text(a, "Resolution", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        col.addView(chipRow(a,
            new String[]{"Original \u00b7 "
                + Math.min(s.info.width, s.info.height) + "p", "1080p",
                "3/4", "720p"},
            s.resolutionChoice, choice -> {
                s.resolutionChoice = choice;
                s.preset = Logic.A1_PRESET_CUSTOM;
                a.markRefresh();
                renderSetup(a, s);
            }));
        col.addView(Ui.spacer(a, 16));

        col.addView(Ui.text(a, "Framerate", 13.5f,
            a.palette.muted, true));
        col.addView(Ui.spacer(a, 10));
        col.addView(chipRow(a,
            new String[]{"Original \u00b7 "
                + (s.info.fps > 0 ? s.info.fps : 30),
                "60fps", "30fps"},
            s.fpsChoice, choice -> {
                s.fpsChoice = choice;
                s.preset = Logic.A1_PRESET_CUSTOM;
                a.markRefresh();
                renderSetup(a, s);
            }));
    }

    private static View choiceCard(MainActivity a, String title,
            String sub, boolean sel, Runnable onTap) {
        // v1.14.77: blue filled selected, no radio dot.
        LinearLayout card = Ui.card(a, a.palette);
        card.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 6),
            Ui.dp(a, 14), Ui.dp(a, 6));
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
                disabled ? a.palette.muted
                    : sel ? Color.WHITE : a.palette.text, true);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0);
            chip.setBackground(Ui.slimSurface(a, disabled
                ? Ui.solid(a, a.palette.dark ? 0xFF2A2F4A
                    : 0xFFD8DCE8, 999)
                : sel ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                : Ui.glass(a, a.palette, 999), 5));
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN),
                    i == 0 && names.length > 3 ? 1.55f : 1f);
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
            UiState s, Logic.A1Plan plan) {
        LinearLayout card = Ui.column(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.palette.dark ? 0xFF3A2E14 : 0xFFFFF3D6);
        bg.setCornerRadius(Ui.dp(a, 999));
        bg.setStroke(Math.max(1, Ui.dp(a, 1)),
            a.palette.dark ? 0xFF8A6D2F : 0xFFE8C877);
        card.setBackground(bg);
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        card.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        LinearLayout row = Ui.row(a);
        Ui.IconView info = Ui.icon(a, "info", 18, 0xFFB7791F);
        row.addView(info);
        row.addView(Ui.hSpacer(a, 10));
        TextView text = Ui.text(a, plan.impossible
            ? "Target size not possible, tap for info"
            : "Target size not possible, tap for info",
            13.5f, a.palette.dark ? 0xFFFFE1A8 : 0xFF7A5410,
            true);
        text.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);
        card.addView(row);
        card.setContentDescription(plan.impossible
            ? "This target is too small. Tap for details."
            : "Quality will drop to fit. Tap for details.");
        Ui.pressable(card);
        card.setClickable(true);
        Ui.pressable(card);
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
            toolSheet(a, plan.impossible
                ? "Target too small" : "Quality will drop",
                Ui.text(a, body, 13.5f, a.palette.muted, false),
                "Close", null);
        });
        return card;
    }

    private static void audioTab(MainActivity a, UiState s,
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
        removeTexts.addView(Ui.text(a, "Remove Audio", 15,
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
            s.audioJustToggled = true;
            toggle.setOn(s.removeAudio, true);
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
        styleSlimSeekBar(a, volume);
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
        // Remove Audio: controls collapse/expand smoothly,
        // single layer height animation. No-audio stays
        // visible but dimmed and truly disabled.
        if (hasAudio && s.removeAudio) {
            if (s.audioJustToggled) {
                s.audioJustToggled = false;
                controls.post(() -> animateHeight(a, controls,
                    controls.getHeight(), 0, true));
            } else {
                controls.setVisibility(View.GONE);
            }
        } else if (hasAudio && s.audioJustToggled) {
            s.audioJustToggled = false;
            controls.post(() -> animateHeight(a, controls,
                0, controls.getHeight(), false));
        }
    }

    private static void animateHeight(MainActivity a,
            View v, int from, int to, boolean hideAtEnd) {
        // Instant show/hide, no height/alpha animation:
        // travelling content over transparent scroll was
        // a ghost source in the owner video.
        v.animate().cancel();
        v.setAlpha(1f);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            v.setLayoutParams(lp);
        }
        v.setVisibility(hideAtEnd ? View.GONE : View.VISIBLE);
    }

    private static View startBar(MainActivity a, UiState s,
                                 Logic.A1Plan plan) {
        LinearLayout bar = Ui.column(a);
        bar.setBackgroundColor(a.palette.bgBottom);
        bar.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 16));
        boolean blocked = plan.impossible;
        TextView start = Ui.text(a, blocked
            ? "Target too small" : "Start Compression", 16,
            blocked ? a.palette.muted
                : a.palette.dark ? Color.WHITE : 0xFF1557B8,
            true);
        start.setGravity(Gravity.CENTER);
        start.setBackground(Ui.solid(a, blocked
            ? (a.palette.dark ? 0xFF2A2F4A : 0xFFD8DCE8)
            : (a.palette.dark ? 0xFF1D3A66 : 0xFFD9E9FF),
            999));
        start.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 56)));
        start.setContentDescription(blocked
            ? "Target too small. Smallest sensible is "
                + plan.smallestMb + " MB"
            : "Start Compression");
        Ui.pressable(start);
        start.setOnClickListener(v -> {
            a.haptic(v);
            start(a, s, plan);
        });
        bar.addView(start);
        return bar;
    }

    private static void start(MainActivity a, UiState s,
                              Logic.A1Plan plan) {
        Store.VideoInfo info = s.info;
        if (info == null || info.uri == null
                || info.durationMs <= 0) {
            a.toast("Could not read that video. "
                + "Try another file.");
            return;
        }
        if (a.jobRunning || !a.jobQueue.isEmpty()
                || a.sampleRunning || a.queuePaused
                || a.currentJob != null) {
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
        String presetName = s.customTargetBytes > 0
            ? "Custom"
            : s.targetChip >= 0
            ? Logic.A1_TARGET_NAMES[s.targetChip]
            : s.preset == Logic.A1_PRESET_HIGH ? "High"
            : s.preset == Logic.A1_PRESET_LOW ? "Low"
            : "Medium";
        String outName = Logic.a1Filename(
            a.prefs.a1FilenamePattern(), info.name,
            presetName, plan.estimateBytes, plan.outHeight,
            a.dateStamp());
        s.running = true;
        s.cancelling = false;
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
                    if (msg != null && msg.toLowerCase(
                            java.util.Locale.US)
                            .contains("cancel")) {
                        s.error = null;
                        renderSetup(a, s);
                        return;
                    }
                    s.error = msg;
                    a.hapticError();
                    showFailure(a, s);
                }
            });
        showProgress(a, s);
    }

    private static void saveCopy(MainActivity a, UiState s,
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
        String outName = Logic.a1Filename(
            a.prefs.a1FilenamePattern(), info.name,
            s.targetChip >= 0
                ? Logic.A1_TARGET_NAMES[s.targetChip]
                : "Custom",
            info.sizeBytes, info.height, a.dateStamp());
        a.executor.execute(() -> {
          try {
            SaveVerify.Saved saved =
                SaveVerify.copyOriginalVerified(a, info.uri,
                    outName, a.prefs.saveFolder());
            a.jobRunning = false;
            a.main.post(() -> {
                s.running = false;
                if (!saved.verified || saved.uri == null) {
                    s.error = "Could not save the copy.";
                    a.hapticError();
                    showFailure(a, s);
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
          } catch (Exception e) {
            a.jobRunning = false;
            a.main.post(() -> {
                s.running = false;
                s.error = e.getMessage();
                a.hapticError();
                showFailure(a, s);
            });
          }
        });
    }

    // --------------------------------------------------- progress

    private static void showProgress(MainActivity a, UiState s) {
        s.phase = Phase.RUNNING;
        LinearLayout page = Ui.column(a);
        page.addView(header(a, true));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 6),
            Ui.dp(a, 20), Ui.dp(a, 24));
        col.setGravity(Gravity.CENTER_HORIZONTAL);

        // v1.14.77 progress restored: small thumbnail card,
        // big blue "MB so far", COMPRESSING VIDEO, thin
        // bar, % under, red outline Cancel. Cancel code
        // fixes (real stop, freeze) stay below.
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
        liveSize.setSingleLine(true);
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
        bar.setProgressTintList(
            android.content.res.ColorStateList.valueOf(
                Ui.SELECTION_BLUE));
        bar.setProgressBackgroundTintList(
            android.content.res.ColorStateList.valueOf(
                a.palette.dark ? 0xFF1D3A66 : 0xFFD9E9FF));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 8)));
        col.addView(bar);
        col.addView(Ui.spacer(a, 12));
        TextView status = Ui.text(a, "", 13.5f,
            a.palette.muted, false);
        status.setGravity(Gravity.CENTER);
        status.setSingleLine(true);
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
        Ui.pressable(cancel);
        cancel.setOnClickListener(v -> {
            // Job already settled (Done toast race): never
            // cancel a finished job or freeze this screen.
            if (!s.running || (!a.jobRunning
                    && a.currentJob == null)) {
                if (s.result != null) showComplete(a, s);
                else if (s.error != null) showFailure(a, s);
                else renderSetup(a, s);
                return;
            }
            a.haptic(v);
            s.cancelling = true;
            cancel.setText("Cancelling...");
            cancel.setEnabled(false);
            cancel.setClickable(false);
            status.setText("Cancelling...");
            a.cancelJob();
        });
        col.addView(cancel);

        // Live MB counting: displayed value eases toward the
        // measured temp size, one TextView, clean digits,
        // never old+new overlap.
        final long[] shownBytes = {0};
        Runnable update = () -> {
            if (s.cancelling) {
                // Freeze bar/MB/status: moving numbers after
                // Cancel read as "process still running".
                if (!"Cancelling...".contentEquals(
                        status.getText())) {
                    status.setText("Cancelling...");
                }
                return;
            }
            long tempBytes = 0;
            try {
                java.io.File temp = a.currentJobTempFile;
                if (temp != null && temp.exists()) {
                    tempBytes = temp.length();
                }
            } catch (Exception ignored) {}
            if (shownBytes[0] == 0 || tempBytes < shownBytes[0]) {
                shownBytes[0] = tempBytes;
            } else {
                shownBytes[0] += Math.max(1,
                    (tempBytes - shownBytes[0]) / 3);
                if (tempBytes - shownBytes[0] < 4096) {
                    shownBytes[0] = tempBytes;
                }
            }
            boolean savingPhase = a.jobStatus != null
                && a.jobStatus.contains("Saving");
            String sizeLabel = savingPhase
                ? Logic.a1SavingSizeLabel(shownBytes[0],
                    s.runningEstimate)
                : Logic.a1ProgressSizeLabel(
                    shownBytes[0], s.runningEstimate);
            if (!sizeLabel.contentEquals(liveSize.getText())) {
                liveSize.setText(sizeLabel);
            }
            String jobStatus = a.jobStatus == null
                ? "Compressing" : a.jobStatus;
            boolean retrying = jobStatus.contains("retrying");
            boolean saving = jobStatus.contains("Saving");
            int pct = Math.max(0, Math.min(100, a.jobProgress));
            int overall = saving ? 99 : retrying
                ? 70 + pct * 25 / 100 : pct * 70 / 100;
            if (bar.getProgress() != overall) {
                bar.setProgress(overall);
            }
            String statusLabel = overall + "% · "
                + (retrying ? "Improving quality" : jobStatus);
            if (!statusLabel.contentEquals(status.getText())) {
                status.setText(statusLabel);
            }
        };
        update.run();
        a.pendingJobUiListener = () -> a.main.post(update);
        final boolean[] attached = {true};
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (!attached[0]) return;
                if (!s.running) {
                    if (s.result != null) showComplete(a, s);
                    else if (s.error != null) showFailure(a, s);
                    return;
                }
                update.run();
                a.main.postDelayed(this, 300);
            }
        };
        page.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(
                        View v) {
                    attached[0] = true;
                    a.main.postDelayed(poll, 300);
                }
                @Override public void onViewDetachedFromWindow(
                        View v) {
                    attached[0] = false;
                }
            });

        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        opaque(a, page, col, scroll);
        a.enterSubScreen("CompressVideoA1:progress",
            () -> showProgress(a, s));
        // No markRefresh: phase starts at top, never
        // inherits setup scrollY.
        flatten(page);
        a.setScreen(page);
    }

    // --------------------------------------------------- complete

    private static void showComplete(MainActivity a, UiState s) {
        s.phase = Phase.COMPLETE;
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
        checkBg.setColor(Color.WHITE);
        checkBg.setStroke(Ui.dp(a, 4), Ui.SELECTION_BLUE);
        check.setBackground(checkBg);
        check.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 84), Ui.dp(a, 84)));
        Ui.IconView checkIcon = Ui.icon(a, "check", 44,
            Ui.SELECTION_BLUE);
        check.addView(checkIcon, new FrameLayout.LayoutParams(
            Ui.dp(a, 44), Ui.dp(a, 44), Gravity.CENTER));
        col.addView(check);
        popIn(check);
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
        opaque(a, page, col, scroll);
        a.enterSubScreen("CompressVideoA1:complete",
            () -> showComplete(a, s));
        // No markRefresh: phase starts at top, never
        // inherits setup scrollY.
        flatten(page);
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

    private static void deleteOriginal(MainActivity a, UiState s,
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

    // --------------------------------------------------- failure

    /** Dedicated failure screen with recovery, never a
     *  dead-end toast. Original is always safe. */
    private static void showFailure(MainActivity a, UiState s) {
        s.phase = Phase.FAILED;
        a.pendingJobUiListener = null;
        LinearLayout page = Ui.column(a);
        page.addView(header(a, false));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 6),
            Ui.dp(a, 20), Ui.dp(a, 24));
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(Ui.spacer(a, 36));
        FrameLayout ring = new FrameLayout(a);
        GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(Color.TRANSPARENT);
        ringBg.setStroke(Ui.dp(a, 4), Ui.ERROR);
        ring.setBackground(ringBg);
        ring.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 84), Ui.dp(a, 84)));
        TextView bang = Ui.text(a, "!", 44, Ui.ERROR, true);
        bang.setGravity(Gravity.CENTER);
        ring.addView(bang, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            Gravity.CENTER));
        col.addView(ring);
        popIn(ring);
        col.addView(Ui.spacer(a, 22));
        TextView title = Ui.text(a, "Compression Failed",
            21, a.palette.text, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        col.addView(Ui.spacer(a, 10));
        TextView reason = Ui.text(a,
            Logic.a1FailureReason(s.error), 14.5f,
            a.palette.muted, false);
        reason.setGravity(Gravity.CENTER);
        col.addView(reason);
        col.addView(Ui.spacer(a, 32));
        TextView retry = Ui.text(a, "Try Again", 15.5f,
            Color.WHITE, true);
        retry.setGravity(Gravity.CENTER);
        retry.setBackground(Ui.solid(a, Ui.SELECTION_BLUE, 999));
        retry.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 54)));
        Ui.pressable(retry);
        retry.setOnClickListener(v -> {
            a.haptic(v);
            s.error = null;
            start(a, s, plan(a, s));
        });
        col.addView(retry);
        col.addView(Ui.spacer(a, 12));
        TextView change = Ui.text(a, "Change Settings", 15,
            a.palette.text, true);
        change.setGravity(Gravity.CENTER);
        change.setBackground(Ui.glass(a, a.palette, 999));
        change.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        Ui.pressable(change);
        change.setOnClickListener(v -> {
            a.hapticTick(v);
            s.error = null;
            renderSetup(a, s);
        });
        col.addView(change);
        col.addView(Ui.spacer(a, 18));
        TextView back = Ui.text(a, "Back", 15,
            Ui.accentText(a.palette), true);
        back.setGravity(Gravity.CENTER);
        back.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        Ui.pressable(back);
        back.setOnClickListener(v -> {
            a.hapticTick(v);
            s.error = null;
            showEmpty(a);
        });
        col.addView(back);
        ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        opaque(a, page, col, scroll);
        a.enterSubScreen("CompressVideoA1:failed",
            () -> showFailure(a, s));
        a.markRefresh();
        flatten(page);
        a.setScreen(page);
    }

    // ------------------------------------------- Tool 1 settings

    /** Gear sheet: editable target chips, filename pattern,
     *  save folder, haptics. Everything real and persisted. */
    private static void showToolSettings(MainActivity a) {
        LinearLayout body = Ui.column(a);
        body.addView(Ui.text(a, "Target size presets (MB)",
            14, Ui.accentText(a.palette), true));
        body.addView(Ui.spacer(a, 8));
        int[] current = a.prefs.a1TargetMb();
        EditText[] inputs = new EditText[current.length];
        for (int i = 0; i < current.length; i++) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = Ui.text(a,
                Logic.A1_TARGET_NAMES[i], 13.5f,
                a.palette.muted, false);
            name.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(name);
            EditText input = new EditText(a);
            input.setText(String.valueOf(current[i]));
            input.setInputType(android.text.InputType
                .TYPE_CLASS_NUMBER);
            input.setSingleLine(true);
            input.setGravity(Gravity.CENTER);
            input.setTextColor(a.palette.text);
            input.setBackground(Ui.glass(a, a.palette, 14));
            input.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(a, 92), Ui.dp(a, Ui.TOUCH_MIN)));
            input.setContentDescription(
                Logic.A1_TARGET_NAMES[i] + " target MB");
            inputs[i] = input;
            row.addView(input);
            body.addView(row);
            body.addView(Ui.spacer(a, 8));
        }
        body.addView(Ui.spacer(a, 6));
        View div1 = new View(a);
        div1.setBackgroundColor(a.palette.cardBorder);
        div1.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, Ui.dp(a, 1))));
        body.addView(div1);
        body.addView(Ui.spacer(a, 14));
        body.addView(Ui.text(a, "Filename pattern", 14,
            Ui.accentText(a.palette), true));
        body.addView(Ui.spacer(a, 4));
        body.addView(Ui.text(a,
            "Tokens: {name} {preset} {size} {height} {date}",
            12, a.palette.muted, false));
        body.addView(Ui.spacer(a, 8));
        EditText pattern = new EditText(a);
        pattern.setText(a.prefs.a1FilenamePattern());
        pattern.setSingleLine(true);
        pattern.setTextColor(a.palette.text);
        pattern.setBackground(Ui.glass(a, a.palette, 14));
        pattern.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
            Ui.dp(a, 14), Ui.dp(a, 10));
        pattern.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        pattern.setContentDescription("Filename pattern");
        body.addView(pattern);
        body.addView(Ui.spacer(a, 16));
        View div2 = new View(a);
        div2.setBackgroundColor(a.palette.cardBorder);
        div2.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, Ui.dp(a, 1))));
        body.addView(div2);
        body.addView(Ui.spacer(a, 14));
        body.addView(Ui.text(a, "Save folder", 14,
            Ui.accentText(a.palette), true));
        body.addView(Ui.spacer(a, 8));
        final String[] chosenFolder = {a.prefs.saveFolder()};
        LinearLayout folders = Ui.row(a);
        for (String f : new String[]{"Movies", "DCIM",
                "Download"}) {
            final String folder = f;
            boolean sel = folder.equals(chosenFolder[0]);
            TextView chip = Ui.text(a, folder, 13.5f,
                sel ? Color.WHITE : a.palette.text, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(sel
                ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                : Ui.glass(a, a.palette, 999));
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    Ui.dp(a, Ui.TOUCH_MIN), 1f);
            if (folders.getChildCount() > 0) {
                lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
            }
            chip.setLayoutParams(lp);
            chip.setContentDescription("Save to " + folder
                + (sel ? ", selected" : ""));
            Ui.pressable(chip);
            chip.setOnClickListener(v -> {
                a.hapticTick(v);
                chosenFolder[0] = folder;
                // Repaint chips in place from state.
                for (int j = 0; j < folders.getChildCount();
                        j++) {
                    View c = folders.getChildAt(j);
                    boolean on = c == chip;
                    ((TextView) c).setTextColor(on
                        ? Color.WHITE : a.palette.text);
                    c.setBackground(on
                        ? Ui.solid(a, Ui.SELECTION_BLUE, 999)
                        : Ui.glass(a, a.palette, 999));
                }
            });
            folders.addView(chip);
        }
        body.addView(folders);
        body.addView(Ui.spacer(a, 16));
        LinearLayout hapticRow = Ui.row(a);
        hapticRow.setGravity(Gravity.CENTER_VERTICAL);
        hapticRow.setMinimumHeight(Ui.dp(a, 56));
        TextView hapticLabel = Ui.text(a, "Haptic feedback",
            14, a.palette.text, true);
        hapticLabel.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hapticRow.addView(hapticLabel);
        Ui.ToggleView hapticToggle = new Ui.ToggleView(a,
            a.palette, a.prefs.haptics());
        hapticToggle.setContentDescription("Haptic feedback");
        final boolean[] chosenHaptics = {a.prefs.haptics()};
        hapticToggle.setOnClickListener(v -> {
            chosenHaptics[0] = !chosenHaptics[0];
            hapticToggle.setOn(chosenHaptics[0], true);
        });
        hapticRow.addView(hapticToggle);
        body.addView(hapticRow);
        toolSheet(a, "Compress Video settings",
            body, "Save", () -> {
                int[] values = new int[inputs.length];
                for (int i = 0; i < inputs.length; i++) {
                    values[i] = Logic.a1EditableTargetMb(
                        inputs[i].getText().toString(),
                        current[i]);
                }
                a.prefs.a1TargetMb(values);
                a.prefs.a1FilenamePattern(
                    pattern.getText().toString());
                a.prefs.saveFolder(chosenFolder[0]);
                a.prefs.haptics(chosenHaptics[0]);
                a.hapticSuccess();
                a.toast("Settings saved.");
                if (state != null && state.info != null
                        && !state.running
                        && state.phase == Phase.SETUP) {
                    a.markRefresh();
                    renderSetup(a, state);
                }
            });
    }
}
