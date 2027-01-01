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
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 17 Volume screen: measured BS.1770 loudness and
 * sample peak, gain-scaled real waveform with ceiling
 * lines and a predicted peak meter, big 10-200% value
 * with dB, presets and steppers, limiter toggle (on by
 * default, peaks held at -1 dB sample peak), Normalize
 * to -14/-16/-23 LUFS with reachable-result honesty,
 * 10-second A/B listen check from a real encoded
 * sample at the same position, quality chips, sticky
 * Save bar with visible blocked reason. Fresh file
 * starts neutral 100% manual, limiter on; same-file
 * reopen retains mode, gain, target, limiter, quality
 * and scroll. Predicted numbers are always labelled
 * about; measured numbers come from the real file.
 */
final class VolumeScreen {
    private VolumeScreen() {}

    static final class State {
        String uriText;
        int mode = Logic.VOLUME_MODE_GAIN;
        int percent = 100;
        double targetLufs = -14;
        boolean limiter = true;
        int kbps = 192;
        boolean kbpsChosen;
        int scrollY;
        long seedMs;
        float[] peaks;
        boolean peaksLoading;
        boolean peaksDone;
        LoudnessEngine.Measurement measured;
        boolean measuring;
        boolean measureFailed;
        // A/B listen check
        String sampleKey;
        String samplePath;
        boolean sampleMaking;
        String sampleError;
        boolean abAdjusted;
        transient TextView planView;
        transient TextView bigView;
        transient TextView captionView;
        transient WaveView waveView;
        transient MeterView meterView;
        transient TextView meterText;
    }

    private static State retained;
    private static MediaPlayer abPlayer;
    private static String abPlayingKey;
    private static final Object AB_OWNER = "volumeAB";
    private static final Handler AB_HANDLER =
        new Handler(Looper.getMainLooper());
    private static Runnable abStopper;

