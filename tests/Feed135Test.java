package com.zyro.compress;

/** v1.3.5: stale raw feed can never hide a newer release. */
public final class Feed135Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    static UpdateLogic.Release rel(int code, String name) {
        UpdateLogic.Release r = new UpdateLogic.Release();
        r.versionCode = code;
        r.versionName = name;
        r.tag = "v" + name;
        r.apkName = "Zyro-Compress-v" + name + ".apk";
        r.apkUrl = "https://github.com/ZyroPrimeTools/zyro-compress"
                + "/releases/download/v" + name + "/" + r.apkName;
        r.apkSize = 3046762;
        return r;
    }

    public static void main(String[] args) {
        // The exact incident: raw CDN stale at v1.3.3 (code 10),
        // API already on v1.3.4 (code 11). Higher wins.
        UpdateLogic.Release stale = rel(10, "1.3.3");
        UpdateLogic.Release fresh = rel(11, "1.3.4");
        check(UpdateLogic.pickNewer(stale, fresh) == fresh,
            "stale raw never hides newer API release");
        check(UpdateLogic.pickNewer(fresh, stale) == fresh,
            "order does not matter, higher wins");
        check(UpdateLogic.pickNewer(stale, stale) == stale,
            "tie keeps first source");
        check(UpdateLogic.pickNewer(null, fresh) == fresh,
            "raw failure, API answer used");
        check(UpdateLogic.pickNewer(fresh, null) == fresh,
            "API failure, raw answer used");
        check(UpdateLogic.pickNewer(null, null) == null,
            "both fail, nothing invented");

        // Unusable never beats usable, whatever its code claims.
        UpdateLogic.Release broken = rel(99, "9.9.9");
        broken.apkUrl = "https://evil.example/x.apk";
        check(!broken.usable(), "lookalike host unusable");
        check(UpdateLogic.pickNewer(broken, fresh) == fresh,
            "unusable high code loses to usable release");
        check(UpdateLogic.pickNewer(fresh, broken) == fresh,
            "usable wins in either order");

        // Cached API answer still competes during rate backoff.
        UpdateLogic.Release cached = rel(12, "1.3.5");
        check(UpdateLogic.pickNewer(stale, cached) == cached,
            "cached API release beats stale raw while backing off");

        // Rate limit respect: back off until reset, then query again.
        check(UpdateLogic.apiQueryAllowed(1000, 0),
            "no reset stored, API allowed");
        check(!UpdateLogic.apiQueryAllowed(1000, 2000),
            "before reset, API held back");
        check(UpdateLogic.apiQueryAllowed(2000, 2000),
            "at reset, API allowed again");
        check(UpdateLogic.apiQueryAllowed(3000, 2000),
            "after reset, API allowed");
        check(UpdateLogic.apiQuotaLow(0), "quota empty is low");
        check(UpdateLogic.apiQuotaLow(2), "quota nearly gone is low");
        check(!UpdateLogic.apiQuotaLow(3), "quota healthy not low");
        check(!UpdateLogic.apiQuotaLow(-1), "unknown quota not low");
        check(UpdateLogic.rateResetMs(1700000000L) == 1700000000000L,
            "reset epoch seconds to ms");
        check(UpdateLogic.rateResetMs(0) == 0, "no reset stays zero");
        check(UpdateLogic.rateResetMs(-5) == 0, "negative reset zero");

        // End to end shape: stale raw parsed, fresh API parsed.
        String rawJson = "{\"apkSize\":3042666,\"apkUrl\":\"https://"
            + "github.com/ZyroPrimeTools/zyro-compress/releases"
            + "/download/v1.3.3/Zyro-Compress-v1.3.3.apk\",\"notes\":"
            + "\"old\",\"tag\":\"v1.3.3\",\"versionCode\":10,"
            + "\"versionName\":\"1.3.3\"}";
        String apiJson = "{\"tag_name\":\"v1.3.4\",\"body\":\"new\\n"
            + "versionCode: 11\",\"assets\":[{\"name\":"
            + "\"Zyro-Compress-v1.3.4.apk\",\"size\":3046762,"
            + "\"browser_download_url\":\"https://github.com/"
            + "ZyroPrimeTools/zyro-compress/releases/download/"
            + "v1.3.4/Zyro-Compress-v1.3.4.apk\"}]}";
        UpdateLogic.Release best = UpdateLogic.pickNewer(
            UpdateLogic.parseUpdateJson(rawJson),
            UpdateLogic.parseRelease(apiJson));
        check(best.versionCode == 11 && "1.3.4".equals(best.versionName),
            "parsed stale raw vs fresh API, fresh wins");
        check(best.usable(), "winning release usable for banner");

        System.out.println("Feed135Test: " + passed + " passed");
    }
}
