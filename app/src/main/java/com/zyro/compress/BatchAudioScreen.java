package com.zyro.compress;

import android.graphics.Color;
import android.net.Uri;
import android.os.StatFs;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 22 Batch Audio screen: many videos to audio on its
 * own BatchAudioEngine (persisted per-file state) reusing
 * AudioExtractEngine through the shared queue. File list
 * with thumbnail, duration, track choice and per-file
 * status, one format setting for all (M4A / MP3 / WAV /
 * Opus, same as Video Converter), Fast copy honesty,
 * Pause after this video, Retry failed, Cancel all scoped
 * to Batch Audio, measured total saved. A video with no
 * audio track is skipped and explained alone; the rest
 * still run. Screen-first on every entry: nothing starts
 * until Extract is tapped.
 */
final class BatchAudioScreen {
    private BatchAudioScreen() {}

    static final class State {
        BatchAudioEngine engine = new BatchAudioEngine();
        boolean started;
        boolean probing;
        /** Uris already handed to the queue this session;
         *  prevents duplicate enqueue on Resume/Add more.
         *  Empty after restart, where the duplicate guard
         *  chains onto restored durable jobs instead. */
        final java.util.Set<String> enqueued =
            new java.util.HashSet<>();
        int scrollY;
    }

    private static State retained;

    static BatchAudioEngine loadPersisted(MainActivity a) {
        try {
            String text = a.getSharedPreferences(
                "zyro_batch_audio",
                android.content.Context.MODE_PRIVATE)
                .getString("state", "");
            BatchAudioEngine engine =
                BatchAudioEngine.deserialize(text);
            engine.resumeAfterRestart();
            return engine;
        } catch (Exception e) {
            return new BatchAudioEngine();
        }
    }

    static void persist(MainActivity a, State state) {
        try {
            state.engine.paused = a.queuePaused;
            state.engine.pauseReason = a.queuePauseReason;
            a.getSharedPreferences("zyro_batch_audio",
                android.content.Context.MODE_PRIVATE).edit()
                .putString("state", state.engine.serialize())
                .putBoolean("pauseLowBattery",
                    state.engine.pauseOnLowBattery)
                .apply();
        } catch (Exception ignored) {}
    }

    /** Home tile / Premium: resume unfinished, else picker. */
    static void show(MainActivity a) {
        BatchAudioEngine persisted = loadPersisted(a);
        if (!persisted.isEmpty() && persisted.unfinished()) {
            showSeeded(a, new ArrayList<>());
            return;
        }
        a.pickVideos(uris -> {
            if (uris == null || uris.isEmpty()) return;
            showSeeded(a, uris);
        });
    }

    /**
     * Seeded entry (player, Manager multi, share): screen
     * opens loaded, never picker-first, never auto-start.
     * Seed files already in an unfinished batch resume it;
     * new seed files join it; a finished batch is replaced
     * by a fresh one with the seed (settings carry).
     */
    static void showSeeded(MainActivity a, List<Uri> seed) {
        State state = new State();
        BatchAudioEngine persisted = loadPersisted(a);
        List<Uri> clean = new ArrayList<>();
        int duplicates = 0;
        if (seed != null) {
            for (Uri u : seed) {
                if (u == null) continue;
                if (clean.contains(u)) duplicates++;
                else clean.add(u);
            }
        }
        boolean resume = !persisted.isEmpty()
            && (persisted.unfinished() || clean.isEmpty());
        if (resume) {
            state.engine = persisted;
            state.started = persisted.startedAtMs > 0
                || persisted.count(
                    BatchAudioEngine.State.DONE) > 0
                || persisted.hasFailed();
            if (persisted.unfinished()
                    && persisted.size() > 0 && clean.isEmpty()) {
                a.toast("Batch Audio restored. Done files "
                    + "stay done, the rest can resume.");
            }
        } else {
            // Fresh batch; format/quality settings carry.
            state.engine.format = persisted.format;
            state.engine.kbps = persisted.kbps;
            state.engine.copy = persisted.copy;
            state.engine.pauseOnLowBattery =
                persisted.pauseOnLowBattery;
            PresetsScreen.applyDefault(a, "batchAudio",
                preset -> applyPreset(a, state, preset));
        }
        state.engine.kbps = Logic.extractSnapKbps(
            state.engine.format, state.engine.kbps,
            Engine.maxAacBitrate() / 1000);
        if (state.engine.kbps <= 0) state.engine.kbps = 192;
        retained = state;
        if (duplicates > 0) {
            a.toast(duplicates
                + " duplicate video(s) skipped.");
        }
        persist(a, state);
        build(a, state);
        if (!clean.isEmpty()) {
            addUris(a, state, clean, false);
        }
    }

    private static void rebuild(MainActivity a, State state) {
        a.markRefresh();
        build(a, state);
    }

