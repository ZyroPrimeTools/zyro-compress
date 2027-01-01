package com.zyro.compress;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * In-app updater from GitHub Releases (ZyroPrimeTools/zyro-compress).
 *
 * Rules the owner asked for:
 * - checks in the background too (fresh check on every app start,
 *   manual check always fresh, plus the periodic job),
 * - a downloaded update is NEVER downloaded again: the file, its
 *   versionCode and its SHA-256 are kept in prefs, and a valid copy
 *   goes straight to the Install button,
 * - before install, the APK is verified: same package name, expected
 *   versionCode, and the same signing certificate as the running app.
 *
 * Internet is used only for this check/download. Tools stay offline.
 */
public final class Updater {
    private Updater() {}

    public static final String PREFS = "zyro_updates";
    public static final String KEY_AUTO = "auto_update_check";
    public static final String KEY_LAST_CHECK = "update_last_check";
    public static final String KEY_DL_CODE = "update_downloaded_code";
    public static final String KEY_DL_SHA = "update_downloaded_sha256";
    public static final String KEY_DL_NAME = "update_downloaded_name";
    public static final String KEY_REMOTE_CODE = "update_remote_code";
    public static final String KEY_REMOTE_NAME = "update_remote_name";
    public static final String KEY_REMOTE_URL = "update_remote_url";
    public static final String KEY_REMOTE_SIZE = "update_remote_size";
    public static final String KEY_REMOTE_NOTES = "update_remote_notes";
    public static final String KEY_DISMISSED_CODE = "update_dismissed_code";
    public static final String KEY_LAST_SEEN_CODE = "update_last_seen_code";
    // v1.3.5: cached Releases API answer + ETag + rate limit backoff,
    // so a stale raw feed can never hide a newer release.
    public static final String KEY_API_ETAG = "update_api_etag";
    public static final String KEY_API_RESET = "update_api_reset_ms";
    public static final String KEY_API_CODE = "update_api_code";
    public static final String KEY_API_NAME = "update_api_name";
    public static final String KEY_API_URL = "update_api_url";
    public static final String KEY_API_SIZE = "update_api_size";
    public static final String KEY_API_NOTES = "update_api_notes";
    public static final int NOTIFICATION_ID = 7001;
    private static final String CHANNEL = "updates";

    // Live update state, readable when Settings is opened mid-download.
    public enum State { IDLE, CHECKING, AVAILABLE, DOWNLOADING, READY, FAILED }
    private static volatile State state = State.IDLE;
    private static volatile int statePercent = -1;
    private static volatile long stateSpeed = 0;
    private static volatile String stateVersion = "";
    private static volatile String stateMessage = "";
    private static volatile long stateDone = 0;
    private static volatile long stateTotal = 0;
    private static volatile boolean cancelRequested = false;
    private static volatile HttpURLConnection activeDownload;
    private static final java.util.concurrent.atomic.AtomicBoolean RUNNING =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    public static State state() { return state; }
    public static int statePercent() { return statePercent; }
    public static long stateSpeed() { return stateSpeed; }
    public static String stateVersion() { return stateVersion; }
    public static String stateMessage() { return stateMessage; }
    public static long stateDone() { return stateDone; }
    public static long stateTotal() { return stateTotal; }

    /** Later: remember this version only. A newer release shows again. */
    public static void dismissVersion(Context ctx, int versionCode) {
        prefs(ctx.getApplicationContext()).edit()
                .putInt(KEY_DISMISSED_CODE, versionCode).apply();
    }

    public static int dismissedVersion(Context ctx) {
        return prefs(ctx.getApplicationContext())
                .getInt(KEY_DISMISSED_CODE, -1);
    }

    public static boolean isDismissed(Context ctx, int versionCode) {
        return dismissedVersion(ctx) == versionCode;
    }

