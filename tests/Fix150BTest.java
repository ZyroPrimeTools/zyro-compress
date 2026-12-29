package com.zyro.compress;

/** v1.5.0 Phase B: queue/ETA/FGS, wipe, trim, aspect, compare, player. */
public final class Fix150BTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // 3. Queue: second job waits, never rejected; cap is honest.
        check(Logic.queueDecision(false, 0) == Logic.QUEUE_START_NOW,
            "idle starts now");
        check(Logic.queueDecision(true, 0) == Logic.QUEUE_WAIT,
            "second job queues");
        check(Logic.queueDecision(true, 5) == Logic.QUEUE_WAIT,
            "queue grows");
        check(Logic.queueDecision(false, 2) == Logic.QUEUE_WAIT,
            "waiting jobs keep order");
        check(Logic.queueDecision(true, Logic.MAX_QUEUED_JOBS)
            == Logic.QUEUE_FULL, "full queue refuses with reason");
        check(Logic.queuePositionLabel(0).contains("position 1"),
            "position label 1-based");
        check(Logic.queuePositionLabel(2).contains("position 3"),
            "position label third");

        // ETA from real progress speed, estimating before enough data.
        check(Logic.etaMs(1000, 50) == -1, "eta needs elapsed");
        check(Logic.etaMs(60_000, 1) == -1, "eta needs progress");
        check(Logic.etaMs(60_000, 50) == 60_000, "eta half done");
        check(Logic.etaMs(30_000, 75) == 10_000, "eta three quarters");
        check(Logic.etaMs(30_000, 100) == 0, "eta done");
        check(Logic.etaFromSamples(10, 0, 11, 5000) == -1,
            "sample eta needs gain");
        check(Logic.etaFromSamples(10, 0, 20, 10_000) == 80_000,
            "sample eta from recent speed");
        check(Logic.etaFromSamples(90, 0, 100, 5000) == 0,
            "sample eta done");
        check(Logic.smoothEta(-1, 5000) == 5000, "smooth first eta");
        check(Logic.smoothEta(10_000, -1) == 10_000,
            "smooth keeps shown eta");
        long smoothed = Logic.smoothEta(10_000, 20_000);
        check(smoothed > 10_000 && smoothed < 20_000,
            "smooth blends, no jump");
        check(Logic.etaLabel(-1).contains("Estimating"),
            "eta label estimating");
        check(Logic.etaLabel(45_000).contains("45s"), "eta label secs");
        check(Logic.etaLabel(80_000).contains("1:20"),
            "eta label minutes");
        check(Logic.etaLabel(200).contains("Almost"), "eta label done");
        String body = Logic.jobForegroundBody(42, 80_000, 2);
        check(body.contains("42%") && body.contains("1:20")
            && body.contains("2 jobs waiting"),
            "foreground body progress eta queue");
        check(Logic.jobForegroundBody(10, -1, 1)
            .contains("1 job waiting"), "foreground body singular");
        check(!Logic.jobForegroundBody(10, -1, 0).contains("waiting"),
            "foreground body no queue");
        check(Logic.PAUSE_HONEST_NOTE.contains("not supported"),
            "pause never claimed");

        // 4. Wipe: divider clamp, same moment, honest labels.
        check(Logic.wipeFraction(50, 100) == 0.5f, "wipe centre");
        check(Logic.wipeFraction(-20, 100) == 0.02f, "wipe clamp left");
        check(Logic.wipeFraction(500, 100) == 0.98f, "wipe clamp right");
        check(Logic.wipeFraction(10, 0) == 0.5f, "wipe no width");
        check(Logic.wipeFrameMs(60_000, 40_000) == 20_000,
            "wipe frame same moment shortest");
        check(Logic.wipeFrameMs(60_000, 0) == 30_000,
            "wipe frame one duration");
        check(Logic.wipeFrameMs(0, 0) == 0, "wipe frame unknown");
        String wipe = Logic.wipeLabel("Before", 16_000_000, 1920, 1080);
        check(wipe.contains("Before") && wipe.contains("1920x1080"),
            "wipe label size and resolution");

        // Trim clamp, handles, manual time, loop, lossless honesty.
        long[] t1 = Logic.clampTrim(5000, 20_000, 60_000);
        check(t1[0] == 5000 && t1[1] == 20_000, "trim inside kept");
        long[] t2 = Logic.clampTrim(-5000, 999_000, 60_000);
        check(t2[0] == 0 && t2[1] == 60_000, "trim clamped to video");
        long[] t3 = Logic.clampTrim(59_500, 59_900, 60_000);
        check(t3[1] - t3[0] >= Logic.MIN_TRIM_MS,
            "trim minimum length");
        check(Logic.trimHandleAt(0.12f, 0.1f, 0.9f) == 0,
            "grab start handle");
        check(Logic.trimHandleAt(0.88f, 0.1f, 0.9f) == 1,
            "grab end handle");
        check(Logic.trimHandleAt(0.5f, 0.1f, 0.9f) == -1,
            "middle grabs nothing");
        check(Logic.parseTimeInput("83") == 83_000, "time plain secs");
        check(Logic.parseTimeInput("1:23") == 83_000, "time m:ss");
        check(Logic.parseTimeInput("1:02:03") == 3_723_000,
            "time h:mm:ss");
        check(Logic.parseTimeInput("0:12.5") == 12_500,
            "time decimal secs");
        check(Logic.parseTimeInput("") == -1, "time empty invalid");
        check(Logic.parseTimeInput("abc") == -1, "time text invalid");
        check(Logic.parseTimeInput("1:75") == -1, "time secs over 60");
        check(Logic.parseTimeInput("-5") == -1, "time negative invalid");
        check(Logic.parseTimeInput("1:2:3:4") == -1,
            "time too many parts");
        check("1:23".equals(Logic.timeInputText(83_000)),
            "time field text");
        check(Logic.trimLoopRestart(20_000, 5000, 20_000),
            "loop restarts at end");
        check(!Logic.trimLoopRestart(19_000, 5000, 20_000),
            "loop plays inside");
        check(Logic.losslessTrimMimeOk("video/avc", "audio/mp4a-latm"),
            "lossless avc aac ok");
        check(Logic.losslessTrimMimeOk("video/hevc", null),
            "lossless hevc no audio ok");
        check(!Logic.losslessTrimMimeOk("video/x-vnd.on2.vp9",
            "audio/opus"), "lossless vp9 opus refused");
        check(!Logic.losslessTrimMimeOk("video/avc", "audio/opus"),
            "lossless opus refused");
        check(Logic.LOSSLESS_TRIM_NOTE.contains("keyframe"),
            "lossless note honest keyframe");
        check(Logic.LOSSLESS_FALLBACK_NOTE.contains("re-encoded"),
            "lossless fallback says re-encoded");

        // Aspect: more ratios, crop pan rect, blur and matte fit.
        check("4:3".equals(Logic.aspectLabel(43)), "aspect 4:3 label");
        check("21:9".equals(Logic.aspectLabel(219)),
            "aspect 21:9 label");
        int[] a43 = Logic.aspectSize(1920, 1080, 0, 43);
        check(Math.abs(a43[0] / (double) a43[1] - 4.0 / 3.0) < 0.01,
            "aspect 4:3 size");
        int[] a219 = Logic.aspectSize(1920, 1080, 0, 219);
        check(Math.abs(a219[0] / (double) a219[1] - 21.0 / 9.0) < 0.01,
            "aspect 21:9 size");
        check(a219[0] <= 1920 && a219[1] <= 1080,
            "aspect never upscales");
        int[] centre = Logic.cropRect(1920, 1080, 916, 0f, 0f);
        check(centre[3] == 1080 && centre[0] > 0
            && centre[0] + centre[2] < 1920, "crop centre rect");
        int[] left = Logic.cropRect(1920, 1080, 916, -1f, 0f);
        check(left[0] == 0, "crop pan full left");
        int[] right = Logic.cropRect(1920, 1080, 916, 1f, 0f);
        check(right[0] + right[2] == 1920, "crop pan full right");
        int[] top = Logic.cropRect(1080, 1920, 169, 0f, -1f);
        check(top[1] == 0 && top[2] == 1080, "crop pan full top");
        int[] bottom = Logic.cropRect(1080, 1920, 169, 0f, 1f);
        check(bottom[1] + bottom[3] == 1920, "crop pan full bottom");
        int[] clampedPan = Logic.cropRect(1920, 1080, 916, 5f, -5f);
        check(clampedPan[0] + clampedPan[2] <= 1920
            && clampedPan[1] >= 0, "crop pan clamped inside");
        check(Logic.panAfterDrag(0f, 50f, 100f) == 1f,
            "pan drag to edge");
        check(Logic.panAfterDrag(0.5f, 500f, 100f) == 1f,
            "pan drag clamped");
        check(Logic.panAfterDrag(0.25f, 10f, 0f) == 0.25f,
            "pan no travel keeps");
        check(Logic.blurOverlayScale(1920, 1080, 169) == 1f,
            "blur same aspect scale 1");
        float blurScale = Logic.blurOverlayScale(1920, 1080, 916);
        check(blurScale > 0.3f && blurScale < 0.33f,
            "blur 16:9 to 9:16 scale");
        float[] inner = Logic.fitInnerRect(1920, 1080, 916);
        check(inner[0] == 0f && inner[2] == 1f
            && inner[1] > 0.3f && inner[3] < 0.7f,
            "matte inner rect centred band");
        float[] innerWide = Logic.fitInnerRect(1080, 1920, 169);
        check(innerWide[1] == 0f && innerWide[3] == 1f
            && innerWide[0] > 0.3f, "matte inner rect pillar");
        check("Crop".equals(Logic.fitLabel(Logic.FIT_CROP))
            && "Blur".equals(Logic.fitLabel(Logic.FIT_BLUR))
            && "Matte".equals(Logic.fitLabel(Logic.FIT_MATTE)),
            "fit labels");

        // Compare drift, shared seek, one-side sound, chips.
        check(Logic.compareDriftSeek(10_000, 10_200) == -1,
            "drift small left alone");
        check(Logic.compareDriftSeek(10_000, 9_000) == 10_000,
            "drift corrected to master");
        check(Logic.compareDriftSeek(10_000, 11_000) == 10_000,
            "drift ahead corrected");
        check(Logic.sharedSeekMs(0.5f, 60_000) == 30_000,
            "shared seek half");
        check(Logic.sharedSeekMs(2f, 60_000) == 60_000,
            "shared seek clamped");
        check(Logic.sharedSeekMs(0.5f, 0) == 0,
            "shared seek no duration");
        check(!Logic.compareSideMuted(Logic.COMPARE_SOUND_ORIGINAL,
            true), "original sound on by default");
        check(Logic.compareSideMuted(Logic.COMPARE_SOUND_ORIGINAL,
            false), "compressed muted by default");
        check(Logic.compareSideMuted(Logic.COMPARE_SOUND_COMPRESSED,
            true), "original muted when compressed chosen");
        check(Logic.compareSideMuted(Logic.COMPARE_SOUND_MUTE, true)
            && Logic.compareSideMuted(Logic.COMPARE_SOUND_MUTE, false),
            "mute both");
        String chip = Logic.compareChip(16_000_000, 1920, 1080, 96_000);
        check(chip.contains("1920x1080") && chip.contains("1:36"),
            "compare chip size res length");

        // Player speed chip, double tap, auto-hide, buffering.
        check(Logic.nextPlayerSpeed(1f) == 1.25f, "speed next up");
        check(Logic.nextPlayerSpeed(2f) == 0.5f, "speed wraps");
        check(Logic.nextPlayerSpeed(0.5f) == 0.75f, "speed slow next");
        check(Logic.nextPlayerSpeed(3f) == 1f, "speed unknown resets");
        check("1x".equals(Logic.playerSpeedLabel(1f)), "speed label 1x");
        check("1.5x".equals(Logic.playerSpeedLabel(1.5f)),
            "speed label 1.5x");
        check(Logic.doubleTapSkipMs(10, 100) == -10_000,
            "double tap left back");
        check(Logic.doubleTapSkipMs(90, 100) == 10_000,
            "double tap right forward");
        check(Logic.doubleTapSkipMs(50, 100) == 0,
            "double tap centre toggle");
        check(Logic.controlsHideDue(true, 0, Logic.CONTROLS_HIDE_MS),
            "controls hide while playing");
        check(!Logic.controlsHideDue(false, 0, 60_000),
            "controls stay when paused");
        check(!Logic.controlsHideDue(true, 1000, 2000),
            "controls stay after touch");
        check(Logic.bufferingFromInfo(701, false),
            "buffering start shows");
        check(!Logic.bufferingFromInfo(702, true),
            "buffering end hides");
        check(!Logic.bufferingFromInfo(3, true),
            "rendering start hides buffering");
        check(Logic.bufferingFromInfo(999, true),
            "unknown info keeps buffering");

        System.out.println("Fix150BTest: " + passed + " passed");
    }
}
