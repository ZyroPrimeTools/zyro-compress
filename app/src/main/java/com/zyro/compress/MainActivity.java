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
    // Scan never waits behind an encode, and an encode never
    // waits behind a scan.
    final ExecutorService scanExecutor =
        Executors.newSingleThreadExecutor();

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
    final java.util.Map<String, Integer> tabScroll =
        new java.util.HashMap<>();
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

    /**
     * Predictive back: same one-level route, with a real preview.
     * While the gesture moves, the current screen travels and
     * scales a little at full opacity, never an alpha ghost.
     * Cancel restores it exactly; invoke runs the one-level route.
     */
    void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher
                        .PRIORITY_DEFAULT,
                    new android.window.OnBackAnimationCallback() {
                        @Override public void onBackStarted(
                                android.window.BackEvent event) {
                            previewBack(event);
                        }
                        @Override public void onBackProgressed(
                                android.window.BackEvent event) {
                            previewBack(event);
                        }
                        @Override public void onBackCancelled() {
                            resetBackPreview();
                        }
                        @Override public void onBackInvoked() {
                            resetBackPreview();
                            onBackPressed();
                        }
                    });
                return;
            } catch (Exception ignored) {}
        }
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                () -> onBackPressed());
        } catch (Exception ignored) {}
    }

    private void previewBack(android.window.BackEvent event) {
        if (currentContent == null || backAction == null
                || !motionEnabled()) return;
        float progress = event.getProgress();
        int edge = event.getSwipeEdge();
        currentContent.setAlpha(Logic.CONTENT_ALPHA);
        currentContent.setTranslationX(Ui.dp(this,
            Logic.backPreviewTranslationDp(progress, edge)));
        float scale = Logic.backPreviewScale(progress);
        currentContent.setScaleX(scale);
        currentContent.setScaleY(scale);
    }

    private void resetBackPreview() {
        if (currentContent != null) Ui.resetView(currentContent);
    }

    /** System theme changed while running: react at once. */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (prefs == null || !"Auto".equals(prefs.theme())) return;
        boolean systemDark = (newConfig.uiMode
            & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        boolean wasDark = palette != null && palette.dark;
        if (systemDark == wasDark) return;
        applyTheme();
        if (!mainShown) return;
        // Rebuild in the new palette. Tabs keep their scroll;
        // a sub-screen returns one level, never a half-dark mix.
        if ("Home".equals(currentRoute)
                || "Compress".equals(currentRoute)
                || "Files".equals(currentRoute)
                || "Settings".equals(currentRoute)
                || "Activity".equals(currentRoute)) {
            showMain(currentTab, true);
        } else if ("SettingsSub".equals(currentRoute)) {
            showMain("Settings", true);
        } else if ("Result".equals(currentRoute)) {
            showMain("Files", true);
        } else {
            showMain("Compress", true);
        }
    }

    /**
     * Videos shared or opened into Zyro: SEND, SEND_MULTIPLE and
     * open-with VIEW, with ClipData as fallback when EXTRA_STREAM
     * is missing, which some gallery apps do.
     */
    java.util.List<Uri> shareUrisFrom(Intent intent) {
        if (intent == null) return null;
        String action = intent.getAction();
        java.util.List<Uri> out = new ArrayList<>();
        if (Intent.ACTION_VIEW.equals(action)) {
            if (intent.getData() != null) out.add(intent.getData());
        } else if (Intent.ACTION_SEND.equals(action)) {
            Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) out.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            java.util.ArrayList<Uri> list =
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) out.addAll(list);
        } else {
            return null;
        }
        if (out.isEmpty() && intent.getClipData() != null) {
            android.content.ClipData clip = intent.getClipData();
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null && !out.contains(u)) out.add(u);
            }
        }
        if (!Logic.shareActionAccepted(action, intent.getType(),
                !out.isEmpty())) {
            return null;
        }
        for (Uri u : out) persistReadAccess(u);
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
                    Screens.toolChooser(this, infos.get(0));
                } else {
                    Screens.batch(this, infos);
                }
            });
        });
    }

    /**
     * Compression progress and result notification, backed by the
     * foreground service while jobs run or wait, with a real
     * Cancel action. State 0 running, 1 done, 2 failed.
     */
    void notifyJob(String tool, int state, long in, long out,
                   int progress) {
        try {
            if (state == 0) {
                JobService.update(this,
                    Logic.jobNotificationTitle(tool, 0),
                    (jobTitle == null || jobTitle.isEmpty() ? ""
                        : jobTitle + " \u00b7 ")
                        + Logic.jobForegroundBody(progress, jobEtaMs,
                            jobQueue.size()),
                    progress, jobQueue.size());
            } else if (jobQueue.isEmpty()) {
                JobService.stop(this);
                JobService.notifyDone(this,
                    Logic.jobNotificationTitle(tool, state),
                    state == 1
                        ? Logic.jobNotificationBody(in, out, 100)
                        : "Open Zyro Compress to retry from Activity.");
            }
            // With jobs still waiting, the next job refreshes the
            // foreground notification itself. No done flash between.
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
    volatile boolean sampleRunning = false;
    volatile String jobTitle = "";
    volatile String jobStatus = "";
    volatile int jobProgress = 0;
    volatile String jobError = null;
    volatile boolean cancelRequested = false;
    volatile boolean serviceTimedOut = false;
    // ETA from real progress speed, -1 while estimating.
    volatile long jobEtaMs = -1;
    volatile long jobStartedMs = 0;
    private int etaSamplePercent = 0;
    private long etaSampleMs = 0;
    private boolean askedJobNotifPermission = false;
    String lastActivityQueueSig = "";

    /** One queued or failed job, kept whole so Retry is real. */
    static final class QueuedJob {
        Engine.JobSpec spec;
        Store.VideoInfo info;
        String toolLabel;
        String outputName;
        Long limitBytes;
        boolean audio;
        boolean gif;
        long gifStartMs;
        long gifEndMs;
        int gifDurationSec, gifFps, gifWidth;
        int gifColors = 256;
        boolean gifDither = false;
        long gifTargetBytes = 0;
        JobCallback callback;
        String error;
        long queuedAtMs = System.currentTimeMillis();
    }

    final java.util.List<QueuedJob> jobQueue =
        java.util.Collections.synchronizedList(new ArrayList<>());
    final java.util.List<QueuedJob> failedJobs =
        java.util.Collections.synchronizedList(new ArrayList<>());
    volatile QueuedJob currentJob = null;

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
        String platformName;
        long limitBytes;
        String specLine;
    }

    interface SampleCallback {
        void onSample(java.io.File file, long sampleBytes,
                      long sampleMs, String error, String fallbackNote);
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
        configureEdgeToEdgeInsets();
        setContentView(root);
        root.requestApplyInsets();
        // Background update check job (15 min, network required) plus a
        // fresh launch check after the splash. Tools stay offline;
        // internet is used only for updates from GitHub.
        Updater.scheduleBackgroundCheck(this);
        // Notification permission is asked in context, when an update
        // download actually starts, not cold on first launch.
        pendingUpdateAction = updateActionFrom(getIntent());
        pendingShareUris = shareUrisFrom(getIntent());
        registerPredictiveBack();
        restoreDurableQueue();
        cleanupStaleTempFiles();
        // Single splash: the branded system splash shows while the
        // app loads, then Home at once. No custom delay screen.
        showMain("Home");
    }

    /**
     * API 35+ enforces edge-to-edge for modern target SDKs. Keep the
     * backdrop behind transparent system bars, but inset the actual
     * app content (including the floating tab bar) around status,
     * navigation, display-cutout and on-screen keyboard areas. This
     * prevents controls being hidden behind system UI or the IME.
     */
    private void configureEdgeToEdgeInsets() {
        if (Build.VERSION.SDK_INT < 30 || root == null) return;
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int safeTypes = android.view.WindowInsets.Type.systemBars()
                | android.view.WindowInsets.Type.displayCutout();
            android.graphics.Insets safe = insets.getInsets(safeTypes);
            int imeBottom = insets.getInsets(
                android.view.WindowInsets.Type.ime()).bottom;
            view.setPadding(safe.left, safe.top, safe.right,
                Math.max(safe.bottom, imeBottom));
            return android.view.WindowInsets.CONSUMED;
        });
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
        int systemBarColor = Build.VERSION.SDK_INT >= 30
            ? Color.TRANSPARENT : palette.bgTop;
        getWindow().setStatusBarColor(systemBarColor);
        getWindow().setNavigationBarColor(Build.VERSION.SDK_INT >= 30
            ? Color.TRANSPARENT : palette.bgBottom);
        getWindow().setBackgroundDrawable(
            new android.graphics.drawable.ColorDrawable(palette.bgBottom));
        if (Build.VERSION.SDK_INT >= 29) {
            // Keep the app palette visible behind transparent system bars.
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        // DecorView may not be attached during Activity.onCreate(). On
        // Android 11+, Window.getInsetsController() can therefore be null
        // internally and throw before the first frame. Apply compatible
        // appearance flags immediately, then use the modern controller
        // only after the decor has been attached.
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            final int appearanceMask =
                android.view.WindowInsetsController
                    .APPEARANCE_LIGHT_STATUS_BARS
                | android.view.WindowInsetsController
                    .APPEARANCE_LIGHT_NAVIGATION_BARS;
            decor.post(() -> {
                android.view.WindowInsetsController controller =
                    getWindow().getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsAppearance(
                        dark ? 0 : appearanceMask, appearanceMask);
                }
            });
        }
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

    /** Job done: one clear confirm answer, different from error. */
    void hapticSuccess() {
        int constant = Build.VERSION.SDK_INT >= 30
            ? HapticFeedbackConstants.CONFIRM
            : HapticFeedbackConstants.CONTEXT_CLICK;
        emitHaptic(root, constant);
    }

    /** Job failed: one clear reject answer, different from done. */
    void hapticError() {
        int constant = Build.VERSION.SDK_INT >= 30
            ? HapticFeedbackConstants.REJECT
            : HapticFeedbackConstants.LONG_PRESS;
        emitHaptic(root, constant);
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
        jobError = null;
        if (hasScanPermission()) {
            MediaLibrary.pickOne(this, callback);
            return;
        }
        // The app-owned library is used when media access is granted.
        // Otherwise keep Android's scoped document picker as a safe,
        // no-permission fallback.
        pickerOpen = true;
        pickCallback = callback;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(
            Intent.createChooser(intent, "Select a video"), REQ_PICK_ONE);
    }

    void pickVideos(PickManyCallback callback) {
        if (pickerOpen) return;
        if (hasScanPermission()) {
            MediaLibrary.pickMany(this, callback);
            return;
        }
        pickerOpen = true;
        pickManyCallback = callback;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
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
        if (Build.VERSION.SDK_INT >= 34
                && checkSelfPermission(
                    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
                    == PackageManager.PERMISSION_GRANTED) {
            // Android 14 limited access: scan sees the videos the
            // user picked, which is honest partial access.
            return true;
        }
        String perm = Build.VERSION.SDK_INT >= 33
            ? Manifest.permission.READ_MEDIA_VIDEO
            : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    void requestScanPermission(Runnable after) {
        scanPermissionCallback = after;
        if (Build.VERSION.SDK_INT >= 34) {
            requestPermissions(new String[]{
                Manifest.permission.READ_MEDIA_VIDEO,
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"},
                REQ_SCAN_PERMISSION);
        } else if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                Manifest.permission.READ_MEDIA_VIDEO},
                REQ_SCAN_PERMISSION);
        } else if (Logic.needsLegacyWritePermission(
                Build.VERSION.SDK_INT)) {
            // Android 7-9: reading the library and saving to the
            // public Movies folder are two classic permissions.
            requestPermissions(new String[]{
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE},
                REQ_SCAN_PERMISSION);
        } else {
            requestPermissions(new String[]{
                Manifest.permission.READ_EXTERNAL_STORAGE},
                REQ_SCAN_PERMISSION);
        }
    }

    /** Android 7-9 save permission, asked when a job starts. */
    void ensureLegacyWritePermission() {
        if (!Logic.needsLegacyWritePermission(
                Build.VERSION.SDK_INT)) return;
        if (checkSelfPermission(
                Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) return;
        try {
            requestPermissions(new String[]{
                Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1005);
        } catch (Exception ignored) {}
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
     * Android's mediaProcessing time budget expired. Stop only the
     * active encode; preserve waiting jobs in durable storage so the
     * user can resume the queue after reopening the app.
     */
    void handleMediaProcessingTimeout() {
        serviceTimedOut = true;
        cancelRequested = true;
        jobStatus = "Paused by Android background processing limit";
        persistDurableQueue();
        if (engine != null) engine.cancel();
        notifyJobUi();
    }

    /** Cancel every waiting job too; the running one stops now. */
    void cancelAllJobs() {
        java.util.List<QueuedJob> waiting;
        synchronized (jobQueue) {
            waiting = new ArrayList<>(jobQueue);
            jobQueue.clear();
        }
        persistDurableQueue();
        cancelJob();
        for (QueuedJob q : waiting) {
            if (q.callback != null) {
                main.post(() -> q.callback.onError(
                    "Cancelled. Nothing was saved."));
            }
        }
        notifyJobUi();
        refreshForegroundNotification();
    }

    /** Remove one waiting job from Activity. */
    void removeQueuedJob(QueuedJob q) {
        if (jobQueue.remove(q)) {
            persistDurableQueue();
            if (q.callback != null) {
                main.post(() -> q.callback.onError(
                    "Removed from the queue."));
            }
            notifyJobUi();
            refreshForegroundNotification();
        }
    }

    /** Retry a failed job with its exact original settings. */
    void retryFailedJob(QueuedJob q) {
        failedJobs.remove(q);
        persistDurableQueue();
        q.error = null;
        jobError = null;
        enqueueJob(q);
    }

    void dismissFailedJob(QueuedJob q) {
        failedJobs.remove(q);
        persistDurableQueue();
        notifyJobUi();
    }

    /**
     * Queue entry point: a second job waits its turn instead of
     * being rejected. Jobs run one at a time, in order, under the
     * foreground service. Pause is not offered because Media3
     * Transformer cannot pause; cancel is the honest control.
     */
    void enqueueJob(QueuedJob q) {
        int decision = Logic.queueDecision(
            jobRunning || sampleRunning || currentJob != null,
            jobQueue.size());
        if (decision == Logic.QUEUE_FULL) {
            toast("Queue is full with " + Logic.MAX_QUEUED_JOBS
                + " waiting jobs.");
            if (q.callback != null) {
                main.post(() -> q.callback.onError(
                    "Queue is full. Wait for jobs to finish."));
            }
            return;
        }
        if (decision == Logic.QUEUE_WAIT) {
            jobQueue.add(q);
            persistDurableQueue();
            toast("Added to queue \u00b7 position "
                + jobQueue.size() + ". It starts on its own.");
            notifyJobUi();
            refreshForegroundNotification();
            return;
        }
        startQueuedJob(q);
    }

    private void startQueuedJob(QueuedJob q) {
        currentJob = q;
        persistDurableQueue();
        cancelRequested = false;
        jobEtaMs = -1;
        jobStartedMs = System.currentTimeMillis();
        etaSamplePercent = 0;
        etaSampleMs = jobStartedMs;
        JobService.cancelCurrentHandler = this::cancelJob;
        JobService.cancelAllHandler = this::cancelAllJobs;
        JobService.timeoutHandler = this::handleMediaProcessingTimeout;
        // Notification permission in context: a job just started,
        // so progress and Cancel outside the app make sense now.
        if (Build.VERSION.SDK_INT >= 33 && !askedJobNotifPermission
                && checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            askedJobNotifPermission = true;
            try {
                requestPermissions(new String[]{
                    Manifest.permission.POST_NOTIFICATIONS}, 1004);
            } catch (Exception ignored) {}
        }
        ensureLegacyWritePermission();
        JobService.start(this,
            Logic.jobNotificationTitle(q.toolLabel, 0),
            q.info.name + " \u00b7 "
                + Logic.jobForegroundBody(0, -1, jobQueue.size()),
            0, jobQueue.size());
        if (q.gif) {
            runGifJobNow(q, q.callback);
        } else {
            runJobNow(q.spec, q.info, q.toolLabel, q.outputName,
                q.limitBytes, q.audio, q.callback);
        }
    }

    /**
     * A job settled: remember failures for Retry, then start the
     * next waiting job or stop the foreground service.
     */
    void onJobSettled(boolean success, String errorMessage) {
        QueuedJob settled = currentJob;
        currentJob = null;
        persistDurableQueueSoon();
        final boolean timedOut = serviceTimedOut;
        if (!success && settled != null
                && (!cancelRequested || timedOut)) {
            settled.error = timedOut
                ? "Android paused this encode at its background "
                    + "media-processing time limit. Retry this job "
                    + "when the app is open."
                : errorMessage;
            failedJobs.add(0, settled);
            while (failedJobs.size() > 10) {
                failedJobs.remove(failedJobs.size() - 1);
            }
        }
        main.post(() -> {
            if (timedOut) {
                // Do not start another job under an expired service
                // budget. Waiting jobs remain in the durable queue.
                serviceTimedOut = false;
                persistDurableQueue();
                JobService.stop(this);
                notifyJobUi();
                return;
            }
            QueuedJob next = null;
            synchronized (jobQueue) {
                if (!jobQueue.isEmpty()) next = jobQueue.remove(0);
            }
            if (next != null) {
                startQueuedJob(next);
            } else if (!jobRunning) {
                JobService.stop(this);
            }
            notifyJobUi();
        });
    }

    /** Start the next waiting job when nothing else is encoding. */
    void drainQueueIfIdle() {
        main.post(() -> {
            if (jobRunning || sampleRunning || currentJob != null) {
                return;
            }
            QueuedJob next = null;
            synchronized (jobQueue) {
                if (!jobQueue.isEmpty()) next = jobQueue.remove(0);
            }
            if (next != null) startQueuedJob(next);
            notifyJobUi();
        });
    }

    /** Progress with ETA from the real recent encoding speed. */
    void updateJobProgress(int percent) {
        int pct = Math.max(0, Math.min(100, percent));
        long now = System.currentTimeMillis();
        if (pct + 5 < jobProgress) {
            // A fallback or size retry restarted the encode.
            jobStartedMs = now;
            etaSamplePercent = pct;
            etaSampleMs = now;
            jobEtaMs = -1;
        }
        jobProgress = pct;
        long fresh = Logic.etaFromSamples(etaSamplePercent,
            etaSampleMs, pct, now);
        if (fresh < 0) {
            fresh = Logic.etaMs(now - jobStartedMs, pct);
        }
        if (fresh >= 0) jobEtaMs = Logic.smoothEta(jobEtaMs, fresh);
        if (pct - etaSamplePercent >= 3 || now - etaSampleMs > 4000) {
            etaSamplePercent = pct;
            etaSampleMs = now;
        }
        notifyJobUi();
    }

    private void refreshForegroundNotification() {
        if (currentJob == null) return;
        JobService.update(this,
            Logic.jobNotificationTitle(currentJob.toolLabel, 0),
            jobTitle + " \u00b7 " + Logic.jobForegroundBody(
                jobProgress, jobEtaMs, jobQueue.size()),
            jobProgress, jobQueue.size());
    }

    /** Queue fingerprint so Activity rebuilds only on real change. */
    String activityQueueSig() {
        return jobRunning + "|" + jobQueue.size() + "|"
            + failedJobs.size() + "|" + jobError;
    }


    // ------------------------------------------------ durable queue
    // Waiting and failed jobs persist with exact settings, so
    // process death or an app restart never loses the queue.
    // A job that was running when the process died is restored
    // as failed with honest diagnostics, never silently re-run
    // (that could duplicate output) and never lost.

    private void persistDurableQueueSoon() {
        // Settled state includes the failed list mutation that
        // happens right after this call, so persist next frame.
        main.post(this::persistDurableQueue);
    }

    void persistDurableQueue() {
        try {
            org.json.JSONArray waiting = new org.json.JSONArray();
            synchronized (jobQueue) {
                for (QueuedJob q : jobQueue) {
                    waiting.put(Logic.encodeJobRecord(jobFields(q)));
                }
            }
            org.json.JSONArray failed = new org.json.JSONArray();
            synchronized (failedJobs) {
                for (QueuedJob q : failedJobs) {
                    failed.put(Logic.encodeJobRecord(jobFields(q)));
                }
            }
            String current = currentJob == null ? ""
                : Logic.encodeJobRecord(jobFields(currentJob));
            getSharedPreferences("zyro_queue", MODE_PRIVATE).edit()
                .putString("waiting", waiting.toString())
                .putString("failed", failed.toString())
                .putString("current", current)
                .commit();
        } catch (Exception ignored) {}
    }

    private java.util.Map<String, String> jobFields(QueuedJob q) {
        java.util.Map<String, String> f =
            new java.util.LinkedHashMap<>();
        Engine.JobSpec sp = q.spec;
        f.put("uri", q.info.uri.toString());
        f.put("name", q.info.name);
        f.put("size", String.valueOf(q.info.sizeBytes));
        f.put("duration", String.valueOf(q.info.durationMs));
        f.put("width", String.valueOf(q.info.width));
        f.put("height", String.valueOf(q.info.height));
        f.put("bitrate", String.valueOf(q.info.bitrate));
        f.put("fps", String.valueOf(q.info.fps));
        f.put("codec", q.info.codec == null ? "" : q.info.codec);
        f.put("audioCodec",
            q.info.audioCodec == null ? "" : q.info.audioCodec);
        f.put("tool", q.toolLabel);
        f.put("outputName", q.outputName);
        f.put("limit", q.limitBytes == null ? ""
            : String.valueOf(q.limitBytes));
        f.put("audio", String.valueOf(q.audio));
        f.put("gif", String.valueOf(q.gif));
        f.put("gifStart", String.valueOf(q.gifStartMs));
        f.put("gifEnd", String.valueOf(q.gifEndMs));
        f.put("gifDur", String.valueOf(q.gifDurationSec));
        f.put("gifFps", String.valueOf(q.gifFps));
        f.put("gifWidth", String.valueOf(q.gifWidth));
        f.put("gifColors", String.valueOf(q.gifColors));
        f.put("gifDither", String.valueOf(q.gifDither));
        f.put("gifTarget", String.valueOf(q.gifTargetBytes));
        f.put("error", q.error == null ? "" : q.error);
        f.put("queuedAt", String.valueOf(q.queuedAtMs));
        if (sp != null) {
            f.put("s_input", sp.input == null ? ""
                : sp.input.toString());
            f.put("s_vb", String.valueOf(sp.videoBitrate));
            f.put("s_ab", String.valueOf(sp.audioBitrate));
            f.put("s_h265", String.valueOf(sp.h265));
            f.put("s_th", String.valueOf(sp.targetHeight));
            f.put("s_tw", String.valueOf(sp.targetWidth));
            f.put("s_cap", String.valueOf(sp.capShortSide));
            f.put("s_sw", String.valueOf(sp.sourceWidth));
            f.put("s_sh", String.valueOf(sp.sourceHeight));
            f.put("s_fr", String.valueOf(sp.frameRate));
            f.put("s_mute", String.valueOf(sp.mute));
            f.put("s_removeVideo", String.valueOf(sp.removeVideo));
            f.put("s_trimStart", String.valueOf(sp.trimStartMs));
            f.put("s_trimEnd", String.valueOf(sp.trimEndMs));
            f.put("s_speed", String.valueOf(sp.speed));
            f.put("s_volume", String.valueOf(sp.volumePercent));
            f.put("s_crop", String.valueOf(sp.cropToFit));
            f.put("s_aspect", String.valueOf(sp.aspect));
            f.put("s_fit", String.valueOf(sp.fitMode));
            f.put("s_panX", String.valueOf(sp.panX));
            f.put("s_panY", String.valueOf(sp.panY));
            f.put("s_lossless", String.valueOf(sp.losslessTrim));
            f.put("s_remux", String.valueOf(sp.remux));
            f.put("s_audioCopy", String.valueOf(sp.audioCopy));
            f.put("s_software", String.valueOf(sp.softwareDecoder));
            f.put("s_hdr", String.valueOf(sp.hdrSdr));
            f.put("s_platform",
                sp.platformName == null ? "" : sp.platformName);
            f.put("s_neverBigger", String.valueOf(sp.neverBigger));
        }
        return f;
    }

    private QueuedJob jobFromFields(
            java.util.Map<String, String> f) {
        try {
            String uriText = f.get("uri");
            if (uriText == null || uriText.isEmpty()) return null;
            QueuedJob q = new QueuedJob();
            q.info = new Store.VideoInfo(Uri.parse(uriText),
                f.getOrDefault("name", "video.mp4"),
                parseLong(f.get("size")), parseLong(f.get("duration")),
                (int) parseLong(f.get("width")),
                (int) parseLong(f.get("height")),
                (int) parseLong(f.get("bitrate")),
                (int) parseLong(f.get("fps")),
                emptyToNull(f.get("codec")),
                emptyToNull(f.get("audioCodec")), 0);
            q.toolLabel = f.getOrDefault("tool", "Compress");
            q.outputName = f.getOrDefault("outputName", "video.mp4");
            String limit = f.get("limit");
            q.limitBytes = limit == null || limit.isEmpty()
                ? null : parseLong(limit);
            q.audio = Boolean.parseBoolean(f.get("audio"));
            q.gif = Boolean.parseBoolean(f.get("gif"));
            q.gifStartMs = parseLong(f.get("gifStart"));
            q.gifEndMs = parseLong(f.get("gifEnd"));
            q.gifDurationSec = (int) parseLong(f.get("gifDur"));
            q.gifFps = (int) parseLong(f.get("gifFps"));
            q.gifWidth = (int) parseLong(f.get("gifWidth"));
            q.gifColors = (int) parseLong(f.get("gifColors"));
            if (q.gifColors <= 0) q.gifColors = 256;
            q.gifDither = Boolean.parseBoolean(f.get("gifDither"));
            q.gifTargetBytes = parseLong(f.get("gifTarget"));
            q.error = emptyToNull(f.get("error"));
            q.queuedAtMs = parseLong(f.get("queuedAt"));
            Engine.JobSpec sp = new Engine.JobSpec();
            String input = f.get("s_input");
            sp.input = input == null || input.isEmpty()
                ? q.info.uri : Uri.parse(input);
            sp.videoBitrate = (int) parseLong(f.get("s_vb"));
            sp.audioBitrate = (int) parseLong(f.get("s_ab"));
            if (sp.audioBitrate <= 0) sp.audioBitrate = 128_000;
            sp.h265 = Boolean.parseBoolean(f.get("s_h265"));
            sp.targetHeight = (int) parseLong(f.get("s_th"));
            sp.targetWidth = (int) parseLong(f.get("s_tw"));
            sp.capShortSide = (int) parseLong(f.get("s_cap"));
            sp.sourceWidth = (int) parseLong(f.get("s_sw"));
            sp.sourceHeight = (int) parseLong(f.get("s_sh"));
            sp.frameRate = (int) parseLong(f.get("s_fr"));
            sp.mute = Boolean.parseBoolean(f.get("s_mute"));
            sp.removeVideo = Boolean.parseBoolean(f.get("s_removeVideo"));
            sp.trimStartMs = parseLong(f.get("s_trimStart"));
            sp.trimEndMs = parseLong(f.get("s_trimEnd"));
            try {
                sp.speed = Float.parseFloat(
                    f.getOrDefault("s_speed", "1"));
            } catch (Exception ignored) { sp.speed = 1f; }
            sp.volumePercent = (int) parseLong(f.get("s_volume"));
            if (sp.volumePercent <= 0) sp.volumePercent = 100;
            sp.cropToFit = Boolean.parseBoolean(f.get("s_crop"));
            sp.aspect = (int) parseLong(f.get("s_aspect"));
            sp.fitMode = (int) parseLong(f.get("s_fit"));
            try {
                sp.panX = Float.parseFloat(f.getOrDefault("s_panX", "0"));
                sp.panY = Float.parseFloat(f.getOrDefault("s_panY", "0"));
            } catch (Exception ignored) {}
            sp.losslessTrim = Boolean.parseBoolean(f.get("s_lossless"));
            sp.remux = Boolean.parseBoolean(f.get("s_remux"));
            sp.audioCopy = Boolean.parseBoolean(f.get("s_audioCopy"));
            sp.softwareDecoder = Boolean.parseBoolean(f.get("s_software"));
            sp.hdrSdr = Boolean.parseBoolean(f.get("s_hdr"));
            sp.platformName = emptyToNull(f.get("s_platform"));
            sp.neverBigger = Boolean.parseBoolean(f.get("s_neverBigger"));
            q.spec = sp;
            q.callback = null;
            return q;
        } catch (Exception e) {
            return null;
        }
    }

    private static long parseLong(String v) {
        try { return v == null ? 0 : Long.parseLong(v); }
        catch (Exception e) { return 0; }
    }

    private static String emptyToNull(String v) {
        return v == null || v.isEmpty() ? null : v;
    }

    void restoreDurableQueue() {
        try {
            android.content.SharedPreferences sp =
                getSharedPreferences("zyro_queue", MODE_PRIVATE);
            String current = sp.getString("current", "");
            if (current != null && !current.isEmpty()) {
                QueuedJob interrupted = jobFromFields(
                    Logic.decodeJobRecord(current));
                if (interrupted != null) {
                    interrupted.error = Logic.INTERRUPTED_JOB_ERROR;
                    failedJobs.add(interrupted);
                }
            }
            org.json.JSONArray failed = new org.json.JSONArray(
                sp.getString("failed", "[]"));
            for (int i = 0; i < failed.length(); i++) {
                QueuedJob q = jobFromFields(Logic.decodeJobRecord(
                    failed.optString(i)));
                if (q != null && failedJobs.size() < 10) {
                    failedJobs.add(q);
                }
            }
            org.json.JSONArray waiting = new org.json.JSONArray(
                sp.getString("waiting", "[]"));
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < waiting.length(); i++) {
                String record = waiting.optString(i);
                if (!seen.add(record)) continue;
                QueuedJob q = jobFromFields(
                    Logic.decodeJobRecord(record));
                if (q != null
                        && jobQueue.size() < Logic.MAX_QUEUED_JOBS) {
                    jobQueue.add(q);
                }
            }
            persistDurableQueue();
            if (!jobQueue.isEmpty()) {
                toast(jobQueue.size()
                    + " queued job(s) restored. They run on their own.");
                drainQueueIfIdle();
            }
        } catch (Exception ignored) {}
    }

    /** Old job/sample temp files from a killed process. Only our
     *  own cache prefixes, only older than a day, never results
     *  the user may still save from this session. */
    void cleanupStaleTempFiles() {
        executor.execute(() -> {
            try {
                File[] files = getCacheDir().listFiles();
                if (files == null) return;
                long cutoff = System.currentTimeMillis()
                    - 24L * 3600 * 1000;
                for (File f : files) {
                    String n = f.getName();
                    if ((n.startsWith("job_")
                            || n.startsWith("job_retry_")
                            || n.startsWith("sample_")
                            || n.startsWith("copy_")
                            || n.startsWith("gif_"))
                            && f.lastModified() < cutoff) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            } catch (Exception ignored) {}
        });
    }

    /**
     * Full job: transcode, measure real file, one auto retry if over a
     * PASS limit, save to gallery, record history. Callback on main.
     */
    void executeJob(Engine.JobSpec spec, Store.VideoInfo info, String toolLabel,
                    String outputName, Long limitBytes, boolean audio,
                    JobCallback callback) {
        QueuedJob q = new QueuedJob();
        q.spec = spec;
        q.info = info;
        q.toolLabel = toolLabel;
        q.outputName = outputName;
        q.limitBytes = limitBytes;
        q.audio = audio;
        q.callback = callback;
        enqueueJob(q);
    }

    private void runJobNow(Engine.JobSpec spec, Store.VideoInfo info,
                           String toolLabel, String outputName,
                           Long limitBytes, boolean audio,
                           JobCallback callback) {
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
                if ((spec.remux || spec.audioCopy) && !encoded) {
                    // Same-codec convert or AAC extract by stream
                    // copy. Failure re-encodes and the note says so.
                    try {
                        jobStatus = spec.audioCopy
                            ? "Copying audio" : "Remuxing";
                        notifyJobUi();
                        engine.runStreamCopy(spec.input,
                            spec.trimStartMs, spec.trimEndMs, tmp,
                            pct -> updateJobProgress(pct),
                            !spec.audioCopy);
                        if (tmp.length() > 0) {
                            encoded = true;
                            fallbackNote = (spec.audioCopy
                                ? "Audio copied without re-encoding. "
                                : Logic.REMUX_DONE_NOTE + " ");
                        }
                    } catch (Exception copyFailed) {
                        if (cancelRequested) throw copyFailed;
                        fallbackNote = (spec.audioCopy
                            ? "Audio copy was not possible, so it "
                                + "was re-encoded instead. "
                            : Logic.REMUX_FALLBACK_NOTE + " ");
                        jobStatus = "Compressing";
                        jobProgress = 0;
                        notifyJobUi();
                    }
                }
                if (spec.losslessTrim && !audio && !encoded) {
                    // Real stream copy when the file allows it.
                    // Failure falls through to a normal re-encode
                    // and the result note says so, never fake.
                    try {
                        jobStatus = "Lossless copy";
                        notifyJobUi();
                        engine.runLosslessTrim(spec.input,
                            spec.trimStartMs, spec.trimEndMs, tmp,
                            pct -> updateJobProgress(pct));
                        if (tmp.length() > 0) {
                            encoded = true;
                            fallbackNote = Logic.LOSSLESS_DONE_NOTE
                                + " ";
                        }
                    } catch (Exception losslessFailed) {
                        if (cancelRequested) throw losslessFailed;
                        fallbackNote = Logic.LOSSLESS_FALLBACK_NOTE
                            + " ";
                        jobStatus = "Compressing";
                        jobProgress = 0;
                        notifyJobUi();
                    }
                }
                java.util.List<Logic.FallbackStep> steps =
                    Logic.fallbackSteps(spec.h265, spec.capShortSide,
                        spec.frameRate, spec.volumePercent,
                        info.width, info.height, spec.removeVideo);
                for (int i = 0; !encoded && i < steps.size(); i++) {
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
                        attempt.softwareDecoder = step.softwareDecoder;
                        attempt.hdrSdr = step.hdrSdr;
                        if (step.clearEffects) {
                            attempt.cropToFit = false;
                            attempt.aspect = 0;
                            attempt.volumePercent = 100;
                            // Clearing crop must also clear the
                            // cropped target size, else the retry
                            // still encodes the rejected frame.
                            attempt.targetWidth = 0;
                            attempt.targetHeight = 0;
                        }
                        // Speed is the user's chosen result, never
                        // an effect a retry may silently reset.
                        attempt.speed = Logic.fallbackSpeed(spec.speed,
                            step.clearEffects);
                    }
                    if (!attempt.removeVideo) {
                        if (spec.targetWidth > 0
                                && spec.targetHeight > 0) {
                            // Keep the chosen size exactly: aspect
                            // preview and custom Resize W x H both
                            // land here. Safer
                            // steps only scale it down, never back
                            // to the source aspect.
                            // Every retry truly shrinks and
                            // aligns to 16: cap scaling was 1.0
                            // for a 404-wide target, so all five
                            // tries hit the same rejected size.
                            int[] size = Logic.fallbackTargetSize(
                                spec.targetWidth, spec.targetHeight,
                                i);
                            attempt.targetWidth = size[0];
                            attempt.targetHeight = size[1];
                            attempt.videoBitrate =
                                Logic.fallbackBitrate(
                                    spec.videoBitrate, size[0],
                                    size[1], info.fps);
                        } else {
                            int[] size = Logic.encodeSize(info.width,
                                info.height, step.capShortSide);
                            boolean scaled = step.capShortSide > 0
                                && Logic.shortSide(info.width,
                                    info.height) > step.capShortSide;
                            attempt.targetWidth = scaled ? size[0] : 0;
                            attempt.targetHeight = scaled ? size[1] : 0;
                        }
                    }
                    if (i > 0) {
                        jobStatus = "That setting was refused, retrying: "
                            + step.label;
                        jobProgress = 0;
                        notifyJobUi();
                    }
                    try {
                        engine.run(attempt, tmp, pct -> {
                            updateJobProgress(pct);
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
                                int chosenW = spec.targetWidth > 0
                                    ? spec.targetWidth : info.width;
                                int chosenH = spec.targetHeight > 0
                                    ? spec.targetHeight : info.height;
                                int actualW = attempt.targetWidth > 0
                                    ? attempt.targetWidth : info.width;
                                int actualH = attempt.targetHeight > 0
                                    ? attempt.targetHeight
                                    : info.height;
                                fallbackNote = fallbackNote
                                    + Logic.fallbackChangeNote(
                                        spec.h265, attempt.h265,
                                        chosenW, chosenH,
                                        actualW, actualH,
                                        spec.mute, attempt.mute,
                                        spec.frameRate,
                                        attempt.frameRate)
                                    + Logic.fallbackEngineNote(
                                        attempt.softwareDecoder,
                                        attempt.hdrSdr,
                                        step.clearEffects,
                                        i == steps.size() - 1
                                            && !attempt.softwareDecoder,
                                        spec.audioBitrate,
                                        attempt.audioBitrate);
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
                    // Step resolution down too, or the encoder
                    // floor at this size blocks the correction.
                    int retrySide = Logic.shortSide(
                        current.targetWidth > 0 ? current.targetWidth
                            : info.width,
                        current.targetHeight > 0 ? current.targetHeight
                            : info.height);
                    int lowerCap = Logic.nextLowerCap(retrySide);
                    if (lowerCap > 0) {
                        int[] retrySize = Logic.encodeSize(info.width,
                            info.height, lowerCap);
                        retry.capShortSide = lowerCap;
                        retry.targetWidth = retrySize[0];
                        retry.targetHeight = retrySize[1];
                    }
                    File retryTmp = new File(getCacheDir(),
                        "job_retry_" + System.currentTimeMillis()
                            + "." + ext);
                    try {
                        engine.run(retry, retryTmp, pct -> {
                            updateJobProgress(pct);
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
                boolean originalReturned = false;
                if (spec.neverBigger && !audio
                        && Logic.neverBiggerAction(actual, info.sizeBytes,
                            info.name, ext)
                            == Logic.NEVER_BIGGER_COPY_ORIGINAL) {
                    // Quick promise: never hand back a bigger file.
                    try (java.io.InputStream in = getContentResolver()
                             .openInputStream(info.uri);
                         java.io.OutputStream out =
                             new java.io.FileOutputStream(tmp)) {
                        if (in == null) throw new Exception("no stream");
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    } catch (Exception copyFailed) {
                        if (cancelRequested) throw copyFailed;
                    }
                    if (tmp.length() == info.sizeBytes) {
                        actual = tmp.length();
                        originalReturned = true;
                    }
                }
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
                if (originalReturned) {
                    note.append("Compressed output was not smaller, so "
                        + "the original copy was saved instead. ");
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
                data.platformName = spec.platformName;
                data.limitBytes = limitBytes == null ? 0 : limitBytes;
                int specW = current.targetWidth > 0
                    ? current.targetWidth : info.width;
                int specH = current.targetHeight > 0
                    ? current.targetHeight : info.height;
                data.specLine = Logic.specLine(specW, specH, current.h265,
                    current.frameRate > 0 ? current.frameRate : info.fps,
                    current.videoBitrate / 1000,
                    current.audioBitrate / 1000,
                    current.mute && !audio);
                data.audio = audio;
                data.saved = savedUri != null;
                data.tempFile = keptTemp;
                data.outputName = outputName;
                jobRunning = false;
                notifyJobUi();
                notifyJob(toolLabel, 1, info.sizeBytes, actual, 100);
                onJobSettled(true, null);
                main.post(() -> {
                    hapticSuccess();
                    if (callback != null) callback.onDone(data);
                });
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null ? "Something went wrong."
                                              : e.getMessage());
                jobError = msg;
                notifyJobUi();
                if (!cancelRequested) {
                    notifyJob(toolLabel, 2, info.sizeBytes, 0, 0);
                }
                onJobSettled(false, msg);
                main.post(() -> {
                    if (!cancelRequested) hapticError();
                    if (callback != null) callback.onError(msg);
                });
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        });
    }


    /**
     * Real sample preview: encode a true 3-5 second slice with
     * the exact chosen settings and measure it. The full-size
     * estimate is scaled from measured bytes, never a formula.
     */
    void runSamplePreview(Engine.JobSpec spec, Store.VideoInfo info,
                          SampleCallback callback) {
        if (jobRunning || sampleRunning || !jobQueue.isEmpty()) {
            callback.onSample(null, 0, 0,
                "A job is already running.", null);
            return;
        }
        sampleRunning = true;
        cancelRequested = false;
        long[] window = Logic.sampleWindow(info.durationMs);
        Engine.JobSpec sample = spec.copy();
        sample.trimStartMs = window[0];
        sample.trimEndMs = window[1];
        sample.neverBigger = false;
        executor.execute(() -> {
            java.io.File tmp = new java.io.File(getCacheDir(),
                "sample_" + System.currentTimeMillis() + ".mp4");
            String fallbackNote = "";
            try {
                // Samples use the same real codec fallback ladder as
                // full jobs. A sample must not fail on the first codec
                // rejection while the full encode would safely retry.
                java.util.List<Logic.FallbackStep> steps =
                    Logic.fallbackSteps(sample.h265, sample.capShortSide,
                        sample.frameRate, sample.volumePercent,
                        info.width, info.height, sample.removeVideo);
                Exception lastFailure = null;
                boolean encoded = false;
                for (int i = 0; i < steps.size() && !encoded; i++) {
                    Logic.FallbackStep step = steps.get(i);
                    Engine.JobSpec attempt = sample.copy();
                    attempt.h265 = step.h265;
                    attempt.frameRate = step.frameRate;
                    attempt.volumePercent = step.volumePercent;
                    if (i > 0) {
                        attempt.audioBitrate = step.audioBitrate;
                        attempt.mute = sample.mute || step.mute;
                        attempt.softwareDecoder = step.softwareDecoder;
                        attempt.hdrSdr = step.hdrSdr;
                        if (step.clearEffects) {
                            attempt.cropToFit = false;
                            attempt.aspect = 0;
                            attempt.volumePercent = 100;
                            attempt.targetWidth = 0;
                            attempt.targetHeight = 0;
                        }
                        attempt.speed = Logic.fallbackSpeed(sample.speed,
                            step.clearEffects);
                    }
                    if (!attempt.removeVideo) {
                        if (sample.targetWidth > 0
                                && sample.targetHeight > 0) {
                            int[] size = Logic.fallbackTargetSize(
                                sample.targetWidth, sample.targetHeight, i);
                            attempt.targetWidth = size[0];
                            attempt.targetHeight = size[1];
                            attempt.videoBitrate = Logic.fallbackBitrate(
                                sample.videoBitrate, size[0], size[1],
                                info.fps);
                        } else {
                            int[] size = Logic.encodeSize(info.width,
                                info.height, step.capShortSide);
                            boolean scaled = step.capShortSide > 0
                                && Logic.shortSide(info.width, info.height)
                                    > step.capShortSide;
                            attempt.targetWidth = scaled ? size[0] : 0;
                            attempt.targetHeight = scaled ? size[1] : 0;
                        }
                    }
                    try {
                        engine.run(attempt, tmp, null);
                        if (tmp.length() > 0) {
                            encoded = true;
                            if (i > 0) {
                                int chosenW = sample.targetWidth > 0
                                    ? sample.targetWidth : info.width;
                                int chosenH = sample.targetHeight > 0
                                    ? sample.targetHeight : info.height;
                                int actualW = attempt.targetWidth > 0
                                    ? attempt.targetWidth : info.width;
                                int actualH = attempt.targetHeight > 0
                                    ? attempt.targetHeight : info.height;
                                fallbackNote = Logic.fallbackChangeNote(
                                    sample.h265, attempt.h265,
                                    chosenW, chosenH, actualW, actualH,
                                    sample.mute, attempt.mute,
                                    sample.frameRate, attempt.frameRate)
                                    + Logic.fallbackEngineNote(
                                        attempt.softwareDecoder,
                                        attempt.hdrSdr,
                                        step.clearEffects,
                                        i == steps.size() - 1
                                            && !attempt.softwareDecoder,
                                        sample.audioBitrate,
                                        attempt.audioBitrate);
                            }
                        } else {
                            lastFailure = new Exception("Sample output was empty.");
                        }
                    } catch (Exception e) {
                        if (cancelRequested) throw e;
                        lastFailure = e;
                    }
                }
                if (!encoded) {
                    String detail = lastFailure == null
                        || lastFailure.getMessage() == null
                        ? "No supported codec configuration succeeded."
                        : lastFailure.getMessage();
                    throw new Exception("Sample could not be made after "
                        + steps.size() + " safe attempts. " + detail);
                }
                long bytes = tmp.length();
                sampleRunning = false;
                drainQueueIfIdle();
                String note = fallbackNote;
                main.post(() -> callback.onSample(tmp, bytes,
                    window[2], null, note));
            } catch (Exception e) {
                sampleRunning = false;
                drainQueueIfIdle();
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                String msg = e.getMessage() == null
                    ? "Sample could not be made on this phone."
                    : e.getMessage();
                main.post(() -> callback.onSample(null, 0, 0, msg, null));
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
        executeGifJob(info, startMs, startMs + durationSec * 1000L,
            fps, maxWidth, 256, false, 0, callback);
    }

    void executeGifJob(Store.VideoInfo info, long startMs, long endMs,
                       int fps, int maxWidth, int colors,
                       boolean dither, long targetBytes,
                       JobCallback callback) {
        QueuedJob q = new QueuedJob();
        q.info = info;
        q.toolLabel = "To GIF";
        q.gif = true;
        q.gifStartMs = startMs;
        q.gifEndMs = endMs;
        q.gifDurationSec = (int) Math.max(1,
            (endMs - startMs) / 1000);
        q.gifFps = fps;
        q.gifWidth = maxWidth;
        q.gifColors = colors;
        q.gifDither = dither;
        q.gifTargetBytes = targetBytes;
        q.callback = callback;
        enqueueJob(q);
    }

    private void runGifJobNow(QueuedJob q, JobCallback callback) {
        Store.VideoInfo info = q.info;
        long startMs = q.gifStartMs;
        long endMs = q.gifEndMs > startMs ? q.gifEndMs
            : startMs + q.gifDurationSec * 1000L;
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
                int planFps = q.gifFps;
                int planWidth = q.gifWidth;
                int planColors = q.gifColors;
                if (q.gifTargetBytes > 0) {
                    int[] plan = Logic.gifPlanForTarget(
                        q.gifTargetBytes, startMs, endMs, planFps,
                        planWidth, planColors, q.gifDither,
                        info.width, info.height);
                    planFps = plan[0];
                    planWidth = plan[1];
                    planColors = plan[2];
                }
                engine.runGif(info.uri, startMs, endMs, planFps,
                    planWidth, info.width, info.height, planColors,
                    q.gifDither, tmp,
                    pct -> updateJobProgress(pct));
                // Target size auto: measure the real file, and if
                // it is over, encode again one plan step smaller.
                for (int retry = 0; retry < 3
                        && q.gifTargetBytes > 0
                        && tmp.length() > q.gifTargetBytes
                        && !cancelRequested; retry++) {
                    int[] next = Logic.gifNextSmallerPlan(planFps,
                        planWidth, planColors);
                    if (next[0] == planFps && next[1] == planWidth
                            && next[2] == planColors) break;
                    planFps = next[0];
                    planWidth = next[1];
                    planColors = next[2];
                    jobStatus = "Over target, making GIF smaller";
                    jobProgress = 0;
                    notifyJobUi();
                    engine.runGif(info.uri, startMs, endMs, planFps,
                        planWidth, info.width, info.height,
                        planColors, q.gifDither, tmp,
                        pct -> updateJobProgress(pct));
                }
                long actual = tmp.length();
                int fps = planFps;
                int maxWidth = planWidth;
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
                data.note = Logic.formatDuration(endMs - startMs)
                    + " · " + Logic.gifPlanLabel(fps, maxWidth,
                        planColors, q.gifDither)
                    + (q.gifTargetBytes > 0
                        ? (actual <= q.gifTargetBytes
                            ? " · inside " + Logic.formatBytes(
                                q.gifTargetBytes) + " target"
                            : " · still over " + Logic.formatBytes(
                                q.gifTargetBytes)
                                + " target at the smallest plan")
                        : "");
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
                notifyJob("To GIF", 1, info.sizeBytes, actual, 100);
                onJobSettled(true, null);
                main.post(() -> {
                    hapticSuccess();
                    if (callback != null) callback.onDone(data);
                });
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null ? "Something went wrong."
                                              : e.getMessage());
                jobError = msg;
                notifyJobUi();
                if (!cancelRequested) {
                    notifyJob("To GIF", 2, info.sizeBytes, 0, 0);
                }
                onJobSettled(false, msg);
                main.post(() -> {
                    if (!cancelRequested) hapticError();
                    if (callback != null) callback.onError(msg);
                });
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
        // Save the leaving tab scroll, restore the arriving tab.
        if (mainShown && currentContent != null
                && !tab.equals(currentTab)) {
            ScrollView leaving = findScroll(currentContent);
            if (leaving != null) {
                tabScroll.put(currentTab, leaving.getScrollY());
            }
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
        Integer savedScroll = tabScroll.get(tab);
        if (savedScroll != null && savedScroll > 0) {
            ScrollView arriving = findScroll(screen);
            if (arriving != null) {
                int y = savedScroll;
                arriving.getViewTreeObserver()
                    .addOnPreDrawListener(
                    new android.view.ViewTreeObserver
                        .OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            arriving.getViewTreeObserver()
                                .removeOnPreDrawListener(this);
                            arriving.scrollTo(0, y);
                            return true;
                        }
                    });
            }
        }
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
            lastActivityQueueSig = activityQueueSig();
            // The job card paints progress in place through its own
            // listener. Rebuilding the whole screen per percent was
            // a blink machine; rebuild only when running flips.
            JobUiListener cardListener = jobUiListener;
            jobUiListener = () -> {
                if (!"Activity".equals(currentTab)) return;
                if (cardListener != null) cardListener.onJobChanged();
                if (jobRunning != lastActivityRunning
                        || !activityQueueSig()
                            .equals(lastActivityQueueSig)) {
                    lastActivityRunning = jobRunning;
                    lastActivityQueueSig = activityQueueSig();
                    showMain("Activity", true);
                }
            };
        }
    }

    View tabBar(String selected) {
        LinearLayout bar = Ui.row(this);
        android.graphics.drawable.GradientDrawable barBg =
            new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                palette.dark ? new int[]{0xF21A2438, 0xF2101727}
                             : new int[]{0xFFFFFFFF, 0xFFF7F9FE});
        barBg.setCornerRadius(Ui.dp(this, 24));
        barBg.setStroke(Math.max(1, Ui.dp(this, 1)), palette.cardBorder);
        bar.setBackground(barBg);
        bar.setElevation(Ui.dp(this, palette.dark ? 10 : 6));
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
                        palette.dark ? new int[]{0x552F7BFF, 0x557C5CFF, 0x55E84FA3} : new int[]{0x6A2F7BFF, 0x6A7C5CFF, 0x6AE84FA3});
                selBg.setCornerRadius(Ui.dp(this, 18));
                selBg.setStroke(Math.max(1, Ui.dp(this, 1)), palette.dark ? 0x38FFFFFF : 0x557C5CFF);
                item.setBackground(selBg);
            }
            // Keep all four destinations inside their equal-width slots on
            // compact phones and larger display/font scales.
            item.setPadding(Ui.dp(this, 6), Ui.dp(this, 8),
                Ui.dp(this, 6), Ui.dp(this, 8));
            item.setMinimumHeight(Ui.dp(this, Ui.TOUCH_MIN));
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            item.addView(sel ? Ui.icon(this, icons[i], 23)
                : Ui.icon(this, icons[i], 23, palette.muted));
            TextView label = Ui.text(this, tab, 10.5f,
                sel ? palette.text : palette.muted, true);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            if (Build.VERSION.SDK_INT >= 26) {
                label.setAutoSizeTextTypeUniformWithConfiguration(9, 11, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            } else {
                label.setTextSize(9.5f);
            }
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
        if (isFinishing()) {
            // Explicit exit stops work cleanly; leaving to Home or
            // another app keeps the foreground job running.
            cancelAllJobs();
            JobService.stop(this);
            JobService.cancelCurrentHandler = null;
            JobService.cancelAllHandler = null;
            JobService.timeoutHandler = null;
            if (engine != null) engine.cancel();
        }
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
