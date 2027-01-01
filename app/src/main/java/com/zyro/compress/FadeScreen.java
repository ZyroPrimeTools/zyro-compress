package com.zyro.compress;

import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;

/**
 * Step 18 Fade screen: real waveform with draggable
 * fade handles and the exact curve drawn over it,
 * fade in/out 0-15 s (default 3 s, half-second
 * steps), Linear / Exponential / Smooth curve in
 * plain words, Play start and Play end from real
 * encoded samples, quality chips, sticky Save bar
 * with visible blocked reason. A player seed (Fade
 * this part) trims the result to start at that
 * moment; handles map to the trimmed length and the
 * result length is stated. Short files keep the
 * fades inside the file and say so. Same-file reopen
 * retains fades, curve, quality and scroll.
 */
final class FadeScreen {
    private FadeScreen() {}

    static final class State {
        String key;
        int fadeInMs = Logic.FADE_DEFAULT_MS;
        int fadeOutMs = Logic.FADE_DEFAULT_MS;
        int curve = Logic.FADE_CURVE_SMOOTH;
        int kbps = 192;
        boolean kbpsChosen;
        int scrollY;
        long seedMs;
        float[] peaks;
        boolean peaksLoading;
        boolean peaksDone;
        // Preview samples (start / end)
        String sampleKey;
        String startSamplePath;
        String endSamplePath;
        boolean sampleMaking;
        String sampleError;
        transient TextView planView;
        transient TextView inValueView;
        transient TextView outValueView;
        transient WaveView waveView;
    }

    private static State retained;
    private static MediaPlayer previewPlayer;
    private static final Object PREVIEW_OWNER = "fadePreview";
    private static final Handler PREVIEW_HANDLER =
        new Handler(Looper.getMainLooper());
    private static Runnable previewStopper;

    static void show(MainActivity a, Store.VideoInfo info,
            long seedPositionMs) {
        String key = (info.uri == null ? ""
            : info.uri.toString()) + "|" + seedPositionMs;
        State state;
        if (retained != null && key.equals(retained.key)) {
            state = retained;
        } else {
            stopPreview();
            state = new State();
            state.key = key;
            state.seedMs = Math.max(0, seedPositionMs);
            long resultMs = resultMs(info, state);
            // Fresh file: 3 s each, or a quarter of a
            // short file each so a full-volume middle
            // remains. Curve and quality carry over.
            int fresh = (int) Math.min(
                Logic.FADE_DEFAULT_MS,
                Math.max(0, resultMs / 4));
            state.fadeInMs = fresh;
            state.fadeOutMs = fresh;
            if (retained != null) {
                state.curve = retained.curve;
                state.kbps = retained.kbps;
                state.kbpsChosen = retained.kbpsChosen;
            }
            retained = state;
            PresetsScreen.applyDefault(a, "fade",
                preset -> applyPreset(a, state, preset));
        }
        if (!state.kbpsChosen) {
            int capKbps = Engine.maxAacBitrate() / 1000;
            int sourceKbps = info.bitrate > 0
                ? info.bitrate / 1000 : 0;
            state.kbps = Logic.snapAudioKbps(
                sourceKbps > 0 ? sourceKbps : 192, capKbps);
        }
        build(a, info, state);
        if (seedPositionMs > 0 && a.cachedPlayer != null) {
            a.cachedPlayer.seekToMs(seedPositionMs);
        }
    }

    private static long resultMs(Store.VideoInfo info,
            State state) {
        return Math.max(0, info.durationMs - state.seedMs);
    }

