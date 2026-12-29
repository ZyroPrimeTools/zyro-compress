package com.zyro.compress;

/** v1.3.2: Files slim header policy and update freshness. */
public final class FilesUpdateTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Summary frame height equals the two filter chip rows,
        // top and bottom aligned with them.
        check(Logic.filesSummaryHeightDp()
                == Logic.FILES_CHIP_HEIGHT_DP * 2
                    + Logic.FILES_CHIP_GAP_DP,
            "summary height matches two chip rows");
        check(Logic.filesSummaryHeightDp() >= 76
                && Logic.filesSummaryHeightDp() <= 92,
            "summary frame slim, not a big card");
        check(Logic.FILES_CHIP_HEIGHT_DP == 38,
            "chip height token unchanged");

        // Side by side on normal phones, stacked on narrow ones.
        check(Logic.filesHeaderSideBySide(360),
            "360dp header side by side");
        check(Logic.filesHeaderSideBySide(
                Logic.FILES_HEADER_MIN_SIDE_DP),
            "boundary width side by side");
        check(!Logic.filesHeaderSideBySide(
                Logic.FILES_HEADER_MIN_SIDE_DP - 1),
            "narrow screen stacks, no squeezed text");
        check(!Logic.filesHeaderSideBySide(0),
            "unmeasured width stacks safely");

        // Empty state compact, right under the header.
        check(Logic.FILES_EMPTY_TOP_DP > 0
                && Logic.FILES_EMPTY_TOP_DP <= 16,
            "empty state sits close under header");
        check(Logic.FILES_EMPTY_ICON_DP >= 40
                && Logic.FILES_EMPTY_ICON_DP <= 56,
            "empty icon compact premium");

        // Update freshness: cache busting query on every check.
        String fresh = UpdateLogic.freshUrl(
            UpdateLogic.UPDATE_JSON_URL, 123456L);
        check(fresh.startsWith(UpdateLogic.UPDATE_JSON_URL + "?zyro_ts="),
            "raw feed cache busted");
        check(fresh.endsWith("123456"), "fresh timestamp appended");
        check(UpdateLogic.freshUrl("https://x.example/a?b=1", 7)
                .equals("https://x.example/a?b=1&zyro_ts=7"),
            "existing query extended, not broken");
        check(!UpdateLogic.freshUrl(UpdateLogic.UPDATE_JSON_URL, 1)
                .equals(UpdateLogic.freshUrl(
                    UpdateLogic.UPDATE_JSON_URL, 2)),
            "every check a new URL, no stale layer");
        check("no-cache".equals(UpdateLogic.FRESH_CACHE_CONTROL),
            "no-cache request header policy");

        // Launch check always due when auto check is on, throttle gone.
        check(UpdateLogic.launchCheckDue(true, false),
            "launch check due on every open");
        check(!UpdateLogic.launchCheckDue(false, false),
            "auto check off stays off");
        check(!UpdateLogic.launchCheckDue(true, true),
            "running check not duplicated");

        System.out.println("FilesUpdateTest: " + passed + " passed");
    }
}
