package com.zyro.compress;

import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 16 Compress Audio screen: current size/bitrate
 * per file, three preset cards Voice (mono) / Music /
 * Smallest with labelled estimate and saving, target-MB
 * mode exact-gated, old bitrate chips kept under More
 * control, HE-AAC honest label with compatibility note
 * inside the card, 10-second before/after listen check
 * from a real encoded sample at the same position,
 * batch many files with already-small files skipped
 * plainly, sticky Compress bar with visible blocked
 * reason. Already-low files get Share unchanged / Save
 * copy instead of a fake shrink. Retained list, mode,
 * preset, target and scroll on reopen.
 */
final class AudioCompressScreen {
    private AudioCompressScreen() {}

    static final class State {
        List<Uri> uris = new ArrayList<>();
        List<AudioConvertEngine.SourceProbe> probes;
        int mode; // 0 presets, 1 target size
        int preset = Logic.AUDIO_PRESET_MUSIC;
        boolean presetChosen;
        int customKbps = 96;
        boolean customMono;
        String targetText = "";
        boolean moreOpen;
        int scrollY;
        boolean probing;
        long seedMs;
        // A/B listen check
        String sampleKey;
        String samplePath;
        boolean sampleMaking;
        String sampleError;
        boolean abCompressed;
    }

    private static State retained;
    private static MediaPlayer abPlayer;
    private static String abPlayingKey;
    private static final Object AB_OWNER =
        "audioCompressAB";
    private static final Handler AB_HANDLER =
        new Handler(Looper.getMainLooper());
    private static Runnable abStopper;

    static void show(MainActivity a, List<Uri> initial) {
        show(a, initial, 0);
    }

    static void show(MainActivity a, List<Uri> initial,
            long seedMs) {
        State state;
        if (retained != null && initial != null
                && retained.uris.equals(initial)) {
            state = retained;
        } else {
            stopAb();
            state = new State();
            if (retained != null) {
                // Settings carry to a new selection; list,
                // probes, sample and scroll do not. The
                // target is revalidated against the new
                // source on screen, never silently applied.
                state.mode = retained.mode;
                state.preset = retained.preset;
                state.presetChosen = retained.presetChosen;
                state.customKbps = retained.customKbps;
                state.customMono = retained.customMono;
                state.targetText = retained.targetText;
                state.moreOpen = retained.moreOpen;
            }
            if (initial != null) {
                for (Uri u : initial) {
                    if (u != null
                            && !state.uris.contains(u)) {
                        state.uris.add(u);
                    }
                }
            }
            retained = state;
            PresetsScreen.applyDefault(a, "audioCompress",
                preset -> applyPreset(a, state, preset));
        }
        if (seedMs > 0) state.seedMs = seedMs;
        build(a, state);
    }

    private static void rebuild(MainActivity a,
            State state) {
        a.markRefresh();
        build(a, state);
    }

    /** One file's plan under the current choice. */
    static final class Plan {
        AudioConvertEngine.SourceProbe probe;
        int kbps;
        boolean mono;
        long estimate;
        String error; // skip/block reason, null = runs
    }

    private static long targetBytes(State state) {
        return Logic.exactSizeToBytes(state.targetText,
            false);
    }

    private static Plan planFor(State state,
            AudioConvertEngine.SourceProbe p) {
        Plan plan = new Plan();
        plan.probe = p;
        if (p == null || !p.readable()) {
            plan.error = p == null ? "Reading..."
                : p.error;
            return plan;
        }
        int preset;
        if (state.mode == 1) {
            preset = Logic.AUDIO_PRESET_TARGET;
            long target = targetBytes(state);
            plan.kbps = Logic.audioTargetKbps(target,
                p.durationMs);
            plan.mono = plan.kbps > 0 && plan.kbps < 64;
            plan.error = Logic.audioCompressPlanError(
                p.sizeBytes, p.durationMs, preset,
                plan.kbps, target);
        } else if (state.preset
                == Logic.AUDIO_PRESET_CUSTOM) {
            preset = Logic.AUDIO_PRESET_CUSTOM;
            plan.kbps = state.customKbps;
            plan.mono = state.customMono;
            plan.error = Logic.audioCompressPlanError(
                p.sizeBytes, p.durationMs, preset,
                plan.kbps, 0);
        } else {
            preset = state.preset;
            plan.kbps = Logic.audioPresetKbps(preset);
            plan.mono = Logic.audioPresetMono(preset);
            plan.error = Logic.audioCompressPlanError(
                p.sizeBytes, p.durationMs, preset,
                plan.kbps, 0);
        }
        plan.estimate = Logic.audioEstimateBytes(plan.kbps,
            p.durationMs, 1f);
        return plan;
    }

    private static List<Plan> plans(State state) {
        List<Plan> out = new ArrayList<>();
        if (state.probes == null) return out;
        for (AudioConvertEngine.SourceProbe p
                : state.probes) {
            out.add(planFor(state, p));
        }
        return out;
    }

