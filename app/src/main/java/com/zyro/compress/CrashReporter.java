package com.zyro.compress;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkRequest;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Automatic crash reporting (v1.14.15).
 *
 * A crash is saved on the phone first, then uploaded when the app
 * next opens or when internet returns. Old pending reports and new
 * ones all upload the same way, so nothing is lost offline.
 *
 * Reports go to a small relay (Cloudflare Worker, code in
 * crash-relay/), never straight to GitHub: the GitHub token lives
 * only on the relay, never inside the app. The relay opens or
 * updates one private GitHub issue per distinct crash.
 *
 * No personal data: no file names, no paths, no media, no account.
 * Only the tool, screen, last actions, error type and stack trace,
 * app version, phone model and Android version. The user can turn
 * it off in Settings > Privacy Policy. No popup is ever shown.
 */
public final class CrashReporter {
    private CrashReporter() {}

    /** Live relay endpoint (v1.14.16). One place only. Reports
     *  upload here; the relay files them as private GitHub issues. */
    static final String RELAY_ENDPOINT =
        "https://zyro-crash-relay.zyroprimetools.workers.dev/report";

    static final int MAX_QUEUE = 30;
    static final int MAX_BREADCRUMBS = 20;
    /** Same non-fatal error at most once per day from one phone. */
    static final long NONFATAL_COOLDOWN_MS = 24L * 60 * 60 * 1000;

    private static Context app;
    private static final ArrayDeque<String> breadcrumbs =
        new ArrayDeque<>();
    private static volatile String currentScreen = "Home";
    private static volatile String currentTool = "";
    private static boolean installed = false;

    public static boolean enabled(Context c) {
        SharedPreferences sp = c.getSharedPreferences(
            "zyro_compress", Context.MODE_PRIVATE);
        return sp.getBoolean("crashReports", true);
    }

