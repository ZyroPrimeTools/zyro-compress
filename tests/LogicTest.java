package com.zyro.compress;

/** Plain-main unit tests for Logic. Run via run-tests.sh. */
public class LogicTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean cond) {
        if (cond) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    static void eq(String name, Object expected, Object actual) {
        check(name + " expected=" + expected + " actual=" + actual,
            expected.equals(actual));
    }

    public static void main(String[] args) {
        long target16 = 16L * 1024 * 1024;
        int v = Logic.targetVideoBitrate(target16, 120_000, 128_000);
        long est = Logic.estimateBytes(v, 128_000, 120_000);
        check("whatsapp16mb estimate fits", est <= target16);
        check("whatsapp16mb bitrate sane", v > 800_000);

        eq("tiny target clamps", Logic.MIN_VIDEO_BITRATE,
            Logic.targetVideoBitrate(1024L * 1024, 600_000, 128_000));
        eq("zero duration bitrate", Logic.MIN_VIDEO_BITRATE,
            Logic.targetVideoBitrate(target16, 0, 128_000));
        eq("zero duration estimate", 0L,
            Logic.estimateBytes(1_000_000, 128_000, 0));

        check("pass at limit", Logic.isPass(target16, target16));
        check("pass under limit", Logic.isPass(target16 - 1, target16));
        check("fail over limit", !Logic.isPass(target16 + 1, target16));
        check("fail zero file", !Logic.isPass(0, target16));

        long actual20 = 20L * 1024 * 1024;
        int corrected = Logic.retryVideoBitrate(
            1_000_000, 128_000, actual20, target16);
        check("retry scales down", corrected < 1_000_000);
        long durMs = actual20 * 8000 / (1_000_000 + 128_000);
        check("retry estimate fits",
            Logic.estimateBytes(corrected, 128_000, durMs) <= target16);

        eq("platform label whatsapp", "WhatsApp 16 MB",
            Logic.PLATFORMS[0].label());
        eq("platform label telegram", "Telegram 2 GB",
            Logic.PLATFORMS[7].label());
        eq("platform bytes", target16, Logic.PLATFORMS[0].limitBytes());

        eq("format MB", "15.4 MB",
            Logic.formatBytes((long) (15.4 * 1024 * 1024)));
        eq("format GB", "1.80 GB",
            Logic.formatBytes((long) (1.8 * 1024 * 1024 * 1024)));
        eq("duration m:ss", "2:14", Logic.formatDuration(134_000));
        eq("duration h:mm:ss", "1:02:03", Logic.formatDuration(3_723_000));
        eq("saved percent", 94, Logic.savedPercent(248, 15));
        eq("grew percent", -14, Logic.savedPercent(83, 95));

        eq("name compressed", "Family_trip_compressed.mp4",
            Logic.outputName("name_compressed", "Family trip.mp4", null,
                "20261229", "mp4"));
        eq("name zyro", "Zyro_Family_trip.mp4",
            Logic.outputName("zyro_name", "Family trip.mp4", null,
                "20261229", "mp4"));
        eq("name platform", "Family_trip_WhatsApp.mp4",
            Logic.outputName("name_platform", "Family trip.mp4", "WhatsApp",
                "20261229", "mp4"));
        eq("name date m4a", "Family_trip_20261229.m4a",
            Logic.outputName("name_date", "Family trip.mp4", null,
                "20261229", "m4a"));
        eq("name fallback", "video_compressed.mp4",
            Logic.outputName("name_compressed", "!!!.mp4", null,
                "20261229", "mp4"));

        int high = Logic.suggestedBitrate(1080, 30, false, "High");
        int balanced = Logic.suggestedBitrate(1080, 30, false, "Balanced");
        int smallest = Logic.suggestedBitrate(1080, 30, false, "Smallest");
        check("quality ordering", high > balanced && balanced > smallest);
        check("h265 smaller",
            Logic.suggestedBitrate(1080, 30, true, "Balanced") < balanced);

        eq("never upscale", 720, Logic.effectiveHeight(1080, 720));
        eq("keep original height", 720, Logic.effectiveHeight(0, 720));
        eq("downscale height", 480, Logic.effectiveHeight(480, 720));

        System.out.println(passed + "/" + (passed + failed) + " tests passed");
        if (failed > 0) System.exit(1);
    }
}
