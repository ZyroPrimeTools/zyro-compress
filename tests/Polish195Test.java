package com.zyro.compress;

import java.nio.file.Files;
import java.nio.file.Paths;

public class Polish195Test {
    static int passed = 0;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAIL: " + name);
        passed++;
        System.out.println("PASS " + name);
    }
    static String read(String p) throws Exception {
        return new String(Files.readAllBytes(Paths.get(p)), "UTF-8");
    }
    public static void main(String[] args) throws Exception {
        // D-14 aligned resize shown honestly
        int[] r = Logic.customResizeSize(1920, 1080, 1000, 562);
        check(r[0] == 1000 && r[1] == 562, "resize exact at plan");
        check(Logic.resizeAlignNote(1001, 563, 1000, 562)
            .contains("1000x562"), "resize align note");
        check(Logic.resizeAlignNote(1000, 562, 1000, 562).isEmpty(),
            "no note when exact");
        // D-44 adversarial inputs
        check(Logic.exactMbToBytes("NaN") == -1, "NaN MB rejected");
        check(Logic.exactMbToBytes("Infinity") == -1, "inf MB rejected");
        check(Logic.parseTimeInput("NaN") == -1, "NaN time rejected");
        check(Logic.parseTimeInput("1:NaN") == -1, "NaN part rejected");
        long[] t = Logic.clampTrim(9000, 20000, 10000);
        check(t[1] <= 10000 && t[0] >= 0, "trim clamped to EOF");
        long[] shortT = Logic.clampTrim(0, 500, 500);
        check(shortT[0] == 0 && shortT[1] == 500, "short trim kept");
        check(Logic.clampTrim(0, 100, 0)[1] == 0, "zero duration trim");
        check(Float.isNaN(Logic.clampSpeed(Float.NaN)) == false
            && Logic.clampSpeed(Float.NaN) == 1f, "NaN speed safe");
        Logic.TargetPlan p = Logic.planEncode(10_000_000, 60000,
            128000, false, 0, 0, 720, 30, true);
        check(!p.feasible && p.outWidth == 0, "unknown dims no fake plan");
        check(Logic.encodeSize(0, 720, 720)[0] == 0, "unknown width");
        check(Logic.resizePercentSize(0, 0, 50)[0] == 0,
            "unknown resize");
        // D-15 full fallback note
        String note = Logic.fallbackChangeNoteFull(true, false,
            1920, 1080, 1280, 720, false, false, 60, 30,
            192, 128, 150, 100, true);
        check(note.contains("audio 192k to 128k"), "note audio");
        check(note.contains("volume reset"), "note volume");
        check(note.contains("effects cleared"), "note effects");
        // D-23 traversal
        check(!Logic.safeDisplayName("../../etc/passwd").contains("/"),
            "traversal stripped");
        check(Logic.safeDisplayName("").equals("video.mp4"),
            "empty name safe");
        check(!Logic.safeDisplayName("..hidden.mp4").startsWith("."),
            "dotfile safe");
        // D-26 free space
        check(Logic.hasFreeSpace(300, 100), "free space enough");
        check(!Logic.hasFreeSpace(299, 100), "free space short");
        // D-43 dedupe key
        check(Logic.scanDedupeKey("A.mp4", 100, 1000)
            .equals(Logic.scanDedupeKey("a.mp4", 100, 1000)),
            "scan dedupe same file");
        check(!Logic.scanDedupeKey("A.mp4", 100, 1000)
            .equals(Logic.scanDedupeKey("A.mp4", 101, 1000)),
            "scan dedupe different size");
        // D-33 subtle predictive back
        check(Logic.backPreviewTranslationDp(1f, 0) == 0f,
            "back travel subtle");
        check(Logic.backPreviewScale(1f) == 1f, "back scale subtle");
        // Animation press scale small only
        check(Logic.pressScaleFor(120, 44) == 0.97f, "press small");
        check(Logic.pressScaleFor(360, 120) == 1f, "press large none");
        // Update hash parse
        UpdateLogic.Release rel = UpdateLogic.parseUpdateJson(
            "{\"versionCode\":43,\"versionName\":\"1.9.5\","
            + "\"apkUrl\":\"https://github.com/x/y.apk\","
            + "\"apkSize\":123,\"apkSha256\":\"ABC\"}");
        check(rel.apkSize == 123 && "abc".equals(rel.apkSha256),
            "update hash parsed");
        check(UpdateLogic.isAllowedUpdateUrl(
            "https://raw.githubusercontent.com/a/b"), "host pin ok");
        check(!UpdateLogic.isAllowedUpdateUrl(
            "https://github.com.evil.example/x"), "host pin rejects");
        // Source wiring checks
        String main = read(
            "app/src/main/java/com/zyro/compress/MainActivity.java");
        String screens = read(
            "app/src/main/java/com/zyro/compress/Screens.java");
        String ui = read("app/src/main/java/com/zyro/compress/Ui.java");
        String manifest = read("app/src/main/AndroidManifest.xml");
        check(main.contains("currentScreenRebuild.run()"),
            "theme rebuilds current screen");
        check(main.contains("Restored after restart"),
            "queue restore no auto-run");
        check(main.contains("hasFreeSpace"), "free space wired");
        check(screens.contains("sheetDialogValidated"),
            "preset validation in place");
        check(screens.contains("File was already gone"),
            "honest delete");
        check(!screens.contains("Clear history in Files"),
            "privacy claim removed");
        check(!manifest.contains("ACCESS_NETWORK_STATE"),
            "unused permission removed");
        check(!manifest.contains("android:scheme=\"file\""),
            "file filter removed");
        check(manifest.contains("dataExtractionRules"),
            "extraction rules");
        check(ui.contains("ACCENT = SELECTION_BLUE"), "contrast blue step28");
        check(!screens.contains("static View heroCard"),
            "dead hero removed");
        // Independent re-audit F-1..F-9 regression checks
        String updater = read(
            "app/src/main/java/com/zyro/compress/Updater.java");
        String engine = read(
            "app/src/main/java/com/zyro/compress/Engine.java");
        String store = read(
            "app/src/main/java/com/zyro/compress/Store.java");
        String jobService = read(
            "app/src/main/java/com/zyro/compress/JobService.java");
        check(updater.contains("String[][] headers")
            && !updater.contains("conn = openFresh")
                == false, "updater headers pre-connect");
        check(!updater.contains(
            "conn.setRequestProperty(\"If-None-Match\""),
            "no header set after connect");
        check(jobService.split("foregroundActive = false")
            .length >= 4, "foreground flag reset on death");
        check(!engine.contains("best = 128_000"),
            "no invented AAC cap");
        check(engine.contains("ceiling = Math.min(ceiling"),
            "encoder ceiling is lowest upper");
        check(screens.contains("Logic.resizeCustomNote("),
            "resize align note wired");
        check(main.contains("engine.lastStreamCopyNote"),
            "stream copy note shown");
        check(store.contains("OPTION_CLOSEST)"),
            "gif closest frame not keyframe");
        check(store.contains("written != file.length()") && store.contains("getStatSize"),
            "save verify strict");
        check(ui.contains("ACCENT_TEXT_DARK = 0xFF7FB0FF"),
            "dark blue text contrast step28");
        check(!Logic.scanDedupeKey("Movies/", "A.mp4", 100, 1000)
            .equals(Logic.scanDedupeKey("DCIM/", "A.mp4", 100, 1000)),
            "dedupe keeps different folders apart");
        check(!Logic.hasFreeSpace(Long.MAX_VALUE / 2,
            Long.MAX_VALUE / 2), "free space overflow safe");
        check(Logic.hasFreeSpace(300, 100)
            && !Logic.hasFreeSpace(299, 100), "free space exact");
        System.out.println("Polish195Test: " + passed + " passed");
    }
}
