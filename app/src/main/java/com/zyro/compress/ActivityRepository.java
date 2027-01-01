package com.zyro.compress;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 27 Activity: the ONE source of truth for running,
 * waiting, failed and finished jobs from every tool, plus
 * the app-update notice. Before this, Activity read the
 * queue fields directly, finished jobs lived only in
 * Output Folder / a capped Notifications list, the saved
 * total hid negative results, and no filter existed.
 *
 * Pure Java (no Android imports) so run-tests.sh verifies
 * sections, canonical tool filter, signed saved total and
 * paging on the JVM. The screen converts live queue jobs
 * and history entries into Items and only renders; every
 * count, total and signature comes from here.
 */
public final class ActivityRepository {
    private ActivityRepository() {}

    public static final int RUNNING = 0;
    public static final int WAITING = 1;
    public static final int FAILED = 2;
    public static final int DONE = 3;

    /** Rows shown per section before "Show more". Hundreds
     *  of entries must never inflate hundreds of views. */
    public static final int PAGE_SIZE = 30;

    /** History keeps the newest 200 finished jobs
     *  (HistoryStore.MAX_ENTRIES); the saved total says so
     *  instead of claiming a lifetime number. */
    public static final int HISTORY_CAP = 200;

    public static final int FILE_UNKNOWN = 0;
    public static final int FILE_EXISTS = 1;
    public static final int FILE_MISSING = 2;

    /** One row in Activity, whatever tool made it. */
    public static final class Item {
        public final int section;
        /** Canonical tool name, same in every section. */
        public final String tool;
        public final String title;
        /** Status / error / note line, may be empty. */
        public final String detail;
        public final long timeMs;
        public final long inputBytes;
        public final long outputBytes;
        public final String outputUri;
        public final Boolean pass;
        /** Running only: 0-100 and ETA, -1 estimating. */
        public final int progress;
        public final long etaMs;
        /** Stable identity for signature / paging / probe. */
        public final String key;
        /** Done only: probed file state, set by the screen. */
        public int fileState = FILE_UNKNOWN;

        public Item(int section, String rawTool, String title,
                String detail, long timeMs, long inputBytes,
                long outputBytes, String outputUri, Boolean pass,
                int progress, long etaMs, String key) {
            this.section = section;
            this.title = title == null ? "" : title;
            this.tool = canonicalTool(rawTool, this.title);
            this.detail = detail == null ? "" : detail;
            this.timeMs = timeMs;
            this.inputBytes = inputBytes;
            this.outputBytes = outputBytes;
            this.outputUri = outputUri == null ? "" : outputUri;
            this.pass = pass;
            this.progress = Math.max(0, Math.min(100, progress));
            this.etaMs = etaMs;
            this.key = key == null ? "" : key;
        }

        /** Signed saving, only when both sides were really
         *  measured. Unknown input (0) never invents one. */
        public boolean savingKnown() {
            return inputBytes > 0 && outputBytes > 0;
        }
        public long savedBytes() {
            return savingKnown() ? inputBytes - outputBytes : 0;
        }
    }

    /** Canonical tool key for every section: internal job
     *  labels (Speed, Trim Audio, To GIF...) and history
     *  labels land on the same filter chip. The registry
     *  name "Video Converter" and the Output chip
     *  "Video to Audio" are one tool here. */
    public static String canonicalTool(String rawTool,
            String title) {
        String tool = rawTool == null ? "" : rawTool.trim();
        if ("Video Converter".equals(tool)) {
            return "Video to Audio";
        }
        String canonical = Logic.canonicalOutputChip(tool, title);
        return canonical == null || canonical.isEmpty()
            ? "Other" : canonical;
    }

    /** Immutable view of everything Activity shows. */
    public static final class Snapshot {
        public final List<Item> running;
        public final List<Item> waiting;
        public final List<Item> failed;
        public final List<Item> done;
        /** "All" first, then present tools in Output order,
         *  then any extra tool that really appears. */
        public final List<String> tools;
        public final Map<String, Integer> toolCounts;
        public final String filter;
        public final boolean queuePaused;
        public final String pauseReason;
        /** App-update notice line, empty when none. */
        public final String updateTitle;
        public final String updateBody;

