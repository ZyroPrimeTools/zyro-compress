package com.zyro.compress;

import java.util.Arrays;
import java.util.List;

/** v1.5.0 Phase A: sachai bugs + platform/smart/guard/sample/quick. */
public final class Fix150ATest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // 1. Extract Audio: 320/256k real, chip removed past encoder cap.
        check(Logic.clampAudioBitrate(320_000) == 320_000, "320k real");
        check(Logic.clampAudioBitrate(256_000) == 256_000, "256k real");
        check(Logic.clampAudioBitrate(320_000, 192_000) == 192_000,
            "clamp to encoder cap");
        check(Logic.clampAudioBitrate(32_000) == 32_000,
            "32k target audio not raised");
        int[] chips320 = Logic.audioChipsKbps(320);
        check(chips320[0] == 320 && chips320[1] == 256, "chips at 320 cap");
        int[] chips192 = Logic.audioChipsKbps(192);
        check(chips192[0] == 192, "no fake 320 chip at 192 cap");
        for (int kb : chips192) check(kb <= 192, "chip within cap " + kb);

        // 2. Custom clamp floor: step down, estimate is effective.
        // 10 min video to 16 MB: about 213 kbps total, floor at
        // 1080p is 400k, so the plan must step resolution down.
        Logic.TargetPlan plan = Logic.planEncode(16_000_000, 600_000,
            128_000, false, 1920, 1080, 0, 30, true);
        check(plan.steppedDown, "clamp floor steps resolution down");
        check(plan.capShortSide > 0 && plan.capShortSide < 1080,
            "stepped below 1080");
        check(plan.estimateBytes == Logic.estimateBytes(
            plan.videoBitrate, plan.audioBitrate, 600_000),
            "estimate from effective clamped bitrate");
        check(plan.estimateBytes <= 16_000_000 || !plan.feasible,
            "feasible only when effective fits");
        check(plan.videoBitrate == Logic.clampVideoBitrate(
            plan.videoBitrate, plan.outWidth, plan.outHeight, 30),
            "planned bitrate survives encoder clamp unchanged");
        // Short video, generous target: no step down.
        Logic.TargetPlan easy = Logic.planEncode(16_000_000, 30_000,
            128_000, false, 1920, 1080, 0, 30, true);
        check(!easy.steppedDown && easy.feasible, "easy target no step");
        check(easy.estimateBytes <= 16_000_000, "easy estimate fits");

        // 3. Advanced bitrate in target mode: off, with the reason.
        check(!Logic.advancedBitrateEnabled(true), "advanced off target");
        check(Logic.advancedBitrateEnabled(false), "advanced on quick");
        String line = Logic.effectiveBitrateLine(850, true, 4000);
        check(line.contains("850 kbps") && line.contains("target size"),
            "effective line explains target mode");
        check(Logic.effectiveBitrateLine(400, false, 250)
            .contains("encoder floor"), "clamp raise explained");

        // 4. Decimal MB everywhere platforms count.
        check(Logic.platformByName("WhatsApp").limitBytes() == 64_000_000L,
            "64 MB decimal");
        check(Logic.exactMbToBytes("16") == 16_000_000L, "exact decimal");
        check(Logic.exactMbToBytes("2.5") == 2_500_000L, "exact fraction");
        check(Logic.exactMbToBytes("junk") == -1, "exact junk rejected");
        check(new Logic.TargetPreset("X", 10).bytes() == 10_000_000L,
            "preset decimal");
        check("16.0 MB".equals(Logic.formatBytes(16_000_000L)),
            "display decimal MB");

        // 5. Player fullscreen position: resume where fullscreen got to.
        check(Logic.fullscreenReturnPosition(5_000, 42_000, 60_000)
            == 42_000, "fullscreen position kept");
        check(Logic.fullscreenReturnPosition(5_000, 0, 60_000) == 5_000,
            "zero fullscreen falls back inline");
        check(Logic.fullscreenReturnPosition(5_000, 99_000, 60_000)
            == 60_000, "return clamped to duration");

        // 6. Preset pipe sanitize + duplicate validation.
        check("My Preset".equals(Logic.sanitizePresetName("My|Preset")),
            "pipe sanitized");
        check("A B".equals(Logic.sanitizePresetName("A\nB")),
            "newline sanitized");
        Logic.QualityPreset pipe = new Logic.QualityPreset(
            "My|Preset", 720, 30, 20, 128);
        Logic.QualityPreset back = Logic.QualityPreset.decode(pipe.encode());
        check(back != null && "My Preset".equals(back.name)
            && back.height == 720, "pipe preset round trip safe");
        Logic.QualityPreset old = Logic.QualityPreset.decode(
            "Old|Name|720|30|20|128");
        check(old != null && old.height == 720
            && old.name.contains("Old"), "old pipe name recovers");
        List<String> names = Arrays.asList("High", "Medium");
        check(Logic.presetNameError("high", names, -1) != null,
            "duplicate rejected case-insensitive");
        check(Logic.presetNameError("High", names, 0) == null,
            "editing itself allowed");
        check(Logic.presetNameError("  ", names, -1) != null,
            "empty name rejected");
        check(Logic.presetNameError("Low", names, -1) == null,
            "fresh name allowed");

        // 7. Speed fallback never resets.
        check(Logic.fallbackSpeed(2f, true) == 2f, "speed kept clear fx");
        check(Logic.fallbackSpeed(0.5f, true) == 0.5f, "slow kept");
        check(Logic.fallbackSpeed(0f, true) == 1f, "zero speed safe");

        // 8. Platform bpp step-down + Discord tiers.
        check(Logic.platformByName("Discord").limitMb == 20,
            "discord free 20");
        check(Logic.platformByName("Discord Nitro Basic").limitMb == 50,
            "discord basic 50");
        check(Logic.platformByName("Discord Nitro").limitBytes()
            == 1_000_000_000L, "discord nitro 1 GB decimal");
        check(Logic.socialPlatforms().length == 7,
            "hero keeps one discord icon");
        // 4K to WhatsApp 16 MB, 2 min: density forces step-down.
        Logic.TargetPlan wa = Logic.planEncode(16_000_000, 120_000,
            128_000, false, 3840, 2160, 0, 30, true);
        check(wa.steppedDown && wa.capShortSide <= 720,
            "4k starved steps down hard");
        check(wa.bitsPerPixel >= Logic.minBitsPerPixel(true) * 0.9,
            "density watchable after step-down");
        check(Logic.bitsPerPixel(1_000_000, 1280, 720, 30) > 0.03
            && Logic.bitsPerPixel(1_000_000, 1280, 720, 30) < 0.04,
            "bpp maths");
        check(Logic.nextLowerCap(1080) == 720, "ladder next");
        check(Logic.nextLowerCap(240) == 144, "ladder strong end");
        check(Logic.nextLowerCap(144) == 0, "ladder end");

        // 9. Smart Best real: fps, source bitrate, efficient, encoder.
        Logic.SmartBest sixty = Logic.smartBest(1920, 1080, 60,
            400_000_000L, 60_000, 53_000_000, "video/avc", true);
        check(sixty.fps == 30, "real 60fps capped");
        check(sixty.reason.length() < 60, "reason shows real fps");
        check(sixty.sourceBitrate == 53_000_000, "source bitrate kept");
        Logic.SmartBest efficient = Logic.smartBest(1920, 1080, 30,
            12_000_000L, 120_000, 800_000, "video/hevc", true);
        check(efficient.alreadyEfficient, "already efficient detected");
        check(efficient.reason.contains("Already efficient"),
            "efficient suggestion honest");
        Logic.SmartBest noH265 = Logic.smartBest(1920, 1080, 30,
            400_000_000L, 60_000, 0, "video/avc", false);
        check(!noH265.h265, "no h265 encoder, no h265 pick");
        check(noH265.reason.contains("H.264"),
            "encoder capability explained");
        Logic.SmartSuggestion[] sugg = Logic.smartSuggestions(
            3840, 2160, 30, 500_000_000L, 120_000, 0, true);
        check(sugg.length == 3, "three suggestions");
        check(sugg[0].estimatedBytes > sugg[2].estimatedBytes,
            "keep quality bigger than smallest");
        check(sugg[2].capShortSide == 720, "smallest caps 720");

        // 10. Quality Guard bpp + one-tap fix + dead upscale fixed.
        Logic.Guard starved = Logic.qualityGuard(100_000_000, 10_000_000,
            1080, 1080, 400_000, 1920, 1080, 30, true, 1080);
        check(starved.lowDensity && starved.warning != null,
            "starved 1080p guard fires");
        check(starved.fixCapShortSide == 720
            && starved.fixLabel.contains("720"), "one-tap fix 720");
        Logic.Guard healthy360 = Logic.qualityGuard(100_000_000, 10_000_000,
            360, 360, 400_000, 640, 360, 30, true, 360);
        check(healthy360.warning == null, "healthy 360p no false alarm");
        Logic.Guard up = Logic.qualityGuard(100_000_000, 10_000_000,
            720, 720, 2_000_000, 1280, 720, 30, true, 1080);
        check(up.upscale && up.fixLabel != null,
            "chosen upscale warning alive with fix");
        Logic.Guard bigger = Logic.qualityGuard(10_000_000, 12_000_000,
            1080, 1080, 5_000_000, 1920, 1080, 30, true, 1080);
        check(bigger.biggerThanInput && bigger.fixLabel != null,
            "bigger than input fix offered");

        // 11. Sample preview window + measured scaling.
        long[] win = Logic.sampleWindow(120_000);
        check(win[2] == 2500 && win[0] == 30_000 && win[1] == 32_500,
            "2.5s sample a quarter in");
        long[] shortWin = Logic.sampleWindow(2_500);
        check(shortWin[2] == 2_500 && shortWin[0] == 0,
            "short video sample whole");
        check(Logic.sampleEstimateBytes(500_000, 4000, 120_000)
            == 15_000_000L, "sample scales to full estimate");
        check(Logic.sampleEstimateBytes(0, 4000, 120_000) == 0,
            "empty sample no estimate");
        check("sharp".equals(Logic.qualityDensityLabel(0.2, true)),
            "density sharp label");
        check(Logic.qualityDensityLabel(0.01, true).contains("soft"),
            "density soft label");

        // 12. Live estimate debounce.
        check(!Logic.exactDebounceDue(1000, 1000 + 599), "debounce waits");
        check(Logic.exactDebounceDue(1000, 1000 + 600), "debounce fires");

        // 13. Send Ready report platform + limit + spec row.
        String ready = Logic.sendReadyLine("WhatsApp", 16_000_000,
            15_200_000, Boolean.TRUE);
        check(ready.contains("WhatsApp") && ready.contains("16.0 MB")
            && ready.contains("PASS"), "send ready platform limit pass");
        check(Logic.sendReadyLine("Discord Nitro", 1_000_000_000L,
            900_000_000L, Boolean.TRUE).contains("1.00 GB"),
            "send ready gb limit");
        String spec = Logic.specLine(1280, 720, true, 30, 1800, 128,
            false);
        check(spec.contains("1280x720") && spec.contains("H.265")
            && spec.contains("30fps") && spec.contains("1800 kbps")
            && spec.contains("128k audio"), "spec row complete");
        check(Logic.specLine(640, 360, false, 0, 500, 0, true)
            .contains("no audio"), "spec muted honest");

        // 14. Quick: source ratio + never-bigger guard.
        int quick = Logic.quickVideoBitrate(100_000_000, 60_000,
            13_333_333, 128_000, 30, 6_000_000);
        check(quick < 6_000_000, "quick ratio beats quality cap");
        int quickEfficient = Logic.quickVideoBitrate(12_000_000, 120_000,
            800_000, 128_000, 70, 6_000_000);
        check(quickEfficient <= 800_000, "quick never plans above source");
        check(Logic.estimateBytes(quickEfficient, 128_000, 120_000)
            < 12_000_000, "quick estimate smaller than source");
        check(Logic.neverBiggerAction(12_000_000, 10_000_000,
            "clip.mp4", "mp4") == Logic.NEVER_BIGGER_COPY_ORIGINAL,
            "bigger output returns original copy");
        check(Logic.neverBiggerAction(8_000_000, 10_000_000,
            "clip.mp4", "mp4") == Logic.NEVER_BIGGER_KEEP,
            "smaller output kept");
        check(Logic.neverBiggerAction(12_000_000, 10_000_000,
            "clip.mkv", "mp4") == Logic.NEVER_BIGGER_KEEP,
            "container mismatch never renamed lie");

        System.out.println("Fix150ATest: " + passed + " passed");
    }
}
