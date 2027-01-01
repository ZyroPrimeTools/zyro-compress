package com.zyro.compress;

import android.content.Context;

import java.io.File;

/**
 * Step 03: Custom's own high-level engine.
 *
 * Decimal SI target (1 MB = 1,000,000 bytes, 1 GB =
 * 1,000,000,000 bytes, labelled with the exact byte count),
 * bitrate budget + resolution/fps plan through the Compress
 * Video planner, calibration sample, then MainActivity's
 * bounded measured correction loop keeps the best result
 * under the target. A measured file above the target is
 * never saved, and a file is never padded just to reach
 * the target: under is honest, over fails honestly.
 *
 * Target bigger than the source is already smaller: the
 * honest paths are share unchanged or save a copy; encoding
 * again only happens when the user insists, with a clear
 * note that it adds no quality and never pads.
 */
public final class ExactSizeEngine
        implements ToolEngine<ExactSizeEngine.Request, File> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final Engine.JobSpec spec;
        public final long targetBytes;
        public final File output;
        public final boolean forceEncode;

        public Request(Store.VideoInfo info, Engine.JobSpec spec,
                       long targetBytes, File output,
                       boolean forceEncode) {
            this.info = info;
            this.spec = spec;
            this.targetBytes = targetBytes;
            this.output = output;
            this.forceEncode = forceEncode;
        }
    }

    /** Pre-encode verdict the Custom screen renders. */
    public static final class Assessment {
        public int state;
        public Logic.TargetPlan plan;
        public String qualityLevel = "Poor";
        public long smallestSensibleMb = 1;
        public String line = "";
    }

    private final CompressVideoEngine compress;

    public ExactSizeEngine(Context context, Engine shared) {
        this.compress = new CompressVideoEngine(context, shared);
    }

    @Override public String toolId() {
        return "custom";
    }

    public Logic.TargetPlan planFor(Store.VideoInfo info,
            long targetBytes, int audioBps, boolean muted,
            int cap, int fps, boolean h265) {
        return compress.planTarget(targetBytes, info, audioBps,
            muted, cap, fps, h265);
    }

    public Assessment assess(Store.VideoInfo info,
            long targetBytes, int audioBps, boolean muted,
            int cap, int fps, boolean h265) {
        Assessment a = new Assessment();
        a.plan = info == null || targetBytes <= 0 ? null
            : planFor(info, targetBytes, audioBps, muted, cap,
                fps, h265);
        boolean feasible = a.plan != null && a.plan.feasible;
        a.state = Logic.customAssess(
            info == null ? 0 : info.sizeBytes, targetBytes,
            feasible);
        a.qualityLevel = Logic.exactQualityLevel(a.plan, h265);
        if (a.plan != null) {
            a.smallestSensibleMb = Logic.smallestSensibleMb(
                a.plan.minEstimateBytes);
        }
        if (a.state == Logic.CUSTOM_INVALID) {
            a.line = "Enter a target size first. "
                + "1 MB = 1,000,000 bytes.";
        } else if (a.state == Logic.CUSTOM_ALREADY_SMALLER) {
            a.line = "Already smaller than "
                + Logic.exactTargetLabel(targetBytes)
                + ". Share it unchanged or save a copy. "
                + "Encoding again adds no quality and the file "
                + "is never padded to reach the target.";
        } else if (a.state == Logic.CUSTOM_TOO_SMALL) {
            a.line = "Too small for this length. Smallest "
                + "sensible target is about "
                + a.smallestSensibleMb + " MB.";
        } else {
            a.line = "Expected " + a.plan.outWidth + "x"
                + a.plan.outHeight + " at " + a.plan.outFps
                + "fps, quality " + a.qualityLevel
                + ". Saved file is measured and never above "
                + Logic.exactTargetLabel(targetBytes) + ".";
        }
        return a;
    }

    @Override public Probe probe(Request input) {
        return compress.probe(new CompressVideoEngine.Request(
            input == null ? null : input.info,
            input == null ? null : input.spec,
            input == null ? null : input.targetBytes,
            input == null ? null : input.output));
    }

    @Override public Estimate estimate(Request input,
                                       Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        Assessment a = assess(input.info, input.targetBytes,
            input.spec == null || input.spec.mute ? 0
                : input.spec.audioBitrate,
            input.spec != null && input.spec.mute,
            input.spec == null ? 0 : input.spec.capShortSide,
            input.spec == null ? 30 : input.spec.frameRate,
            input.spec != null
                && (input.spec.h265 || input.spec.av1));
        if (a.state == Logic.CUSTOM_ALREADY_SMALLER) {
            return new Estimate(input.info.sizeBytes, a.line);
        }
        if (a.plan == null) return Estimate.unknown(a.line);
        return new Estimate(a.plan.estimateBytes, a.line);
    }

    @Override public File run(Request input, Progress progress)
            throws Exception {
        if (input == null || input.targetBytes <= 0) {
            throw new Exception("Enter a target size first.");
        }
        if (input.info != null && input.info.sizeBytes > 0
                && input.info.sizeBytes <= input.targetBytes
                && !input.forceEncode) {
            throw new Exception("Already smaller than "
                + Logic.exactTargetLabel(input.targetBytes)
                + ". Share unchanged or save a copy instead; "
                + "the file is never padded.");
        }
        return compress.run(new CompressVideoEngine.Request(
            input.info, input.spec, input.targetBytes,
            input.output), progress);
    }

    @Override public void cancel() {
        compress.cancel();
    }

    /** Measured verify: above target never saves, under is
     *  honest and never padded up to the target. */
    @Override public Verification verify(Request input,
                                         File output) {
        long actual = output == null ? 0 : output.length();
        if (actual <= 0 || input == null
                || input.targetBytes <= 0) {
            return new Verification(false, 0, Boolean.FALSE,
                "Output file was empty.");
        }
        boolean kept = Logic.exactLimitKept(actual,
            input.targetBytes);
        return new Verification(kept, actual,
            kept ? Boolean.TRUE : Boolean.FALSE,
            kept ? "Measured " + Logic.formatBytes(actual)
                    + " inside " + Logic.exactTargetLabel(
                        input.targetBytes)
                    + ". Never padded to reach the target."
                : Logic.exactFailMessage(actual,
                    input.targetBytes));
    }
}
