package com.zyro.compress;

import android.content.Context;

import java.io.File;

/**
 * Step 08: Video Speed's own high-level engine.
 *
 * Whole video or ramp (only a selected part changes, the
 * rest stays 1x) as real segments before/part/after on the
 * current Media3 speed API: EditedMediaItem.setSpeed(
 * SpeedParameters(segment SpeedProvider, maintainPitch=true))
 * in Engine, so audio and video stay in sync across segment
 * boundaries and pitch stays natural (Sonic underneath).
 * No separate concat, so no join gaps.
 *
 * Honesty: below 1x frames repeat unless the source fps is
 * high enough (Logic.speedFpsLine shows source fps and
 * effective unique motion fps); no-audio and very short
 * clips get clear messages; mute is real remove-audio.
 * Source codec/resolution/fps/bitrate preserved as closely
 * as the encoder allows, HDR kept. Queue/notification/
 * SaveVerify/result/Output are the shared ones; 100% only
 * after the saved MP4 is read back and measured.
 * Original never overwritten; free space checked by queue
 * against the real estimate (0.1x can be ~10x longer).
 */
public final class VideoSpeedEngine
        implements ToolEngine<VideoSpeedEngine.Request,
            VideoSpeedEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final float speed;
        public final boolean ramp;
        public final long partStartMs;
        public final long partEndMs;
        public final boolean mute;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, float speed,
                boolean ramp, long partStartMs, long partEndMs,
                boolean mute, File output) {
            this.info = info;
            this.speed = Logic.clampSpeed(speed);
            this.ramp = ramp;
            this.partStartMs = partStartMs;
            this.partEndMs = partEndMs;
            this.mute = mute;
            this.output = output;
        }

        public long[][] segments() {
            return Logic.speedSegments(
                info == null ? 0 : info.durationMs,
                speed, ramp, partStartMs, partEndMs);
        }

        public long outputDurationMs() {
            return Logic.speedOutputDurationMs(segments());
        }

        public String error() {
            if (info == null) return "No video loaded.";
            return Logic.speedPlanError(info.durationMs, speed,
                ramp, partStartMs, partEndMs, mute);
        }
    }

    public static final class Output {
        public final File file;
        public final long outputDurationMs;
        public final String note;

        Output(File file, long outputDurationMs, String note) {
            this.file = file;
            this.outputDurationMs = outputDurationMs;
            this.note = note == null ? "" : note;
        }
    }

    private final Context context;
    private final Engine engine;

    public VideoSpeedEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
    }

    public VideoSpeedEngine(Context context, Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared : new Engine(context);
    }

    @Override public String toolId() { return "videoSpeed"; }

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
        Engine.JobSpec spec = specFor(input,
            Engine.hasH265Encoder());
        long est = Logic.speedEstimateBytes(spec.videoBitrate,
            spec.audioBitrate, input.outputDurationMs(),
            input.mute || input.info.audioCodec == null);
        return est > 0
            ? new Estimate(est, "About "
                + Logic.formatBytes(est) + ", new length "
                + Logic.formatDuration(input.outputDurationMs())
                + ", estimate only.")
            : Estimate.unknown("Size estimate unknown.");
    }

    /**
     * Job spec preserving source quality: codec family,
     * resolution, fps and bitrate as closely as possible.
     * Ramp segments ride on spec.speedSegments; spec.speed
     * carries the chosen value for labels/fallback maths.
     */
    public static Engine.JobSpec specFor(Request req,
            boolean phoneH265) {
        Store.VideoInfo info = req.info;
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.speed = req.speed;
        spec.speedSegments = req.segments();
        spec.mute = req.mute && info.audioCodec != null;
        spec.volumePercent = 100;
        spec.h265 = "video/hevc".equals(info.codec)
            || (phoneH265 && "video/av01".equals(info.codec));
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        spec.sourceFps = info.fps;
        // Keep source fps, capped at 60 when speeding up
        // would demand an absurd rate (240fps at 4x);
        // honesty line explains repeated/dropped frames.
        spec.frameRate = Logic.speedFrameRateCap(info.fps,
            req.speed);
        spec.hdrKeep = info.hdr;
        spec.vbr = true;    // quality mode
        int audioBps = info.audioCodec != null && !spec.mute
            ? 192_000 : 0;
        spec.audioBitrate = Math.max(64_000, audioBps);
        if (info.bitrate > audioBps + 200_000) {
            spec.videoBitrate = info.bitrate - audioBps;
        } else {
            spec.videoBitrate = Logic.suggestedBitrate(
                Logic.shortSide(info.width, info.height) > 0
                    ? Logic.shortSide(info.width, info.height)
                    : 1080,
                info.fps > 0 ? info.fps : 30, spec.h265,
                "High");
        }
        long est = Logic.speedEstimateBytes(spec.videoBitrate,
            spec.audioBitrate, req.outputDurationMs(),
            spec.mute || info.audioCodec == null);
        spec.expectedOutputBytes = Math.max(0, est);
        return spec;
    }

    /** Plain result note: what really changed. */
    public static String resultNote(Request req) {
        StringBuilder sb = new StringBuilder();
        if (req.ramp) {
            sb.append("Only ")
                .append(Logic.formatDuration(req.partStartMs))
                .append(" to ")
                .append(Logic.formatDuration(req.partEndMs))
                .append(" plays at ")
                .append(Logic.speedLabel(req.speed))
                .append("; the rest stays 1x. ");
        } else {
            sb.append("Whole video at ")
                .append(Logic.speedLabel(req.speed))
                .append(". ");
        }
        sb.append("New length about ")
            .append(Logic.formatDuration(
                req.outputDurationMs()))
            .append(". ");
        if (req.info.audioCodec == null) {
            sb.append("This video has no audio. ");
        } else if (req.mute) {
            sb.append("Sound removed. ");
        } else {
            sb.append("Audio pitch kept natural. ");
        }
        sb.append(Logic.speedFpsLine(req.info.fps, req.speed,
            req.ramp));
        if (Logic.speedFrameRateCap(req.info.fps,
                req.speed) > 0) {
            sb.append(" Output frame rate is capped at "
                + "60 fps.");
        }
        return sb.toString();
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
        engine.run(specFor(input, Engine.hasH265Encoder()),
            input.output,
            pct -> {
                if (progress != null) {
                    progress.onProgress(pct,
                        "Changing speed");
                }
            });
        return new Output(input.output,
            input.outputDurationMs(), resultNote(input));
    }

    @Override public void cancel() { engine.cancel(); }

    @Override public Verification verify(Request input,
            Output output) {
        if (output == null || output.file == null
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "The speed file was empty.");
        }
        return new Verification(true, output.file.length(),
            null, "Measured "
                + Logic.formatBytes(output.file.length())
                + ", new length about "
                + Logic.formatDuration(
                    output.outputDurationMs) + ".");
    }
}
