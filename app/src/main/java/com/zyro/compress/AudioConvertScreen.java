package com.zyro.compress;

import android.graphics.Color;
import android.net.Uri;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 14 To M4A screen: file list (batch many files),
 * format cards M4A / MP3 / WAV / Opus with one
 * when-to-use line and batch estimate, Fast copy mode
 * for AAC into M4A, per-format quality chips, tags and
 * cover honesty, retained list/settings/scroll, sticky
 * Convert bar. A broken file is named on its row and
 * blocks the batch until removed; nothing is silently
 * skipped. Each file is its own queue job with its own
 * verified output and Output history entry.
 */
final class AudioConvertScreen {
    private AudioConvertScreen() {}

    static final class State {
        List<Uri> uris = new ArrayList<>();
        List<AudioConvertEngine.SourceProbe> probes;
        int format = Logic.EXTRACT_M4A;
        int kbps = 192;
        boolean copy = true;
        boolean kbpsChosen;
        String name;
        String title;
        String artist;
        int scrollY;
        boolean probing;
    }

    private static State retained;

    static void show(MainActivity a, List<Uri> initial) {
        State state;
        if (retained != null && initial != null
                && retained.uris.equals(initial)) {
            state = retained;
        } else {
            state = new State();
            if (retained != null) {
                // Settings carry to a new selection; list,
                // probes, fields and scroll do not.
                state.format = retained.format;
                state.kbps = retained.kbps;
                state.copy = retained.copy;
                state.kbpsChosen = retained.kbpsChosen;
            }
            if (initial != null) {
                for (Uri u : initial) {
                    if (u != null && !state.uris.contains(u)) {
                        state.uris.add(u);
                    }
                }
            }
            retained = state;
            PresetsScreen.applyDefault(a, "toM4a",
                preset -> applyPreset(a, state, preset));
        }
        build(a, state);
    }

