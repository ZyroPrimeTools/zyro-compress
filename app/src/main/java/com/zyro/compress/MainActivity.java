package com.zyro.compress;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.provider.Settings;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    static final int REQ_PICK_ONE = 1001;
    static final int REQ_PICK_MANY = 1002;
    static final int REQ_SCAN_PERMISSION = 1003;

    Store.Prefs prefs;
    Ui.Palette palette;
    Engine engine;
    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService executor = Executors.newSingleThreadExecutor();
    final ExecutorService thumbExecutor = Executors.newFixedThreadPool(3);

    Ui.Backdrop root;
    View currentContent;
    int screenGeneration = 0;
    View toastView;
    int toastGeneration = 0;
    String lastActivityShown = "";
    boolean lastActivityRunning = false;
    // One-shot action guards: double tap must never open two
    // pickers, two sheets, two jobs, or go back twice.
    boolean pickerOpen = false;
    boolean sheetOpen = false;
    long lastBackMs = 0;
    Ui.PlayerView cachedPlayer = null;
    final android.util.LruCache<String, Bitmap> thumbCache =
        new android.util.LruCache<>(48);
    boolean refreshNext = false;
    boolean backNext = false;
    long lastHapticMs = 0;
    String currentTab = "Home";
    boolean mainShown = false;
    java.util.List<Uri> pendingShareUris = null;
    long lastJobNotifyMs = 0;
    // System Back: one level back inside the app. Only Home closes.
    String currentRoute = "Home";
    Runnable backAction = null;

    /** Register where system Back goes from this screen. */
    void setBackRoute(String route, Runnable action) {
        currentRoute = route;
        backAction = Logic.backRoute(route) == null ? null : action;
    }

    @Override
    public void onBackPressed() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!Logic.shouldAcceptTap(lastBackMs, now)) return;
        lastBackMs = now;
        if (backAction != null) {
            Runnable action = backAction;
            backAction = null;
            // No app haptic here: the system already answers the back
            // gesture. Adding ours made the double buzz the user felt.
            backNext = true;
            action.run();
        } else {
            super.onBackPressed();
        }
    }

    /** Predictive back (Android 13+): same one-level route. */
    void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                () -> onBackPressed());
        } catch (Exception ignored) {}
    }

    /** Videos shared into Zyro from gallery or other apps. */
    java.util.List<Uri> shareUrisFrom(Intent intent) {
        if (intent == null) return null;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)
                && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return null;
        if (!Logic.isVideoMime(intent.getType())) return null;
        java.util.List<Uri> out = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) out.add(u);
        } else {
            java.util.ArrayList<Uri> list =
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) out.addAll(list);
        }
        return out.isEmpty() ? null : out;
    }

    void handlePendingShare() {
        if (pendingShareUris == null) return;
        java.util.List<Uri> uris = pendingShareUris;
        pendingShareUris = null;
        executor.execute(() -> {
            java.util.List<Store.VideoInfo> infos = new ArrayList<>();
            for (Uri u : uris) {
                Store.VideoInfo info = Store.videoInfo(this, u);
                if (info != null && info.durationMs > 0) infos.add(info);
            }
            main.post(() -> {
                if (infos.isEmpty()) {
                    toast("That shared video could not be read.");
                } else if (infos.size() == 1) {
                    Screens.setup(this, infos.get(0), "Platform");
                } else {
                    Screens.batch(this, infos);
                }
            });
        });
    }

    /** Compression progress and result notification, so a long job
     *  is visible outside the app like top compressor apps. */
    void notifyJob(String tool, int state, long in, long out,
                   int progress) {
        try {
            android.app.NotificationManager nm =
                (android.app.NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    new android.app.NotificationChannel("compression",
                        "Compression",
                        android.app.NotificationManager
                            .IMPORTANCE_DEFAULT));
            }
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            android.app.PendingIntent pi =
                android.app.PendingIntent.getActivity(this, 77, open,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        | android.app.PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification.Builder b =
                Build.VERSION.SDK_INT >= 26
                    ? new android.app.Notification.Builder(this,
                        "compression")
                    : new android.app.Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(Logic.jobNotificationTitle(tool, state))
                .setContentText(Logic.jobNotificationBody(in, out,
                    progress))
                .setContentIntent(pi)
                .setAutoCancel(state != 0)
                .setOngoing(state == 0);
            if (state == 0) b.setProgress(100, progress, progress <= 0);
            nm.notify(7701, b.build());
        } catch (Exception ignored) {}
    }

    /** Next setScreen is an in-place refresh, not a navigation. */
    void markRefresh() { refreshNext = true; }

    void refreshScreen(View content) {
        refreshNext = true;
        setScreen(content);
    }

    boolean motionEnabled() {
        if (prefs != null && prefs.reduceMotion()) return false;
        try {
            float scale = Settings.Global.getFloat(getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return scale > 0f;
        } catch (Exception e) {
            return true;
        }
    }

    // Updater UI state (Settings card + prompt + install flow).
    TextView updateStatusView;
    ProgressBar updateProgressBar;
    TextView updateActionBtn;
    File pendingInstallFile;
    String pendingInstallVersion = "";
    boolean pendingInstallAfterPermission = false;
    int updatePromptShownFor = -1;
    String pendingUpdateAction = null;
    // In-app update banner (Material banner pattern): one at a time,
    // persistent until the user acts, dismissive action left and
    // confirming action right, never stacked, never auto-dismissed
    // while it carries an action.
    LinearLayout updateBanner;
    TextView updateBannerTitle;
    TextView updateBannerBody;
    ProgressBar updateBannerBar;
    TextView updateBannerLater;
    TextView updateBannerAction;
    UpdateLogic.Release bannerRelease;
    String bannerKind = ""; // available, downloading, ready, failed, updated
    boolean installTapGuard = false;

    // Job state, shown on setup screens and Activity tab.
    volatile boolean jobRunning = false;
    volatile String jobTitle = "";
    volatile String jobStatus = "";
    volatile int jobProgress = 0;
    volatile String jobError = null;
    volatile boolean cancelRequested = false;

    interface JobUiListener { void onJobChanged(); }
    volatile JobUiListener jobUiListener;
    /** Set by a job card while its screen is being built; promoted
     *  by setScreen so the card paints progress in place instead of
     *  the whole screen rebuilding per percent. */
    volatile JobUiListener pendingJobUiListener;

    interface PickCallback { void onPicked(Uri uri); }
    interface PickManyCallback { void onPicked(List<Uri> uris); }
    PickCallback pickCallback;
    PickManyCallback pickManyCallback;
    Runnable scanPermissionCallback;

    static final class ResultData {
        String title, tool, note;
        long inputBytes, outputBytes;
        Uri outputUri, inputUri;
        Boolean pass;
        boolean audio;
        boolean gif;
        boolean saved = true;
        java.io.File tempFile;
        String outputName;
        boolean celebrated;
    }

    interface JobCallback {
        void onDone(ResultData data);
        void onError(String message);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Store.Prefs(this);
        engine = new Engine(this);
        applyTheme();
        // One persistent backdrop for the whole session. Screens swap
        // above it, so the background is never torn down and redrawn
        // on a tap. That teardown was the black blink.
        root = new Ui.Backdrop(this, palette);
        setContentView(root);
        // Background update check job (15 min, network required) plus a
        // fresh launch check after the splash. Tools stay offline;
        // internet is used only for updates from GitHub.
        Updater.scheduleBackgroundCheck(this);
        // Notification permission is asked in context, when an update
        // download actually starts, not cold on first launch.
        pendingUpdateAction = updateActionFrom(getIntent());
        pendingShareUris = shareUrisFrom(getIntent());
        registerPredictiveBack();
        showSplash();
    }

    void applyTheme() {
        String t = prefs.theme();
        boolean dark;
        if ("Light".equals(t)) dark = false;
        else if ("Auto".equals(t)) {
            int mode = getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
            dark = mode == Configuration.UI_MODE_NIGHT_YES;
        } else dark = true;
        palette = dark ? Ui.DARK : Ui.LIGHT;
        getWindow().setStatusBarColor(palette.bgTop);
        getWindow().setNavigationBarColor(palette.bgBottom);
        getWindow().setBackgroundDrawable(
            new android.graphics.drawable.ColorDrawable(palette.bgBottom));
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        // Backdrop and content change in the same frame. A lagging
        // backdrop blend behind instantly rebuilt cards read as a
        // half-dark, half-light double screen.
        if (root != null) root.setPalette(palette, false);
    }

    /**
     * In-app message pill pinned above the tab bar. The system toast
     * floated over the middle of the screen on the user's phone.
     * One pill at a time, removed by generation so a rapid second
     * message can never leave the first one stuck on screen.
     */
    void toast(String msg) {
        if (msg == null || msg.isEmpty() || root == null) return;
        final int generation = ++toastGeneration;
        if (toastView != null) {
            Ui.resetView(toastView);
            root.removeView(toastView);
            toastView = null;
        }
        TextView pill = Ui.text(this, msg, 13, palette.text, true);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(Ui.glass(this, palette, 999));
        pill.setPadding(Ui.dp(this, 18), Ui.dp(this, 11),
            Ui.dp(this, 18), Ui.dp(this, 11));
        pill.setElevation(Ui.dp(this, 16));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.setMargins(Ui.dp(this, 24), 0, Ui.dp(this, 24), Ui.dp(this, 104));
        root.addView(pill, lp);
        toastView = pill;
        pill.setAlpha(Logic.CONTENT_ALPHA);
        if (motionEnabled()) {
            pill.setTranslationY(Ui.dp(this, 8));
            pill.animate().translationY(0f).setDuration(160)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> Ui.resetView(pill))
                .start();
        }
        main.postDelayed(() -> {
            if (generation == toastGeneration && toastView == pill) {
                Ui.resetView(pill);
                root.removeView(pill);
                toastView = null;
            }
        }, msg.length() > 42 ? 3400 : 2300);
    }

    /**
     * Premium haptics: one light, clean answer per action.
     * Main actions get a soft context click, selections a tiny tick.
     * Anything closer than the dedupe window is the same action and
     * stays silent, so a double buzz can never happen.
     */
    void haptic(View v) {
        emitHaptic(v, HapticFeedbackConstants.CONTEXT_CLICK);
    }

    void hapticTick(View v) {
        emitHaptic(v, HapticFeedbackConstants.CLOCK_TICK);
    }

    private void emitHaptic(View v, int constant) {
        if (v == null || prefs == null || !prefs.haptics()) return;
        long now = System.currentTimeMillis();
        if (!Logic.shouldEmitHaptic(lastHapticMs, now)) return;
        lastHapticMs = now;
        v.performHapticFeedback(constant);
    }

    /**
     * Swap screens above the persistent backdrop.
     *
     * Ghost/blink policy (v1.3.1, researched): content alpha is
     * never animated. A cancelled ViewPropertyAnimator does not run
     * its end action and leaves partial alpha behind, and glass
     * cards fading over the glowing backdrop read as a translucent
     * double screen on every tap. Navigation travels a few dp at
     * full opacity; refresh swaps instantly in place. The old tree
     * is reset and removed synchronously before the new one is
     * added, so exactly one content screen exists at any moment,
     * and scroll is restored before first draw, never after it.
     */
    void setScreen(View content) {
        jobUiListener = pendingJobUiListener;
        pendingJobUiListener = null;
        boolean refresh = refreshNext;
        boolean back = backNext;
        refreshNext = false;
        backNext = false;
        final int generation = ++screenGeneration;
        View old = currentContent;
        int scrollY = 0;
        if (refresh && old != null) {
            ScrollView oldScroll = findScroll(old);
            if (oldScroll != null) scrollY = oldScroll.getScrollY();
        }
        if (!refresh && !treeContains(content, cachedPlayer)) {
            releaseCachedPlayer();
        }
        if (old != null) Ui.resetTree(old);
        if (toastView != null) Ui.resetView(toastView);
        toastView = null;
        toastGeneration++;
        root.removeAllViews();
        Ui.resetTree(content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT);
        content.setLayoutParams(lp);
        root.addView(content);
        currentContent = content;
        // Banner survives screen changes: download keeps running and
        // its banner comes back above the new screen, in place.
        if (updateBanner != null && !bannerKind.isEmpty()) {
            if (updateBanner.getParent() != null) {
                ((ViewGroup) updateBanner.getParent())
                        .removeView(updateBanner);
            }
            root.addView(updateBanner, bannerLayoutParams());
        }
        if (scrollY > 0) {
            ScrollView newScroll = findScroll(content);
            if (newScroll != null) {
                int y = scrollY;
                // Restore before the first frame is drawn. Posting
                // it drew one frame at the top, then jumped: blink.
                newScroll.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            newScroll.getViewTreeObserver()
                                .removeOnPreDrawListener(this);
                            if (generation == screenGeneration) {
                                newScroll.scrollTo(0, y);
                            }
                            return true;
                        }
                    });
            }
        }
        int duration = Logic.screenMotionMs(refresh, !motionEnabled());
        if (old == null || !mainShown || duration == 0) return;
        content.setAlpha(Logic.CONTENT_ALPHA);
        content.setTranslationY(Ui.dp(this,
            back ? 0 : Logic.NAV_TRAVEL_DP));
        content.setTranslationX(Ui.dp(this,
            back ? -Logic.BACK_TRAVEL_DP : 0));
        content.animate().translationY(0f).translationX(0f)
            .setDuration(duration)
            .setInterpolator(new DecelerateInterpolator())
            .setListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(
                        android.animation.Animator animation) {
                    if (generation == screenGeneration) {
                        Ui.resetView(content);
                    }
                }
                @Override public void onAnimationCancel(
                        android.animation.Animator animation) {
                    if (generation == screenGeneration) {
                        Ui.resetView(content);
                    }
                }
            })
            .start();
    }

    /**
     * Live player reuse across option-chip rebuilds of one video.
     * The player is detached with reuseDetach set so playback and
     * position survive; recreating VideoView per tap flashed black.
     */
    Ui.PlayerView obtainPlayer(Uri uri, int heightDp) {
        if (cachedPlayer != null && uri != null
                && uri.equals(cachedPlayer.playerUri())) {
            if (cachedPlayer.getParent() instanceof ViewGroup) {
                cachedPlayer.reuseDetach = true;
                ((ViewGroup) cachedPlayer.getParent())
                    .removeView(cachedPlayer);
            }
            Ui.resetView(cachedPlayer);
            cachedPlayer.setPlayerHeight(heightDp);
            return cachedPlayer;
        }
        releaseCachedPlayer();
        cachedPlayer = new Ui.PlayerView(this, palette, uri, heightDp);
        return cachedPlayer;
    }

    private boolean treeContains(View rootView, View target) {
        if (rootView == null || target == null) return false;
        if (rootView == target) return true;
        if (rootView instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) rootView;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (treeContains(group.getChildAt(i), target)) return true;
            }
        }
        return false;
    }

    void releaseCachedPlayer() {
        if (cachedPlayer == null) return;
        Ui.PlayerView player = cachedPlayer;
        cachedPlayer = null;
        if (player.getParent() instanceof ViewGroup) {
            ((ViewGroup) player.getParent()).removeView(player);
        }
    }

    private ScrollView findScroll(View v) {
        if (v instanceof ScrollView) return (ScrollView) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScroll(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // ------------------------------------------------------------ picking

    void pickVideo(PickCallback callback) {
        if (pickerOpen) return;
        pickerOpen = true;
        pickCallback = callback;
        jobError = null;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(
            Intent.createChooser(intent, "Select a video"), REQ_PICK_ONE);
    }

    void pickVideos(PickManyCallback callback) {
        if (pickerOpen) return;
        pickerOpen = true;
        pickManyCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(
            Intent.createChooser(intent, "Select videos"), REQ_PICK_MANY);
    }

    void pickVideoInfo(java.util.function.Consumer<Store.VideoInfo> action) {
        pickVideo(uri -> {
            // Metadata for a very long video can take a moment; keep
            // it off the main thread so the UI never freezes.
            thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(this, uri);
                main.post(() -> {
                    if (info == null || info.durationMs <= 0) {
                        toast("Could not read that video. "
                            + "Try another file.");
                    } else {
                        action.accept(info);
                    }
                });
            });
        });
    }

    /** Keep read access for as long as the picker allows it. */
    private void persistReadAccess(Uri uri) {
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            // Samsung gallery grants a session grant instead; the job
            // runs in this session, so that is enough.
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        pickerOpen = false;
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_PICK_ONE && data.getData() != null
                && pickCallback != null) {
            persistReadAccess(data.getData());
            pickCallback.onPicked(data.getData());
        } else if (requestCode == REQ_PICK_MANY && pickManyCallback != null) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    persistReadAccess(uri);
                    uris.add(uri);
                }
            } else if (data.getData() != null) {
                persistReadAccess(data.getData());
                uris.add(data.getData());
            }
            if (!uris.isEmpty()) pickManyCallback.onPicked(uris);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_SCAN_PERMISSION
                && scanPermissionCallback != null) {
            scanPermissionCallback.run();
        }
    }

    boolean hasScanPermission() {
        String perm = Build.VERSION.SDK_INT >= 33
            ? Manifest.permission.READ_MEDIA_VIDEO
            : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    void requestScanPermission(Runnable after) {
        scanPermissionCallback = after;
        String perm = Build.VERSION.SDK_INT >= 33
            ? Manifest.permission.READ_MEDIA_VIDEO
            : Manifest.permission.READ_EXTERNAL_STORAGE;
        requestPermissions(new String[]{perm}, REQ_SCAN_PERMISSION);
    }

    // ------------------------------------------------------------ job runner

    void notifyJobUi() {
        main.post(() -> {
            JobUiListener l = jobUiListener;
            if (l != null) l.onJobChanged();
        });
    }

    void cancelJob() {
        cancelRequested = true;
        engine.cancel();
    }

    /**
     * Full job: transcode, measure real file, one auto retry if over a
     * PASS limit, save to gallery, record history. Callback on main.
     */
    void executeJob(Engine.JobSpec spec, Store.VideoInfo info, String toolLabel,
                    String outputName, Long limitBytes, boolean audio,
                    JobCallback callback) {
        if (jobRunning) {
            toast("Already working on a video.");
            return;
        }
        jobRunning = true;
        cancelRequested = false;
        jobError = null;
        jobTitle = info.name;
        jobStatus = "Compressing";
        jobProgress = 0;
        notifyJobUi();
        notifyJob(toolLabel, 0, info.sizeBytes, 0, 0);
        executor.execute(() -> {
            String ext = audio ? "m4a" : "mp4";
            File tmp = new File(getCacheDir(),
                "job_" + System.currentTimeMillis() + "." + ext);
            try {
                // Automatic encoder fallback: if this phone rejects
                // the chosen settings, retry with safer ones instead
                // of failing the whole job. The user sees each step.
                Engine.JobSpec current = spec;
                String fallbackNote = "";
                Exception lastFailure = null;
                boolean encoded = false;
                java.util.List<Logic.FallbackStep> steps =
                    Logic.fallbackSteps(spec.h265, spec.capShortSide,
                        spec.frameRate, spec.volumePercent,
                        info.width, info.height, spec.removeVideo);
                for (int i = 0; i < steps.size(); i++) {
                    if (cancelRequested) break;
                    Logic.FallbackStep step = steps.get(i);
                    Engine.JobSpec attempt = spec.copy();
                    attempt.h265 = step.h265;
                    attempt.frameRate = step.frameRate;
                    attempt.volumePercent = step.volumePercent;
                    if (i > 0) {
                        // Safer retries must actually change the
                        // things that can fail: audio, effects,
                        // decoder and HDR handling, not only size.
                        attempt.audioBitrate = step.audioBitrate;
                        attempt.mute = spec.mute || step.mute;
                        attempt.softwareCodec = step.softwareCodec;
                        attempt.hdrSdr = step.hdrSdr;
                        if (step.clearEffects) {
                            attempt.cropToFit = false;
                            attempt.speed = 1f;
                            attempt.volumePercent = 100;
                        }
                    }
                    if (!attempt.removeVideo) {
                        int[] size = Logic.encodeSize(info.width,
                            info.height, step.capShortSide);
                        boolean scaled = step.capShortSide > 0
                            && Logic.shortSide(info.width, info.height)
                                > step.capShortSide;
                        attempt.targetWidth = scaled ? size[0] : 0;
                        attempt.targetHeight = scaled ? size[1] : 0;
                    }
                    if (i > 0) {
                        jobStatus = "That setting was refused, retrying: "
                            + step.label;
                        jobProgress = 0;
                        notifyJobUi();
                    }
                    try {
                        engine.run(attempt, tmp, pct -> {
                            jobProgress = pct;
                            notifyJobUi();
                            long nowMs = System.currentTimeMillis();
                            if (nowMs - lastJobNotifyMs > 2000) {
                                lastJobNotifyMs = nowMs;
                                notifyJob(toolLabel, 0, info.sizeBytes,
                                    0, pct);
                            }
                        });
                        if (tmp.length() > 0) {
                            current = attempt;
                            encoded = true;
                            if (i > 0) {
                                fallbackNote = "Finished with safer "
                                    + "encoder settings (" + step.label
                                    + "). ";
                            }
                            break;
                        }
                        lastFailure = new Exception(
                            "Output file was empty.");
                    } catch (Exception e) {
                        if (cancelRequested) throw e;
                        lastFailure = e;
                    }
                }
                if (!encoded) {
                    String reason = lastFailure != null
                        && lastFailure.getMessage() != null
                        ? lastFailure.getMessage()
                        : "Compression failed.";
                    throw new Exception("Could not compress this "
                        + "video after " + steps.size()
                        + " tries, down to the safest settings. "
                        + reason);
                }
                long actual = tmp.length();
                boolean retried = false;
                if (limitBytes != null && actual > limitBytes
                        && !cancelRequested) {
                    jobStatus = "Over limit, retrying at corrected quality";
                    jobProgress = 0;
                    notifyJobUi();
                    Engine.JobSpec retry = current.copy();
                    retry.videoBitrate = Logic.retryVideoBitrate(
                        current.videoBitrate, current.audioBitrate,
                        actual, limitBytes);
                    File retryTmp = new File(getCacheDir(),
                        "job_retry_" + System.currentTimeMillis()
                            + "." + ext);
                    try {
                        engine.run(retry, retryTmp, pct -> {
                            jobProgress = pct;
                            notifyJobUi();
                        });
                        if (retryTmp.length() > 0) {
                            // Keep the smaller measured result.
                            if (retryTmp.length() < actual) {
                                try (java.io.InputStream in =
                                         new java.io.FileInputStream(
                                             retryTmp);
                                     java.io.OutputStream out =
                                         new java.io.FileOutputStream(
                                             tmp)) {
                                    byte[] buf = new byte[64 * 1024];
                                    int n;
                                    while ((n = in.read(buf)) > 0) {
                                        out.write(buf, 0, n);
                                    }
                                }
                                actual = tmp.length();
                            }
                            retried = true;
                        }
                    } catch (Exception ignored) {
                        // The first finished file is kept. A failed
                        // size retry must never lose a good result.
                        if (cancelRequested) throw ignored;
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        retryTmp.delete();
                    }
                }
                if (actual <= 0) throw new Exception("Output file was empty.");
                boolean autoSave = prefs.autoSave();
                Uri savedUri = null;
                File keptTemp = null;
                if (autoSave) {
                    savedUri = Store.saveToGallery(
                        this, tmp, outputName, prefs.saveFolder(), audio);
                    if (savedUri == null) {
                        throw new Exception("Could not save to gallery.");
                    }
                } else {
                    // Keep the finished file until the user taps Save on
                    // the result screen. Nothing enters the gallery yet.
                    keptTemp = new File(getCacheDir(),
                        "result_" + System.currentTimeMillis() + "." + ext);
                    try (java.io.InputStream in =
                             new java.io.FileInputStream(tmp);
                         java.io.OutputStream out =
                             new java.io.FileOutputStream(keptTemp)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                }
                Boolean pass = limitBytes == null ? null
                    : Logic.isPass(actual, limitBytes);
                StringBuilder note = new StringBuilder();
                note.append(fallbackNote);
                if (retried) note.append("Auto retried once. ");
                if (Boolean.TRUE.equals(pass)) {
                    note.append("Measured file is inside the limit.");
                }
                if (Boolean.FALSE.equals(pass)) {
                    note.append("Still over the limit after retry. "
                        + "Try a smaller target or lower resolution.");
                }
                if (limitBytes == null && !audio && info.sizeBytes > 0
                        && actual > info.sizeBytes) {
                    note.append("Output is larger than the original. "
                        + "The original is better.");
                }
                Store.HistoryEntry entry = new Store.HistoryEntry();
                entry.id = System.currentTimeMillis();
                entry.timeMs = System.currentTimeMillis();
                entry.title = outputName;
                entry.tool = toolLabel;
                entry.inputBytes = info.sizeBytes;
                entry.outputBytes = actual;
                entry.outputUri = savedUri == null ? "" : savedUri.toString();
                entry.pass = pass;
                entry.note = note.toString().trim();
                if (savedUri != null) {
                    List<Store.HistoryEntry> history = Store.loadHistory(this);
                    history.add(0, entry);
                    Store.saveHistory(this, history);
                }

                ResultData data = new ResultData();
                data.title = outputName;
                data.tool = toolLabel;
                data.inputBytes = info.sizeBytes;
                data.outputBytes = actual;
                data.outputUri = savedUri;
                data.pass = pass;
                data.note = note.toString().trim();
                data.inputUri = info.uri;
                data.audio = audio;
                data.saved = savedUri != null;
                data.tempFile = keptTemp;
                data.outputName = outputName;
                jobRunning = false;
                notifyJobUi();
                notifyJob(toolLabel, 1, info.sizeBytes, actual, 100);
                main.post(() -> callback.onDone(data));
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null ? "Something went wrong."
                                              : e.getMessage());
                jobError = msg;
                notifyJobUi();
                main.post(() -> callback.onError(msg));
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        });
    }


    /** Output name from the filename builder settings. */
    String buildOutputName(Store.VideoInfo info, String preset,
                           String extension, int videoKbps, int audioKbps,
                           boolean muted, boolean h265, int height, int fps) {
        Logic.NameContext ctx = new Logic.NameContext();
        ctx.originalName = info.name;
        ctx.prefix = prefs.namePrefix();
        ctx.suffix = prefs.nameSuffix();
        ctx.date = dateStamp();
        ctx.time = new SimpleDateFormat("HHmm", Locale.US).format(new Date());
        ctx.random = (int) (System.currentTimeMillis() % 10000);
        ctx.height = height > 0 ? height : info.height;
        ctx.fps = fps;
        ctx.videoKbps = videoKbps;
        ctx.audioKbps = audioKbps;
        ctx.encoding = h265 ? "H265" : "H264";
        ctx.muted = muted;
        ctx.preset = preset;
        return Logic.buildFileName(
            Logic.parseTokens(prefs.nameTokens()), ctx, extension);
    }

    /** Manual save for auto-save off results. Returns saved Uri or null. */
    Uri saveResultNow(ResultData data) {
        if (data.tempFile == null || !data.tempFile.exists()) return null;
        Uri uri = data.gif
            ? Store.saveGifToGallery(this, data.tempFile, data.outputName)
            : Store.saveToGallery(this, data.tempFile, data.outputName,
                prefs.saveFolder(), data.audio);
        if (uri != null) {
            data.outputUri = uri;
            data.saved = true;
            Store.HistoryEntry entry = new Store.HistoryEntry();
            entry.id = System.currentTimeMillis();
            entry.timeMs = System.currentTimeMillis();
            entry.title = data.outputName;
            entry.tool = data.tool;
            entry.inputBytes = data.inputBytes;
            entry.outputBytes = data.outputBytes;
            entry.outputUri = uri.toString();
            entry.pass = data.pass;
            entry.note = data.note;
            List<Store.HistoryEntry> history = Store.loadHistory(this);
            history.add(0, entry);
            Store.saveHistory(this, history);
        }
        return uri;
    }

    /** GIF job: real frames, real encoder, same result flow. */
    void executeGifJob(Store.VideoInfo info, long startMs, int durationSec,
                       int fps, int maxWidth, JobCallback callback) {
        jobRunning = true;
        cancelRequested = false;
        jobError = null;
        jobTitle = info.name;
        jobStatus = "Creating GIF";
        jobProgress = 0;
        notifyJobUi();
        executor.execute(() -> {
            File tmp = new File(getCacheDir(),
                "gif_" + System.currentTimeMillis() + ".gif");
            try {
                engine.runGif(info.uri, startMs, durationSec, fps, maxWidth,
                    info.width, info.height, tmp, pct -> {
                        jobProgress = pct;
                        notifyJobUi();
                    });
                long actual = tmp.length();
                String outputName = buildOutputName(info, "GIF", "gif",
                    0, 0, true, true, 0, fps);
                ResultData data = new ResultData();
                data.title = outputName;
                data.outputName = outputName;
                data.tool = "To GIF";
                data.inputBytes = info.sizeBytes;
                data.outputBytes = actual;
                data.inputUri = info.uri;
                data.gif = true;
                data.note = durationSec + "s · " + fps + "fps · "
                    + maxWidth + "px wide";
                if (prefs.autoSave()) {
                    Uri savedUri = Store.saveGifToGallery(
                        this, tmp, outputName);
                    if (savedUri == null) {
                        throw new Exception("Could not save GIF to gallery.");
                    }
                    data.outputUri = savedUri;
                    data.saved = true;
                    Store.HistoryEntry entry = new Store.HistoryEntry();
                    entry.id = System.currentTimeMillis();
                    entry.timeMs = System.currentTimeMillis();
                    entry.title = outputName;
                    entry.tool = "To GIF";
                    entry.inputBytes = info.sizeBytes;
                    entry.outputBytes = actual;
                    entry.outputUri = savedUri.toString();
                    entry.note = data.note;
                    List<Store.HistoryEntry> history = Store.loadHistory(this);
                    history.add(0, entry);
                    Store.saveHistory(this, history);
                } else {
                    File kept = new File(getCacheDir(),
                        "result_" + System.currentTimeMillis() + ".gif");
                    try (java.io.InputStream in =
                             new java.io.FileInputStream(tmp);
                         java.io.OutputStream out =
                             new java.io.FileOutputStream(kept)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    data.saved = false;
                    data.tempFile = kept;
                }
                jobRunning = false;
                notifyJobUi();
                main.post(() -> callback.onDone(data));
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null ? "Something went wrong."
                                              : e.getMessage());
                jobError = msg;
                notifyJobUi();
                main.post(() -> callback.onError(msg));
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        });
    }

    String dateStamp() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    // ------------------------------------------------------------ splash

    void showSplash() {
        LinearLayout col = Ui.column(this);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        Ui.LogoView logo = Ui.logo(this, 152);
        LinearLayout logoRow = Ui.row(this);
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(logo);
        col.addView(logoRow);
        logo.setElevation(Ui.dp(this, 24));
        col.addView(Ui.spacer(this, 34));

        LinearLayout nameRow = Ui.row(this);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.addView(Ui.text(this, "ZYRO Compress", 33, palette.text, true));
        nameRow.setAlpha(motionEnabled() ? 0f : 1f);
        col.addView(nameRow);
        col.addView(Ui.spacer(this, 7));
        TextView sub = Ui.text(this, "VIDEO COMPRESSOR", 11.5f, Ui.VIOLET, true);
        sub.setLetterSpacing(0.32f);
        sub.setGravity(Gravity.CENTER);
        sub.setAlpha(motionEnabled() ? 0f : 1f);
        col.addView(sub);
        col.addView(Ui.spacer(this, 34));

        FrameLayout track = new FrameLayout(this);
        track.setBackground(Ui.solid(this, palette.chip, 999));
        LinearLayout.LayoutParams trackLp = Ui.lp(Ui.dp(this, 168), Ui.dp(this, 4));
        trackLp.gravity = Gravity.CENTER_HORIZONTAL;
        track.setLayoutParams(trackLp);
        View fill = new View(this);
        fill.setBackground(Ui.gradient(this, 999));
        fill.setLayoutParams(new FrameLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        col.addView(track);
        col.addView(Ui.spacer(this, 20));
        TextView tag = Ui.text(this, "Compress. Share. Anywhere.", 13,
            palette.muted, false);
        tag.setGravity(Gravity.CENTER);
        tag.setAlpha(motionEnabled() ? 0f : 1f);
        col.addView(tag);

        FrameLayout splashRoot = new FrameLayout(this);
        splashRoot.addView(col, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        Ui.WaveView wave = new Ui.WaveView(this);
        FrameLayout.LayoutParams waveLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 130));
        waveLp.gravity = Gravity.BOTTOM;
        splashRoot.addView(wave, waveLp);
        setScreen(splashRoot);

        // Squeeze animation: bars press in, name reveals, line fills.
        final long start = System.currentTimeMillis() + 90;
        Runnable anim = new Runnable() {
            @Override public void run() {
                float t = Math.min(1f,
                    (System.currentTimeMillis() - start) / 650f);
                if (t < 0) t = 0;
                logo.setSqueeze(t);
                float nameA = Math.max(0f, Math.min(1f, (t - 0.4f) / 0.6f));
                nameRow.setAlpha(nameA);
                sub.setAlpha(nameA);
                tag.setAlpha(nameA);
                float load = Math.max(0f, Math.min(1f,
                    (System.currentTimeMillis() - start - 240) / 900f));
                FrameLayout.LayoutParams flp =
                    (FrameLayout.LayoutParams) fill.getLayoutParams();
                flp.width = (int) (Ui.dp(MainActivity.this, 168) * load);
                fill.setLayoutParams(flp);
                if (isFinishing()) return;
                int total = motionEnabled() ? 1180 : 450;
                if (System.currentTimeMillis() - start < total) {
                    main.postDelayed(this, 16);
                } else {
                    nameRow.setAlpha(1f);
                    sub.setAlpha(1f);
                    tag.setAlpha(1f);
                    showMain("Home");
                }
            }
        };
        main.postDelayed(anim, 120);
    }

    // ------------------------------------------------------------ main shell

    void showMain(String tab) {
        showMain(tab, false);
    }

    void showMain(String tab, boolean force) {
        // State guard, not a timer: tapping the tab you are already
        // on must not rebuild the screen. That rebuild was a blink
        // on every double tap. Forced refresh is for job settle.
        if (!force && mainShown && tab.equals(currentTab)
                && currentContent != null
                && tab.equals(currentRoute)) {
            return;
        }
        if (mainShown && tab.equals(currentTab) && currentContent != null) {
            refreshNext = true;
        }
        currentTab = tab;
        if ("Home".equals(tab)) {
            setBackRoute("Home", null);
        } else {
            setBackRoute(tab, () -> showMain("Home"));
        }
        LinearLayout shell = Ui.column(this);
        shell.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        View screen;
        switch (tab) {
            case "Activity": screen = Screens.activity(this); break;
            case "Compress": screen = Screens.compressHub(this); break;
            case "Files":
            case "History": screen = Screens.history(this); break;
            case "Settings": screen = Screens.settings(this); break;
            default: screen = Screens.home(this); break;
        }
        content.addView(screen);
        shell.addView(content);
        shell.addView(tabBar(tab));
        setScreen(shell);
        if (!mainShown) {
            mainShown = true;
            main.postDelayed(() -> {
                String updatedTo = Updater.consumeJustUpdated(this);
                if (updatedTo != null) {
                    showUpdateBanner("updated", null,
                            "Updated to v" + updatedTo,
                            "You are on the latest version. "
                                    + "Settings and history stayed as they were.");
                }
                handlePendingShare();
                if (pendingUpdateAction != null) {
                    String action = pendingUpdateAction;
                    pendingUpdateAction = null;
                    handleUpdateAction(action);
                } else {
                    Updater.maybeAutoCheck(this, updateCallback(false));
                }
            }, 450);
        }
        if ("Activity".equals(tab)) {
            lastActivityRunning = jobRunning;
            // The job card paints progress in place through its own
            // listener. Rebuilding the whole screen per percent was
            // a blink machine; rebuild only when running flips.
            JobUiListener cardListener = jobUiListener;
            jobUiListener = () -> {
                if (!"Activity".equals(currentTab)) return;
                if (cardListener != null) cardListener.onJobChanged();
                if (jobRunning != lastActivityRunning) {
                    lastActivityRunning = jobRunning;
                    showMain("Activity", true);
                }
            };
        }
    }

    View tabBar(String selected) {
        LinearLayout bar = Ui.row(this);
        bar.setBackground(Ui.glass(this, palette, 24));
        int pad = Ui.dp(this, 6);
        bar.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.setMargins(Ui.dp(this, 18), Ui.dp(this, 8),
            Ui.dp(this, 18), Ui.dp(this, 14));
        bar.setLayoutParams(lp);
        String[] tabs = {"Home", "Compress", "Files", "Settings"};
        String[] icons = {"home", "compress", "files", "settings"};
        for (int i = 0; i < tabs.length; i++) {
            final String tab = tabs[i];
            boolean sel = tab.equals(selected)
                || ("Files".equals(tab) && "History".equals(selected));
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER);
            if (sel) {
                android.graphics.drawable.GradientDrawable selBg =
                    new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                            .Orientation.TL_BR,
                        new int[]{0x592F7BFF, 0x597C5CFF, 0x59E84FA3});
                selBg.setCornerRadius(Ui.dp(this, 18));
                selBg.setStroke(Math.max(1, Ui.dp(this, 1)), 0x40FFFFFF);
                item.setBackground(selBg);
            }
            item.setPadding(Ui.dp(this, 18), Ui.dp(this, 8),
                Ui.dp(this, 18), Ui.dp(this, 8));
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            item.addView(sel ? Ui.icon(this, icons[i], 23)
                : Ui.icon(this, icons[i], 23, palette.muted));
            TextView label = Ui.text(this, tab, 10.5f,
                sel ? palette.text : palette.muted, true);
            label.setGravity(Gravity.CENTER);
            item.addView(label);
            item.setContentDescription(tab + (sel ? ", selected" : ""));
            item.setSelected(sel);
            Ui.ripple(item, palette, 18);
            Ui.pressable(item);
            item.setOnClickListener(v -> {
                if (!tab.equals(currentTab)) hapticTick(v);
                showMain(tab);
            });
            bar.addView(item);
        }
        return bar;
    }

    View header(String subtitle) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 18),
            Ui.dp(this, 20), Ui.dp(this, 10));
        row.addView(Ui.logo(this, 38));
        row.addView(Ui.hSpacer(this, 11));
        LinearLayout col = Ui.column(this);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView appName = Ui.text(this, "ZYRO Compress", 17.5f,
            palette.text, true);
        appName.setSingleLine(true);
        appName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(appName);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = Ui.text(this, subtitle, 11.5f,
                palette.muted, false);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPadding(Ui.dp(this, 1), Ui.dp(this, 2), 0, 0);
            col.addView(sub);
        }
        row.addView(col);
        FrameLayout bell = new FrameLayout(this);
        bell.setBackground(Ui.glass(this, palette, 999));
        bell.setLayoutParams(Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        Ui.IconView bellIcon = Ui.icon(this, "bell", 21, palette.text);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
            Ui.dp(this, 21), Ui.dp(this, 21));
        blp.gravity = Gravity.CENTER;
        bell.addView(bellIcon, blp);
        if (jobRunning) {
            View dot = new View(this);
            dot.setBackground(Ui.gradient(this, 999));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 9), Ui.dp(this, 9));
            dlp.gravity = Gravity.TOP | Gravity.END;
            dlp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 9), 0);
            bell.addView(dot, dlp);
        }
        bell.setContentDescription("Activity");
        Ui.ripple(bell, palette, 999);
        Ui.pressable(bell);
        bell.setOnClickListener(v -> {
            hapticTick(v);
            showMain("Activity");
        });
        row.addView(bell);
        return row;
    }

    View backHeader(String title, Runnable onBack) {
        FrameLayout bar = new FrameLayout(this);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 16),
            Ui.dp(this, 16), Ui.dp(this, 10));
        Ui.BackButton back = new Ui.BackButton(this, palette);
        Ui.foregroundRipple(back, 999);
        Ui.pressable(back);
        back.setOnClickListener(v -> {
            long now = android.os.SystemClock.elapsedRealtime();
            if (!Logic.shouldAcceptTap(lastBackMs, now)) return;
            lastBackMs = now;
            hapticTick(v);
            backNext = true;
            onBack.run();
        });
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(
            Ui.dp(this, 48), Ui.dp(this, 48));
        backLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        bar.addView(back, backLp);
        TextView titleView = Ui.text(this, title, 17.5f, palette.text, true);
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(true);
        FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.gravity = Gravity.CENTER;
        titleLp.setMargins(Ui.dp(this, 56), 0, Ui.dp(this, 56), 0);
        bar.addView(titleView, titleLp);
        return bar;
    }

    ScrollView scroll(LinearLayout col) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        col.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(col);
        return sv;
    }


    // ------------------------------------------------------------ updater

    private String updateActionFrom(Intent intent) {
        if (intent == null) return null;
        if (intent.getBooleanExtra("install_update", false)) return "install";
        if (intent.getBooleanExtra("retry_update", false)) return "retry";
        if (intent.getBooleanExtra("prompt_update", false)) return "prompt";
        if (intent.getBooleanExtra("open_settings", false)) return "settings";
        return null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        java.util.List<Uri> shared = shareUrisFrom(intent);
        if (shared != null) {
            pendingShareUris = shared;
            if (mainShown) handlePendingShare();
            return;
        }
        String action = updateActionFrom(intent);
        if (action == null) return;
        if (!mainShown) { pendingUpdateAction = action; return; }
        handleUpdateAction(action);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstallAfterPermission && Updater.canInstall(this)) {
            pendingInstallAfterPermission = false;
            installPendingUpdate();
        }
    }

    void handleUpdateAction(String action) {
        switch (action) {
            case "install":
                showMain("Settings");
                main.postDelayed(this::installPendingUpdate, 350);
                break;
            case "retry": {
                showMain("Settings");
                UpdateLogic.Release rel = Updater.pendingRelease(this);
                if (rel.usable()) {
                    Updater.downloadUpdate(this, rel, updateCallback(true));
                } else {
                    checkUpdatesManual();
                }
                break;
            }
            case "prompt": {
                showMain("Settings");
                UpdateLogic.Release rel = Updater.pendingRelease(this);
                if (rel.usable()
                        && rel.versionCode > Updater.currentVersionCode(this)) {
                    main.postDelayed(() -> promptUpdate(rel, true), 350);
                } else {
                    checkUpdatesManual();
                }
                break;
            }
            default:
                showMain("Settings");
        }
    }

    void checkUpdatesManual() {
        setUpdateStatus("Checking GitHub for updates...");
        Updater.checkAndPrepare(this, true, updateCallback(true));
    }

    /** Settings action button: behaviour follows the updater state. */
    void onUpdateActionClicked() {
        Updater.State st = Updater.state();
        if (st == Updater.State.READY && pendingInstallFile != null) {
            installPendingUpdate();
        } else if (st == Updater.State.AVAILABLE) {
            UpdateLogic.Release rel = Updater.pendingRelease(this);
            if (rel.usable()) promptUpdate(rel, true);
            else checkUpdatesManual();
        } else if (st == Updater.State.DOWNLOADING) {
            Updater.cancelDownload(this);
            hideUpdateBanner();
            setUpdateStatus(Updater.stateMessage());
            refreshUpdateButton();
        } else if (st == Updater.State.FAILED) {
            UpdateLogic.Release rel = Updater.pendingRelease(this);
            if (rel.usable()
                    && rel.versionCode > Updater.currentVersionCode(this)) {
                startUpdateDownload(rel);
            } else {
                checkUpdatesManual();
            }
        } else if (st == Updater.State.CHECKING) {
            toast(Updater.stateMessage());
        } else {
            checkUpdatesManual();
        }
    }

    void installPendingUpdate() {
        if (installTapGuard) return;
        installTapGuard = true;
        main.postDelayed(() -> installTapGuard = false, 1500);
        File apk = pendingInstallFile;
        if (apk == null || !apk.isFile()) {
            int downloaded = Updater.prefs(this)
                    .getInt(Updater.KEY_DL_CODE, -1);
            if (downloaded > Updater.currentVersionCode(this)
                    && Updater.downloadedFileValid(this, downloaded)) {
                apk = Updater.updateFile(this, downloaded);
                pendingInstallFile = apk;
            }
        }
        if (apk == null || !apk.isFile()) {
            toast("No downloaded update yet. Check for updates first.");
            return;
        }
        if (!Updater.canInstall(this)) {
            pendingInstallAfterPermission = true;
            toast("Allow installs from Zyro Compress, then come back.");
            try {
                startActivity(Updater.installPermissionIntent(this));
            } catch (Exception e) {
                toast("Open Settings and allow install unknown apps.");
            }
            return;
        }
        try {
            startActivity(Updater.installIntent(this, apk));
        } catch (Exception e) {
            toast("Could not open the installer.");
        }
    }

    /** Clear prompt before any download: version, size, what is new. */
    void promptUpdate(UpdateLogic.Release rel) {
        promptUpdate(rel, false);
    }

    void promptUpdate(UpdateLogic.Release rel, boolean force) {
        if (isFinishing() || rel == null) return;
        if (!force && updatePromptShownFor == rel.versionCode) {
            // Already prompted this session for this version; an
            // explicit tap in Settings reopens it with force.
            return;
        }
        if (sheetOpen) return;
        sheetOpen = true;
        updatePromptShownFor = rel.versionCode;
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.setOnDismissListener(d -> sheetOpen = false);
        LinearLayout card = Ui.card(this, palette);
        // Opaque premium sheet with dimmed backdrop, always readable.
        card.setBackground(Ui.sheetSurface(this, palette));
        card.setElevation(Ui.dp(this, 18));
        card.addView(Ui.text(this, "Update available", 19, palette.text, true));
        card.addView(Ui.spacer(this, 6));
        String size = rel.apkSize > 0
                ? "  \u2022  " + UpdateLogic.formatBytes(rel.apkSize) : "";
        card.addView(Ui.text(this,
            "Version " + rel.versionName + size
                + "  \u2022  you have " + Updater.currentVersionName(this),
            13, palette.muted, false));
        String notes = rel.notes == null ? "" : rel.notes.trim();
        if (!notes.isEmpty()) {
            card.addView(Ui.spacer(this, 10));
            String[] lines = notes.split("\n");
            StringBuilder shown = new StringBuilder();
            int count = 0;
            for (String line : lines) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("versionCode")) continue;
                if (count >= 6) break;
                if (shown.length() > 0) shown.append("\n");
                shown.append(t);
                count++;
            }
            if (shown.length() > 0) {
                card.addView(Ui.text(this, shown.toString(),
                    13, palette.text, false));
            }
        }
        card.addView(Ui.spacer(this, 12));
        card.addView(Ui.text(this,
            "Downloads once from GitHub, verified before install. "
                + "Your videos and settings stay as they are.",
            12, palette.muted, false));
        card.addView(Ui.spacer(this, 16));
        card.addView(Ui.primaryButton(this, "Download update", v -> {
            dialog.dismiss();
            startUpdateDownload(rel);
        }));
        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.tonalButtonFull(this, palette, "Later", v -> {
            // Later is remembered for this version only. A newer
            // release will show the banner again.
            Updater.dismissVersion(this, rel.versionCode);
            Updater.cancelNotification(this);
            hideUpdateBanner();
            dialog.dismiss();
        }));
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams attrs =
                    dialog.getWindow().getAttributes();
            attrs.dimAmount = Logic.SHEET_DIM;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();
        card.setAlpha(Logic.CONTENT_ALPHA);
        if (motionEnabled()) {
            card.setTranslationY(Ui.dp(this, 14));
            card.animate().translationY(0f).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> Ui.resetView(card))
                    .start();
        }
    }

    /** Ask notification permission in context: the moment the user
     *  starts an update download and progress will be shown. Never
     *  cold at launch (Android 13+ guidance). Denied is fine, the
     *  in-app banner still shows everything. */
    void startUpdateDownload(UpdateLogic.Release rel) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                Manifest.permission.POST_NOTIFICATIONS}, 1004);
        }
        hideUpdateBanner();
        showUpdateBanner("downloading", rel,
                "Downloading update " + rel.versionName, "Starting...");
        Updater.downloadUpdate(this, rel, updateCallback(true));
    }

    private FrameLayout.LayoutParams bannerLayoutParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14),
                Ui.dp(this, 104));
        return lp;
    }

    void hideUpdateBanner() {
        bannerKind = "";
        bannerRelease = null;
        if (updateBanner != null) {
            Ui.resetView(updateBanner);
            if (updateBanner.getParent() != null) {
                ((ViewGroup) updateBanner.getParent())
                        .removeView(updateBanner);
            }
        }
    }

    /** One premium banner, updated in place. No alpha animation, so
     *  no ghost; travel only, full opacity (v1.3.1 rules). */
    void showUpdateBanner(String kind, UpdateLogic.Release rel,
                          String title, String body) {
        if (root == null || isFinishing()) return;
        if (updateBanner == null) {
            updateBanner = Ui.column(this);
            updateBanner.setBackground(Ui.sheetSurface(this, palette));
            updateBanner.setElevation(Ui.dp(this, 18));
            int pad = Ui.dp(this, 16);
            updateBanner.setPadding(pad, Ui.dp(this, 14), pad,
                    Ui.dp(this, 12));
            updateBannerTitle = Ui.text(this, "", 15, palette.text, true);
            updateBannerBody = Ui.text(this, "", 12.5f, palette.muted,
                    false);
            updateBannerBar = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            updateBannerBar.setMax(100);
            updateBannerBar.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(0xFF7C5CFF));
            LinearLayout.LayoutParams barLp = Ui.matchWrap();
            barLp.setMargins(0, Ui.dp(this, 10), 0, 0);
            updateBannerBar.setLayoutParams(barLp);
            LinearLayout actions = Ui.row(this);
            actions.setGravity(Gravity.END);
            updateBannerLater = Ui.tonalButton(this, palette, "Later",
                    v -> onBannerLater());
            updateBannerAction = Ui.tonalButton(this, palette, "Update",
                    v -> onBannerAction());
            updateBannerLater.setLayoutParams(
                new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f));
            updateBannerAction.setLayoutParams(
                new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f));
            actions.addView(updateBannerLater);
            actions.addView(Ui.hSpacer(this, 10));
            actions.addView(updateBannerAction);
            LinearLayout.LayoutParams actLp = Ui.matchWrap();
            actLp.setMargins(0, Ui.dp(this, 10), 0, 0);
            actions.setLayoutParams(actLp);
            updateBanner.addView(updateBannerTitle);
            updateBanner.addView(Ui.spacer(this, 4));
            updateBanner.addView(updateBannerBody);
            updateBanner.addView(updateBannerBar);
            updateBanner.addView(actions);
            updateBanner.setContentDescription("App update");
        }
        boolean fresh = !kind.equals(bannerKind)
                || updateBanner.getParent() == null;
        bannerKind = kind;
        if (rel != null) bannerRelease = rel;
        updateBanner.setBackground(Ui.sheetSurface(this, palette));
        updateBannerTitle.setTextColor(palette.text);
        updateBannerBody.setTextColor(palette.muted);
        updateBannerTitle.setText(title);
        updateBannerBody.setText(body);
        boolean downloading = "downloading".equals(kind);
        updateBannerBar.setVisibility(downloading
                ? View.VISIBLE : View.GONE);
        if (downloading) {
            int pct = Math.max(0, Updater.statePercent());
            updateBannerBar.setIndeterminate(pct <= 0);
            updateBannerBar.setProgress(pct);
        }
        updateBannerLater.setText("updated".equals(kind) ? "OK" : "Later");
        updateBannerAction.setText(
                "available".equals(kind) ? "Update"
                : downloading ? "Cancel"
                : "ready".equals(kind) ? "Install"
                : "failed".equals(kind) ? "Retry" : "Check");
        updateBannerAction.setVisibility("updated".equals(kind)
                ? View.GONE : View.VISIBLE);
        if (updateBanner.getParent() == null) {
            root.addView(updateBanner, bannerLayoutParams());
        } else {
            updateBanner.bringToFront();
        }
        updateBanner.setAlpha(Logic.CONTENT_ALPHA);
        if (fresh && motionEnabled()) {
            updateBanner.setTranslationY(Ui.dp(this, 10));
            updateBanner.animate().translationY(0f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> Ui.resetView(updateBanner))
                    .start();
        } else {
            Ui.resetView(updateBanner);
        }
    }

    private void onBannerLater() {
        if ("available".equals(bannerKind) && bannerRelease != null) {
            Updater.dismissVersion(this, bannerRelease.versionCode);
            Updater.cancelNotification(this);
        }
        hideUpdateBanner();
    }

    private void onBannerAction() {
        switch (bannerKind) {
            case "available":
                if (bannerRelease != null) promptUpdate(bannerRelease, true);
                break;
            case "downloading":
                Updater.cancelDownload(this);
                hideUpdateBanner();
                setUpdateStatus(Updater.stateMessage());
                refreshUpdateButton();
                break;
            case "ready":
                installPendingUpdate();
                break;
            case "failed": {
                UpdateLogic.Release rel = bannerRelease != null
                        ? bannerRelease : Updater.pendingRelease(this);
                if (rel.usable()
                        && rel.versionCode > Updater.currentVersionCode(this)) {
                    startUpdateDownload(rel);
                } else {
                    checkUpdatesManual();
                }
                break;
            }
            default:
                checkUpdatesManual();
        }
    }

    void setUpdateStatus(String status) {
        main.post(() -> {
            if (updateStatusView != null && "Settings".equals(currentTab)) {
                updateStatusView.setText(status);
            }
            refreshUpdateButton();
        });
    }

    void refreshUpdateButton() {
        if (updateActionBtn == null || !"Settings".equals(currentTab)) return;
        updateActionBtn.setText(UpdateLogic.actionLabel(
                Updater.state().name(), Updater.stateVersion(),
                Updater.statePercent()));
    }

    Updater.Callback updateCallback(boolean manual) {
        return new Updater.Callback() {
            @Override public void onStatus(String status) {
                setUpdateStatus(status);
            }
            @Override public void onProgress(int percent) {
                main.post(() -> {
                    if (updateProgressBar != null
                            && "Settings".equals(currentTab)) {
                        updateProgressBar.setVisibility(
                            percent < 0 ? View.GONE : View.VISIBLE);
                        if (percent >= 0) {
                            updateProgressBar.setIndeterminate(false);
                            updateProgressBar.setProgress(percent);
                        }
                    }
                    refreshUpdateButton();
                });
            }
            @Override public void onDownloadProgress(int percent, long done,
                    long total, long speedBps) {
                StringBuilder t = new StringBuilder("Downloading update");
                if (!Updater.stateVersion().isEmpty()) {
                    t.append(" ").append(Updater.stateVersion());
                }
                t.append("  \u2022  ").append(percent).append("%");
                if (total > 0) {
                    t.append("  \u2022  ")
                        .append(UpdateLogic.formatBytes(done))
                        .append(" of ")
                        .append(UpdateLogic.formatBytes(total));
                }
                if (speedBps > 0) {
                    t.append("  \u2022  ")
                        .append(UpdateLogic.formatSpeed(speedBps));
                }
                setUpdateStatus(t.toString());
                main.post(() -> {
                    if ("downloading".equals(bannerKind)) {
                        showUpdateBanner("downloading", bannerRelease,
                                "Downloading update "
                                        + Updater.stateVersion(),
                                t.toString());
                    }
                    refreshUpdateButton();
                });
            }
            @Override public void onUpdateAvailable(UpdateLogic.Release rel) {
                main.post(() -> {
                    setUpdateStatus("Update " + rel.versionName
                        + " is available.");
                    refreshUpdateButton();
                    if (manual) {
                        promptUpdate(rel, true);
                    } else if (UpdateLogic.shouldShowBanner(
                            Updater.currentVersionCode(MainActivity.this),
                            rel.versionCode,
                            Updater.dismissedVersion(MainActivity.this))) {
                        String size = rel.apkSize > 0
                                ? "  \u2022  " + UpdateLogic.formatBytes(
                                        rel.apkSize) : "";
                        String notes = UpdateLogic.shortNotes(rel.notes, 2);
                        showUpdateBanner("available", rel,
                                "Update " + rel.versionName + " available"
                                        + size,
                                notes.isEmpty()
                                        ? "Tap Update to see what is new."
                                        : notes);
                    }
                });
            }
            @Override public void onReadyToInstall(File apk, String v) {
                main.post(() -> {
                    pendingInstallFile = apk;
                    pendingInstallVersion = v;
                    setUpdateStatus("Update " + v
                        + " downloaded and verified. Ready to install.");
                    refreshUpdateButton();
                    showUpdateBanner("ready",
                            Updater.pendingRelease(MainActivity.this),
                            "Update " + v + " ready to install",
                            "Downloaded once and verified. "
                                    + "Tap Install when you are ready.");
                });
            }
            @Override public void onUpToDate(String v) {
                main.post(() -> {
                    setUpdateStatus("You are on the latest version (" + v + ").");
                    if (manual) toast("You are on the latest version.");
                });
            }
            @Override public void onError(String message) {
                main.post(() -> {
                    setUpdateStatus(message);
                    refreshUpdateButton();
                    if (manual) {
                        showUpdateBanner("failed",
                                Updater.pendingRelease(MainActivity.this),
                                "Update needs another try", message);
                    }
                });
            }
        };
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && engine != null) engine.cancel();
        super.onDestroy();
    }

    /** Async thumbnail into an ImageView with gradient placeholder. */
    ImageView thumbView(Uri uri, int widthDp, int heightDp) {
        ImageView iv = new ImageView(this);
        iv.setBackground(Ui.gradient(this, 14));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(Ui.lp(Ui.dp(this, widthDp), Ui.dp(this, heightDp)));
        String key = uri == null ? "" : uri.toString();
        Bitmap cached = thumbCache.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return iv;
        }
        thumbExecutor.execute(() -> {
            Bitmap bmp = Store.thumbnail(this, uri);
            if (bmp != null) {
                thumbCache.put(key, bmp);
                main.post(() -> iv.setImageBitmap(bmp));
            }
        });
        return iv;
    }
}