    static void show(MainActivity a, Store.VideoInfo info,
            long seedPositionMs) {
        String key = info.uri == null ? ""
            : info.uri.toString();
        State state;
        if (retained != null && key.equals(retained.uriText)) {
            state = retained;
        } else {
            stopAb();
            state = new State();
            state.uriText = key;
            if (retained != null) {
                // Target chip and quality carry; gain
                // starts neutral on a fresh file, never
                // loud by surprise.
                state.targetLufs = retained.targetLufs;
                state.kbps = retained.kbps;
                state.kbpsChosen = retained.kbpsChosen;
            }
            retained = state;
            PresetsScreen.applyDefault(a, "volume",
                preset -> applyPreset(a, state, preset));
        }
        if (seedPositionMs > 0) state.seedMs = seedPositionMs;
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

    /** Current gain dB from mode + measurement. */
    private static double gainDb(State state) {
        if (state.mode == Logic.VOLUME_MODE_NORMALIZE
                && state.measured != null) {
            return Logic.normalizeGainDb(state.measured.lufs,
                state.measured.peakDb, state.targetLufs,
                state.limiter);
        }
        return Logic.percentToDb(state.percent);
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("mode", String.valueOf(state.mode));
        v.put("percent", String.valueOf(state.percent));
        v.put("targetLufs", String.valueOf(PresetStore.trim(state.targetLufs)));
        v.put("limiter", String.valueOf(state.limiter));
        v.put("kbps", String.valueOf(state.kbps));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.mode = p.getInt("mode", state.mode);
        state.percent = p.getInt("percent", state.percent);
        state.targetLufs = p.getDouble("targetLufs", state.targetLufs);
        state.limiter = p.getBool("limiter", state.limiter);
        state.kbps = p.getInt("kbps", state.kbps);
        state.kbpsChosen = true;
        clearSample(state);
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Volume", () -> {
            stopAb();
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "volume",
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

        ensureMeasured(a, info, state);
        waveformCard(a, col, info, state);
        loudnessCard(a, col, info, state);
        volumeCard(a, col, info, state);
        normalizeCard(a, col, info, state);
        abCard(a, col, info, state);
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
        a.enterSubScreen("Volume:" + info.uri,
            () -> rebuild(a, info, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    private static void ensureMeasured(MainActivity a,
            Store.VideoInfo info, State state) {
        if (state.measured != null || state.measuring
                || state.measureFailed) {
            return;
        }
        state.measuring = true;
        a.thumbExecutor.execute(() -> {
            LoudnessEngine.Measurement m = null;
            try {
                m = LoudnessEngine.measure(a, info.uri,
                    new AtomicBoolean(false));
            } catch (Exception ignored) {
            }
            final LoudnessEngine.Measurement result = m;
            a.main.post(() -> {
                state.measuring = false;
                if (result != null) {
                    state.measured = result;
                } else {
                    state.measureFailed = true;
                }
                if (retained == state) {
                    rebuild(a, info, state);
                }
            });
        });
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
        String caption;
        if (state.peaksLoading) {
            caption = "Reading waveform...";
        } else if (state.peaks == null
                || state.peaks.length == 0) {
            caption = "Waveform could not be read for this "
                + "file. Preview and volume still work.";
        } else if (state.measured == null) {
            caption = "Measuring loudness... Bars show "
                + "the original volume until measured.";
        } else {
            caption = "Tap the waveform to seek. Bars "
                + "show the new volume; lines mark the "
                + "-1 dB ceiling.";
        }
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a, caption, 12,
            a.palette.muted, false));
        // Predicted peak meter, static from measurement,
        // never a fake live animation.
        card.addView(Ui.spacer(a, 10));
        MeterView meter = new MeterView(a, state);
        state.meterView = meter;
        card.addView(meter);
        TextView meterText = Ui.text(a, meterSummary(state),
            12.5f, a.palette.muted, false);
        state.meterText = meterText;
        card.addView(Ui.spacer(a, 6));
        card.addView(meterText);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String meterSummary(State state) {
        if (state.measured == null) {
            return state.measureFailed
                ? "Peak could not be measured for this file."
                : "Measuring peak...";
        }
        double before = state.measured.peakDb;
        double gain = gainDb(state);
        double predicted = Logic.predictedPeakDb(before,
            gain, state.limiter);
        StringBuilder sb = new StringBuilder();
        sb.append("Peak ")
            .append(String.format(java.util.Locale.US,
                "%.1f dB", before))
            .append(" to about ")
            .append(String.format(java.util.Locale.US,
                "%.1f dB", predicted))
            .append(".");
        if (state.limiter && before + gain
                > Logic.VOLUME_CEILING_DB) {
            sb.append(" Limiter holds peaks at -1 dB "
                + "(about ")
                .append(String.format(java.util.Locale.US,
                    "%.1f dB", before + gain
                        - Logic.VOLUME_CEILING_DB))
                .append(" on the loudest part).");
        } else if (!state.limiter && before + gain > 0) {
            sb.append(" Loudest parts will clip and "
                + "sound harsh.");
        }
        return sb.toString();
    }

    /** Gain-scaled real peaks. Extractor peaks are
     *  normalized, so absolute height uses the measured
     *  peak: bar = peak * measuredPeak * gain. Part
     *  above the ceiling draws red. */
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

        WaveView(MainActivity a, Store.VideoInfo info,
                State state) {
            super(a);
            this.activity = a;
            this.info = info;
            this.state = state;
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 96)));
            setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            setContentDescription(
                "Waveform at the new volume, tap to seek");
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

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            float usable = h / 2f - 6;
            double ceiling = Logic.dbToLinear(
                Logic.VOLUME_CEILING_DB);
            // Ceiling lines at -1 dB.
            paint.setColor(0xFF9AA3B8);
            paint.setStrokeWidth(Ui.dp(activity, 1));
            float cy = (float) (ceiling * usable);
            canvas.drawLine(0, mid - cy, w, mid - cy, paint);
            canvas.drawLine(0, mid + cy, w, mid + cy, paint);
            long pos = activity.cachedPlayer == null ? 0
                : activity.cachedPlayer.positionMs();
            float played = info.durationMs > 0
                ? Math.max(0f, Math.min(1f,
                    (float) pos / info.durationMs)) : 0f;
            float[] peaks = state.peaks;
            if (peaks == null || peaks.length == 0) {
                paint.setStrokeWidth(Ui.dp(activity, 2));
                paint.setStrokeCap(
                    android.graphics.Paint.Cap.ROUND);
                canvas.drawLine(0, mid, w, mid, paint);
            } else {
                double scale = state.measured != null
                    ? state.measured.peakLinear
                        * Logic.dbToLinear(gainDb(state))
                    : 1.0;
                int bars = peaks.length;
                float step = (float) w / bars;
                for (int i = 0; i < bars; i++) {
                    float frac = (i + 0.5f) / bars;
                    double level = Math.max(0.02,
                        peaks[i] * scale);
                    float x = (i + 0.5f) * step;
                    paint.setStrokeWidth(Math.max(2f,
                        step * 0.55f));
                    paint.setStrokeCap(
                        android.graphics.Paint.Cap.ROUND);
                    float half = (float) Math.min(1.0, level)
                        * usable;
                    paint.setColor(frac <= played
                        ? Ui.ACCENT_DEEP : 0xFF9AA3B8);
                    canvas.drawLine(x, mid - half, x,
                        mid + half, paint);
                    if (level > ceiling) {
                        // Over-ceiling tip in red.
                        paint.setColor(Ui.ERROR);
                        float tip = (float) Math.min(1.0,
                            level) * usable;
                        float base = (float) ceiling * usable;
                        canvas.drawLine(x, mid - tip, x,
                            mid - base, paint);
                        canvas.drawLine(x, mid + base, x,
                            mid + tip, paint);
                    }
                }
            }
            float px = played * w;
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(Ui.dp(activity, 4));
            canvas.drawLine(px, 2, px, h - 2, paint);
            paint.setColor(Ui.ACCENT_DEEP);
            paint.setStrokeWidth(Ui.dp(activity, 2));
            canvas.drawLine(px, 2, px, h - 2, paint);
        }

