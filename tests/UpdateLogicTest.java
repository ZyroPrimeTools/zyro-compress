package com.zyro.compress;

/** Plain-main unit tests for UpdateLogic. Run via run-tests.sh. */
public class UpdateLogicTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean cond) {
        if (cond) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    public static void main(String[] args) {
        // update.json feed parsing (the real v1.0.1 shape).
        String feed = "{"
            + "\"versionCode\": 2,"
            + "\"versionName\": \"1.0.1\","
            + "\"tag\": \"v1.0.1\","
            + "\"apkUrl\": \"https://github.com/ZyroPrimeTools/zyro-compress"
            + "/releases/download/v1.0.1/Zyro-Compress-v1.0.1.apk\","
            + "\"apkSize\": 2956650,"
            + "\"notes\": \"In-app updates from GitHub.\\nversionCode: 2\""
            + "}";
        UpdateLogic.Release r = UpdateLogic.parseUpdateJson(feed);
        check("feed versionCode", r.versionCode == 2);
        check("feed versionName", "1.0.1".equals(r.versionName));
        check("feed tag", "v1.0.1".equals(r.tag));
        check("feed apkName", "Zyro-Compress-v1.0.1.apk".equals(r.apkName));
        check("feed apkSize", r.apkSize == 2956650L);
        check("feed notes", r.notes.startsWith("In-app updates"));
        check("feed usable", r.usable());

        // GitHub Releases API fallback parsing.
        String api = "{"
            + "\"tag_name\": \"v1.0.2\","
            + "\"body\": \"What is new\\nversionCode: 3\","
            + "\"assets\": [{\"name\": \"notes.txt\", \"size\": 12,"
            + "\"browser_download_url\": \"https://github.com/x/notes.txt\"},"
            + "{\"name\": \"Zyro-Compress-v1.0.2.apk\", \"size\": 3000000,"
            + "\"browser_download_url\": \"https://github.com/ZyroPrimeTools"
            + "/zyro-compress/releases/download/v1.0.2/Zyro-Compress-v1.0.2.apk\"}]"
            + "}";
        UpdateLogic.Release a = UpdateLogic.parseRelease(api);
        check("api versionCode", a.versionCode == 3);
        check("api versionName", "1.0.2".equals(a.versionName));
        check("api apk picked", a.apkName.endsWith(".apk"));
        check("api usable", a.usable());

        // Current v1.7.0 release notes must carry the versionCode line
        // consumed by the in-app updater's GitHub Releases parser.
        String currentRelease = "{"
            + "\"tag_name\": \"v1.7.0\","
            + "\"body\": \"# Zyro Compress v1.7.0\\n\\nversionCode: 22\\nNotes\","
            + "\"assets\": [{\"name\": \"Zyro-Compress-v1.7.0.apk\","
            + "\"size\": 3500000,"
            + "\"browser_download_url\": \"https://github.com/ZyroPrimeTools"
            + "/zyro-compress/releases/download/v1.7.0/Zyro-Compress-v1.7.0.apk\"}]"
            + "}";
        UpdateLogic.Release current = UpdateLogic.parseRelease(currentRelease);
        check("v1.7.0 release versionCode", current.versionCode == 22);
        check("v1.7.0 release tag", "v1.7.0".equals(current.tag));
        check("v1.7.0 release asset", current.apkName.endsWith("v1.7.0.apk"));
        check("v1.7.0 release usable", current.usable());

        // Host pin: lookalikes and plain http are refused.
        check("host github ok", UpdateLogic.isAllowedDownloadUrl(
            "https://github.com/ZyroPrimeTools/zyro-compress/releases/download/v1.0.1/x.apk"));
        check("host objects ok", UpdateLogic.isAllowedDownloadUrl(
            "https://objects.githubusercontent.com/github-production-release-asset/x.apk"));
        check("host lookalike refused", !UpdateLogic.isAllowedDownloadUrl(
            "https://evilgithub.com/x.apk"));
        check("host suffix trick refused", !UpdateLogic.isAllowedDownloadUrl(
            "https://github.com.evil.example/x.apk"));
        check("host http refused", !UpdateLogic.isAllowedDownloadUrl(
            "http://github.com/x.apk"));
        check("host api metadata ok", UpdateLogic.isAllowedUpdateUrl(
            "https://api.github.com/repos/ZyroPrimeTools/zyro-compress/releases/latest"));
        check("host api not download", !UpdateLogic.isAllowedDownloadUrl(
            "https://api.github.com/x.apk"));

        // Version comparison.
        check("compare newer", UpdateLogic.compareVersions("1.0.1", "1.0.0") > 0);
        check("compare older", UpdateLogic.compareVersions("1.0.0", "1.0.1") < 0);
        check("compare equal v prefix",
            UpdateLogic.compareVersions("v1.0.1", "1.0.1") == 0);
        check("compare minor", UpdateLogic.compareVersions("1.10.0", "1.9.9") > 0);

        // Download-once decision.
        check("decide up to date", UpdateLogic.decide(2, 2, -1, false)
            == UpdateLogic.Decision.UP_TO_DATE);
        check("decide download", UpdateLogic.decide(1, 2, -1, false)
            == UpdateLogic.Decision.DOWNLOAD);
        check("decide already downloaded", UpdateLogic.decide(1, 2, 2, true)
            == UpdateLogic.Decision.ALREADY_DOWNLOADED);
        check("decide invalid copy redownloads",
            UpdateLogic.decide(1, 2, 2, false)
                == UpdateLogic.Decision.DOWNLOAD);

        // Progress + formatting + throttles.
        check("progress half", UpdateLogic.progressPercent(50, 100) == 50);
        check("progress capped", UpdateLogic.progressPercent(150, 100) == 100);
        check("progress unknown", UpdateLogic.progressPercent(50, 0) == -1);
        check("format MB", "2.8 MB".equals(UpdateLogic.formatBytes(2956650)));
        check("format KB", "254 KB".equals(UpdateLogic.formatBytes(260000)));
        check("notify first", UpdateLogic.shouldNotifyProgress(0, -1, 0, 3));
        check("notify final", UpdateLogic.shouldNotifyProgress(0, 90, 10, 100));
        check("notify throttled",
            !UpdateLogic.shouldNotifyProgress(1000, 40, 1200, 41));
        check("auto check due",
            UpdateLogic.shouldAutoCheck(0, 1000, 900000));
        check("auto check throttled",
            !UpdateLogic.shouldAutoCheck(1000, 2000, 900000));

        System.out.println(passed + "/" + (passed + failed)
            + " updater tests passed");
        if (failed > 0) System.exit(1);
    }
}
