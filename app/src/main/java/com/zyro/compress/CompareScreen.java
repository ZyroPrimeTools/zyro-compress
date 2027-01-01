package com.zyro.compress;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/**
 * Step 25 Compare screen: two videos on ONE shared stage
 * and ONE absolute clock (CompareController, two Media3
 * ExoPlayers), modes Side by side / Wipe / Toggle, synced
 * pinch zoom and pan, frame step, sound from A, B or
 * Mute, and a measured info table. Sides are always A
 * and B with real filenames; entry subtitles say
 * Original / Result only when that is true.
 *
 * No new file is made and nothing is changed or deleted.
 * Pair, mode, position, sound, zoom, wipe and scroll are
 * retained across Back, reopen, rotation and theme.
 * Playback pauses in the background through the one
 * PlaybackGuard and never restarts by itself.
 */
final class CompareScreen {
    private CompareScreen() {}

    static final class State {
        Uri uriA;
        Uri uriB;
        String nameA = "";
        String nameB = "";
        String subA = "";
        String subB = "";
        VideoPlayerEngine.Info infoA;
        VideoPlayerEngine.Info infoB;
        String errorA = "";
        String errorB = "";
        int mode = Logic.COMPARE_MODE_SIDE;
        int soundMode = Logic.COMPARE_SOUND_ORIGINAL;
        boolean loop = true;
        long clockMs;
        float zoom = 1f;
        float panX;
        float panY;
        float wipe = 0.5f;
        int toggleSide;
        int scrollY;
        int probeGenA;
        int probeGenB;
    }

    private static State retained;

    static void show(MainActivity a, Uri first, Uri second) {
        show(a, first, second, "", "");
    }

    static void show(MainActivity a, Uri first, Uri second,
                     String subA, String subB) {
        State state = retained;
        boolean samePair = state != null
            && eq(state.uriA, first) && eq(state.uriB, second)
            && (first != null || second != null);
        if (!samePair) {
            State fresh = new State();
            if (state != null) {
                fresh.mode = state.mode;
                fresh.soundMode = state.soundMode;
                fresh.loop = state.loop;
            }
            fresh.uriA = first;
            fresh.uriB = second;
            fresh.subA = subA == null ? "" : subA;
            fresh.subB = subB == null ? "" : subB;
            PresetsScreen.applyDefault(a, "compare", preset -> {
                fresh.mode = Logic.clampCompareMode(
                    preset.getInt("mode", fresh.mode));
                fresh.soundMode = Math.max(0, Math.min(2,
                    preset.getInt("soundMode", fresh.soundMode)));
                fresh.loop = preset.getBool("loop", fresh.loop);
            });
            state = fresh;
            retained = state;
        } else {
            if (subA != null && !subA.isEmpty()) state.subA = subA;
            if (subB != null && !subB.isEmpty()) state.subB = subB;
        }
        new Screen(a, state).build();
    }

    private static boolean eq(Uri x, Uri y) {
        return x == null ? y == null : x.equals(y);
    }

    // -------------------------------------------------- screen

