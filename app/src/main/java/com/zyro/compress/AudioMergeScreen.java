package com.zyro.compress;

import android.app.Dialog;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.StatFs;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 13 Audio Merger screen: track cards with real mini
 * waveforms, drag reorder plus 48dp arrows, Clean/Gap/
 * Crossfade join control, measured loudness match,
 * output bitrate/rate/channels, join preview that plays
 * the real rendered transition, retained order/settings/
 * scroll, sticky Merge bar. Broken tracks are named and
 * block the merge; nothing is silently skipped.
 */
final class AudioMergeScreen {
    private AudioMergeScreen() {}

    static final class State {
        List<Uri> uris = new ArrayList<>();
        List<AudioMergeEngine.TrackProbe> probes;
        int joinMode = Logic.AUDIO_JOIN_GAP;
        int gapMs = 0;
        int crossfadeMs = 2000;
        boolean loudness;
        float[] gains;
        boolean measuring;
        boolean measureFailed;
        int kbps = 192;
        int chosenRate;
        int chosenChannels;
        int scrollY;
        boolean probing;
    }

    private static State retained;
    private static float dragStartY = -1;
    private static MediaPlayer trackPlayer;
    private static String playingTrack;
    private static AudioTrack joinTrack;
    private static Thread joinThread;
    private static final Object PREVIEW_OWNER =
        new Object();

    static void show(MainActivity a, List<Uri> initial) {
        stopPreviews();
        State state;
        if (retained != null && initial != null
                && retained.uris.equals(initial)) {
            state = retained;
        } else {
            state = new State();
            if (retained != null) {
                // Settings carry to a new selection;
                // order/probes/scroll do not.
                state.joinMode = retained.joinMode;
                state.gapMs = retained.gapMs;
                state.crossfadeMs = retained.crossfadeMs;
                state.loudness = retained.loudness;
                state.kbps = retained.kbps;
                state.chosenRate = retained.chosenRate;
                state.chosenChannels =
                    retained.chosenChannels;
            }
            if (initial != null) state.uris.addAll(initial);
            retained = state;
            PresetsScreen.applyDefault(a, "audioMerger",
                preset -> applyPreset(a, state, preset));
        }
        build(a, state);
    }

    private static void rebuild(MainActivity a, State state) {
        build(a, state);
    }

    private static int joinMs(State state) {
        return state.joinMode == Logic.AUDIO_JOIN_CROSSFADE
            ? state.crossfadeMs : state.gapMs;
    }

    private static AudioMergeEngine.Plan plan(State state) {
        return state.probes == null ? null
            : AudioMergeEngine.plan(state.probes,
                state.joinMode, joinMs(state), state.kbps,
                state.chosenRate, state.chosenChannels);
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("joinMode", String.valueOf(state.joinMode));
        v.put("gapMs", String.valueOf(state.gapMs));
        v.put("crossfadeMs", String.valueOf(state.crossfadeMs));
        v.put("loudness", String.valueOf(state.loudness));
        v.put("kbps", String.valueOf(state.kbps));
        v.put("rate", String.valueOf(state.chosenRate));
        v.put("channels", String.valueOf(state.chosenChannels));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.joinMode = p.getInt("joinMode", state.joinMode);
        state.gapMs = p.getInt("gapMs", state.gapMs);
        state.crossfadeMs = p.getInt("crossfadeMs", state.crossfadeMs);
        state.loudness = p.getBool("loudness", state.loudness);
        state.kbps = p.getInt("kbps", state.kbps);
        state.chosenRate = p.getInt("rate", state.chosenRate);
        state.chosenChannels = p.getInt("channels", state.chosenChannels);
        state.gains = null;
    }