    public static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences("zyro_compress",
            Context.MODE_PRIVATE)
            .edit().putBoolean("crashReports", on).apply();
        if (on) uploadPending();
    }

    /** Call once from MainActivity.onCreate. */
    public static synchronized void install(Context c) {
        app = c.getApplicationContext();
        if (!installed) {
            installed = true;
            Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
                try {
                    if (enabled(app)) {
                        save(buildReport("crash", currentTool,
                            e, null));
                    }
                } catch (Throwable ignored) {
                    // Never mask the real crash.
                }
                if (previous != null) {
                    previous.uncaughtException(t, e);
                } else {
                    android.os.Process.killProcess(
                        android.os.Process.myPid());
                    System.exit(10);
                }
            });
            watchConnectivity();
        }
        // Old pending + new: everything queued tries to go now.
        uploadPending();
    }

    /** Screen/tool context, called on navigation. */
    public static void noteScreen(String screen) {
        if (screen == null || screen.isEmpty()) return;
        currentScreen = scrub(screen);
        addBreadcrumb("screen:" + currentScreen);
    }

    public static void noteTool(String tool) {
        if (tool == null) return;
        currentTool = scrub(tool);
        if (!currentTool.isEmpty()) {
            addBreadcrumb("tool:" + currentTool);
        }
    }

    public static void noteAction(String action) {
        if (action == null || action.isEmpty()) return;
        addBreadcrumb("action:" + scrub(action));
    }

    private static synchronized void addBreadcrumb(String s) {
        breadcrumbs.addLast(s);
        while (breadcrumbs.size() > MAX_BREADCRUMBS) {
            breadcrumbs.removeFirst();
        }
    }

    /**
     * A tool failed but the app kept running. Queued like a crash,
     * rate-limited so one broken file can never spam reports.
     */
    public static void reportNonFatal(String tool, String errorType) {
        if (app == null || !enabled(app)) return;
        try {
            String type = errorType == null ? "Unknown"
                : scrub(errorType);
            if (type.length() > 120) type = type.substring(0, 120);
            JSONObject r = buildReport("tool_error",
                tool == null ? currentTool : scrub(tool),
                null, type);
            String hash = r.optString("hash");
            SharedPreferences sp = app.getSharedPreferences(
                "zyro_compress", Context.MODE_PRIVATE);
            long last = sp.getLong("crashLast_" + hash, 0);
            long now = System.currentTimeMillis();
            if (now - last < NONFATAL_COOLDOWN_MS) return;
            sp.edit().putLong("crashLast_" + hash, now).apply();
            save(r);
            uploadPending();
        } catch (Throwable ignored) {}
    }

    static JSONObject buildReport(String kind, String tool,
            Throwable e, String errorType) throws Exception {
        JSONObject r = new JSONObject();
        r.put("kind", kind);
        r.put("tool", tool == null ? "" : tool);
        r.put("screen", currentScreen);
        r.put("appVersion", appVersion());
        r.put("device", Build.MANUFACTURER + " " + Build.MODEL);
        r.put("android", Build.VERSION.RELEASE
            + " (API " + Build.VERSION.SDK_INT + ")");
        r.put("time", new SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss Z", Locale.US)
            .format(new Date()));
        JSONArray crumbs = new JSONArray();
        synchronized (CrashReporter.class) {
            for (String b : breadcrumbs) crumbs.put(b);
        }
        r.put("breadcrumbs", crumbs);
        StringBuilder signature = new StringBuilder(kind)
            .append('|').append(tool);
        if (e != null) {
            r.put("errorType", e.getClass().getName());
            r.put("message", scrub(String.valueOf(e.getMessage())));
            StringBuilder trace = new StringBuilder();
            Throwable cur = e;
            int depth = 0;
            while (cur != null && depth < 4) {
                trace.append(cur.getClass().getName()).append(": ")
                    .append(scrub(String.valueOf(cur.getMessage())))
                    .append('\n');
                StackTraceElement[] frames = cur.getStackTrace();
                for (int i = 0; i < Math.min(frames.length, 40);
                        i++) {
                    trace.append("  at ").append(frames[i])
                        .append('\n');
                    if (depth == 0 && i < 5) {
                        signature.append('|')
                            .append(frames[i].getClassName())
                            .append('.')
                            .append(frames[i].getMethodName())
                            .append(':')
                            .append(frames[i].getLineNumber());
                    }
                }
                cur = cur.getCause();
                depth++;
                if (cur != null) trace.append("Caused by: ");
            }
            r.put("stackTrace", scrub(trace.toString()));
            signature.insert(0, e.getClass().getName() + "|");
        } else {
            r.put("errorType", errorType == null ? "Unknown"
                : errorType);
            signature.append('|').append(errorType);
        }
        r.put("hash", sha256(signature.toString()).substring(0, 16));
        return r;
    }

    private static String appVersion() {
        try {
            return app.getPackageManager()
                .getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "unknown";
        }
    }

    /** Remove anything that could identify a user or a file. */
    static String scrub(String s) {
        if (s == null) return "";
        String out = s;
        out = out.replaceAll("content://\\S+", "[uri]");
        out = out.replaceAll("file://\\S+", "[uri]");
        out = out.replaceAll("/[\\w.\\-]+(?:/[\\w.\\- ]+)+", "[path]");
        out = out.replaceAll(
            "(?i)[\\w\\- ]+\\.(mp4|mkv|mov|avi|mp3|m4a|wav|aac|"
                + "flac|ogg|jpg|jpeg|png|webp|gif|heic)\\b",
            "[file]");
        out = out.replaceAll("[\\w.\\-]+@[\\w.\\-]+", "[email]");
        out = out.replaceAll("\\b\\d{7,}\\b", "[number]");
        return out;
    }

    static String sha256(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    private static File queueDir() {
        File dir = new File(app.getFilesDir(), "crash_queue");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static synchronized void save(JSONObject report) {
        try {
            File[] existing = queueDir().listFiles(
                (d, name) -> name.endsWith(".json"));
            if (existing != null && existing.length >= MAX_QUEUE) {
                // Oldest out first; the queue can never grow forever.
                java.util.Arrays.sort(existing,
                    (a, b) -> Long.compare(a.lastModified(),
                        b.lastModified()));
                existing[0].delete();
            }
            String name = System.currentTimeMillis() + "_"
                + report.optString("hash", "x") + ".json";
            try (FileOutputStream out = new FileOutputStream(
                    new File(queueDir(), name))) {
                out.write(report.toString()
                    .getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {}
    }

    private static void watchConnectivity() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            cm.registerNetworkCallback(
                new NetworkRequest.Builder().build(),
                new ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(Network n) {
                        uploadPending();
                    }
                });
        } catch (Throwable ignored) {}
    }

    /** Upload every queued report; delete each only on success. */
    private static final java.util.concurrent.atomic.AtomicBoolean
        UPLOADING = new java.util.concurrent.atomic.AtomicBoolean();
    public static void uploadPending() {
        if (app == null || !enabled(app)) return;
        if (!UPLOADING.compareAndSet(false, true)) return;
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
            try {
                File[] files = queueDir().listFiles(
                    (d, name) -> name.endsWith(".json"));
                if (files == null) return;
                java.util.Arrays.sort(files,
                    (a, b) -> Long.compare(a.lastModified(),
                        b.lastModified()));
                for (File f : files) {
                    byte[] body = Files.readAllBytes(f.toPath());
                    if (post(body)) {
                        f.delete();
                    } else {
                        break; // still offline: retry next time
                    }
                }
            } catch (Throwable ignored) {}
            } finally { UPLOADING.set(false); }
        });
    }

    private static boolean post(byte[] body) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection)
                new URL(RELAY_ENDPOINT).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type",
                "application/json");
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body);
            }
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
