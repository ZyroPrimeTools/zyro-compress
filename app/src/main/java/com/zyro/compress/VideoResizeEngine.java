package com.zyro.compress;

import android.content.Context;

import java.io.File;

/**
 * Step 10: Video Resize's own high-level engine.
 *
 * One planner truth (Logic Step 10) drives the visual size
 * cards, the live crop/pad preview, the estimate, the job
 * spec and the measured verify: display dimensions (rotation
 * already applied by Store.videoInfo), encoder-aligned exact
 * pixels, never upscale, aspect lock by default, and
 * Fit / Crop / Pad when a custom canvas changes the shape.
 * The encode itself is Media3 Presentation
 * (createForWidthAndHeight) in Engine: LAYOUT_SCALE_TO_FIT
 * for Fit/Pad (whole frame, bars on Pad), and
 * LAYOUT_SCALE_TO_FIT_WITH_CROP for Crop (exact canvas,
 * edges cut). Official: developer.android.com Presentation
 * API reference. Bitrate is scaled to the new pixel count
 * from the source video rate, so quality density is kept.
 * Codec family, fps and HDR are preserved as closely as
 * the phone allows; audio is AAC at the chosen rate.
 *
 * Exactness: the job spec carries exactDimensions, so
 * encoder fallback may change codec/decoder/audio but
 * never the stated pixels, and MainActivity measures the
 * output display dimensions before saving. A mismatch is
 * an honest failure, never a silently different size.
 * Queue/notification/SaveVerify/result/Output are shared;
 * 100% only after the saved MP4 is read back and measured.
 * Original never overwritten; free space is checked by the
 * queue against the real estimate. Image resize stays in
 * the Image tool (Step 24) and is untouched here.
 */
public final class VideoResizeEngine
        implements ToolEngine<VideoResizeEngine.Request,
            VideoResizeEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final int outWidth;
        public final int outHeight;
        public final int mode; // Logic.RESIZE_FIT/CROP/PAD
        public final int audioKbps;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, int outWidth,
                int outHeight, int mode, int audioKbps,
                File output) {
            this.info = info;
            this.outWidth = outWidth;
            this.outHeight = outHeight;
            this.mode = mode;
            this.audioKbps = audioKbps;
            this.output = output;
        }

        public String error() {
            if (info == null) return "No video loaded.";
            return Logic.resizePlanError(info.width,
                info.height, outWidth, outHeight,
                info.durationMs);
        }

        public int audioBps() {
            return info != null && info.audioCodec != null
                ? Math.max(64, audioKbps) * 1000 : 0;
        }

        public boolean h265() {
            return info != null
                && ("video/hevc".equals(info.codec)
                    || ("video/av01".equals(info.codec)
                        && !CompressVideoEngine.av1Offered()
                        && Engine.hasH265Encoder()));
        }

        public boolean av1() {
            return info != null
                && "video/av01".equals(info.codec)
                && CompressVideoEngine.av1Offered();
        }

        public int videoBitrate() {
            if (info == null) return 0;
            return Logic.resizeScaledBitrate(info.width,
                info.height, outWidth, outHeight,
                info.bitrate, audioBps(), info.fps,
                h265() || av1());
        }

        public long estimateBytes() {
            if (info == null) return -1;
            return Logic.resizeEstimateBytes(videoBitrate(),
                audioBps(), info.durationMs,
                info.audioCodec != null);
        }
    }

    public static final class Output {
        public final File file;
        public final int width;
        public final int height;
        public final String note;

        Output(File file, int width, int height, String note) {
            this.file = file;
            this.width = width;
            this.height = height;
            this.note = note == null ? "" : note;
        }
    }

    private final Engine engine;

    public VideoResizeEngine(Context context) {
        this.engine = new Engine(context);
    }

    public VideoResizeEngine(Context context, Engine shared) {
        this.engine = shared != null ? shared
            : new Engine(context);
    }

    @Override public String toolId() { return "resize"; }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.VIDEO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.VIDEO, info.sizeBytes,
            info.durationMs, info.width, info.height);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        long est = input.estimateBytes();
        return est > 0
            ? new Estimate(est, "About "
                + Logic.formatBytes(est) + " at exact "
                + input.outWidth + "x" + input.outHeight
                + ", estimate only.")
            : Estimate.unknown("Size estimate unknown.");
    }

    /** Job spec: exact Presentation canvas, pixel-scaled
     *  bitrate, source codec/fps/HDR preserved. */
    public static Engine.JobSpec specFor(Request req) {
        Store.VideoInfo info = req.info;
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.targetWidth = req.outWidth;
        spec.targetHeight = req.outHeight;
        spec.capShortSide = Logic.shortSide(req.outWidth,
            req.outHeight);
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        spec.sourceFps = info.fps;
        spec.resizeMode = req.mode;
        spec.exactDimensions = true;
        spec.cropToFit = req.mode == Logic.RESIZE_CROP;
        spec.h265 = req.h265();
        spec.av1 = req.av1();
        spec.hdrKeep = info.hdr && (spec.h265 || spec.av1);
        spec.hdrSdr = info.hdr && !spec.hdrKeep;
        spec.vbr = true; // quality mode
        spec.videoBitrate = req.videoBitrate();
        spec.audioBitrate = Math.max(64_000, req.audioBps());
        spec.mute = false;
        spec.volumePercent = 100;
        long est = req.estimateBytes();
        spec.expectedOutputBytes = Math.max(0, est);
        spec.resultNote = resultNote(req);
        return spec;
    }

    public static String resultNote(Request req) {
        String note = Logic.resizeResultNote(req.info.width,
            req.info.height, req.outWidth, req.outHeight,
            req.mode, req.info.rotation);
        if (req.info.hdr && !req.h265() && !req.av1()) {
            note += " HDR was tone-mapped to standard "
                + "colour for H.264.";
        } else if (req.info.hdr) {
            note += " HDR kept when this phone can edit HDR.";
        }
        if (req.info.audioCodec == null) {
            note += " This video has no audio.";
        }
        return note;
    }

    @Override public Output run(Request input,
            Progress progress) throws Exception {
        if (input == null || input.info == null) {
            throw new Exception("No video loaded.");
        }
        String err = input.error();
        if (err != null) throw new Exception(err);
        if (input.output == null) {
            throw new Exception("Output file is not ready.");
        }
        if (progress != null && progress.isCancelled()) {
            throw new Exception("Cancelled");
        }
        engine.beginJob();
        engine.run(specFor(input), input.output,
            pct -> {
                if (progress != null) {
                    progress.onProgress(pct, "Resizing");
                }
            });
        return new Output(input.output, input.outWidth,
            input.outHeight, resultNote(input));
    }

    @Override public void cancel() { engine.cancel(); }

    @Override public Verification verify(Request input,
            Output output) {
        if (output == null || output.file == null
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "The resized file was empty.");
        }
        // Display dimensions measured by the queue probe
        // before save; here the plan truth is carried so a
        // mismatch can never be reported as exact.
        return new Verification(true, output.file.length(),
            null, "Exact " + output.width + "x"
                + output.height + ", measured "
                + Logic.formatBytes(output.file.length())
                + ".");
    }
}
