package com.zyro.compress;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** v1.5.1: slim premium UI from user screenshots. */
public final class Ui151Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Touch stays Material 48dp, drawn chip is slim.
        check(Logic.CHIP_HEIGHT_DP == 48, "chip touch 48");
        check(Logic.CHIP_VISUAL_HEIGHT_DP == 40, "chip visual middle 40");
        check(Logic.CHIP_VISUAL_INSET_DP == 4, "chip inset centres visual");
        check(Logic.CHIP_HEIGHT_DP - 2 * Logic.CHIP_VISUAL_INSET_DP
                == Logic.CHIP_VISUAL_HEIGHT_DP, "chip visual math");
        check(Logic.TONAL_VISUAL_HEIGHT_DP == 44, "tonal visual middle");
        check(Logic.TOUCH_MIN_DP - 2 * Logic.TONAL_VISUAL_INSET_DP
                == Logic.TONAL_VISUAL_HEIGHT_DP, "tonal visual math");
        check(Logic.FLOW_ROW_GAP_DP == 8, "flow rows have balanced breathing room");
        check(Logic.FILES_GRID_GAP_DP == 8, "files filter rows have balanced breathing room");

        // Section labels own their spacing, never glued to chips.
        check(Logic.SECTION_LABEL_TOP_DP >= 12, "label top breathing");
        check(Logic.SECTION_LABEL_BOTTOM_DP >= 8, "label bottom breathing");

        // Files summary is one slim strip.
        check(Logic.FILES_SUMMARY_STRIP_HEIGHT_DP == 64,
            "summary slim strip 64");
        check(Logic.FILES_SUMMARY_ICON_DP <= 36, "summary icon compact");
        check(Logic.filesHeaderHeightDp() <= 184,
            "files header compact after slim fix");

        // Bottom content clears the floating tab bar area.
        check(Logic.PAGE_BOTTOM_PAD_DP == 28, "tab bar in layout, no falto blank");

        // Filename builder: chosen tokens never repeat in Available.
        String[] chosen = {"name", "compressed", "time", "random",
            "vbitrate", "framerate", "date", "preset", "suffix"};
        String[] avail = Logic.availableNameTokens(chosen);
        Set<String> chosenSet = new HashSet<>(Arrays.asList(chosen));
        boolean overlap = false;
        for (String t : avail) if (chosenSet.contains(t)) overlap = true;
        check(!overlap, "available excludes chosen");
        check(avail.length == Logic.NAME_TOKENS.length - chosen.length,
            "available count exact");
        check(Arrays.asList(avail).contains("prefix"),
            "prefix still available");
        check(Logic.availableNameTokens(Logic.NAME_TOKENS).length == 0,
            "all chosen means none available");
        check(Logic.availableNameTokens(null).length
                == Logic.NAME_TOKENS.length, "null chosen all available");
        check(Logic.availableNameTokens(new String[0]).length
                == Logic.NAME_TOKENS.length, "empty chosen all available");

        // Save location chips are short, full path is helper text.
        check("Movies".equals(Logic.saveFolderChipLabel("Movies")),
            "movies chip short");
        check("Download".equals(Logic.saveFolderChipLabel("Download")),
            "download chip short");
        check("Movies/ZyroCompress".equals(
                Logic.saveFolderPath("Movies")), "movies path whole");
        check("Download/ZyroCompress".equals(
                Logic.saveFolderPath("Download")), "download path whole");
        check(Logic.saveFolderChipLabel("Download").length() <= 8,
            "longest folder chip compact");

        System.out.println("Ui151Test: " + passed + " passed");
    }
}
