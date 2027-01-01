package com.zyro.compress;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure update rules (no Android imports, unit tested on the JVM):
 * GitHub Releases parsing, version comparison and the
 * never-download-the-same-update-twice decision.
 *
 * Release format (see README + .github/workflows/build-release.yml):
 * tag "v1.0.1", body contains a line "versionCode: 2", and one .apk asset.
 */
public final class UpdateLogic {
    private UpdateLogic() {}

    public static final String REPO = "ZyroPrimeTools/zyro-compress";
    public static final String LATEST_API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";
    // Raw file plus Releases API are BOTH checked (v1.3.5): the raw
    // CDN can serve a stale feed with a 200, and a stale success must
    // never hide a newer release. Higher versionCode wins.
    public static final String UPDATE_JSON_URL =
            "https://raw.githubusercontent.com/" + REPO + "/main/update.json";
    // Third source (v1.5.2): the same update.json through the API
    // contents endpoint with a raw Accept header. It bypasses the
    // raw CDN cache (max-age=300) entirely, so a just pushed feed
    // is visible at once even while the CDN still serves the old
    // copy. Only queried when the first two sources show nothing
    // newer, to save unauthenticated API quota.
    public static final String CONTENTS_API =
            "https://api.github.com/repos/" + REPO
            + "/contents/update.json?ref=main";

    public static final class Release {
        public String tag = "";        // v2.1.0
        public String versionName = ""; // 2.1.0
        public int versionCode = -1;
        public String apkUrl = "";
        public String apkName = "";
        public long apkSize = -1;
        public String apkSha256 = "";
        public String notes = "";

        public boolean usable() {
            return versionCode > 0 && isAllowedDownloadUrl(apkUrl)
                    && apkName.toLowerCase().endsWith(".apk");
        }
    }

    /**
     * Host pin for the APK download: https on github.com or any
     * *.githubusercontent.com host (release assets redirect there).
     * Anything else, including lookalikes such as evilgithub.com or
     * github.com.evil.example, is refused before a byte is fetched.
     */
    public static boolean isAllowedDownloadUrl(String url) {
        String host = httpsHost(url);
        return host != null && (host.equals("github.com")
                || host.endsWith(".githubusercontent.com"));
    }

    /** Host pin for update metadata: download hosts plus api.github.com. */
    public static boolean isAllowedUpdateUrl(String url) {
        String host = httpsHost(url);
        return host != null && (host.equals("api.github.com")
                || isAllowedDownloadUrl(url));
    }

    private static String httpsHost(String url) {
        if (url == null) return null;
        try {
            java.net.URI u = new java.net.URI(url.trim());
            if (!"https".equalsIgnoreCase(u.getScheme())) return null;
            String host = u.getHost();
            return host == null ? null : host.toLowerCase(java.util.Locale.US);
        } catch (Exception e) {
            return null;
        }
    }

    public enum Decision {
        UP_TO_DATE,       // remote is not newer
        DOWNLOAD,         // newer and not downloaded yet
        ALREADY_DOWNLOADED // newer, same file already on the phone: install, never re-download
    }

    /** The no-redownload rule in one place. */
    public static Decision decide(int currentCode, int remoteCode,
                                  int downloadedCode, boolean downloadedFileValid) {
        if (remoteCode <= currentCode) return Decision.UP_TO_DATE;
        if (downloadedCode == remoteCode && downloadedFileValid) {
            return Decision.ALREADY_DOWNLOADED;
        }
        return Decision.DOWNLOAD;
    }

