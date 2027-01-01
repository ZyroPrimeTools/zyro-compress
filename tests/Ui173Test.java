package com.zyro.compress;
/** v1.7.3 deep polish: clean Files, theme contrast, player. */
public final class Ui173Test {
    static int passed = 0;
    static void check(boolean c, String n){ if(!c) throw new AssertionError("FAIL: "+n); passed++; }
    static String read(String p) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get(p)), java.nio.charset.StandardCharsets.UTF_8);
    }
    public static void main(String[] a) throws Exception {
        String screens = read("app/src/main/java/com/zyro/compress/Screens.java");
        String seg = screens.substring(screens.indexOf("static View historyFiltered"),
            screens.indexOf("static View wrapMain"));
        check(!seg.contains("finished job"), "summary card gone");
        check(!seg.contains("Clear all"), "clear all gone");
        check(!seg.contains("\"PASS\""), "PASS filter gone");
        check(!seg.contains("Search finished"), "search gone");
        check(!seg.contains("file selected"), "selection bar gone");
        check(seg.contains("outputChipScroll"), "output tool chips remain");
        check(Logic.FILES_FILTER_COUNT == 4, "four media filters");
        check(!Logic.showFilesSummary(9), "summary never shows");
        check(Logic.PAGE_BOTTOM_PAD_DP == 28, "bottom clearance");
        String ui = read("app/src/main/java/com/zyro/compress/Ui.java");
        check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7"), "neutral light background");
        check(ui.contains("0xFFD8DEE9"), "light border strong");
        check(ui.contains("0xFF212747, 0xFF3D4470"), "dark card contrast");
        check(ui.contains("centerPlay"), "player centre play");
        check(ui.contains("setSplitTrack(false)"), "seek no teal split");
        check(ui.contains("0xE614161A"), "player scrim opaque bottom");
        check(screens.contains("Ui.icon(a,icon,iconDp,color)"), "tool icons in tiles");
        String main = read("app/src/main/java/com/zyro/compress/MainActivity.java");
        check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"), "tab bar opaque light");
        System.out.println("Ui173Test: " + passed + " passed");
    }
}
