package com.zyro.compress;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;

import java.io.File;

/**
 * Step 01: Compress Video's own high-level engine.
 *
 * It implements the Step 28 ToolEngine contract
 * (probe / estimate / run / cancel / verify) on top of the
 * proven shared pieces, it does not duplicate them:
 *  - probe: Store.videoInfo truth (size, duration, codec,
 *    bitrate, fps, rotation, HDR, audio/subtitle tracks)
 *  - planner: Logic.planEncode (bitrate budget = target minus
 *    audio minus container overhead, resolution/fps chosen
 *    from bits-per-pixel, encoder-floor clamp)
 *  - run: Engine (Media3 Transformer, hardware encoder,
 *    CodecDB Lite; full CodecDB only when Media3 1.12 is
 *    stable, not RC) with calibration + measured correction
 *    retries driven by MainActivity's job queue
 *  - verify: measured bytes only. Exact-size mode never
 *    saves a file above the limit; quality mode never claims
 *    savings it did not measure.
 *
 * Quality mode encodes VBR, exact/platform target mode CBR.
 * H.265 only when the phone has the encoder; AV1 only when a
 * hardware AV1 encoder exists. HDR can be kept or tone-mapped
 * to SDR. Difficult files fall back to the software decoder
 * through the existing fallback steps.
 */
