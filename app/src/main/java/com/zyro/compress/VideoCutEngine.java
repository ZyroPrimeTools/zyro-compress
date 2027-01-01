package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 06: Video Cutter's own high-level engine.
 *
 * Two honest modes on the Step 28 ToolEngine contract:
 *  - Fast: stream copy (Engine.runLosslessTrim). No decode,
 *    no re-encode, original quality/HDR/rotation kept. The
 *    clip can only begin at a keyframe, so the engine probes
 *    the real keyframe start BEFORE the job and the screen
 *    shows it; the saved result note repeats the measured
 *    real start. Sparse keyframes are called out plainly.
 *  - Exact: re-encode at the exact times through Media3
 *    Transformer clipping, with official trim optimization
 *    tried first (experimentalSetTrimOptimizationEnabled:
 *    transcode as little as possible at the cut edge,
 *    transmux the rest; single-asset MP4, Media3 falls back
 *    to full export itself when segments cannot stitch, and
 *    ExportResult.optimizationResult says which happened).
 *    Source codec/resolution/fps/bitrate are preserved as
 *    closely as the phone encoder allows, HDR is kept when
 *    the source is HDR, AAC audio is copied untouched by
 *    the job path, so audio sync is preserved.
 *
 * Split-in-two and several ranges run as one pass of queued
 * jobs, each range its own verified output + history entry
 * through MainActivity's job queue / SaveVerify path.
 * Original is never overwritten; free space is checked by
 * the queue before starting.
 */
