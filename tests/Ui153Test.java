package com.zyro.compress;

/** v1.5.3: chip text inside pill, no tick, hero icons fit. */
public final class Ui153Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Middle size: not oversized 48, not cramped 36.
        check(Logic.CHIP_VISUAL_HEIGHT_DP == 40, "chip visual 40");
        check(Logic.CHIP_HEIGHT_DP == 48, "chip touch 48");
        check(Logic.CHIP_VISUAL_INSET_DP == 4, "chip inset 4");
        check(Logic.TONAL_VISUAL_HEIGHT_DP == 44, "tonal visual 44");
        check(Logic.CHIP_RADIUS_DP == 20, "chip radius half visual");

        // Padding is measured into chip width, both sides.
        check(Logic.CHIP_H_PADDING_DP >= 10, "chip side padding real");
        check(Logic.chipWidthDp("All sizes")
                > Logic.filesTextWidthDp("All sizes",
                    Logic.CHIP_TEXT_SP) + 19,
            "chip width includes padding");

        // Every chip label in the app fits content width at
        // 320/360/412dp, wrapping to next row allowed.
        String[] labels = {
            "All sizes", "Over 500 MB", "100 to 500 MB",
            "25 to 100 MB", "Under 25 MB",
            "Biggest", "Smallest", "Longest", "Name",
            "All", "Today", "This Week", "Compressed", "Tools",
            "PASS", "Newest", "Oldest", "Most saved",
            "All types", "Video", "Audio", "GIF",
            "WhatsApp 64 MB", "Discord 20 MB",
            "H.264 Compatible", "H.265 Efficient",
            "H.264 MP4", "H.265 MP4", "Quality only", "Mute",
            "Original Name", "Video Bitrate", "Audio Bitrate",
            "Audio Status", "Framerate", "Resolution",
            "Movies", "DCIM", "Download", "Auto", "MB", "MiB",
            "View", "Select shown", "Compress selected"
        };
        for (int w : new int[]{320, 360, 412}) {
            check(Logic.chipLabelsFit(w, labels),
                "chip labels fit " + w);
            check(Logic.chipLabelsFit(w, Logic.SCAN_TIERS),
                "scan tiers fit " + w);
            check(Logic.chipLabelsFit(w, Logic.SCAN_SORTS),
                "scan sorts fit " + w);
            check(Logic.chipLabelsFit(w, Logic.HISTORY_SORTS),
                "history sorts fit " + w);
            check(Logic.chipLabelsFit(w, Logic.HISTORY_TYPES),
                "history types fit " + w);
        }

        // Flow rows: no row exceeds content width at any width.
        for (int w : new int[]{320, 360, 412}) {
            int content = w - 40;
            int[] widths = new int[Logic.SCAN_TIERS.length];
            for (int i = 0; i < widths.length; i++) {
                widths[i] = (int) Math.ceil(
                    Logic.chipWidthDp(Logic.SCAN_TIERS[i]));
                check(widths[i] <= content,
                    "tier chip inside " + w);
            }
            check(Logic.flowRows(widths, content, 8) >= 1,
                "tier flow rows " + w);
        }

        // Hero social icons never cut at the card edge.
        int social = Logic.socialPlatforms().length;
        for (int w : new int[]{320, 360, 412}) {
            check(Logic.heroIconsFit(w, social),
                "hero icons fit " + w);
            check(Logic.heroIconHitDp(w, social) <= 48,
                "hero hit capped " + w);
            check(Logic.heroIconHitDp(w, social) >= 30,
                "hero hit usable " + w);
        }

        System.out.println("Ui153Test: " + passed + " passed");
    }
}
