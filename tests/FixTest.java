package com.zyro.compress;

/** v1.1.1 fixes: back routes, chip wrapping, platform icons, target plan. */
public final class FixTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // System Back: only Home closes the app.
        check(Logic.backRoute("Home") == null, "home back closes");
        check(Logic.backRoute(null) == null, "null route closes");
        check("Home".equals(Logic.backRoute("Compress")), "compress tab back home");
        check("Home".equals(Logic.backRoute("Files")), "files tab back home");
        check("Home".equals(Logic.backRoute("Settings")), "settings tab back home");
        check("Home".equals(Logic.backRoute("Activity")), "activity back home");
        check("Settings".equals(Logic.backRoute("SettingsSub")),
            "settings sub back to settings");
        check("Compress".equals(Logic.backRoute("Setup")), "setup back compress");
        check("Compress".equals(Logic.backRoute("Tool")), "tool back compress");
        check("Compress".equals(Logic.backRoute("Scan")), "scan back compress");
        check("Compress".equals(Logic.backRoute("Batch")), "batch back compress");
        check("Files".equals(Logic.backRoute("Result")), "result back files");
        check("Compress".equals(Logic.backRoute("Compare")), "compare back compress");

        // Chip wrapping: no chip clips at the right edge.
        check(Logic.flowRows(new int[]{}, 320, 8) == 0, "flow empty");
        check(Logic.flowRows(new int[]{80, 80, 80}, 320, 8) == 1,
            "flow one row fits");
        check(Logic.flowRows(new int[]{90, 90, 90, 90}, 320, 8) == 2,
            "flow wraps fourth chip");
        check(Logic.flowRows(new int[]{60, 60, 60, 60, 60, 60}, 320, 8) == 2,
            "audio chips wrap");
        check(Logic.flowRows(new int[]{320}, 320, 8) == 1,
            "full width chip one row");
        check(Logic.flowRows(new int[]{400, 50}, 320, 8) == 2,
            "oversize chip still wraps next");

        // Platform icon keys for every preset and platform name.
        check("whatsapp".equals(Logic.platformIconKey("WhatsApp")), "icon whatsapp");
        check("discord".equals(Logic.platformIconKey("Discord")), "icon discord");
        check("email".equals(Logic.platformIconKey("Email")), "icon email");
        check("tiktok".equals(Logic.platformIconKey("TikTok")), "icon tiktok");
        check("youtube".equals(Logic.platformIconKey("YT Shorts")), "icon shorts");
        check("x".equals(Logic.platformIconKey("X")), "icon x");
        check("instagram".equals(Logic.platformIconKey("Instagram")), "icon instagram");
        check("telegram".equals(Logic.platformIconKey("Telegram")), "icon telegram");
        check("facebook".equals(Logic.platformIconKey("Facebook")), "icon facebook");
        check("messenger".equals(Logic.platformIconKey("Messenger / BlueSky")),
            "icon messenger");
        check("github".equals(Logic.platformIconKey("GitHub")), "icon github");
        check("discord".equals(Logic.platformIconKey("Stories / Nitro Basic")),
            "icon nitro");
        check("discord".equals(Logic.platformIconKey("Nitro / Reels")),
            "icon nitro reels");
        check("telegram".equals(Logic.platformIconKey("TG Premium / Feed")),
            "icon tg premium");
        check("star".equals(Logic.platformIconKey("X Premium")), "icon x premium");
        check("x".equals(Logic.platformIconKey("Twitter / X")), "icon twitter x");
        check("target".equals(Logic.platformIconKey("Exact MB")), "icon exact");

        // Target plan: normal video fits WhatsApp with PASS estimate.
        long wa = 16L * 1024 * 1024;
        Logic.TargetPlan normal = Logic.targetPlan(wa, 60_000, 128_000, false);
        check(normal.feasible, "60s whatsapp feasible");
        check(normal.estimateBytes <= wa, "60s estimate inside limit");
        check(!normal.audioLowered, "60s audio kept");

        // Long video: audio lowered before giving up.
        Logic.TargetPlan lowered = Logic.targetPlan(wa, 600_000, 320_000, false);
        check(lowered.feasible, "10min whatsapp feasible with lower audio");
        check(lowered.audioLowered, "10min audio lowered flagged");
        check(lowered.estimateBytes <= wa, "10min estimate inside limit");

        // Screenshot case: 3:52:24 video to WhatsApp 16 MB is impossible.
        long dur = (3 * 3600 + 52 * 60 + 24) * 1000L;
        Logic.TargetPlan impossible = Logic.targetPlan(wa, dur, 96_000, false);
        check(!impossible.feasible, "3h52 whatsapp not feasible");
        check(impossible.audioBitrate == 0, "smallest plan mutes audio");
        check(impossible.videoBitrate == Logic.MIN_VIDEO_BITRATE,
            "smallest plan min video bitrate");
        check(impossible.estimateBytes == impossible.minEstimateBytes,
            "smallest estimate is the minimum");
        check(impossible.estimateBytes > wa,
            "smallest estimate honestly over limit");
        check(impossible.estimateBytes < 160L * 1024 * 1024,
            "smallest estimate near 133 MB not 293 MB");

        // Muted input stays muted and feasible when possible.
        Logic.TargetPlan muted = Logic.targetPlan(wa, 300_000, 128_000, true);
        check(muted.feasible && muted.audioBitrate == 0, "muted plan fits");
        check(!muted.audioLowered, "muted is not audio lowered");

        // Bigger limit for the same long video is feasible again.
        Logic.TargetPlan big = Logic.targetPlan(
            512L * 1024 * 1024, dur, 128_000, false);
        check(big.feasible && big.estimateBytes <= 512L * 1024 * 1024,
            "long video fits X 512 MB");

        System.out.println("FixTest: " + passed + " passed");
    }
}