    /** Cancel the running download. The partial file stays, so the
     *  next tap resumes instead of starting from zero. */
    public static void cancelDownload(Context ctx) {
        cancelRequested = true;
        HttpURLConnection conn = activeDownload;
        if (conn != null) {
            try { conn.disconnect(); } catch (Exception ignored) { }
        }
        if (state == State.DOWNLOADING) {
            setState(State.AVAILABLE, -1, stateVersion,
                    UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.CANCELLED));
        }
        cancelNotification(ctx.getApplicationContext());
    }

    /** Once after installing over an older build: "Updated to vX".
     *  Returns the version name to celebrate, or null. Records the
     *  current code either way so it shows exactly once. */
    public static String consumeJustUpdated(Context ctx) {
        Context c = ctx.getApplicationContext();
        int current = currentVersionCode(c);
        int lastSeen = prefs(c).getInt(KEY_LAST_SEEN_CODE, 0);
        prefs(c).edit().putInt(KEY_LAST_SEEN_CODE, current).apply();
        return UpdateLogic.justUpdated(lastSeen, current)
                ? currentVersionName(c) : null;
    }

    private static void setState(State st, int pct, String version, String msg) {
        state = st; statePercent = pct;
        if (version != null) stateVersion = version;
        if (msg != null) stateMessage = msg;
        if (st != State.DOWNLOADING) stateSpeed = 0;
    }

    public interface Callback {
        void onStatus(String status);
        void onProgress(int percent); // -1 hides progress
        /** Live download detail for the Settings progress bar. */
        default void onDownloadProgress(int percent, long done, long total,
                                        long speedBps) { }
        /** Newer update found, not downloaded yet: prompt the user first. */
        default void onUpdateAvailable(UpdateLogic.Release rel) { }
        void onReadyToInstall(File apk, String versionName);
        void onUpToDate(String versionName);
        void onError(String message);
    }

    /** Channel constructor is API 26; older Android uses plain. */
    private static android.app.Notification.Builder
            notificationBuilder(Context c) {
        notificationManager(c);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            return new android.app.Notification.Builder(c, CHANNEL);
        }
        return new android.app.Notification.Builder(c);
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean autoCheck(Context c) {
        return prefs(c).getBoolean(KEY_AUTO, true);
    }

    public static int currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager()
                    .getPackageInfo(c.getPackageName(), 0);
            return versionCodeOf(pi);
        } catch (Exception e) { return 0; }
    }

    public static String currentVersionName(Context c) {
        try {
            return c.getPackageManager()
                    .getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) { return ""; }
    }

    public static File updateDir(Context c) {
        File d = new File(c.getCacheDir(), "updates");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File updateFile(Context c, int versionCode) {
        return new File(updateDir(c), "update-" + versionCode + ".apk");
    }

    /** Valid = file exists, hash matches prefs, package/version/signing match. */
    public static boolean downloadedFileValid(Context c, int versionCode) {
        File f = updateFile(c, versionCode);
        if (!f.isFile() || f.length() < 100_000) return false;
        String savedSha = prefs(c).getString(KEY_DL_SHA, "");
        if (savedSha == null || savedSha.isEmpty()) return false;
        try {
            if (!savedSha.equals(sha256(f))) return false;
        } catch (Exception e) { return false; }
        return verifyApk(c, f, versionCode) == null;
    }

    /** Returns null when the APK is safe to offer, else a plain reason. */
    public static String verifyApk(Context c, File apk, int expectedCode) {
        try {
            PackageManager pm = c.getPackageManager();
            int flags = android.os.Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            if (archive == null) return "Downloaded file is not a valid app package.";
            if (!c.getPackageName().equals(archive.packageName)) {
                return "Update package does not match this app.";
            }
            if (versionCodeOf(archive) != expectedCode) {
                return "Update version does not match the release.";
            }
            PackageInfo current = pm.getPackageInfo(c.getPackageName(), flags);
            String a = certHash(archive), b = certHash(current);
            if (a == null || !a.equals(b)) {
                return "Update is signed with a different key. Install blocked.";
            }
            return null;
        } catch (Exception e) {
            return "Could not verify the update file.";
        }
    }

    /** getLongVersionCode is API 28; older Android uses the field. */
    private static int versionCodeOf(PackageInfo pi) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            return (int) pi.getLongVersionCode();
        }
        return pi.versionCode;
    }

    private static String certHash(PackageInfo pi) {
        try {
            Signature[] sigs;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                sigs = pi.signingInfo == null ? null
                    : pi.signingInfo.getApkContentsSigners();
            } else {
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length != 1) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(sigs[0].toByteArray()));
        } catch (Exception e) { return null; }
    }

    public static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return hex(md.digest());
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    private static void deleteOlderUpdates(Context c, int keepCode) {
        File[] files = updateDir(c).listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.getName().equals("update-" + keepCode + ".apk")) f.delete();
        }
    }

    /**
     * Check flow on a background thread: report up to date, reuse the
     * already-downloaded file (no download), or report the available
     * update so the UI can prompt. Downloading starts only after the
     * user confirms, via downloadUpdate below.
     */
    /** Returns false when a check/download is already running (the caller,
     *  e.g. the background job, must then finish immediately). */
    public static boolean checkAndPrepare(Context ctx, boolean manual,
                                          Callback cb) {
        Context c = ctx.getApplicationContext();
        if (!RUNNING.compareAndSet(false, true)) {
            cb.onStatus(state == State.DOWNLOADING
                    ? "Update is already downloading... " + statePercent + "%"
                    : "Update check is already running...");
            return false;
        }
        new Thread(() -> {
            try {
                cleanupStaleUpdates(c);
                setState(State.CHECKING, -1, null, "Checking for updates...");
                cb.onStatus("Checking GitHub for updates...");
                UpdateLogic.Release rel = fetchRelease(c, manual, cb);
                if (rel == null) return; // error already reported
                prefs(c).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                        .putInt(KEY_REMOTE_CODE, rel.versionCode)
                        .putString(KEY_REMOTE_NAME, rel.versionName)
                        .putString(KEY_REMOTE_URL, rel.apkUrl)
                        .putLong(KEY_REMOTE_SIZE, rel.apkSize)
                        .putString(KEY_REMOTE_NOTES, rel.notes)
                        .apply();
                if (!rel.usable()) {
                    setState(State.FAILED, -1, rel.versionName,
                            "Latest release is not a usable update yet.");
                    cb.onError("Latest release is not a usable update yet.");
                    return;
                }
                int current = currentVersionCode(c);
                int downloaded = prefs(c).getInt(KEY_DL_CODE, -1);
                boolean valid = downloaded == rel.versionCode
                        && downloadedFileValid(c, rel.versionCode);
                UpdateLogic.Decision d = UpdateLogic.decide(
                        current, rel.versionCode, downloaded, valid);
                if (d == UpdateLogic.Decision.UP_TO_DATE) {
                    setState(State.IDLE, -1, rel.versionName,
                            "You are on the latest version.");
                    cancelNotification(c);
                    cb.onUpToDate(currentVersionName(c));
                    return;
                }
                if (d == UpdateLogic.Decision.ALREADY_DOWNLOADED) {
                    // The owner's rule: never download the same update again.
                    cb.onStatus("Update " + rel.versionName
                            + " is already downloaded. No need to download again.");
                    setState(State.READY, 100, rel.versionName,
                            "Update ready to install.");
                    notifyUpdateReady(c, rel.versionName);
                    cb.onReadyToInstall(updateFile(c, rel.versionCode),
                            rel.versionName);
                    return;
                }
                // Prompt first: nothing downloads until the user confirms.
                setState(State.AVAILABLE, -1, rel.versionName,
                        "Update " + rel.versionName + " is available.");
                cb.onUpdateAvailable(rel);
                return;
            } catch (Exception e) {
                cb.onProgress(-1);
                String msg = UpdateLogic.friendlyFailure(
                        UpdateLogic.Failure.NO_INTERNET);
                setState(State.FAILED, -1, null, msg);
                cb.onError(msg);
            } finally {
                // Last-checked time is saved on failure too, so a failing
                // background check backs off instead of retrying hot.
                prefs(c).edit()
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                        .apply();
                RUNNING.set(false);
            }
        }).start();
        return true;
    }


    /** The last update found by a check, rebuilt from prefs so the
     *  prompt can show after a notification tap or app restart. */
    public static UpdateLogic.Release pendingRelease(Context ctx) {
        Context c = ctx.getApplicationContext();
        UpdateLogic.Release rel = new UpdateLogic.Release();
        rel.versionCode = prefs(c).getInt(KEY_REMOTE_CODE, -1);
        rel.versionName = prefs(c).getString(KEY_REMOTE_NAME, "");
        rel.tag = rel.versionName.isEmpty() ? "" : "v" + rel.versionName;
        rel.apkUrl = prefs(c).getString(KEY_REMOTE_URL, "");
        rel.apkSize = prefs(c).getLong(KEY_REMOTE_SIZE, -1);
        rel.notes = prefs(c).getString(KEY_REMOTE_NOTES, "");
        int slash = rel.apkUrl.lastIndexOf('/');
        rel.apkName = slash >= 0 ? rel.apkUrl.substring(slash + 1) : rel.apkUrl;
        return rel;
    }

    public static long lastCheckMs(Context ctx) {
        return prefs(ctx.getApplicationContext()).getLong(KEY_LAST_CHECK, 0);
    }

    public static void setAutoCheck(Context ctx, boolean on) {
        Context c = ctx.getApplicationContext();
        prefs(c).edit().putBoolean(KEY_AUTO, on).apply();
        scheduleBackgroundCheck(c);
    }

    /**
     * Download the confirmed update once, in the background, with a
     * progress notification, then verify package, higher versionCode
     * and signing certificate before offering install. A valid copy
     * already on the phone is reused, never downloaded again.
     */
    public static boolean downloadUpdate(Context ctx,
                                         final UpdateLogic.Release rel,
                                         Callback cb) {
        Context c = ctx.getApplicationContext();
        if (rel == null || !rel.usable()
                || rel.versionCode <= currentVersionCode(c)) {
            cb.onError("This update is no longer available.");
            return false;
        }
        if (!RUNNING.compareAndSet(false, true)) {
            cb.onStatus("Update is already downloading... " + statePercent + "%");
            return false;
        }
        cancelRequested = false;
        new Thread(() -> {
            File partFile = null;
            try {
                int downloaded = prefs(c).getInt(KEY_DL_CODE, -1);
                if (downloaded == rel.versionCode
                        && downloadedFileValid(c, rel.versionCode)) {
                    setState(State.READY, 100, rel.versionName,
                            "Update ready to install.");
                    notifyUpdateReady(c, rel.versionName);
                    cb.onReadyToInstall(updateFile(c, rel.versionCode),
                            rel.versionName);
                    return;
                }
                long free = updateDir(c).getUsableSpace();
                long already = new File(updateDir(c),
                        "update-" + rel.versionCode + ".part").length();
                if (!UpdateLogic.hasStorage(free,
                        Math.max(0, rel.apkSize - already))) {
                    String msg = UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.STORAGE);
                    failDownload(c, rel.versionName, msg);
                    cb.onError(msg);
                    return;
                }
                setState(State.DOWNLOADING, 0, rel.versionName,
                        "Downloading update " + rel.versionName + "...");
                notifyDownloading(c, rel.versionName, -1, 0, rel.apkSize, 0);
                cb.onStatus("Downloading update " + rel.versionName + "...");
                File target = updateFile(c, rel.versionCode);
                File part = new File(updateDir(c),
                        "update-" + rel.versionCode + ".part");
                partFile = part;
                download(c, rel.versionName, rel.apkUrl, part, rel.apkSize, cb);
                if (part.length() < 100_000) {
                    // Too small to be our APK: damaged, remove it so
                    // Retry downloads fresh instead of resuming junk.
                    part.delete();
                    String msg = UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.CORRUPT);
                    failDownload(c, rel.versionName, msg);
                    cb.onError(msg);
                    return;
                }
                // Exact size + hash enforced when feed gives them.
                if (rel.apkSize > 0 && part.length() != rel.apkSize) {
                    part.delete();
                    String msg = UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.CORRUPT);
                    failDownload(c, rel.versionName, msg);
                    cb.onError(msg);
                    return;
                }
                if (rel.apkSha256 != null && rel.apkSha256.length() == 64
                        && !rel.apkSha256.equals(sha256(part))) {
                    part.delete();
                    String msg = UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.CORRUPT);
                    failDownload(c, rel.versionName, msg);
                    cb.onError(msg);
                    return;
                }
                String problem = verifyApk(c, part, rel.versionCode);
                if (problem != null) {
                    part.delete();
                    String msg = UpdateLogic.friendlyFailure(
                            UpdateLogic.Failure.CORRUPT);
                    failDownload(c, rel.versionName, msg);
                    cb.onError(msg);
                    return;
                }
                String sha = sha256(part);
                if (target.exists()) target.delete();
                if (!part.renameTo(target)) {
                    failDownload(c, rel.versionName,
                            "Could not save the update file.");
                    cb.onError("Could not save the update file.");
                    return;
                }
                deleteOlderUpdates(c, rel.versionCode);
                prefs(c).edit()
                        .putInt(KEY_DL_CODE, rel.versionCode)
                        .putString(KEY_DL_SHA, sha)
                        .putString(KEY_DL_NAME, rel.versionName)
                        .apply();
                cb.onProgress(100);
                setState(State.READY, 100, rel.versionName,
                        "Update ready to install.");
                cb.onStatus("Update " + rel.versionName
                        + " downloaded and verified.");
                notifyUpdateReady(c, rel.versionName);
                cb.onReadyToInstall(target, rel.versionName);
            } catch (Exception e) {
                // Partial file stays for resume, except a too-large
                // stream which can never become our APK.
                if (partFile != null
                        && partFile.length() > MAX_DOWNLOAD_BYTES) {
                    partFile.delete();
                }
                cb.onProgress(-1);
                if (cancelRequested) {
                    setState(State.AVAILABLE, -1, rel.versionName,
                            UpdateLogic.friendlyFailure(
                                    UpdateLogic.Failure.CANCELLED));
                    cb.onStatus(stateMessage);
                    return;
                }
                UpdateLogic.Failure kind =
                        e instanceof java.net.SocketTimeoutException
                                ? UpdateLogic.Failure.TIMEOUT
                        : e instanceof java.io.IOException
                                && e.getMessage() != null
                                && e.getMessage().startsWith("HTTP ")
                                ? UpdateLogic.failureForHttp(Integer.parseInt(
                                        e.getMessage().substring(5).trim()))
                        : UpdateLogic.Failure.NO_INTERNET;
                String msg = UpdateLogic.friendlyFailure(kind);
                failDownload(c, rel.versionName, msg);
                cb.onError(msg);
            } finally {
                activeDownload = null;
                RUNNING.set(false);
            }
        }).start();
        return true;
    }

    /** Background check found an update: notify, tap opens the prompt. */
    public static void notifyUpdateAvailable(Context c, String versionName) {
        UpdateLogic.Release rel = pendingRelease(c);
        if (isDismissed(c, rel.versionCode)) return;
        try {
            NotificationManager nm = notificationManager(c);
            if (nm == null) return;
            String size = rel.apkSize > 0
                    ? "  \u2022  " + UpdateLogic.formatBytes(rel.apkSize) : "";
            String notes = UpdateLogic.shortNotes(rel.notes, 2);
            android.app.Notification.Builder b =
                    notificationBuilder(c)
                            .setSmallIcon(android.R.drawable.stat_sys_download)
                            .setContentTitle("Zyro Compress update available")
                            .setContentText("Version " + versionName + size
                                    + ". Tap to see what is new.")
                            .setContentIntent(openAppIntent(c, 7, "prompt_update"))
                            .addAction(new android.app.Notification.Action.Builder(
                                    android.R.drawable.stat_sys_download,
                                    "Update",
                                    openAppIntent(c, 10, "prompt_update"))
                                    .build())
                            .addAction(new android.app.Notification.Action.Builder(
                                    android.R.drawable.ic_menu_close_clear_cancel,
                                    "Later",
                                    actionIntent(c, 11,
                                            UpdateActionReceiver.ACTION_LATER,
                                            rel.versionCode))
                                    .build())
                            .setAutoCancel(true)
                            .setOnlyAlertOnce(true);
            if (!notes.isEmpty()) {
                b.setStyle(new android.app.Notification.BigTextStyle()
                        .bigText("Version " + versionName + size
                                + "\n" + notes));
            }
            nm.notify(NOTIFICATION_ID, b.build());
        } catch (Exception ignored) { }
    }

    private static PendingIntent actionIntent(Context c, int requestCode,
                                              String action, int code) {
        Intent i = new Intent(c, UpdateActionReceiver.class);
        i.setAction(action);
        i.putExtra(UpdateActionReceiver.EXTRA_CODE, code);
        return PendingIntent.getBroadcast(c, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Delete leftovers that can never be used again: partial downloads,
     * and a downloaded update that is no longer newer than the installed
     * app (the normal case right after installing it), with its prefs.
     * Safe to call when no download is running.
     */
    public static void cleanupStaleUpdates(Context ctx) {
        Context c = ctx.getApplicationContext();
        try {
            int current = currentVersionCode(c);
            int downloaded = prefs(c).getInt(KEY_DL_CODE, -1);
            if (downloaded >= 0 && downloaded <= current) {
                updateFile(c, downloaded).delete();
                prefs(c).edit()
                        .remove(KEY_DL_CODE)
                        .remove(KEY_DL_SHA)
                        .remove(KEY_DL_NAME)
                        .apply();
            }
            File[] files = updateDir(c).listFiles();
            if (files != null) {
                for (File f : files) {
                    String n = f.getName();
                    if (n.endsWith(".part")) {
                        // Keep a newer partial: Retry resumes it with a
                        // Range request instead of starting from zero.
                        try {
                            int code = Integer.parseInt(n.substring(7,
                                    n.length() - 5));
                            if (code <= current) f.delete();
                        } catch (Exception ignored) { f.delete(); }
                    } else if (n.startsWith("update-")
                            && n.endsWith(".apk")) {
                        try {
                            int code = Integer.parseInt(n.substring(7,
                                    n.length() - 4));
                            if (code <= current) f.delete();
                        } catch (Exception ignored) { }
                    }
                }
            }
        } catch (Exception ignored) { }
    }

    /**
     * All sources, higher versionCode wins (v1.3.5, v1.5.2). The raw CDN
     * served a stale update.json with a 200 even cache-busted, and
     * the old flow stopped there, so a published update never
     * prompted. The Releases API is read on every check too, ETag
     * cached, with backoff until GitHub's rate limit reset; the
     * last API answer is kept and still competes while backing
     * off, so a known newer release is never lost. One source
     * failing never hides the other. Returns null only when both
     * fail, after reporting one friendly error.
     */
    private static UpdateLogic.Release fetchRelease(Context c,
                                                    boolean manual,
                                                    Callback cb) {
        // v1.5.2: manual means fresh, always. The old code took
        // the manual flag and never used it, so a manual check
        // obeyed the background rate-limit backoff, the cached
        // API answer (old version) competed with a stale raw CDN
        // feed (old version, max-age=300), both agreed, and the
        // app claimed "latest" while v1.5.1 was published.
        // Now: manual bypasses backoff, sends no ETag, cache
        // busts every source, and a third source (update.json via
        // the API contents endpoint, no CDN cache) is read when
        // the first two show nothing newer. "Latest" is claimed
        // only with fresh proof, never from stale agreement.
        boolean freshProof = false;
        UpdateLogic.Release raw = null;
        Exception rawError = null;
        HttpURLConnection conn = null;
        try {
            conn = openFresh(UpdateLogic.UPDATE_JSON_URL);
            int rawHttp = conn.getResponseCode();
            if (rawHttp == 200) {
                raw = UpdateLogic.parseUpdateJson(
                        readAll(conn.getInputStream()));
                // Raw alone is never fresh proof: its CDN served
                // a stale 200 even cache busted before. It can
                // offer a newer release, it cannot confirm latest.
                // Only the API sources below can do that.
            }
        } catch (Exception e) {
            rawError = e;
        } finally {
            if (conn != null) conn.disconnect();
        }

        UpdateLogic.Release api = cachedApiRelease(c);
        Exception apiError = null;
        int apiHttp = -1;
        long now = System.currentTimeMillis();
        long reset = prefs(c).getLong(KEY_API_RESET, 0);
        if (UpdateLogic.apiQueryAllowed(now, reset, manual)) {
            conn = null;
            try {
                // Manual: cache busting query, no ETag, so neither
                // the API edge cache (s-maxage=60) nor a 304 can
                // hand back the old answer. Background keeps ETag
                // validation, which is itself fresh proof.
                String etag = UpdateLogic.sendEtag(manual)
                        ? prefs(c).getString(KEY_API_ETAG, "") : "";
                conn = open(manual
                        ? UpdateLogic.freshUrl(UpdateLogic.LATEST_API, now)
                        : UpdateLogic.LATEST_API,
                        new String[][]{
                            {"Cache-Control",
                                UpdateLogic.FRESH_CACHE_CONTROL},
                            {"Pragma", "no-cache"},
                            etag != null && !etag.isEmpty()
                                ? new String[]{"If-None-Match", etag}
                                : null});
                apiHttp = conn.getResponseCode();
                if (apiHttp == 200) {
                    UpdateLogic.Release fresh = UpdateLogic.parseRelease(
                            readAll(conn.getInputStream()));
                    if (fresh.usable()) {
                        api = fresh;
                        cacheApiRelease(c, fresh,
                                conn.getHeaderField("ETag"));
                        freshProof = true;
                    }
                } else if (apiHttp == 304) {
                    // Validated unchanged by GitHub itself.
                    freshProof = true;
                } else if (apiHttp == 403 || apiHttp == 429) {
                    rememberRateReset(c, conn);
                }
                if (UpdateLogic.apiQuotaLow(
                        headerLong(conn, "X-RateLimit-Remaining"))) {
                    rememberRateReset(c, conn);
                }
            } catch (Exception e) {
                apiError = e;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        UpdateLogic.Release best = UpdateLogic.pickNewer(raw, api);
        int current = currentVersionCode(c);

        // Third source, only when nothing newer is known yet and
        // querying is allowed: update.json through the contents
        // API, which has no raw CDN cache in front of it.
        if ((best == null || !best.usable()
                || best.versionCode <= current)
                && UpdateLogic.apiQueryAllowed(
                        System.currentTimeMillis(),
                        prefs(c).getLong(KEY_API_RESET, 0), manual)) {
            conn = null;
            try {
                conn = open(UpdateLogic.freshUrl(
                        UpdateLogic.CONTENTS_API,
                        System.currentTimeMillis()),
                        new String[][]{
                            {"Cache-Control",
                                UpdateLogic.FRESH_CACHE_CONTROL},
                            {"Pragma", "no-cache"},
                            {"Accept",
                                "application/vnd.github.raw+json"}});
                int contentsHttp = conn.getResponseCode();
                if (contentsHttp == 200) {
                    UpdateLogic.Release feed =
                            UpdateLogic.parseUpdateJson(
                                    readAll(conn.getInputStream()));
                    if (feed.usable()) {
                        best = UpdateLogic.pickNewer(best, feed);
                        freshProof = true;
                    }
                } else if (contentsHttp == 403
                        || contentsHttp == 429) {
                    rememberRateReset(c, conn);
                    if (apiHttp < 0) apiHttp = contentsHttp;
                }
            } catch (Exception e) {
                if (apiError == null) apiError = e;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        if (best != null && best.usable()) {
            if (UpdateLogic.checkVerdict(current, best.versionCode,
                    freshProof)
                    == UpdateLogic.CheckVerdict.UNCONFIRMED) {
                // Only stale or cached answers, all showing the
                // installed version. That is not proof of latest.
                setState(State.FAILED, -1, null,
                        UpdateLogic.UNCONFIRMED_MESSAGE);
                cb.onError(UpdateLogic.UNCONFIRMED_MESSAGE);
                return null;
            }
            return best;
        }
        if (best != null && (raw != null || api != null)) return best;
        UpdateLogic.Failure kind;
        if (apiHttp > 0) {
            kind = UpdateLogic.failureForHttp(apiHttp);
        } else if (apiError instanceof java.net.SocketTimeoutException
                || rawError instanceof java.net.SocketTimeoutException) {
            kind = UpdateLogic.Failure.TIMEOUT;
        } else {
            kind = UpdateLogic.Failure.NO_INTERNET;
        }
        String msg = UpdateLogic.friendlyFailure(kind);
        setState(State.FAILED, -1, null, msg);
        cb.onError(msg);
        return null;
    }

    private static long headerLong(HttpURLConnection conn, String name) {
        try {
            String v = conn.getHeaderField(name);
            return v == null ? -1 : Long.parseLong(v.trim());
        } catch (Exception e) { return -1; }
    }

    private static void rememberRateReset(Context c,
                                          HttpURLConnection conn) {
        long reset = UpdateLogic.rateResetMs(
                headerLong(conn, "X-RateLimit-Reset"));
        if (reset > System.currentTimeMillis()) {
            prefs(c).edit().putLong(KEY_API_RESET, reset).apply();
        }
    }

    private static UpdateLogic.Release cachedApiRelease(Context c) {
        int code = prefs(c).getInt(KEY_API_CODE, -1);
        if (code <= 0) return null;
        UpdateLogic.Release rel = new UpdateLogic.Release();
        rel.versionCode = code;
        rel.versionName = prefs(c).getString(KEY_API_NAME, "");
        rel.tag = rel.versionName.isEmpty() ? "" : "v" + rel.versionName;
        rel.apkUrl = prefs(c).getString(KEY_API_URL, "");
        rel.apkSize = prefs(c).getLong(KEY_API_SIZE, -1);
        rel.notes = prefs(c).getString(KEY_API_NOTES, "");
        int slash = rel.apkUrl.lastIndexOf('/');
        rel.apkName = slash >= 0 ? rel.apkUrl.substring(slash + 1)
                : rel.apkUrl;
        return rel.usable() ? rel : null;
    }

    private static void cacheApiRelease(Context c,
                                        UpdateLogic.Release rel,
                                        String etag) {
        SharedPreferences.Editor e = prefs(c).edit()
                .putInt(KEY_API_CODE, rel.versionCode)
                .putString(KEY_API_NAME, rel.versionName)
                .putString(KEY_API_URL, rel.apkUrl)
                .putLong(KEY_API_SIZE, rel.apkSize)
                .putString(KEY_API_NOTES, rel.notes);
        if (etag != null && !etag.isEmpty()) {
            e.putString(KEY_API_ETAG, etag);
        }
        e.apply();
    }

    /**
     * Metadata fetch that can never be served stale: cache busting
     * query, no-cache request headers and client cache disabled.
     * A just published update must prompt on the next app open, not
     * after a CDN or client cache expires.
     */
    private static HttpURLConnection openFresh(String url) throws Exception {
        return open(UpdateLogic.freshUrl(url,
                System.currentTimeMillis()),
                new String[][]{
                    {"Cache-Control",
                        UpdateLogic.FRESH_CACHE_CONTROL},
                    {"Pragma", "no-cache"}});
    }

    private static HttpURLConnection open(String url) throws Exception {
        return open(url, null);
    }

    // Caller headers are set BEFORE getResponseCode() connects;
    // setting them on the returned connection throws
    // IllegalStateException: Already connected (re-audit F-1).
    private static HttpURLConnection open(String url,
            String[][] headers) throws Exception {
        // Manual redirects, host pin re-checked every hop (D-21).
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            if (!UpdateLogic.isAllowedUpdateUrl(current)) {
                throw new java.io.IOException("Blocked update host");
            }
            HttpURLConnection conn =
                (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept",
                "application/vnd.github+json");
            conn.setRequestProperty("User-Agent",
                "ZyroCompress-Updater");
            if (headers != null) {
                for (String[] h : headers) {
                    if (h != null && h.length == 2) {
                        conn.setRequestProperty(h[0], h[1]);
                    }
                }
            }
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new java.io.IOException(
                        "Redirect without location");
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new java.io.IOException("Too many redirects");
    }

    /**
     * Open the APK download following redirects MANUALLY, re-checking the
     * host pin on every hop (github.com redirects to
     * objects.githubusercontent.com; anything else is refused).
     */
    private static HttpURLConnection openDownload(String url,
                                                  long resumeFrom)
            throws Exception {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            if (!UpdateLogic.isAllowedDownloadUrl(current)) {
                throw new java.io.IOException("Blocked download host");
            }
            HttpURLConnection conn =
                    (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "ZyroCompress-Updater");
            String range = UpdateLogic.rangeHeader(resumeFrom);
            if (range != null) conn.setRequestProperty("Range", range);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new java.io.IOException("Redirect without location");
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new java.io.IOException("Too many redirects");
    }

    /** Read a metadata body with a hard 1 MB cap (update.json and the
     *  release JSON are a few KB; anything bigger is not ours). */
    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) {
                if (sb.length() + n > 1024 * 1024) {
                    throw new java.io.IOException("Update data too large");
                }
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    // Hard ceiling for an update APK (the app is well under 1 MB today);
    // a stream past the cap aborts instead of filling the phone.
    private static final long MAX_DOWNLOAD_BYTES = 100L * 1024 * 1024;

    private static void download(Context c, String version, String url,
                                 File part, long expected,
                                 Callback cb) throws Exception {
        long partBytes = part.isFile() ? part.length() : 0;
        if (expected > 0 && partBytes >= expected) partBytes = 0;
        HttpURLConnection conn = openDownload(url, partBytes);
        activeDownload = conn;
        try {
        int http = conn.getResponseCode();
        if (http == 416 && partBytes > 0) {
            // Server cannot resume this partial: drop it, caller
            // retries fresh on the next tap.
            part.delete();
            throw new java.io.IOException("HTTP 416");
        }
        if (http != 200 && http != 206) {
            throw new java.io.IOException("HTTP " + http);
        }
        boolean append = UpdateLogic.appendPartial(http, partBytes);
        long total = expected > 0 ? expected
                : (append ? partBytes : 0) + conn.getContentLengthLong();
        long cap = expected > 0
                ? Math.min(MAX_DOWNLOAD_BYTES,
                        Math.max(expected * 2, expected + 5L * 1024 * 1024))
                : MAX_DOWNLOAD_BYTES;
        long done = append ? partBytes : 0;
        int lastPct = -1;
        int lastNotifiedPct = -1;
        long lastNotifyMs = 0;
        long lastUiMs = 0;
        long startMs = System.currentTimeMillis();
        long speed = 0;
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(part, append)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelRequested) {
                    throw new java.io.IOException("cancelled");
                }
                done += n;
                if (done > cap) {
                    throw new java.io.IOException("Update download too large");
                }
                out.write(buf, 0, n);
                long now = System.currentTimeMillis();
                long elapsed = Math.max(1, now - startMs);
                long avg = done * 1000 / elapsed;
                speed = speed == 0 ? avg : (speed * 3 + avg) / 4;
                int pct = UpdateLogic.progressPercent(done, total);
                statePercent = pct;
                stateSpeed = speed;
                stateDone = done;
                stateTotal = total;
                if (pct >= 0 && pct != lastPct && now - lastUiMs >= 200) {
                    lastUiMs = now;
                    cb.onProgress(pct);
                    cb.onDownloadProgress(pct, done, total, speed);
                }
                // Throttle against the last NOTIFIED percent, not the
                // last seen percent, so jump detection stays honest.
                if (UpdateLogic.shouldNotifyProgress(
                        lastNotifyMs, lastNotifiedPct, now, pct)) {
                    lastNotifyMs = now;
                    lastNotifiedPct = pct;
                    notifyDownloading(c, version, pct, done, total, speed);
                }
                if (pct >= 0) lastPct = pct;
            }
        }
        cb.onProgress(100);
        cb.onDownloadProgress(100, done, total > 0 ? total : done, speed);
        } finally {
            if (activeDownload == conn) activeDownload = null;
            conn.disconnect();
        }
    }

    /** True when Android will let this app start an install. */
    public static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26
                || c.getPackageManager().canRequestPackageInstalls();
    }

    public static Intent installIntent(Context c, File apk) {
        Uri uri = UpdateFileProvider.uriFor(c, apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static Intent installPermissionIntent(Context c) {
        Intent i = new Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + c.getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private static NotificationManager notificationManager(Context c) {
        try {
            NotificationManager nm = (NotificationManager)
                    c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, "App updates",
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            return nm;
        } catch (Exception e) { return null; }
    }

    private static PendingIntent openAppIntent(Context c, int requestCode,
                                               String extra) {
        Intent open = new Intent(c, UpdateTrampolineActivity.class);
        open.putExtra("open_settings", true);
        if (extra != null) open.putExtra(extra, true);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void cancelNotification(Context c) {
        try {
            NotificationManager nm = notificationManager(c);
            if (nm != null) nm.cancel(NOTIFICATION_ID);
        } catch (Exception ignored) { }
    }

    /**
     * Ongoing download progress, visible while the user is in other apps.
     * Same single notification ID as ready/failed, so it morphs in place
     * and never stacks duplicates. Only alerts once.
     */
    public static void notifyDownloading(Context c, String version, int pct,
                                         long done, long total, long speed) {
        try {
            NotificationManager nm = notificationManager(c);
            if (nm == null) return;
            String text = pct < 0
                    ? "Downloading version " + version + "..."
                    : "Downloading version " + version + "  \u2022  " + pct + "%"
                            + (total > 0 ? "  \u2022  "
                                    + UpdateLogic.formatBytes(done) + " of "
                                    + UpdateLogic.formatBytes(total) : "")
                            + (speed > 0 ? "  \u2022  "
                                    + UpdateLogic.formatSpeed(speed) : "");
            android.app.Notification.Builder b =
                    notificationBuilder(c)
                            .setSmallIcon(android.R.drawable.stat_sys_download)
                            .setContentTitle("Zyro update downloading")
                            .setContentText(text)
                            .setContentIntent(openAppIntent(c, 7, null))
                            .setOngoing(true)
                            .addAction(new android.app.Notification.Action.Builder(
                                    android.R.drawable.ic_menu_close_clear_cancel,
                                    "Cancel",
                                    actionIntent(c, 12,
                                            UpdateActionReceiver.ACTION_CANCEL,
                                            -1))
                                    .build())
                            .setOnlyAlertOnce(true)
                            .setAutoCancel(false);
            // A stalled progress notification clears itself
            // instead of sitting on the phone forever (API 26+).
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                b.setTimeoutAfter(30L * 60 * 1000);
            }
            if (pct < 0) b.setProgress(0, 0, true);
            else b.setProgress(100, pct, false);
            nm.notify(NOTIFICATION_ID, b.build());
        } catch (Exception ignored) {
            // Notification permission denied: in-app progress still works.
        }
    }

    public static void notifyUpdateReady(Context c, String versionName) {
        try {
            NotificationManager nm = notificationManager(c);
            if (nm == null) return;
            android.app.Notification n =
                    notificationBuilder(c)
                            .setSmallIcon(android.R.drawable.stat_sys_download_done)
                            .setContentTitle("Zyro update ready")
                            .setContentText("Version " + versionName
                                    + " downloaded. Tap Install to update.")
                            .setContentIntent(openAppIntent(c, 7, "install_update"))
                            .addAction(new android.app.Notification.Action.Builder(
                                    android.R.drawable.stat_sys_download_done,
                                    "Install",
                                    openAppIntent(c, 8, "install_update"))
                                    .build())
                            .setAutoCancel(true)
                            .setOnlyAlertOnce(true)
                            .build();
            nm.notify(NOTIFICATION_ID, n);
        } catch (Exception ignored) { }
    }

    private static void failDownload(Context c, String version, String msg) {
        setState(State.FAILED, -1, version, msg);
        try {
            NotificationManager nm = notificationManager(c);
            if (nm == null) return;
            android.app.Notification n =
                    notificationBuilder(c)
                            .setSmallIcon(android.R.drawable.stat_notify_error)
                            .setContentTitle("Zyro update failed")
                            .setContentText(msg)
                            .setContentIntent(openAppIntent(c, 7, "retry_update"))
                            .addAction(new android.app.Notification.Action.Builder(
                                    android.R.drawable.ic_menu_rotate,
                                    "Retry",
                                    openAppIntent(c, 9, "retry_update"))
                                    .build())
                            .setAutoCancel(true)
                            .setOnlyAlertOnce(true)
                            .build();
            nm.notify(NOTIFICATION_ID, n);
        } catch (Exception ignored) { }
    }

    /** Schedule the periodic background check (every 15 minutes, the
     * JobScheduler minimum, network required). */
    public static void scheduleBackgroundCheck(Context c) {
        try {
            android.app.job.JobScheduler js = (android.app.job.JobScheduler)
                    c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            if (!autoCheck(c)) { js.cancel(UpdateJobService.JOB_ID); return; }
            android.app.job.JobInfo job = new android.app.job.JobInfo.Builder(
                    UpdateJobService.JOB_ID,
                    new android.content.ComponentName(c, UpdateJobService.class))
                    .setPeriodic(15L * 60 * 1000, 5L * 60 * 1000)
                    .setRequiredNetworkType(
                            android.app.job.JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Exception ignored) { }
    }

    /**
     * App-start check, fresh on every launch (the old 15 minute
     * throttle hid just published updates). All file
     * validation (hashing the downloaded APK) runs OFF the UI thread.
     * Also cleans stale leftovers and cancels a stale update
     * notification when no newer downloaded update is waiting.
     */
    public static void maybeAutoCheck(Context ctx, Callback cb) {
        Context c = ctx.getApplicationContext();
        new Thread(() -> {
            cleanupStaleUpdates(c);
            int downloaded = prefs(c).getInt(KEY_DL_CODE, -1);
            boolean ready = downloaded > currentVersionCode(c)
                    && downloadedFileValid(c, downloaded);
            if (!ready && state == State.IDLE && !RUNNING.get()) {
                cancelNotification(c); // stale "ready/progress" left over
            }
            if (!UpdateLogic.launchCheckDue(autoCheck(c), RUNNING.get())) {
                if (ready) {
                    cb.onReadyToInstall(updateFile(c, downloaded),
                            prefs(c).getString(KEY_DL_NAME, ""));
                }
                return;
            }
            // A newer update already known from the background job
            // prompts immediately, then the fresh check below still
            // runs so nothing newer is missed. The prompt guard in
            // the UI keeps this to one dialog per version.
            UpdateLogic.Release pending = pendingRelease(c);
            if (!ready && pending.usable()
                    && pending.versionCode > currentVersionCode(c)) {
                cb.onUpdateAvailable(pending);
            }
            checkAndPrepare(c, false, cb);
        }).start();
    }
}
