package com.zyro.compress;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 22: Batch Audio's own high-level engine.
 *
 * Many videos to audio in one go, reusing AudioExtractEngine
 * (Step 11) for every file: same formats M4A / WAV / Opus /
 * MP3, AAC Fast copy into M4A only, an AAC file is never
 * named .mp3. This engine owns batch truth: one persisted
 * state per file (waiting, running, done, failed, cancelled,
 * skipped), persisted after every change, so killing the app
 * or restarting the phone never loses the batch. On reopen a
 * running file honestly requeues (no verified output exists
 * for it), done files are never redone and keep their
 * measured output, a video with no audio track is skipped
 * and explained alone, and one bad file never stops the rest.
 *
 * Pure Java (no Android imports) so the state machine,
 * dedupe, unique output names, totals and persistence are
 * unit-tested on the JVM. The one-at-a-time queue, pause
 * gates, notification, SaveVerify and history are the shared
 * MainActivity job path; gates reuse BatchEngine.gateReason.
 */
public final class BatchAudioEngine
        implements ToolEngine<BatchAudioEngine.Item,
            BatchAudioEngine.Item> {

    public enum State {
        WAITING, RUNNING, DONE, FAILED, CANCELLED, SKIPPED;
        public String label() {
            switch (this) {
                case RUNNING: return "Running";
                case DONE: return "Done";
                case FAILED: return "Failed";
                case CANCELLED: return "Cancelled";
                case SKIPPED: return "Skipped";
                default: return "Waiting";
            }
        }
        static State from(String s) {
            if (s != null) {
                for (State v : values()) {
                    if (v.name().equals(s)) return v;
                }
            }
            return WAITING;
        }
    }

    /** One video in the batch, kept whole so resume is exact. */
    public static final class Item {
        public String uri = "";
        public String name = "";
        public long sizeBytes;
        public long durationMs;
        public int width;
        public int height;
        /** Audio tracks found by probe; 0 = no audio track. */
        public int trackCount;
        /** Chosen audio track ordinal; default first track. */
        public int trackOrdinal;
        /** Chosen track facts for the row + copy gate. */
        public String trackMime = "";
        public String trackLabel = "";
        public int trackSampleRate;
        public int trackChannels;
        public int trackKbps;
        /** Every track label, for the change-track control. */
        public String trackLabels = "";
        /** Every track mime, parallel to trackLabels. */
        public String trackMimes = "";
        public State state = State.WAITING;
        public int progress;              // running item only
        public long estimateBytes = -1;   // -1 unknown
        public long outputBytes;          // measured, done only
        public String outputUri = "";
        public String outputName = "";
        public String error = "";

        public boolean hasAudio() { return trackCount > 0; }

        /** Eligible to run: waiting and has an audio track. */
        public boolean eligible() {
            return state == State.WAITING && hasAudio();
        }

        public long workUnits() {
            return durationMs > 0 ? durationMs
                : Math.max(1, sizeBytes / 1024);
        }

        /** Fast copy truth for this file at the batch setting. */
        public boolean copies(int format, boolean copyOn) {
            return copyOn && hasAudio()
                && Logic.extractCopyPossible(format, trackMime);
        }

        /** Honest estimate at the batch setting; 0 unknown. */
        public long estimate(int format, int kbps,
                             boolean copyOn) {
            if (!hasAudio()) return 0;
            long est = Logic.extractEstimateBytes(format,
                copies(format, copyOn), kbps, durationMs,
                Logic.convertOutputRate(format,
                    trackSampleRate),
                trackChannels, trackKbps);
            estimateBytes = est > 0 ? est : -1;
            return est;
        }
    }

    /** Runs one item's real extract (queue callback in app). */
    public interface Runner {
        long run(Item item, Progress progress) throws Exception;
    }

    // One setting for all, persisted with the batch.
    public int format = Logic.EXTRACT_M4A;
    public int kbps = 192;
    public boolean copy = true;
    public boolean pauseOnLowBattery = true;
    public boolean paused;
    public String pauseReason = "";
    public long startedAtMs;

    private final List<Item> items = new ArrayList<>();
    private volatile boolean cancelled;
    private Runner runner;

    public void setRunner(Runner r) { runner = r; }
    public List<Item> items() { return items; }
    public int size() { return items.size(); }
    public boolean isEmpty() { return items.isEmpty(); }

    /** Add one item; duplicate uri refused, never queued twice. */
    public boolean add(Item item) {
        if (item == null || item.uri == null
                || item.uri.isEmpty()) {
            return false;
        }
        for (Item existing : items) {
            if (existing.uri.equals(item.uri)) return false;
        }
        if (items.size() >= Logic.CONVERT_MAX_FILES) {
            return false;
        }
        items.add(item);
        return true;
    }

    /** Add many; returns {added, duplicatesOrOverCapSkipped}. */
    public int[] addAll(List<Item> incoming) {
        int added = 0, skipped = 0;
        if (incoming != null) {
            for (Item item : incoming) {
                if (add(item)) added++; else skipped++;
            }
        }
        return new int[]{added, skipped};
    }

    public boolean remove(int index) {
        if (index < 0 || index >= items.size()) return false;
        if (items.get(index).state == State.RUNNING) {
            return false;
        }
        items.remove(index);
        return true;
    }

    /** Legal transitions only; done/skipped are terminal. */
    public boolean setState(Item item, State next) {
        if (item == null || next == null) return false;
        boolean ok;
        switch (item.state) {
            case WAITING:
                ok = next == State.RUNNING
                    || next == State.FAILED
                    || next == State.CANCELLED
                    || next == State.SKIPPED;
                break;
            case RUNNING:
                ok = next == State.DONE
                    || next == State.FAILED
                    || next == State.CANCELLED
                    || next == State.SKIPPED
                    || next == State.WAITING; // honest requeue
                break;
            case FAILED:
            case CANCELLED:
                ok = next == State.WAITING;   // retry
                break;
            default: // DONE, SKIPPED: never redone
                ok = false;
        }
        if (!ok) return false;
        item.state = next;
        if (next == State.WAITING) {
            item.progress = 0;
            item.error = "";
        }
        if (next == State.RUNNING) item.error = "";
        return true;
    }

    public boolean markRunning(Item item) {
        return setState(item, State.RUNNING);
    }

    public boolean markDone(Item item, long outputBytes,
                            String outputUri) {
        if (outputBytes <= 0) return false; // verified only
        if (!setState(item, State.DONE)) return false;
        item.outputBytes = outputBytes;
        item.outputUri = outputUri == null ? "" : outputUri;
        item.progress = 100;
        item.error = "";
        return true;
    }

    public boolean markFailed(Item item, String error) {
        if (!setState(item, State.FAILED)) return false;
        item.error = error == null ? "" : error;
        item.progress = 0;
        return true;
    }

    public boolean markCancelled(Item item) {
        if (!setState(item, State.CANCELLED)) return false;
        item.progress = 0;
        return true;
    }

    /** No-audio skip: explained, never blocks the rest. */
    public boolean markSkipped(Item item, String reason) {
        if (!setState(item, State.SKIPPED)) return false;
        item.error = reason == null ? "" : reason;
        item.progress = 0;
        return true;
    }

    /** Retry failed + cancelled; done/skipped untouched. */
    public int retryFailed() {
        int n = 0;
        for (Item item : items) {
            if ((item.state == State.FAILED
                    || item.state == State.CANCELLED)
                    && item.hasAudio()) {
                if (setState(item, State.WAITING)) n++;
            }
        }
        return n;
    }

    /** Cancel everything not settled; returns settled count. */
    public int cancelAll() {
        cancelled = true;
        int n = 0;
        for (Item item : items) {
            if (item.state == State.WAITING
                    || item.state == State.RUNNING) {
                if (markCancelled(item)) n++;
            }
        }
        return n;
    }

    /**
     * After app kill / phone restart: running files requeue
     * honestly, done files keep measured output and never run
     * again, skipped stay explained.
     */
    public int resumeAfterRestart() {
        int n = 0;
        for (Item item : items) {
            if (item.state == State.RUNNING) {
                if (setState(item, State.WAITING)) n++;
            }
        }
        cancelled = false;
        return n;
    }

    public int count(State state) {
        int n = 0;
        for (Item item : items) {
            if (item.state == state) n++;
        }
        return n;
    }

    public int eligibleCount() {
        int n = 0;
        for (Item item : items) if (item.eligible()) n++;
        return n;
    }

    public boolean hasWaiting() {
        return count(State.WAITING) > 0;
    }

    public boolean hasFailed() {
        return count(State.FAILED)
            + count(State.CANCELLED) > 0;
    }

    public boolean allSettled() {
        return count(State.WAITING) == 0
            && count(State.RUNNING) == 0;
    }

    public boolean unfinished() {
        return hasWaiting() || count(State.RUNNING) > 0
            || hasFailed();
    }

    /**
     * Unique output names for every eligible/waiting file at
     * the batch format, in list order. Same-named videos from
     * different folders save as name, name (2), name (3) so
     * nothing overwrites and the queue duplicate guard never
     * fires on a different file. Done names are kept.
     */
    public void assignOutputNames() {
        String[] names = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            names[i] = item.state == State.DONE
                    && !item.outputName.isEmpty()
                ? item.outputName
                : Logic.convertOutputName(item.name, format);
        }
        String[] unique = Logic.convertUniqueNames(names);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).state != State.DONE) {
                items.get(i).outputName = unique[i];
            }
        }
    }

    /** Total progress 0-100, duration-weighted. Settled
     *  files count whole so the bar can honestly reach 100. */
    public int totalProgress() {
        long total = 0;
        double done = 0;
        for (Item item : items) {
            long w = item.workUnits();
            total += w;
            switch (item.state) {
                case DONE:
                case FAILED:
                case CANCELLED:
                case SKIPPED:
                    done += w;
                    break;
                case RUNNING:
                    done += w * Math.max(0,
                        Math.min(100, item.progress)) / 100.0;
                    break;
                default:
                    break;
            }
        }
        if (total <= 0) return 0;
        return (int) Math.round(done * 100.0 / total);
    }

    /** Measured output total: done files only, real bytes. */
    public long totalOutputBytesMeasured() {
        long total = 0;
        for (Item item : items) {
            if (item.state == State.DONE
                    && item.outputBytes > 0) {
                total += item.outputBytes;
            }
        }
        return total;
    }

    /**
     * Measured saved space: done files only, input minus
     * measured output. Can be negative (WAV from a small
     * video); the UI says so plainly, never clamps to a
     * fake saving.
     */
    public long savedBytesMeasured() {
        long saved = 0;
        for (Item item : items) {
            if (item.state == State.DONE
                    && item.outputBytes > 0) {
                saved += item.sizeBytes - item.outputBytes;
            }
        }
        return saved;
    }

    public long totalInputBytes() {
        long total = 0;
        for (Item item : items) {
            total += Math.max(0, item.sizeBytes);
        }
        return total;
    }

    public long totalDurationMs() {
        long total = 0;
        for (Item item : items) {
            total += Math.max(0, item.durationMs);
        }
        return total;
    }

    /**
     * Batch estimate at the current setting, eligible files
     * only. 0 when any eligible file's size is unknown
     * (Fast copy, unknown source rate): unknown stays
     * unknown, never a fake total.
     */
    public long totalEstimateBytes() {
        long total = 0;
        boolean any = false;
        for (Item item : items) {
            if (!item.eligible()
                    && item.state != State.RUNNING) {
                continue;
            }
            long est = item.estimate(format, kbps, copy);
            if (est <= 0) return 0;
            total += est;
            any = true;
        }
        return any ? total : 0;
    }

    /** ETA estimate from real elapsed/work; -1 unknown. */
    public long etaMs(long nowMs) {
        if (startedAtMs <= 0 || nowMs <= startedAtMs) {
            return -1;
        }
        int pct = totalProgress();
        if (pct <= 0) return -1;
        if (pct >= 100) return 0;
        long elapsed = nowMs - startedAtMs;
        return elapsed * (100 - pct) / pct;
    }

    // ---- Persistence: one record per line, corrupt tolerant ----

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        Map<String, String> head = new LinkedHashMap<>();
        head.put("v", "1");
        head.put("format", String.valueOf(format));
        head.put("kbps", String.valueOf(kbps));
        head.put("copy", String.valueOf(copy));
        head.put("lowBattery",
            String.valueOf(pauseOnLowBattery));
        head.put("paused", String.valueOf(paused));
        head.put("pauseReason",
            pauseReason == null ? "" : pauseReason);
        head.put("startedAt", String.valueOf(startedAtMs));
        sb.append(Logic.encodeJobRecord(head));
        for (Item item : items) {
            Map<String, String> f = new LinkedHashMap<>();
            f.put("uri", item.uri);
            f.put("name", item.name);
            f.put("size", String.valueOf(item.sizeBytes));
            f.put("duration",
                String.valueOf(item.durationMs));
            f.put("w", String.valueOf(item.width));
            f.put("h", String.valueOf(item.height));
            f.put("tracks", String.valueOf(item.trackCount));
            f.put("track", String.valueOf(item.trackOrdinal));
            f.put("trackMime", item.trackMime);
            f.put("trackLabel", item.trackLabel);
            f.put("trackRate",
                String.valueOf(item.trackSampleRate));
            f.put("trackCh",
                String.valueOf(item.trackChannels));
            f.put("trackKbps",
                String.valueOf(item.trackKbps));
            f.put("trackLabels", item.trackLabels);
            f.put("trackMimes", item.trackMimes);
            f.put("state", item.state.name());
            f.put("estimate",
                String.valueOf(item.estimateBytes));
            f.put("outputBytes",
                String.valueOf(item.outputBytes));
            f.put("outputUri", item.outputUri);
            f.put("outputName", item.outputName);
            f.put("error", item.error);
            sb.append('\n').append(Logic.encodeJobRecord(f));
        }
        return sb.toString();
    }

    public static BatchAudioEngine deserialize(String text) {
        BatchAudioEngine engine = new BatchAudioEngine();
        if (text == null || text.trim().isEmpty()) {
            return engine;
        }
        String[] lines = text.split("\n", -1);
        Map<String, String> head =
            Logic.decodeJobRecord(lines[0]);
        engine.format = (int) num(head, "format");
        if (engine.format < Logic.EXTRACT_M4A
                || engine.format > Logic.EXTRACT_MP3) {
            engine.format = Logic.EXTRACT_M4A;
        }
        engine.kbps = (int) num(head, "kbps");
        if (engine.kbps <= 0) engine.kbps = 192;
        engine.copy = !"false".equals(head.get("copy"));
        engine.pauseOnLowBattery =
            !"false".equals(head.get("lowBattery"));
        engine.paused = "true".equals(head.get("paused"));
        engine.pauseReason = str(head, "pauseReason");
        engine.startedAtMs = num(head, "startedAt");
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            Map<String, String> f =
                Logic.decodeJobRecord(lines[i]);
            Item item = new Item();
            item.uri = str(f, "uri");
            if (item.uri.isEmpty()) continue; // corrupt row
            item.name = str(f, "name");
            item.sizeBytes = num(f, "size");
            item.durationMs = num(f, "duration");
            item.width = (int) num(f, "w");
            item.height = (int) num(f, "h");
            item.trackCount = (int) num(f, "tracks");
            item.trackOrdinal = (int) num(f, "track");
            item.trackMime = str(f, "trackMime");
            item.trackLabel = str(f, "trackLabel");
            item.trackSampleRate = (int) num(f, "trackRate");
            item.trackChannels = (int) num(f, "trackCh");
            item.trackKbps = (int) num(f, "trackKbps");
            item.trackLabels = str(f, "trackLabels");
            item.trackMimes = str(f, "trackMimes");
            item.state = State.from(str(f, "state"));
            item.estimateBytes = num(f, "estimate");
            if (item.estimateBytes == 0) {
                item.estimateBytes = -1;
            }
            item.outputBytes = num(f, "outputBytes");
            item.outputUri = str(f, "outputUri");
            item.outputName = str(f, "outputName");
            item.error = str(f, "error");
            // Done without measured bytes is not truth.
            if (item.state == State.DONE
                    && item.outputBytes <= 0) {
                item.state = State.WAITING;
            }
            engine.add(item); // dedupe + cap on restore too
        }
        return engine;
    }

    private static String str(Map<String, String> f,
                              String key) {
        String v = f.get(key);
        return v == null ? "" : v;
    }

    private static long num(Map<String, String> f,
                            String key) {
        try {
            String v = f.get(key);
            return v == null ? 0 : Long.parseLong(v);
        } catch (Exception e) {
            return 0;
        }
    }

    // ---- ToolEngine contract ----

    @Override public String toolId() { return "batchAudio"; }

    @Override public Probe probe(Item item) {
        return new Probe(ToolRegistry.VIDEO, item.sizeBytes,
            item.durationMs, item.width, item.height);
    }

    @Override public Estimate estimate(Item item,
                                       Probe probe) {
        long est = item.estimate(format, kbps, copy);
        return est > 0
            ? new Estimate(est, "estimate")
            : Estimate.unknown("Size known after copying");
    }

    /**
     * Run one item through the runner (the app's
     * one-at-a-time queue, AudioExtractEngine inside).
     * One bad file fails alone; no-audio skips alone.
     */
    @Override public Item run(Item item, Progress progress)
            throws Exception {
        if (runner == null) {
            throw new IllegalStateException(
                "Batch Audio runner not set");
        }
        if (!item.hasAudio()) {
            markSkipped(item,
                Logic.extractNoAudioMessage());
            return item;
        }
        if (!markRunning(item)) return item;
        try {
            long out = runner.run(item, progress);
            if (cancelled || (progress != null
                    && progress.isCancelled())) {
                markCancelled(item);
            } else if (!markDone(item, out,
                    item.outputUri)) {
                markFailed(item,
                    "Output could not be verified.");
            }
        } catch (Exception e) {
            if (cancelled) markCancelled(item);
            else markFailed(item, e.getMessage());
            throw e;
        }
        return item;
    }

    @Override public void cancel() { cancelled = true; }
    public boolean isCancelled() { return cancelled; }
    public void clearCancel() { cancelled = false; }

    @Override public Verification verify(Item item,
                                         Item output) {
        boolean ok = output != null
            && output.state == State.DONE
            && output.outputBytes > 0;
        return new Verification(ok,
            ok ? output.outputBytes : 0, null,
            ok ? "Measured saved file" : "Not verified");
    }
}