    /** Compare dotted versions: negative, zero or positive. Leading v allowed. */
    public static int compareVersions(String a, String b) {
        int[] pa = parts(a), pb = parts(b);
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? pa[i] : 0;
            int y = i < pb.length ? pb[i] : 0;
            if (x != y) return x < y ? -1 : 1;
        }
        return 0;
    }

    private static int[] parts(String v) {
        if (v == null) return new int[0];
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        String[] bits = s.split("\\.");
        int[] out = new int[bits.length];
        for (int i = 0; i < bits.length; i++) {
            try { out[i] = Integer.parseInt(bits[i].replaceAll("[^0-9]", "")); }
            catch (Exception e) { out[i] = 0; }
        }
        return out;
    }

    /** Parse the GitHub "latest release" JSON without a JSON library. */
    public static Release parseRelease(String json) {
        Release r = new Release();
        if (json == null) return r;
        r.tag = jsonString(json, "tag_name");
        r.versionName = r.tag.startsWith("v") ? r.tag.substring(1) : r.tag;
        String body = jsonString(json, "body");
        r.notes = body;
        Matcher m = Pattern.compile("versionCode\\s*[:=]\\s*(\\d+)")
                .matcher(body);
        if (m.find()) {
            try { r.versionCode = Integer.parseInt(m.group(1)); }
            catch (Exception ignored) { }
        }
        // Walk asset objects; take the first .apk asset.
        Matcher assets = Pattern.compile(
                "\"name\"\\s*:\\s*\"([^\"]+)\"[\\s\\S]*?"
                        + "\"browser_download_url\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(json);
        while (assets.find()) {
            String name = unescape(assets.group(1));
            if (name.toLowerCase().endsWith(".apk")) {
                r.apkName = name;
                r.apkUrl = unescape(assets.group(2));
                break;
            }
        }
        if (!r.apkName.isEmpty()) {
            // Size of that asset: the "size" number before its download URL.
            int urlAt = json.indexOf(r.apkUrl.replace("/", "\\/"));
            if (urlAt < 0) urlAt = json.indexOf(r.apkUrl);
            if (urlAt > 0) {
                Matcher sizes = Pattern.compile("\"size\"\\s*:\\s*(\\d+)")
                        .matcher(json.substring(0, urlAt));
                long last = -1;
                while (sizes.find()) {
                    try { last = Long.parseLong(sizes.group(1)); }
                    catch (Exception ignored) { }
                }
                r.apkSize = last;
            }
        }
        return r;
    }

    /** Parse the repo update.json: {versionCode, versionName, tag, apkUrl, apkSize}. */
    public static Release parseUpdateJson(String json) {
        Release r = new Release();
        if (json == null) return r;
        r.tag = jsonString(json, "tag");
        r.versionName = jsonString(json, "versionName");
        if (r.versionName.isEmpty() && r.tag.startsWith("v")) {
            r.versionName = r.tag.substring(1);
        }
        if (r.tag.isEmpty() && !r.versionName.isEmpty()) {
            r.tag = "v" + r.versionName;
        }
        Matcher code = Pattern.compile("\"versionCode\"\\s*:\\s*(\\d+)").matcher(json);
        if (code.find()) {
            try { r.versionCode = Integer.parseInt(code.group(1)); }
            catch (Exception ignored) { }
        }
        r.notes = jsonString(json, "notes");
        r.apkSha256 = jsonString(json, "apkSha256")
            .toLowerCase(java.util.Locale.US);
        r.apkUrl = jsonString(json, "apkUrl");
        int slash = r.apkUrl.lastIndexOf('/');
        r.apkName = slash >= 0 ? r.apkUrl.substring(slash + 1) : r.apkUrl;
        Matcher size = Pattern.compile("\"apkSize\"\\s*:\\s*(\\d+)").matcher(json);
        if (size.find()) {
            try { r.apkSize = Long.parseLong(size.group(1)); }
            catch (Exception ignored) { }
        }
        return r;
    }

    static String jsonString(String json, String key) {
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
                .matcher(json);
        return m.find() ? unescape(m.group(1)) : "";
    }

    static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                out.append((char) Integer.parseInt(
                                        s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (Exception e) { out.append('u'); }
                        } else out.append('u');
                        break;
                    default: out.append(n);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // ---- Smooth download progress (pure, unit tested) ----

    /** Percent 0..100, or -1 when total is unknown. Never above 100. */
    public static int progressPercent(long done, long total) {
        if (total <= 0) return -1;
        if (done <= 0) return 0;
        long pct = done * 100 / total;
        return pct > 100 ? 100 : (int) pct;
    }

    /** Human size: "254 KB", "1.2 MB". */
    public static String formatBytes(long bytes) {
        if (bytes < 0) return "?";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024.0) + " KB";
        return String.format(java.util.Locale.US, "%.1f MB",
                bytes / (1024.0 * 1024.0));
    }

    /** Human speed: "820 KB/s", "2.4 MB/s", "" when unknown. */
    public static String formatSpeed(long bytesPerSecond) {
        if (bytesPerSecond <= 0) return "";
        return formatBytes(bytesPerSecond) + "/s";
    }

    /**
     * Notification progress throttle: refresh at most every 500 ms,
     * always on the first and the final (100%) update, and whenever the
     * percent jumps by 5 or more so it never looks stuck.
     */
    public static boolean shouldNotifyProgress(long lastMs, int lastPct,
                                               long nowMs, int pct) {
        if (lastPct < 0 || pct >= 100) return true;
        if (pct - lastPct >= 5) return true;
        return nowMs - lastMs >= 500 && pct != lastPct;
    }

    /** Background auto-check throttle: at most once per interval. */
    public static boolean shouldAutoCheck(long lastCheckMs, long nowMs,
                                          long intervalMs) {
        return lastCheckMs <= 0 || nowMs - lastCheckMs >= intervalMs;
    }

    // -------------------------------------- v1.3.2 update freshness
    // The launch check used to be throttled for 15 minutes and the
    // raw feed could be served stale by the CDN, so a just published
    // update never prompted. Launch and manual checks are now always
    // fresh: no throttle, no-cache request headers, and a cache
    // busting query so no layer can hand back an old feed. Only the
    // periodic background job keeps its interval.
    public static final String FRESH_CACHE_CONTROL = "no-cache";

    /** Append a one-time query so CDN and client caches miss. */
    public static String freshUrl(String url, long nowMs) {
        if (url == null) return "";
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + "zyro_ts=" + nowMs;
    }

    /** Launch check runs on every app open when auto check is on. */
    public static boolean launchCheckDue(boolean autoCheckOn,
                                         boolean alreadyRunning) {
        return autoCheckOn && !alreadyRunning;
    }

    // -------------------------------------- v1.3.5 feed freshness
    // Evidence: repo update.json was v1.3.4 while the raw CDN kept
    // serving v1.3.3 even with a cache busting query. The old flow
    // stopped at that stale 200 and only used the API on failure, so
    // the update banner never appeared. Now both sources are read
    // and the higher versionCode wins; a stale feed can delay
    // nothing. The unauthenticated API allows 60 requests/hour/IP,
    // so answers are ETag cached and a rate limit answer backs off
    // until GitHub's reset time instead of retrying hot.

    /** Higher usable release wins; unusable/null never beats usable.
     *  A tie keeps the first (raw feed: concise notes, exact size). */
    public static Release pickNewer(Release a, Release b) {
        boolean au = a != null && a.usable();
        boolean bu = b != null && b.usable();
        if (au && bu) return b.versionCode > a.versionCode ? b : a;
        if (au) return a;
        if (bu) return b;
        if (a == null) return b;
        if (b == null) return a;
        return b.versionCode > a.versionCode ? b : a;
    }

    /** Query the API unless GitHub told us to back off until reset. */
    public static boolean apiQueryAllowed(long nowMs, long resetMs) {
        return apiQueryAllowed(nowMs, resetMs, false);
    }

    /**
     * v1.5.2 root cause: the manual flag reached fetchRelease but
     * was never used, so a manual check obeyed the background
     * rate-limit backoff and the cached API answer (old version)
     * competed against a stale raw CDN feed (also old). Both
     * agreed on the old version and the app said "latest" while
     * v1.5.1 was already published. A manual check is the user
     * explicitly asking now: it always queries fresh and never
     * lets a backoff or a cached answer decide.
     */
    public static boolean apiQueryAllowed(long nowMs, long resetMs,
                                          boolean manual) {
        return manual || resetMs <= 0 || nowMs >= resetMs;
    }

    /** Manual checks send no ETag: no 304 can resurrect the cached
     *  old answer. Background checks keep ETag validation. */
    public static boolean sendEtag(boolean manual) {
        return !manual;
    }

    public enum CheckVerdict {
        UPDATE_AVAILABLE, // a source shows a newer release
        UP_TO_DATE,       // a fresh source confirms nothing newer
        UNCONFIRMED       // only stale/cached answers: never claim latest
    }

    /**
     * "You are on the latest version" needs fresh proof: a source
     * that bypassed caches (manual cache-busted API/contents, an
     * ETag 304 validation, or a raw answer with no cache age).
     * A stale raw 200 plus a cached API answer agreeing on the
     * old version is exactly how v1.5.1 stayed hidden, so that
     * combination is UNCONFIRMED, not up to date. A newer release
     * from any source, even cached, is still offered.
     */
    public static CheckVerdict checkVerdict(int currentCode,
                                            int bestCode,
                                            boolean freshProof) {
        if (bestCode > currentCode) {
            return CheckVerdict.UPDATE_AVAILABLE;
        }
        return freshProof ? CheckVerdict.UP_TO_DATE
                : CheckVerdict.UNCONFIRMED;
    }

    /** A response is fresh proof when it validated (304) or came
     *  with no cache age. Age -1 means the header was absent. */
    public static boolean isFreshProof(int httpCode, long ageSeconds) {
        if (httpCode == 304) return true;
        return httpCode == 200 && ageSeconds <= 0;
    }

    public static final String UNCONFIRMED_MESSAGE =
            "Could not confirm the latest version right now. "
            + "GitHub may be busy or still updating. "
            + "Tap Check for updates again in a little while.";

    /** Back off when the remaining quota is nearly gone, so the
     *  last requests stay for a manual check after reset. */
    public static boolean apiQuotaLow(long remaining) {
        return remaining >= 0 && remaining <= 2;
    }

    /** X-RateLimit-Reset is epoch seconds; convert, never negative. */
    public static long rateResetMs(long resetEpochSeconds) {
        return resetEpochSeconds > 0 ? resetEpochSeconds * 1000L : 0;
    }

    // -------------------------------------- v1.3.3 update experience
    // Flexible-update pattern (Android in-app update guidance):
    // tell the user in the app first, download in the background
    // while they keep working, then ask once to install. Later is
    // remembered per version, never a nag loop.

    /** Banner shows only for a newer release the user has not
     *  dismissed with Later. A newer release after that shows again. */
    public static boolean shouldShowBanner(int currentCode, int remoteCode,
                                           int dismissedCode) {
        return remoteCode > currentCode && remoteCode != dismissedCode;
    }

    /** True once after installing a newer build over an older one. */
    public static boolean justUpdated(int lastSeenCode, int currentCode) {
        return lastSeenCode > 0 && currentCode > lastSeenCode;
    }

    /** Short what's-new for banner/sheet: first lines, no versionCode
     *  line, no markdown marks, never empty-handed. */
    public static String shortNotes(String notes, int maxLines) {
        if (notes == null) return "";
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (String line : notes.split("\n")) {
            String t = line.trim()
                    .replaceAll("^[#>*\\-\\s]+", "")
                    .replace("**", "").trim();
            if (t.isEmpty() || t.startsWith("versionCode")) continue;
            if (count >= Math.max(1, maxLines)) break;
            if (out.length() > 0) out.append("\n");
            out.append(t);
            count++;
        }
        return out.toString();
    }

    public enum Failure {
        NO_INTERNET, TIMEOUT, SERVER_BUSY, NOT_READY, STORAGE,
        CORRUPT, CANCELLED, UNKNOWN
    }

    /** One friendly line per failure, with the next step. Raw codes
     *  and exception text never reach the user. */
    public static String friendlyFailure(Failure f) {
        switch (f) {
            case NO_INTERNET:
                return "No internet connection. Check your connection "
                        + "and tap Retry.";
            case TIMEOUT:
                return "The connection is too slow right now. "
                        + "Tap Retry to continue the download.";
            case SERVER_BUSY:
                return "GitHub is busy right now. Please wait a little "
                        + "and tap Retry.";
            case NOT_READY:
                return "The update is not ready on the server yet. "
                        + "Please try again in a little while.";
            case STORAGE:
                return "Not enough free storage for the update. "
                        + "Free some space and tap Retry.";
            case CORRUPT:
                return "The downloaded file was damaged, so it was "
                        + "removed. Tap Retry to download it fresh.";
            case CANCELLED:
                return "Download cancelled. You can resume it any time.";
            default:
                return "Something went wrong with the update. "
                        + "Tap Retry to try again.";
        }
    }

    /** Map an HTTP status to a friendly failure kind. */
    public static Failure failureForHttp(int code) {
        if (code == 403 || code == 429) return Failure.SERVER_BUSY;
        if (code == 404) return Failure.NOT_READY;
        if (code >= 500) return Failure.SERVER_BUSY;
        return Failure.UNKNOWN;
    }

    /** Resume only from a real partial file, with a Range request. */
    public static String rangeHeader(long partBytes) {
        return partBytes > 0 ? "bytes=" + partBytes + "-" : null;
    }

    /** 206 means the server honoured Range: append. 200 with a
     *  partial means start over cleanly, never append a full file. */
    public static boolean appendPartial(int httpCode, long partBytes) {
        return httpCode == 206 && partBytes > 0;
    }

    /** Enough room for the APK plus working space. */
    public static boolean hasStorage(long freeBytes, long apkBytes) {
        long need = apkBytes > 0 ? apkBytes + 8L * 1024 * 1024
                : 32L * 1024 * 1024;
        return freeBytes >= need;
    }

    /** Settings/banner action label per updater state name. */
    public static String actionLabel(String state, String version,
                                     int percent) {
        if ("READY".equals(state)) return "Install update " + version;
        if ("AVAILABLE".equals(state)) return "Update " + version;
        if ("DOWNLOADING".equals(state)) {
            return "Cancel download  " + Math.max(0, percent) + "%";
        }
        if ("CHECKING".equals(state)) return "Checking...";
        if ("FAILED".equals(state)) return "Retry update";
        return "Check for updates";
    }
}