        @Override public boolean onTouchEvent(
                MotionEvent event) {
            if (getWidth() <= 0 || info.durationMs <= 0) {
                return false;
            }
            float frac = Math.max(0f, Math.min(1f,
                event.getX() / getWidth()));
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                true);
                    }
                    if (activity.cachedPlayer != null) {
                        activity.cachedPlayer.seekToMs(
                            (long) (frac * info.durationMs));
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }
    }

    /** Predicted peak bar, -24..0 dB scale. */
    static final class MeterView extends View {
        private final MainActivity activity;
        private final State state;
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);

        MeterView(MainActivity a, State state) {
            super(a);
            this.activity = a;
            this.state = state;
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 22)));
            setContentDescription("Predicted peak meter");
        }

        private float xFor(double db, int w) {
            double frac = (db + 24.0) / 24.0;
            return (float) (Math.max(0, Math.min(1, frac))
                * w);
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            float barH = Ui.dp(activity, 8);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(activity.palette.chip);
            canvas.drawRoundRect(0, mid - barH / 2, w,
                mid + barH / 2, barH / 2, barH / 2, paint);
            if (state.measured != null) {
                double predicted = Logic.predictedPeakDb(
                    state.measured.peakDb, gainDb(state),
                    state.limiter);
                float x = xFor(predicted, w);
                paint.setColor(predicted > 0 ? Ui.ERROR
                    : Ui.ACCENT);
                if (x > 0) {
                    canvas.drawRoundRect(0, mid - barH / 2,
                        x, mid + barH / 2, barH / 2,
                        barH / 2, paint);
                }
            }
            // Ceiling marker at -1 dB.
            float cx = xFor(Logic.VOLUME_CEILING_DB, w);
            paint.setColor(activity.palette.text);
            paint.setStrokeWidth(Ui.dp(activity, 2));
            canvas.drawLine(cx, 2, cx, h - 2, paint);
        }
    }

    // ------------------------------------------------ loudness

    private static void loudnessCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Loudness"));
        if (state.measured == null) {
            card.addView(Ui.text(a, state.measureFailed
                ? "Loudness could not be measured for "
                    + "this file. The volume slider "
                    + "still works."
                : "Measuring loudness...",
                13, a.palette.muted, false));
        } else if (state.measured.silent) {
            card.addView(Ui.text(a,
                "Silent. No sound measured in this file.",
                13, Ui.ERROR, true));
        } else {
            double gain = gainDb(state);
            double afterLufs = state.measured.lufs + gain;
            double afterPeak = Logic.predictedPeakDb(
                state.measured.peakDb, gain, state.limiter);
            card.addView(Ui.text(a,
                "Original   "
                    + Logic.lufsLabel(state.measured.lufs)
                    + "   "
                    + Logic.peakDbLabel(
                        state.measured.peakDb),
                13.5f, a.palette.text, false));
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "After   about "
                    + Logic.lufsLabel(afterLufs)
                    + "   about "
                    + Logic.peakDbLabel(afterPeak)
                    + (state.limiter && state.measured.peakDb
                            + gain
                            > Logic.VOLUME_CEILING_DB
                        ? " (limited)" : ""),
                13.5f, a.palette.text, true));
            if (info.durationMs > 0
                    && info.durationMs < 1000) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Short file, loudness is approximate.",
                    12, a.palette.muted, false));
            }
            if (state.measured.clipped) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Already clipped: the loudest parts "
                        + "are at maximum. Changing "
                        + "volume will not repair the "
                        + "distortion.",
                    12.5f, Ui.ERROR, true));
            }
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ volume

    private static String bigLabel(State state) {
        if (state.mode == Logic.VOLUME_MODE_NORMALIZE
                && state.measured != null) {
            int pct = (int) Math.round(
                Logic.dbToLinear(gainDb(state)) * 100);
            return pct + "%";
        }
        return state.percent + "%";
    }

    private static String captionLabel(State state) {
        double gain = gainDb(state);
        String word = gain < -0.05 ? "Quieter"
            : gain > 0.05 ? "Louder" : "Original volume";
        return Logic.dbLabel(gain) + " · " + word;
    }

    private static void refreshLive(State state) {
        if (state.bigView != null) {
            state.bigView.setText(bigLabel(state));
        }
        if (state.captionView != null) {
            state.captionView.setText(captionLabel(state));
        }
        if (state.waveView != null) {
            state.waveView.invalidate();
        }
        if (state.meterView != null) {
            state.meterView.invalidate();
        }
        if (state.meterText != null) {
            state.meterText.setText(meterSummary(state));
        }
        if (state.planView != null) {
            state.planView.setText(planSummary(state));
        }
    }

    private static void volumeCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Volume"));
        TextView big = Ui.text(a, bigLabel(state), 34,
            a.palette.text, true);
        big.setGravity(Gravity.CENTER);
        big.setContentDescription("Volume, "
            + bigLabel(state) + ", "
            + Logic.dbLabel(gainDb(state)));
        state.bigView = big;
        card.addView(big);
        TextView caption = Ui.text(a, captionLabel(state),
            12.5f, a.palette.muted, false);
        caption.setGravity(Gravity.CENTER);
        state.captionView = caption;
        card.addView(caption);
        if (state.mode == Logic.VOLUME_MODE_NORMALIZE) {
            card.addView(Ui.spacer(a, 6));
            TextView setBy = Ui.text(a,
                "Set by Normalize. Move the slider to "
                    + "take manual control.",
                12, a.palette.muted, false);
            setBy.setGravity(Gravity.CENTER);
            card.addView(setBy);
        }
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        for (int vol : new int[]{50, 100, 150, 200}) {
            final int v = vol;
            TextView chip = Ui.chip(a, a.palette, v + "%",
                state.mode == Logic.VOLUME_MODE_GAIN
                    && state.percent == v,
                view -> {
                    state.mode = Logic.VOLUME_MODE_GAIN;
                    state.percent = v;
                    clearSample(state);
                    rebuild(a, info, state);
                });
            chip.setGravity(Gravity.CENTER);
            chip.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(chip);
            if (v != 200) row.addView(Ui.hSpacer(a, 8));
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 8));
        LinearLayout fineRow = Ui.row(a);
        fineRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.tonalButton(a, a.palette,
            "-5%", v -> {
                state.mode = Logic.VOLUME_MODE_GAIN;
                state.percent = Logic.clampVolumePercent(
                    state.percent - 5);
                clearSample(state);
                rebuild(a, info, state);
            });
        minus.setContentDescription(
            "Quieter by 5 percent");
        minus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(minus);
        SeekBar bar = Screens.sliderRange(a, 10,
            state.percent, 200, Ui.ACCENT,
            value -> {
                state.mode = Logic.VOLUME_MODE_GAIN;
                state.percent = Logic.clampVolumePercent(
                    Math.round(value));
                clearSample(state);
                rebuild(a, info, state);
            },
            value -> {
                state.mode = Logic.VOLUME_MODE_GAIN;
                state.percent = Logic.clampVolumePercent(
                    Math.round(value));
                refreshLive(state);
            });
        bar.setContentDescription("Volume percent");
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP), 1f));
        fineRow.addView(bar);
        TextView plus = Ui.tonalButton(a, a.palette,
            "+5%", v -> {
                state.mode = Logic.VOLUME_MODE_GAIN;
                state.percent = Logic.clampVolumePercent(
                    state.percent + 5);
                clearSample(state);
                rebuild(a, info, state);
            });
        plus.setContentDescription("Louder by 5 percent");
        plus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 72), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(plus);
        card.addView(fineRow);
        LinearLayout labels = Ui.row(a);
        TextView lo = Ui.text(a, "10%", 11,
            a.palette.muted, false);
        lo.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(lo);
        TextView mid = Ui.text(a, "100%", 11,
            a.palette.muted, false);
        mid.setGravity(Gravity.CENTER);
        mid.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(mid);
        TextView hi = Ui.text(a, "200%", 11,
            a.palette.muted, false);
        hi.setGravity(Gravity.END);
        hi.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(hi);
        card.addView(labels);
        card.addView(Ui.spacer(a, 10));
        // Limiter row: whole row tappable.
        LinearLayout limiterRow = Ui.row(a);
        limiterRow.setGravity(Gravity.CENTER_VERTICAL);
        limiterRow.setMinimumHeight(Ui.dp(a, 56));
        LinearLayout limiterText = Ui.column(a);
        limiterText.addView(Ui.text(a, "Limiter", 15,
            a.palette.text, true));
        limiterText.addView(Ui.text(a,
            "Stops harsh clipping. Peaks held at -1 dB.",
            12, a.palette.muted, false));
        limiterText.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        limiterRow.addView(limiterText);
        Ui.ToggleView toggle = new Ui.ToggleView(a,
            a.palette, state.limiter);
        toggle.setContentDescription("Limiter, "
            + (state.limiter ? "on" : "off"));
        limiterRow.addView(toggle);
        View.OnClickListener toggleClick = v -> {
            state.limiter = !state.limiter;
            clearSample(state);
            rebuild(a, info, state);
        };
        limiterRow.setOnClickListener(toggleClick);
        toggle.setOnClickListener(toggleClick);
        card.addView(limiterRow);
        if (!state.limiter && state.measured != null
                && state.measured.peakDb + gainDb(state)
                    > 0) {
            card.addView(Ui.text(a,
                "Limiter off. Loudest parts will clip "
                    + "and sound harsh.",
                12.5f, Ui.ERROR, true));
        } else if (!state.limiter) {
            card.addView(Ui.text(a,
                "Limiter off. No clipping expected at "
                    + "this volume.",
                12, a.palette.muted, false));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ normalize

    private static void normalizeCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Normalize"));
        card.addView(Ui.text(a,
            "One loudness for every file, measured the "
                + "broadcast way (LUFS).",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        double[] targets = Logic.normalizeTargetsLufs();
        for (int i = 0; i < targets.length; i++) {
            final double target = targets[i];
            TextView chip = Ui.chip(a, a.palette,
                Logic.normalizeTargetLabel(target),
                state.targetLufs == target,
                v -> {
                    state.targetLufs = target;
                    if (state.mode
                            == Logic.VOLUME_MODE_NORMALIZE) {
                        clearSample(state);
                    }
                    rebuild(a, info, state);
                });
            chip.setGravity(Gravity.CENTER);
            chip.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(chip);
            if (i < targets.length - 1) {
                row.addView(Ui.hSpacer(a, 8));
            }
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        boolean canNormalize = state.measured != null
            && !state.measured.silent;
        TextView button = Ui.primaryButton(a,
            "Normalize to "
                + Math.round(state.targetLufs) + " LUFS",
            v -> {
                if (state.measured == null) {
                    a.toast(state.measureFailed
                        ? "Loudness could not be measured "
                            + "for this file."
                        : "Measuring loudness...");
                    return;
                }
                if (state.measured.silent) {
                    a.toast("This file is silent. Volume "
                        + "cannot add sound.");
                    return;
                }
                double gain = Logic.normalizeGainDb(
                    state.measured.lufs,
                    state.measured.peakDb,
                    state.targetLufs, state.limiter);
                if (Math.abs(gain) < 0.5) {
                    a.toast("Already about "
                        + Logic.lufsLabel(
                            state.measured.lufs) + ".");
                    return;
                }
                state.mode = Logic.VOLUME_MODE_NORMALIZE;
                clearSample(state);
                rebuild(a, info, state);
            });
        button.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        button.setContentDescription("Normalize to "
            + Math.round(state.targetLufs) + " LUFS"
            + (canNormalize ? "" : ", not ready"));
        card.addView(button);
        if (canNormalize) {
            double gain = Logic.normalizeGainDb(
                state.measured.lufs, state.measured.peakDb,
                state.targetLufs, state.limiter);
            double reach = state.measured.lufs + gain;
            card.addView(Ui.spacer(a, 8));
            String line = Logic.lufsLabel(
                    state.measured.lufs)
                + " to about " + Logic.lufsLabel(reach)
                + " (" + Logic.dbLabel(gain) + ").";
            if (!state.limiter
                    && Logic.normalizePeakLimited(
                        state.measured.lufs,
                        state.measured.peakDb,
                        state.targetLufs)) {
                line += " Turn the limiter on to reach "
                    + Math.round(state.targetLufs)
                    + " LUFS.";
            }
            card.addView(Ui.text(a, line, 12.5f,
                a.palette.muted, false));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ A/B

    private static void clearSample(State state) {
        stopAb();
        state.sampleKey = null;
        state.sampleError = null;
        state.abAdjusted = false;
        if (state.samplePath != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(state.samplePath).delete();
            state.samplePath = null;
        }
    }

    private static String sampleKey(State state,
            Store.VideoInfo info, long startMs,
            long lengthMs) {
        return info.uri + "|" + state.mode + "|"
            + Math.round(gainDb(state) * 100) + "|"
            + state.limiter + "|" + state.kbps + "|"
            + startMs + "|" + lengthMs;
    }

    private static void abCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        if (info.durationMs <= 0) return;
        long[] window = Logic.audioCompressSampleWindow(
            info.durationMs, state.seedMs);
        String key = sampleKey(state, info, window[0],
            window[2]);
        if (state.sampleKey != null
                && !state.sampleKey.equals(key)
                && !state.sampleMaking) {
            clearSample(state);
        }
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            "Listen check · "
                + Math.max(1, window[2] / 1000)
                + " seconds"));
        card.addView(Ui.text(a,
            Logic.formatDuration(window[0]) + "–"
                + Logic.formatDuration(window[1])
                + ". Adjusted plays a real encoded "
                + "sample at the chosen volume, same "
                + "moment as Original."
                + (gainDb(state) >= 3.5
                    ? " Adjusted is much louder, mind "
                        + "your ears." : ""),
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        String[] labels = {"Original", "Adjusted"};
        for (int i = 0; i < 2; i++) {
            final boolean adjusted = i == 1;
            boolean selected =
                state.abAdjusted == adjusted;
            TextView seg = Ui.text(a, labels[i], 14.5f,
                selected ? Color.WHITE : a.palette.text,
                true);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            seg.setPadding(Ui.dp(a, 8), Ui.dp(a, 12),
                Ui.dp(a, 8), Ui.dp(a, 12));
            seg.setBackground(Ui.solid(a,
                selected ? Ui.ACCENT_DEEP
                    : a.palette.chip, 999));
            seg.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            seg.setContentDescription(labels[i]
                + (selected ? ", selected" : ""));
            Ui.ripple(seg, a.palette, 999);
            seg.setOnClickListener(v -> {
                a.hapticTick(v);
                switchAb(a, info, state, window, key,
                    adjusted);
            });
            row.addView(seg);
            if (i == 0) row.addView(Ui.hSpacer(a, 8));
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        boolean playing = abPlayer != null
            && abPlayingKey != null;
        TextView play = Ui.primaryButton(a,
            playing ? "Pause" : state.abAdjusted
                ? "Play adjusted" : "Play original",
            v -> {
                a.hapticTick(v);
                if (abPlayer != null) {
                    stopAb();
                    rebuild(a, info, state);
                } else {
                    playAb(a, info, state, window, key,
                        state.abAdjusted, 0);
                }
            });
        play.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        card.addView(play);
        String status;
        if (state.sampleMaking) {
            status = "Preparing adjusted sample... "
                + "Original can still play.";
        } else if (state.sampleError != null) {
            status = state.sampleError;
        } else if (state.samplePath != null
                && key.equals(state.sampleKey)) {
            status = "Adjusted sample ready at "
                + bigLabel(state) + " ("
                + Logic.dbLabel(gainDb(state)) + ")"
                + (state.limiter ? ", limiter on" : "")
                + ".";
        } else {
            status = "Same moment both sides, so the "
                + "only difference is volume.";
        }
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, status, 12,
            a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void switchAb(MainActivity a,
            Store.VideoInfo info, State state,
            long[] window, String key, boolean adjusted) {
        long offset = 0;
        boolean wasPlaying = abPlayer != null;
        if (wasPlaying) {
            try {
                offset = Math.max(0,
                    abPlayer.getCurrentPosition()
                        - (state.abAdjusted
                            ? 0 : window[0]));
            } catch (Exception ignored) {}
        }
        stopAb();
        state.abAdjusted = adjusted;
        if (wasPlaying) {
            playAb(a, info, state, window, key, adjusted,
                offset);
        } else {
            rebuild(a, info, state);
        }
    }

    private static void playAb(MainActivity a,
            Store.VideoInfo info, State state,
            long[] window, String key, boolean adjusted,
            long offsetMs) {
        offsetMs = Math.max(0, Math.min(offsetMs,
            Math.max(0, window[2] - 250)));
        final long playOffset = offsetMs;
        if (!adjusted) {
            startAbPlayer(a, info, state, info.uri,
                window[0] + offsetMs, window[2] - offsetMs,
                key + "|orig");
            rebuild(a, info, state);
            return;
        }
        if (state.samplePath != null
                && key.equals(state.sampleKey)) {
            startAbPlayer(a, info, state,
                Uri.fromFile(new File(state.samplePath)),
                offsetMs, window[2] - offsetMs,
                key + "|adj");
            rebuild(a, info, state);
            return;
        }
        if (state.mode == Logic.VOLUME_MODE_NORMALIZE
                && state.measured == null) {
            a.toast("Measuring loudness...");
            return;
        }
        if (state.sampleMaking) {
            a.toast("Preparing adjusted sample...");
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
        final double gain = gainDb(state);
        a.thumbExecutor.execute(() -> {
            File tmp = new File(a.getCacheDir(),
                "volume_sample_"
                    + System.currentTimeMillis() + ".m4a");
            String error = null;
            try {
                LoudnessEngine.makeSample(a, info, gain,
                    state.limiter, state.kbps, window[0],
                    window[1], tmp);
                if (tmp.length() <= 0) {
                    throw new Exception(
                        "Sample output was empty.");
                }
            } catch (Exception e) {
                error = "Adjusted sample could not be "
                    + "made on this phone.";
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            String finalError = error;
            a.main.post(() -> {
                a.sampleRunning = false;
                state.sampleMaking = false;
                if (retained != state
                        || !key.equals(state.sampleKey)) {
                    // Stale sample: setting changed while
                    // encoding. Never play it.
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    return;
                }
                if (finalError != null) {
                    state.sampleError = finalError;
                    rebuild(a, info, state);
                    return;
                }
                state.samplePath = tmp.getAbsolutePath();
                if (state.abAdjusted) {
                    startAbPlayer(a, info, state,
                        Uri.fromFile(tmp), playOffset,
                        window[2] - playOffset, key + "|adj");
                }
                rebuild(a, info, state);
            });
        });
    }

    private static void startAbPlayer(MainActivity a,
            Store.VideoInfo info, State state, Uri uri,
            long startMs, long playMs, String playKey) {
        stopAb();
        try {
            Ui.PlaybackGuard.register(AB_OWNER,
                VolumeScreen::stopAb);
            Ui.PlaybackGuard.claim(AB_OWNER);
            abPlayer = new MediaPlayer();
            abPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            abPlayer.setDataSource(a, uri);
            abPlayingKey = playKey;
            abPlayer.setOnCompletionListener(mp -> {
                stopAb();
                if (retained == state) {
                    rebuild(a, info, state);
                }
            });
            abPlayer.setOnErrorListener((mp, what, extra) -> {
                stopAb();
                a.toast("Could not play that audio.");
                if (retained == state) {
                    rebuild(a, info, state);
                }
                return true;
            });
            abPlayer.setOnPreparedListener(mp -> {
                if (mp != abPlayer) return;
                if (startMs > 0) {
                    mp.seekTo((int) Math.min(startMs,
                        Integer.MAX_VALUE));
                }
                mp.start();
                if (playMs > 0) {
                    abStopper = () -> {
                        stopAb();
                        if (retained == state) {
                            rebuild(a, info, state);
                        }
                    };
                    AB_HANDLER.postDelayed(abStopper,
                        playMs + 250);
                }
            });
            abPlayer.prepareAsync();
        } catch (Exception e) {
            stopAb();
            a.toast("Could not play that audio.");
        }
    }

    private static void stopAb() {
        if (abStopper != null) {
            AB_HANDLER.removeCallbacks(abStopper);
            abStopper = null;
        }
        if (abPlayer != null) {
            try { abPlayer.stop(); } catch (Exception ignored) {}
            try { abPlayer.release(); }
            catch (Exception ignored) {}
            abPlayer = null;
        }
        abPlayingKey = null;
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
                    clearSample(state);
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
        return "Volume " + bigLabel(state) + " ("
            + Logic.dbLabel(gainDb(state)) + ")"
            + (state.limiter ? ", limiter on"
                : ", limiter off") + ".";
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
        double measuredLufs = state.measured == null
            ? Double.NaN : state.measured.lufs;
        String err = Logic.volumePlanError(
            info.durationMs, state.mode, state.percent,
            state.targetLufs, measuredLufs);
        if (err != null) return err;
        if (state.mode == Logic.VOLUME_MODE_NORMALIZE
                && state.measured == null) {
            return state.measureFailed
                ? "Loudness could not be measured for "
                    + "this file. Use the volume slider."
                : "Measuring loudness...";
        }
        long est = Logic.audioEstimateBytes(state.kbps,
            info.durationMs, 1f);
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
            info.durationMs, 1f);
        TextView summary = Ui.text(a,
            bigLabel(state) + " · "
                + Logic.dbLabel(gainDb(state))
                + " · Limiter " + (state.limiter
                    ? "on" : "off")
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
            ? "Queue: Save volume"
            : state.mode == Logic.VOLUME_MODE_NORMALIZE
                ? "Save normalized "
                    + Math.round(state.targetLufs) + " LUFS"
                : "Save at " + state.percent + "% volume";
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
        stopAb();
        long est = Logic.audioEstimateBytes(state.kbps,
            info.durationMs, 1f);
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
        LoudnessEngine.Request req =
            new LoudnessEngine.Request(info, state.mode,
                state.percent, state.targetLufs,
                state.limiter, state.kbps, null);
        Engine.JobSpec spec = LoudnessEngine.specFor(req);
        String outName = Logic.volumeOutputName(info.name,
            state.mode, state.percent, state.targetLufs);
        a.executeJob(spec, info, "Volume", outName,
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
