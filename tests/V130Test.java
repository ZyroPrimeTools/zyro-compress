package com.zyro.compress;

/** v1.3.0 foundation: sheets, nav guard, aspect, Smart Best, guard, player. */
public final class V130Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Opaque sheets, dimmed backdrop.
        check(Logic.SHEET_ALPHA == 255, "sheet fully opaque");
        check(Logic.SHEET_DIM > 0.4f && Logic.SHEET_DIM < 0.8f,
            "sheet dim premium range");

        // Rapid navigation guard.
        check(Logic.navAccept(3, 4), "newer nav wins");
        check(Logic.navAccept(4, 4), "same nav ok");
        check(!Logic.navAccept(5, 4), "stale nav rejected");

        // Estimate percent.
        check(Logic.smallerPercent(100, 25) == 75, "75 percent smaller");
        check(Logic.smallerPercent(100, 120) == -20, "grew is negative");
        check(Logic.smallerPercent(0, 10) == 0, "zero input safe");

        // Aspect crop sizes, even, never upscale.
        int[] sq = Logic.aspectSize(1920, 1080, 0, 11);
        check(sq[0] == 1080 && sq[1] == 1080, "landscape to square crop");
        int[] vert = Logic.aspectSize(1920, 1080, 0, 916);
        check(vert[1] == 1080 && vert[0] % 2 == 0 && vert[0] < 700,
            "landscape to 9:16 crop");
        int[] wide = Logic.aspectSize(1080, 2400, 1080, 169);
        check(wide[0] == 1080 && wide[1] % 2 == 0 && wide[1] < 700,
            "portrait to 16:9 crop");
        int[] orig = Logic.aspectSize(1080, 2400, 1080, 0);
        check(orig[0] == 1080 && orig[1] == 2400, "original aspect kept");
        int[] capped = Logic.aspectSize(3840, 2160, 720, 45);
        check(capped[0] <= 1280 && capped[1] <= 720
            && capped[0] % 2 == 0 && capped[1] % 2 == 0,
            "4:5 with cap stays inside, even");
        check("9:16".equals(Logic.aspectLabel(916)), "aspect label");
        check("Original".equals(Logic.aspectLabel(0)), "aspect original");

        // Smart Best.
        Logic.SmartBest big = Logic.smartBest(3840, 2160, 60,
            500_000_000L, 120_000);
        check(big.capShortSide == 1080, "smart best caps 4K to 1080");
        check(big.fps == 30, "smart best caps 60fps");
        check(big.h265 && big.audioKbps == 128, "smart best codec audio");
        check(big.reason.contains("detected"), "smart best explains");
        Logic.SmartBest small = Logic.smartBest(854, 480, 30,
            10_000_000L, 60_000);
        check(small.capShortSide == 0, "smart best never upscales small");
        check("High".equals(small.quality), "small video high quality");

        // Quality Guard.
        Logic.Guard clean = Logic.qualityGuard(100, 40, 1080, 720, 2_000_000);
        check(clean.warning == null, "guard clean");
        Logic.Guard bigger = Logic.qualityGuard(100, 110, 1080, 1080, 2_000_000);
        check(bigger.biggerThanInput && bigger.warning != null,
            "guard bigger than input");
        Logic.Guard up = Logic.qualityGuard(100, 40, 720, 1080, 2_000_000);
        check(up.upscale && up.warning.contains("Upscaling"),
            "guard upscale blocked");
        Logic.Guard low = Logic.qualityGuard(100, 10, 1080, 360, 120_000);
        check(low.veryLowBitrate && low.warning != null,
            "guard very low bitrate");

        // Player helpers.
        check("0:00".equals(Logic.playerTime(0)), "player time zero");
        check("1:05".equals(Logic.playerTime(65_000)), "player time m:ss");
        check("1:02:03".equals(Logic.playerTime(3_723_000)),
            "player time h:mm:ss");
        check(Logic.seekClamp(5_000, -10_000, 60_000) == 0,
            "seek back clamps at zero");
        check(Logic.seekClamp(55_000, 10_000, 60_000) == 60_000,
            "seek forward clamps at end");
        check(Logic.seekClamp(30_000, 10_000, 60_000) == 40_000,
            "seek forward normal");

        System.out.println("V130Test: " + passed + " passed");
    }
}
