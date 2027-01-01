package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 04: Smart Scan's own high-level engine.
 *
 * Paged MediaStore scan through the Step 31 MediaRepository
 * (500 rows a page, QUERY_ARG_LIMIT/OFFSET on API 30+, no
 * total cap, background thread, cancellable, live progress),
 * columns size/duration/width/height/date/folder, codec read
 * lazily per visible row, realistic Balanced saving estimate
 * (labelled estimate, same numbers Batch shows), and
 * possible duplicates confirmed by a real partial hash
 * (head/middle/tail SHA-256) of same-size+duration
 * candidates only. It never changes or deletes a user file.
 */
public final class LibraryScanEngine
        implements ToolEngine<LibraryScanEngine.Request,
                              LibraryScanEngine.Result> {

    public static final class Request {
        public final boolean h265;
        public Request(boolean h265) { this.h265 = h265; }
    }

    public static final class Item {
        public Store.VideoInfo info;
        public String folder = "";
        public long dateMs;
        public long estimatedBytes = -1;
        public long savingBytes;
        /** Hash group id when a real duplicate match, else null. */
        public String duplicateGroup;
        public int duplicateCopies;
        /** Lazy codec mime, null until probed. */
        public volatile String codec;
        public volatile boolean codecProbed;

        public String key() { return info.uri.toString(); }
        public long bitrateBps() {
            return Logic.scanBitrateBps(info.sizeBytes,
                info.durationMs);
        }
    }

    public static final class Result {
        public final List<Item> items = new ArrayList<>();
        public long totalBytes;
        public long totalSavingBytes;
        public boolean complete;
        public boolean cancelled;
        /** Candidates that could not be read (deleted etc). */
        public int unreadable;
        public int duplicateGroups;
    }

    public interface Listener {
        void onFound(int found);
        void onStage(String stage);
    }

    private final Context context;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private volatile Listener listener;

    public LibraryScanEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override public String toolId() { return "scan"; }

    @Override public Probe probe(Request input) {
        return new Probe(ToolRegistry.VIDEO, 0, 0, 0, 0);
    }

    @Override public Estimate estimate(Request input, Probe p) {
        return Estimate.unknown(
            "Saving is estimated per video after the scan.");
    }

    @Override public void cancel() { cancelled.set(true); }
    public boolean isCancelled() { return cancelled.get(); }

    @Override public Result run(Request input,
                                Progress progress) {
        Result result = new Result();
        boolean h265 = input != null && input.h265;
        MediaRepository.LoadResult load =
            MediaRepository.loadKindEx(context,
                MediaRepository.KIND_VIDEO, row -> {
                    Item item = new Item();
                    long bps = Logic.scanBitrateBps(
                        row.sizeBytes, row.durationMs);
                    item.info = new Store.VideoInfo(row.uri,
                        row.name, row.sizeBytes, row.durationMs,
                        row.width, row.height,
                        (int) Math.min(Integer.MAX_VALUE, bps),
                        0, null, null, row.dateMs);
                    item.folder = row.bucket == null
                        ? "" : row.bucket;
                    item.dateMs = row.dateMs;
                    item.estimatedBytes = Logic.scanEstimateBytes(
                        row.sizeBytes, row.durationMs,
                        row.width, row.height, h265);
                    item.savingBytes = Logic.scanSavingBytes(
                        row.sizeBytes, row.durationMs,
                        row.width, row.height, h265);
                    result.items.add(item);
                    result.totalBytes += row.sizeBytes;
                    result.totalSavingBytes += item.savingBytes;
                }, () -> cancelled.get()
                    || (progress != null
                        && progress.isCancelled()),
                found -> {
                    if (listener != null) listener.onFound(found);
                    if (progress != null) {
                        progress.onProgress(-1,
                            "Scanning videos");
                    }
                });
        result.complete = load.complete;
        result.cancelled = load.cancelled || cancelled.get();
        if (!result.cancelled) {
            if (listener != null) {
                listener.onStage(
                    "Checking possible duplicates");
            }
            markDuplicates(result);
        }
        result.items.sort((x, y) -> {
            int c = Long.compare(y.info.sizeBytes,
                x.info.sizeBytes);
            return c != 0 ? c : x.info.name
                .compareToIgnoreCase(y.info.name);
        });
        return result;
    }

    /** Same size+duration candidates, then partial hash.
     *  Only hash-equal groups of 2+ are marked; unreadable
     *  candidates are counted, never shown as duplicates. */
    void markDuplicates(Result result) {
        Map<String, List<Item>> candidates = new HashMap<>();
        for (Item item : result.items) {
            String key = Logic.scanDuplicateKey(
                item.info.sizeBytes, item.info.durationMs);
            if (key != null) {
                candidates.computeIfAbsent(key,
                    k -> new ArrayList<>()).add(item);
            }
        }
        for (List<Item> group : candidates.values()) {
            if (group.size() < 2 || cancelled.get()) continue;
            Map<String, List<Item>> byHash = new HashMap<>();
            for (Item item : group) {
                if (cancelled.get()) break;
                String hash = partialHash(item.info.uri,
                    item.info.sizeBytes, item.info.durationMs);
                if (hash == null) {
                    result.unreadable++;
                    continue;
                }
                byHash.computeIfAbsent(hash,
                    k -> new ArrayList<>()).add(item);
            }
            for (Map.Entry<String, List<Item>> e
                    : byHash.entrySet()) {
                if (e.getValue().size() < 2) continue;
                result.duplicateGroups++;
                for (Item item : e.getValue()) {
                    item.duplicateGroup = e.getKey();
                    item.duplicateCopies = e.getValue().size();
                }
            }
        }
    }

    /** SHA-256 over size+duration+head/middle/tail samples.
     *  Null when the file cannot be read (deleted, revoked). */
    String partialHash(Uri uri, long sizeBytes,
                       long durationMs) {
        try (ParcelFileDescriptor pfd = context
                .getContentResolver()
                .openFileDescriptor(uri, "r")) {
            if (pfd == null) return null;
            MessageDigest digest =
                MessageDigest.getInstance("SHA-256");
            digest.update((sizeBytes + "|" + durationMs)
                .getBytes("UTF-8"));
            try (FileInputStream in =
                    new FileInputStream(pfd.getFileDescriptor())) {
                FileChannel channel = in.getChannel();
                byte[] buffer = new byte[32 * 1024];
                for (long[] part
                        : Logic.scanHashPlan(sizeBytes)) {
                    digest.update(("@" + part[0])
                        .getBytes("UTF-8"));
                    channel.position(part[0]);
                    long remaining = part[1];
                    while (remaining > 0) {
                        int want = (int) Math.min(
                            buffer.length, remaining);
                        int read = in.read(buffer, 0, want);
                        if (read <= 0) return null;
                        digest.update(buffer, 0, read);
                        remaining -= read;
                    }
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Lazy codec for one visible row; background only.
     *  Returns mime or null, cached on the item. */
    public String probeCodec(Item item) {
        if (item == null) return null;
        if (item.codecProbed) return item.codec;
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, item.info.uri,
                null);
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format =
                    extractor.getTrackFormat(i);
                String mime = format.getString(
                    MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    item.codec = mime;
                    break;
                }
            }
        } catch (Exception ignored) {
            item.codec = null;
        } finally {
            try { extractor.release(); } catch (Exception ignored) {}
            item.codecProbed = true;
        }
        return item.codec;
    }

    public static String codecLabel(String mime) {
        if (mime == null) return "";
        if (mime.contains("hevc")) return "H.265";
        if (mime.contains("avc")) return "H.264";
        if (mime.contains("av01")) return "AV1";
        if (mime.contains("vp9")) return "VP9";
        if (mime.contains("vp8")) return "VP8";
        if (mime.contains("mp4v")) return "MPEG-4";
        return mime.replace("video/", "").toUpperCase();
    }

    @Override public Verification verify(Request input,
                                         Result output) {
        boolean ok = output != null && !output.cancelled;
        return new Verification(ok,
            output == null ? 0 : output.totalBytes, null,
            output == null ? "No scan result."
                : output.items.size() + " videos, "
                    + Logic.formatBytes(output.totalBytes)
                    + " total, possible saving about "
                    + Logic.formatBytes(
                        output.totalSavingBytes)
                    + " (estimate).");
    }
}
