package com.zyro.compress;

/** v1.6.1 master prompt: device-evidence core failure.
 *  114038_compressed.mp4, 5.4 MB, 1080x1080, 2:08, 337 kbps,
 *  25fps, Quick 9:16 crop 404x720 failed all 5 tries. */
public final class Master161Test {
    private static int passed = 0;
    private static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    public static void main(String[] args) {
        // Aspect size aligns to 16: 404x720 becomes 400x720.
        int[] a = Logic.aspectSize(1080, 1080, 720, 916);
        check(a[0] == 400 && a[1] == 720, "aspect 400x720 got "
            + a[0] + "x" + a[1]);
        check(a[0] % 16 == 0 && a[1] % 16 == 0, "aligned 16");
        // Fallback truly shrinks every step.
        int prev = Integer.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            int[] s = Logic.fallbackTargetSize(404, 720, i);
            check(s[0] % 16 == 0 && s[1] % 16 == 0,
                "fallback aligned " + i);
            check(s[0] * s[1] < prev, "fallback shrinks " + i);
            prev = s[0] * s[1];
        }
        // CI #320: fallback never retries below the 176px
        // encoder-minimum short side, and a target already
        // below it is never shrunk further.
        for (int i = 0; i < 5; i++) {
            int[] s = Logic.fallbackTargetSize(320, 240, i);
            check(Math.min(s[0], s[1]) >= 176,
                "fallback floor 176 step " + i + " got "
                    + s[0] + "x" + s[1]);
            int[] small = Logic.fallbackTargetSize(160, 120, i);
            check(small[0] == 160 && small[1] == 112,
                "small target not shrunk step " + i + " got "
                    + small[0] + "x" + small[1]);
        }
        // Fallback bitrate lifts a starved 150k to sane density.
        int fb = Logic.fallbackBitrate(150_000, 400, 720, 25);
        check(fb > 150_000, "fallback bitrate raised " + fb);
        // Clamp no longer raises above an efficient source.
        int clamped = Logic.clampVideoBitrate(150_000, 400, 720, 25);
        check(clamped <= 200_000, "clamp floor low " + clamped);
        // Smart suggestions distinct and under source.
        Logic.SmartSuggestion[] sug = Logic.smartSuggestions(
            1080, 1080, 25, 5_400_000, 128_000, 337_000, false);
        check(sug[0].estimatedBytes > sug[1].estimatedBytes
            && sug[1].estimatedBytes > sug[2].estimatedBytes,
            "suggestions distinct " + sug[0].estimatedBytes + "/"
            + sug[1].estimatedBytes + "/" + sug[2].estimatedBytes);
        // v1.9.5 truth fix: the estimate is the clamped encode
        // plan. At 1080x1080 the encoder floor alone exceeds this
        // efficient source, so the honest estimate is above it;
        // the old fraction cap invented a smaller number.
        check(sug[0].estimatedBytes == Logic.estimateBytes(
            Logic.clampVideoBitrate(175_300, 1080, 1080, 25),
            128_000, 128_000),
            "keep estimate equals clamped plan");
        // Quick bitrate under source total.
        int q = Logic.quickVideoBitrate(5_400_000, 128_000,
            337_000, 128_000, 70, 3_500_000);
        check(q + 128_000 < 337_000, "quick under source " + q);
        long est = Logic.estimateBytes(
            Logic.clampVideoBitrate(q, 400, 720, 25),
            128_000, 128_000);
        check(est < 5_400_000, "quick estimate smaller " + est);
        // Platform honest status.
        String st = Logic.platformStatusLine(true, false);
        check(st.contains("SIZE PASS")
            && st.contains("not guaranteed"), "honest status");
        check(Logic.CHANGELOG_LINES[79].startsWith("v1.14.3"),
            "changelog v1.6.2");
        System.out.println("Master161Test: " + passed + " passed");
    }
}