    private static boolean allReadable(State state) {
        if (state.probes == null
                || state.probes.size() != state.uris.size()
                || state.uris.isEmpty()) {
            return false;
        }
        for (AudioConvertEngine.SourceProbe p
                : state.probes) {
            if (!p.readable()) return false;
        }
        return true;
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("mode", String.valueOf(state.mode));
        v.put("preset", String.valueOf(state.preset));
        v.put("customKbps", String.valueOf(state.customKbps));
        v.put("customMono", String.valueOf(state.customMono));
        double targetMb = 0;
        try { targetMb = Double.parseDouble(state.targetText); } catch (Exception ignored) {}
        v.put("targetMb", String.valueOf(PresetStore.trim(targetMb)));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.mode = p.getInt("mode", state.mode);
        state.preset = p.getInt("preset", state.preset);
        state.presetChosen = true;
        state.customKbps = p.getInt("customKbps", state.customKbps);
        state.customMono = p.getBool("customMono", state.customMono);
        double mb = p.getDouble("targetMb", 0);
        state.targetText = mb > 0 ? PresetStore.trim(mb) : "";
        state.sampleKey = null;
    }


    private static void build(MainActivity a, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Compress Audio", () -> {
            stopAb();
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "audioCompress",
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
                List<AudioConvertEngine.SourceProbe> probes =
                    new ArrayList<>();
                for (Uri u : snapshot) {
                    probes.add(AudioConvertEngine
                        .probeSource(a, u));
                }
                a.main.post(() -> {
                    state.probing = false;
                    if (retained == state
                            && state.uris.equals(snapshot)) {
                        state.probes = probes;
                        if (!state.presetChosen) {
                            for (AudioConvertEngine
                                    .SourceProbe p : probes) {
                                if (p.readable()) {
                                    state.preset = Logic
                                        .audioCompressDefaultPreset(
                                            p.sizeBytes,
                                            p.durationMs,
                                            p.channels);
                                    break;
                                }
                            }
                        }
                        rebuild(a, state);
                    }
                });
            });
        }

        col.addView(sectionLabel(a, state.uris.size()
            + (state.uris.size() == 1 ? " file" : " files")));
        if (state.uris.isEmpty()) {
            col.addView(Ui.text(a,
                "No audio yet. Add an audio file to "
                    + "compress.", 13.5f, a.palette.muted,
                false));
            col.addView(Ui.spacer(a, 12));
        }
        List<Plan> plans = plans(state);
        for (int i = 0; i < state.uris.size(); i++) {
            col.addView(fileCard(a, state, i,
                i < plans.size() ? plans.get(i) : null));
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(addButton(a, state));
        col.addView(Ui.spacer(a, 20));

        modeSegment(a, col, state);
        if (state.mode == 1) {
            targetCard(a, col, state, plans);
        } else {
            presetCards(a, col, state);
            moreControl(a, col, state);
        }
        alreadySmallCard(a, col, state, plans);
        abCard(a, col, state, plans);
        planLine(a, col, state, plans);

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
                () -> rebuild(a, state)));
        }
        String reason = blockedReason(a, state, plans);
        if (reason != null && !state.uris.isEmpty()
                && state.probes != null) {
            TextView why = Ui.text(a, reason, 12.5f,
                Ui.accentText(a.palette), true);
            why.setPadding(Ui.dp(a, 16), Ui.dp(a, 6),
                Ui.dp(a, 16), Ui.dp(a, 2));
            page.addView(why);
        }
        page.addView(bottomBar(a, state, plans, reason));
        a.enterSubScreen("CompressAudio",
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
        add.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        add.setBackground(Ui.cardSurface(a, a.palette, 999));
        Ui.ripple(add, a.palette, 999);
        add.setContentDescription("Add audio");
        add.setOnClickListener(v -> {
            a.hapticTick(v);
            Screens.openPicker(a, "Compress Audio", true,
                true, picked -> {
                    int added = 0;
                    for (Uri u : picked) {
                        if (state.uris.size()
                                >= Logic.CONVERT_MAX_FILES) {
                            a.toast("Keep "
                                + Logic.CONVERT_MAX_FILES
                                + " files or fewer.");
                            break;
                        }
                        if (!state.uris.contains(u)) {
                            state.uris.add(u);
                            added++;
                        }
                    }
                    if (added < picked.size()) {
                        a.toast((picked.size() - added)
                            + " file(s) already in the list.");
                    }
                    state.probes = null;
                    clearSample(state);
                    rebuild(a, state);
                });
        });
        return add;
    }

    private static View fileCard(MainActivity a, State state,
            int index, Plan plan) {
        Uri uri = state.uris.get(index);
        AudioConvertEngine.SourceProbe probe =
            state.probes != null
                    && index < state.probes.size()
                ? state.probes.get(index) : null;
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.cardSurface(a, a.palette, 18));
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
            Ui.dp(a, 4), Ui.dp(a, 10));
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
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
        int metaColor = a.palette.muted;
        if (probe == null) {
            meta = "Reading...";
        } else if (!probe.readable()) {
            meta = probe.error;
            metaColor = Ui.ERROR;
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append(Logic.formatBytes(probe.sizeBytes));
            if (probe.sourceKbps() > 0) {
                sb.append(" · about ")
                    .append(probe.sourceKbps())
                    .append(" kbps");
            }
            sb.append(" · ")
                .append(Logic.formatDuration(
                    probe.durationMs));
            sb.append(" · ").append(probe.channels == 1
                ? "Mono" : probe.channels == 2 ? "Stereo"
                : probe.channels + " channels");
            if (probe.sampleRate > 0) {
                sb.append(" · ").append(String.format(
                    java.util.Locale.US, "%.1f kHz",
                    probe.sampleRate / 1000.0));
            }
            sb.append(" · ")
                .append(Logic.audioCodecLabel(probe.mime));
            meta = sb.toString();
        }
        texts.addView(Ui.text(a, meta, 12, metaColor,
            false));
        if (probe != null && probe.readable()
                && plan != null) {
            if (plan.error == null) {
                String saving = Logic
                    .audioCompressSavingText(
                        probe.sizeBytes, plan.estimate);
                texts.addView(Ui.text(a,
                    "About "
                        + Logic.formatBytes(plan.estimate)
                        + " estimated"
                        + (saving.isEmpty() ? ""
                            : " · " + saving),
                    12, Ui.accentText(a.palette), true));
            } else if (state.uris.size() > 1) {
                texts.addView(Ui.text(a,
                    "Skipped — " + plan.error, 12,
                    a.palette.muted, false));
            }
        }
        row.addView(texts);
        FrameLayout remove = new FrameLayout(a);
        remove.setLayoutParams(new LinearLayout.LayoutParams(
            Ui.dp(a, Ui.TOUCH_MIN), Ui.dp(a, Ui.TOUCH_MIN)));
        remove.setContentDescription(
            "Remove file " + (index + 1));
        Ui.IconView x = Ui.icon(a, "x", 20, a.palette.muted);
        remove.addView(x, new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
        Ui.ripple(remove, a.palette, 999);
        remove.setOnClickListener(v -> {
            a.hapticTick(v);
            stopAb();
            state.uris.remove(index);
            state.probes = null;
            clearSample(state);
            rebuild(a, state);
        });
        row.addView(remove);
        card.addView(row);
        return card;
    }

    private static void modeSegment(MainActivity a,
            LinearLayout col, State state) {
        LinearLayout row = Ui.row(a);
        String[] labels = {"Presets",
            state.uris.size() > 1
                ? "Target size (each file)"
                : "Target size"};
        for (int i = 0; i < 2; i++) {
            final int mode = i;
            boolean selected = state.mode == mode;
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
                if (state.mode == mode) return;
                a.hapticTick(v);
                state.mode = mode;
                clearSample(state);
                rebuild(a, state);
            });
            row.addView(seg);
            if (i == 0) row.addView(Ui.hSpacer(a, 8));
        }
        col.addView(row);
        col.addView(Ui.spacer(a, 14));
    }

    private static void presetCards(MainActivity a,
            LinearLayout col, State state) {
        boolean heSupported = Engine.hasHeAacEncoder();
        int[] order = {Logic.AUDIO_PRESET_VOICE,
            Logic.AUDIO_PRESET_MUSIC,
            Logic.AUDIO_PRESET_SMALLEST};
        for (int preset : order) {
            int kbps = Logic.audioPresetKbps(preset);
            boolean mono = Logic.audioPresetMono(preset);
            int profile = Logic.audioCompressProfile(
                preset, kbps, heSupported);
            // Aggregate over files this preset can shrink.
            long estTotal = 0;
            long srcTotal = 0;
            int runnable = 0;
            String firstError = null;
            if (state.probes != null) {
                for (AudioConvertEngine.SourceProbe p
                        : state.probes) {
                    if (!p.readable()) continue;
                    String err = Logic
                        .audioCompressPlanError(p.sizeBytes,
                            p.durationMs, preset, kbps, 0);
                    if (err == null) {
                        runnable++;
                        estTotal += Logic.audioEstimateBytes(
                            kbps, p.durationMs, 1f);
                        srcTotal += p.sizeBytes;
                    } else if (firstError == null) {
                        firstError = err;
                    }
                }
            }
            boolean available = state.probes == null
                || runnable > 0;
            boolean selected = state.preset == preset;
            LinearLayout card = Ui.card(a, a.palette);
            card.setMinimumHeight(Ui.dp(a, 92));
            if (selected && available) {
                card.setBackground(Ui.gradient(a, 22));
            }
            int titleColor = selected && available
                ? Color.WHITE : a.palette.text;
            int subColor = selected && available
                ? Color.WHITE : a.palette.muted;
            card.addView(Ui.text(a,
                Logic.audioPresetName(preset)
                    + (selected ? "  ·  Selected" : ""),
                16, titleColor, true));
            card.addView(Ui.spacer(a, 4));
            String channels = mono ? "Mono"
                : state.probes != null
                        && state.probes.size() == 1
                        && state.probes.get(0).readable()
                        && state.probes.get(0).channels == 1
                    ? "Keeps mono" : "Stereo";
            card.addView(Ui.text(a,
                channels + " · " + kbps + " kbps · "
                    + Logic.audioProfileName(profile)
                    + " · " + Logic.audioPresetSub(preset),
                12.5f, subColor, false));
            card.addView(Ui.spacer(a, 4));
            String estimateLine;
            if (state.probes == null) {
                estimateLine = state.uris.isEmpty()
                    ? "Add a file to see sizes"
                    : "Size after reading files";
            } else if (!available) {
                estimateLine = firstError == null
                    ? "Cannot shrink these files"
                    : firstError;
            } else {
                String saving = Logic
                    .audioCompressSavingText(srcTotal,
                        estTotal);
                estimateLine = "About "
                    + Logic.formatBytes(estTotal)
                    + (state.uris.size() > 1
                        ? " total" : "")
                    + " estimated"
                    + (saving.isEmpty() ? ""
                        : " · " + saving)
                    + (state.uris.size() > runnable
                        ? " · " + (state.uris.size()
                            - runnable)
                            + " skipped (already small)"
                        : "");
            }
            card.addView(Ui.text(a, estimateLine, 12.5f,
                subColor, false));
            if (preset == Logic.AUDIO_PRESET_SMALLEST) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    profile == Logic.AAC_PROFILE_HE
                        ? Logic.AUDIO_HE_COMPAT_NOTE
                        : Logic.AUDIO_HE_UNSUPPORTED_NOTE,
                    12, subColor, false));
            }
            card.setContentDescription(
                Logic.audioPresetName(preset) + ", "
                + channels + ", " + kbps + " kbps, "
                + Logic.audioProfileName(profile)
                + (selected ? ", selected" : "")
                + (available ? "" : ", not available. "
                    + estimateLine));
            card.setClickable(true);
            final int chosen = preset;
            final String unavailable = estimateLine;
            card.setOnClickListener(v -> {
                if (!available) {
                    a.toast(unavailable);
                    return;
                }
                a.hapticTick(v);
                state.preset = chosen;
                state.presetChosen = true;
                clearSample(state);
                rebuild(a, state);
            });
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
    }

    private static void moreControl(MainActivity a,
            LinearLayout col, State state) {
        TextView toggle = Ui.text(a,
            (state.moreOpen ? "More control  ▴"
                : "More control  ▾")
                + (state.preset
                        == Logic.AUDIO_PRESET_CUSTOM
                    ? "  ·  Custom " + state.customKbps
                        + " kbps"
                        + (state.customMono
                            ? " mono" : " stereo")
                    : ""),
            14.5f, a.palette.text, true);
        toggle.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setContentDescription("More control, "
            + (state.moreOpen ? "open" : "closed"));
        Ui.ripple(toggle, a.palette, 14);
        toggle.setOnClickListener(v -> {
            a.hapticTick(v);
            state.moreOpen = !state.moreOpen;
            rebuild(a, state);
        });
        col.addView(toggle);
        if (!state.moreOpen) {
            col.addView(Ui.spacer(a, 4));
            return;
        }
        int capKbps = Engine.maxAacBitrate() / 1000;
        LinearLayout row = Ui.row(a);
        for (int kb : Logic.audioCompressChipsKbps(
                capKbps)) {
            row.addView(Ui.chip(a, a.palette, kb + "k",
                state.preset == Logic.AUDIO_PRESET_CUSTOM
                    && state.customKbps == kb,
                v -> {
                    state.preset =
                        Logic.AUDIO_PRESET_CUSTOM;
                    state.presetChosen = true;
                    state.customKbps = kb;
                    clearSample(state);
                    rebuild(a, state);
                }));
        }
        col.addView(Screens.flowOf(a, row));
        LinearLayout chanRow = Ui.row(a);
        chanRow.addView(Ui.chip(a, a.palette, "Stereo",
            state.preset == Logic.AUDIO_PRESET_CUSTOM
                && !state.customMono,
            v -> {
                if (state.preset
                        != Logic.AUDIO_PRESET_CUSTOM) {
                    state.customKbps = Logic
                        .audioPresetKbps(state.preset);
                }
                state.preset = Logic.AUDIO_PRESET_CUSTOM;
                state.presetChosen = true;
                state.customMono = false;
                clearSample(state);
                rebuild(a, state);
            }));
        chanRow.addView(Ui.chip(a, a.palette, "Mono",
            state.preset == Logic.AUDIO_PRESET_CUSTOM
                && state.customMono,
            v -> {
                if (state.preset
                        != Logic.AUDIO_PRESET_CUSTOM) {
                    state.customKbps = Logic
                        .audioPresetKbps(state.preset);
                }
                state.preset = Logic.AUDIO_PRESET_CUSTOM;
                state.presetChosen = true;
                state.customMono = true;
                clearSample(state);
                rebuild(a, state);
            }));
        col.addView(Screens.flowOf(a, chanRow));
        col.addView(Ui.text(a,
            "Custom bitrate from the old Compress Audio "
                + "screen. Lower means smaller and softer. "
                + "Output is never bigger than the "
                + "original.", 12, a.palette.muted, false));
        col.addView(Ui.spacer(a, 12));
    }

    private static void targetCard(MainActivity a,
            LinearLayout col, State state,
            List<Plan> plans) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            state.uris.size() > 1
                ? "Target size for each file"
                : "Target size"));
        LinearLayout inputRow = Ui.row(a);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText input = Screens.smallInput(a,
            state.targetText, "e.g. 2.5");
        input.setInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setTextSize(20);
        input.setMinimumHeight(Ui.dp(a, 56));
        input.setContentDescription("Target size in MB");
        input.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int st, int c,
                    int after) {}
            @Override public void onTextChanged(
                    CharSequence s, int st, int b,
                    int c) {
                state.targetText = s.toString();
                clearSample(state);
            }
            @Override public void afterTextChanged(
                    Editable s) {
                // Rebuild after typing settles via the
                // quick chips / focus loss is jarring;
                // rebuild now but keep cursor at end.
                a.main.postDelayed(() -> {
                    if (retained == state
                            && state.targetText.equals(
                                s.toString())) {
                        rebuild(a, state);
                    }
                }, 600);
            }
        });
        inputRow.addView(input);
        TextView unit = Ui.text(a, "MB", 16,
            a.palette.text, true);
        unit.setPadding(Ui.dp(a, 10), 0, 0, 0);
        inputRow.addView(unit);
        card.addView(inputRow);
        card.addView(Ui.spacer(a, 10));
        LinearLayout chips = Ui.row(a);
        for (int mb : new int[]{1, 2, 5, 10}) {
            chips.addView(Ui.chip(a, a.palette, mb + " MB",
                targetBytes(state)
                    == mb * Logic.DECIMAL_MB,
                v -> {
                    state.targetText =
                        String.valueOf(mb);
                    clearSample(state);
                    rebuild(a, state);
                }));
        }
        card.addView(Screens.flowOf(a, chips));
        long target = targetBytes(state);
        if (target > 0) {
            card.addView(Ui.text(a,
                "Target " + Logic.exactTargetLabel(target)
                    + ". Never above your target, measured "
                    + "after encoding.",
                12.5f, a.palette.muted, false));
            card.addView(Ui.spacer(a, 6));
        }
        // Live plan / states from the first readable file.
        Plan first = null;
        for (Plan p : plans) {
            if (p.probe != null && p.probe.readable()) {
                first = p;
                break;
            }
        }
        if (first != null && target > 0) {
            if (first.error == null) {
                int profile = Logic.audioCompressProfile(
                    Logic.AUDIO_PRESET_TARGET, first.kbps,
                    Engine.hasHeAacEncoder());
                String saving = Logic
                    .audioCompressSavingText(
                        first.probe.sizeBytes,
                        first.estimate);
                card.addView(Ui.text(a,
                    "About " + first.kbps + " kbps · "
                        + (first.mono ? "Mono" : "Stereo")
                        + " · "
                        + Logic.audioProfileName(profile)
                        + " · About "
                        + Logic.formatBytes(first.estimate)
                        + " estimated"
                        + (saving.isEmpty() ? ""
                            : " · " + saving) + ".",
                    12.5f, a.palette.muted, false));
                if (profile == Logic.AAC_PROFILE_HE) {
                    card.addView(Ui.spacer(a, 4));
                    card.addView(Ui.text(a,
                        Logic.AUDIO_HE_COMPAT_NOTE, 12,
                        a.palette.muted, false));
                }
            } else {
                card.addView(Ui.text(a, first.error, 12.5f,
                    Ui.accentText(a.palette), true));
                long smallest = Logic.audioSmallestBytes(
                    first.probe.durationMs);
                if (first.probe.sizeBytes > target
                        && target < smallest) {
                    card.addView(Ui.spacer(a, 8));
                    TextView use = Ui.tonalButton(a,
                        a.palette,
                        "Use smallest possible ("
                            + Logic.formatBytes(smallest)
                            + ")",
                        v -> {
                            state.targetText = Logic
                                .exactInputText(smallest,
                                    false);
                            clearSample(state);
                            rebuild(a, state);
                        });
                    use.setLayoutParams(
                        new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                .MATCH_PARENT,
                            Ui.dp(a, Ui.TOUCH_MIN)));
                    card.addView(use);
                }
            }
        } else if (!state.targetText.trim().isEmpty()
                && target <= 0) {
            card.addView(Ui.text(a,
                "Type a size like 2.5 MB.", 12.5f,
                Ui.accentText(a.palette), true));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    /** Single already-small file: Share unchanged /
     *  Save copy instead of a fake shrink. */
    private static void alreadySmallCard(MainActivity a,
            LinearLayout col, State state,
            List<Plan> plans) {
        if (state.uris.size() != 1 || plans.size() != 1) {
            return;
        }
        Plan plan = plans.get(0);
        if (plan.probe == null || !plan.probe.readable()
                || plan.error == null) {
            return;
        }
        // Only when no honest shrink exists at all, or
        // the target is already met.
        boolean targetMet = state.mode == 1
            && targetBytes(state) > 0
            && plan.probe.sizeBytes <= targetBytes(state);
        boolean nothingShrinks = state.mode == 0
            && Logic.audioCompressPlanError(
                plan.probe.sizeBytes, plan.probe.durationMs,
                Logic.AUDIO_PRESET_SMALLEST,
                Logic.audioPresetKbps(
                    Logic.AUDIO_PRESET_SMALLEST), 0) != null;
        if (!targetMet && !nothingShrinks) return;
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a,
            targetMet ? "Already inside your target"
                : "Already small", 15, a.palette.text,
            true));
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            targetMet
                ? "This file is already "
                    + Logic.formatBytes(plan.probe.sizeBytes)
                    + ", under your "
                    + Logic.formatBytes(targetBytes(state))
                    + " target."
                : "About "
                    + (plan.probe.sourceKbps() > 0
                        ? plan.probe.sourceKbps()
                            + " kbps. " : "")
                    + "Compressing cannot honestly make "
                    + "this smaller without much softer "
                    + "sound.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        TextView share = Ui.tonalButton(a, a.palette,
            "Share unchanged", v -> shareUnchanged(a,
                plan.probe.uri));
        share.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(share);
        row.addView(Ui.hSpacer(a, 10));
        TextView copy = Ui.tonalButton(a, a.palette,
            "Save copy", v -> saveCopy(a, state, plan));
        copy.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(copy);
        card.addView(row);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void shareUnchanged(MainActivity a,
            Uri uri) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(
                Intent.createChooser(intent, "Share"));
        } catch (Exception e) {
            a.toast("No app found to share with.");
        }
    }

    private static void saveCopy(MainActivity a,
            State state, Plan plan) {
        if (a.jobRunning) {
            a.toast("A job is already running.");
            return;
        }
        a.jobRunning = true;
        a.jobTitle = plan.probe.name;
        a.jobStatus = "Saving copy";
        a.jobProgress = 0;
        a.notifyJobUi();
        rebuild(a, state);
        a.executor.execute(() -> {
            try {
                long free = new StatFs(
                    a.getCacheDir().getAbsolutePath())
                    .getAvailableBytes();
                if (!Logic.hasFreeSpace(free,
                        plan.probe.sizeBytes)) {
                    throw new Exception(
                        "Not enough free space.");
                }
            } catch (Exception e) {
                if ("Not enough free space.".equals(
                        e.getMessage())) {
                    a.jobRunning = false;
                    a.jobError = e.getMessage()
                        + " Free up space before saving "
                        + "the copy.";
                    a.main.post(() -> rebuild(a, state));
                    return;
                }
            }
            SaveVerify.Saved saved =
                SaveVerify.copyOriginalVerified(a,
                    plan.probe.uri, plan.probe.name,
                    a.prefs.saveFolder(), true);
            a.jobRunning = false;
            if (!saved.verified || saved.uri == null) {
                a.jobError = "Could not save the copy.";
                a.main.post(() -> rebuild(a, state));
                return;
            }
            Store.HistoryEntry entry =
                new Store.HistoryEntry();
            entry.id = System.currentTimeMillis();
            entry.timeMs = System.currentTimeMillis();
            entry.title = plan.probe.name;
            entry.tool = "Compress Audio";
            entry.inputBytes = plan.probe.sizeBytes;
            entry.outputBytes = saved.bytes;
            entry.outputUri = saved.uri.toString();
            entry.pass = state.mode == 1
                ? Logic.isPass(saved.bytes,
                    targetBytes(state)) : null;
            entry.note = "Already small, saved unchanged, "
                + "measured.";
            HistoryStore.add(a, entry);
            MainActivity.ResultData data =
                new MainActivity.ResultData();
            data.title = plan.probe.name;
            data.tool = "Compress Audio";
            data.inputBytes = plan.probe.sizeBytes;
            data.outputBytes = saved.bytes;
            data.outputUri = saved.uri;
            data.inputUri = plan.probe.uri;
            data.audio = true;
            data.pass = entry.pass;
            data.note = entry.note;
            a.main.post(() -> Screens.result(a, data));
        });
    }

    // ------------------------------------------------ A/B

    private static void clearSample(State state) {
        stopAb();
        state.sampleKey = null;
        state.sampleError = null;
        state.abCompressed = false;
        if (state.samplePath != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(state.samplePath).delete();
            state.samplePath = null;
        }
    }

    private static String sampleKey(State state, Plan plan,
            long startMs, long lengthMs) {
        return plan.probe.uri + "|" + state.mode + "|"
            + state.preset + "|" + plan.kbps + "|"
            + plan.mono + "|" + startMs + "|" + lengthMs;
    }

    private static void abCard(MainActivity a,
            LinearLayout col, State state,
            List<Plan> plans) {
        Plan plan = null;
        for (Plan p : plans) {
            if (p.probe != null && p.probe.readable()
                    && p.error == null) {
                plan = p;
                break;
            }
        }
        if (plan == null) return;
        long[] window = Logic.audioCompressSampleWindow(
            plan.probe.durationMs, state.seedMs);
        String key = sampleKey(state, plan, window[0],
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
            plan.probe.name + " · "
                + Logic.formatDuration(window[0]) + "–"
                + Logic.formatDuration(window[1])
                + (state.uris.size() > 1
                    ? ". Listen check uses the first "
                        + "file that can shrink."
                    : "."),
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        String[] labels = {"Original", "Compressed"};
        for (int i = 0; i < 2; i++) {
            final boolean compressed = i == 1;
            boolean selected =
                state.abCompressed == compressed;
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
            final Plan chosenPlan = plan;
            seg.setOnClickListener(v -> {
                a.hapticTick(v);
                switchAb(a, state, chosenPlan, window,
                    key, compressed);
            });
            row.addView(seg);
            if (i == 0) row.addView(Ui.hSpacer(a, 8));
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        boolean playing = abPlayer != null
            && abPlayingKey != null;
        final Plan playPlan = plan;
        TextView play = Ui.primaryButton(a,
            playing ? "Pause" : state.abCompressed
                ? "Play compressed" : "Play original",
            v -> {
                a.hapticTick(v);
                if (abPlayer != null) {
                    stopAb();
                    rebuild(a, state);
                } else {
                    playAb(a, state, playPlan, window, key,
                        state.abCompressed, 0);
                }
            });
        play.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 52)));
        card.addView(play);
        String status;
        if (state.sampleMaking) {
            status = "Preparing compressed sample... "
                + "Original can still play.";
        } else if (state.sampleError != null) {
            status = state.sampleError;
        } else if (state.samplePath != null
                && key.equals(state.sampleKey)) {
            status = "Compressed sample ready, encoded at "
                + plan.kbps + " kbps"
                + (plan.mono ? " mono" : "") + ".";
        } else {
            status = "Compressed plays a real encoded "
                + "sample at the chosen setting, same "
                + "moment as Original.";
        }
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, status, 12,
            a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void switchAb(MainActivity a,
            State state, Plan plan, long[] window,
            String key, boolean compressed) {
        long offset = 0;
        boolean wasPlaying = abPlayer != null;
        if (wasPlaying) {
            try {
                offset = Math.max(0,
                    abPlayer.getCurrentPosition()
                        - (state.abCompressed
                            ? 0 : window[0]));
            } catch (Exception ignored) {}
        }
        stopAb();
        state.abCompressed = compressed;
        if (wasPlaying) {
            playAb(a, state, plan, window, key,
                compressed, offset);
        } else {
            rebuild(a, state);
        }
    }

    private static void playAb(MainActivity a, State state,
            Plan plan, long[] window, String key,
            boolean compressed, long offsetMs) {
        // Critic: clamp inside the 10s window so the
        // auto-stop is always armed; never play past it.
        offsetMs = Math.max(0, Math.min(offsetMs,
            Math.max(0, window[2] - 250)));
        final long playOffset = offsetMs;
        if (!compressed) {
            startAbPlayer(a, state, plan.probe.uri,
                window[0] + offsetMs, window[2] - offsetMs,
                key + "|orig");
            rebuild(a, state);
            return;
        }
        if (state.samplePath != null
                && key.equals(state.sampleKey)) {
            startAbPlayer(a, state,
                Uri.fromFile(new File(state.samplePath)),
                offsetMs, window[2] - offsetMs,
                key + "|comp");
            rebuild(a, state);
            return;
        }
        if (state.sampleMaking) {
            a.toast("Preparing compressed sample...");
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
        rebuild(a, state);
        a.thumbExecutor.execute(() -> {
            File tmp = new File(a.getCacheDir(),
                "compress_sample_"
                    + System.currentTimeMillis() + ".m4a");
            String error = null;
            try {
                Store.VideoInfo info = new Store.VideoInfo(
                    plan.probe.uri, plan.probe.name,
                    plan.probe.sizeBytes,
                    plan.probe.durationMs, 0, 0,
                    plan.probe.bitrate, 0, null,
                    plan.probe.mime, 0);
                AudioCompressEngine engine =
                    new AudioCompressEngine(a);
                AudioCompressEngine.Request req =
                    new AudioCompressEngine.Request(info,
                        state.mode == 1
                            ? Logic.AUDIO_PRESET_TARGET
                            : state.preset,
                        plan.kbps, plan.mono,
                        state.mode == 1
                            ? targetBytes(state) : 0,
                        tmp);
                Engine.JobSpec spec = engine.specFor(req);
                spec.audioCompress = false;
                spec.trimStartMs = window[0];
                spec.trimEndMs = window[1];
                spec.neverBigger = false;
                spec.exactLimit = false;
                new Engine(a).run(spec, tmp, null);
                if (tmp.length() <= 0) {
                    throw new Exception(
                        "Sample output was empty.");
                }
            } catch (Exception e) {
                error = "Compressed sample could not be "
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
                    rebuild(a, state);
                    return;
                }
                state.samplePath = tmp.getAbsolutePath();
                if (state.abCompressed) {
                    startAbPlayer(a, state,
                        Uri.fromFile(tmp), playOffset,
                        window[2] - playOffset, key + "|comp");
                }
                rebuild(a, state);
            });
        });
    }

    private static void startAbPlayer(MainActivity a,
            State state, Uri uri, long startMs,
            long playMs, String playKey) {
        stopAb();
        try {
            Ui.PlaybackGuard.register(AB_OWNER,
                AudioCompressScreen::stopAb);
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
                if (retained == state) rebuild(a, state);
            });
            abPlayer.setOnErrorListener((mp, what, extra) -> {
                stopAb();
                a.toast("Could not play that audio.");
                if (retained == state) rebuild(a, state);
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
                            rebuild(a, state);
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

    // ------------------------------------------------ plan

    private static void planLine(MainActivity a,
            LinearLayout col, State state,
            List<Plan> plans) {
        if (state.probes == null || state.uris.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Saves as M4A in Music/ZyroCompress. "
            + "Original file will not be changed. "
            + "Title, artist, album and cover art are "
            + "kept where present.");
        boolean stereoToMono = false;
        boolean lossless = false;
        boolean voice = false;
        for (Plan p : plans) {
            if (p.probe == null || !p.probe.readable()) {
                continue;
            }
            if (p.mono && p.probe.channels > 1) {
                stereoToMono = true;
            }
            if (Logic.convertLosslessSource(p.probe.mime)) {
                lossless = true;
            }
            if (Logic.convertVoiceNote(p.probe.sampleRate)) {
                voice = true;
            }
        }
        if (stereoToMono) {
            sb.append(" Stereo becomes mono.");
        }
        if (lossless) {
            sb.append(" Lossless source becomes lossy "
                + "M4A.");
        }
        if (voice) {
            sb.append(" Voice-note sample rate is kept; "
                + "compressing cannot add detail that "
                + "was never recorded.");
        }
        col.addView(Ui.text(a, sb.toString(), 12.5f,
            a.palette.muted, false));
        col.addView(Ui.spacer(a, 12));
    }

    private static String blockedReason(MainActivity a,
            State state, List<Plan> plans) {
        if (state.uris.isEmpty()) return "Add audio first";
        if (state.probes == null) return "Reading files...";
        if (state.uris.size() > Logic.CONVERT_MAX_FILES) {
            return "Keep " + Logic.CONVERT_MAX_FILES
                + " files or fewer";
        }
        if (!allReadable(state)) {
            return "Remove the unreadable file first";
        }
        if (state.mode == 1 && targetBytes(state) <= 0) {
            return "Type a target size first";
        }
        int runnable = 0;
        String firstError = null;
        long totalEstimate = 0;
        for (Plan p : plans) {
            if (p.error == null) {
                runnable++;
                totalEstimate += p.estimate;
            } else if (firstError == null) {
                firstError = p.error;
            }
        }
        if (runnable == 0) {
            return firstError == null
                ? "Nothing can shrink honestly"
                : firstError;
        }
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            if (totalEstimate > 0
                    && !Logic.hasFreeSpace(free,
                        totalEstimate)) {
                return "Not enough free space. Free up "
                    + "about "
                    + Logic.formatBytes(totalEstimate * 3)
                    + " and try again.";
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static View bottomBar(MainActivity a,
            State state, List<Plan> plans, String reason) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        int runnable = 0;
        int skipped = 0;
        long estTotal = 0;
        long srcTotal = 0;
        for (Plan p : plans) {
            if (p.error == null) {
                runnable++;
                estTotal += p.estimate;
                srcTotal += p.probe.sizeBytes;
            } else if (p.probe != null
                    && p.probe.readable()) {
                skipped++;
            }
        }
        String choice = state.mode == 1
            ? "Target " + Logic.formatBytes(
                targetBytes(state))
            : Logic.audioPresetName(state.preset)
                + (state.preset
                        == Logic.AUDIO_PRESET_CUSTOM
                    ? " " + state.customKbps + " kbps"
                    : "");
        StringBuilder summary = new StringBuilder();
        summary.append(choice);
        if (state.uris.size() > 1) {
            summary.append(" · ").append(runnable)
                .append(runnable == 1 ? " file" : " files");
            if (skipped > 0) {
                summary.append(" · ").append(skipped)
                    .append(" skipped");
            }
        }
        if (estTotal > 0) {
            summary.append(" · About ")
                .append(Logic.formatBytes(estTotal));
            String saving = Logic.audioCompressSavingText(
                srcTotal, estTotal);
            if (!saving.isEmpty()) {
                summary.append(" · ").append(saving);
            }
        }
        TextView summaryView = Ui.text(a,
            summary.toString(), 13, a.palette.muted, false);
        summaryView.setMaxLines(2);
        summaryView.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summaryView.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summaryView);
        String label = a.jobRunning
            ? "Queue: Compress"
            : runnable > 1
                ? "Compress " + runnable + " files"
                : "Compress";
        TextView button = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Ui.dp(a, 52));
        button.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        button.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP
                : a.palette.muted, 999));
        Ui.ripple(button, a.palette, 999);
        button.setContentDescription(
            reason == null ? label : reason);
        button.setOnClickListener(v -> {
            if (reason != null) {
                a.toast(reason);
                return;
            }
            a.hapticTick(v);
            startCompress(a, state, plans);
        });
        bar.addView(button);
        return bar;
    }

    private static void startCompress(MainActivity a,
            State state, List<Plan> plans) {
        stopAb();
        List<Plan> runnable = new ArrayList<>();
        int skipped = 0;
        for (Plan p : plans) {
            if (p.error == null) runnable.add(p);
            else skipped++;
        }
        int total = runnable.size();
        if (total == 0) return;
        String[] names = new String[total];
        for (int i = 0; i < total; i++) {
            Plan p = runnable.get(i);
            names[i] = Logic.audioCompressOutputName(
                p.probe.name,
                state.mode == 1
                    ? Logic.AUDIO_PRESET_TARGET
                    : state.preset, p.kbps);
        }
        names = Logic.convertUniqueNames(names);
        final int[] settled = {0};
        final int[] saved = {0};
        final MainActivity.ResultData[] last = {null};
        final String[] firstError = {null};
        final int skippedCount = skipped;
        AudioCompressEngine engine =
            new AudioCompressEngine(a);
        for (int i = 0; i < total; i++) {
            Plan p = runnable.get(i);
            Store.VideoInfo info = new Store.VideoInfo(
                p.probe.uri, p.probe.name, p.probe.sizeBytes,
                p.probe.durationMs, 0, 0, p.probe.bitrate,
                0, null, p.probe.mime, 0);
            AudioCompressEngine.Request req =
                new AudioCompressEngine.Request(info,
                    state.mode == 1
                        ? Logic.AUDIO_PRESET_TARGET
                        : state.preset,
                    p.kbps, p.mono,
                    state.mode == 1
                        ? targetBytes(state) : 0, null);
            Engine.JobSpec spec = engine.specFor(req);
            a.executeJob(spec, info, "Compress Audio",
                names[i],
                state.mode == 1 ? targetBytes(state) : null,
                true, new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        settled[0]++;
                        saved[0]++;
                        last[0] = data;
                        if (settled[0] >= total) {
                            finishBatch(a, state, total,
                                saved[0], skippedCount,
                                last[0], firstError[0]);
                        } else {
                            rebuild(a, state);
                        }
                    }
                    @Override public void onError(
                            String msg) {
                        settled[0]++;
                        if (firstError[0] == null) {
                            firstError[0] = msg;
                        }
                        if (settled[0] >= total) {
                            if (last[0] != null) {
                                finishBatch(a, state, total,
                                    saved[0], skippedCount,
                                    last[0], firstError[0]);
                            } else {
                                rebuild(a, state);
                            }
                        } else {
                            rebuild(a, state);
                        }
                    }
                });
        }
        rebuild(a, state);
    }

    private static void finishBatch(MainActivity a,
            State state, int total, int saved, int skipped,
            MainActivity.ResultData last, String error) {
        if ((total > 1 || skipped > 0) && last != null) {
            last.note = saved + " of " + total
                + " files compressed and verified. "
                + (skipped > 0
                    ? skipped + " skipped (already small). "
                    : "")
                + (error != null
                    ? "One file failed: " + error + " " : "")
                + (last.note == null ? "" : last.note);
        }
        Screens.result(a, last);
    }
}