    /** Probe off the main thread, then add rows in order. */
    private static void addUris(MainActivity a, State state,
                                List<Uri> uris,
                                boolean announce) {
        if (state.probing) {
            a.toast("Reading videos...");
            return;
        }
        state.probing = true;
        List<Uri> snapshot = new ArrayList<>(uris);
        a.thumbExecutor.execute(() -> {
            List<BatchAudioEngine.Item> incoming =
                new ArrayList<>();
            int unreadable = 0;
            for (Uri uri : snapshot) {
                Store.VideoInfo info =
                    Store.videoInfo(a, uri);
                if (info == null || info.durationMs <= 0) {
                    unreadable++;
                    continue;
                }
                incoming.add(itemOf(a, info));
            }
            final int unreadableCount = unreadable;
            a.main.post(() -> {
                state.probing = false;
                if (retained != state) return;
                int[] added = state.engine.addAll(incoming);
                state.engine.assignOutputNames();
                persist(a, state);
                if (announce || added[1] > 0
                        || unreadableCount > 0) {
                    StringBuilder msg = new StringBuilder();
                    msg.append(added[0])
                        .append(" videos added to Batch "
                            + "Audio.");
                    if (added[1] > 0) {
                        msg.append(" ").append(added[1])
                            .append(" duplicate or over the ")
                            .append(Logic.CONVERT_MAX_FILES)
                            .append(" file limit, skipped.");
                    }
                    if (unreadableCount > 0) {
                        msg.append(" ")
                            .append(unreadableCount)
                            .append(" unreadable skipped.");
                    }
                    a.toast(msg.toString());
                }
                if (state.started
                        && state.engine.eligibleCount() > 0
                        && !a.queuePaused) {
                    startBatch(a, state);
                }
                rebuild(a, state);
            });
        });
    }

    private static BatchAudioEngine.Item itemOf(
            MainActivity a, Store.VideoInfo info) {
        BatchAudioEngine.Item item =
            new BatchAudioEngine.Item();
        item.uri = info.uri.toString();
        item.name = info.name;
        item.sizeBytes = info.sizeBytes;
        item.durationMs = info.durationMs;
        item.width = info.width;
        item.height = info.height;
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(a, info.uri);
        item.trackCount = tracks.size();
        StringBuilder labels = new StringBuilder();
        StringBuilder mimes = new StringBuilder();
        for (AudioExtractEngine.Track t : tracks) {
            if (labels.length() > 0) {
                labels.append('\u0001');
                mimes.append('\u0001');
            }
            labels.append(t.label());
            mimes.append(t.mime == null ? "" : t.mime);
        }
        item.trackLabels = labels.toString();
        item.trackMimes = mimes.toString();
        if (tracks.isEmpty()) {
            item.state = BatchAudioEngine.State.SKIPPED;
            item.error = "No audio track in this video, "
                + "so it will be skipped.";
        } else {
            applyTrack(item, tracks.get(0));
        }
        return item;
    }

    private static void applyTrack(BatchAudioEngine.Item item,
            AudioExtractEngine.Track t) {
        item.trackOrdinal = t.ordinal;
        item.trackMime = t.mime == null ? "" : t.mime;
        item.trackLabel = t.label();
        item.trackSampleRate = t.sampleRate;
        item.trackChannels = t.channels;
        item.trackKbps = t.bitrate / 1000;
    }

    private static Store.VideoInfo infoOf(
            BatchAudioEngine.Item item) {
        return new Store.VideoInfo(Uri.parse(item.uri),
            item.name, item.sizeBytes, item.durationMs,
            item.width, item.height, 0, 0, null,
            item.trackMime.isEmpty() ? null : item.trackMime,
            0, 0, false, item.trackCount, 0);
    }

    private static boolean settingsLocked(State state) {
        return state.started && !state.engine.allSettled();
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("format", String.valueOf(state.engine.format));
        v.put("kbps", String.valueOf(state.engine.kbps));
        v.put("copy", String.valueOf(state.engine.copy));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        if (settingsLocked(state)) {
            a.toast("Settings are locked while the batch runs.");
            return;
        }
        state.engine.format = p.getInt("format", state.engine.format);
        state.engine.kbps = p.getInt("kbps", state.engine.kbps);
        state.engine.copy = p.getBool("copy", state.engine.copy);
        persist(a, state);
    }