        Snapshot(List<Item> running, List<Item> waiting,
                List<Item> failed, List<Item> done,
                List<String> tools,
                Map<String, Integer> toolCounts, String filter,
                boolean queuePaused, String pauseReason,
                String updateTitle, String updateBody) {
            this.running = running;
            this.waiting = waiting;
            this.failed = failed;
            this.done = done;
            this.tools = tools;
            this.toolCounts = toolCounts;
            this.filter = filter;
            this.queuePaused = queuePaused;
            this.pauseReason = pauseReason == null
                ? "" : pauseReason;
            this.updateTitle = updateTitle == null
                ? "" : updateTitle;
            this.updateBody = updateBody == null ? "" : updateBody;
        }

        public List<Item> section(int which) {
            switch (which) {
                case RUNNING: return running;
                case WAITING: return waiting;
                case FAILED: return failed;
                default: return done;
            }
        }
        public int total() {
            return running.size() + waiting.size()
                + failed.size() + done.size();
        }
        public boolean hasWork() {
            return !running.isEmpty() || !waiting.isEmpty()
                || !failed.isEmpty();
        }
        public boolean hasUpdate() {
            return !updateTitle.isEmpty();
        }
    }

    /**
     * Build the one snapshot. Sections keep their real
     * order (running, queue order, failed newest first as
     * stored, done newest first as stored); the tool
     * filter applies to every section the same way.
     */
    public static Snapshot build(Item running,
            List<Item> waiting, List<Item> failed,
            List<Item> done, String filter,
            boolean queuePaused, String pauseReason,
            String updateTitle, String updateBody) {
        List<Item> allRunning = new ArrayList<>();
        if (running != null) allRunning.add(running);
        List<Item> allWaiting = copy(waiting);
        List<Item> allFailed = copy(failed);
        List<Item> allDone = copy(done);

        Map<String, Integer> counts = new LinkedHashMap<>();
        countInto(counts, allRunning);
        countInto(counts, allWaiting);
        countInto(counts, allFailed);
        countInto(counts, allDone);

        List<String> tools = new ArrayList<>();
        tools.add("All");
        for (String known : Logic.OUTPUT_TOOL_FILTERS) {
            if (!"All".equals(known)
                    && counts.containsKey(known)
                    && !tools.contains(known)) {
                tools.add(known);
            }
        }
        for (String present : counts.keySet()) {
            if (!tools.contains(present)) tools.add(present);
        }

        String chosen = filter == null || filter.isEmpty()
                || !tools.contains(filter) ? "All" : filter;
        return new Snapshot(
            filtered(allRunning, chosen),
            filtered(allWaiting, chosen),
            filtered(allFailed, chosen),
            filtered(allDone, chosen),
            tools, counts, chosen, queuePaused, pauseReason,
            updateTitle, updateBody);
    }

    private static List<Item> copy(List<Item> in) {
        return in == null ? new ArrayList<>() : new ArrayList<>(in);
    }
    private static void countInto(Map<String, Integer> counts,
            List<Item> items) {
        for (Item item : items) {
            Integer n = counts.get(item.tool);
            counts.put(item.tool, n == null ? 1 : n + 1);
        }
    }
    private static List<Item> filtered(List<Item> items,
            String filter) {
        if ("All".equals(filter)) return items;
        List<Item> out = new ArrayList<>();
        for (Item item : items) {
            if (filter.equals(item.tool)) out.add(item);
        }
        return out;
    }

    // -------------------------------------------------- saved

    /** Signed measured total over finished jobs. Bigger
     *  outputs count negative, never hidden; entries with
     *  unknown input or output are excluded, not faked. */
    public static long totalSavedBytes(List<Item> done) {
        long total = 0;
        if (done != null) {
            for (Item item : done) total += item.savedBytes();
        }
        return total;
    }