public final class VideoCutEngine
        implements ToolEngine<VideoCutEngine.Request,
            List<VideoCutEngine.Output>> {

    public static final int MODE_FAST = 0;
    public static final int MODE_EXACT = 1;

    public static final class Request {
        public final Store.VideoInfo info;
        public final long[][] ranges;   // {startMs,endMs} each
        public final int mode;
        public final List<File> outputs; // one temp file per range

        public Request(Store.VideoInfo info, long[][] ranges,
                       int mode, List<File> outputs) {
            this.info = info;
            this.ranges = ranges;
            this.mode = mode;
            this.outputs = outputs;
        }
    }

    public static final class Output {
        public final long startMs;
        public final long endMs;
        public final File file;
        public final long realStartMs; // Fast measured, else start
        public final String note;

        Output(long startMs, long endMs, File file,
               long realStartMs, String note) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.file = file;
            this.realStartMs = realStartMs;
            this.note = note == null ? "" : note;
        }
    }

    /** Keyframe truth around a requested start. */
    public static final class KeyframeProbe {
        public long requestedMs = -1;
        public long realStartMs = -1;  // keyframe at/before start
        public long nextKeyframeMs = -1;
        public boolean hasAudio;
        public boolean fastPossible;
        public String videoMime;
        public String audioMime;

        public boolean sparse() {
            return Logic.sparseKeyframes(realStartMs,
                nextKeyframeMs);
        }

        /** Plain line for the screen; never invents a start. */
        public String line() {
            if (!fastPossible) {
                return "Fast copy is not possible for this file "
                    + "type. Exact re-encode will be used and "
                    + "the result will say so.";
            }
            if (realStartMs < 0) {
                return "Fast copy starts at the nearest keyframe "
                    + "at or before your start.";
            }
            StringBuilder sb = new StringBuilder();
            sb.append("Fast copy real start ")
                .append(Logic.formatDuration(realStartMs));
            if (requestedMs > realStartMs) {
                sb.append(" (").append(Logic.formatDuration(
                    requestedMs - realStartMs))
                    .append(" before your start, nearest keyframe)");
            } else {
                sb.append(" (exactly your start)");
            }
            sb.append(". No re-encode, original quality kept.");
            if (sparse()) {
                sb.append(" Keyframes are far apart in this "
                    + "file, so Fast starts can move more. "
                    + "Use Exact for the precise moment.");
            }
            if (!hasAudio) sb.append(" This video has no audio.");
            return sb.toString();
        }
    }

    private final Context context;
    private final Engine engine;

    public VideoCutEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
    }

    public VideoCutEngine(Context context, Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared : new Engine(context);
    }

    @Override public String toolId() {
        return "videoCutter";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.VIDEO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.VIDEO, info.sizeBytes,
            info.durationMs, info.width, info.height);
    }

    @Override public Estimate estimate(Request input, Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        long est = Logic.cutEstimateBytes(input.info.sizeBytes,
            input.info.durationMs,
            Logic.cutRangesTotalMs(input.ranges));
        return est > 0
            ? new Estimate(est, "About "
                + Logic.formatBytes(est) + " for "
                + (input.ranges == null ? 0 : input.ranges.length)
                + " clip(s), estimate only.")
            : Estimate.unknown("Size estimate unknown.");
    }

    /**
     * Probe the real keyframe start for Fast mode by seeking
     * the extractor to the previous sync sample, the same
     * seek stream copy itself performs. Blocking; call off
     * the main thread.
     */
    public KeyframeProbe probeKeyframes(Uri uri, long startMs) {
        KeyframeProbe out = new KeyframeProbe();
        out.requestedMs = startMs;
        if (uri == null) return out;
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            int videoTrack = -1;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i;
                    out.videoMime = mime;
                } else if (mime.startsWith("audio/")
                        && out.audioMime == null) {
                    out.audioMime = mime;
                }
            }
            out.hasAudio = out.audioMime != null;
            out.fastPossible = videoTrack >= 0
                && Logic.losslessTrimMimeOk(out.videoMime,
                    out.audioMime);
            if (videoTrack < 0) return out;
            ex.selectTrack(videoTrack);
            ex.seekTo(Math.max(0, startMs) * 1000,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            long t = ex.getSampleTime();
            if (t >= 0) out.realStartMs = t / 1000;
            ex.seekTo(Math.max(0, startMs) * 1000,
                MediaExtractor.SEEK_TO_NEXT_SYNC);
            long n = ex.getSampleTime();
            if (n > startMs * 1000) out.nextKeyframeMs = n / 1000;
        } catch (Exception ignored) {
            // Unknown stays unknown; screen says so plainly.
        } finally {
            ex.release();
        }
        return out;
    }

    /**
     * Exact-mode job spec for one range: preserve source
     * codec family, resolution, fps and bitrate as closely
     * as possible; trim optimization tried; HDR kept.
     * AV1 source re-encodes to H.265/H.264 (no AV1 cut
     * promise), the result spec line shows the real codec.
     */
    public static Engine.JobSpec exactSpec(Store.VideoInfo info,
                                           long startMs, long endMs,
                                           boolean phoneH265) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.trimStartMs = startMs;
        spec.trimEndMs = endMs;
        spec.losslessTrim = false;
        spec.trimOptimization = true;
        spec.h265 = "video/hevc".equals(info.codec)
            || (phoneH265 && "video/av01".equals(info.codec));
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        spec.sourceFps = info.fps;
        spec.frameRate = 0; // keep original fps
        spec.hdrKeep = info.hdr;
        spec.vbr = true;    // quality mode for a cut
        spec.volumePercent = 100;
        spec.mute = false;
        // Source total bitrate minus a generous audio share;
        // unknown source bitrate falls back to High suggestion
        // at the source size, never Balanced-downscaled.
        int audioBps = info.audioCodec != null ? 192_000 : 0;
        spec.audioBitrate = Math.max(64_000, audioBps);
        if (info.bitrate > audioBps + 200_000) {
            spec.videoBitrate = info.bitrate - audioBps;
        } else {
            spec.videoBitrate = Logic.suggestedBitrate(
                Logic.shortSide(info.width, info.height) > 0
                    ? Logic.shortSide(info.width, info.height)
                    : 1080,
                info.fps > 0 ? info.fps : 30, spec.h265, "High");
        }
        return spec;
    }

    /** Fast-mode spec: stream copy, exact fallback in queue. */
    public static Engine.JobSpec fastSpec(Store.VideoInfo info,
                                          long startMs, long endMs) {
        Engine.JobSpec spec = exactSpec(info, startMs, endMs,
            Engine.hasH265Encoder());
        spec.losslessTrim = true;
        // Fallback re-encode is still an exact cut.
        spec.trimOptimization = true;
        return spec;
    }

    public Engine.JobSpec specFor(Store.VideoInfo info,
                                  long startMs, long endMs,
                                  int mode) {
        return mode == MODE_FAST
            ? fastSpec(info, startMs, endMs)
            : exactSpec(info, startMs, endMs,
                Engine.hasH265Encoder());
    }

    /**
     * Run every range in one pass, sequentially. The screen
     * normally queues each range as its own job so each gets
     * notification + SaveVerify + history; this run() is the
     * same engine work without the queue, for completeness
     * of the ToolEngine contract.
     */
    @Override public List<Output> run(Request input,
                                      Progress progress)
            throws Exception {
        if (input == null || input.info == null) {
            throw new Exception("No video loaded.");
        }
        String err = Logic.cutRangesError(input.ranges,
            input.info.durationMs);
        if (err != null) throw new Exception(err);
        if (input.outputs == null
                || input.outputs.size() != input.ranges.length) {
            throw new Exception("Output files are not ready.");
        }
        List<Output> out = new ArrayList<>();
        engine.beginJob();
        for (int i = 0; i < input.ranges.length; i++) {
            if (progress != null && progress.isCancelled()) {
                throw new Exception("Cancelled");
            }
            long start = input.ranges[i][0];
            long end = input.ranges[i][1];
            File tmp = input.outputs.get(i);
            final int index = i;
            Engine.ProgressListener listener = pct -> {
                if (progress != null) {
                    int total = (index * 100 + pct)
                        / input.ranges.length;
                    progress.onProgress(total,
                        "Cutting clip " + (index + 1) + " of "
                            + input.ranges.length);
                }
            };
            String note;
            long realStart = start;
            if (input.mode == MODE_FAST) {
                try {
                    engine.runLosslessTrim(input.info.uri,
                        start, end, tmp, listener);
                    realStart = engine.lastStreamCopyRealStartMs >= 0
                        ? engine.lastStreamCopyRealStartMs : start;
                    note = Logic.LOSSLESS_DONE_NOTE
                        + " Real start "
                        + Logic.formatDuration(realStart) + ".";
                } catch (Exception copyFailed) {
                    if (progress != null
                            && progress.isCancelled()) {
                        throw copyFailed;
                    }
                    engine.run(exactSpec(input.info, start, end,
                        Engine.hasH265Encoder()), tmp, listener);
                    note = Logic.LOSSLESS_FALLBACK_NOTE;
                }
            } else {
                engine.run(exactSpec(input.info, start, end,
                    Engine.hasH265Encoder()), tmp, listener);
                note = optimizationNote(
                    engine.lastOptimizationResult);
            }
            out.add(new Output(start, end, tmp, realStart, note));
        }
        return out;
    }

    /** Honest trim-optimization outcome line. */
    public static String optimizationNote(int result) {
        // ExportResult.OPTIMIZATION_SUCCEEDED = 1 in Media3;
        // compared by value so pure tests need no Android.
        if (result == 1) {
            return "Exact cut: only the cut edge was "
                + "re-encoded, the rest was copied "
                + "(trim optimization).";
        }
        if (result > 1) {
            return "Exact cut: full re-encode at your exact "
                + "times (trim optimization was not possible "
                + "for this file).";
        }
        return "Exact cut at your exact times.";
    }

    @Override public void cancel() {
        engine.cancel();
    }

    @Override public Verification verify(Request input,
                                         List<Output> output) {
        if (output == null || output.isEmpty()) {
            return new Verification(false, 0, null,
                "No clip was produced.");
        }
        long total = 0;
        for (Output o : output) {
            if (o == null || o.file == null
                    || o.file.length() <= 0) {
                return new Verification(false, total, null,
                    "A clip file was empty.");
            }
            total += o.file.length();
        }
        return new Verification(true, total, null,
            output.size() + " clip(s) measured.");
    }
}
