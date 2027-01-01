package com.zyro.compress;

/** v1.9.5 P1 forensic batch: behaviour tests for D-01..D-13. */
public final class P1Fix194Test {
    static int passed = 0;
    static void check(boolean c, String n) {
        if (!c) throw new AssertionError("FAIL: " + n);
        passed++;
    }
    static String read(String p) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get(p)),
            java.nio.charset.StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        // D-01: PASS is measured only, never a pre-encode badge.
        check("FITS ESTIMATE".equals(
            Logic.preEncodeBadgeLabel(true, false)), "D01 fits");
        check("EXTREME".equals(
            Logic.preEncodeBadgeLabel(false, false)), "D01 extreme");
        check("ALREADY FITS".equals(
            Logic.preEncodeBadgeLabel(true, true)), "D01 already");
        check(!Logic.preEncodeBadgeLabel(true, false)
            .contains("PASS"), "D01 no PASS pre-encode");
        check(Logic.isPass(100, 100) && !Logic.isPass(101, 100),
            "D01 measured pass boundary");

        // D-02: 134 kbps source at 720p30. Estimate must use the
        // 400 kbps encoder floor, not the sub-floor budget.
        long dur = 60_000;
        long source = 134_000L * dur / 8000;
        long[] plan = Logic.neverBiggerPlan(source, dur,
            2_275_000, 192_000, 1280, 720, 30);
        check(plan[0] >= 400_000, "D02 video at floor " + plan[0]);
        check(plan[2] == Logic.estimateBytes((int) plan[0],
            (int) plan[1], dur), "D02 estimate equals encode plan");
        check(plan[2] >= Logic.estimateBytes(400_000, 32_000, dur),
            "D02 estimate not below floor");
        Logic.SmartBest best = Logic.smartBest(1920, 1080, 30,
            source, dur, 134_000, "video/avc", true);
        check(best.estimatedBytes >= Logic.estimateBytes(
            Logic.clampVideoBitrate(1, 1920, 1080, 30),
            128_000, dur), "D02 smartBest floor estimate");
        for (Logic.SmartSuggestion s : Logic.smartSuggestions(
                1920, 1080, 30, source, dur, 134_000, true)) {
            check(s.estimatedBytes > 0, "D02 suggestion estimate");
        }
        long batchEst = Logic.batchItemEstimateBytes(source, dur,
            1920, 1080, 30, false, 0, "Smallest", true, 64, false);
        check(batchEst == Logic.estimateBytes(
            Logic.clampVideoBitrate(
                Logic.suggestedBitrate(720, 30, true, "Smallest"),
                1280, 720, 30), 64_000, dur),
            "D02 batch estimate equals clamped plan");

        // D-03: attempt 0 never raised above plan; rescue may.
        check(Logic.attemptBitrate(400_000, 1280, 720, 30, 0)
            == 400_000, "D03 attempt0 equals plan");
        check(Logic.attemptBitrate(150_000, 400, 720, 25, 0)
            == Logic.clampVideoBitrate(150_000, 400, 720, 25),
            "D03 attempt0 clamp only");
        check(Logic.attemptBitrate(400_000, 1280, 720, 30, 1)
            > 400_000, "D03 rescue density allowed");

        // D-04: wait decisions + quarantine gate.
        check(Logic.engineWaitDecision(true, 1000, 10999, 99999)
            == Logic.ENGINE_WAIT, "D04 cancel grace");
        check(Logic.engineWaitDecision(true, 1000, 11001, 99999)
            == Logic.ENGINE_THROW_CANCELLED, "D04 cancel throw");
        check(Logic.engineWaitDecision(false, 0, 100000, 99999)
            == Logic.ENGINE_THROW_TIMEOUT, "D04 timeout throw");
        check(!Logic.engineReuseAllowed(true, false),
            "D04 orphan blocks reuse");
        check(Logic.engineReuseAllowed(true, true),
            "D04 answered orphan allows reuse");
        check(Logic.engineReuseAllowed(false, false),
            "D04 no orphan allows reuse");

        // D-05: up to three corrections, only while over.
        check(Logic.shouldCorrectPlatform(101, 100, 0), "D05 first");
        check(Logic.shouldCorrectPlatform(101, 100, 2), "D05 third");
        check(Logic.shouldCorrectPlatform(101, 100, 4),
            "D05 fifth correction");
        check(!Logic.shouldCorrectPlatform(101, 100, 5),
            "D05 stops at five");
        check(!Logic.shouldCorrectPlatform(100, 100, 0),
            "D05 stops when measured pass");
        int c1 = Logic.retryVideoBitrate(1_110_000, 128_000,
            20_000_000, 16_000_000);
        int c2 = Logic.retryVideoBitrate(c1, 128_000,
            17_000_000, 16_000_000);
        check(c1 < 1_110_000 && c2 < c1, "D05 corrections shrink");

        // D-06: copy would discard edits table.
        check(!Logic.copyWouldDiscardEdits(0, false, 0, 1080,
            0, 30, 100), "D06 no edits");
        check(Logic.copyWouldDiscardEdits(916, false, 0, 1080,
            0, 30, 100), "D06 aspect edit");
        check(Logic.copyWouldDiscardEdits(0, true, 0, 1080,
            0, 30, 100), "D06 mute edit");
        check(Logic.copyWouldDiscardEdits(0, false, 720, 1080,
            0, 30, 100), "D06 height edit");
        check(!Logic.copyWouldDiscardEdits(0, false, 1080, 1080,
            30, 30, 100), "D06 same height fps no edit");
        check(Logic.copyWouldDiscardEdits(0, false, 0, 1080,
            24, 30, 100), "D06 fps edit");
        check(Logic.copyWouldDiscardEdits(0, false, 0, 1080,
            0, 30, 150), "D06 volume edit");
        check("AV1".equals(Logic.codecLabel("video/av01")),
            "D06 real codec label");
        check("H.265".equals(Logic.codecLabel("video/hevc")),
            "D06 hevc label");

        // Structural guards for Android-bound fixes (behaviour
        // needs a device; these pin the wiring, not the feel).
        String screens = read(
            "app/src/main/java/com/zyro/compress/Screens.java");
        String main = read(
            "app/src/main/java/com/zyro/compress/MainActivity.java");
        String engine = read(
            "app/src/main/java/com/zyro/compress/Engine.java");
        String updater = read(
            "app/src/main/java/com/zyro/compress/Updater.java");
        String manifest = read("app/src/main/AndroidManifest.xml");
        check(!screens.contains("showSavedHome")
            && screens.contains("body.addView(stats)"),
            "D07 dead toggle removed, stats kept");
        check(screens.contains("enterSubScreen(\"Result:\" + data.outputUri"),
            "D08 result stack entry");
        check(screens.contains("openPresets(a, rebuild)")
            && main.contains("void runSettingsReturn()"),
            "D09 presets return route");
        check(main.contains("View survivingToast = toastView;"),
            "D10 toast survives navigation");
        check(updater.contains("UpdateTrampolineActivity.class")
            && main.contains("consumeToken")
            && manifest.contains(".UpdateTrampolineActivity")
            && manifest.contains("android:exported=\"false\""),
            "D11 trampoline token gate");
        check(engine.contains("orphanActive")
            && engine.contains("forceStop(done)"),
            "D04 engine quarantine wired");
        check(Logic.CHANGELOG_LINES[81].startsWith("v1.14.3"),
            "changelog current first");

        System.out.println("P1Fix194Test: " + passed + " passed");
    }
}