    private static final class Screen {
        private final MainActivity a;
        private final State state;
        private CompareController controller;
        private StageView stage;
        private TextView playBtn;
        private TextView timeLabel;
        private TextView remainLabel;
        private SeekBar scrub;
        private boolean scrubbing;
        private TextView summaryView;
        private LinearLayout infoCard;
        private LinearLayout cardsRow;
        private TextView bannerView;
        private TextView zoomLabel;
        private LinearLayout wipeRow;
        private SeekBar wipeBar;
        private TextView toggleBtn;
        private final TextView[] modeChips = new TextView[3];
        private final TextView[] soundChips = new TextView[3];
        private TextView loopChip;
        private ScrollView scrollView;
        private boolean closed;
        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (closed || controller == null) return;
                if (!routeIsCompare()) {
                    releasePlayers();
                    return;
                }
                long clock = controller.tick();
                state.clockMs = clock;
                paintTransport(clock);
                stage.paintEnded(clock);
                a.main.postDelayed(this, 100);
            }
        };

        Screen(MainActivity a, State state) {
            this.a = a;
            this.state = state;
        }

        private boolean routeIsCompare() {
            return a.currentRoute != null
                && a.currentRoute.startsWith("Compare");
        }

        void build() {
            closed = false;
            LinearLayout page = Ui.column(a);
            page.addView(a.backHeader("Compare",
                () -> a.goBack()));
            LinearLayout col = Screens.padded(a, Ui.column(a));

            cardsRow = Ui.row(a);
            col.addView(cardsRow);
            paintCards();

            bannerView = Ui.text(a, "", 12.5f,
                a.palette.muted, false);
            col.addView(Ui.spacer(a, 6));
            col.addView(bannerView);

            col.addView(Ui.sectionLabel(a, a.palette, "Mode"));
            LinearLayout modeRow = Ui.row(a);
            for (int m = 0; m < 3; m++) {
                final int mode = m;
                TextView chip = Ui.chip(a, a.palette,
                    Logic.COMPARE_MODE_NAMES[m],
                    state.mode == m, v -> setMode(mode));
                chip.setLayoutParams(new LinearLayout
                    .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                        1f));
                modeChips[m] = chip;
                modeRow.addView(chip);
            }
            col.addView(modeRow);
            col.addView(Ui.spacer(a, 10));
            // Step 26 presets: mode, sound and loop.
            col.addView(PresetsScreen.bar(a, "compare",
                () -> {
                    java.util.Map<String, String> v =
                        new java.util.LinkedHashMap<>();
                    v.put("mode", String.valueOf(state.mode));
                    v.put("soundMode",
                        String.valueOf(state.soundMode));
                    v.put("loop", String.valueOf(state.loop));
                    return v;
                },
                preset -> {
                    state.mode = Logic.clampCompareMode(
                        preset.getInt("mode", state.mode));
                    state.soundMode = Math.max(0, Math.min(2,
                        preset.getInt("soundMode",
                            state.soundMode)));
                    state.loop = preset.getBool("loop",
                        state.loop);
                },
                () -> {
                    setMode(state.mode);
                    paintSoundChips();
                    if (controller != null) {
                        controller.setLoop(state.loop);
                        controller.setSoundMode(state.soundMode);
                    }
                    if (loopChip != null) {
                        loopChip.setText(state.loop
                            ? "Loop on" : "Loop off");
                        Ui.paintChip(a, a.palette, loopChip,
                            state.loop);
                    }
                }));
            col.addView(Ui.spacer(a, 12));

            stage = new StageView(a, state, this);
            col.addView(stage);

            wipeRow = Ui.row(a);
            wipeRow.setGravity(Gravity.CENTER_VERTICAL);
            wipeRow.addView(Ui.text(a, "Wipe", 12.5f,
                a.palette.muted, true));
            wipeBar = new SeekBar(a);
            Ui.styleSeekBar(wipeBar, a.palette);
            wipeBar.setMax(1000);
            wipeBar.setProgress(Math.round(state.wipe * 1000));
            wipeBar.setContentDescription(
                "Wipe divider position");
            wipeBar.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            wipeBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar bar, int progress,
                            boolean fromUser) {
                        if (!fromUser) return;
                        state.wipe = progress / 1000f;
                        stage.invalidate();
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar bar) {}
                    @Override public void onStopTrackingTouch(
                            SeekBar bar) {}
                });
            wipeRow.addView(wipeBar);
            col.addView(wipeRow);

            toggleBtn = Ui.tonalButton(a, a.palette,
                toggleLabel(), v -> {
                    state.toggleSide = Logic.compareToggleSide(
                        state.toggleSide);
                    toggleBtn.setText(toggleLabel());
                    stage.applyMode();
                });
            toggleBtn.setLayoutParams(new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams
                    .MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
            col.addView(Ui.spacer(a, 8));
            col.addView(toggleBtn);

            col.addView(transportCard());
            col.addView(soundCard());

            summaryView = Ui.text(a, "", 13,
                a.palette.text, true);
            LinearLayout summaryCard = Ui.card(a, a.palette);
            summaryCard.addView(summaryView);
            col.addView(Ui.spacer(a, 12));
            col.addView(summaryCard);

            col.addView(Ui.sectionLabel(a, a.palette,
                "Details"));
            infoCard = Ui.card(a, a.palette);
            col.addView(infoCard);
            paintInfo();
            paintSummary();
            paintBanner();

            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.text(a,
                "Both videos play on one shared clock. "
                    + "The shorter side holds its last frame "
                    + "at the end. Pinch to zoom both sides "
                    + "together, drag to pan, double tap to "
                    + "reset. Compare makes no new file and "
                    + "never changes your videos.",
                12, a.palette.muted, false));

            scrollView = a.scroll(col);
            page.addView(scrollView);
            if (state.scrollY > 0) {
                scrollView.post(() ->
                    scrollView.scrollTo(0, state.scrollY));
            }
            scrollView.setOnScrollChangeListener(
                (v, x, y, ox, oy) -> state.scrollY = y);

            a.enterSubScreen("Compare:" + state.uriA + ":"
                + state.uriB, () -> {
                    saveClock();
                    releasePlayers();
                    new Screen(a, state).build();
                });
            a.setScreen(page);
            startPlayers();
            probeSide(true);
            probeSide(false);
            setMode(state.mode);
            a.main.removeCallbacks(ticker);
            a.main.postDelayed(ticker, 100);
        }

        private String toggleLabel() {
            return state.toggleSide == 0
                ? "Showing A. Tap to show B"
                : "Showing B. Tap to show A";
        }

        private void saveClock() {
            if (controller != null) {
                state.clockMs = controller.clockMs();
            }
        }

        private void releasePlayers() {
            if (closed) return;
            closed = true;
            saveClock();
            a.main.removeCallbacks(ticker);
            Ui.PlaybackGuard.unregister(this);
            if (controller != null) {
                controller.release();
                controller = null;
            }
        }

        private void startPlayers() {
            controller = new CompareController(a);
            controller.setLoop(state.loop);
            controller.setSoundMode(state.soundMode);
            controller.setListener(
                new CompareController.Listener() {
                    @Override public void onSideError(
                            boolean sideA, String plainText) {
                        String note = Logic.compareSideError(
                            sideA ? "A" : "B", plainText);
                        if (sideA) state.errorA = note;
                        else state.errorB = note;
                        stage.showPoster(sideA);
                        paintBanner();
                        paintPlayLabel();
                    }
                    @Override public void onSideFirstFrame(
                            boolean sideA) {
                        stage.hidePoster(sideA);
                    }
                    @Override public void onSideBuffering(
                            boolean sideA, boolean buffering) {
                        stage.showBuffering(sideA, buffering);
                    }
                    @Override public void onSideSize(
                            boolean sideA, int w, int h) {
                        stage.requestLayout();
                    }
                    @Override public void onClockEnded() {
                        paintPlayLabel();
                    }
                });
            stage.attach(controller);
            controller.load(state.uriA, state.uriB,
                state.clockMs,
                state.infoA == null ? 0
                    : state.infoA.durationMs,
                state.infoB == null ? 0
                    : state.infoB.durationMs);
            Ui.PlaybackGuard.register(this, () -> {
                if (controller != null) controller.pause();
                paintPlayLabel();
            });
            stage.loadPosters();
            paintPlayLabel();
            paintTransport(state.clockMs);
        }

        // ------------------------------------------ cards

        private void paintCards() {
            cardsRow.removeAllViews();
            boolean wide = screenWidthDp() >= 600
                || screenWidthDp() > screenHeightDp();
            cardsRow.setOrientation(wide
                ? LinearLayout.HORIZONTAL
                : LinearLayout.VERTICAL);
            View cardA = fileCard(true);
            View cardB = fileCard(false);
            if (wide) {
                cardA.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                cardB.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                cardsRow.addView(cardA);
                cardsRow.addView(Ui.hSpacer(a, 10));
                cardsRow.addView(cardB);
            } else {
                cardsRow.addView(cardA);
                cardsRow.addView(Ui.spacer(a, 8));
                cardsRow.addView(cardB);
            }
        }

        private int screenWidthDp() {
            return Math.round(a.getResources()
                .getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
        }

        private int screenHeightDp() {
            return Math.round(a.getResources()
                .getDisplayMetrics().heightPixels
                / a.getResources().getDisplayMetrics().density);
        }

        private View fileCard(boolean sideA) {
            Uri uri = sideA ? state.uriA : state.uriB;
            String name = sideA ? state.nameA : state.nameB;
            String sub = sideA ? state.subA : state.subB;
            VideoPlayerEngine.Info info = sideA
                ? state.infoA : state.infoB;
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 12), Ui.dp(a, 10),
                Ui.dp(a, 12), Ui.dp(a, 10));
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView badge = Ui.text(a, sideA ? "A" : "B",
                14, Color.WHITE, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.solid(a, Ui.ACCENT_DEEP,
                999));
            badge.setLayoutParams(new LinearLayout
                .LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)));
            row.addView(badge);
            row.addView(Ui.hSpacer(a, 10));
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String title = uri == null
                ? (sideA ? "Pick video A" : "Pick video B")
                : (name == null || name.isEmpty()
                    ? "Reading file..." : name);
            TextView titleView = Ui.text(a, title, 14,
                a.palette.text, true);
            titleView.setSingleLine(true);
            titleView.setEllipsize(
                android.text.TextUtils.TruncateAt.MIDDLE);
            texts.addView(titleView);
            String meta = uri == null
                ? "No video picked yet."
                : (sub == null || sub.isEmpty() ? "" : sub
                    + " · ")
                    + (info == null ? "Reading..."
                        : Logic.compareChip(info.sizeBytes,
                            info.width, info.height,
                            info.durationMs));
            TextView metaView = Ui.text(a, meta, 12,
                a.palette.muted, false);
            metaView.setSingleLine(true);
            metaView.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
            texts.addView(metaView);
            row.addView(texts);
            card.addView(row);
            card.addView(Ui.spacer(a, 8));
            LinearLayout buttons = Ui.row(a);
            TextView pick = Ui.tonalButton(a, a.palette,
                uri == null
                    ? (sideA ? "Pick first video"
                        : "Pick second video")
                    : "Change",
                v -> a.pickVideo(picked -> changeSide(
                    sideA, picked)));
            pick.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            buttons.addView(pick);
            if (uri != null) {
                buttons.addView(Ui.hSpacer(a, 8));
                TextView remove = Ui.tonalButton(a, a.palette,
                    "Remove", v -> changeSide(sideA, null));
                remove.setLayoutParams(new LinearLayout
                    .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                        1f));
                buttons.addView(remove);
            }
            card.addView(buttons);
            card.setContentDescription((sideA ? "Video A. "
                : "Video B. ") + title + ". " + meta);
            return card;
        }

        private void changeSide(boolean sideA, Uri picked) {
            saveClock();
            if (sideA) {
                state.uriA = picked;
                state.nameA = "";
                state.infoA = null;
                state.errorA = "";
                state.subA = "";
            } else {
                state.uriB = picked;
                state.nameB = "";
                state.infoB = null;
                state.errorB = "";
                state.subB = "";
            }
            if (controller != null) {
                controller.reloadSide(sideA, picked,
                    state.clockMs, 0);
            }
            stage.loadPosters();
            paintCards();
            paintInfo();
            paintSummary();
            paintBanner();
            paintPlayLabel();
            probeSide(sideA);
        }

        private void probeSide(boolean sideA) {
            Uri uri = sideA ? state.uriA : state.uriB;
            if (uri == null) return;
            int gen = sideA ? ++state.probeGenA
                : ++state.probeGenB;
            a.thumbExecutor.execute(() -> {
                VideoPlayerEngine.Info info =
                    VideoPlayerEngine.probeInfo(a, uri, 0);
                String name = displayName(uri);
                a.main.post(() -> {
                    if (closed) return;
                    int current = sideA ? state.probeGenA
                        : state.probeGenB;
                    Uri currentUri = sideA ? state.uriA
                        : state.uriB;
                    if (gen != current
                            || !uri.equals(currentUri)) {
                        return;
                    }
                    if (sideA) {
                        state.infoA = info;
                        if (!name.isEmpty()) state.nameA = name;
                    } else {
                        state.infoB = info;
                        if (!name.isEmpty()) state.nameB = name;
                    }
                    if (controller != null) {
                        controller.setDurations(
                            state.infoA == null ? 0
                                : state.infoA.durationMs,
                            state.infoB == null ? 0
                                : state.infoB.durationMs);
                    }
                    paintCards();
                    paintInfo();
                    paintSummary();
                    paintBanner();
                    paintSoundChips();
                    stage.requestLayout();
                    paintTransport(state.clockMs);
                });
            });
        }

        private String displayName(Uri uri) {
            try (android.database.Cursor c = a
                    .getContentResolver().query(uri,
                        new String[]{
                            OpenableColumns.DISPLAY_NAME},
                        null, null, null)) {
                if (c != null && c.moveToFirst()
                        && !c.isNull(0)) {
                    String name = c.getString(0);
                    return name == null ? "" : name;
                }
            } catch (Exception ignored) {}
            String last = uri.getLastPathSegment();
            return last == null ? "" : last;
        }

        // -------------------------------------- transport

        private View transportCard() {
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
                Ui.dp(a, 14), Ui.dp(a, 12));
            scrub = new SeekBar(a);
            Ui.styleSeekBar(scrub, a.palette);
            scrub.setMax(10000);
            scrub.setContentDescription("Shared seek");
            scrub.setLayoutParams(new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams
                    .MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
            scrub.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar bar, int progress,
                            boolean fromUser) {
                        if (!fromUser || controller == null) {
                            return;
                        }
                        long end = controller.clockDurationMs();
                        long clock = Logic.sharedSeekMs(
                            progress / 10000f, (int) Math.min(
                                end, Integer.MAX_VALUE));
                        paintTime(clock, end);
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar bar) {
                        scrubbing = true;
                    }
                    @Override public void onStopTrackingTouch(
                            SeekBar bar) {
                        scrubbing = false;
                        if (controller == null) return;
                        long end = controller.clockDurationMs();
                        long clock = Logic.sharedSeekMs(
                            bar.getProgress() / 10000f,
                            (int) Math.min(end,
                                Integer.MAX_VALUE));
                        controller.seekClock(clock);
                        state.clockMs = clock;
                        paintTransport(clock);
                    }
                });
            card.addView(scrub);
            LinearLayout times = Ui.row(a);
            timeLabel = Ui.text(a, "0:00.0 / 0:00", 12.5f,
                a.palette.text, true);
            timeLabel.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            times.addView(timeLabel);
            remainLabel = Ui.text(a, "", 12.5f,
                a.palette.muted, false);
            times.addView(remainLabel);
            card.addView(times);
            card.addView(Ui.spacer(a, 8));

            LinearLayout row1 = Ui.row(a);
            row1.addView(equalButton("Previous frame",
                v -> frameStep(-1)));
            row1.addView(Ui.hSpacer(a, 8));
            playBtn = Ui.primaryButton(a, "Play both",
                v -> togglePlay());
            playBtn.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, 54), 1.4f));
            row1.addView(playBtn);
            row1.addView(Ui.hSpacer(a, 8));
            row1.addView(equalButton("Next frame",
                v -> frameStep(1)));
            card.addView(row1);
            card.addView(Ui.spacer(a, 8));
            LinearLayout row2 = Ui.row(a);
            row2.addView(equalButton("Restart", v -> {
                if (controller == null) return;
                controller.seekClock(0);
                state.clockMs = 0;
                paintTransport(0);
            }));
            row2.addView(Ui.hSpacer(a, 8));
            row2.addView(equalButton("Swap", v -> swap()));
            row2.addView(Ui.hSpacer(a, 8));
            loopChip = Ui.chip(a, a.palette,
                state.loop ? "Loop on" : "Loop off",
                state.loop, v -> {
                    state.loop = !state.loop;
                    if (controller != null) {
                        controller.setLoop(state.loop);
                    }
                    loopChip.setText(state.loop
                        ? "Loop on" : "Loop off");
                    Ui.paintChip(a, a.palette, loopChip,
                        state.loop);
                });
            loopChip.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            row2.addView(loopChip);
            card.addView(row2);
            return card;
        }

        private TextView equalButton(String label,
                View.OnClickListener click) {
            TextView button = Ui.tonalButton(a, a.palette,
                label, click);
            button.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            button.setSingleLine(false);
            return button;
        }

        private void frameStep(int direction) {
            if (controller == null) return;
            int fpsA = state.infoA == null ? 0
                : state.infoA.fps;
            int fpsB = state.infoB == null ? 0
                : state.infoB.fps;
            long clock = controller.frameStep(direction,
                fpsA, fpsB);
            state.clockMs = clock;
            paintPlayLabel();
            paintTransport(clock);
        }

        private void togglePlay() {
            if (controller == null) return;
            if (controller.isPlaying()) {
                controller.pause();
            } else {
                if (!controller.anyReady()) {
                    a.toast("Pick at least one video first.");
                    return;
                }
                Ui.PlaybackGuard.claim(this);
                controller.play();
            }
            paintPlayLabel();
        }

        private void swap() {
            saveClock();
            Uri uri = state.uriA;
            state.uriA = state.uriB;
            state.uriB = uri;
            String text = state.nameA;
            state.nameA = state.nameB;
            state.nameB = text;
            text = state.subA;
            state.subA = state.subB;
            state.subB = text;
            VideoPlayerEngine.Info info = state.infoA;
            state.infoA = state.infoB;
            state.infoB = info;
            text = state.errorA;
            state.errorA = state.errorB;
            state.errorB = text;
            if (controller != null) {
                boolean wasPlaying = controller.isPlaying();
                controller.pause();
                controller.load(state.uriA, state.uriB,
                    state.clockMs,
                    state.infoA == null ? 0
                        : state.infoA.durationMs,
                    state.infoB == null ? 0
                        : state.infoB.durationMs);
                if (wasPlaying) controller.play();
            }
            stage.loadPosters();
            paintCards();
            paintInfo();
            paintSummary();
            paintBanner();
            paintSoundChips();
            paintPlayLabel();
        }

        private void paintTransport(long clock) {
            if (controller == null) return;
            long end = controller.clockDurationMs();
            if (!scrubbing && scrub != null) {
                scrub.setProgress(end > 0
                    ? (int) (clock * 10000 / end) : 0);
            }
            paintTime(clock, end);
            paintPlayLabel();
        }

        private void paintTime(long clock, long end) {
            if (timeLabel != null) {
                timeLabel.setText(
                    Logic.compareTimeTenths(clock) + " / "
                        + Logic.playerTime(end));
            }
            if (remainLabel != null) {
                remainLabel.setText(end > clock
                    ? "-" + Logic.compareTimeTenths(end - clock)
                    : "End");
            }
            if (scrub != null) {
                scrub.setContentDescription("Shared seek, "
                    + Logic.compareTimeTenths(clock) + " of "
                    + Logic.playerTime(end));
            }
        }

        private void paintPlayLabel() {
            if (playBtn == null || controller == null) return;
            long end = controller.clockDurationMs();
            long clock = controller.clockMs();
            String label;
            if (controller.isPlaying()) {
                label = "Pause both";
            } else if (end > 0 && clock >= end - 50
                    && !state.loop) {
                label = "Replay both";
            } else {
                label = "Play both";
            }
            playBtn.setText(label);
            playBtn.setContentDescription(label);
        }

        // ------------------------------------------ sound

        private View soundCard() {
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
                Ui.dp(a, 14), Ui.dp(a, 12));
            card.addView(Ui.text(a, "Sound", 13,
                a.palette.text, true));
            card.addView(Ui.spacer(a, 6));
            LinearLayout row = Ui.row(a);
            String[] labels = {"Sound A", "Sound B", "Mute"};
            for (int m = 0; m < 3; m++) {
                final int mode = m;
                TextView chip = Ui.chip(a, a.palette,
                    labels[m], state.soundMode == m, v -> {
                        state.soundMode = mode;
                        if (controller != null) {
                            controller.setSoundMode(mode);
                        }
                        paintSoundChips();
                    });
                chip.setLayoutParams(new LinearLayout
                    .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                        1f));
                soundChips[m] = chip;
                row.addView(chip);
            }
            card.addView(row);
            card.addView(Ui.spacer(a, 8));
            LinearLayout zoomRow = Ui.row(a);
            zoomRow.setGravity(Gravity.CENTER_VERTICAL);
            zoomRow.addView(Ui.text(a, "Zoom", 13,
                a.palette.text, true));
            zoomRow.addView(Ui.hSpacer(a, 10));
            TextView minus = Ui.tonalButton(a, a.palette,
                "Zoom out", v -> setZoom(state.zoom - 0.5f));
            minus.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            zoomRow.addView(minus);
            zoomRow.addView(Ui.hSpacer(a, 8));
            zoomLabel = Ui.text(a,
                Logic.compareZoomLabel(state.zoom), 13,
                a.palette.text, true);
            zoomLabel.setGravity(Gravity.CENTER);
            zoomLabel.setLayoutParams(new LinearLayout
                .LayoutParams(Ui.dp(a, 56),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            zoomRow.addView(zoomLabel);
            zoomRow.addView(Ui.hSpacer(a, 8));
            TextView plus = Ui.tonalButton(a, a.palette,
                "Zoom in", v -> setZoom(state.zoom + 0.5f));
            plus.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            zoomRow.addView(plus);
            zoomRow.addView(Ui.hSpacer(a, 8));
            TextView reset = Ui.tonalButton(a, a.palette,
                "Reset", v -> {
                    state.panX = 0;
                    state.panY = 0;
                    setZoom(1f);
                });
            reset.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            zoomRow.addView(reset);
            card.addView(zoomRow);
            LinearLayout wrap = Ui.column(a);
            wrap.addView(Ui.spacer(a, 12));
            wrap.addView(card);
            return wrap;
        }

        void setZoom(float zoom) {
            state.zoom = Logic.clampCompareZoom(zoom);
            state.panX = Logic.clampComparePan(state.panX,
                state.zoom);
            state.panY = Logic.clampComparePan(state.panY,
                state.zoom);
            if (zoomLabel != null) {
                zoomLabel.setText(
                    Logic.compareZoomLabel(state.zoom));
                zoomLabel.setContentDescription("Zoom "
                    + Logic.compareZoomLabel(state.zoom));
            }
            if (stage != null) stage.applyZoom();
        }

        private void paintSoundChips() {
            boolean aHasSound = state.infoA == null
                || !state.infoA.audioTracks.isEmpty();
            boolean bHasSound = state.infoB == null
                || !state.infoB.audioTracks.isEmpty();
            for (int m = 0; m < 3; m++) {
                if (soundChips[m] == null) continue;
                Ui.paintChip(a, a.palette, soundChips[m],
                    state.soundMode == m);
                boolean enabled = m == 2
                    || (m == 0 ? aHasSound : bHasSound);
                soundChips[m].setEnabled(enabled);
                soundChips[m].setAlpha(enabled ? 1f : 0.45f);
                if (!enabled) {
                    soundChips[m].setContentDescription(
                        (m == 0 ? "A" : "B") + " has no sound");
                }
            }
        }

        private void setMode(int mode) {
            state.mode = Logic.clampCompareMode(mode);
            for (int m = 0; m < 3; m++) {
                if (modeChips[m] != null) {
                    Ui.paintChip(a, a.palette, modeChips[m],
                        state.mode == m);
                }
            }
            if (wipeRow != null) {
                wipeRow.setVisibility(
                    state.mode == Logic.COMPARE_MODE_WIPE
                        ? View.VISIBLE : View.GONE);
            }
            if (toggleBtn != null) {
                toggleBtn.setVisibility(
                    state.mode == Logic.COMPARE_MODE_TOGGLE
                        ? View.VISIBLE : View.GONE);
            }
            if (stage != null) stage.applyMode();
        }

        // ------------------------------------------- info

        private void paintBanner() {
            if (bannerView == null) return;
            StringBuilder sb = new StringBuilder();
            if (state.uriA != null && state.uriB != null
                    && state.uriA.equals(state.uriB)) {
                sb.append("Same file on both sides. ");
            }
            if (!state.errorA.isEmpty()) {
                sb.append(state.errorA).append(' ');
            }
            if (!state.errorB.isEmpty()) {
                sb.append(state.errorB).append(' ');
            }
            if (state.uriA == null || state.uriB == null) {
                sb.append("Pick both videos, then play them "
                    + "together to check quality.");
            }
            bannerView.setText(sb.toString().trim());
            bannerView.setVisibility(sb.length() == 0
                ? View.GONE : View.VISIBLE);
        }

        private void paintSummary() {
            if (summaryView == null) return;
            VideoPlayerEngine.Info ia = state.infoA;
            VideoPlayerEngine.Info ib = state.infoB;
            summaryView.setText(Logic.compareSummary(
                ia == null ? 0 : ia.sizeBytes,
                ib == null ? 0 : ib.sizeBytes,
                ia == null ? 0 : ia.width,
                ia == null ? 0 : ia.height,
                ib == null ? 0 : ib.width,
                ib == null ? 0 : ib.height,
                ia == null ? 0 : ia.durationMs,
                ib == null ? 0 : ib.durationMs));
        }

        private void paintInfo() {
            if (infoCard == null) return;
            infoCard.removeAllViews();
            VideoPlayerEngine.Info ia = state.infoA;
            VideoPlayerEngine.Info ib = state.infoB;
            infoCard.addView(infoRow("", "A", "B", true));
            infoCard.addView(infoRow("Size",
                ia == null || ia.sizeBytes <= 0
                    ? "Not known"
                    : Logic.formatBytes(ia.sizeBytes),
                ib == null || ib.sizeBytes <= 0
                    ? "Not known"
                    : Logic.formatBytes(ib.sizeBytes),
                false));
            infoCard.addView(infoRow("Resolution",
                Logic.compareResolutionLabel(
                    ia == null ? 0 : ia.width,
                    ia == null ? 0 : ia.height),
                Logic.compareResolutionLabel(
                    ib == null ? 0 : ib.width,
                    ib == null ? 0 : ib.height), false));
            infoCard.addView(infoRow("Bitrate",
                Logic.compareBitrateLabel(
                    ia == null ? 0 : ia.bitrate),
                Logic.compareBitrateLabel(
                    ib == null ? 0 : ib.bitrate), false));
            infoCard.addView(infoRow("Video codec",
                ia == null || ia.codec.isEmpty()
                    ? "Not known" : ia.codec,
                ib == null || ib.codec.isEmpty()
                    ? "Not known" : ib.codec, false));
            infoCard.addView(infoRow("Frame rate",
                ia == null || ia.fps <= 0 ? "Not known"
                    : ia.fps + " fps",
                ib == null || ib.fps <= 0 ? "Not known"
                    : ib.fps + " fps", false));
            infoCard.addView(infoRow("Duration",
                ia == null || ia.durationMs <= 0
                    ? "Not known"
                    : Logic.playerTime(ia.durationMs),
                ib == null || ib.durationMs <= 0
                    ? "Not known"
                    : Logic.playerTime(ib.durationMs), false));
            infoCard.addView(infoRow("Audio",
                audioLabel(ia), audioLabel(ib), false));
            infoCard.addView(infoRow("HDR",
                ia == null ? "Not known"
                    : ia.hdr.isEmpty() ? "No" : ia.hdr,
                ib == null ? "Not known"
                    : ib.hdr.isEmpty() ? "No" : ib.hdr,
                false));
        }

        private String audioLabel(VideoPlayerEngine.Info info) {
            if (info == null) return "Not known";
            if (info.audioTracks.isEmpty()) return "No sound";
            return info.audioTracks.size() == 1
                ? info.audioTracks.get(0)
                : info.audioTracks.size() + " tracks";
        }

        private View infoRow(String metric, String valueA,
                             String valueB, boolean header) {
            LinearLayout row = Ui.row(a);
            row.setMinimumHeight(Ui.dp(a, 36));
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView metricView = Ui.text(a, metric, 12.5f,
                a.palette.muted, header);
            metricView.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1.2f));
            row.addView(metricView);
            TextView aView = Ui.text(a, valueA, 12.5f,
                a.palette.text, header);
            aView.setGravity(Gravity.END);
            aView.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(aView);
            TextView bView = Ui.text(a, valueB, 12.5f,
                a.palette.text, header);
            bView.setGravity(Gravity.END);
            bView.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(bView);
            row.setContentDescription(metric + ". A "
                + valueA + ". B " + valueB);
            return row;
        }
    }

    // --------------------------------------------------- stage

    /**
     * One stage for both sides. Side by side stacks in
     * portrait and splits in landscape; Wipe clips B at
     * the divider; Toggle shows one side. Zoom and pan
     * transform both sides identically, so the same
     * region is compared. Letterbox stays near-black in
     * both themes so white video edges never wash out.
     */
    static final class StageView extends FrameLayout {
        private final MainActivity a;
        private final State state;
        private final Screen screen;
        private final FrameLayout holderA;
        private final FrameLayout holderB;
        private final FrameLayout innerA;
        private final FrameLayout innerB;
        private final SurfaceView surfaceA;
        private final SurfaceView surfaceB;
        private final ImageView posterA;
        private final ImageView posterB;
        private final TextView labelA;
        private final TextView labelB;
        private final TextView endedA;
        private final TextView endedB;
        private final ProgressBar spinA;
        private final ProgressBar spinB;
        private final View divider;
        private final ScaleGestureDetector pinch;
        private float lastX;
        private float lastY;
        private float downX;
        private float downY;
        private boolean draggingDivider;
        private boolean panning;
        private long lastTapMs;

        StageView(MainActivity a, State state, Screen screen) {
            super(a);
            this.a = a;
            this.state = state;
            this.screen = screen;
            setBackground(Ui.solid(a, 0xFF0B0D14, 16));
            setClipToOutline(true);
            setClipChildren(true);
            holderA = new FrameLayout(a);
            holderB = new FrameLayout(a);
            holderA.setClipChildren(true);
            holderB.setClipChildren(true);
            innerA = new FrameLayout(a);
            innerB = new FrameLayout(a);
            surfaceA = new SurfaceView(a);
            surfaceB = new SurfaceView(a);
            surfaceA.setContentDescription("Video A");
            surfaceB.setContentDescription("Video B");
            posterA = poster();
            posterB = poster();
            innerA.addView(surfaceA, match());
            innerA.addView(posterA, match());
            innerB.addView(surfaceB, match());
            innerB.addView(posterB, match());
            holderA.addView(innerA, match());
            holderB.addView(innerB, match());
            addView(holderA);
            addView(holderB);
            labelA = stageChip("A");
            labelB = stageChip("B");
            endedA = stageChip("A ended");
            endedB = stageChip("B ended");
            endedA.setVisibility(GONE);
            endedB.setVisibility(GONE);
            spinA = spinner();
            spinB = spinner();
            addView(labelA);
            addView(labelB);
            addView(endedA);
            addView(endedB);
            addView(spinA);
            addView(spinB);
            divider = new View(a);
            divider.setBackgroundColor(Color.WHITE);
            addView(divider);
            pinch = new ScaleGestureDetector(a,
                new ScaleGestureDetector
                    .SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(
                            ScaleGestureDetector detector) {
                        screen.setZoom(state.zoom
                            * detector.getScaleFactor());
                        return true;
                    }
                });
            setContentDescription(
                "Compare stage. Pinch to zoom both videos.");
        }

        private FrameLayout.LayoutParams match() {
            return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        }

        private ImageView poster() {
            ImageView view = new ImageView(a);
            view.setScaleType(ImageView.ScaleType.FIT_CENTER);
            view.setBackgroundColor(Color.BLACK);
            return view;
        }

        private TextView stageChip(String text) {
            TextView chip = Ui.text(a, text, 11.5f,
                Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(Ui.solid(a, Ui.ACCENT_DEEP,
                999));
            chip.setPadding(Ui.dp(a, 10), Ui.dp(a, 4),
                Ui.dp(a, 10), Ui.dp(a, 4));
            return chip;
        }

        private ProgressBar spinner() {
            ProgressBar bar = new ProgressBar(a);
            bar.setVisibility(GONE);
            return bar;
        }

        void attach(CompareController controller) {
            controller.attach(true, surfaceA);
            controller.attach(false, surfaceB);
        }

        void loadPosters() {
            loadPoster(true);
            loadPoster(false);
        }

        private void loadPoster(boolean sideA) {
            Uri uri = sideA ? state.uriA : state.uriB;
            ImageView poster = sideA ? posterA : posterB;
            poster.setVisibility(VISIBLE);
            poster.setImageBitmap(null);
            if (uri == null) return;
            a.thumbExecutor.execute(() -> {
                Bitmap bmp = null;
                try { bmp = Store.thumbnail(a, uri); }
                catch (Exception ignored) {}
                Bitmap shown = bmp;
                a.main.post(() -> {
                    Uri current = sideA ? state.uriA
                        : state.uriB;
                    if (shown != null && uri.equals(current)) {
                        poster.setImageBitmap(shown);
                    }
                });
            });
        }

        void showPoster(boolean sideA) {
            (sideA ? posterA : posterB).setVisibility(VISIBLE);
            showBuffering(sideA, false);
        }

        void hidePoster(boolean sideA) {
            (sideA ? posterA : posterB).setVisibility(GONE);
            showBuffering(sideA, false);
        }

        void showBuffering(boolean sideA, boolean buffering) {
            (sideA ? spinA : spinB).setVisibility(
                buffering ? VISIBLE : GONE);
        }

        void paintEnded(long clock) {
            long durA = state.infoA == null ? 0
                : state.infoA.durationMs;
            long durB = state.infoB == null ? 0
                : state.infoB.durationMs;
            endedA.setVisibility(state.uriA != null
                && Logic.compareSideEnded(clock, durA)
                && !Logic.compareSideEnded(clock,
                    Logic.compareClockMs(durA, durB))
                ? VISIBLE : GONE);
            endedB.setVisibility(state.uriB != null
                && Logic.compareSideEnded(clock, durB)
                && !Logic.compareSideEnded(clock,
                    Logic.compareClockMs(durA, durB))
                ? VISIBLE : GONE);
        }

        void applyMode() {
            requestLayout();
            invalidate();
        }

        void applyZoom() {
            float tx = state.panX * getWidth();
            float ty = state.panY * getHeight();
            for (FrameLayout inner
                    : new FrameLayout[]{innerA, innerB}) {
                inner.setScaleX(state.zoom);
                inner.setScaleY(state.zoom);
                inner.setTranslationX(tx);
                inner.setTranslationY(ty);
            }
        }

        private float aspect(boolean sideA) {
            VideoPlayerEngine.Info info = sideA
                ? state.infoA : state.infoB;
            if (info != null && info.width > 0
                    && info.height > 0) {
                return info.width / (float) info.height;
            }
            return 16f / 9f;
        }

        private boolean landscape() {
            return getResources().getDisplayMetrics()
                    .widthPixels
                > getResources().getDisplayMetrics()
                    .heightPixels;
        }

        @Override protected void onMeasure(int widthSpec,
                                           int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int widthDp = Math.round(width
                / getResources().getDisplayMetrics().density);
            int heightDp;
            if (state.mode == Logic.COMPARE_MODE_SIDE
                    && !landscape()) {
                int each = Math.min(240,
                    Math.round(widthDp / aspect(true)));
                int eachB = Math.min(240,
                    Math.round(widthDp / aspect(false)));
                heightDp = each + eachB + 8;
            } else if (state.mode
                    == Logic.COMPARE_MODE_SIDE) {
                heightDp = Math.min(320, Math.round(
                    (widthDp / 2f) / aspect(true)));
            } else {
                heightDp = Math.min(440,
                    Math.round(widthDp / aspect(true)));
                if (landscape()) {
                    heightDp = Math.min(heightDp, 320);
                }
            }
            int height = Ui.dp(a, Math.max(160, heightDp));
            setMeasuredDimension(width, height);
            int childW = MeasureSpec.makeMeasureSpec(width,
                MeasureSpec.EXACTLY);
            int childH = MeasureSpec.makeMeasureSpec(height,
                MeasureSpec.EXACTLY);
            holderA.measure(childW, childH);
            holderB.measure(childW, childH);
        }

        @Override protected void onLayout(boolean changed,
                int left, int top, int right, int bottom) {
            int w = right - left;
            int h = bottom - top;
            int gap = Ui.dp(a, 8);
            if (state.mode == Logic.COMPARE_MODE_SIDE) {
                divider.setVisibility(GONE);
                holderA.setVisibility(VISIBLE);
                holderB.setVisibility(VISIBLE);
                holderB.setClipBounds(null);
                if (landscape()) {
                    int half = (w - gap) / 2;
                    holderA.layout(0, 0, half, h);
                    holderB.layout(half + gap, 0, w, h);
                    placeChip(labelA, 10, 10);
                    placeChip(labelB, half + gap + 10, 10);
                    placeChip(endedA, 10, h - 40);
                    placeChip(endedB, half + gap + 10,
                        h - 40);
                    placeSpin(spinA, half / 2, h / 2);
                    placeSpin(spinB, half + gap + half / 2,
                        h / 2);
                } else {
                    int half = (h - gap) / 2;
                    holderA.layout(0, 0, w, half);
                    holderB.layout(0, half + gap, w, h);
                    placeChip(labelA, 10, 10);
                    placeChip(labelB, 10, half + gap + 10);
                    placeChip(endedA, 10, half - 40);
                    placeChip(endedB, 10, h - 40);
                    placeSpin(spinA, w / 2, half / 2);
                    placeSpin(spinB, w / 2,
                        half + gap + half / 2);
                }
            } else if (state.mode
                    == Logic.COMPARE_MODE_WIPE) {
                holderA.setVisibility(VISIBLE);
                holderB.setVisibility(VISIBLE);
                holderA.layout(0, 0, w, h);
                holderB.layout(0, 0, w, h);
                int dividerX = Math.round(state.wipe * w);
                holderB.setClipBounds(
                    new android.graphics.Rect(dividerX, 0,
                        w, h));
                divider.setVisibility(VISIBLE);
                int lineW = Math.max(2, Ui.dp(a, 2.5f));
                divider.layout(dividerX - lineW / 2, 0,
                    dividerX + lineW / 2, h);
                placeChip(labelA, 10, 10);
                placeChip(labelB, w - Ui.dp(a, 46), 10);
                placeChip(endedA, 10, h - 40);
                placeChip(endedB, w - Ui.dp(a, 96), h - 40);
                placeSpin(spinA, w / 4, h / 2);
                placeSpin(spinB, w * 3 / 4, h / 2);
            } else {
                divider.setVisibility(GONE);
                holderB.setClipBounds(null);
                holderA.layout(0, 0, w, h);
                holderB.layout(0, 0, w, h);
                holderA.setVisibility(state.toggleSide == 0
                    ? VISIBLE : GONE);
                holderB.setVisibility(state.toggleSide == 1
                    ? VISIBLE : GONE);
                labelA.setVisibility(state.toggleSide == 0
                    ? VISIBLE : GONE);
                labelB.setVisibility(state.toggleSide == 1
                    ? VISIBLE : GONE);
                placeChip(labelA, 10, 10);
                placeChip(labelB, 10, 10);
                placeChip(endedA, 10, h - 40);
                placeChip(endedB, 10, h - 40);
                placeSpin(spinA, w / 2, h / 2);
                placeSpin(spinB, w / 2, h / 2);
            }
            if (state.mode != Logic.COMPARE_MODE_TOGGLE) {
                labelA.setVisibility(VISIBLE);
                labelB.setVisibility(VISIBLE);
            }
            applyZoom();
        }

        private void placeChip(TextView chip, int xDp,
                               int yDp) {
            int w = Math.max(Ui.dp(a, 36),
                chip.getMeasuredWidth());
            int h = Math.max(Ui.dp(a, 26),
                chip.getMeasuredHeight());
            chip.measure(View.MeasureSpec.makeMeasureSpec(
                    Ui.dp(a, 140), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(
                    Ui.dp(a, 40), View.MeasureSpec.AT_MOST));
            w = chip.getMeasuredWidth();
            h = chip.getMeasuredHeight();
            int x = Ui.dp(a, xDp);
            int y = Ui.dp(a, yDp);
            chip.layout(x, y, x + w, y + h);
        }

        private void placeSpin(ProgressBar bar, int cx,
                               int cy) {
            int size = Ui.dp(a, 40);
            bar.measure(View.MeasureSpec.makeMeasureSpec(
                    size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size,
                    View.MeasureSpec.EXACTLY));
            bar.layout(cx - size / 2, cy - size / 2,
                cx + size / 2, cy + size / 2);
        }

        @Override public boolean onTouchEvent(
                MotionEvent event) {
            pinch.onTouchEvent(event);
            if (getParent() != null) {
                getParent()
                    .requestDisallowInterceptTouchEvent(true);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    downX = lastX = event.getX();
                    downY = lastY = event.getY();
                    draggingDivider = state.mode
                        == Logic.COMPARE_MODE_WIPE
                        && Math.abs(event.getX()
                            - state.wipe * getWidth())
                            <= Ui.dp(a, 24);
                    panning = false;
                    long now = System.currentTimeMillis();
                    if (now - lastTapMs < 300) {
                        state.panX = 0;
                        state.panY = 0;
                        screen.setZoom(1f);
                        lastTapMs = 0;
                    } else {
                        lastTapMs = now;
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (pinch.isInProgress()) return true;
                    if (draggingDivider) {
                        state.wipe = Logic.wipeFraction(
                            event.getX(), getWidth());
                        if (screen.wipeBar != null) {
                            screen.wipeBar.setProgress(
                                Math.round(state.wipe * 1000));
                        }
                        requestLayout();
                        return true;
                    }
                    if (state.zoom > 1f) {
                        float dx = event.getX() - lastX;
                        float dy = event.getY() - lastY;
                        if (Math.abs(event.getX() - downX)
                                > Ui.dp(a, 6)
                            || Math.abs(event.getY() - downY)
                                > Ui.dp(a, 6)) {
                            panning = true;
                        }
                        if (panning && getWidth() > 0
                                && getHeight() > 0) {
                            state.panX = Logic.clampComparePan(
                                state.panX + dx / getWidth(),
                                state.zoom);
                            state.panY = Logic.clampComparePan(
                                state.panY + dy / getHeight(),
                                state.zoom);
                            applyZoom();
                        }
                    }
                    lastX = event.getX();
                    lastY = event.getY();
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    boolean tap = Math.abs(event.getX() - downX)
                            <= Ui.dp(a, 10)
                        && Math.abs(event.getY() - downY)
                            <= Ui.dp(a, 10);
                    if (tap && !draggingDivider && !panning
                            && state.mode
                                == Logic.COMPARE_MODE_TOGGLE
                            && state.zoom <= 1f) {
                        state.toggleSide =
                            Logic.compareToggleSide(
                                state.toggleSide);
                        if (screen.toggleBtn != null) {
                            screen.toggleBtn.setText(
                                screen.toggleLabel());
                        }
                        applyMode();
                    }
                    draggingDivider = false;
                    panning = false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    draggingDivider = false;
                    panning = false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    return true;
                default:
                    return true;
            }
        }
    }
}