    private static void rebuild(MainActivity a, State state) {
        build(a, state);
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

    private static int copyCount(State state) {
        int n = 0;
        if (state.probes == null) return 0;
        for (AudioConvertEngine.SourceProbe p
                : state.probes) {
            if (p.readable() && Logic.extractCopyPossible(
                    state.format, p.mime)) {
                n++;
            }
        }
        return n;
    }

    private static boolean fileCopies(State state,
            AudioConvertEngine.SourceProbe p) {
        return state.copy && Logic.extractCopyPossible(
            state.format, p.mime);
    }

    /** Batch estimate for one format at the chosen
     *  quality; 0 when unknown (copy, unknown rate). */
    private static long estimateFor(State state, int format,
            int kbps) {
        if (state.probes == null) return 0;
        long total = 0;
        for (AudioConvertEngine.SourceProbe p
                : state.probes) {
            if (!p.readable()) continue;
            long est = Logic.extractEstimateBytes(format,
                state.copy && Logic.extractCopyPossible(
                    format, p.mime),
                kbps, p.durationMs,
                Logic.convertOutputRate(format,
                    p.sampleRate),
                p.channels, p.sourceKbps());
            if (est <= 0) return 0;
            total += est;
        }
        return total;
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("format", String.valueOf(state.format));
        v.put("kbps", String.valueOf(state.kbps));
        v.put("copy", String.valueOf(state.copy));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.format = p.getInt("format", state.format);
        state.kbps = p.getInt("kbps", state.kbps);
        state.kbpsChosen = true;
        state.copy = p.getBool("copy", state.copy);
    }


    private static void build(MainActivity a, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("To M4A", () -> a.goBack()));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "toM4a",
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
                        // Default quality matched to the
                        // first readable source, once.
                        if (!state.kbpsChosen) {
                            for (AudioConvertEngine
                                    .SourceProbe p : probes) {
                                if (p.readable()) {
                                    state.kbps = Logic
                                        .convertDefaultKbps(
                                            state.format,
                                            p.sourceKbps(),
                                            p.sampleRate,
                                            Engine
                                                .maxAacBitrate()
                                                / 1000);
                                    if (state.kbps <= 0) {
                                        state.kbps = 192;
                                    }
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
                "No audio yet. Add audio files to convert.",
                13.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        for (int i = 0; i < state.uris.size(); i++) {
            col.addView(fileCard(a, state, i));
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(addButton(a, state));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionLabel(a, "Save as"));
        formatCards(a, col, state);
        modeAndQuality(a, col, state);
        tagsCard(a, col, state);
        planLine(a, col, state);

        page.addView(scroll);
        page.addView(bottomBar(a, state));
        a.enterSubScreen("ToM4A", () -> rebuild(a, state));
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
            Screens.openPicker(a, "To M4A", true, true,
                picked -> {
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
                    state.name = null;
                    state.title = null;
                    state.artist = null;
                    rebuild(a, state);
                });
        });
        return add;
    }

    private static View fileCard(MainActivity a, State state,
            int index) {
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
        if (probe == null) {
            meta = "Reading...";
        } else if (!probe.readable()) {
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
            if (probe.sourceKbps() > 0) {
                sb.append(" · ").append(probe.sourceKbps())
                    .append(" kbps");
            }
            sb.append(" · ")
                .append(Logic.formatDuration(
                    probe.durationMs));
            sb.append(" · ")
                .append(Logic.formatBytes(probe.sizeBytes));
            if (fileCopies(state, probe)) {
                sb.append(" · Fast copy");
            }
            meta = sb.toString();
        }
        texts.addView(Ui.text(a, meta, 12,
            probe != null && !probe.readable()
                ? 0xFFD92D20 : a.palette.muted, false));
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
            state.uris.remove(index);
            state.probes = null;
            state.name = null;
            state.title = null;
            state.artist = null;
            rebuild(a, state);
        });
        row.addView(remove);
        card.addView(row);
        return card;
    }

    private static void formatCards(MainActivity a,
            LinearLayout col, State state) {
        int aacCap = Engine.maxAacBitrate() / 1000;
        int[] order = {Logic.EXTRACT_M4A, Logic.EXTRACT_MP3,
            Logic.EXTRACT_WAV, Logic.EXTRACT_OPUS};
        for (int rowStart = 0; rowStart < 4; rowStart += 2) {
            LinearLayout row = Ui.row(a);
            for (int i = 0; i < 2; i++) {
                final int format = order[rowStart + i];
                boolean available =
                    Screens.extractFormatAvailable(format);
                boolean selected = state.format == format;
                long est = estimateFor(state, format,
                    Logic.convertSnapKbps(format, state.kbps,
                        aacCap));
                LinearLayout card = Ui.card(a, a.palette);
                card.setMinimumHeight(Ui.dp(a, 96));
                card.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                if (selected && available) {
                    card.setBackground(Ui.gradient(a, 22));
                }
                int titleColor = selected && available
                    ? Color.WHITE : a.palette.text;
                int subColor = selected && available
                    ? Color.WHITE : a.palette.muted;
                card.addView(Ui.text(a,
                    Logic.extractFormatName(format)
                        + "  ." + Logic.extractExtension(
                            format)
                        + (selected ? "  ·  Selected" : ""),
                    15, titleColor, true));
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, available
                    ? Logic.extractFormatSub(format)
                    : Screens.extractUnavailableReason(format),
                    12.5f, subColor, false));
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, !available
                    ? "Not available"
                    : state.probes == null
                        ? "Size after reading files"
                        : est > 0
                        ? "About " + Logic.formatBytes(est)
                            + " total · estimate"
                        : "Size known after copying",
                    12.5f, subColor, false));
                card.setContentDescription(
                    Logic.extractFormatName(format)
                    + (selected ? ", selected" : "")
                    + (available ? "" : ", not available"));
                card.setClickable(true);
                card.setOnClickListener(v -> {
                    if (!available) {
                        a.toast(Screens
                            .extractUnavailableReason(format)
                            + ". Choose another format.");
                        return;
                    }
                    a.hapticTick(v);
                    state.format = format;
                    int snapped = Logic.convertSnapKbps(
                        format, state.kbps, aacCap);
                    if (snapped > 0) state.kbps = snapped;
                    rebuild(a, state);
                });
                row.addView(card);
                if (i == 0) {
                    View gap = new View(a);
                    gap.setLayoutParams(
                        new LinearLayout.LayoutParams(
                            Ui.dp(a, 10), 1));
                    row.addView(gap);
                }
            }
            col.addView(row);
            col.addView(Ui.spacer(a, 10));
        }
    }

    private static void modeAndQuality(MainActivity a,
            LinearLayout col, State state) {
        int aacCap = Engine.maxAacBitrate() / 1000;
        int copies = copyCount(state);
        int total = state.probes == null
            ? 0 : state.probes.size();
        if (state.format == Logic.EXTRACT_M4A
                && copies > 0) {
            col.addView(sectionLabel(a, "Mode"));
            LinearLayout modeRow = Ui.row(a);
            modeRow.addView(Ui.chip(a, a.palette,
                "Fast copy (AAC)", state.copy, v -> {
                    state.copy = true;
                    rebuild(a, state);
                }));
            modeRow.addView(Ui.chip(a, a.palette,
                "Re-encode exact", !state.copy, v -> {
                    state.copy = false;
                    rebuild(a, state);
                }));
            col.addView(Screens.flowOf(a, modeRow));
            col.addView(Ui.text(a, state.copy
                ? copies == total
                    ? "Audio is copied without re-encoding, "
                        + "so quality is unchanged."
                    : copies + " of " + total
                        + " files copy without re-encoding; "
                        + "the rest re-encode at the quality "
                        + "below."
                : "Re-encodes every file at the chosen "
                    + "bitrate.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        boolean allCopy = state.copy && copies > 0
            && copies == total;
        if (state.format == Logic.EXTRACT_WAV) {
            col.addView(Ui.text(a,
                "WAV is uncompressed, so there is no "
                    + "bitrate to choose. Size comes from "
                    + "the sample rate and channels, and "
                    + "files are much bigger.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        } else if (!allCopy) {
            col.addView(sectionLabel(a, "Audio quality"));
            LinearLayout row = Ui.row(a);
            for (int kb : Logic.convertChipsKbps(
                    state.format, aacCap)) {
                row.addView(Ui.chip(a, a.palette, kb + "k",
                    state.kbps == kb, v -> {
                        state.kbps = kb;
                        state.kbpsChosen = true;
                        if (copyCount(state)
                                == (state.probes == null
                                    ? 0
                                    : state.probes.size())) {
                            state.copy = false;
                        }
                        rebuild(a, state);
                    }));
            }
            col.addView(Screens.flowOf(a, row));
            col.addView(Ui.text(a,
                "Default matches the source. Higher than "
                    + "the source cannot add quality, only "
                    + "size. Lower means smaller and softer.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
    }

    private static void tagsCard(MainActivity a,
            LinearLayout col, State state) {
        col.addView(sectionLabel(a, "Tags and cover"));
        if (state.uris.size() == 1 && state.probes != null
                && state.probes.size() == 1
                && state.probes.get(0).readable()) {
            AudioConvertEngine.SourceProbe p =
                state.probes.get(0);
            if (state.name == null) {
                state.name = Logic.extractCleanName(null,
                    p.name);
            }
            if (state.title == null) {
                state.title = !p.title.isEmpty()
                    ? p.title : state.name;
            }
            if (state.artist == null) {
                state.artist = p.artist;
            }
            col.addView(Ui.sectionLabel(a, a.palette,
                "File name"));
            EditText nameField = Screens.smallInput(a,
                state.name, "File name");
            nameField.setMinimumHeight(
                Ui.dp(a, Ui.TOUCH_MIN));
            nameField.addTextChangedListener(
                watcher(text -> state.name = text));
            col.addView(nameField);
            TextView savedAs = Ui.text(a, "", 12,
                a.palette.muted, false);
            Runnable updateSavedAs = () -> savedAs.setText(
                "Saved as " + Logic.extractCleanName(
                    state.name, p.name)
                    + "." + Logic.extractExtension(
                        state.format)
                    + " in Music/ZyroCompress. Original is "
                    + "never overwritten.");
            updateSavedAs.run();
            nameField.addTextChangedListener(
                watcher(text -> updateSavedAs.run()));
            col.addView(savedAs);
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.sectionLabel(a, a.palette,
                "Title"));
            EditText titleField = Screens.smallInput(a,
                state.title, "Title");
            titleField.setMinimumHeight(
                Ui.dp(a, Ui.TOUCH_MIN));
            titleField.addTextChangedListener(
                watcher(text -> state.title = text));
            col.addView(titleField);
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.sectionLabel(a, a.palette,
                "Artist"));
            EditText artistField = Screens.smallInput(a,
                state.artist, "Artist (optional)");
            artistField.setMinimumHeight(
                Ui.dp(a, Ui.TOUCH_MIN));
            artistField.addTextChangedListener(
                watcher(text -> state.artist = text));
            col.addView(artistField);
            col.addView(Ui.spacer(a, 8));
        } else if (state.uris.size() > 1) {
            col.addView(Ui.text(a,
                "Each file keeps its own name, title, "
                    + "artist, album and cover where the "
                    + "format allows.",
                12.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 8));
        }
        col.addView(Ui.text(a,
            Logic.convertTagsCoverNote(state.format),
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 12));
    }

    private interface TextSink {
        void accept(String text);
    }

    private static TextWatcher watcher(TextSink sink) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int st, int c, int after) {}
            @Override public void onTextChanged(
                    CharSequence s, int st, int b, int c) {
                sink.accept(s.toString());
            }
            @Override public void afterTextChanged(
                    Editable s) {}
        };
    }

    private static void planLine(MainActivity a,
            LinearLayout col, State state) {
        if (state.probes == null || state.uris.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        long est = estimateFor(state, state.format,
            state.kbps);
        sb.append(state.uris.size())
            .append(state.uris.size() == 1
                ? " file" : " files")
            .append(" to ")
            .append(Logic.extractFormatName(state.format));
        if (est > 0) {
            sb.append(" · about ")
                .append(Logic.formatBytes(est))
                .append(" total (estimate)");
        }
        sb.append(". Free space is checked before "
            + "starting.");
        int already = 0;
        int lossless = 0;
        int voice = 0;
        int coverDropped = 0;
        for (AudioConvertEngine.SourceProbe p
                : state.probes) {
            if (!p.readable()) continue;
            if (Logic.convertAlreadyFormat(state.format,
                    p.mime)) {
                already++;
            }
            if (Logic.convertLosslessSource(p.mime)
                    && state.format != Logic.EXTRACT_WAV) {
                lossless++;
            }
            if (Logic.convertVoiceNote(p.sampleRate)) {
                voice++;
            }
            if (p.hasCover
                    && !Logic.convertCoverKept(state.format)) {
                coverDropped++;
            }
        }
        if (already > 0 && !state.copy) {
            sb.append(" ").append(already)
                .append(already == 1 ? " file is" : " files are")
                .append(" already ")
                .append(Logic.extractFormatName(state.format))
                .append("; re-encoding cannot improve it.");
        }
        if (lossless > 0) {
            sb.append(" Lossless source becomes lossy ")
                .append(Logic.extractFormatName(state.format))
                .append(".");
        }
        if (voice > 0) {
            sb.append(" ").append(state.format
                    == Logic.EXTRACT_OPUS
                ? "Voice notes save at 48 kHz for Opus; "
                    + "detail stays voice-note level."
                : "Voice-note sample rate is kept; "
                    + "converting cannot add detail that "
                    + "was never recorded.");
        }
        if (coverDropped > 0) {
            sb.append(" Cover art cannot be kept in WAV.");
        }
        col.addView(Ui.text(a, sb.toString(), 12.5f,
            a.palette.muted, false));
        col.addView(Ui.spacer(a, 12));
    }

    private static View bottomBar(MainActivity a,
            State state) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        String reason = null;
        if (state.uris.isEmpty()) {
            reason = "Add audio first";
        } else if (state.probes == null) {
            reason = "Reading files...";
        } else if (state.uris.size()
                > Logic.CONVERT_MAX_FILES) {
            reason = "Keep " + Logic.CONVERT_MAX_FILES
                + " files or fewer";
        } else if (!allReadable(state)) {
            reason = "Remove the unreadable file first";
        } else if (!Screens.extractFormatAvailable(
                state.format)) {
            reason = Screens.extractUnavailableReason(
                state.format);
        }
        long est = estimateFor(state, state.format,
            state.kbps);
        TextView summary = Ui.text(a,
            state.uris.size()
                + (state.uris.size() == 1 ? " file" : " files")
                + " · " + Logic.extractFormatName(state.format)
                + (est > 0
                    ? " · About " + Logic.formatBytes(est)
                    : ""),
            13, a.palette.muted, false);
        summary.setSingleLine(true);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        String label = state.uris.size() <= 1
            ? "Convert to "
                + Logic.extractFormatName(state.format)
            : "Convert " + state.uris.size() + " files to "
                + Logic.extractFormatName(state.format);
        TextView convert = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        convert.setGravity(Gravity.CENTER);
        convert.setMinHeight(Ui.dp(a, 52));
        convert.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        convert.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(convert, a.palette, 999);
        convert.setContentDescription(
            reason == null ? label : reason);
        final String blockReason = reason;
        convert.setOnClickListener(v -> {
            if (blockReason != null) {
                a.toast(blockReason);
                return;
            }
            a.hapticTick(v);
            startConvert(a, state);
        });
        bar.addView(convert);
        return bar;
    }

    private static void startConvert(MainActivity a,
            State state) {
        long totalEstimate = estimateFor(state, state.format,
            state.kbps);
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            if (totalEstimate > 0
                    && !Logic.hasFreeSpace(free,
                        totalEstimate)) {
                a.toast("Not enough free space. Free up "
                    + "about "
                    + Logic.formatBytes(totalEstimate * 3)
                    + " and try again.");
                return;
            }
        } catch (Exception ignored) {}
        int total = state.probes.size();
        String[] names = new String[total];
        for (int i = 0; i < total; i++) {
            AudioConvertEngine.SourceProbe p =
                state.probes.get(i);
            names[i] = total == 1 && state.name != null
                ? Logic.extractCleanName(state.name, p.name)
                    + "." + Logic.extractExtension(state.format)
                : Logic.convertOutputName(p.name,
                    state.format);
        }
        names = Logic.convertUniqueNames(names);
        final int[] settled = {0};
        final int[] saved = {0};
        final MainActivity.ResultData[] last = {null};
        final String[] firstError = {null};
        AudioConvertEngine engine =
            new AudioConvertEngine(a);
        for (int i = 0; i < total; i++) {
            AudioConvertEngine.SourceProbe p =
                state.probes.get(i);
            // Probe already measured this file off-thread;
            // never re-probe on the UI thread at Convert.
            Store.VideoInfo info = new Store.VideoInfo(
                p.uri, p.name, p.sizeBytes, p.durationMs,
                0, 0, p.bitrate, 0, null, p.mime, 0);
            boolean copy = fileCopies(state, p);
            long est = Logic.extractEstimateBytes(
                state.format, copy, state.kbps,
                p.durationMs,
                Logic.convertOutputRate(state.format,
                    p.sampleRate), p.channels,
                p.sourceKbps());
            AudioConvertEngine.Request req =
                new AudioConvertEngine.Request(info,
                    state.format, state.kbps, copy,
                    total == 1 ? state.title : null,
                    total == 1 ? state.artist : null, null);
            Engine.JobSpec spec = engine.specFor(req, est);
            a.executeJob(spec, info, "To M4A", names[i],
                null, true, new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        settled[0]++;
                        saved[0]++;
                        last[0] = data;
                        if (settled[0] >= total) {
                            finishBatch(a, state, total,
                                saved[0], last[0],
                                firstError[0]);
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
                                    saved[0], last[0],
                                    firstError[0]);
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
            State state, int total, int saved,
            MainActivity.ResultData last, String error) {
        if (total > 1 && last != null) {
            last.note = saved + " of " + total
                + " files converted and verified. "
                + (error != null
                    ? "One file failed: " + error + " " : "")
                + (last.note == null ? "" : last.note);
        }
        Screens.result(a, last);
    }
}
