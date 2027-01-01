package com.zyro.compress;

import android.graphics.Color;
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

/**
 * Step 15 Audio Speed screen: real waveform with
 * playhead and tap-to-seek, big speed value, audiobook
 * presets, fine slider + 0.05x steppers, voice pitch
 * -12..+12 semitones with reset, length before/after
 * and labelled estimate live on drag, extreme/long
 * honesty notes, quality chips, sticky Save bar with
 * plain blocked reason. Fresh file starts neutral
 * 1x + pitch 0; same-file reopen retains speed, pitch,
 * quality and scroll. Preview plays at exactly the
 * chosen speed and pitch (chip locked, Step 08 rule).
 */
final class AudioSpeedScreen {
    private AudioSpeedScreen() {}

    static final class State {
        String uriText;
        float speed = 1f;
        int pitch = 0;
        int kbps = 192;
        boolean kbpsChosen;
        int scrollY;
        float[] peaks;
        boolean peaksLoading;
        boolean peaksDone;
        transient TextView planView;
        boolean previewWarned;
    }

    private static State retained;

    static void show(MainActivity a, Store.VideoInfo info,
            long seedPositionMs) {
        String key = info.uri == null ? ""
            : info.uri.toString();
        State state;
        if (retained != null && key.equals(retained.uriText)) {
            state = retained;
        } else {
            state = new State();
            state.uriText = key;
            if (retained != null) {
                // Quality choice carries; speed/pitch start
                // neutral on a fresh file, never 1.5x by
                // surprise (Step 15 critic).
                state.kbps = retained.kbps;
                state.kbpsChosen = retained.kbpsChosen;
            }
            retained = state;
            PresetsScreen.applyDefault(a, "audioSpeed",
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
        // Player seed: preview starts where the owner was
        // listening, not back at zero.
        if (seedPositionMs > 0 && a.cachedPlayer != null) {
            a.cachedPlayer.seekToMs(seedPositionMs);
        }
    }

    private static void rebuild(MainActivity a,
            Store.VideoInfo info, State state) {
        a.markRefresh();
        build(a, info, state);
    }

    private static void applyPreview(MainActivity a,
            State state) {
        if (a.cachedPlayer != null
                && !a.cachedPlayer.setPreviewSpeedPitch(
                    state.speed, state.pitch)
                && !state.previewWarned) {
            state.previewWarned = true;
            a.toast("Preview could not use this speed or "
                + "pitch on this phone. The saved file "
                + "still will.");
        }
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
        v.put("speed", String.valueOf(PresetStore.trim(state.speed)));
        v.put("pitch", String.valueOf(state.pitch));
        v.put("kbps", String.valueOf(state.kbps));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.speed = (float) p.getDouble("speed", state.speed);
        state.pitch = p.getInt("pitch", state.pitch);
        state.kbps = p.getInt("kbps", state.kbps);
        state.kbpsChosen = true;
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Audio Speed", () -> {
            if (a.cachedPlayer != null) {
                a.cachedPlayer.resetPreviewPitch();
            }
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "audioSpeed",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, info, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        // Preview player (proven controls) + one source
        // line from playerCard; no duplicate meta.
        col.addView(Screens.playerCard(a, info));
        applyPreview(a, state);
        col.addView(Ui.spacer(a, 14));

        waveformCard(a, col, info, state);
        speedCard(a, col, info, state);
        pitchCard(a, col, info, state);
        planLine(a, col, info, state);
        qualityCard(a, col, info, state);

        page.addView(scroll);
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
        page.addView(bottomBar(a, info, state));
        a.enterSubScreen("AudioSpeed:" + info.uri,
            () -> rebuild(a, info, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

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
        WaveView wave = new WaveView(a, info, state.peaks);
        card.addView(wave);
        String caption;
        if (state.peaksLoading) {
            caption = "Reading waveform...";
        } else if (state.peaks == null
                || state.peaks.length == 0) {
            caption = "Waveform could not be read for this "
                + "file. Preview and speed still work.";
        } else {
            caption = "Tap the waveform to seek. Preview "
                + "plays at " + Logic.speedLabel(state.speed)
                + ", pitch "
                + Logic.pitchLabel(state.pitch)
                    .toLowerCase(java.util.Locale.US) + ".";
        }
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a, caption, 12,
            a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    /** Real peaks, played part deep blue, playhead line
     *  visible in both themes, tap/drag seek. No peaks =
     *  plain flat line, never fake bars. */
    static final class WaveView extends View {
        private final MainActivity activity;
        private final Store.VideoInfo info;
        private final float[] peaks;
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
                float[] peaks) {
            super(a);
            this.activity = a;
            this.info = info;
            this.peaks = peaks;
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 88)));
            setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            setContentDescription(
                "Waveform, tap to seek in preview");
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
            long pos = activity.cachedPlayer == null ? 0
                : activity.cachedPlayer.positionMs();
            float played = info.durationMs > 0
                ? Math.max(0f, Math.min(1f,
                    (float) pos / info.durationMs)) : 0f;
            if (peaks == null || peaks.length == 0) {
                paint.setColor(0xFF9AA3B8);
                paint.setStrokeWidth(Ui.dp(activity, 2));
                paint.setStrokeCap(
                    android.graphics.Paint.Cap.ROUND);
                canvas.drawLine(0, mid, w, mid, paint);
            } else {
                int bars = peaks.length;
                float step = (float) w / bars;
                for (int i = 0; i < bars; i++) {
                    float frac = (i + 0.5f) / bars;
                    float level = Math.max(0.04f, peaks[i]);
                    paint.setColor(frac <= played
                        ? Ui.ACCENT_DEEP : 0xFF9AA3B8);
                    paint.setStrokeWidth(Math.max(2f,
                        step * 0.55f));
                    paint.setStrokeCap(
                        android.graphics.Paint.Cap.ROUND);
                    float x = (i + 0.5f) * step;
                    float half = level * (h / 2f - 6);
                    canvas.drawLine(x, mid - half, x,
                        mid + half, paint);
                }
            }
            // Playhead: deep blue with white edge, visible
            // on white and dark (Step 12 lesson).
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

    private static void speedCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Speed"));
        TextView big = Ui.text(a,
            Logic.speedLabel(state.speed), 34,
            a.palette.text, true);
        big.setGravity(Gravity.CENTER);
        big.setContentDescription("Audio speed, "
            + Logic.speedLabel(state.speed));
        card.addView(big);
        TextView caption = Ui.text(a,
            state.speed < 1f ? "Slower"
                : state.speed > 1f ? "Faster"
                : "Normal speed",
            12.5f, a.palette.muted, false);
        caption.setGravity(Gravity.CENTER);
        card.addView(caption);
        card.addView(Ui.spacer(a, 10));
        // Presets: equal 3+3 grid, exact-match selected,
        // no tick marks.
        float[] presets = Logic.audioSpeedPresets();
        for (int rowStart = 0; rowStart < presets.length;
                rowStart += 3) {
            LinearLayout row = Ui.row(a);
            for (int i = 0; i < 3; i++) {
                final float sp = presets[rowStart + i];
                TextView chip = Ui.chip(a, a.palette,
                    Logic.speedLabel(sp), state.speed == sp,
                    v -> {
                        state.speed = sp;
                        rebuild(a, info, state);
                    });
                chip.setGravity(Gravity.CENTER);
                chip.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                row.addView(chip);
                if (i < 2) row.addView(Ui.hSpacer(a, 8));
            }
            card.addView(row);
            card.addView(Ui.spacer(a, 8));
        }
        LinearLayout fineRow = Ui.row(a);
        fineRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.tonalButton(a, a.palette,
            "- 0.05x", v -> {
                state.speed = Logic.clampSpeed(
                    state.speed - 0.05f);
                rebuild(a, info, state);
            });
        minus.setContentDescription("Slower by 0.05x");
        minus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 84), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(minus);
        SeekBar bar = Screens.sliderRange(a, Logic.SPEED_MIN,
            state.speed, Logic.SPEED_MAX, Ui.ACCENT,
            value -> {
                state.speed = Logic.clampSpeed(value);
                rebuild(a, info, state);
            },
            value -> {
                float chosen = Logic.clampSpeed(value);
                big.setText(Logic.speedLabel(chosen));
                caption.setText(chosen < 1f ? "Slower"
                    : chosen > 1f ? "Faster"
                    : "Normal speed");
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setPreviewSpeedPitch(
                        chosen, state.pitch);
                }
                if (state.planView != null) {
                    state.planView.setText(planSummary(info,
                        chosen, state.pitch, state.kbps));
                }
            });
        bar.setContentDescription("Audio speed, "
            + Logic.speedLabel(state.speed));
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP), 1f));
        fineRow.addView(bar);
        TextView plus = Ui.tonalButton(a, a.palette,
            "+ 0.05x", v -> {
                state.speed = Logic.clampSpeed(
                    state.speed + 0.05f);
                rebuild(a, info, state);
            });
        plus.setContentDescription("Faster by 0.05x");
        plus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 84), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(plus);
        card.addView(fineRow);
        LinearLayout labels = Ui.row(a);
        TextView lo = Ui.text(a, "0.1x", 11,
            a.palette.muted, false);
        lo.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(lo);
        TextView hi = Ui.text(a, "4x", 11,
            a.palette.muted, false);
        hi.setGravity(Gravity.END);
        labels.addView(hi);
        card.addView(labels);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void pitchCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Voice pitch"));
        TextView value = Ui.text(a,
            Logic.pitchLabel(state.pitch), 20,
            a.palette.text, true);
        value.setGravity(Gravity.CENTER);
        value.setContentDescription("Voice pitch, "
            + Logic.pitchLabel(state.pitch));
        card.addView(value);
        card.addView(Ui.spacer(a, 8));
        LinearLayout fineRow = Ui.row(a);
        fineRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.tonalButton(a, a.palette,
            "-1", v -> {
                state.pitch = Logic.clampPitchSemitones(
                    state.pitch - 1);
                rebuild(a, info, state);
            });
        minus.setContentDescription("Lower pitch by one step");
        minus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 64), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(minus);
        SeekBar bar = Screens.sliderRange(a,
            Logic.PITCH_MIN_SEMITONES, state.pitch,
            Logic.PITCH_MAX_SEMITONES, Ui.ACCENT,
            v -> {
                state.pitch = Logic.clampPitchSemitones(
                    Math.round(v));
                rebuild(a, info, state);
            },
            v -> {
                int chosen = Logic.clampPitchSemitones(
                    Math.round(v));
                value.setText(Logic.pitchLabel(chosen));
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setPreviewSpeedPitch(
                        state.speed, chosen);
                }
                if (state.planView != null) {
                    state.planView.setText(planSummary(info,
                        state.speed, chosen, state.kbps));
                }
            });
        bar.setContentDescription("Voice pitch, "
            + Logic.pitchLabel(state.pitch));
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP), 1f));
        fineRow.addView(bar);
        TextView plus = Ui.tonalButton(a, a.palette,
            "+1", v -> {
                state.pitch = Logic.clampPitchSemitones(
                    state.pitch + 1);
                rebuild(a, info, state);
            });
        plus.setContentDescription("Higher pitch by one step");
        plus.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 64), Ui.dp(a, Ui.TOUCH_MIN)));
        fineRow.addView(plus);
        card.addView(fineRow);
        LinearLayout labels = Ui.row(a);
        TextView lo = Ui.text(a, "Lower", 11,
            a.palette.muted, false);
        lo.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(lo);
        TextView mid = Ui.text(a, "Original", 11,
            a.palette.muted, false);
        mid.setGravity(Gravity.CENTER);
        mid.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(mid);
        TextView hi = Ui.text(a, "Higher", 11,
            a.palette.muted, false);
        hi.setGravity(Gravity.END);
        hi.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(hi);
        card.addView(labels);
        card.addView(Ui.spacer(a, 8));
        TextView reset = Ui.tonalButton(a, a.palette,
            "Reset pitch", v -> {
                if (state.pitch == 0) {
                    a.toast("Pitch is already original.");
                    return;
                }
                state.pitch = 0;
                rebuild(a, info, state);
            });
        reset.setContentDescription("Reset pitch to original");
        reset.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(reset);
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, Logic.pitchHelperLine(),
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String planSummary(Store.VideoInfo info,
            float speed, int pitch, int kbps) {
        long newMs = Logic.audioSpeedDurationMs(
            info.durationMs, speed);
        long est = Logic.audioEstimateBytes(kbps,
            info.durationMs, speed);
        StringBuilder sb = new StringBuilder();
        sb.append("Length ")
            .append(Logic.speedDurationText(info.durationMs))
            .append(" to ")
            .append(Logic.speedDurationText(newMs));
        if (newMs < info.durationMs) {
            sb.append(" · saves ")
                .append(Logic.formatDuration(
                    info.durationMs - newMs));
        } else if (newMs > info.durationMs) {
            sb.append(" · adds ")
                .append(Logic.formatDuration(
                    newMs - info.durationMs));
        }
        if (est > 0) {
            sb.append(" · about ")
                .append(Logic.formatBytes(est))
                .append(" estimated");
        }
        sb.append(". Preview plays at ")
            .append(Logic.speedLabel(speed))
            .append(", pitch ")
            .append(Logic.pitchLabel(pitch)
                .toLowerCase(java.util.Locale.US))
            .append(".");
        return sb.toString();
    }

    private static void planLine(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        TextView plan = Ui.text(a, planSummary(info,
            state.speed, state.pitch, state.kbps), 12.5f,
            a.palette.muted, false);
        state.planView = plan;
        col.addView(plan);
        String quality = Logic.audioSpeedQualityNote(
            state.speed, state.pitch);
        if (!quality.isEmpty()) {
            col.addView(Ui.spacer(a, 6));
            col.addView(Ui.text(a, quality, 12.5f,
                a.palette.muted, false));
        }
        String longNote = Logic.audioSpeedLongNote(
            info.durationMs, state.speed);
        if (!longNote.isEmpty()) {
            col.addView(Ui.spacer(a, 6));
            col.addView(Ui.text(a, longNote, 12.5f,
                a.palette.muted, false));
        }
        if (Logic.convertLosslessSource(info.audioCodec)) {
            col.addView(Ui.spacer(a, 6));
            col.addView(Ui.text(a,
                "Source is lossless; saved M4A is smaller "
                    + "and lossy.", 12.5f, a.palette.muted,
                false));
        }
        String err = Logic.audioSpeedPlanError(
            info.durationMs, state.speed, state.pitch);
        if (err != null) {
            col.addView(Ui.spacer(a, 6));
            col.addView(Ui.text(a, err, 12.5f,
                Ui.ERROR, true));
        }
        col.addView(Ui.spacer(a, 14));
    }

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

    private static View bottomBar(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        String reason = info.audioCodec == null
            ? "This file has no audio track this phone "
                + "can read."
            : Logic.audioSpeedPlanError(
                info.durationMs, state.speed, state.pitch);
        long estForGate = Logic.audioEstimateBytes(
            state.kbps, info.durationMs, state.speed);
        if (reason == null && estForGate > 0) {
            try {
                long free = new StatFs(
                    a.getCacheDir().getAbsolutePath())
                    .getAvailableBytes();
                if (!Logic.hasFreeSpace(free, estForGate)) {
                    reason = "Not enough free space. Free "
                        + "up about "
                        + Logic.formatBytes(estForGate * 3)
                        + " and try again.";
                }
            } catch (Exception ignored) {}
        }
        long newMs = Logic.audioSpeedDurationMs(
            info.durationMs, state.speed);
        long est = Logic.audioEstimateBytes(state.kbps,
            info.durationMs, state.speed);
        TextView summary = Ui.text(a,
            Logic.speedLabel(state.speed)
                + " · Pitch " + Logic.pitchLabel(state.pitch)
                + " · " + Logic.speedDurationText(newMs)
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
            ? "Queue: Save speed" : "Save at "
                + Logic.speedLabel(state.speed);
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
        final String blockReason = reason;
        save.setOnClickListener(v -> {
            if (blockReason != null) {
                a.toast(blockReason);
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
        long est = Logic.audioEstimateBytes(state.kbps,
            info.durationMs, state.speed);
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
        AudioSpeedEngine.Request req =
            new AudioSpeedEngine.Request(info, state.speed,
                state.pitch, state.kbps, null);
        Engine.JobSpec spec = AudioSpeedEngine.specFor(req);
        String outName = Logic.audioSpeedOutputName(
            info.name, state.speed, state.pitch);
        a.executeJob(spec, info, "Audio Speed", outName,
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
