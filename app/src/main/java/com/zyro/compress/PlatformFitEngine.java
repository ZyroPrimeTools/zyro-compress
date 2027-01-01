package com.zyro.compress;

import android.content.Context;

import java.io.File;

/**
 * Step 02: Platform's own high-level engine.
 *
 * One data table (Logic.PLATFORMS: max bytes, max duration,
 * aspect advice, official source link, last-checked date;
 * unverified values are marked, never invented) plus the
 * Compress Video planner. Size AND duration are checked
 * before encoding; too-long offers trim or split into parts;
 * the encode aims slightly below the limit, then MainActivity
 * measures and corrects (up to 5 retries). PASS is measured
 * size + duration only, OVER is honest.
 */
public final class PlatformFitEngine
        implements ToolEngine<PlatformFitEngine.Request, File> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final Logic.Platform platform;
        public final Engine.JobSpec spec;
        public final File output;

        public Request(Store.VideoInfo info,
                       Logic.Platform platform,
                       Engine.JobSpec spec, File output) {
            this.info = info;
            this.platform = platform;
            this.spec = spec;
            this.output = output;
        }
    }

    /** Pre-encode verdict the screen renders. */
    public static final class Assessment {
        public int state;
        public Logic.TargetPlan plan;
        public long aimBytes;
        public long[][] splitRanges = new long[0][];
        public String line = "";
    }

    private final CompressVideoEngine compress;

    public PlatformFitEngine(Context context, Engine shared) {
        this.compress = new CompressVideoEngine(context, shared);
    }

    @Override public String toolId() {
        return "platform";
    }

    public Logic.Platform[] targets() {
        return Logic.PLATFORMS;
    }

    /** Plan at the aim bytes through the Compress planner. */
    public Logic.TargetPlan planFor(Store.VideoInfo info,
            Logic.Platform platform, int audioBps, boolean muted,
            int cap, int fps, boolean h265) {
        return compress.planTarget(
            Logic.platformAimBytes(platform), info, audioBps,
            muted, cap, fps, h265);
    }

    public Assessment assess(Store.VideoInfo info,
            Logic.Platform platform, int audioBps, boolean muted,
            int cap, int fps, boolean h265) {
        Assessment a = new Assessment();
        a.aimBytes = Logic.platformAimBytes(platform);
        a.plan = info == null ? null
            : planFor(info, platform, audioBps, muted, cap,
                fps, h265);
        boolean feasible = a.plan != null && a.plan.feasible;
        a.state = Logic.platformAssess(
            info == null ? 0 : info.sizeBytes,
            info == null ? 0 : info.durationMs,
            platform, feasible);
        if (a.state == Logic.PLATFORM_TOO_LONG
                && info != null) {
            a.splitRanges = Logic.platformSplitRanges(
                info.durationMs, platform.maxDurationMs);
        }
        a.line = Logic.platformAssessLine(a.state, platform,
            info == null ? 0 : info.sizeBytes,
            info == null ? 0 : info.durationMs);
        return a;
    }

    @Override public Probe probe(Request input) {
        return compress.probe(new CompressVideoEngine.Request(
            input == null ? null : input.info,
            input == null ? null : input.spec,
            input == null || input.platform == null ? null
                : input.platform.limitBytes(),
            input == null ? null : input.output));
    }

    @Override public Estimate estimate(Request input,
                                       Probe probe) {
        if (input == null || input.info == null
                || input.platform == null) {
            return Estimate.unknown("No video loaded.");
        }
        Assessment a = assess(input.info, input.platform,
            input.spec == null || input.spec.mute ? 0
                : input.spec.audioBitrate,
            input.spec != null && input.spec.mute,
            input.spec == null ? 0 : input.spec.capShortSide,
            input.spec == null ? 30 : input.spec.frameRate,
            input.spec != null && input.spec.h265);
        if (a.state == Logic.PLATFORM_FITS_ALREADY) {
            return new Estimate(input.info.sizeBytes, a.line);
        }
        if (a.plan == null) {
            return Estimate.unknown(a.line);
        }
        return new Estimate(a.plan.estimateBytes, a.line);
    }

    @Override public File run(Request input, Progress progress)
            throws Exception {
        if (input == null || input.platform == null) {
            throw new Exception("Pick a platform first.");
        }
        if (input.info != null && Logic.platformTooLong(
                input.info.durationMs, input.platform)
                && (input.spec == null
                    || input.spec.trimEndMs <= 0
                    || input.spec.trimEndMs
                        - input.spec.trimStartMs
                        > input.platform.maxDurationMs)) {
            throw new Exception(Logic.platformAssessLine(
                Logic.PLATFORM_TOO_LONG, input.platform,
                input.info.sizeBytes, input.info.durationMs));
        }
        return compress.run(new CompressVideoEngine.Request(
            input.info, input.spec,
            input.platform.limitBytes(), input.output),
            progress);
    }

    @Override public void cancel() {
        compress.cancel();
    }

    /** Measured PASS/OVER on size and duration. */
    @Override public Verification verify(Request input,
                                         File output) {
        long actual = output == null ? 0 : output.length();
        if (actual <= 0 || input == null
                || input.platform == null) {
            return new Verification(false, 0, Boolean.FALSE,
                "Output file was empty.");
        }
        long outDuration = input.info == null ? 0
            : input.info.durationMs;
        if (input.spec != null && input.spec.trimEndMs > 0) {
            outDuration = input.spec.trimEndMs
                - input.spec.trimStartMs;
        }
        boolean pass = Logic.platformPass(actual, outDuration,
            input.platform);
        return new Verification(true, actual, pass,
            pass ? "PASS: measured " + Logic.formatBytes(actual)
                    + " inside " + input.platform.name + " "
                    + Logic.formatBytes(
                        input.platform.limitBytes()) + "."
                : "OVER: measured " + Logic.formatBytes(actual)
                    + " is over " + input.platform.name + " "
                    + Logic.formatBytes(
                        input.platform.limitBytes())
                    + " after measured retries.");
    }
}