public final class CompressVideoEngine
        implements ToolEngine<CompressVideoEngine.Request, File> {

    /** One compress request: probed input + chosen plan. */
    public static final class Request {
        public final Store.VideoInfo info;
        public final Engine.JobSpec spec;
        public final Long targetBytes;   // null = quality mode
        public final File output;

        public Request(Store.VideoInfo info, Engine.JobSpec spec,
                       Long targetBytes, File output) {
            this.info = info;
            this.spec = spec;
            this.targetBytes = targetBytes;
            this.output = output;
        }

        public boolean exactMode() {
            return spec != null && spec.exactLimit
                && targetBytes != null;
        }
    }

    /** Rich probe the screen and planner read. */
    public static final class VideoProbe {
        public long sizeBytes;
        public long durationMs;
        public int width;
        public int height;
        public int bitrate;
        public int fps;
        public int rotation;
        public boolean hdr;
        public String codec;
        public String audioCodec;
        public int audioTracks;
        public int subtitleTracks;

        public boolean hasAudio() {
            return audioTracks > 0 || audioCodec != null;
        }

        public String summaryLine() {
            StringBuilder sb = new StringBuilder();
            sb.append(Logic.formatBytes(sizeBytes));
            if (width > 0 && height > 0) {
                sb.append(" · ").append(width).append('x')
                    .append(height);
            }
            if (fps > 0) sb.append(" · ").append(fps).append("fps");
            if (codec != null) {
                sb.append(" · ").append(Logic.codecLabel(codec));
            }
            if (hdr) sb.append(" · HDR");
            if (rotation != 0) {
                sb.append(" · ").append(rotation).append('°');
            }
            sb.append(hasAudio() ? " · audio" : " · no audio");
            return sb.toString();
        }
    }

    private final Context context;
    private final Engine engine;

    public CompressVideoEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
    }

    /** Wrap the activity's shared Engine so cancel reaches the
     *  same Transformer the job queue is driving. */
    public CompressVideoEngine(Context context, Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared : new Engine(context);
    }

    @Override public String toolId() {
        return "compressVideo";
    }

    public static VideoProbe probeInfo(Store.VideoInfo info) {
        VideoProbe p = new VideoProbe();
        if (info == null) return p;
        p.sizeBytes = info.sizeBytes;
        p.durationMs = info.durationMs;
        p.width = info.width;
        p.height = info.height;
        p.bitrate = info.bitrate;
        p.fps = info.fps;
        p.rotation = info.rotation;
        p.hdr = info.hdr;
        p.codec = info.codec;
        p.audioCodec = info.audioCodec;
        p.audioTracks = info.audioTracks;
        p.subtitleTracks = info.subtitleTracks;
        return p;
    }

    @Override public Probe probe(Request input) {
        VideoProbe p = probeInfo(input == null ? null : input.info);
        return new Probe(ToolRegistry.VIDEO, p.sizeBytes,
            p.durationMs, p.width, p.height);
    }

    /** Probe a Uri from storage (Manager/player seeded entry). */
    public VideoProbe probeUri(Uri uri) {
        return probeInfo(Store.videoInfo(context, uri));
    }

    /**
     * Target plan through the shared planner. The budget split
     * (overhead / audio / video) is Logic.bitrateBudget; the
     * resolution and fps step-down is Logic.planEncode.
     */
    public Logic.TargetPlan planTarget(long targetBytes,
            Store.VideoInfo info, int chosenAudioBps, boolean muted,
            int chosenCap, int fps, boolean h265) {
        return Logic.planEncode(targetBytes, info.durationMs,
            chosenAudioBps, muted, info.width, info.height,
            chosenCap, fps, h265);
    }

    @Override public Estimate estimate(Request input, Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        Store.VideoInfo info = input.info;
        if (input.targetBytes != null) {
            Logic.TargetPlan plan = planTarget(input.targetBytes,
                info, input.spec.mute ? 0 : input.spec.audioBitrate,
                input.spec.mute, input.spec.capShortSide,
                input.spec.frameRate, input.spec.h265);
            if (!plan.feasible) {
                return new Estimate(plan.estimateBytes,
                    "Smallest possible is about "
                        + Logic.formatBytes(plan.estimateBytes)
                        + ". Smallest sensible target is "
                        + Logic.smallestSensibleMb(
                            plan.minEstimateBytes) + " MB.");
            }
            return new Estimate(plan.estimateBytes,
                plan.outWidth + "x" + plan.outHeight + " · "
                    + plan.outFps + "fps");
        }
        long est = Logic.estimateBytes(input.spec.videoBitrate,
            input.spec.mute ? 0 : input.spec.audioBitrate,
            info.durationMs);
        return est > 0
            ? new Estimate(est, "Quality mode estimate.")
            : Estimate.unknown("Estimate unknown.");
    }

    /**
     * Single encode through Engine. Calibration, fallback steps,
     * measured correction retries, queue, notification and
     * save-and-verify are driven by MainActivity's job path,
     * which calls this engine's verify() before saving.
     */
    @Override public File run(Request input, Progress progress)
            throws Exception {
        if (input == null || input.spec == null
                || input.output == null) {
            throw new Exception("No video loaded.");
        }
        if (progress != null && progress.isCancelled()) {
            throw new Exception("Cancelled");
        }
        engine.beginJob();
        File out = engine.run(input.spec, input.output,
            pct -> {
                if (progress != null) {
                    progress.onProgress(pct, "Compressing");
                }
            });
        if (progress != null && progress.isCancelled()) {
            // Cancel leaves no broken file behind.
            if (out != null) out.delete();
            throw new Exception("Cancelled");
        }
        return out;
    }

    @Override public void cancel() {
        engine.cancel();
    }

    /**
     * Measured verify. Exact mode: over the limit is a fail,
     * never a saved over-limit file and never a fake PASS.
     * Quality mode: pass only means truly smaller; a result
     * that is not smaller says so honestly.
     */
    @Override public Verification verify(Request input, File output) {
        long actual = output == null ? 0 : output.length();
        if (actual <= 0) {
            return new Verification(false, 0, Boolean.FALSE,
                "Output file was empty.");
        }
        if (input != null && input.exactMode()) {
            boolean kept = Logic.exactLimitKept(actual,
                input.targetBytes);
            return new Verification(kept, actual,
                kept ? Boolean.TRUE : Boolean.FALSE,
                kept ? "Measured file is inside the limit."
                    : Logic.exactFailMessage(actual,
                        input.targetBytes));
        }
        if (input != null && input.targetBytes != null) {
            boolean pass = Logic.isPass(actual, input.targetBytes);
            return new Verification(true, actual, pass,
                pass ? "Measured file is inside the limit."
                    : "Still over the limit after measured "
                        + "retries; this is the smallest file "
                        + "this phone made.");
        }
        long inputBytes = input == null || input.info == null
            ? 0 : input.info.sizeBytes;
        boolean smaller = inputBytes > 0 && actual < inputBytes;
        return new Verification(true, actual,
            smaller ? Boolean.TRUE : Boolean.FALSE,
            smaller ? "Measured file is smaller."
                : "Output is not smaller than the original. "
                    + "It was already small at this quality.");
    }

    // -------------------------------------------------- device gates

    public static boolean av1Offered() {
        return Logic.av1Offered(Build.VERSION.SDK_INT,
            Engine.hasAv1HardwareEncoder());
    }

    public static boolean h265Offered() {
        return Engine.hasH265Encoder();
    }

    /** Current thermal status, 0 when the API is unavailable. */
    public static int thermalStatus(Context context) {
        if (Build.VERSION.SDK_INT < 29 || context == null) return 0;
        try {
            PowerManager pm = (PowerManager) context
                .getSystemService(Context.POWER_SERVICE);
            return pm == null ? 0 : pm.getCurrentThermalStatus();
        } catch (Exception e) {
            return 0;
        }
    }

    /** Free bytes on the cache volume the encode writes to. */
    public static long freeBytes(Context context) {
        try {
            return new android.os.StatFs(context.getCacheDir()
                .getAbsolutePath()).getAvailableBytes();
        } catch (Exception e) {
            return -1;
        }
    }

    public static boolean hasFreeSpace(Context context,
                                       long expectedBytes) {
        long free = freeBytes(context);
        return free < 0 || Logic.hasFreeSpace(free, expectedBytes);
    }
}
