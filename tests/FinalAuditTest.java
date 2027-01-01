package com.zyro.compress;

import java.nio.file.Files;
import java.nio.file.Paths;

/** Final A-Z audit fixes: Premium rows wired, blue icon
 *  family, 48dp targets, logo one place, contrast,
 *  privacy accuracy, held version, feed untouched. */
public final class FinalAuditTest {
    static int passed = 0;
    static void check(boolean c, String n) {
        if (!c) throw new AssertionError("FAIL: " + n);
        passed++;
    }
    static String read(String p) throws Exception {
        return new String(Files.readAllBytes(Paths.get(p)),
            "UTF-8");
    }
    public static void main(String[] args) throws Exception {
        String base = "app/src/main/java/com/zyro/compress/";
        String screens = read(base + "Screens.java");
        String ui = read(base + "Ui.java");
        String main = read(base + "MainActivity.java");
        String logic = read(base + "Logic.java");
        String manifest = read("app/src/main/AndroidManifest.xml");
        String gradle = read("app/build.gradle");
        String feed = read("update.json");
        String privacy = read("PRIVACY.md");
        String readme = read("README.md");

        // held version + feed still published
        check(gradle.contains("versionCode 166")
            && gradle.contains("1.14.86"), "held version");
        check(manifest.contains("versionCode=\"166\"")
            && manifest.contains("1.14.86"), "manifest held");
        check(feed.contains("1.14.86") && feed.contains("166"),
            "feed still published");
        check(Logic.CHANGELOG_LINES[0].startsWith("v1.14.86:"),
            "changelog top");
        check(manifest.contains("usesCleartextTraffic=\"false\""),
            "cleartext pinned off");

        // Premium: registry Pro set, canonical, all wired
        String[] pro = {"custom", "videoMerger", "audioMerger",
            "fade", "cover", "resetTone", "batchAudio", "gif",
            "presets"};
        for (String id : pro) {
            check(screens.contains("{\"" + id + "\","),
                "premium row " + id);
            check(screens.contains("case \"" + id + "\":"),
                "premium wired " + id);
        }
        check(!screens.contains("Batch merge audio")
            && !screens.contains("Exact size targets")
            && !screens.contains("More presets"),
            "no old premium names");
        check(screens.contains(
            "{\"toM4a\",\"To M4A\",0xFF2F7CF6,false,"),
            "toM4a tile not Pro");

        // icon glyphs: no orange/pink/green tool colours
        String[] banned = {"0xFFFF7A3C", "0xFFFF6A52",
            "0xFFF59E0B", "0xFFEC4899", "0xFFF43F5E",
            "0xFF22C55E", "0xFF34D399"};
        for (String hex : banned) {
            check(!ui.contains(hex), "icon colour gone " + hex);
        }

        // 48dp targets
        check(Logic.MENU_ROW_DP >= 48, "menu row 48");
        check(main.contains("Ui.dp(this, Ui.TOUCH_MIN)"),
            "pro pill touch");
        check(!screens.contains("Ui.dp(a,46), Ui.dp(a,26)"),
            "output pro touch");
        check(!screens.contains("Ui.dp(a, 40), Ui.dp(a, 44)"),
            "sort arrows touch");

        // logo exactly Home header via showLogo
        check(main.contains("if (showLogo)")
            && main.contains("Ui.logo(this, palette, 38)"),
            "logo home header");
        check(!ui.contains("Pink squeeze"), "logo comment truth");

        // contrast: white text on deep blue
        check(screens.contains(
            "start.setBackground(Ui.solid(a, Ui.ACCENT_DEEP"),
            "start pro contrast");
        check(screens.contains(
            "mark.setBackground(Ui.solid(a, Ui.ACCENT_DEEP"),
            "tick contrast");

        // privacy accuracy both copies
        check(privacy.contains("Cloudflare"), "privacy relay named");
        check(screens.contains("Cloudflare relay"),
            "in-app relay named");
        check(!privacy.contains("only third party"),
            "privacy third party truth");
        check(!screens.contains("only third party"),
            "in-app third party truth");
        check(privacy.contains("Modify system settings")
            || privacy.contains("system settings"),
            "privacy ringtone permission");
        check(readme.contains("crash report"),
            "readme crash disclosed");
        check(!readme.contains("coral"), "readme no coral");
        check(logic.contains("relink"), "lame source offer");

        System.out.println("FinalAuditTest PASS " + passed
            + " checks");
    }
}
