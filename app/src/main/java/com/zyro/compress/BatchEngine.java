package com.zyro.compress;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 05: Batch's own high-level engine.
 *
 * One persisted state machine for the whole batch: every item is
 * waiting, running, done, failed or cancelled, and the caller
 * persists serialize() after every change, so killing the app or
 * restarting the phone never loses the queue. On reopen, a
 * running item is honestly requeued (its encode died with the
 * process, no verified output exists for it), done items are
 * never redone and their measured outputs are kept, and one bad
 * file fails alone without stopping the rest.
 *
 * Pure Java (no Android imports) so the state machine, dedupe,
 * gates and ETA/saved math are unit-tested on the JVM. The one
 * hardware encode at a time is MainActivity's job queue; this
 * engine owns batch truth, gates and totals.
 */
public final class BatchEngine
        implements ToolEngine<BatchEngine.Item, BatchEngine.Item> {

    public enum State {
        WAITING, RUNNING, DONE, FAILED, CANCELLED;
        public String label() {
            switch (this) {
                case RUNNING: return "Running";
                case DONE: return "Done";
                case FAILED: return "Failed";
                case CANCELLED: return "Cancelled";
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

    /** One batch item, kept whole so resume is exact. */
    public static final class Item {
        public String uri = "";
        public String name = "";
        public long sizeBytes;
        public long durationMs;
        public int width;
        public int height;
        public int fps;
        public State state = State.WAITING;
        public int progress;              // running item only
        public long estimateBytes = -1;   // -1 unknown, never invented
        public long outputBytes;          // measured, done only
        public String outputUri = "";
        public String pass = "";          // PASS / Over limit / ""
        public String error = "";
        /** Per-item quality override; "" = same setting for all. */
        public String overrideQuality = "";

        public long workUnits() {
            // Duration-weighted work; size fallback so a file with
            // unknown duration still counts honestly.
            return durationMs > 0 ? durationMs
                : Math.max(1, sizeBytes / 1024);
        }
        public boolean needsRun() { return state == State.WAITING; }
        public String effectiveQuality(String allQuality) {
            return overrideQuality == null
                || overrideQuality.isEmpty()
                ? allQuality : overrideQuality;
        }
    }

    /** Runs one item's real encode (queue callback in the app). */
    public interface Runner {
        long run(Item item, Progress progress) throws Exception;
    }

    // Same setting for all, persisted with the batch.
    public boolean usePlatform = true;
    public String platformName = "";
    public long limitBytes;
    public String quality = "Balanced";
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

    /** Add one item; duplicate uri is refused, never queued twice. */
    public boolean add(Item item) {
        if (item == null || item.uri == null || item.uri.isEmpty()) {
            return false;
        }
        for (Item existing : items) {
            if (existing.uri.equals(item.uri)) return false;
        }
        items.add(item);
        return true;
    }

    /** Add many; returns {added, duplicatesSkipped}. */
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
        if (items.get(index).state == State.RUNNING) return false;
        items.remove(index);
        return true;
    }

    public int move(int index, int delta) {
        return Logic.moveInList(items, index, delta);
    }

    /** Legal transitions only; done is terminal (never redone). */
    public boolean setState(Item item, State next) {
        if (item == null || next == null) return false;
        State from = item.state;
        boolean ok;
        switch (from) {
            case WAITING:
                ok = next == State.RUNNING || next == State.FAILED
                    || next == State.CANCELLED;
                break;
            case RUNNING:
                ok = next == State.DONE || next == State.FAILED
                    || next == State.CANCELLED
                    || next == State.WAITING; // honest requeue
                break;
            case FAILED:
            case CANCELLED:
                ok = next == State.WAITING;   // retry
                break;
            default: // DONE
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
                            String outputUri, String pass) {
        if (outputBytes <= 0) return false; // verified bytes only
        if (!setState(item, State.DONE)) return false;
        item.outputBytes = outputBytes;
        item.outputUri = outputUri == null ? "" : outputUri;
        item.pass = pass == null ? "" : pass;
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

    /** Retry failed + cancelled; done and waiting untouched. */
    public int retryFailed() {
        int n = 0;
        for (Item item : items) {
            if (item.state == State.FAILED
                    || item.state == State.CANCELLED) {
                if (setState(item, State.WAITING)) n++;
            }
        }
        return n;
    }

    /** Cancel everything not done; returns how many settled. */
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
     * After app kill / phone restart: running items requeue
     * honestly (no verified output was saved for them), done
     * items keep their measured output and never run again.
     * Returns how many were requeued.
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
        for (Item item : items) if (item.state == state) n++;
        return n;
    }

    public boolean hasWaiting() { return count(State.WAITING) > 0; }
    public boolean hasFailed() {
        return count(State.FAILED) + count(State.CANCELLED) > 0;
    }
    public boolean allSettled() {
        return count(State.WAITING) == 0
            && count(State.RUNNING) == 0;
    }
    public boolean unfinished() {
        return hasWaiting() || count(State.RUNNING) > 0
            || hasFailed();
    }

    /** Total progress 0-100, duration-weighted, running item
     *  counted at its real percent. Failed/cancelled count as
     *  settled work so the bar can honestly reach 100. */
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

    /** Measured saved space: done items only, real bytes. */
    public long savedBytesMeasured() {
        long saved = 0;
        for (Item item : items) {
            if (item.state == State.DONE && item.outputBytes > 0) {
                saved += Math.max(0,
                    item.sizeBytes - item.outputBytes);
            }
        }
        return saved;
    }

    public long totalInputBytes() {
        long total = 0;
        for (Item item : items) total += Math.max(0, item.sizeBytes);
        return total;
    }

    public long totalEstimateBytes() {
        long total = 0;
        for (Item item : items) {
            if (item.estimateBytes > 0) total += item.estimateBytes;
        }
        return total;
    }

    /**
     * ETA estimate from real elapsed time and real work done.
     * -1 when there is not enough truth yet; the UI labels it
     * an estimate, never a promise.
     */
    public long etaMs(long nowMs) {
        if (startedAtMs <= 0 || nowMs <= startedAtMs) return -1;
        int pct = totalProgress();
        if (pct <= 0) return -1;
        if (pct >= 100) return 0;
        long elapsed = nowMs - startedAtMs;
        return elapsed * (100 - pct) / pct;
    }

    // ---- Gates: pause honestly, never fail the item ----

    public static final int LOW_BATTERY_PERCENT = 15;

    /**
     * Why the batch must pause before the next item, or null to
     * run. Thermal severe+ (API 29+ status, -1 unknown never
     * blocks), low battery only when the owner option is on and
     * not charging, low storage when free space cannot hold the
     * next output with the app's reserve.
     */
    public static String gateReason(int thermalStatus,
                                    int batteryPercent,
                                    boolean charging,
                                    boolean pauseOnLowBattery,
                                    long freeBytes,
                                    long nextOutputBytes) {
        if (Logic.thermalBlocksEncode(thermalStatus)) {
            return "Paused: phone is hot. Tap Resume when it "
                + "cools down.";
        }
        if (pauseOnLowBattery && !charging
                && batteryPercent >= 0
                && batteryPercent <= LOW_BATTERY_PERCENT) {
            return "Paused: battery is low (" + batteryPercent
                + "%). Plug in or tap Resume to continue anyway.";
        }
        if (nextOutputBytes > 0 && freeBytes >= 0
                && !Logic.hasFreeSpace(freeBytes, nextOutputBytes)) {
            return "Paused: not enough free space for the next "
                + "video. Free up space, then tap Resume.";
        }
        return null;
    }

    // ---- Persistence: one record per line, corrupt tolerant ----

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        Map<String, String> head = new LinkedHashMap<>();
        head.put("v", "1");
        head.put("usePlatform", String.valueOf(usePlatform));
        head.put("platform", platformName == null ? "" : platformName);
        head.put("limit", String.valueOf(limitBytes));
        head.put("quality", quality == null ? "Balanced" : quality);
        head.put("lowBattery", String.valueOf(pauseOnLowBattery));
        head.put("paused", String.valueOf(paused));
        head.put("pauseReason", pauseReason == null ? "" : pauseReason);
        head.put("startedAt", String.valueOf(startedAtMs));
        sb.append(Logic.encodeJobRecord(head));
        for (Item item : items) {
            Map<String, String> f = new LinkedHashMap<>();
            f.put("uri", item.uri);
            f.put("name", item.name);
            f.put("size", String.valueOf(item.sizeBytes));
            f.put("duration", String.valueOf(item.durationMs));
            f.put("w", String.valueOf(item.width));
            f.put("h", String.valueOf(item.height));
            f.put("fps", String.valueOf(item.fps));
            f.put("state", item.state.name());
            f.put("estimate", String.valueOf(item.estimateBytes));
            f.put("outputBytes", String.valueOf(item.outputBytes));
            f.put("outputUri", item.outputUri);
            f.put("pass", item.pass);
            f.put("error", item.error);
            f.put("override", item.overrideQuality);
            sb.append('\n').append(Logic.encodeJobRecord(f));
        }
        return sb.toString();
    }

    public static BatchEngine deserialize(String text) {
        BatchEngine engine = new BatchEngine();
        if (text == null || text.trim().isEmpty()) return engine;
        String[] lines = text.split("\n", -1);
        Map<String, String> head = Logic.decodeJobRecord(lines[0]);
        engine.usePlatform = !"false".equals(head.get("usePlatform"));
        engine.platformName = str(head, "platform");
        engine.limitBytes = num(head, "limit");
        String q = str(head, "quality");
        engine.quality = q.isEmpty() ? "Balanced" : q;
        engine.pauseOnLowBattery = !"false".equals(head.get("lowBattery"));
        engine.paused = "true".equals(head.get("paused"));
        engine.pauseReason = str(head, "pauseReason");
        engine.startedAtMs = num(head, "startedAt");
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            Map<String, String> f = Logic.decodeJobRecord(lines[i]);
            Item item = new Item();
            item.uri = str(f, "uri");
            if (item.uri.isEmpty()) continue; // corrupt row skipped
            item.name = str(f, "name");
            item.sizeBytes = num(f, "size");
            item.durationMs = num(f, "duration");
            item.width = (int) num(f, "w");
            item.height = (int) num(f, "h");
            item.fps = (int) num(f, "fps");
            item.state = State.from(str(f, "state"));
            item.estimateBytes = num(f, "estimate");
            if (item.estimateBytes == 0) item.estimateBytes = -1;
            item.outputBytes = num(f, "outputBytes");
            item.outputUri = str(f, "outputUri");
            item.pass = str(f, "pass");
            item.error = str(f, "error");
            item.overrideQuality = str(f, "override");
            // A done item without measured bytes is not truth:
            // it goes back to waiting instead of faking a result.
            if (item.state == State.DONE && item.outputBytes <= 0) {
                item.state = State.WAITING;
            }
            engine.add(item); // dedupe on restore too
        }
        return engine;
    }

    private static String str(Map<String, String> f, String key) {
        String v = f.get(key);
        return v == null ? "" : v;
    }

    private static long num(Map<String, String> f, String key) {
        try {
            String v = f.get(key);
            return v == null ? 0 : Long.parseLong(v);
        } catch (Exception e) {
            return 0;
        }
    }

    // ---- ToolEngine contract ----

    @Override public String toolId() { return "batch"; }

    @Override public Probe probe(Item item) {
        return new Probe(ToolRegistry.VIDEO, item.sizeBytes,
            item.durationMs, item.width, item.height);
    }

    @Override public Estimate estimate(Item item, Probe probe) {
        return item.estimateBytes > 0
            ? new Estimate(item.estimateBytes, "Batch estimate")
            : Estimate.unknown("Estimate unknown");
    }

    /**
     * Run one item through the runner (the app's one-at-a-time
     * queue). One bad file fails alone; the caller moves to the
     * next waiting item either way.
     */
    @Override public Item run(Item item, Progress progress)
            throws Exception {
        if (runner == null) {
            throw new IllegalStateException("Batch runner not set");
        }
        if (!markRunning(item)) return item;
        try {
            long out = runner.run(item, progress);
            if (cancelled || (progress != null
                    && progress.isCancelled())) {
                markCancelled(item);
            } else if (!markDone(item, out, item.outputUri,
                    item.pass)) {
                markFailed(item, "Output could not be verified.");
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

    @Override public Verification verify(Item item, Item output) {
        boolean ok = output != null
            && output.state == State.DONE
            && output.outputBytes > 0;
        return new Verification(ok,
            ok ? output.outputBytes : 0,
            "PASS".equals(output == null ? "" : output.pass)
                ? Boolean.TRUE
                : "Over limit".equals(output == null
                    ? "" : output.pass) ? Boolean.FALSE : null,
            ok ? "Measured saved file" : "Not verified");
    }
}
