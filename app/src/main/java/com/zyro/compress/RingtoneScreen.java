package com.zyro.compress;

import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * Step 20 Ringtone screen: real waveform with a
 * draggable selection (30-second suggestion, player
 * seed honoured), Start/End/Length boxes, preview
 * loop of the exact encoded selection with the
 * exact fade, fade switch, user name, three target
 * buttons (Ringtone / Notification / Alarm) plus
 * Save only, current tone per type with per-type
 * restore of the previous tone, and a clear
 * explanation before "Modify system settings" is
 * ever asked. Permission refused is save-only,
 * stated plainly. Same-file reopen retains
 * selection, settings and scroll.
 */
final class RingtoneScreen {
    private RingtoneScreen() {}

    static final class State {
        String key;
        long seedMs;
        long startMs;
        long endMs;
        boolean manualRange;
        boolean fadeOn = true;
        int type = Logic.TONE_RINGTONE;
        String name = "";
        int kbps = 192;
        boolean kbpsChosen;
        int scrollY;
        float[] peaks;
        boolean peaksLoading;
        boolean peaksDone;
        // Preview sample (exact selection + fade)
        String sampleKey;
        String samplePath;
        boolean sampleMaking;
        String sampleError;
        // Current tone names per type, loaded async
        String[] currentNames;
        boolean[] hasPrevious;
        boolean tonesLoading;
        transient TextView planView;
        transient TextView blockedView;
        transient WaveView waveView;
    }

    private static State retained;
    private static MediaPlayer previewPlayer;
    private static final Object PREVIEW_OWNER =
        "ringtonePreview";
    private static final Handler PREVIEW_HANDLER =
        new Handler(Looper.getMainLooper());

    static void show(MainActivity a, Store.VideoInfo info,
            long seedPositionMs) {
        String key = info.uri == null ? ""
            : info.uri.toString();
        State state;
        if (retained != null && key.equals(retained.key)) {
            state = retained;
            // A fresh player seed overrides Start only
            // when it is a new moment; edits otherwise
            // stay (spec: back keeps selection).
            if (seedPositionMs > 0
                    && seedPositionMs != state.seedMs) {
                state.seedMs = seedPositionMs;
                long[] range = Logic.suggestedToneRange(
                    info.durationMs, seedPositionMs);
                state.startMs = range[0];
                state.endMs = range[1];
                state.manualRange = false;
                clearSample(state);
            }
        } else {
            stopPreview();
            state = new State();
            state.key = key;
            state.seedMs = Math.max(0, seedPositionMs);
            long[] range = Logic.suggestedToneRange(
                info.durationMs, state.seedMs);
            state.startMs = range[0];
            state.endMs = range[1];
            state.name = Logic.toneNameClean(null, info.name);
            if (retained != null) {
                state.fadeOn = retained.fadeOn;
                state.type = retained.type;
                state.kbps = retained.kbps;
                state.kbpsChosen = retained.kbpsChosen;
            }
            retained = state;
            PresetsScreen.applyDefault(a, "ringtone",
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
    }

    private static long lengthMs(State state) {
        return Math.max(0, state.endMs - state.startMs);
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
        v.put("fadeOn", String.valueOf(state.fadeOn));
        v.put("type", String.valueOf(state.type));
        v.put("kbps", String.valueOf(state.kbps));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.fadeOn = p.getBool("fadeOn", state.fadeOn);
        state.type = p.getInt("type", state.type);
        state.kbps = p.getInt("kbps", state.kbps);
        state.kbpsChosen = true;
        clearSample(state);
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Ringtone", () -> {
            stopPreview();
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "ringtone",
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
                    + " as chosen in the player. Suggested "
                    + "30 seconds. Original is not changed.",
                12.5f, a.palette.muted, false));
            col.addView(note);
            col.addView(Ui.spacer(a, 14));
        }
        waveformCard(a, col, info, state);
        timesCard(a, col, info, state);
        previewCard(a, col, info, state);
        fadeCard(a, col, info, state);
        nameCard(a, col, info, state);
        targetCard(a, col, info, state);
        currentCard(a, col, info, state);
        if (state.type != Logic.TONE_SAVE_ONLY
                && !RingtoneEngine.canSetTone(a)) {
            permissionCard(a, col, info, state);
        }
        qualityCard(a, col, info, state);
        planLine(a, col, info, state);