    private static void build(MainActivity a, State state) {
        BatchAudioEngine engine = state.engine;
        // Running truth from the queue.
        if (a.currentJob != null
                && "Batch Audio".equals(
                    a.currentJob.toolLabel)) {
            for (BatchAudioEngine.Item item
                    : engine.items()) {
                if (!item.uri.equals(
                        a.currentJob.info.uri.toString())) {
                    continue;
                }
                if (item.state
                        == BatchAudioEngine.State.WAITING) {
                    engine.markRunning(item);
                    persist(a, state);
                }
                if (item.state
                        == BatchAudioEngine.State.RUNNING) {
                    item.progress = a.jobProgress;
                }
            }
        }
        engine.assignOutputNames();

        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Batch Audio",
            () -> a.goBack()));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "batchAudio",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        if (a.isPartialScanAccess()) {
            col.addView(Ui.text(a,
                "Limited access: only selected videos are "
                    + "visible. Allow all in Settings to "
                    + "see everything.",
                12.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 10));
        }

        if (engine.isEmpty()) {
            LinearLayout empty = Ui.card(a, a.palette);
            empty.addView(Ui.text(a, "No videos yet",
                16, a.palette.text, true));
            empty.addView(Ui.spacer(a, 4));
            empty.addView(Ui.text(a,
                "Add videos and their audio is saved in "
                    + "Music/ZyroCompress. Originals stay "
                    + "unchanged.",
                12.5f, a.palette.muted, false));
            col.addView(empty);
            col.addView(Ui.spacer(a, 12));
            col.addView(addButton(a, state));
        } else {
            summaryCard(a, col, state);
            if (a.queuePaused && state.started
                    && !engine.allSettled()) {
                LinearLayout pausedCard = Ui.card(a, a.palette);
                pausedCard.addView(Ui.text(a,
                    a.queuePauseReason.isEmpty()
                        ? "Paused. The current video "
                            + "finishes, the next one waits."
                        : a.queuePauseReason,
                    13, a.palette.text, true));
                col.addView(pausedCard);
                col.addView(Ui.spacer(a, 12));
            }
            col.addView(sectionLabel(a,
                engine.size() + (engine.size() == 1
                    ? " video" : " videos")));
            for (int i = 0; i < engine.size(); i++) {
                col.addView(fileCard(a, state, i));
                col.addView(Ui.spacer(a, 10));
            }
            col.addView(addButton(a, state));
            col.addView(Ui.spacer(a, 20));
            col.addView(sectionLabel(a, "Save as"));
            formatCards(a, col, state);
            modeAndQuality(a, col, state);
            planLine(a, col, state);
            controls(a, col, state);
        }

        page.addView(scroll);
        if (!engine.isEmpty()
                && !(state.started && engine.allSettled())) {
            // Finished actions live in the finished card;
            // no duplicate sticky Extract button.
            page.addView(bottomBar(a, state));
        }
        a.enterSubScreen("Batch Audio",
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

    private static void summaryCard(MainActivity a,
            LinearLayout col, State state) {
        BatchAudioEngine engine = state.engine;
        int done = engine.count(BatchAudioEngine.State.DONE);
        long est = engine.totalEstimateBytes();
        int pct = engine.totalProgress();
        long eta = engine.etaMs(System.currentTimeMillis());
        long saved = engine.savedBytesMeasured();
        LinearLayout summary = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER);
        row.addView(Screens.sizeColumn(a,
            done + "/" + engine.size(), "done", false));
        row.addView(Ui.hSpacer(a, 18));
        row.addView(Screens.sizeColumn(a,
            Logic.formatDuration(engine.totalDurationMs()),
            "total length", false));
        row.addView(Ui.hSpacer(a, 18));
        row.addView(Screens.sizeColumn(a,
            est > 0 ? "~" + Logic.formatBytes(est) : "—",
            "est. output (estimate)", true));
        summary.addView(row);
        summary.addView(Ui.spacer(a, 10));
        ProgressBar bar = new ProgressBar(a, null,
            android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(pct);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 8)));
        summary.addView(bar);
        summary.addView(Ui.spacer(a, 8));
        StringBuilder line = new StringBuilder();
        line.append(pct).append("%");
        if (eta > 0 && !engine.allSettled()) {
            line.append(" · about ")
                .append(Logic.formatDuration(eta))
                .append(" left (estimate)");
        }
        if (done > 0) {
            line.append(" · saved ")
                .append(Logic.formatBytes(
                    engine.totalOutputBytesMeasured()))
                .append(" of audio");
            if (saved > 0) {
                line.append(" · ")
                    .append(Logic.formatBytes(saved))
                    .append(" smaller than the videos");
            } else if (saved < 0) {
                line.append(" · audio is ")
                    .append(Logic.formatBytes(-saved))
                    .append(" bigger than the videos");
            }
        }
        line.append(" · Music/ZyroCompress");
        TextView note = Ui.text(a, line.toString(), 12,
            a.palette.muted, false);
        note.setGravity(Gravity.CENTER);
        summary.addView(note);
        summary.setContentDescription(done + " of "
            + engine.size() + " done, " + pct + " percent");
        col.addView(summary);
        col.addView(Ui.spacer(a, 14));
    }

    private static View addButton(MainActivity a, State state) {
        TextView add = Ui.text(a, "Add videos", 15,
            a.palette.text, true);
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        add.setBackground(Ui.cardSurface(a, a.palette, 999));
        Ui.ripple(add, a.palette, 999);
        add.setContentDescription("Add videos");
        add.setOnClickListener(v -> {
            a.hapticTick(v);
            a.pickVideos(uris -> {
                if (uris != null && !uris.isEmpty()) {
                    addUris(a, state, uris, true);
                }
            });
        });
        return add;
    }

    private static View fileCard(MainActivity a, State state,
                                 int index) {
        BatchAudioEngine engine = state.engine;
        BatchAudioEngine.Item item = engine.items().get(index);
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
            Ui.dp(a, 10), Ui.dp(a, 10));
        LinearLayout row = Ui.row(a);
        row.addView(a.thumbView(Uri.parse(item.uri), 72, 44));
        row.addView(Ui.hSpacer(a, 11));
        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, item.name, 13.5f,
            a.palette.text, true);
        name.setMaxLines(2);
        name.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        long est = item.estimate(engine.format, engine.kbps,
            engine.copy);
        StringBuilder meta = new StringBuilder();
        meta.append(Logic.formatDuration(item.durationMs))
            .append(" · ")
            .append(Logic.formatBytes(item.sizeBytes));
        if (item.hasAudio()) {
            meta.append(" → ")
                .append(est > 0
                    ? "~" + Logic.formatBytes(est)
                        + " (estimate)"
                    : "size known after copying");
            if (!item.trackLabel.isEmpty()) {
                meta.append(" · ").append(item.trackLabel);
            }
            if (item.copies(engine.format, engine.copy)) {
                meta.append(" · Fast copy");
            }
        }
        texts.addView(Ui.text(a, meta.toString(), 12,
            a.palette.muted, false));
        String status;
        switch (item.state) {
            case DONE:
                status = "Done · "
                    + Logic.formatBytes(item.outputBytes)
                    + " · " + item.outputName;
                break;
            case RUNNING:
                status = "Running · " + item.progress + "%";
                break;
            case FAILED:
                status = "Failed"
                    + (item.error.isEmpty() ? ""
                        : " · " + item.error);
                break;
            case CANCELLED:
                status = "Cancelled";
                break;
            case SKIPPED:
                status = item.error.isEmpty()
                    ? "Skipped" : item.error;
                break;
            default:
                status = item.hasAudio()
                    ? "Waiting · position " + (index + 1)
                        + " · saves as " + item.outputName
                    : "No audio track — will be skipped";
        }
        texts.addView(Ui.text(a, status, 12,
            item.state == BatchAudioEngine.State.FAILED
                ? Ui.ERROR : a.palette.muted, false));
        row.addView(texts);
        boolean locked = settingsLocked(state);
        if (item.state != BatchAudioEngine.State.RUNNING) {
            FrameLayout remove = new FrameLayout(a);
            remove.setLayoutParams(
                new LinearLayout.LayoutParams(
                    Ui.dp(a, Ui.TOUCH_MIN),
                    Ui.dp(a, Ui.TOUCH_MIN)));
            remove.setContentDescription(
                "Remove " + item.name);
            android.view.View x = Ui.icon(a, "x", 20,
                a.palette.muted);
            remove.addView(x, new FrameLayout.LayoutParams(
                Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER));
            Ui.ripple(remove, a.palette, 999);
            remove.setOnClickListener(v -> {
                a.hapticTick(v);
                if (locked
                        && item.state
                            == BatchAudioEngine.State.WAITING) {
                    a.toast("Already queued. Cancel all "
                        + "first, then remove files.");
                    return;
                }
                engine.remove(index);
                engine.assignOutputNames();
                persist(a, state);
                rebuild(a, state);
            });
            row.addView(remove);
        }
        card.addView(row);
        if (item.state == BatchAudioEngine.State.RUNNING) {
            card.addView(Ui.spacer(a, 8));
            ProgressBar itemBar = new ProgressBar(a, null,
                android.R.attr.progressBarStyleHorizontal);
            itemBar.setMax(100);
            itemBar.setProgress(item.progress);
            itemBar.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 6)));
            card.addView(itemBar);
        }
        LinearLayout controls = Ui.row(a);
        boolean hasControls = false;
        if (item.trackCount > 1
                && item.state
                    == BatchAudioEngine.State.WAITING) {
            controls.addView(Ui.tonalButton(a, a.palette,
                "Track " + (item.trackOrdinal + 1) + " of "
                    + item.trackCount + " · change",
                v -> {
                    if (locked) {
                        a.toast("Track is locked while "
                            + "the batch runs.");
                        return;
                    }
                    changeTrack(a, state, item);
                }));
            hasControls = true;
        }
        if (item.state == BatchAudioEngine.State.DONE
                && !item.outputUri.isEmpty()) {
            controls.addView(Ui.tonalButton(a, a.palette,
                "Play", v -> playDone(a, state, item)));
            controls.addView(Ui.tonalButton(a, a.palette,
                "Use in another tool", v -> {
                    Store.HistoryEntry entry =
                        historyOf(item);
                    Screens.showOutputUseInTool(a, entry);
                }));
            hasControls = true;
        }
        if (item.state == BatchAudioEngine.State.FAILED
                || item.state
                    == BatchAudioEngine.State.CANCELLED) {
            if (item.hasAudio()) {
                controls.addView(Ui.tonalButton(a, a.palette,
                    "Retry this file", v -> {
                        state.enqueued.remove(item.uri);
                        engine.setState(item,
                            BatchAudioEngine.State.WAITING);
                        state.started = true;
                        engine.clearCancel();
                        if (engine.startedAtMs <= 0) {
                            engine.startedAtMs =
                                System.currentTimeMillis();
                        }
                        a.setQueuePaused(false, "");
                        persist(a, state);
                        startBatch(a, state);
                        rebuild(a, state);
                    }));
                hasControls = true;
            }
        }
        if (hasControls) {
            Screens.equalizeChildren(a, controls);
            card.addView(Ui.spacer(a, 10));
            card.addView(controls);
        }
        card.setContentDescription(item.name + ", "
            + Logic.formatDuration(item.durationMs) + ", "
            + status);
        return card;
    }

    private static Store.HistoryEntry historyOf(
            BatchAudioEngine.Item item) {
        Store.HistoryEntry entry = new Store.HistoryEntry();
        entry.id = item.uri.hashCode();
        entry.title = item.outputName;
        entry.tool = "Batch Audio";
        entry.inputBytes = item.sizeBytes;
        entry.outputBytes = item.outputBytes;
        entry.outputUri = item.outputUri;
        return entry;
    }

    private static void playDone(MainActivity a, State state,
            BatchAudioEngine.Item tapped) {
        List<Store.HistoryEntry> shown = new ArrayList<>();
        for (BatchAudioEngine.Item item
                : state.engine.items()) {
            if (item.state == BatchAudioEngine.State.DONE
                    && !item.outputUri.isEmpty()) {
                shown.add(historyOf(item));
            }
        }
        if (!Screens.openOutputGallery(a, shown,
                historyOf(tapped),
                () -> rebuild(a, state))) {
            a.toast("Could not open that audio.");
        }
    }

    /** Cycle to the next audio track; re-probe for facts. */
    private static void changeTrack(MainActivity a,
            State state, BatchAudioEngine.Item item) {
        a.thumbExecutor.execute(() -> {
            List<AudioExtractEngine.Track> tracks =
                AudioExtractEngine.probeTracks(a,
                    Uri.parse(item.uri));
            a.main.post(() -> {
                if (retained != state || tracks.size() < 2) {
                    return;
                }
                int next = (item.trackOrdinal + 1)
                    % tracks.size();
                item.trackCount = tracks.size();
                applyTrack(item, tracks.get(next));
                persist(a, state);
                a.toast("Using " + item.trackLabel);
                rebuild(a, state);
            });
        });
    }

    private static int copyCount(State state) {
        int n = 0;
        for (BatchAudioEngine.Item item
                : state.engine.items()) {
            if (item.eligible() && item.copies(
                    state.engine.format, true)) {
                n++;
            }
        }
        return n;
    }

    private static void formatCards(MainActivity a,
            LinearLayout col, State state) {
        BatchAudioEngine engine = state.engine;
        int aacCap = Engine.maxAacBitrate() / 1000;
        int[] order = {Logic.EXTRACT_M4A, Logic.EXTRACT_MP3,
            Logic.EXTRACT_WAV, Logic.EXTRACT_OPUS};
        for (int rowStart = 0; rowStart < 4; rowStart += 2) {
            LinearLayout row = Ui.row(a);
            for (int i = 0; i < 2; i++) {
                final int format = order[rowStart + i];
                boolean available =
                    Screens.extractFormatAvailable(format);
                boolean selected = engine.format == format;
                int kbps = Logic.extractSnapKbps(format,
                    engine.kbps, aacCap);
                long est = 0;
                boolean unknown = false;
                int eligible = 0;
                for (BatchAudioEngine.Item item
                        : engine.items()) {
                    if (!item.eligible()
                            && item.state
                                != BatchAudioEngine.State
                                    .RUNNING) {
                        continue;
                    }
                    eligible++;
                    long e = Logic.extractEstimateBytes(
                        format,
                        engine.copy && item.copies(format,
                            true),
                        kbps, item.durationMs,
                        Logic.convertOutputRate(format,
                            item.trackSampleRate),
                        item.trackChannels, item.trackKbps);
                    if (e <= 0) unknown = true;
                    else est += e;
                }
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
                    : eligible == 0
                        ? "No eligible videos"
                        : unknown
                            ? "Size known after copying"
                            : "About "
                                + Logic.formatBytes(est)
                                + " total for " + eligible
                                + (eligible == 1
                                    ? " video" : " videos")
                                + " · estimate",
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
                    if (settingsLocked(state)) {
                        a.toast("Format is locked while "
                            + "the batch runs. Pause and "
                            + "finish or cancel first.");
                        return;
                    }
                    a.hapticTick(v);
                    engine.format = format;
                    int snapped = Logic.extractSnapKbps(
                        format, engine.kbps, aacCap);
                    if (snapped > 0) engine.kbps = snapped;
                    engine.assignOutputNames();
                    persist(a, state);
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
        BatchAudioEngine engine = state.engine;
        int aacCap = Engine.maxAacBitrate() / 1000;
        int copies = copyCount(state);
        int eligible = engine.eligibleCount();
        if (engine.format == Logic.EXTRACT_M4A
                && copies > 0) {
            col.addView(sectionLabel(a, "Mode"));
            LinearLayout modeRow = Ui.row(a);
            modeRow.addView(Ui.chip(a, a.palette,
                "Fast copy (AAC)", engine.copy, v -> {
                    if (settingsLocked(state)) {
                        a.toast("Mode is locked while "
                            + "the batch runs.");
                        return;
                    }
                    engine.copy = true;
                    persist(a, state);
                    rebuild(a, state);
                }));
            modeRow.addView(Ui.chip(a, a.palette,
                "Re-encode exact", !engine.copy, v -> {
                    if (settingsLocked(state)) {
                        a.toast("Mode is locked while "
                            + "the batch runs.");
                        return;
                    }
                    engine.copy = false;
                    persist(a, state);
                    rebuild(a, state);
                }));
            col.addView(Screens.flowOf(a, modeRow));
            col.addView(Ui.text(a, engine.copy
                ? copies == eligible
                    ? "Audio is copied without "
                        + "re-encoding, so quality is "
                        + "unchanged."
                    : copies + " of " + eligible
                        + " videos copy without "
                        + "re-encoding; the rest re-encode "
                        + "at the quality below."
                : "Re-encodes every video at the chosen "
                    + "bitrate.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        boolean allCopy = engine.copy && copies > 0
            && copies == eligible;
        if (engine.format == Logic.EXTRACT_WAV) {
            col.addView(Ui.text(a,
                "WAV is uncompressed, so there is no "
                    + "bitrate to choose. Files are much "
                    + "bigger; check free space for a "
                    + "whole batch.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        } else if (!allCopy) {
            col.addView(sectionLabel(a, "Audio quality"));
            LinearLayout row = Ui.row(a);
            for (int kb : Logic.extractChipsKbps(
                    engine.format, aacCap)) {
                row.addView(Ui.chip(a, a.palette, kb + "k",
                    engine.kbps == kb, v -> {
                        if (settingsLocked(state)) {
                            a.toast("Quality is locked "
                                + "while the batch runs.");
                            return;
                        }
                        engine.kbps = kb;
                        if (copyCount(state)
                                == engine.eligibleCount()
                                && engine.eligibleCount() > 0) {
                            engine.copy = false;
                        }
                        persist(a, state);
                        rebuild(a, state);
                    }));
            }
            col.addView(Screens.flowOf(a, row));
            col.addView(Ui.text(a,
                "Higher than the source cannot add "
                    + "quality, only size. Lower means "
                    + "smaller and softer.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        LinearLayout batteryRow = Ui.row(a);
        batteryRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView batteryLabel = Ui.text(a,
            "Pause on low battery", 13, a.palette.text,
            false);
        batteryLabel.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        batteryRow.addView(batteryLabel);
        batteryRow.addView(Screens.toggle(a,
            engine.pauseOnLowBattery, on -> {
                engine.pauseOnLowBattery = on;
                persist(a, state);
            }));
        batteryRow.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        col.addView(batteryRow);
        col.addView(Ui.spacer(a, 10));
    }

    private static void planLine(MainActivity a,
            LinearLayout col, State state) {
        BatchAudioEngine engine = state.engine;
        int eligible = engine.eligibleCount();
        int skipped = engine.count(
            BatchAudioEngine.State.SKIPPED);
        long est = engine.totalEstimateBytes();
        StringBuilder sb = new StringBuilder();
        sb.append(eligible)
            .append(eligible == 1 ? " video" : " videos")
            .append(" to ")
            .append(Logic.extractFormatName(engine.format));
        if (est > 0) {
            sb.append(" · about ")
                .append(Logic.formatBytes(est))
                .append(" total (estimate)");
        }
        sb.append(".");
        if (skipped > 0) {
            sb.append(" ").append(skipped)
                .append(skipped == 1
                    ? " video has" : " videos have")
                .append(" no audio and will be skipped.");
        }
        sb.append(" Saved in Music/ZyroCompress. "
            + "Originals stay unchanged. Free space is "
            + "checked before starting.");
        col.addView(Ui.text(a, sb.toString(), 12.5f,
            a.palette.muted, false));
        col.addView(Ui.spacer(a, 12));
    }

    private static void controls(MainActivity a,
            LinearLayout col, State state) {
        BatchAudioEngine engine = state.engine;
        boolean running = state.started
            && !engine.allSettled();
        if (running) {
            if (a.jobRunning) {
                col.addView(Screens.jobCard(a,
                    () -> rebuild(a, state)));
                col.addView(Ui.spacer(a, 12));
            }
            if (engine.hasFailed()) {
                col.addView(Ui.tonalButtonFull(a, a.palette,
                    "Retry failed and cancelled", v -> {
                        retry(a, state);
                    }));
                col.addView(Ui.spacer(a, 12));
            }
            TextView cancel = Ui.tonalButtonFull(a,
                a.palette, "Cancel all", v -> {
                    a.cancelBatchJobs("Batch Audio");
                    engine.cancelAll();
                    persist(a, state);
                    rebuild(a, state);
                });
            cancel.setTextColor(Ui.ERROR);
            col.addView(cancel);
        } else if (state.started && engine.allSettled()
                && engine.size() > 0) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, "Batch Audio finished",
                16, a.palette.text, true));
            card.addView(Ui.spacer(a, 4));
            int done = engine.count(
                BatchAudioEngine.State.DONE);
            int failed = engine.count(
                BatchAudioEngine.State.FAILED);
            int cancelled = engine.count(
                BatchAudioEngine.State.CANCELLED);
            int skipped = engine.count(
                BatchAudioEngine.State.SKIPPED);
            StringBuilder sb = new StringBuilder();
            sb.append(done).append(" saved");
            if (failed > 0) {
                sb.append(" · ").append(failed)
                    .append(" failed");
            }
            if (cancelled > 0) {
                sb.append(" · ").append(cancelled)
                    .append(" cancelled");
            }
            if (skipped > 0) {
                sb.append(" · ").append(skipped)
                    .append(" skipped, no audio");
            }
            sb.append(". Results are in "
                + "Music/ZyroCompress and Output Folder.");
            card.addView(Ui.text(a, sb.toString(), 12.5f,
                a.palette.muted, false));
            if (engine.hasFailed()) {
                card.addView(Ui.spacer(a, 12));
                card.addView(Ui.primaryButton(a,
                    "Retry failed and cancelled",
                    v -> retry(a, state)));
            }
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Open Output Folder",
                v -> a.showMain("Files")));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Clear batch", v -> {
                    retained = null;
                    a.getSharedPreferences("zyro_batch_audio",
                        android.content.Context
                            .MODE_PRIVATE)
                        .edit().remove("state").apply();
                    a.showMain("Home");
                }));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Back to Home", v -> a.showMain("Home")));
            col.addView(card);
        } else if (engine.hasFailed()) {
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Retry failed and cancelled",
                v -> retry(a, state)));
        }
        col.addView(Ui.spacer(a, 12));
    }

    private static void retry(MainActivity a, State state) {
        for (BatchAudioEngine.Item item
                : state.engine.items()) {
            if (item.state
                    == BatchAudioEngine.State.FAILED
                    || item.state
                        == BatchAudioEngine.State.CANCELLED) {
                state.enqueued.remove(item.uri);
            }
        }
        int n = state.engine.retryFailed();
        if (n == 0) {
            a.toast("Nothing failed to retry.");
            return;
        }
        state.started = true;
        state.engine.clearCancel();
        if (state.engine.startedAtMs <= 0) {
            state.engine.startedAtMs =
                System.currentTimeMillis();
        }
        a.setQueuePaused(false, "");
        persist(a, state);
        startBatch(a, state);
        rebuild(a, state);
    }

    private static String blockedReason(MainActivity a,
                                        State state) {
        BatchAudioEngine engine = state.engine;
        if (state.probing) return "Reading videos...";
        if (!Screens.extractFormatAvailable(engine.format)) {
            return Screens.extractUnavailableReason(
                engine.format);
        }
        if (engine.eligibleCount() == 0
                && engine.count(
                    BatchAudioEngine.State.RUNNING) == 0) {
            return engine.count(
                    BatchAudioEngine.State.SKIPPED) > 0
                ? "None of these videos has audio"
                : "Add videos first";
        }
        return null;
    }

    private static View bottomBar(MainActivity a,
                                  State state) {
        BatchAudioEngine engine = state.engine;
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        boolean running = state.started
            && !engine.allSettled();
        String reason = running ? null
            : blockedReason(a, state);
        long est = engine.totalEstimateBytes();
        int done = engine.count(BatchAudioEngine.State.DONE);
        TextView summary = Ui.text(a, running
            ? done + "/" + engine.size() + " done · "
                + engine.totalProgress() + "%"
            : engine.eligibleCount()
                + (engine.eligibleCount() == 1
                    ? " video" : " videos")
                + " · "
                + Logic.extractFormatName(engine.format)
                + (est > 0
                    ? " · About " + Logic.formatBytes(est)
                    : "")
                + (reason != null ? " · " + reason : ""),
            13, a.palette.muted, false);
        summary.setSingleLine(true);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        String label = running
            ? (a.queuePaused ? "Resume"
                : "Pause after this video")
            : engine.eligibleCount() <= 1
                ? "Extract to "
                    + Logic.extractFormatName(engine.format)
                : (state.started ? "Resume " : "Extract ")
                    + engine.eligibleCount() + " to "
                    + Logic.extractFormatName(engine.format);
        TextView button = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Ui.dp(a, 52));
        button.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        button.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(button, a.palette, 999);
        button.setContentDescription(
            reason == null ? label : reason);
        button.setOnClickListener(v -> {
            if (running) {
                boolean wasPaused = a.queuePaused;
                a.setQueuePaused(!a.queuePaused,
                    a.queuePaused ? ""
                        : "Paused. The current video "
                            + "finishes, the next one "
                            + "waits.");
                persist(a, state);
                if (wasPaused) {
                    // Files added while paused join now.
                    startBatch(a, state);
                }
                rebuild(a, state);
                return;
            }
            if (reason != null) {
                a.toast(reason);
                return;
            }
            a.haptic(v);
            state.started = true;
            engine.clearCancel();
            if (engine.startedAtMs <= 0) {
                engine.startedAtMs =
                    System.currentTimeMillis();
            }
            a.setQueuePaused(false, "");
            persist(a, state);
            if (!startBatch(a, state)) {
                state.started = false;
                persist(a, state);
            }
            rebuild(a, state);
        });
        bar.addView(button);
        return bar;
    }

    /**
     * Every eligible waiting file joins the one-at-a-time
     * queue in order as an AudioExtractEngine job. One bad
     * file fails alone; no-audio already skipped at probe.
     * Free space is checked against the batch estimate the
     * cards show; per-item gates pause in MainActivity.
     */
    private static boolean startBatch(MainActivity a,
                                      State state) {
        BatchAudioEngine engine = state.engine;
        long totalEstimate = engine.totalEstimateBytes();
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            if (totalEstimate > 0
                    && !Logic.hasFreeSpace(free,
                        totalEstimate)) {
                a.toast("Not enough free space. Free up "
                    + "about "
                    + Logic.formatBytes(
                        totalEstimate > Long.MAX_VALUE / 3
                            ? Long.MAX_VALUE
                            : totalEstimate * 3)
                    + " and try again.");
                return false;
            }
        } catch (Exception ignored) {}
        engine.assignOutputNames();
        persist(a, state);
        for (int i = 0; i < engine.size(); i++) {
            BatchAudioEngine.Item item = engine.items().get(i);
            if (!item.eligible()
                    || state.enqueued.contains(item.uri)) {
                continue;
            }
            state.enqueued.add(item.uri);
            final BatchAudioEngine.Item jobItem = item;
            Store.VideoInfo info = infoOf(item);
            Engine.JobSpec spec = new Engine.JobSpec();
            spec.input = info.uri;
            spec.removeVideo = true;
            spec.audioBitrate = engine.kbps * 1000;
            spec.trimStartMs = 0;
            spec.trimEndMs = item.durationMs;
            spec.audioCopy = item.copies(engine.format,
                engine.copy);
            spec.extractFormat = engine.format;
            spec.extractTrack = item.trackOrdinal;
            spec.extractTitle =
                Logic.extractCleanName(null, item.name);
            spec.extractArtist = "";
            spec.expectedOutputBytes =
                item.estimate(engine.format, engine.kbps,
                    engine.copy);
            spec.mute = false;
            spec.volumePercent = 100;
            spec.speed = 1f;
            a.executeJob(spec, info, "Batch Audio",
                item.outputName, null, true,
                new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        BatchAudioEngine.Item it = jobItem;
                        if (it.state
                                == BatchAudioEngine.State
                                    .WAITING) {
                            engine.markRunning(it);
                        }
                        engine.markDone(it, data.outputBytes,
                            data.outputUri == null ? ""
                                : data.outputUri.toString());
                        persist(a, state);
                        if ("Batch Audio".equals(
                                a.currentRoute)) {
                            rebuild(a, state);
                        }
                    }
                    @Override public void onError(String msg) {
                        BatchAudioEngine.Item it = jobItem;
                        if (msg != null && msg.startsWith(
                                "Already in the queue")) {
                            // Restored durable job will
                            // settle through the chained
                            // callback; stay waiting.
                            return;
                        }
                        if (it.state
                                == BatchAudioEngine.State
                                    .WAITING) {
                            engine.markRunning(it);
                        }
                        if (msg != null && msg.startsWith(
                                "Cancelled")) {
                            engine.markCancelled(it);
                        } else {
                            engine.markFailed(it,
                                msg == null ? "Failed."
                                    : msg);
                        }
                        persist(a, state);
                        if ("Batch Audio".equals(
                                a.currentRoute)) {
                            rebuild(a, state);
                        }
                    }
                });
        }
        return true;
    }
}