    private static void build(MainActivity a, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Audio Merger", () -> {
            stopPreviews();
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "audioMerger",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        if (state.probes == null && !state.probing
                && !state.uris.isEmpty()) {
            state.probing = true;
            List<Uri> snapshot = new ArrayList<>(state.uris);
            a.thumbExecutor.execute(() -> {
                List<AudioMergeEngine.TrackProbe> probes =
                    AudioMergeEngine.probeAll(a, snapshot);
                a.main.post(() -> {
                    state.probing = false;
                    if (retained == state
                            && state.uris.equals(snapshot)) {
                        state.probes = probes;
                        rebuild(a, state);
                        maybeMeasure(a, state);
                    }
                });
            });
        }

        AudioMergeEngine.Plan plan = plan(state);

        col.addView(sectionLabel(a, state.uris.size()
            + (state.uris.size() == 1 ? " track" : " tracks")
            + " in order"));
        if (state.uris.isEmpty()) {
            col.addView(Ui.text(a,
                "No tracks yet. Add audio to start.",
                13.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        LinearLayout cards = Ui.column(a);
        for (int i = 0; i < state.uris.size(); i++) {
            LinearLayout unit = Ui.column(a);
            unit.setTag(i);
            unit.addView(trackCard(a, state, cards, unit, i));
            if (plan != null
                    && i < plan.joinPointsMs.length) {
                unit.addView(joinRow(a, state, plan, i));
            }
            cards.addView(unit);
        }
        col.addView(cards);
        col.addView(Ui.spacer(a, 14));
        col.addView(addButton(a, state));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionLabel(a, "Join"));
        col.addView(joinCard(a, state, plan));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionLabel(a, "Output"));
        col.addView(outputCard(a, state, plan));

        page.addView(scroll);
        page.addView(bottomBar(a, state, plan));
        a.enterSubScreen("AudioMerger",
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

    private static View addButton(MainActivity a,
                                  State state) {
        TextView add = Ui.text(a, "Add audio", 15,
            a.palette.text, true);
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(Ui.dp(a, 48));
        add.setBackground(Ui.cardSurface(a, a.palette, 999));
        Ui.ripple(add, a.palette, 999);
        add.setContentDescription("Add audio");
        add.setOnClickListener(v -> {
            a.hapticTick(v);
            stopPreviews();
            Screens.openPicker(a, "Audio Merger", true, true,
                picked -> {
                    state.uris.addAll(picked);
                    state.probes = null;
                    state.gains = null;
                    state.measureFailed = false;
                    rebuild(a, state);
                });
        });
        return add;
    }

    // ------------------------------------------------ tracks

    private static View trackCard(MainActivity a, State state,
            LinearLayout cards, View unit, int index) {
        Uri uri = state.uris.get(index);
        AudioMergeEngine.TrackProbe probe =
            state.probes != null && index < state.probes.size()
                ? state.probes.get(index) : null;
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 4), Ui.dp(a, 6),
            Ui.dp(a, 4), Ui.dp(a, 6));

        LinearLayout top = Ui.row(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout handle = new FrameLayout(a);
        handle.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 56)));
        handle.setContentDescription("Drag track "
            + (index + 1) + " to reorder");
        Ui.IconView grip = Ui.icon(a, "menu", 22,
            a.palette.muted);
        handle.addView(grip, new FrameLayout.LayoutParams(
            Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
        handle.setOnTouchListener(
            (v, e) -> dragCard(a, state, cards, unit, e));
        top.addView(handle);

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
            sb.append(Logic.audioCodecLabel(probe.mime));
            if (probe.sampleRate > 0) {
                sb.append(" · ").append(String.format(
                    java.util.Locale.US, "%.1f kHz",
                    probe.sampleRate / 1000.0));
            }
            sb.append(" · ").append(probe.channels == 1
                ? "Mono" : probe.channels == 2 ? "Stereo"
                : probe.channels + " channels");
            sb.append(" · ")
                .append(Logic.formatBytes(probe.sizeBytes));
            int dupes = 0;
            for (Uri u : state.uris) {
                if (u.equals(uri)) dupes++;
            }
            if (dupes > 1) sb.append(" · Same track again");
            if (state.loudness && state.gains != null
                    && index < state.gains.length) {
                sb.append(" · ").append(
                    Logic.gainDbLabel(state.gains[index]));
            }
            meta = sb.toString();
        }
        texts.addView(Ui.text(a, meta, 12,
            probe != null && probe.error != null
                ? 0xFFD92D20 : a.palette.muted, false));
        top.addView(texts);

        FrameLayout remove = new FrameLayout(a);
        remove.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 48)));
        remove.setContentDescription(
            "Remove track " + (index + 1));
        Ui.IconView x = Ui.icon(a, "x", 20, a.palette.muted);
        remove.addView(x, new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
        Ui.ripple(remove, a.palette, 999);
        remove.setOnClickListener(v -> {
            a.hapticTick(v);
            stopPreviews();
            state.uris.remove(index);
            state.probes = null;
            state.gains = null;
                    state.measureFailed = false;
            rebuild(a, state);
        });
        top.addView(remove);
        card.addView(top);

        LinearLayout bottom = Ui.row(a);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(Ui.dp(a, 48), 0, 0, 0);
        MiniWaveView wave = new MiniWaveView(a,
            Ui.accentText(a.palette));
        wave.setLayoutParams(new LinearLayout.LayoutParams(0,
            Ui.dp(a, 48), 1f));
        wave.setContentDescription("Play track "
            + (index + 1) + " preview");
        wave.setOnClickListener(v -> {
            if (probe != null && probe.error == null) {
                a.hapticTick(v);
                toggleTrackPreview(a, uri);
            }
        });
        bottom.addView(wave);
        if (probe != null && probe.error == null) {
            float[] cached = WaveformExtractor.cached(uri, 48);
            if (cached != null) {
                wave.setPeaks(cached);
            } else {
                a.thumbExecutor.execute(() -> {
                    float[] peaks = WaveformExtractor
                        .extract(a, uri, 48, () -> false);
                    a.main.post(() -> {
                        if (wave.isAttachedToWindow()) {
                            wave.setPeaks(peaks);
                        }
                    });
                });
            }
        }
        TextView duration = Ui.text(a, probe == null
                || probe.durationMs <= 0 ? ""
                : Logic.formatDuration(probe.durationMs),
            12, a.palette.muted, false);
        duration.setPadding(Ui.dp(a, 8), 0, 0, 0);
        bottom.addView(duration);
        bottom.addView(arrowButton(a, state, index, -1));
        bottom.addView(arrowButton(a, state, index, 1));
        card.addView(bottom);
        return card;
    }

    private static View arrowButton(MainActivity a, State state,
                                    int index, int dir) {
        FrameLayout btn = new FrameLayout(a);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, 48), Ui.dp(a, 48)));
        boolean enabled = dir < 0
            ? index > 0 : index < state.uris.size() - 1;
        btn.setContentDescription("Move track " + (index + 1)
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
            stopPreviews();
            moveTrack(state, index, target);
            rebuild(a, state);
        });
        return btn;
    }

    private static void moveTrack(State state, int from,
                                  int to) {
        Uri moved = state.uris.remove(from);
        state.uris.add(to, moved);
        if (state.probes != null
                && state.probes.size() == state.uris.size()) {
            AudioMergeEngine.TrackProbe p =
                state.probes.remove(from);
            state.probes.add(to, p);
        }
        if (state.gains != null
                && state.gains.length == state.uris.size()) {
            float g = state.gains[from];
            if (from < to) {
                System.arraycopy(state.gains, from + 1,
                    state.gains, from, to - from);
            } else {
                System.arraycopy(state.gains, to,
                    state.gains, to + 1, from - to);
            }
            state.gains[to] = g;
        }
    }

    private static boolean dragCard(MainActivity a, State state,
            LinearLayout cards, View unit, MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                stopPreviews();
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
                List<Uri> ordered = new ArrayList<>();
                List<AudioMergeEngine.TrackProbe>
                    orderedProbes = state.probes == null
                        ? null : new ArrayList<>();
                float[] orderedGains = state.gains == null
                    ? null : new float[state.gains.length];
                for (int i = 0; i < cards.getChildCount(); i++) {
                    int at = (Integer) cards.getChildAt(i)
                        .getTag();
                    ordered.add(state.uris.get(at));
                    if (orderedProbes != null) {
                        orderedProbes.add(state.probes.get(at));
                    }
                    if (orderedGains != null
                            && at < state.gains.length) {
                        orderedGains[i] = state.gains[at];
                    }
                }
                state.uris = ordered;
                state.probes = orderedProbes;
                state.gains = orderedGains;
                rebuild(a, state);
                return true;
            }
            default:
                return false;
        }
    }

    /** Real peaks mini waveform; no peaks = flat line,
     *  never invented bars. */
    static final class MiniWaveView extends View {
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private float[] peaks;

        MiniWaveView(MainActivity a, int color) {
            super(a);
            paint.setColor(color);
            paint.setStrokeCap(
                android.graphics.Paint.Cap.ROUND);
        }

        void setPeaks(float[] value) {
            peaks = value;
            invalidate();
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            int bars = peaks != null && peaks.length > 0
                ? peaks.length : 48;
            float slot = w / (float) bars;
            paint.setStrokeWidth(Math.max(2f, slot * 0.55f));
            float mid = h / 2f;
            for (int i = 0; i < bars; i++) {
                float level = peaks != null
                        && peaks.length > 0
                    ? Math.max(0.04f, peaks[i]) : 0.04f;
                float half = Math.max(1.5f,
                    level * (h / 2f - 2));
                float x = slot * i + slot / 2f;
                canvas.drawLine(x, mid - half, x,
                    mid + half, paint);
            }
        }
    }

    // ------------------------------------------------ join

    private static View joinRow(MainActivity a, State state,
            AudioMergeEngine.Plan plan, int index) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, 48));
        row.setPadding(Ui.dp(a, 56), 0, Ui.dp(a, 8), 0);
        StringBuilder label = new StringBuilder("Join at ")
            .append(Logic.formatDuration(
                plan.joinPointsMs[index]));
        if (state.joinMode == Logic.AUDIO_JOIN_CROSSFADE
                && state.crossfadeMs > 0) {
            long effective = plan.effectiveFadeMs[index];
            label.append(" · ")
                .append(Logic.audioJoinMsLabel(
                    (int) effective))
                .append(" crossfade");
            if (effective < state.crossfadeMs) {
                label.append(" (track is short)");
            }
        } else if (state.gapMs > 0) {
            label.append(" · ")
                .append(Logic.audioJoinMsLabel(state.gapMs))
                .append(" gap");
        }
        label.append(" · Preview join");
        TextView text = Ui.text(a, label.toString(), 12.5f,
            Ui.accentText(a.palette), true);
        text.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);
        Ui.IconView chev = Ui.icon(a, "chevron", 18,
            a.palette.muted);
        row.addView(chev, new LinearLayout.LayoutParams(
            Ui.dp(a, 18), Ui.dp(a, 18)));
        row.setContentDescription("Preview join after track "
            + (index + 1) + " at " + Logic.formatDuration(
                plan.joinPointsMs[index]));
        Ui.ripple(row, a.palette, 12);
        row.setOnClickListener(v -> {
            a.hapticTick(v);
            joinPreview(a, state, plan, index);
        });
        return row;
    }

    private static View joinCard(MainActivity a, State state,
            AudioMergeEngine.Plan plan) {
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        boolean clean = state.joinMode
                == Logic.AUDIO_JOIN_GAP && state.gapMs == 0;
        LinearLayout chips = Ui.row(a);
        chips.addView(Ui.chip(a, a.palette, "Clean join",
            clean, v -> {
                state.joinMode = Logic.AUDIO_JOIN_GAP;
                state.gapMs = 0;
                rebuild(a, state);
            }));
        chips.addView(Ui.chip(a, a.palette, "Gap",
            state.joinMode == Logic.AUDIO_JOIN_GAP
                && state.gapMs > 0, v -> {
                state.joinMode = Logic.AUDIO_JOIN_GAP;
                if (state.gapMs == 0) state.gapMs = 1000;
                rebuild(a, state);
            }));
        chips.addView(Ui.chip(a, a.palette, "Crossfade",
            state.joinMode == Logic.AUDIO_JOIN_CROSSFADE,
            v -> {
                state.joinMode =
                    Logic.AUDIO_JOIN_CROSSFADE;
                rebuild(a, state);
            }));
        card.addView(chips);
        card.addView(Ui.spacer(a, 10));
        if (clean) {
            card.addView(Ui.text(a,
                "No gap, no overlap. Tracks play one "
                    + "after another.",
                12.5f, a.palette.muted, false));
        } else {
            boolean fade = state.joinMode
                == Logic.AUDIO_JOIN_CROSSFADE;
            int value = fade ? state.crossfadeMs
                : state.gapMs;
            TextView valueLabel = Ui.text(a,
                (fade ? "Crossfade length: "
                    : "Gap between tracks: ")
                    + Logic.audioJoinMsLabel(value)
                    .replace("s", " seconds"),
                13.5f, a.palette.text, false);
            card.addView(valueLabel);
            SeekBar bar = new SeekBar(a);
            Ui.styleSeekBar(bar, a.palette);
            bar.setMax(Logic.AUDIO_JOIN_MS.length - 1);
            int at = 0;
            for (int i = 0; i < Logic.AUDIO_JOIN_MS.length;
                    i++) {
                if (Logic.AUDIO_JOIN_MS[i] <= value) at = i;
            }
            bar.setProgress(at);
            bar.setMinimumHeight(Ui.dp(a, 48));
            bar.setContentDescription(fade
                ? "Crossfade length" : "Gap between tracks");
            bar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar s,
                            int p, boolean user) {
                        int ms = Logic.AUDIO_JOIN_MS[p];
                        if (fade) state.crossfadeMs = ms;
                        else state.gapMs = ms;
                        valueLabel.setText((fade
                            ? "Crossfade length: "
                            : "Gap between tracks: ")
                            + Logic.audioJoinMsLabel(ms)
                                .replace("s", " seconds"));
                    }
                    public void onStartTrackingTouch(
                            SeekBar s) {}
                    public void onStopTrackingTouch(SeekBar s) {
                        rebuild(a, state);
                    }
                });
            card.addView(bar);
            if (fade) {
                card.addView(Ui.text(a,
                    "Tracks overlap and blend with equal "
                        + "power, so the level stays steady. "
                        + "The merged file is shorter by the "
                        + "overlap.",
                    12.5f, a.palette.muted, false));
            }
        }
        card.addView(Ui.spacer(a, 6));
        String loudnessSub = state.measuring
            ? "Measuring track levels..."
            : state.loudness && state.measureFailed
            ? "Could not measure here; the merge will "
                + "measure before joining."
            : "Measures each track and balances the "
                + "volume. Originals stay unchanged.";
        card.addView(Screens.settingRow(a, "Match loudness",
            loudnessSub,
            Screens.toggle(a, state.loudness, on -> {
                state.loudness = on;
                if (!on) state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            })));
        return card;
    }

    private static void maybeMeasure(MainActivity a,
                                     State state) {
        if (!state.loudness || state.measuring
                || state.probes == null
                || state.gains != null) {
            return;
        }
        AudioMergeEngine.Plan plan = plan(state);
        if (plan == null || plan.error != null) return;
        state.measuring = true;
        List<AudioMergeEngine.TrackProbe> snapshot =
            new ArrayList<>(state.probes);
        a.thumbExecutor.execute(() -> {
            float[] gains = null;
            try {
                gains = AudioMergeEngine.measureGains(a,
                    snapshot, plan, null);
            } catch (Exception ignored) {}
            float[] result = gains;
            a.main.post(() -> {
                state.measuring = false;
                if (retained == state && state.loudness
                        && state.probes != null
                        && state.probes.equals(snapshot)) {
                    state.gains = result;
                    state.measureFailed = result == null;
                    rebuild(a, state);
                }
            });
        });
    }

    // ------------------------------------------------ output

    private static View outputCard(MainActivity a, State state,
            AudioMergeEngine.Plan plan) {
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        card.addView(Ui.text(a, "M4A quality", 13.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        HorizontalScrollView kbpsScroll =
            new HorizontalScrollView(a);
        kbpsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout kbpsRow = Ui.row(a);
        int capKbps = Engine.maxAacBitrate() / 1000;
        for (int kbps : new int[]{96, 128, 192, 256, 320}) {
            if (kbps > capKbps && kbps != 96) continue;
            kbpsRow.addView(Ui.chip(a, a.palette,
                kbps + "k", state.kbps == kbps, v -> {
                    state.kbps = kbps;
                    rebuild(a, state);
                }));
        }
        kbpsScroll.addView(kbpsRow);
        card.addView(kbpsScroll);
        card.addView(Ui.spacer(a, 12));
        card.addView(Ui.text(a, "Sample rate", 13.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout rateRow = Ui.row(a);
        rateRow.addView(Ui.chip(a, a.palette, "Auto",
            state.chosenRate == 0, v -> {
                state.chosenRate = 0;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        rateRow.addView(Ui.chip(a, a.palette, "44.1 kHz",
            state.chosenRate == 44100, v -> {
                state.chosenRate = 44100;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        rateRow.addView(Ui.chip(a, a.palette, "48 kHz",
            state.chosenRate == 48000, v -> {
                state.chosenRate = 48000;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        card.addView(rateRow);
        card.addView(Ui.spacer(a, 12));
        card.addView(Ui.text(a, "Channels", 13.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout chRow = Ui.row(a);
        chRow.addView(Ui.chip(a, a.palette, "Auto",
            state.chosenChannels == 0, v -> {
                state.chosenChannels = 0;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        chRow.addView(Ui.chip(a, a.palette, "Stereo",
            state.chosenChannels == 2, v -> {
                state.chosenChannels = 2;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        chRow.addView(Ui.chip(a, a.palette, "Mono",
            state.chosenChannels == 1, v -> {
                state.chosenChannels = 1;
                state.gains = null;
                    state.measureFailed = false;
                rebuild(a, state);
                maybeMeasure(a, state);
            }));
        card.addView(chRow);
        card.addView(Ui.spacer(a, 12));
        if (plan == null) {
            card.addView(Ui.text(a, "Reading tracks...",
                13.5f, a.palette.muted, false));
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append(plan.channels == 2 ? "Stereo" : "Mono")
                .append(" · ").append(String.format(
                    java.util.Locale.US, "%.1f kHz",
                    plan.rate / 1000.0))
                .append(" · M4A ").append(state.kbps)
                .append(" kbps");
            if (plan.totalMs > 0) {
                sb.append("\nTotal length ")
                    .append(Logic.formatDuration(plan.totalMs));
                if (plan.estimateBytes > 0) {
                    sb.append(" · About ")
                        .append(Logic.formatBytes(
                            plan.estimateBytes))
                        .append(" (estimate)");
                }
            }
            card.addView(Ui.text(a, sb.toString(), 13.5f,
                a.palette.text, false));
            if (plan.anyMono && plan.channels == 2) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Mono tracks will play in both ears. "
                        + "Output is stereo.",
                    12.5f, a.palette.muted, false));
            } else if (plan.channels == 1) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, "Output is mono.",
                    12.5f, a.palette.muted, false));
            }
            if (plan.anySurround) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Surround tracks will mix to stereo "
                        + "front channels.",
                    12.5f, a.palette.muted, false));
            }
            if (plan.anyResample) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Tracks are resampled to one rate. "
                        + "Pitch and speed do not change.",
                    12.5f, a.palette.muted, false));
            }
        }
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            "Saves to Music/ZyroCompress. "
                + "Originals stay unchanged.",
            12.5f, a.palette.muted, false));
        return card;
    }

    // ------------------------------------------------ preview

    private static void toggleTrackPreview(MainActivity a,
                                           Uri uri) {
        String key = uri.toString();
        if (trackPlayer != null && key.equals(playingTrack)) {
            stopPreviews();
            return;
        }
        stopPreviews();
        try {
            Ui.PlaybackGuard.register(PREVIEW_OWNER,
                AudioMergeScreen::stopPreviews);
            Ui.PlaybackGuard.claim(PREVIEW_OWNER);
            trackPlayer = new MediaPlayer();
            trackPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            trackPlayer.setDataSource(a, uri);
            trackPlayer.setOnCompletionListener(
                mp -> stopPreviews());
            trackPlayer.setOnErrorListener((mp, what, extra) -> {
                stopPreviews();
                a.toast("Could not play that track.");
                return true;
            });
            playingTrack = key;
            trackPlayer.prepareAsync();
            trackPlayer.setOnPreparedListener(mp -> {
                if (mp == trackPlayer) mp.start();
            });
        } catch (Exception e) {
            stopPreviews();
            a.toast("Could not play that track.");
        }
    }

    private static void joinPreview(MainActivity a, State state,
            AudioMergeEngine.Plan plan, int index) {
        if (state.probes == null
                || index + 1 >= state.probes.size()) return;
        stopPreviews();
        AudioMergeEngine.TrackProbe prev =
            state.probes.get(index);
        AudioMergeEngine.TrackProbe next =
            state.probes.get(index + 1);
        float prevGain = state.loudness
                && state.gains != null
                && index < state.gains.length
            ? state.gains[index] : 1f;
        float nextGain = state.loudness
                && state.gains != null
                && index + 1 < state.gains.length
            ? state.gains[index + 1] : 1f;
        Dialog dialog = new Dialog(a);
        LinearLayout box = Ui.column(a);
        box.setBackground(Ui.cardSurface(a, a.palette, 24));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 20),
            Ui.dp(a, 20), Ui.dp(a, 20));
        box.addView(Ui.text(a, "Join at "
            + Logic.formatDuration(plan.joinPointsMs[index]),
            17, a.palette.text, true));
        box.addView(Ui.spacer(a, 6));
        box.addView(Ui.text(a,
            "End of track " + (index + 1)
                + " into start of track " + (index + 2)
                + ", exactly as the merge will sound"
                + (state.loudness && state.gains != null
                    ? " with loudness match" : "") + ".",
            13, a.palette.muted, false));
        box.addView(Ui.spacer(a, 14));
        TextView status = Ui.text(a,
            "Preparing preview...", 13,
            a.palette.muted, false);
        box.addView(status);
        box.addView(Ui.spacer(a, 14));
        TextView play = Ui.text(a, "Play join", 15,
            Color.WHITE, true);
        play.setGravity(Gravity.CENTER);
        play.setMinHeight(Ui.dp(a, 48));
        play.setBackground(Ui.solid(a, a.palette.muted, 999));
        Ui.ripple(play, a.palette, 999);
        box.addView(play);
        box.addView(Ui.spacer(a, 10));
        TextView close = Ui.text(a, "Close", 15,
            a.palette.text, true);
        close.setGravity(Gravity.CENTER);
        close.setMinHeight(Ui.dp(a, 48));
        close.setBackground(Ui.cardSurface(a, a.palette, 999));
        Ui.ripple(close, a.palette, 999);
        close.setOnClickListener(v -> dialog.dismiss());
        box.addView(close);
        dialog.setContentView(box);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(
                    Color.TRANSPARENT));
        }
        dialog.setOnDismissListener(d -> stopPreviews());
        dialog.show();
        int joinMode = state.joinMode;
        int joinMs = joinMs(state);
        a.thumbExecutor.execute(() -> {
            float[] pcm = null;
            String error = null;
            try {
                pcm = AudioMergeEngine.renderJoinPreview(a,
                    prev, next, plan, joinMode, joinMs,
                    prevGain, nextGain);
            } catch (Exception e) {
                error = e.getMessage();
            }
            float[] ready = pcm;
            String failed = error;
            a.main.post(() -> {
                if (!dialog.isShowing()) return;
                if (ready == null || ready.length == 0) {
                    status.setText("Preview could not be "
                        + "prepared"
                        + (failed == null ? "."
                            : ": " + failed));
                    return;
                }
                status.setText("Ready. "
                    + Logic.formatDuration(
                        ready.length / plan.channels
                            * 1000L / plan.rate)
                    + " of real transition.");
                play.setBackground(Ui.solid(a,
                    Ui.ACCENT_DEEP, 999));
                play.setOnClickListener(v -> {
                    if (joinTrack != null) {
                        stopPreviews();
                        play.setText("Play join");
                    } else {
                        play.setText("Stop");
                        playJoinPcm(a, ready, plan,
                            () -> a.main.post(() ->
                                play.setText("Play join")));
                    }
                });
            });
        });
    }

    private static void playJoinPcm(MainActivity a, float[] pcm,
            AudioMergeEngine.Plan plan, Runnable onDone) {
        stopPreviews();
        Ui.PlaybackGuard.register(PREVIEW_OWNER,
            AudioMergeScreen::stopPreviews);
        Ui.PlaybackGuard.claim(PREVIEW_OWNER);
        int channelMask = plan.channels == 1
            ? AudioFormat.CHANNEL_OUT_MONO
            : AudioFormat.CHANNEL_OUT_STEREO;
        int minBuffer = AudioTrack.getMinBufferSize(plan.rate,
            channelMask, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(
                    AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
            .setAudioFormat(new AudioFormat.Builder()
                .setSampleRate(plan.rate)
                .setChannelMask(channelMask)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build())
            .setBufferSizeInBytes(Math.max(minBuffer,
                plan.rate * plan.channels * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build();
        joinTrack = track;
        joinThread = new Thread(() -> {
            try {
                track.play();
                short[] chunk = new short[8192
                    * plan.channels];
                int at = 0;
                while (at < pcm.length
                        && joinTrack == track) {
                    int count = Math.min(chunk.length,
                        pcm.length - at);
                    for (int i = 0; i < count; i++) {
                        float v = Math.max(-1f,
                            Math.min(1f, pcm[at + i]));
                        chunk[i] = (short) Math.round(
                            v * 32767f);
                    }
                    int written = track.write(chunk, 0, count);
                    if (written <= 0) break;
                    at += written;
                }
                if (joinTrack == track) {
                    track.stop();
                }
            } catch (Exception ignored) {
            } finally {
                if (joinTrack == track) {
                    joinTrack = null;
                    try { track.release(); }
                    catch (Exception ignored) {}
                    if (onDone != null) onDone.run();
                }
            }
        }, "zyro-join-preview");
        joinThread.setDaemon(true);
        joinThread.start();
    }

    static void stopPreviews() {
        if (trackPlayer != null) {
            try { trackPlayer.stop(); } catch (Exception e) {}
            try { trackPlayer.release(); }
            catch (Exception ignored) {}
            trackPlayer = null;
        }
        playingTrack = null;
        if (joinTrack != null) {
            AudioTrack track = joinTrack;
            joinTrack = null;
            try { track.pause(); } catch (Exception e) {}
            try { track.flush(); } catch (Exception e) {}
            try { track.release(); } catch (Exception e) {}
        }
        Ui.PlaybackGuard.unregister(PREVIEW_OWNER);
    }

    // ------------------------------------------------ merge

    private static View bottomBar(MainActivity a, State state,
            AudioMergeEngine.Plan plan) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        String reason = null;
        if (state.uris.size() < 2) {
            reason = state.uris.isEmpty()
                ? "Add at least 2 tracks"
                : "Add at least 1 more track";
        } else if (state.probes == null) {
            reason = "Reading tracks...";
        } else if (plan != null && plan.error != null) {
            reason = plan.error;
        }
        TextView summary = Ui.text(a, plan == null
                || plan.totalMs <= 0
            ? state.uris.size() + " tracks"
            : Logic.formatDuration(plan.totalMs)
                + (plan.estimateBytes > 0
                    ? " · About " + Logic.formatBytes(
                        plan.estimateBytes) : ""),
            13, a.palette.muted, false);
        summary.setSingleLine(true);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        TextView merge = Ui.text(a, "Merge audio", 15.5f,
            Color.WHITE, true);
        merge.setGravity(Gravity.CENTER);
        merge.setMinHeight(Ui.dp(a, 52));
        merge.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        merge.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(merge, a.palette, 999);
        merge.setContentDescription(reason == null
            ? "Merge audio" : reason);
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
            AudioMergeEngine.Plan plan) {
        stopPreviews();
        long totalBytes = 0;
        for (AudioMergeEngine.TrackProbe p : state.probes) {
            totalBytes += Math.max(0, p.sizeBytes);
        }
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
        AudioMergeEngine.Request req =
            new AudioMergeEngine.Request(state.uris,
                state.joinMode, joinMs(state), state.loudness,
                state.kbps, state.chosenRate,
                state.chosenChannels, null);
        Engine.JobSpec spec =
            new AudioMergeEngine(a).specFor(req, plan);
        Store.VideoInfo info = new Store.VideoInfo(
            state.uris.get(0),
            state.uris.size() + " tracks",
            totalBytes, Math.max(0, plan.totalMs),
            0, 0, state.kbps * 1000, 0, null,
            "audio/mp4a-latm", 0);
        String outputName = "MergedAudio_"
            + System.currentTimeMillis() + ".m4a";
        a.executeJob(spec, info, "Audio Merger", outputName,
            null, true, new MainActivity.JobCallback() {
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
