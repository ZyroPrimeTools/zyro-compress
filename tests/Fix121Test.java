package com.zyro.compress;

import java.util.List;

/** v1.2.1: ghosting policy, portrait encode size, decoder/encoder fallback. */
public final class Fix121Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Rapid switch policy: refresh is instant, navigation short,
        // reduced motion instant. No crossfade can stack screens.
        check(Logic.screenMotionMs(true, false) == 0,
            "refresh swaps instantly, no ghost crossfade");
        check(Logic.screenMotionMs(false, true) == 0,
            "reduced motion swaps instantly");
        check(Logic.screenMotionMs(false, false) > 0
            && Logic.screenMotionMs(false, false) <= 220,
            "navigation motion short and premium");

        // Portrait screen recording from the user's video:
        // 1080x2400 is 1080p, and a 1080 cap keeps it untouched
        // instead of crushing it to a narrow 486x1080 frame.
        check(Logic.shortSide(1080, 2400) == 1080, "portrait short side");
        check("1080p".equals(Logic.resolutionLabel(1080, 2400)),
            "portrait recording labelled 1080p not 4K");
        check("4K".equals(Logic.resolutionLabel(3840, 2160)),
            "real 4K still 4K");
        int[] kept = Logic.encodeSize(1080, 2400, 1080);
        check(kept[0] == 1080 && kept[1] == 2400,
            "1080 cap keeps portrait recording size");
        int[] p720 = Logic.encodeSize(1080, 2400, 720);
        check(p720[0] == 720 && p720[1] == 1600,
            "720 cap scales portrait by short side");
        int[] land = Logic.encodeSize(1920, 1080, 720);
        check(land[0] == 1280 && land[1] == 720,
            "720 cap scales landscape normally");
        int[] odd = Logic.encodeSize(1080, 2317, 720);
        check(odd[0] % 2 == 0 && odd[1] % 2 == 0,
            "encoder size always even");
        int[] noUp = Logic.encodeSize(640, 360, 1080);
        check(noUp[0] == 640 && noUp[1] == 360, "never upscales");
        int[] unknown = Logic.encodeSize(0, 0, 720);
        check(unknown[0] > 0 && unknown[1] > 0
            && unknown[0] % 2 == 0 && unknown[1] % 2 == 0,
            "unknown size gets safe even fallback");

        // Fallback chain: chosen first, then safer, never a repeat.
        List<Logic.FallbackStep> steps = Logic.fallbackSteps(
            true, 0, 30, 120, 1080, 2400, false);
        check(steps.size() >= 4, "fallback chain has safer steps");
        check(steps.get(0).h265 && steps.get(0).frameRate == 30,
            "first attempt is the chosen settings");
        check(!steps.get(1).h265 && steps.get(1).frameRate == 0
            && steps.get(1).volumePercent == 100,
            "second attempt is safe H.264");
        Logic.FallbackStep last = steps.get(steps.size() - 1);
        check(!last.h265 && last.capShortSide == 360
                && !last.softwareDecoder
                && last.label.contains("default decoder"),
            "last attempt restores default decoder at H.264 360p");
        for (int i = 0; i < steps.size(); i++) {
            for (int j = i + 1; j < steps.size(); j++) {
                check(!steps.get(i).key().equals(steps.get(j).key()),
                    "fallback never repeats a failed setting");
            }
        }
        List<Logic.FallbackStep> alreadySafe = Logic.fallbackSteps(
            false, 360, 0, 100, 640, 360, false);
        check(alreadySafe.size() >= 4
                && alreadySafe.get(2).softwareDecoder
                && !alreadySafe.get(alreadySafe.size() - 1).softwareDecoder,
            "safe settings try software decoder then restore default decoder");
        List<Logic.FallbackStep> audio = Logic.fallbackSteps(
            true, 0, 0, 150, 1080, 2400, true);
        check(audio.size() == 4 && audio.get(1).volumePercent == 100
                && audio.get(2).softwareDecoder
                && !audio.get(3).softwareDecoder,
            "audio job tries software then default decoder fallback");

        // Error mapping: plain English, next step, no raw Media3 text.
        String frame = Logic.exportErrorMessage(
            "ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED",
            "Video frame processing error");
        check(frame.contains("H.264") && frame.contains("360p"),
            "frame processing error gives next step");
        check(!frame.contains("ERROR_CODE"),
            "no raw error code shown");
        check(Logic.exportErrorMessage(
            "ERROR_CODE_IO_NO_PERMISSION", "x").contains("Pick it again"),
            "permission error tells user to pick again");
        check(Logic.exportErrorMessage(
            "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED", "x")
            .contains("could not read"),
            "decoder error explained");
        check(Logic.exportErrorMessage(
            "ERROR_CODE_AUDIO_PROCESSING_FAILED", "x").contains("Mute"),
            "audio error suggests mute");
        check(Logic.exportErrorMessage(null, null).contains("Try H.264"),
            "unknown error still gives a next step");

        System.out.println("Fix121Test: " + passed + " passed");
    }
}
