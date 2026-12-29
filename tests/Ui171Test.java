package com.zyro.compress;

/** v1.7.1: clean Files, one Platform Pass hero, tab clearance. */
public final class Ui171Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    public static void main(String[] args) throws Exception {
        check(Logic.PAGE_BOTTOM_PAD_DP >= 140,
            "bottom pad clears tab bar with room");
        String screens = new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get(
                "app/src/main/java/com/zyro/compress/Screens.java")),
            java.nio.charset.StandardCharsets.UTF_8);
        check(screens.contains("heroCard(a, false)"),
            "home keeps platform pass hero");
        check(!screens.contains("heroCard(a, true)"),
            "compress has no duplicate hero");
        int filesStart = screens.indexOf("static View history(");
        int filesEnd = screens.indexOf("static boolean isToday");
        String files = screens.substring(filesStart, filesEnd);
        check(!files.contains("sectionLabel(a, a.palette, \"Sort\")"),
            "files sort wall removed");
        check(!files.contains("sectionLabel(a, a.palette, \"Type\")"),
            "files type wall removed");
        check(files.contains("\"Nothing here yet\""),
            "slim empty state stays");
        check(!files.contains("\"Compress a video\""),
            "big empty button removed");
        System.out.println("Ui171Test: " + passed + " passed");
    }
}