        page.addView(scroll);
        String reason = blockedReason(a, info, state);
        TextView blocked = Ui.text(a,
            reason == null ? "" : reason, 12.5f,
            Ui.ERROR, true);
        blocked.setPadding(Ui.dp(a, 16), Ui.dp(a, 8),
            Ui.dp(a, 16), 0);
        blocked.setVisibility(reason == null
                || a.jobRunning
            ? View.GONE : View.VISIBLE);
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
        a.enterSubScreen("Ringtone:" + state.key,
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
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = sectionLabel(a, "Choose the part");
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        TextView suggest = Ui.tonalButton(a, a.palette,
            "Use 30 seconds", v -> {
                long[] range = Logic.suggestedToneRange(
                    info.durationMs, state.seedMs);
                state.startMs = range[0];
                state.endMs = range[1];
                state.manualRange = false;
                clearSample(state);
                rebuild(a, info, state);
            });
        suggest.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        head.addView(suggest);
        card.addView(head);
        WaveView wave = new WaveView(a, info, state);
        state.waveView = wave;
        card.addView(wave);
        String caption;
        if (state.peaksLoading) {
            caption = "Reading waveform...";
        } else if (state.peaks == null
                || state.peaks.length == 0) {
            caption = "Waveform could not be read for this "
                + "file. The time boxes below still work.";
        } else {
            caption = "Drag the handles, or use the time "
                + "boxes below. Blue part will save.";
        }
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a, caption, 12,
            a.palette.muted, false));
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            Logic.formatDuration(state.startMs) + " to "
                + Logic.formatDuration(state.endMs)
                + " · " + Logic.formatDuration(lengthMs(state))
                + (info.durationMs > Logic.TONE_SUGGEST_MS
                    && !state.manualRange
                    ? " · Suggested 30 seconds" : ""),
            12.5f, a.palette.muted, false));
        if (lengthMs(state) > Logic.TONE_WARN_MS) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "Long tone. Most phones loop the tone, so "
                    + "30 seconds is usually enough.",
                12.5f, a.palette.muted, false));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    /** Real peaks, selection blue, handles 48dp grab. */
    static final class WaveView extends View {
        private final MainActivity activity;
        private final Store.VideoInfo info;
        private final State state;
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int dragHandle = -1; // 0 start, 1 end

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
            setContentDescription("Waveform. Selection "
                + Logic.formatDuration(state.startMs)
                + " to " + Logic.formatDuration(state.endMs)
                + ", " + Logic.formatDuration(lengthMs(state))
                + ". Use the time boxes below to change.");
        }

        private float xForMs(long ms, int w) {
            long dur = Math.max(1, info.durationMs);
            return (float) ms / dur * w;
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            float usable = h / 2f - 8;
            float startX = xForMs(state.startMs, w);
            float endX = xForMs(state.endMs, w);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(activity.palette.chip);
            canvas.drawRect(startX, 0, endX, h, paint);
            float[] peaks = state.peaks;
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
                    long atMs = (long) ((i + 0.5) / bars
                        * Math.max(1, info.durationMs));
                    boolean inside = atMs >= state.startMs
                        && atMs <= state.endMs;
                    double level = Math.max(0.02, peaks[i]);
                    float x = (i + 0.5f) * step;
                    paint.setStrokeWidth(Math.max(2f,
                        step * 0.55f));
                    paint.setStrokeCap(
                        android.graphics.Paint.Cap.ROUND);
                    float half = (float) Math.min(1.0, level)
                        * usable;
                    paint.setColor(inside
                        ? Ui.ACCENT_DEEP : 0xFF9AA3B8);
                    canvas.drawLine(x, mid - half, x,
                        mid + half, paint);
                }
            }
            drawHandle(canvas, startX, mid);
            drawHandle(canvas, endX, mid);
        }

        private void drawHandle(
                android.graphics.Canvas canvas, float x,
                float mid) {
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
            long dur = info.durationMs;
            if (w <= 0 || dur <= 0) return false;
            float startX = xForMs(state.startMs, w);
            float endX = xForMs(state.endMs, w);
            float grab = Ui.dp(activity, 24);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    float x = event.getX();
                    boolean nearStart =
                        Math.abs(x - startX) <= grab;
                    boolean nearEnd =
                        Math.abs(x - endX) <= grab;
                    if (nearStart && nearEnd) {
                        dragHandle = Math.abs(x - startX)
                            <= Math.abs(x - endX) ? 0 : 1;
                    } else if (nearStart) {
                        dragHandle = 0;
                    } else if (nearEnd) {
                        dragHandle = 1;
                    } else {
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
                        state.manualRange = true;
                        clearSample(state);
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
            long dur = info.durationMs;
            float frac = Math.max(0f, Math.min(1f, x / w));
            long atMs = Math.round(frac * dur / 100.0) * 100;
            if (dragHandle == 0) {
                state.startMs = Math.max(0, Math.min(
                    state.endMs - Logic.TONE_MIN_MS, atMs));
            } else {
                state.endMs = Math.min(dur, Math.max(
                    state.startMs + Logic.TONE_MIN_MS, atMs));
            }
            if (state.planView != null) {
                state.planView.setText(planSummary(state));
            }
            invalidate();
        }
    }

    // ------------------------------------------------ times

    private static void timesCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Times"));
        LinearLayout row = Ui.row(a);
        EditText start = timeBox(a, row, "Start",
            Logic.timeInputText(state.startMs));
        row.addView(Ui.hSpacer(a, 8));
        EditText end = timeBox(a, row, "End",
            Logic.timeInputText(state.endMs));
        row.addView(Ui.hSpacer(a, 8));
        EditText length = timeBox(a, row, "Length",
            Logic.timeInputText(lengthMs(state)));
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        TextView error = Ui.text(a, "", 12.5f, Ui.ERROR, true);
        error.setVisibility(View.GONE);
        TextView set = Ui.tonalButton(a, a.palette,
            "Set times", v -> {
                long s = Logic.parseTimeInput(
                    start.getText().toString());
                long e = Logic.parseTimeInput(
                    end.getText().toString());
                long len = Logic.parseTimeInput(
                    length.getText().toString());
                String err = null;
                if (s < 0) err = "Start time is not valid.";
                else if (e < 0 && len < 0) {
                    err = "End or Length time is not valid.";
                } else {
                    // Length changed from shown value wins
                    // over End, like the cutter.
                    if (len >= 0
                            && len != lengthMs(state)) {
                        e = Logic.cutEndFromLength(s, len,
                            info.durationMs);
                    }
                    err = Logic.toneRangeError(
                        info.durationMs, s, e);
                    if (err == null) {
                        state.startMs = s;
                        state.endMs = e;
                        state.manualRange = true;
                        clearSample(state);
                        rebuild(a, info, state);
                        return;
                    }
                }
                error.setText(err);
                error.setVisibility(View.VISIBLE);
            });
        set.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(set);
        card.addView(Ui.spacer(a, 6));
        card.addView(error);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static EditText timeBox(MainActivity a,
            LinearLayout row, String label, String value) {
        LinearLayout box = Ui.column(a);
        box.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lab = Ui.text(a, label, 12,
            a.palette.muted, true);
        lab.setGravity(Gravity.CENTER);
        box.addView(lab);
        box.addView(Ui.spacer(a, 4));
        EditText field = Screens.timeField(a, label, value);
        field.setMinHeight(Ui.dp(a, 54));
        field.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(field);
        row.addView(box);
        return field;
    }

    // ------------------------------------------------ preview

    private static void clearSample(State state) {
        stopPreview();
        state.sampleKey = null;
        state.sampleError = null;
        if (state.samplePath != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(state.samplePath).delete();
            state.samplePath = null;
        }
    }

    private static String sampleKey(State state,
            Store.VideoInfo info) {
        return info.uri + "|" + state.startMs + "|"
            + state.endMs + "|" + state.fadeOn + "|"
            + state.kbps;
    }

    private static void previewCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        String key = sampleKey(state, info);
        if (state.sampleKey != null
                && !state.sampleKey.equals(key)
                && !state.sampleMaking) {
            clearSample(state);
        }
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Preview"));
        card.addView(Ui.text(a,
            "Plays the exact part with the exact fade, "
                + "looping like a tone. Sound uses the "
                + Logic.toneTypeLabel(state.type)
                    .toLowerCase(java.util.Locale.US)
                + " volume.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        boolean playing = previewPlayer != null;
        TextView play = Ui.tonalButton(a, a.palette,
            playing ? "Pause preview" : "Play selection",
            v -> {
                a.hapticTick(v);
                if (previewPlayer != null) {
                    stopPreview();
                    rebuild(a, info, state);
                } else {
                    playPreview(a, info, state, key);
                }
            });
        play.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        card.addView(play);
        String status;
        if (state.sampleMaking) {
            status = "Preparing preview...";
        } else if (state.sampleError != null) {
            status = state.sampleError;
        } else if (lengthMs(state) > 120_000) {
            status = "Preview is available up to 2 minutes. "
                + "Shorten the part to preview; saving "
                + "still works.";
        } else if (state.samplePath != null) {
            status = "Preview ready. It loops until paused.";
        } else {
            status = Logic.formatDuration(lengthMs(state))
                + " loop.";
        }
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, status, 12,
            a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void playPreview(MainActivity a,
            Store.VideoInfo info, State state, String key) {
        if (lengthMs(state) > 120_000) {
            a.toast("Shorten the part to 2 minutes or less "
                + "to preview.");
            return;
        }
        if (state.samplePath != null
                && key.equals(state.sampleKey)) {
            startPreviewPlayer(a, info, state,
                Uri.fromFile(new File(state.samplePath)));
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
        RingtoneEngine.Request req =
            new RingtoneEngine.Request(info, state.startMs,
                state.endMs, state.fadeOn, state.type,
                state.name, state.kbps, null);
        a.thumbExecutor.execute(() -> {
            File tmp = new File(a.getCacheDir(),
                "tone_sample_" + System.currentTimeMillis()
                    + ".m4a");
            String error = null;
            try {
                RingtoneEngine.makeSample(a,
                    new RingtoneEngine.Request(info,
                        req.startMs, req.endMs, req.fadeOn,
                        req.type, req.name, req.kbps, tmp),
                    tmp);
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
                    // Stale sample: never play it.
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
                RingtoneScreen::stopPreview);
            Ui.PlaybackGuard.claim(PREVIEW_OWNER);
            int usage = state.type == Logic.TONE_ALARM
                ? AudioAttributes.USAGE_ALARM
                : state.type == Logic.TONE_NOTIFICATION
                    ? AudioAttributes.USAGE_NOTIFICATION
                    : AudioAttributes.USAGE_NOTIFICATION_RINGTONE;
            previewPlayer = new MediaPlayer();
            previewPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            previewPlayer.setDataSource(a, uri);
            previewPlayer.setLooping(true);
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
        if (previewPlayer != null) {
            try { previewPlayer.stop(); }
            catch (Exception ignored) {}
            try { previewPlayer.release(); }
            catch (Exception ignored) {}
            previewPlayer = null;
        }
    }

    // ------------------------------------------------ fade/name/target

    private static void fadeCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, 56));
        LinearLayout text = Ui.column(a);
        text.addView(Ui.text(a, "Fade in and out", 15,
            a.palette.text, true));
        long[] fade = Logic.toneFadeMs(state.fadeOn,
            lengthMs(state));
        text.addView(Ui.text(a, state.fadeOn
            ? "Soft start " + Logic.fadeSecondsLabel(fade[0])
                .toLowerCase(java.util.Locale.US)
                + ", soft end "
                + Logic.fadeSecondsLabel(fade[1])
                    .toLowerCase(java.util.Locale.US)
                + ". No click when it loops."
            : "Starts and ends at full volume.",
            12, a.palette.muted, false));
        text.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);
        Ui.ToggleView toggle = new Ui.ToggleView(a,
            a.palette, state.fadeOn);
        toggle.setContentDescription("Fade in and out, "
            + (state.fadeOn ? "on" : "off"));
        row.addView(toggle);
        View.OnClickListener click = v -> {
            state.fadeOn = !state.fadeOn;
            clearSample(state);
            rebuild(a, info, state);
        };
        row.setOnClickListener(click);
        toggle.setOnClickListener(click);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void nameCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Name"));
        EditText input = Screens.smallInput(a, state.name,
            "Tone name");
        input.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        input.setContentDescription("Tone name");
        TextView savedAs = Ui.text(a, savedAsText(state),
            12, a.palette.muted, false);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(
                    CharSequence s, int st, int b, int c) {
                state.name = s == null ? "" : s.toString();
                savedAs.setText(savedAsText(state));
                if (state.planView != null) {
                    state.planView.setText(planSummary(state));
                }
                if (state.blockedView != null) {
                    String reason = state.name.trim().isEmpty()
                        ? "Give the tone a name first." : null;
                    state.blockedView.setText(
                        reason == null ? "" : reason);
                    state.blockedView.setVisibility(
                        reason == null
                            ? View.GONE : View.VISIBLE);
                }
            }
            @Override public void afterTextChanged(
                    Editable s) {}
        });
        card.addView(input);
        card.addView(Ui.spacer(a, 8));
        card.addView(savedAs);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String savedAsText(State state) {
        String name = state.name.trim().isEmpty()
            ? "Name" : Logic.toneNameClean(state.name, null);
        if (state.type == Logic.TONE_SAVE_ONLY) {
            return "Saved as " + name
                + ".m4a in Music/ZyroCompress. Phone tone "
                + "will not change.";
        }
        return "Saved as " + name + ".m4a in "
            + Logic.toneFolderName(state.type)
            + ", and in Music/ZyroCompress.";
    }

    private static void targetCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Set as"));
        LinearLayout row = Ui.row(a);
        int[] types = {Logic.TONE_RINGTONE,
            Logic.TONE_NOTIFICATION, Logic.TONE_ALARM};
        for (int i = 0; i < types.length; i++) {
            final int type = types[i];
            boolean selected = state.type == type;
            TextView btn = Ui.text(a,
                Logic.toneTypeLabel(type), 14.5f,
                selected ? Color.WHITE : a.palette.text, true);
            btn.setGravity(Gravity.CENTER);
            btn.setMinHeight(Ui.dp(a, 56));
            btn.setPadding(Ui.dp(a, 6), Ui.dp(a, 8),
                Ui.dp(a, 6), Ui.dp(a, 8));
            btn.setBackground(Ui.solid(a,
                selected ? Ui.ACCENT_DEEP : a.palette.chip,
                16));
            Ui.ripple(btn, a.palette, 16);
            btn.setContentDescription(
                Logic.toneTypeLabel(type)
                    + (selected ? ", selected" : ""));
            btn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            btn.setOnClickListener(v -> {
                state.type = type;
                stopPreview();
                rebuild(a, info, state);
            });
            row.addView(btn);
            if (i < types.length - 1) {
                row.addView(Ui.hSpacer(a, 8));
            }
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        boolean saveOnly =
            state.type == Logic.TONE_SAVE_ONLY;
        TextView save = Ui.tonalButton(a, a.palette,
            saveOnly ? "Save only, selected" : "Save only",
            v -> {
                state.type = Logic.TONE_SAVE_ONLY;
                stopPreview();
                rebuild(a, info, state);
            });
        save.setContentDescription("Save only"
            + (saveOnly ? ", selected" : ""));
        save.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(save);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ current/restore

    private static void currentCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        if (state.currentNames == null
                && !state.tonesLoading) {
            state.tonesLoading = true;
            a.thumbExecutor.execute(() -> {
                int[] types = {Logic.TONE_RINGTONE,
                    Logic.TONE_NOTIFICATION, Logic.TONE_ALARM};
                String[] names = new String[3];
                boolean[] prev = new boolean[3];
                for (int i = 0; i < 3; i++) {
                    names[i] = RingtoneEngine.currentToneName(
                        a, types[i]);
                    prev[i] = RingtoneEngine.hasPreviousTone(
                        a, types[i]);
                }
                a.main.post(() -> {
                    state.tonesLoading = false;
                    state.currentNames = names;
                    state.hasPrevious = prev;
                    if (retained == state) {
                        rebuild(a, info, state);
                    }
                });
            });
        }
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a, "Current tones"));
        int[] types = {Logic.TONE_RINGTONE,
            Logic.TONE_NOTIFICATION, Logic.TONE_ALARM};
        for (int i = 0; i < 3; i++) {
            final int type = types[i];
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(a, 56));
            LinearLayout text = Ui.column(a);
            text.addView(Ui.text(a,
                Logic.toneTypeLabel(type), 15,
                a.palette.text, true));
            text.addView(Ui.text(a,
                "Now: " + (state.currentNames == null
                    ? "Reading..."
                    : state.currentNames[i]),
                12, a.palette.muted, false));
            text.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text);
            if (state.hasPrevious != null
                    && state.hasPrevious[i]) {
                TextView restore = Ui.tonalButton(a,
                    a.palette, "Reset Tone",
                    v -> {
                        stopPreview();
                        ResetToneScreen.show(a, type);
                    });
                restore.setContentDescription(
                    "Open Reset Tone for "
                        + Logic.toneTypeLabel(type)
                            .toLowerCase(java.util.Locale.US));
                restore.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                row.addView(restore);
            } else {
                row.addView(Ui.text(a,
                    "No previous saved", 12,
                    a.palette.muted, false));
            }
            card.addView(row);
            if (i < 2) card.addView(Ui.spacer(a, 6));
        }
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a,
            "Reset Tone shows every saved tone by name "
                + "and time, with play and undo.",
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    // ------------------------------------------------ permission

    private static void permissionCard(MainActivity a,
            LinearLayout col, Store.VideoInfo info,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            "One permission needed"));
        card.addView(Ui.text(a,
            "Android needs \"Modify system settings\" so "
                + "Zyro can change your "
                + Logic.toneTypeLabel(state.type)
                    .toLowerCase(java.util.Locale.US)
                + ". Zyro only changes the tone you pick "
                + "here, and remembers the previous one.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        TextView allow = Ui.tonalButton(a, a.palette,
            "Allow in Settings", v -> openWriteSettings(a));
        allow.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(allow);
        row.addView(Ui.hSpacer(a, 8));
        TextView saveOnly = Ui.tonalButton(a, a.palette,
            "Save only", v -> {
                state.type = Logic.TONE_SAVE_ONLY;
                rebuild(a, info, state);
            });
        saveOnly.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(saveOnly);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void openWriteSettings(MainActivity a) {
        try {
            a.startActivity(
                NewTools.writeSettingsIntent(a));
            a.toast("Allow Zyro Compress, then come back "
                + "and tap Set.");
        } catch (Exception e) {
            a.toast("Could not open Settings on this phone.");
        }
    }

    /** Explanation first, Settings only on the user's
     *  tap. Save-only and Cancel stay real choices. */
    private static void showPermissionDialog(
            MainActivity a, Store.VideoInfo info,
            State state, boolean forSave) {
        android.app.Dialog dialog = new android.app.Dialog(a);
        dialog.setCancelable(true);
        LinearLayout card = Ui.card(a, a.palette);
        card.setBackground(Ui.sheetSurface(a, a.palette));
        card.setElevation(Ui.dp(a, 8));
        card.addView(Ui.text(a, "One permission needed", 19,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a,
            "Android needs \"Modify system settings\" so "
                + "Zyro can change your "
                + Logic.toneTypeLabel(state.type)
                    .toLowerCase(java.util.Locale.US)
                + ". Zyro only changes the tone you pick "
                + "here, and remembers the previous one so "
                + "you can restore it.",
            13, a.palette.muted, false));
        card.addView(Ui.spacer(a, 16));
        card.addView(Ui.primaryButton(a,
            "Allow in Settings", v -> {
                dialog.dismiss();
                openWriteSettings(a);
            }));
        if (forSave) {
            card.addView(Ui.spacer(a, 10));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Save only", v -> {
                    dialog.dismiss();
                    state.type = Logic.TONE_SAVE_ONLY;
                    startSave(a, info, state);
                }));
        }
        card.addView(Ui.spacer(a, 10));
        card.addView(Ui.tonalButtonFull(a, a.palette,
            "Cancel", v -> dialog.dismiss()));
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(
                    Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (a.getResources().getDisplayMetrics()
                    .widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    // ------------------------------------------------ quality/plan/save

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
            "Saved as M4A in Music/ZyroCompress. Cover art "
                + "is kept where present. Original file "
                + "will not be changed.",
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static String planSummary(State state) {
        long est = Logic.audioEstimateBytes(state.kbps,
            lengthMs(state), 1f);
        return Logic.formatDuration(state.startMs) + " to "
            + Logic.formatDuration(state.endMs) + " · "
            + Logic.formatDuration(lengthMs(state))
            + " · Fade " + (state.fadeOn ? "on" : "off")
            + " · " + Logic.toneTypeLabel(state.type)
            + (est > 0 ? " · About "
                + Logic.formatBytes(est) : "");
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
        String err = Logic.toneRangeError(info.durationMs,
            state.startMs, state.endMs);
        if (err != null) return err;
        if (state.name.trim().isEmpty()) {
            return "Give the tone a name first.";
        }
        long est = Logic.audioEstimateBytes(state.kbps,
            lengthMs(state), 1f);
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
        TextView summary = Ui.text(a, planSummary(state),
            13, a.palette.muted, false);
        summary.setMaxLines(2);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        String label = state.type == Logic.TONE_SAVE_ONLY
            ? "Save tone"
            : "Set " + Logic.toneTypeLabel(state.type)
                .toLowerCase(java.util.Locale.US);
        if (a.jobRunning) label = "Queue: " + label;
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
            String now = blockedReason(a, info, state);
            if (now != null) {
                a.toast(now);
                return;
            }
            a.hapticTick(v);
            if (state.type != Logic.TONE_SAVE_ONLY
                    && !RingtoneEngine.canSetTone(a)) {
                showPermissionDialog(a, info, state, true);
                return;
            }
            startSave(a, info, state);
        });
        bar.addView(save);
        return bar;
    }

    private static void startSave(MainActivity a,
            Store.VideoInfo info, State state) {
        stopPreview();
        long est = Logic.audioEstimateBytes(state.kbps,
            lengthMs(state), 1f);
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
        RingtoneEngine.Request req =
            new RingtoneEngine.Request(info, state.startMs,
                state.endMs, state.fadeOn, state.type,
                state.name, state.kbps, null);
        Engine.JobSpec spec = RingtoneEngine.specFor(req);
        String outName = Logic.toneOutputName(req.name,
            state.type, state.startMs, state.endMs,
            state.fadeOn);
        a.executeJob(spec, info, "Ringtone", outName,
            null, true, new MainActivity.JobCallback() {
                @Override public void onDone(
                        MainActivity.ResultData data) {
                    state.currentNames = null;
                    state.hasPrevious = null;
                    Screens.result(a, data);
                }
                @Override public void onError(String msg) {
                    rebuild(a, info, state);
                }
            });
        rebuild(a, info, state);
    }
}
