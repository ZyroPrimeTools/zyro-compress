package com.zyro.compress;

/** v1.3.4: Files screen redesign layout and text-fit policy. */
public final class Files134Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Empty state should not duplicate the zero-count summary strip.
        check(!Logic.showFilesSummary(0), "hide empty zero-stat strip");
        check(Logic.showFilesSummary(1), "show summary after first finished job");

        // Equal 3x2 filter grid, PASS never orphaned on a third row.
        check(Logic.FILES_FILTER_COLUMNS == 3, "three filter columns");
        check(Logic.FILES_FILTER_COUNT == 6, "six filters");
        check(Logic.filesFilterRows() == 2, "two grid rows");
        check(Logic.filesFilterGridBalanced(), "no orphan chip");
        check(Logic.FILES_GRID_CHIP_HEIGHT_DP >= 40
                && Logic.FILES_GRID_CHIP_HEIGHT_DP <= 48,
            "chip height premium touch size");

        // Longest label fits its equal chip, measured, at narrow,
        // normal and wide phone widths. No clipped chip text.
        check(Logic.filesChipLabelFits(320), "Compressed fits 320dp");
        check(Logic.filesChipLabelFits(360), "Compressed fits 360dp");
        check(Logic.filesChipLabelFits(412), "Compressed fits 412dp");
        check(Logic.filesGridChipWidthDp(360)
                > Logic.filesGridChipWidthDp(320),
            "chip width grows with screen");
        check(Logic.filesGridChipWidthDp(360) >= 96,
            "normal phone chip comfortably wide");
        check(Logic.FILES_CHIP_MIN_SP >= 10f
                && Logic.FILES_CHIP_MAX_SP <= 13f,
            "chip text auto-size floor readable");

        // Summary strip: slim, full width, text fits whole even
        // with the Clear all button present. No ellipsis ever.
        check(Logic.FILES_SUMMARY_STRIP_HEIGHT_DP >= 60
                && Logic.FILES_SUMMARY_STRIP_HEIGHT_DP <= 84,
            "summary strip slim, not a big card");
        check(Logic.filesSummaryTextFits(320),
            "summary text whole at 320dp with Clear all");
        check(Logic.filesSummaryTextFits(360),
            "summary text whole at 360dp");
        check(Logic.filesSummaryTextFits(412),
            "summary text whole at 412dp");
        check(Logic.filesSummaryTextWidthDp(360, false)
                > Logic.filesSummaryTextWidthDp(360, true),
            "no clear button leaves more text room");
        check(Logic.filesTextWidthDp("0 finished jobs", 14.5f)
                < Logic.filesSummaryTextWidthDp(320, false),
            "empty-state count line fits whole");

        // Header total stays compact and empty card is bounded.
        check(Logic.filesHeaderHeightDp() <= 204,
            "whole Files header compact");
        check(Logic.filesHeaderHeightDp()
                == Logic.FILES_SUMMARY_STRIP_HEIGHT_DP + 12 + 48 * 2
                    + Logic.FILES_GRID_GAP_DP,
            "header height strip plus two grid rows");
        check(Logic.FILES_EMPTY_CARD_MAX_DP <= 140,
            "empty card compact, not half the screen");
        check(Logic.FILES_EMPTY_TOP_DP <= 16,
            "empty card close under header");

        System.out.println("Files134Test: " + passed + " passed");
    }
}
