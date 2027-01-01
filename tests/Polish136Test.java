package com.zyro.compress;

/** v1.3.6: back one level, toggle state, equal dialog buttons. */
public final class Polish136Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    public static void main(String[] args) {
        // Back never full-exits except Home.
        check(Logic.backRoute("Home") == null, "home exits");
        check("Compress".equals(Logic.backRoute("Setup")), "setup to compress");
        check("Compress".equals(Logic.backRoute("Tool")), "tool to compress");
        check("Compress".equals(Logic.backRoute("Scan")), "scan to compress");
        check("Compress".equals(Logic.backRoute("Batch")), "batch to compress");
        check("Compress".equals(Logic.backRoute("Compare")), "compare to compress");
        check("Files".equals(Logic.backRoute("Result")), "result to files");
        check("Settings".equals(Logic.backRoute("SettingsSub")), "sub to settings");
        check("Home".equals(Logic.backRoute("Files")), "files tab to home");
        check("Home".equals(Logic.backRoute("Settings")), "settings tab to home");
        check("Home".equals(Logic.backRoute("Compress")), "compress tab to home");
        check("Home".equals(Logic.backRoute("Activity")), "activity to home");
        // Toggle: position and colour agree.
        check(Logic.toggleKnobFraction(true) == 1f, "on knob right");
        check(Logic.toggleKnobFraction(false) == 0f, "off knob left");
        check(Logic.toggleTrackColor(true, true) == 0xFF6C5CE7, "on accent");
        check(Logic.toggleTrackColor(false, true) == 0xFF343A5E, "off muted dark");
        check(Logic.toggleTrackColor(false, false) == 0xFFD9DCE8, "off muted light");
        check(Logic.toggleTrackColor(true, true)
            != Logic.toggleTrackColor(false, true), "on off colours differ");
        check(Logic.TOGGLE_WIDTH_DP == 52 && Logic.TOGGLE_HEIGHT_DP == 32,
            "material switch size");
        check(Logic.TOGGLE_KNOB_DP == 24, "material knob size");
        // Dialog buttons equal.
        check(Logic.DIALOG_BUTTON_HEIGHT_DP == 54, "dialog button height");
        check(Logic.dialogButtonsEqual(54, 54), "equal pair passes");
        check(!Logic.dialogButtonsEqual(54, 42), "small cancel fails");
        check(!Logic.dialogButtonsEqual(42, 54), "small confirm fails");
        System.out.println("Polish136Test: " + passed + " passed");
    }
}