    public static int savingKnownCount(List<Item> done) {
        int n = 0;
        if (done != null) {
            for (Item item : done) {
                if (item.savingKnown()) n++;
            }
        }
        return n;
    }

    /** Signed size words: "12.4 MB saved", "3.0 MB bigger",
     *  "No size change". Never a fake positive. */
    public static String savedLabel(long savedBytes) {
        if (savedBytes > 0) {
            return Logic.formatBytes(savedBytes) + " saved";
        }
        if (savedBytes < 0) {
            return Logic.formatBytes(-savedBytes) + " bigger";
        }
        return "No size change";
    }

    /** The total is over the kept history, said plainly. */
    public static String savedTotalLabel(List<Item> done) {
        int known = savingKnownCount(done);
        if (known == 0) return "No measured saving yet";
        return savedLabel(totalSavedBytes(done))
            + " in last " + HISTORY_CAP + " finished jobs";
    }

    /** One finished row: "100 MB to 40 MB, 60 MB saved". */
    public static String doneSizeLine(Item item) {
        if (item == null) return "";
        if (!item.savingKnown()) {
            return item.outputBytes > 0
                ? Logic.formatBytes(item.outputBytes)
                : "";
        }
        return Logic.formatBytes(item.inputBytes) + " to "
            + Logic.formatBytes(item.outputBytes) + ", "
            + savedLabel(item.savedBytes());
    }

    // -------------------------------------------------- paging

    /** Visible window of one section. */
    public static List<Item> page(List<Item> items,
            int shownCount) {
        if (items == null) return new ArrayList<>();
        int n = Math.max(0, Math.min(items.size(),
            shownCount));
        return new ArrayList<>(items.subList(0, n));
    }
    public static boolean hasMore(List<Item> items,
            int shownCount) {
        return items != null && shownCount < items.size();
    }
    public static int nextShown(int shownCount, int total) {
        return Math.min(Math.max(0, total),
            Math.max(PAGE_SIZE, shownCount) + PAGE_SIZE);
    }

    // -------------------------------------------------- labels

    public static String sectionTitle(int section, int count) {
        String name;
        switch (section) {
            case RUNNING: name = "Running"; break;
            case WAITING: name = "Waiting"; break;
            case FAILED: name = "Failed"; break;
            default: name = "Done"; break;
        }
        return count > 0 ? name + " \u00b7 " + count : name;
    }

    /** Time left is always labelled an estimate. */
    public static String etaLabel(long etaMs) {
        if (etaMs < 0) return "Estimating time left...";
        return Logic.etaLabel(etaMs) + " (estimate)";
    }

    public static String waitingLine(Item item, int index,
            boolean paused) {
        String place = Logic.queuePositionLabel(index);
        String size = item != null && item.inputBytes > 0
            ? " \u00b7 " + Logic.formatBytes(item.inputBytes)
            : "";
        return place + size + (paused ? " \u00b7 Paused" : "");
    }

    /** Deleted-output row words, file named plainly. */
    public static String missingLine(Item item) {
        String name = item == null || item.title.isEmpty()
            ? "This file" : item.title;
        return "File deleted or moved: " + name;
    }

    /**
     * Rebuild fingerprint: identities and state, not just
     * sizes, so a same-size swap, a changed error or a new
     * finished job all repaint Activity.
     */
    public static String signature(Snapshot snap,
            boolean jobRunning, int progress) {
        StringBuilder sb = new StringBuilder();
        sb.append(jobRunning).append('|').append(progress)
            .append('|').append(snap.queuePaused)
            .append('|').append(snap.updateTitle);
        appendSig(sb, snap.running);
        appendSig(sb, snap.waiting);
        appendSig(sb, snap.failed);
        appendSig(sb, snap.done);
        return sb.toString();
    }
    private static void appendSig(StringBuilder sb,
            List<Item> items) {
        sb.append('#').append(items.size());
        for (Item item : items) {
            sb.append('|').append(item.key)
                .append(':').append(item.detail)
                .append(':').append(item.fileState);
        }
    }
}