    private static long[] effective(Store.VideoInfo info,
            State state) {
        return Logic.effectiveFadeMs(state.fadeInMs,
            state.fadeOutMs, resultMs(info, state));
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

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("fadeInMs", String.valueOf(state.fadeInMs));
        v.put("fadeOutMs", String.valueOf(state.fadeOutMs));
        v.put("curve", String.valueOf(state.curve));
        v.put("kbps", String.valueOf(state.kbps));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.fadeInMs = p.getInt("fadeInMs", state.fadeInMs);
        state.fadeOutMs = p.getInt("fadeOutMs", state.fadeOutMs);
        state.curve = p.getInt("curve", state.curve);
        state.kbps = p.getInt("kbps", state.kbps);
        state.kbpsChosen = true;
        clearSamples(state);
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Fade", () -> {
            stopPreview();
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "fade",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, info, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        col.addView(Screens.playerCard(a, info));
        col.addView(Ui.spacer(a, 14));
        if (state.seedMs > 0) {
            LinearLayout note = Ui.card(a, a.palette);
            note.addView(Ui.text(a,
                "Starts at "
                    + Logic.formatDuration(state.seedMs)
                    + " · Result length "
                    + Logic.formatDuration(
                        resultMs(info, state))
                    + ". Fades in from there and out at "
                    + "the end. Original is not changed.",
                12.5f, a.palette.muted, false));
            col.addView(note);
            col.addView(Ui.spacer(a, 14));
        }
        waveformCard(a, col, info, state);
        fadeCard(a, col, info, state);
        listenCard(a, col, info, state);
        qualityCard(a, col, info, state);
        planLine(a, col, info, state);

        page.addView(scroll);
        String reason = blockedReason(a, info, state);
        if (reason != null && !a.jobRunning) {
            TextView blocked = Ui.text(a, reason, 12.5f,
                Ui.ERROR, true);
            blocked.setPadding(Ui.dp(a, 16), Ui.dp(a, 8),
                Ui.dp(a, 16), 0);
            page.addView(blocked);
        }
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
        a.enterSubScreen("Fade:" + state.key,
            () -> rebuild(a, info, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    // ------------------------------------------------ waveform

    private static void waveformCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        int buckets = WaveformExtractor.DEFAULT_BUCKETS;
        float[] cached = WaveformExtractor.cached(
            info.uri, buckets);
        if (cached != null) {
            state.peaks = cached;
            state.peaksDone = true;
        } else if (!state.peaksLoading && !state.peaksDone) {
            state.peaksLoading = true;
            a.thumbExecutor.execute(() -> {
                float[] peaks = WaveformExtractor.extract(a,
                    info.uri, buckets,
                    () -> retained != state);
                a.main.post(() -> {
                    state.peaksLoading = false;
                    state.peaksDone = true;
                    state.peaks = peaks;
                    if (retained == state) {
                        rebuild(a, info, state);
                    }
                });
            });
        }
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Waveform"));
        WaveView wave = new WaveView(a, info, state);
        state.waveView = wave;
        card.addView(wave);
        long[] eff = effective(info, state);
        String caption;
        if (state.peaksLoading) {
            caption = "Reading waveform...";
        } else if (state.peaks == null
                || state.peaks.length == 0) {
            caption = "Waveform could not be read for this "
                + "file. The sliders below still work.";
        } else {
            caption = "Drag the handles, or use the "
                + "sliders below. The line is the exact "
                + "fade you will hear.";
        }
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a, caption, 12,
            a.palette.muted, false));
        long middle = resultMs(info, state)
            - eff[0] - eff[1];
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a, middle > 0
            ? "Full volume for "
                + Logic.formatDuration(middle)
                + " in the middle."
            : "No full-volume part. Sound rises, then "
                + "falls straight away.",
            12.5f, a.palette.muted, false));
        if (Logic.fadeWasClamped(state.fadeInMs,
                state.fadeOutMs, resultMs(info, state))) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "This file is only "
                    + Logic.formatDuration(
                        resultMs(info, state))
                    + ", so the fades are kept inside it: "
                    + Logic.fadeSecondsLabel(eff[0])
                    + " in, "
                    + Logic.fadeSecondsLabel(eff[1])
                    + " out.",
                12.5f, Ui.ERROR, true));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    /**
     * Real peaks scaled by the exact fade envelope,
     * curve line over them, two draggable handles
     * (48dp grab zones). Only a handle zone starts a
     * drag; other taps seek the player card preview.
     * Drag updates in place, never rebuilds mid-drag.
     */
    static final class WaveView extends View {
        private final MainActivity activity;
        private final Store.VideoInfo info;
        private final State state;
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final Handler handler =
            new Handler(Looper.getMainLooper());
        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                invalidate();
                handler.postDelayed(this, 500);
            }
        };
        private int dragHandle = -1; // 0 in, 1 out

        WaveView(MainActivity a, Store.VideoInfo info,
                State state) {
            super(a);
            this.activity = a;
            this.info = info;
            this.state = state;
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 120)));
            setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            updateDescription();
        }

        void updateDescription() {
            long[] eff = effective(info, state);
            setContentDescription("Waveform. Fade in "
                + Logic.fadeSecondsLabel(eff[0])
                + ", fade out "
                + Logic.fadeSecondsLabel(eff[1]) + ", "
                + Logic.fadeCurveLabel(state.curve)
                    .toLowerCase(java.util.Locale.US)
                + " curve. Use the sliders below to "
                + "change.");
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }

        @Override protected void onDetachedFromWindow() {
            handler.removeCallbacks(ticker);
            super.onDetachedFromWindow();
        }

        private float xForMs(long ms, int w) {
            long result = Math.max(1, resultMs(info, state));
            return (float) ms / result * w;
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            float usable = h / 2f - 8;
            long result = Math.max(1, resultMs(info, state));
            long[] eff = effective(info, state);
            // Fade zones shaded.
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(activity.palette.chip);
            float inX = xForMs(eff[0], w);
            float outX = xForMs(result - eff[1], w);
            if (eff[0] > 0) {
                canvas.drawRect(0, 0, inX, h, paint);
            }
            if (eff[1] > 0) {
                canvas.drawRect(outX, 0, w, h, paint);
            }
            long pos = activity.cachedPlayer == null ? 0
                : activity.cachedPlayer.positionMs()
                    - state.seedMs;
            float played = Math.max(0f, Math.min(1f,
                (float) pos / result));
            float[] peaks = state.peaks;
            if (peaks == null || peaks.length == 0) {
                paint.setColor(0xFF9AA3B8);
                paint.setStrokeWidth(Ui.dp(activity, 2));
                paint.setStrokeCap(
                    android.graphics.Paint.Cap.ROUND);
                canvas.drawLine(0, mid, w, mid, paint);
            } else {
                // Peaks cover the whole file; draw only
                // the result region (seed to end).
                double startFrac = info.durationMs > 0
                    ? (double) state.seedMs
                        / info.durationMs : 0;
                int bars = peaks.length;
                float step = (float) w / bars;
                for (int i = 0; i < bars; i++) {
                    double fileFrac = startFrac
                        + (1 - startFrac) * (i + 0.5) / bars;
                    int peakIndex = Math.min(bars - 1,
                        (int) (fileFrac * bars));
                    long atMs = (long) ((i + 0.5) / bars
                        * result);
                    double gain = Logic.fadeGainAtMs(atMs,
                        result, eff[0], eff[1],
                        state.curve);
                    double level = Math.max(0.02,
                        peaks[peakIndex] * gain);
                    float x = (i + 0.5f) * step;
                    paint.setStrokeWidth(Math.max(2f,
                        step * 0.55f));
                    paint.setStrokeCap(
                        android.graphics.Paint.Cap.ROUND);
                    float half = (float) Math.min(1.0, level)
                        * usable;
                    paint.setColor((i + 0.5f) / bars
                            <= played
                        ? Ui.ACCENT_DEEP : 0xFF9AA3B8);
                    canvas.drawLine(x, mid - half, x,
                        mid + half, paint);
                }
            }
            // Exact curve line, same maths as heard.
            paint.setColor(Ui.ACCENT);
            paint.setStrokeWidth(Ui.dp(activity, 2));
            paint.setStrokeCap(
                android.graphics.Paint.Cap.ROUND);
            float prevX = 0;
            float prevY = mid - (float) Logic.fadeGainAtMs(
                0, result, eff[0], eff[1], state.curve)
                * usable;
            int points = Math.max(24, w / 4);
            for (int i = 1; i <= points; i++) {
                long atMs = result * i / points;
                float x = (float) i / points * w;
                float y = mid - (float) Logic.fadeGainAtMs(
                    atMs, result, eff[0], eff[1],
                    state.curve) * usable;
                canvas.drawLine(prevX, prevY, x, y, paint);
                prevX = x;
                prevY = y;
            }
            // Handles.
            drawHandle(canvas, inX, mid, h);
            drawHandle(canvas, outX, mid, h);
            // Playhead.
            float px = played * w;
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(Ui.dp(activity, 4));
            canvas.drawLine(px, 2, px, h - 2, paint);
            paint.setColor(Ui.ACCENT_DEEP);
            paint.setStrokeWidth(Ui.dp(activity, 2));
            canvas.drawLine(px, 2, px, h - 2, paint);
        }

        private void drawHandle(
                android.graphics.Canvas canvas, float x,
                float mid, int h) {
            float cx = Math.max(Ui.dp(activity, 8),
                Math.min(getWidth() - Ui.dp(activity, 8), x));
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, mid,
                Ui.dp(activity, 11), paint);
            paint.setColor(Ui.ACCENT_DEEP);
            canvas.drawCircle(cx, mid,
                Ui.dp(activity, 9), paint);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(Ui.dp(activity, 2));
            paint.setStrokeCap(
                android.graphics.Paint.Cap.ROUND);
            float r = Ui.dp(activity, 4);
            canvas.drawLine(cx - r, mid - r, cx - r,
                mid + r, paint);
            canvas.drawLine(cx + r, mid - r, cx + r,
                mid + r, paint);
        }

        @Override public boolean onTouchEvent(
                MotionEvent event) {
            int w = getWidth();
            long result = resultMs(info, state);
            if (w <= 0 || result <= 0) return false;
            long[] eff = effective(info, state);
            float inX = xForMs(eff[0], w);
            float outX = xForMs(result - eff[1], w);
            float grab = Ui.dp(activity, 24);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    float x = event.getX();
                    boolean nearIn =
                        Math.abs(x - inX) <= grab;
                    boolean nearOut =
                        Math.abs(x - outX) <= grab;
                    if (nearIn && nearOut) {
                        dragHandle = Math.abs(x - inX)
                            <= Math.abs(x - outX) ? 0 : 1;
                    } else if (nearIn) {
                        dragHandle = 0;
                    } else if (nearOut) {
                        dragHandle = 1;
                    } else {
                        dragHandle = -1;
                        if (activity.cachedPlayer != null) {
                            float frac = Math.max(0f,
                                Math.min(1f, x / w));
                            activity.cachedPlayer.seekToMs(
                                state.seedMs
                                    + (long) (frac * result));
                        }
                        invalidate();
                        return true;
                    }
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                true);
                    }
                    applyDrag(event.getX());
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (dragHandle >= 0) {
                        applyDrag(event.getX());
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    if (dragHandle >= 0) {
                        dragHandle = -1;
                        clearSamples(state);
                        updateDescription();
                        rebuild(activity, info, state);
                        return true;
                    }
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private void applyDrag(float x) {
            int w = getWidth();
            long result = resultMs(info, state);
            float frac = Math.max(0f, Math.min(1f, x / w));
            long atMs = Math.round(frac * result / 100.0)
                * 100;
            if (dragHandle == 0) {
                long maxIn = Math.min(Logic.FADE_MAX_MS,
                    Math.max(0, result - state.fadeOutMs));
                state.fadeInMs = (int) Math.max(0,
                    Math.min(maxIn, atMs));
            } else {
                long maxOut = Math.min(Logic.FADE_MAX_MS,
                    Math.max(0, result - state.fadeInMs));
                long out = result - atMs;
                state.fadeOutMs = (int) Math.max(0,
                    Math.min(maxOut, out));
            }
            refreshLive(state);
            invalidate();
        }
    }

    private static void refreshLive(State state) {
        if (state.inValueView != null) {
            state.inValueView.setText(
                Logic.fadeSecondsLabel(state.fadeInMs));
        }
        if (state.outValueView != null) {
            state.outValueView.setText(
                Logic.fadeSecondsLabel(state.fadeOutMs));
        }
        if (state.planView != null) {
            state.planView.setText(planSummary(state));
        }
        if (state.waveView != null) {
            state.waveView.invalidate();
        }
    }

    // ------------------------------------------------ fade controls

    private static void fadeCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Fade"));
        fadeRow(a, card, info, state, true);
        card.addView(Ui.spacer(a, 14));
        fadeRow(a, card, info, state, false);
        card.addView(Ui.spacer(a, 14));
        card.addView(Ui.text(a, "Curve", 14.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout row = Ui.row(a);
        int[] curves = {Logic.FADE_CURVE_LINEAR,
            Logic.FADE_CURVE_EXPONENTIAL,
            Logic.FADE_CURVE_SMOOTH};
        for (int i = 0; i < curves.length; i++) {
            final int curve = curves[i];
            TextView chip = Ui.chip(a, a.palette,
                Logic.fadeCurveLabel(curve),
                state.curve == curve, v -> {
                    state.curve = curve;
                    clearSamples(state);
                    rebuild(a, info, state);
                });
            chip.setGravity(Gravity.CENTER);
            chip.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            chip.setContentDescription(
                Logic.fadeCurveLabel(curve)
                    + (state.curve == curve
                        ? ", selected" : ""));
            row.addView(chip);
            if (i < curves.length - 1) {
                row.addView(Ui.hSpacer(a, 8));
            }
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a,
            Logic.fadeCurvePlain(state.curve),
            12.5f, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void fadeRow(MainActivity a,
            LinearLayout card, Store.VideoInfo info,
            State state, boolean fadeIn) {
        long result = resultMs(info, state);
        int value = fadeIn ? state.fadeInMs
            : state.fadeOutMs;
        int other = fadeIn ? state.fadeOutMs
            : state.fadeInMs;
        float maxSec = Math.max(0f, Math.min(15f,
            (result - other) / 1000f));
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(a,
            fadeIn ? "Fade in" : "Fade out", 15,
            a.palette.text, true);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        TextView valueView = Ui.text(a,
            Logic.fadeSecondsLabel(value), 15,
            a.palette.text, true);
        if (fadeIn) state.inValueView = valueView;
        else state.outValueView = valueView;
        head.addView(valueView);
        card.addView(head);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.tonalButton(a, a.palette,
            "-0.5s", v -> {
                setFade(a, info, state, fadeIn,
                    (fadeIn ? state.fadeInMs
                        : state.fadeOutMs) - 500);
            });
        minus.setContentDescription("Shorter fade "
            + (fadeIn ? "in" : "out")
            + " by half a second");
        minus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, Ui.TOUCH_MIN)));
        row.addView(minus);
        SeekBar bar = Screens.sliderRange(a, 0f,
            value / 1000f, Math.max(0.001f, maxSec),
            Ui.ACCENT,
            v -> setFade(a, info, state, fadeIn,
                Math.round(v * 2) * 500),
            v -> {
                int ms = Math.round(v * 2) * 500;
                if (fadeIn) state.fadeInMs = ms;
                else state.fadeOutMs = ms;
                refreshLive(state);
            });
        bar.setContentDescription(
            (fadeIn ? "Fade in" : "Fade out")
                + " length in seconds");
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP), 1f));
        row.addView(bar);
        TextView plus = Ui.tonalButton(a, a.palette,
            "+0.5s", v -> {
                setFade(a, info, state, fadeIn,
                    (fadeIn ? state.fadeInMs
                        : state.fadeOutMs) + 500);
            });
        plus.setContentDescription("Longer fade "
            + (fadeIn ? "in" : "out")
            + " by half a second");
        plus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, Ui.TOUCH_MIN)));
        row.addView(plus);
        card.addView(row);
        LinearLayout labels = Ui.row(a);
        TextView lo = Ui.text(a, "Off", 11,
            a.palette.muted, false);
        lo.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(lo);
        TextView hi = Ui.text(a,
            String.format(java.util.Locale.US, "%.1fs",
                maxSec),
            11, a.palette.muted, false);
        hi.setGravity(Gravity.END);
        hi.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(hi);
        card.addView(labels);
    }

    private static void setFade(MainActivity a,
            Store.VideoInfo info, State state,
            boolean fadeIn, int ms) {
        long result = resultMs(info, state);
        int other = fadeIn ? state.fadeOutMs
            : state.fadeInMs;
        int max = (int) Math.min(Logic.FADE_MAX_MS,
            Math.max(0, result - other));
        int clamped = Math.max(0, Math.min(max, ms));
        if (fadeIn) state.fadeInMs = clamped;
        else state.fadeOutMs = clamped;
        clearSamples(state);
        rebuild(a, info, state);
    }

    // ------------------------------------------------ listen

    private static void clearSamples(State state) {
        stopPreview();
        state.sampleKey = null;
        state.sampleError = null;
        if (state.startSamplePath != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(state.startSamplePath).delete();
            state.startSamplePath = null;
        }
        if (state.endSamplePath != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(state.endSamplePath).delete();
            state.endSamplePath = null;
        }
    }

    private static String sampleKey(State state,
            Store.VideoInfo info) {
        return info.uri + "|" + state.seedMs + "|"
            + state.fadeInMs + "|" + state.fadeOutMs + "|"
            + state.curve + "|" + state.kbps;
    }

    private static long[] startWindow(Store.VideoInfo info,
            State state) {
        long result = resultMs(info, state);
        long[] eff = effective(info, state);
        long end = Math.min(result,
            Math.max(3000, eff[0] + 2000));
        return new long[]{0, end};
    }

    private static long[] endWindow(Store.VideoInfo info,
            State state) {
        long result = resultMs(info, state);
        long[] eff = effective(info, state);
        long start = Math.max(0, result
            - Math.max(3000, eff[1] + 2000));
        return new long[]{start, result};
    }

    private static void listenCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        if (resultMs(info, state) <= 0) return;
        String key = sampleKey(state, info);
        if (state.sampleKey != null
                && !state.sampleKey.equals(key)
                && !state.sampleMaking) {
            clearSamples(state);
        }
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Listen check"));
        card.addView(Ui.text(a,
            "Play the start and the end only, with the "
                + "exact fade that will save.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        boolean playing = previewPlayer != null;
        TextView start = Ui.tonalButton(a, a.palette,
            playing ? "Pause" : "Play start", v -> {
                a.hapticTick(v);
                if (previewPlayer != null) {
                    stopPreview();
                    rebuild(a, info, state);
                } else {
                    playPreview(a, info, state, key, true);
                }
            });
        start.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, 52), 1f));
        row.addView(start);
        row.addView(Ui.hSpacer(a, 8));
        TextView end = Ui.tonalButton(a, a.palette,
            playing ? "Pause" : "Play end", v -> {
                a.hapticTick(v);
                if (previewPlayer != null) {
                    stopPreview();
                    rebuild(a, info, state);
                } else {
                    playPreview(a, info, state, key, false);
                }
            });
        end.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, 52), 1f));
        row.addView(end);
        card.addView(row);
        String status;
        if (state.sampleMaking) {
            status = "Preparing preview...";
        } else if (state.sampleError != null) {
            status = state.sampleError;
        } else if (state.startSamplePath != null
                || state.endSamplePath != null) {
            status = "Preview ready at the chosen fade.";
        } else {
            status = "Start window "
                + Logic.formatDuration(
                    startWindow(info, state)[1])
                + ", end window "
                + Logic.formatDuration(resultMs(info, state)
                    - endWindow(info, state)[0]) + ".";
        }
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, status, 12,
            a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void playPreview(MainActivity a,
            Store.VideoInfo info, State state, String key,
            boolean startSide) {
        String path = startSide ? state.startSamplePath
            : state.endSamplePath;
        if (path != null && key.equals(state.sampleKey)) {
            startPreviewPlayer(a, info, state,
                Uri.fromFile(new File(path)));
            rebuild(a, info, state);
            return;
        }
        if (state.sampleMaking) {
            a.toast("Preparing preview...");
            return;
        }
        if (a.jobRunning || a.sampleRunning) {
            a.toast("A job is already running.");
            return;
        }
        state.sampleMaking = true;
        state.sampleError = null;
        state.sampleKey = key;
        a.sampleRunning = true;
        rebuild(a, info, state);
        long[] window = startSide
            ? startWindow(info, state)
            : endWindow(info, state);
        FadeEngine.Request req = new FadeEngine.Request(
            info, state.fadeInMs, state.fadeOutMs,
            state.curve, state.seedMs, state.kbps, null);
        a.thumbExecutor.execute(() -> {
            File tmp = new File(a.getCacheDir(),
                "fade_sample_" + System.currentTimeMillis()
                    + ".m4a");
            String error = null;
            try {
                FadeEngine.makeSample(a, req, window[0],
                    window[1], tmp);
                if (tmp.length() <= 0) {
                    throw new Exception(
                        "Preview output was empty.");
                }
            } catch (Exception e) {
                error = "Preview could not be made on "
                    + "this phone.";
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            String finalError = error;
            a.main.post(() -> {
                a.sampleRunning = false;
                state.sampleMaking = false;
                if (retained != state
                        || !key.equals(state.sampleKey)) {
                    // Stale sample: settings changed
                    // while encoding. Never play it.
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    return;
                }
                if (finalError != null) {
                    state.sampleError = finalError;
                    rebuild(a, info, state);
                    return;
                }
                if (startSide) {
                    state.startSamplePath =
                        tmp.getAbsolutePath();
                } else {
                    state.endSamplePath =
                        tmp.getAbsolutePath();
                }
                startPreviewPlayer(a, info, state,
                    Uri.fromFile(tmp));
                rebuild(a, info, state);
            });
        });
    }

    private static void startPreviewPlayer(MainActivity a,
            Store.VideoInfo info, State state, Uri uri) {
        stopPreview();
        try {
            Ui.PlaybackGuard.register(PREVIEW_OWNER,
                FadeScreen::stopPreview);
            Ui.PlaybackGuard.claim(PREVIEW_OWNER);
            previewPlayer = new MediaPlayer();
            previewPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            previewPlayer.setDataSource(a, uri);
            previewPlayer.setOnCompletionListener(mp -> {
                stopPreview();
                if (retained == state) {
                    rebuild(a, info, state);
                }
            });
            previewPlayer.setOnErrorListener(
                (mp, what, extra) -> {
                    stopPreview();
                    a.toast("Could not play that audio.");
                    if (retained == state) {
                        rebuild(a, info, state);
                    }
                    return true;
                });
            previewPlayer.setOnPreparedListener(mp -> {
                if (mp == previewPlayer) mp.start();
            });
            previewPlayer.prepareAsync();
        } catch (Exception e) {
            stopPreview();
            a.toast("Could not play that audio.");
        }
    }

    private static void stopPreview() {
        if (previewStopper != null) {
            PREVIEW_HANDLER.removeCallbacks(previewStopper);
            previewStopper = null;
        }
        if (previewPlayer != null) {
            try { previewPlayer.stop(); }
            catch (Exception ignored) {}
            try { previewPlayer.release(); }
            catch (Exception ignored) {}
            previewPlayer = null;
        }
    }

    // ------------------------------------------------ quality/plan

    private static void qualityCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        int capKbps = Engine.maxAacBitrate() / 1000;
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Quality"));
        LinearLayout row = Ui.row(a);
        for (int kb : Logic.audioCompressChipsKbps(capKbps)) {
            row.addView(Ui.chip(a, a.palette, kb + "k",
                state.kbps == kb, v -> {
                    state.kbps = kb;
                    state.kbpsChosen = true;
                    clearSamples(state);
                    rebuild(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, row));
        card.addView(Ui.text(a,
            "Saved as M4A in Music/ZyroCompress. Title, "
                + "artist, album and cover art are kept "
                + "where present. Original file will not "
                + "be changed.",
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String planSummary(State state) {
        return "Fade in "
            + Logic.fadeSecondsLabel(state.fadeInMs)
                .toLowerCase(java.util.Locale.US)
            + ", fade out "
            + Logic.fadeSecondsLabel(state.fadeOutMs)
                .toLowerCase(java.util.Locale.US)
            + ", " + Logic.fadeCurveLabel(state.curve)
                .toLowerCase(java.util.Locale.US)
            + " curve.";
    }

    private static void planLine(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        TextView plan = Ui.text(a, planSummary(state),
            12.5f, a.palette.muted, false);
        state.planView = plan;
        col.addView(plan);
        if (Logic.convertLosslessSource(info.audioCodec)) {
            col.addView(Ui.spacer(a, 6));
            col.addView(Ui.text(a,
                "Source is lossless; saved M4A is smaller "
                    + "and lossy.", 12.5f, a.palette.muted,
                false));
        }
        col.addView(Ui.spacer(a, 14));
    }

    private static String blockedReason(MainActivity a,
            Store.VideoInfo info, State state) {
        if (info.audioCodec == null) {
            return "This file has no audio track this "
                + "phone can read.";
        }
        String err = Logic.fadePlanError(
            resultMs(info, state), state.fadeInMs,
            state.fadeOutMs);
        if (err != null) return err;
        long est = Logic.audioEstimateBytes(state.kbps,
            resultMs(info, state), 1f);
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
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        long est = Logic.audioEstimateBytes(state.kbps,
            resultMs(info, state), 1f);
        TextView summary = Ui.text(a,
            "In " + Logic.fadeSecondsLabel(state.fadeInMs)
                + " · Out "
                + Logic.fadeSecondsLabel(state.fadeOutMs)
                + " · " + Logic.fadeCurveLabel(state.curve)
                + (est > 0 ? " · About "
                    + Logic.formatBytes(est) : ""),
            13, a.palette.muted, false);
        summary.setMaxLines(2);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        String label = a.jobRunning
            ? "Queue: Save fade" : "Save fade";
        TextView save = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setMinHeight(Ui.dp(a, 52));
        save.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        save.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(save, a.palette, 999);
        save.setContentDescription(
            reason == null ? label : reason);
        save.setOnClickListener(v -> {
            if (reason != null) {
                a.toast(reason);
                return;
            }
            a.hapticTick(v);
            startSave(a, info, state);
        });
        bar.addView(save);
        return bar;
    }

    private static void startSave(MainActivity a,
            Store.VideoInfo info, State state) {
        stopPreview();
        long est = Logic.audioEstimateBytes(state.kbps,
            resultMs(info, state), 1f);
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            if (est > 0 && !Logic.hasFreeSpace(free, est)) {
                a.toast("Not enough free space. Free up "
                    + "about " + Logic.formatBytes(est * 3)
                    + " and try again.");
                return;
            }
        } catch (Exception ignored) {}
        FadeEngine.Request req = new FadeEngine.Request(
            info, state.fadeInMs, state.fadeOutMs,
            state.curve, state.seedMs, state.kbps, null);
        Engine.JobSpec spec = FadeEngine.specFor(req);
        String outName = Logic.fadeOutputName(info.name,
            state.fadeInMs, state.fadeOutMs, state.curve,
            state.seedMs);
        a.executeJob(spec, info, "Fade", outName,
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
