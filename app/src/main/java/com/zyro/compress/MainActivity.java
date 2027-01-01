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
    // Step 31: Android 11+ media delete/write consent.
    static final int REQ_MEDIA_CONSENT = 1004;
    // Step 26: preset export/import document pickers.
    static final int REQ_PRESET_DOCUMENT = 1005;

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

    FrameLayout root;
    Ui.Backdrop backdrop;
    FrameLayout contentHost;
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
    // Directional pager slide for the next setScreen:
    // +1 arrives from the right, -1 from the left, 0 vertical.
    int slideNextDirection = 0;
    long lastHapticMs = 0;
    String currentTab = "Home";
    final java.util.Map<String, Integer> tabScroll =
        new java.util.HashMap<>();
    boolean mainShown = false;
    // v1.14.31 audit: dock-scroll marker lives in this map,
    // never in a ScrollView's own tag (outputListScroll /
    // managerListScroll dedicated positions were overwritten).
    final java.util.WeakHashMap<View, Boolean> dockScrollViews =
        new java.util.WeakHashMap<>();
    java.util.List<Uri> pendingShareUris = null;
    boolean pendingOpenActivity = false;
    String pendingShareMime = null;
    long lastJobNotifyMs = 0;
    // System Back: one level back inside the app. Only Home closes.
    String currentRoute = "Home";
    Runnable backAction = null;

    /** Register where system Back goes from this screen. */
    void setBackRoute(String route, Runnable action) {
        currentRoute = route;
        CrashReporter.noteScreen(route);
        backAction = Logic.backRoute(route) == null ? null : action;
    }

    // One-level back stack: Setup opened from Home returns to
    // Home, a Tool opened from Setup returns to that Setup, never
    // a full-back jump to the Compress hub. Rebuilds of the same
    // screen never push; returning to the stacked screen pops it.
    final java.util.ArrayDeque<Object[]> navStack =
        new java.util.ArrayDeque<>();
    Runnable currentScreenRebuild = null;
    boolean navigatingBack = false;
    // In-screen back step (manager folder/selection/search,
    // Files Finished segment, Settings search). Tied to the
    // screen root view: once that root leaves the window the
    // handler is dead and can never swallow a later Back.
    java.util.function.BooleanSupplier localBackHandler = null;
    View localBackRoot = null;
    void setLocalBackHandler(View rootView,
            java.util.function.BooleanSupplier handler) {
        localBackRoot = rootView;
        localBackHandler = handler;
    }
    boolean consumeLocalBack() {
        if (localBackHandler == null || localBackRoot == null) {
            return false;
        }
        if (!localBackRoot.isAttachedToWindow()
                || !treeContains(currentContent, localBackRoot)) {
            localBackHandler = null;
            localBackRoot = null;
            return false;
        }
        return localBackHandler.getAsBoolean();
    }

    void enterSubScreen(String route, Runnable rebuild) {
        if (!route.equals(currentRoute) && !navigatingBack
                && !refreshNext) {
            Object[] top = navStack.peek();
            if (top != null && route.equals(top[0])) {
                navStack.pop();
            } else if (currentScreenRebuild != null) {
                navStack.push(new Object[]{
                    currentRoute, currentScreenRebuild});
            }
        }
        navigatingBack = false;
        currentRoute = route;
        CrashReporter.noteScreen(route);
        currentScreenRebuild = rebuild;
        backAction = this::goBack;
    }

    /** Settings sub-pages are normal stack entries now
     *  (v1.13.0): Back returns one step to wherever the page
     *  was opened from, never straight to the main screen. */
    Runnable settingsReturn = null;
    void runSettingsReturn() { goBack(); }

    /** In-app back button and system Back share this one route. */
    void goBack() {
        if (consumeLocalBack()) {
            backNext = true;
            return;
        }
        Object[] top = navStack.poll();
        backNext = true;
        if (top != null) {
            navigatingBack = true;
            currentRoute = (String) top[0];
            ((Runnable) top[1]).run();
            return;
        }
        if (!"Home".equals(currentRoute)) {
            showMain("Home");
        } else {
            // v1.14.26: Back on Home parks the task instead of
            // finishing the activity. Finishing forced a cold
            // relaunch on reopen: system snapshot of the old
            // screen over the rebuilt Home, double everything.
            // Parked, reopen resumes this exact screen, one dock,
            // one title, first frame clean.
            moveTaskToBack(true);
        }
    }

    @Override
    public void onBackPressed() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!Logic.shouldAcceptTap(lastBackMs, now)) return;
        lastBackMs = now;
        // v1.13.0: one step at a time. Local state first
        // (folder/selection/search/segment), then the screen
        // stack, then the tab. Only Home itself exits. The old
        // backAction-only route jumped straight to main from
        // Settings sub-pages, Result and manager internals.
        if (consumeLocalBack()) {
            backNext = true;
            return;
        }
        if ("Home".equals(currentRoute) && navStack.isEmpty()) {
            moveTaskToBack(true);
            return;
        }
        backNext = true;
        goBack();
    }

    /**
     * Predictive back: same one-level route, with a real preview.
     * While the gesture moves, the current screen travels and
     * scales a little at full opacity, never an alpha ghost.
     * Cancel restores it exactly; invoke runs the one-level route.
     */
    void registerPredictiveBack() {
        // v1.14.39: plain back callback only. The animated
        // preview scaled/translated the whole content (Files
        // title, breadcrumb, dock) under the finger, which
        // read as double/ghost text on every folder back.
        // Back now swaps instantly, one screen per frame.
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                () -> onBackPressed());
        } catch (Exception ignored) {}
    }

    private void resetBackPreview() {
        if (currentContent != null) Ui.resetView(currentContent);
    }

    /** System theme changed while running: react at once. */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Rotate/resize: same screen relayouts; clear any frozen
        // transition transform so it never doubles on the new size.
        slideNextDirection = 0;
        resetBackPreview();
        if (currentContent != null) {
            Ui.resetTree(currentContent);
            currentContent.requestLayout();
        }
        if (prefs == null || !"Auto".equals(prefs.theme())) return;
        boolean systemDark = (newConfig.uiMode
            & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        boolean wasDark = palette != null && palette.dark;
        if (systemDark == wasDark) return;
        applyTheme();
        if (!mainShown) return;
        // Rebuild the CURRENT screen in the new palette, keeping
        // Setup/Tool/Batch/Result state (D-30).
        if (currentScreenRebuild != null) {
            markRefresh();
            currentScreenRebuild.run();
        } else {
            showMain(currentTab, true);
        }
    }

    /**
     * Files shared or opened into Zyro (video, audio or
     * image, Step 28): SEND, SEND_MULTIPLE and open-with
     * VIEW, with ClipData as fallback when EXTRA_STREAM is
     * missing, which some gallery apps do.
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
        if (out.size() > 50) {
            out = new ArrayList<>(out.subList(0, 50));
            toast("Only the first 50 shared files were taken.");
        }
        for (Uri u : out) persistReadAccess(u);
        pendingShareMime = intent.getType();
        return out.isEmpty() ? null : out;
    }

    /** Real kind of one shared file: resolver type first,
     *  the intent mime as fallback, never a guess. */
    private int sharedKindOf(Uri uri) {
        String type = null;
        try { type = getContentResolver().getType(uri); }
        catch (Exception ignored) {}
        int kind = ToolRegistry.kindFromMime(type);
        if (kind == ToolRegistry.NONE) {
            kind = ToolRegistry.kindFromMime(pendingShareMime);
        }
        return kind;
    }

    void handlePendingShare() {
        if (pendingShareUris == null) return;
        java.util.List<Uri> uris = pendingShareUris;
        pendingShareUris = null;
        executor.execute(() -> {
            // One kind per share: the first file decides,
            // other kinds are left out and said plainly.
            int kind = ToolRegistry.NONE;
            java.util.List<Uri> same = new ArrayList<>();
            for (Uri u : uris) {
                int k = sharedKindOf(u);
                if (k == ToolRegistry.NONE) continue;
                if (kind == ToolRegistry.NONE) kind = k;
                if (k == kind) same.add(u);
            }
            final int kindF = kind;
            final int ignored = uris.size() - same.size();
            java.util.List<Store.VideoInfo> infos =
                new ArrayList<>();
            if (kindF == ToolRegistry.VIDEO
                    || kindF == ToolRegistry.AUDIO) {
                for (Uri u : same) {
                    Store.VideoInfo info =
                        Store.videoInfo(this, u);
                    if (info != null && info.durationMs > 0) {
                        infos.add(info);
                    }
                }
            }
            main.post(() -> {
                if (ignored > 0 && !same.isEmpty()) {
                    toast(ignored + (ignored == 1
                        ? " file of another type was left out."
                        : " files of another type were left out."));
                }
                if (kindF == ToolRegistry.NONE
                        || same.isEmpty()) {
                    toast("That shared file could not be read.");
                    return;
                }
                String kindWord =
                    ToolRegistry.kindWord(kindF);
                if (same.size() == 1) {
                    Uri uri = same.get(0);
                    if (kindF == ToolRegistry.IMAGE) {
                        String[] nameSize =
                            sharedNameSize(uri);
                        Screens.toolChooser(this, kindWord,
                            uri, nameSize[0],
                            parseLongOr0(nameSize[1]), 0);
                    } else if (infos.size() == 1) {
                        Store.VideoInfo info = infos.get(0);
                        Screens.toolChooser(this, kindWord,
                            info.uri, info.name,
                            info.sizeBytes, info.durationMs);
                    } else {
                        toast("That shared " + kindWord
                            + " could not be read.");
                    }
                    return;
                }
                // Many files: only multi tools of this kind.
                boolean imagePair = kindF
                    == ToolRegistry.IMAGE && same.size() == 2;
                if (!imagePair && ToolRegistry
                        .shareTools(kindF, same.size())
                        .isEmpty()) {
                    toast(kindF == ToolRegistry.IMAGE
                        ? "Share one image for image tools, "
                            + "or two images to compare."
                        : "No tool can take many " + kindWord
                            + " files together yet.");
                    return;
                }
                if (kindF != ToolRegistry.IMAGE
                        && infos.size() != same.size()) {
                    toast("Some shared files could not "
                        + "be read.");
                    return;
                }
                Screens.shareChooser(this, kindF, same, infos);
            });
        });
    }

    private static long parseLongOr0(String value) {
        try { return Long.parseLong(value); }
        catch (Exception e) { return 0; }
    }

    /** Display name and size of a shared image. */
    private String[] sharedNameSize(Uri uri) {
        String name = "Image";
        long size = 0;
        try (android.database.Cursor cursor =
                getContentResolver().query(uri,
                    new String[]{
                        android.provider.OpenableColumns
                            .DISPLAY_NAME,
                        android.provider.OpenableColumns.SIZE},
                    null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                if (!cursor.isNull(0)) {
                    name = cursor.getString(0);
                }
                if (!cursor.isNull(1)) {
                    size = cursor.getLong(1);
                }
            }
        } catch (Exception ignored) {}
        return new String[]{name, String.valueOf(size)};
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
    volatile int smallerRetriesUsed = 0;
    volatile int jobProgress = 0;
    // Tool 01 A1 progress: the real encode temp file, so the
    // progress card can show measured MB so far, never a guess.
    // Set for the main encode and each correction retry.
    volatile java.io.File currentJobTempFile = null;
    volatile String jobError = null;
    volatile boolean cancelRequested = false;
    volatile boolean serviceTimedOut = false;
    // ETA from real progress speed, -1 while estimating.
    volatile long jobEtaMs = -1;
    volatile long jobStartedMs = 0;
    // Per-attempt start for ETA: a retry is a new encode, its
    // ETA must never inherit the previous attempt's last seconds.
    volatile long attemptStartedMs = 0;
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
        // Step 23: loop/speed/caption/dither mode ride
        // the queue so a restored job is the same GIF.
        int gifLoop = 0;
        int gifSpeedTenths = 10;
        int gifDitherMode = Logic.GIF_DITHER_SMOOTH;
        String gifCaption = "";
        // Step 24: image job settings ride the queue so a
        // restored job is the same image plan.
        boolean image;
        int imageMode, imageFormat, imageQuality = 82;
        boolean imageLossless;
        long imageTargetBytes;
        int imageMaxEdge, imageOutW, imageOutH;
        int imageExifPolicy = Logic.IMAGE_EXIF_NO_LOCATION;
        int imageBg;
        JobCallback callback;
        String route;
        // Originating progress screen rebuild, captured at enqueue
        // so the Activity job card tap can return to it (v1.11.2).
        Runnable returnRebuild;
        String error;
        long queuedAtMs = System.currentTimeMillis();
    }

    // Step 28: the one shared JobQueue (FIFO, capped).
    final JobQueue<QueuedJob> jobQueue =
        new JobQueue<>(Logic.MAX_QUEUED_JOBS);
    final java.util.List<QueuedJob> failedJobs =
        java.util.Collections.synchronizedList(new ArrayList<>());
    volatile QueuedJob currentJob = null;
    // Step 05 Batch pause: the running hardware encode cannot
    // pause mid-file, so Pause stops the NEXT item starting.
    // The screen and notification say exactly that.
    volatile boolean queuePaused = false;
    volatile String queuePauseReason = "";
    volatile boolean bypassLowBatteryOnce = false;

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
    java.util.function.Consumer<Uri> presetDocumentCallback;
    Runnable scanPermissionCallback;
    /** Step 31 consent queue: one system dialog at a
     *  time, every callback runs exactly once in order.
     *  A second operation can never overwrite the first
     *  operation's result. */
    private final java.util.ArrayDeque<Object[]>
        mediaConsentQueue = new java.util.ArrayDeque<>();
    private boolean mediaConsentActive = false;

    void requestMediaConsent(
            android.app.PendingIntent pending,
            java.util.function.Consumer<Boolean> callback) {
        if (pending == null) {
            if (callback != null) callback.accept(false);
            return;
        }
        mediaConsentQueue.add(new Object[]{pending, callback});
        pumpMediaConsent();
    }

    private void pumpMediaConsent() {
        if (mediaConsentActive
                || mediaConsentQueue.isEmpty()) {
            return;
        }
        Object[] next = mediaConsentQueue.peek();
        mediaConsentActive = true;
        try {
            startIntentSenderForResult(
                ((android.app.PendingIntent) next[0])
                    .getIntentSender(),
                REQ_MEDIA_CONSENT, null, 0, 0, 0);
        } catch (Exception e) {
            mediaConsentQueue.poll();
            mediaConsentActive = false;
            java.util.function.Consumer<Boolean> cb =
                (java.util.function.Consumer<Boolean>) next[1];
            if (cb != null) cb.accept(false);
            pumpMediaConsent();
        }
    }

    static final class ResultData {
        String title, tool, note;
        long inputBytes, outputBytes;
        Uri outputUri, inputUri;
        Boolean pass;
        boolean audio;
        boolean gif;
        boolean image;
        int imageFormat;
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
        // Crash reporting first, so even an early crash is saved
        // and queued for upload. No popup is ever shown.
        CrashReporter.install(this);
        // Step 28: audio focus + headphone-unplug pause
        // for every player, through the one PlaybackGuard.
        Ui.PlaybackGuard.init(this);
        // v1.14.26: splash leaves in the same frame Home draws.
        // The default splash exit animation ran over the live
        // screen on reopen and read as a second screen on top.
        if (Build.VERSION.SDK_INT >= 31) {
            getSplashScreen().setOnExitAnimationListener(
                splash -> splash.remove());
        }
        prefs = new Store.Prefs(this);
        engine = new Engine(this);
        applyTheme();
        // One persistent backdrop for the whole session, as its own
        // hardware-layer sibling BEHIND the content host. Screens swap
        // above it, so the background is never torn down (the black
        // blink) and never redrawn on a scroll frame: the compositor
        // reuses its cached texture while content scrolls over it.
        // As the content parent it replayed three full-screen
        // gradient fills per scroll frame, the lag-lag scroll.
        root = new FrameLayout(this);
        // Opaque root + window background stay for the whole
        // session (v1.13.6): dropping the window background let
        // the previous frame show through a translucent swap.
        root.setBackgroundColor(palette.bgBottom);
        backdrop = new Ui.Backdrop(this, palette);
        root.addView(backdrop, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        contentHost = new FrameLayout(this);
        contentHost.setBackgroundColor(palette.bgBottom);
        contentHost.setClipChildren(true);
        contentHost.setClipToPadding(true);
        root.addView(contentHost, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        configureEdgeToEdgeInsets();
        setContentView(root);
        root.requestApplyInsets();
        // Window background stays opaque (v1.13.6 ghost fix):
        // exactly one opaque layer stack, never a see-through
        // frame between screens.
        // Background update check job (15 min, network required) plus a
        // fresh launch check after the splash. Tools stay offline;
        // internet is used only for updates and crash reports.
        Updater.scheduleBackgroundCheck(this);
        // Notification permission is asked in context, when an update
        // download actually starts, not cold on first launch.
        pendingUpdateAction = updateActionFrom(getIntent());
        pendingShareUris = shareUrisFrom(getIntent());
        pendingOpenActivity = getIntent() != null
            && getIntent().getBooleanExtra(
                JobService.EXTRA_OPEN_ACTIVITY, false);
        registerPredictiveBack();
        restoreDurableQueue();
        cleanupStaleTempFiles();
        // Single splash: the branded system splash shows while the
        // app loads, then Home at once. No custom delay screen.
        // Step 27: a job notification tap lands on Activity.
        showMain(pendingOpenActivity ? "Activity" : "Home");
        pendingOpenActivity = false;
    }

    /**
     * API 35+ enforces edge-to-edge for modern target SDKs. Keep the
     * backdrop behind transparent system bars, but inset the actual
     * app content (including the floating tab bar) around status,
     * navigation, display-cutout and on-screen keyboard areas. This
     * prevents controls being hidden behind system UI or the IME.
     */
    private void configureEdgeToEdgeInsets() {
        if (root == null) return;
        if (Build.VERSION.SDK_INT < 30) {
            // minSdk 24 fallback: no IME inset type before API 30,
            // so a large bottom system inset means the keyboard is
            // up (adjustResize). Track it only; consume nothing.
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                setImeVisible(insets.getSystemWindowInsetBottom()
                    > Ui.dp(this, 100));
                return insets;
            });
            return;
        }
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        // v1.14.40 bottom-strip audit: navigation area
        // painted the palette background, never black,
        // even where the window does not extend into it.
        getWindow().setNavigationBarColor(palette.bgBottom);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int safeTypes = android.view.WindowInsets.Type.systemBars()
                | android.view.WindowInsets.Type.displayCutout();
            android.graphics.Insets safe = insets.getInsets(safeTypes);
            int imeBottom = insets.getInsets(
                android.view.WindowInsets.Type.ime()).bottom;
            systemBottomInsetPx = safe.bottom;
            // Full-screen edge-to-edge (v1.13.3): backdrop and
            // scrolling content run behind the transparent gesture
            // bar, so no reserved white strip sits at the bottom.
            // Only the top/side safe areas pad the content host;
            // floating bars carry the bottom inset in their own
            // margin, and the keyboard still lifts content.
            if (contentHost != null) {
                contentHost.setPadding(safe.left, safe.top, safe.right,
                    imeBottom);
            }
            applyFloatingBarInsets();
            // Keyboard up: floating dock/selection bars hide
            // instead of floating mid-screen above the IME
            // (owner screenshot, Files search). They return when
            // the keyboard closes. Every text input in the app
            // goes through this one insets path.
            setImeVisible(insets.isVisible(
                android.view.WindowInsets.Type.ime()));
            return android.view.WindowInsets.CONSUMED;
        });
    }

    void applyTheme() {
        boolean wasDark = palette != null && palette.dark;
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
        getWindow().setNavigationBarColor(palette.bgBottom);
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
        if (backdrop != null) backdrop.setPalette(palette, false);
        // v1.14.1 owner device bug: root/contentHost kept the
        // launch background forever, so Light rebuilt white
        // surfaces and dark text over a dark navy page (titles
        // invisible). Every opaque layer moves together now.
        if (root != null) root.setBackgroundColor(palette.bgBottom);
        if (contentHost != null) {
            contentHost.setBackgroundColor(palette.bgBottom);
        }
        if (palette.dark != wasDark) {
            // Views built once with the old palette must not
            // survive a theme switch: update banner buttons and
            // the cached player controls keep their old colours.
            refreshBannerPalette();
            releaseCachedPlayer();
        }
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
            contentHost.removeView(toastView);
            toastView = null;
        }
        TextView pill = Ui.text(this, msg, 13, palette.text, true);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(Ui.glass(this, palette, 999));
        pill.setPadding(Ui.dp(this, 18), Ui.dp(this, 11),
            Ui.dp(this, 18), Ui.dp(this, 11));
        pill.setElevation(Ui.dp(this, 6));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        int bottom = bannerKind.isEmpty() ? 116 : 196;
        lp.setMargins(Ui.dp(this, 24), 0, Ui.dp(this, 24),
            Ui.dp(this, bottom));
        pill.setAccessibilityLiveRegion(
            View.ACCESSIBILITY_LIVE_REGION_POLITE);
        contentHost.addView(pill, lp);
        toastView = pill;
        Ui.riseIn(this, pill, motionEnabled());
        main.postDelayed(() -> {
            if (generation == toastGeneration && toastView == pill) {
                toastView = null;
                Ui.fadeOutThen(this, pill, motionEnabled(),
                    () -> contentHost.removeView(pill));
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
     * Ghost/blink policy: outgoing content is removed before
     * incoming content becomes visible. The incoming shared-axis
     * fade runs only over the opaque theme background, never over
     * the old screen, and tracked animators are cancelled/reset
     * on rapid navigation. Refresh swaps instantly in place. The old tree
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
        if (!refresh) {
            // v1.14.27: leaving a screen silences its sound.
            // A refresh rebuild of the same tool keeps the
            // reused player playing; real navigation pauses
            // everything first, then releases the cached tool
            // player if the new screen does not carry it.
            Ui.PlaybackGuard.pauseAll();
        }
        if (!refresh && !treeContains(content, cachedPlayer)) {
            releaseCachedPlayer();
        }
        if (old != null) Ui.resetTree(old);
        // The message pill survives navigation like the update
        // banner: toast-then-navigate callers (reset, save,
        // remove, cancel) must still show their confirmation.
        // Its own timed removal still ends it.
        View survivingToast = toastView;
        if (survivingToast != null) Ui.resetView(survivingToast);
        contentHost.removeAllViews();
        Ui.resetTree(content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT);
        content.setLayoutParams(lp);
        contentHost.addView(content);
        currentContent = content;
        // v1.13.2: every scroll surface drives dock hide/show,
        // including Files grid, picker and tool setups. The
        // listener resolves the live dock at scroll time.
        attachDockScroll(content, dockView);
        content.post(() -> attachDockScroll(content, dockView));
        if (survivingToast != null) {
            if (survivingToast.getParent() != null) {
                ((ViewGroup) survivingToast.getParent())
                        .removeView(survivingToast);
            }
            FrameLayout.LayoutParams toastLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            toastLp.gravity = Gravity.BOTTOM
                | Gravity.CENTER_HORIZONTAL;
            toastLp.setMargins(Ui.dp(this, 24), 0,
                Ui.dp(this, 24), Ui.dp(this, 104));
            contentHost.addView(survivingToast, toastLp);
        }
        // Banner survives screen changes: download keeps running and
        // its banner comes back above the new screen, in place.
        if (updateBanner != null && !bannerKind.isEmpty()) {
            if (updateBanner.getParent() != null) {
                ((ViewGroup) updateBanner.getParent())
                        .removeView(updateBanner);
            }
            contentHost.addView(updateBanner, bannerLayoutParams());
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
        // Material 3 shared-axis X (v1.13.7 rebuild): old tree
        // was removed above before incoming content is visible.
        // Incoming page slides 30dp and fades sequentially over
        // the opaque theme background (contentHost bgBottom in
        // both white and dark), 300ms emphasized cubic. Dock is
        // outside the tagged page and stays still. No overlap.
        Ui.resetTree(content);
        int slide = slideNextDirection;
        slideNextDirection = 0;
        // A refresh that carries a pager direction (tool tab
        // change) still transitions; plain refresh stays instant.
        int ms = refresh && slide != 0 && motionEnabled()
            ? Logic.SHARED_AXIS_MS
            : Logic.screenMotionMs(refresh, !motionEnabled());
        if (ms > 0) {
            View page = content.getTag() instanceof View
                ? (View) content.getTag() : content;
            if (slide != 0) {
                Ui.sharedAxisIn(this, page, slide, motionEnabled());
            } else {
                Ui.sharedAxisYIn(this, page,
                    back ? Logic.BACK_TRAVEL_DP
                         : Logic.NAV_TRAVEL_DP,
                    motionEnabled());
            }
        }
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

    /** Wide aspect-fit player, reused exactly like obtainPlayer. */
    Ui.PlayerView obtainPlayer(Uri uri, int widthDp, int heightDp) {
        Ui.PlayerView player = obtainPlayer(uri, heightDp);
        player.setPlayerSize(widthDp, heightDp);
        return player;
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
        // v1.14.27: explicit release even when the player was
        // already detached for reuse. The old removeView-only
        // path never stopped a parentless cached player, so
        // its music could keep playing after leaving the tool.
        player.releasePlayer();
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

    /** Every tool picks inside Zyro's own manager, filtered to
     *  the tool type (v1.13.0). The device/system picker is
     *  only the explicit top folder/Device option inside the
     *  manager, never the default route out of the app. */
    void openManagerPicker(String title, int kind, boolean multi,
            java.util.function.Consumer<List<Uri>> done) {
        View page = FileManager.createTyped(this, title, kind,
            multi, done::accept);
        enterSubScreen("Picker:" + kind + ":" + title,
            () -> openManagerPicker(title, kind, multi, done));
        setScreen(page);
    }
    void pickVideo(PickCallback callback) {
        jobError = null;
        openManagerPicker("Select video", FileManager.KIND_VIDEO,
            false, uris -> {
                if (!uris.isEmpty()) callback.onPicked(uris.get(0));
            });
    }
    void pickImage(PickCallback callback) {
        jobError = null;
        openManagerPicker("Select image", FileManager.KIND_IMAGE,
            false, uris -> {
                if (!uris.isEmpty()) callback.onPicked(uris.get(0));
            });
    }
    void pickAudio(PickCallback callback) {
        jobError = null;
        openManagerPicker("Select audio", FileManager.KIND_AUDIO,
            false, uris -> {
                if (!uris.isEmpty()) callback.onPicked(uris.get(0));
            });
    }
    /** Explicit device/system picker fallback, called only
     *  from the manager top Device option or a denied/empty
     *  state. Cancelling returns to the manager untouched. */
    void systemPick(String mime, boolean multi, String title,
            PickCallback one, PickManyCallback many) {
        if (pickerOpen) return;
        pickerOpen = true;
        pickCallback = one;
        pickManyCallback = many;
        jobError = null;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType(mime);
        if ("*/*".equals(mime)) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"video/*", "audio/*", "image/*"});
        }
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if (multi) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(Intent.createChooser(intent, title),
                multi ? REQ_PICK_MANY : REQ_PICK_ONE);
        } catch (Exception e) {
            pickerOpen = false;
            toast("No file picker found on this phone.");
        }
    }

    /** Step 26: export presets to a file the user chooses
     *  (ACTION_CREATE_DOCUMENT). Cancel calls back null. */
    void createPresetDocument(String fileName,
            java.util.function.Consumer<Uri> done) {
        if (pickerOpen) return;
        pickerOpen = true;
        presetDocumentCallback = done;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PRESET_DOCUMENT);
        } catch (Exception e) {
            pickerOpen = false;
            presetDocumentCallback = null;
            toast("No file picker found on this phone.");
        }
    }

    /** Step 26: import presets from a file the user chooses
     *  (ACTION_OPEN_DOCUMENT). Cancel calls back null. */
    void openPresetDocument(
            java.util.function.Consumer<Uri> done) {
        if (pickerOpen) return;
        pickerOpen = true;
        presetDocumentCallback = done;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(
                Intent.createChooser(intent, "Import presets"),
                REQ_PRESET_DOCUMENT);
        } catch (Exception e) {
            pickerOpen = false;
            presetDocumentCallback = null;
            toast("No file picker found on this phone.");
        }
    }

    /** Audio picker with a real probe: duration, bitrate and the
     *  audio codec must all read back, or the file is refused in
     *  plain English instead of failing later in the encoder. */
    void pickAudioInfo(java.util.function.Consumer<Store.VideoInfo> action) {
        pickAudio(uri -> {
            pickerOpen = true;
            thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(this, uri);
                main.post(() -> {
                    pickerOpen = false;
                    if (info == null || info.durationMs <= 0) {
                        toast("Could not read that audio file. "
                            + "Try another file.");
                    } else if (info.audioCodec == null) {
                        toast("That file has no audio track. "
                            + "Choose an audio file.");
                    } else {
                        action.accept(info);
                    }
                });
            });
        });
    }

    /**
     * Step 24: the old blind one-tap image compress /
     * resize / convert flows are retired. Every entry
     * opens the one Image screen seeded with the file,
     * where the plan, wipe and exact sizes show before
     * anything runs on the shared queue.
     */
    void compressImage(Uri uri, Runnable done) {
        java.util.List<Uri> seeded = new ArrayList<>();
        seeded.add(uri);
        ImageScreen.show(this, seeded, Logic.IMAGE_COMPRESS);
    }

    void imageVariant(Uri uri, int longEdge, String format,
                      Runnable done) {
        java.util.List<Uri> seeded = new ArrayList<>();
        seeded.add(uri);
        ImageScreen.show(this, seeded,
            longEdge > 0 ? Logic.IMAGE_RESIZE
                : Logic.IMAGE_CONVERT);
    }

    void pickVideos(PickManyCallback callback) {
        openManagerPicker("Select videos", FileManager.KIND_VIDEO,
            true, uris -> callback.onPicked(uris));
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
            // Prune oldest grants before the 512 ceiling (D-24).
            java.util.List<android.content.UriPermission> grants =
                getContentResolver().getPersistedUriPermissions();
            if (grants.size() > 400) {
                for (int i = 0; i < grants.size() - 400; i++) {
                    try {
                        getContentResolver()
                            .releasePersistableUriPermission(
                                grants.get(i).getUri(),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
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
        if (requestCode == REQ_MEDIA_CONSENT) {
            Object[] done = mediaConsentQueue.poll();
            mediaConsentActive = false;
            try {
                if (done != null && done[1] != null) {
                    ((java.util.function.Consumer<Boolean>)
                        done[1]).accept(
                            resultCode == RESULT_OK);
                }
            } finally {
                pumpMediaConsent();
            }
            return;
        }
        if (requestCode == REQ_PRESET_DOCUMENT) {
            java.util.function.Consumer<Uri> done =
                presetDocumentCallback;
            presetDocumentCallback = null;
            if (done != null) {
                done.accept(resultCode == RESULT_OK
                    && data != null ? data.getData() : null);
            }
            return;
        }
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

    /** Android 14+ limited access: only selected videos. */
    boolean isPartialScanAccess() {
        if (Build.VERSION.SDK_INT < 34) return false;
        boolean limited = checkSelfPermission(
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
            == PackageManager.PERMISSION_GRANTED;
        boolean full = checkSelfPermission(
            Manifest.permission.READ_MEDIA_VIDEO)
            == PackageManager.PERMISSION_GRANTED;
        return limited && !full;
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
        if (!jobRunning && currentJob == null) return;
        cancelRequested = true;
        jobStatus = "Cancelling";
        notifyJobUi();
        engine.cancel();
        // Partial file must not survive a cancel, even if a
        // slow codec writes a last chunk after the job thread
        // deletes it. One delayed sweep, cancel-scoped only.
        final java.io.File partial = currentJobTempFile;
        if (partial != null) {
            main.postDelayed(() -> {
                if (cancelRequested || !jobRunning) {
                    try { partial.delete(); }
                    catch (Exception ignored) {}
                }
            }, 11_000);
        }
    }

    /**
     * Android's mediaProcessing time budget expired. Stop only the
     * active encode; preserve waiting jobs in durable storage so the
     * user can resume the queue after reopening the app.
     */
    void handleMediaProcessingTimeout() {
        // Step 05 Critic: waiting jobs must not deadlock idle.
        // Pause the queue with a clear reason; Resume drains
        // the same waiting jobs, nothing is re-enqueued.
        queuePaused = true;
        queuePauseReason = "Paused by Android background "
            + "processing limit. Tap Resume to continue.";
        JobService.queuePaused = true;
        JobService.pauseResumeHandler = this::toggleQueuePaused;
        serviceTimedOut = true;
        cancelRequested = true;
        jobStatus = "Paused by Android background processing limit";
        persistDurableQueue();
        if (engine != null) engine.cancel();
        notifyJobUi();
    }

    /** Cancel every waiting job too; the running one stops now. */
    void cancelAllJobs() {
        queuePaused = false;
        queuePauseReason = "";
        JobService.queuePaused = false;
        java.util.List<QueuedJob> waiting;
        synchronized (jobQueue) {
            waiting = new ArrayList<>(jobQueue);
            jobQueue.clear();
        }
        persistDurableQueue();
        // Waiting jobs never ran: their setup/tool callbacks must
        // not fire, or the screen the user is on gets yanked back
        // to a stale setup. Activity refresh is the truth here.
        for (QueuedJob q : waiting) {
            // Batch items must settle their state; setup/tool
            // callbacks would yank the current screen away.
            if (("Batch".equals(q.route)
                    || "Batch Audio".equals(q.route))
                    && q.callback != null) {
                JobCallback cb = q.callback;
                main.post(() -> cb.onError(
                    "Cancelled. Nothing was saved."));
            }
            q.callback = null;
        }
        cancelJob();
        notifyJobUi();
        refreshForegroundNotification();
    }

    /** Step 05: Cancel all on the Batch screen cancels only
     *  Batch jobs, never an unrelated queued job. */
    void cancelBatchJobs() {
        cancelBatchJobs("Batch");
    }

    /** Step 22: same scope rule for Batch Audio. */
    void cancelBatchJobs(String label) {
        queuePaused = false;
        queuePauseReason = "";
        JobService.queuePaused = false;
        java.util.List<QueuedJob> waiting = new ArrayList<>();
        synchronized (jobQueue) {
            java.util.Iterator<QueuedJob> it = jobQueue.iterator();
            while (it.hasNext()) {
                QueuedJob q = it.next();
                if (label.equals(q.toolLabel)) {
                    waiting.add(q);
                    it.remove();
                }
            }
        }
        persistDurableQueue();
        for (QueuedJob q : waiting) {
            if (q.callback != null) {
                JobCallback cb = q.callback;
                main.post(() -> cb.onError(
                    "Cancelled. Nothing was saved."));
            }
            q.callback = null;
        }
        if (currentJob != null
                && label.equals(currentJob.toolLabel)) {
            cancelJob();
        }
        notifyJobUi();
        refreshForegroundNotification();
    }

    /** Remove one waiting job from Activity. */
    void removeQueuedJob(QueuedJob q) {
        if (jobQueue.remove(q)) {
            persistDurableQueue();
            // Batch items must settle or Batch wedges on
            // "Cancel all" forever (G-1); setup/tool callbacks
            // would yank the screen, so only Batch fires.
            if (("Batch".equals(q.route)
                    || "Batch Audio".equals(q.route))
                    && q.callback != null) {
                JobCallback cb = q.callback;
                main.post(() -> cb.onError(
                    "Cancelled. Nothing was saved."));
            }
            q.callback = null;
            toast("Removed from the queue.");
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
     * A job that finishes while the user is on another screen
     * must not yank them to Result or rebuild a stale setup.
     * Same screen: navigate as before. Elsewhere: one toast,
     * the file is in Files and the state is in Activity.
     */
    void guardCallback(QueuedJob q) {
        if (q.callback == null) return;
        final String jobRoute = currentRoute;
        q.route = jobRoute;
        // Remember the exact originating screen (Setup/Tool/Batch/
        // AudioTool) so Activity tap returns to live progress.
        if (currentScreenRebuild != null
                && !"Activity".equals(jobRoute)
                && !"Home".equals(jobRoute)
                && !"Compress".equals(jobRoute)
                && !"Files".equals(jobRoute)
                && !"Settings".equals(jobRoute)) {
            q.returnRebuild = currentScreenRebuild;
        }
        final JobCallback inner = q.callback;
        q.callback = new JobCallback() {
            @Override public void onDone(ResultData data) {
                // Batch callbacks update item state; they guard
                // their own rebuild, so always deliver those.
                if ("Batch".equals(jobRoute)
                        || "Batch Audio".equals(jobRoute)
                        || Logic.callbackMayNavigate(jobRoute,
                            currentRoute)) {
                    inner.onDone(data);
                } else {
                    toast("Done. Saved in Files.");
                }
            }
            @Override public void onError(String message) {
                if ("Batch".equals(jobRoute)
                        || "Batch Audio".equals(jobRoute)
                        || Logic.callbackMayNavigate(jobRoute,
                            currentRoute)) {
                    inner.onError(message);
                } else if (message != null
                        && !message.startsWith("Cancelled")) {
                    toast(message);
                }
            }
        };
    }

    /** Step 05: pause/resume the queue between items. */
    void setQueuePaused(boolean paused, String reason) {
        queuePaused = paused;
        queuePauseReason = paused && reason != null ? reason : "";
        JobService.queuePaused = paused;
        JobService.pauseResumeHandler = this::toggleQueuePaused;
        if (paused) {
            toast(queuePauseReason.isEmpty()
                ? "Paused. The current video finishes, "
                    + "the next one waits."
                : queuePauseReason);
            if (!jobRunning && currentJob == null) {
                JobService.stop(this);
                JobService.notifyPaused(this,
                    queuePauseReason.isEmpty()
                        ? "Tap Resume to continue the batch."
                        : queuePauseReason);
            } else {
                refreshForegroundNotification();
            }
        } else {
            // Manual Resume means continue anyway past the
            // low-battery gate once; thermal/storage still
            // protect the phone and the output.
            bypassLowBatteryOnce = true;
            toast("Resumed.");
            drainQueueIfIdle();
            refreshForegroundNotification();
        }
        persistDurableQueue();
        notifyJobUi();
    }

    void toggleQueuePaused() {
        // Resume always wins over a gate the user accepts:
        // gates re-check before the next Batch item starts,
        // except a manual resume clears a battery pause only
        // for this run through the persisted option check in
        // batchGateReason (thermal/storage still protect).
        setQueuePaused(!queuePaused, queuePaused ? ""
            : "Paused. The current video finishes, "
                + "the next one waits.");
    }

    private int batteryPercent() {
        try {
            android.os.BatteryManager bm =
                (android.os.BatteryManager) getSystemService(
                    BATTERY_SERVICE);
            return bm == null ? -1 : bm.getIntProperty(
                android.os.BatteryManager
                    .BATTERY_PROPERTY_CAPACITY);
        } catch (Exception e) { return -1; }
    }

    private boolean batteryCharging() {
        try {
            android.os.BatteryManager bm =
                (android.os.BatteryManager) getSystemService(
                    BATTERY_SERVICE);
            return bm != null && bm.isCharging();
        } catch (Exception e) { return false; }
    }

    /** Step 05 gates before a Batch item starts; null = run.
     *  Step 22: Batch Audio shares the gates, with its own
     *  low-battery option and estimate. */
    String batchGateReason(QueuedJob q) {
        boolean lowBatteryOption = getSharedPreferences(
            "Batch Audio".equals(q.toolLabel)
                ? "zyro_batch_audio" : "zyro_batch",
            MODE_PRIVATE)
            .getBoolean("pauseLowBattery", true);
        long free = -1;
        try {
            free = new android.os.StatFs(
                getCacheDir().getAbsolutePath())
                .getAvailableBytes();
        } catch (Exception ignored) {}
        long next = q.limitBytes != null
            ? q.limitBytes : q.info.sizeBytes;
        if (q.spec != null
                && q.spec.expectedOutputBytes > 0) {
            // Batch Audio estimate (WAV can exceed input).
            next = q.spec.expectedOutputBytes;
        } else if (q.info.sizeBytes > 0) {
            next = Math.min(next, q.info.sizeBytes);
        }
        return BatchEngine.gateReason(
            CompressVideoEngine.thermalStatus(this),
            batteryPercent(), batteryCharging(),
            lowBatteryOption && !bypassLowBatteryOnce,
            free, next);
    }

    /**
     * Queue entry point: a second job waits its turn instead of
     * being rejected. Jobs run one at a time, in order, under the
     * foreground service. Pause is not offered because Media3
     * Transformer cannot pause; cancel is the honest control.
     */
    void enqueueJob(QueuedJob q) {
        // Step 01 thermal gate: a hot phone gets a clear
        // message instead of a slow, throttled encode.
        int thermal = CompressVideoEngine.thermalStatus(this);
        if (!q.audio && !q.image
                && Logic.thermalBlocksEncode(thermal)
                && !"Batch".equals(q.toolLabel)
                && !"Batch Audio".equals(q.toolLabel)) {
            String msg = Logic.thermalWarning(thermal);
            toast(msg);
            if (q.callback != null) q.callback.onError(msg);
            return;
        }
        // Free-space precheck before any encode starts (D-26).
        try {
            long free = new android.os.StatFs(
                getCacheDir().getAbsolutePath()).getAvailableBytes();
            // Step 02 critic: a 5 GB LinkedIn limit must not
            // demand 15 GB free for a 100 MB input. Expected
            // output is bounded by the input (never-bigger).
            long expected = q.limitBytes != null
                ? q.limitBytes : q.info.sizeBytes;
            if (q.info.sizeBytes > 0) {
                expected = Math.min(expected, q.info.sizeBytes);
            }
            // Step 08: a 0.1x speed job can be ~10x longer
            // than the input; its real estimate gates space.
            if (q.spec != null
                    && q.spec.expectedOutputBytes > expected) {
                expected = q.spec.expectedOutputBytes;
            }
            if (!Logic.hasFreeSpace(free, expected)
                    && !"Batch".equals(q.toolLabel)
                    && !"Batch Audio".equals(q.toolLabel)) {
                toast("Not enough free space. Free up about "
                    + Logic.formatBytes(expected > Long.MAX_VALUE / 3
                        ? Long.MAX_VALUE : expected * 3)
                    + " and try again.");
                if (q.callback != null) {
                    q.callback.onError("Not enough free space.");
                }
                return;
            }
        } catch (Exception ignored) {}
        // Same file + tool + output already running or waiting:
        // queueing it again only looks like Cancel never worked
        // when the identical next job starts at 1%.
        java.util.List<QueuedJob> all = new ArrayList<>(jobQueue);
        if (currentJob != null) all.add(currentJob);
        for (QueuedJob other : all) {
            if (Logic.isDuplicateJob(q.info.uri.toString(),
                    q.toolLabel, q.outputName,
                    other.info.uri.toString(), other.toolLabel,
                    other.outputName)) {
                toast("Already in the queue.");
                // Step 22: a restored durable job has no
                // callback; attach this one (or chain) so
                // the batch screen settles when it finishes
                // instead of failing the item as a duplicate.
                if (q.callback != null) {
                    final JobCallback incoming = q.callback;
                    final JobCallback existing = other.callback;
                    if (existing == null) {
                        other.callback = incoming;
                    } else {
                        other.callback = new JobCallback() {
                            @Override public void onDone(
                                    ResultData data) {
                                existing.onDone(data);
                                incoming.onDone(data);
                            }
                            @Override public void onError(
                                    String message) {
                                existing.onError(message);
                                incoming.onError(message);
                            }
                        };
                    }
                }
                return;
            }
        }
        guardCallback(q);
        int decision = Logic.queueDecision(
            queuePaused || jobRunning || sampleRunning
                || currentJob != null,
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
        // Step 05: a Batch item that hits a thermal / battery /
        // storage gate pauses at the front of the queue with a
        // clear message. It is never failed by a gate, and one
        // gated item never loses its place.
        if ("Batch".equals(q.toolLabel)
                || "Batch Audio".equals(q.toolLabel)) {
            String gate = batchGateReason(q);
            if (gate != null) {
                jobQueue.addFirst(q);
                persistDurableQueue();
                setQueuePaused(true, gate);
                return;
            }
        }
        bypassLowBatteryOnce = false;
        currentJob = q;
        persistDurableQueue();
        cancelRequested = false;
        jobEtaMs = -1;
        jobStartedMs = System.currentTimeMillis();
        attemptStartedMs = jobStartedMs;
        etaSamplePercent = 0;
        etaSampleMs = jobStartedMs;
        JobService.cancelCurrentHandler = this::cancelJob;
        JobService.cancelAllHandler = this::cancelAllJobs;
        JobService.timeoutHandler = this::handleMediaProcessingTimeout;
        JobService.pauseResumeHandler = this::toggleQueuePaused;
        JobService.queuePaused = queuePaused;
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
        } else if (q.image) {
            runImageJobNow(q, q.callback);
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
        // Non-fatal tool failure: queue a scrubbed report (tool +
        // error type only, rate-limited inside CrashReporter).
        if (!success && !cancelRequested && settled != null) {
            CrashReporter.reportNonFatal(settled.toolLabel,
                errorMessage);
        }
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
            // v1.11.9 dedupe: same job never twice in FAILED.
            String settledKey = Logic.failedJobKey(
                settled.info.uri.toString(), settled.toolLabel,
                settled.outputName);
            failedJobs.removeIf(q -> Logic.failedJobKey(
                q.info.uri.toString(), q.toolLabel, q.outputName)
                .equals(settledKey));
            failedJobs.add(0, settled);
            while (failedJobs.size() > Logic.MAX_FAILED_JOBS) {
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
            if (queuePaused) {
                // Current item finished; the rest wait paused.
                persistDurableQueue();
                JobService.stop(this);
                if (!jobQueue.isEmpty()) {
                    JobService.notifyPaused(this,
                        queuePauseReason.isEmpty()
                            ? "Tap Resume to continue the batch."
                            : queuePauseReason);
                }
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
            if (queuePaused || jobRunning || sampleRunning
                    || currentJob != null) {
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

    /**
     * A retry/fallback attempt starts: progress AND ETA reset
     * together. Directly zeroing jobProgress left the old ETA
     * (About 18s left at 1% of a fresh 3-hour retry).
     */
    void beginAttempt(String status) {
        jobStatus = status;
        jobProgress = 0;
        jobEtaMs = -1;
        attemptStartedMs = System.currentTimeMillis();
        etaSamplePercent = 0;
        etaSampleMs = attemptStartedMs;
        notifyJobUi();
    }

    /** Total elapsed for the loading bar, across attempts. */
    long jobElapsedMs() {
        return jobStartedMs > 0
            ? Math.max(0, System.currentTimeMillis()
                - jobStartedMs) : 0;
    }

    /** Progress with ETA from the real recent encoding speed. */
    void updateJobProgress(int percent) {
        int pct = Logic.displayProgress(percent, false);
        long now = System.currentTimeMillis();
        if (pct + 5 < jobProgress) {
            // A fallback or size retry restarted the encode.
            attemptStartedMs = now;
            etaSamplePercent = pct;
            etaSampleMs = now;
            jobEtaMs = -1;
        }
        jobProgress = pct;
        long fresh = Logic.etaFromSamples(etaSamplePercent,
            etaSampleMs, pct, now);
        if (fresh < 0) {
            fresh = Logic.etaMs(now - attemptStartedMs, pct);
        }
        if (fresh >= 0) jobEtaMs = Logic.smoothEta(jobEtaMs, fresh);
        if (pct - etaSamplePercent >= 3 || now - etaSampleMs > 4000) {
            etaSamplePercent = pct;
            etaSampleMs = now;
        }
        notifyJobUi();
        // Notification progress is real and current, throttled
        // so the shade never flickers per encode percent.
        long nowMs = System.currentTimeMillis();
        if (currentJob != null
                && (nowMs - lastJobNotifyMs >= 500 || pct >= 99)) {
            lastJobNotifyMs = nowMs;
            refreshForegroundNotification();
        }
    }

    private void refreshForegroundNotification() {
        if (currentJob == null) return;
        JobService.update(this,
            Logic.jobNotificationTitle(currentJob.toolLabel, 0),
            jobTitle + " \u00b7 " + (queuePaused
                ? "Paused after this video \u00b7 "
                    + jobQueue.size() + " waiting"
                : Logic.jobForegroundBody(
                    jobProgress, jobEtaMs, jobQueue.size())),
            jobProgress, jobQueue.size());
    }

    /** Queue fingerprint so Activity rebuilds only on real
     *  change. Step 27: identities and state from the
     *  repository, not just sizes, so a same-size swap, a
     *  changed error or a new finished job all repaint. */
    String activityQueueSig() {
        // Progress excluded: jobCard paints percent in
        // place, a rebuild per percent would fight scroll.
        return ActivityRepository.signature(
            ActivityScreen.snapshot(this), jobRunning, 0);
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
            // apply(), never synchronous commit on main (D-27).
            getSharedPreferences("zyro_queue", MODE_PRIVATE).edit()
                .putString("waiting", waiting.toString())
                .putString("failed", failed.toString())
                .putString("current", current)
                .putBoolean("queuePaused", queuePaused)
                .putString("queuePauseReason", queuePauseReason)
                .apply();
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
        f.put("gifLoop", String.valueOf(q.gifLoop));
        f.put("gifSpeed", String.valueOf(q.gifSpeedTenths));
        f.put("gifDitherMode",
            String.valueOf(q.gifDitherMode));
        f.put("gifCaption",
            q.gifCaption == null ? "" : q.gifCaption);
        f.put("image", String.valueOf(q.image));
        f.put("imageMode", String.valueOf(q.imageMode));
        f.put("imageFormat", String.valueOf(q.imageFormat));
        f.put("imageQuality",
            String.valueOf(q.imageQuality));
        f.put("imageLossless",
            String.valueOf(q.imageLossless));
        f.put("imageTarget",
            String.valueOf(q.imageTargetBytes));
        f.put("imageMaxEdge",
            String.valueOf(q.imageMaxEdge));
        f.put("imageOutW", String.valueOf(q.imageOutW));
        f.put("imageOutH", String.valueOf(q.imageOutH));
        f.put("imageExif",
            String.valueOf(q.imageExifPolicy));
        f.put("imageBg", String.valueOf(q.imageBg));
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
            f.put("s_cropScale", String.valueOf(sp.cropScale));
            f.put("s_lossless", String.valueOf(sp.losslessTrim));
            f.put("s_remux", String.valueOf(sp.remux));
            f.put("s_audioCopy", String.valueOf(sp.audioCopy));
            f.put("s_software", String.valueOf(sp.softwareDecoder));
            f.put("s_hdr", String.valueOf(sp.hdrSdr));
            f.put("s_platform",
                sp.platformName == null ? "" : sp.platformName);
            f.put("s_neverBigger", String.valueOf(sp.neverBigger));
            f.put("s_av1", String.valueOf(sp.av1));
            f.put("s_hdrKeep", String.valueOf(sp.hdrKeep));
            f.put("s_exact", String.valueOf(sp.exactLimit));
            f.put("s_vbr", String.valueOf(sp.vbr));
            f.put("s_speedSegs",
                Logic.encodeSpeedSegments(sp.speedSegments));
            f.put("s_expected",
                String.valueOf(sp.expectedOutputBytes));
            f.put("s_resultNote",
                sp.resultNote == null ? "" : sp.resultNote);
            f.put("s_resizeMode", String.valueOf(sp.resizeMode));
            f.put("s_exactDims",
                String.valueOf(sp.exactDimensions));
            f.put("s_extractFormat",
                String.valueOf(sp.extractFormat));
            f.put("s_extractTrack",
                String.valueOf(sp.extractTrack));
            f.put("s_extractTitle",
                sp.extractTitle == null ? ""
                    : sp.extractTitle);
            f.put("s_extractArtist",
                sp.extractArtist == null ? ""
                    : sp.extractArtist);
            f.put("s_cutMode", String.valueOf(sp.cutMode));
            f.put("s_edgeFade",
                String.valueOf(sp.edgeFadeMs));
            // Step 13 (+ Step 07 same-class fix): merge
            // inputs persist, so a restored merger job
            // merges the same files in the same order
            // instead of falling into the single-file path.
            org.json.JSONArray mergeArr =
                new org.json.JSONArray();
            if (sp.mergeInputs != null) {
                for (Uri u : sp.mergeInputs) {
                    mergeArr.put(u == null ? ""
                        : u.toString());
                }
            }
            f.put("s_mergeInputs", mergeArr.toString());
            f.put("s_mergeCanvas",
                String.valueOf(sp.mergeCanvas));
            f.put("s_mergeFit", String.valueOf(sp.mergeFit));
            f.put("s_audioMerge",
                String.valueOf(sp.audioMerge));
            f.put("s_audioJoinMode",
                String.valueOf(sp.audioJoinMode));
            f.put("s_audioJoinMs",
                String.valueOf(sp.audioJoinMs));
            f.put("s_audioLoudness",
                String.valueOf(sp.audioLoudness));
            f.put("s_audioRate",
                String.valueOf(sp.audioRate));
            f.put("s_audioChannels",
                String.valueOf(sp.audioChannels));
            f.put("s_convertFormat",
                String.valueOf(sp.convertFormat));
            // Null override (keep source tags) must survive
            // persistence distinctly from an empty override.
            f.put("s_convertTitle", sp.convertTitle == null
                ? "\u0000keep" : sp.convertTitle);
            f.put("s_convertArtist", sp.convertArtist == null
                ? "\u0000keep" : sp.convertArtist);
            f.put("s_audioSpeed",
                String.valueOf(sp.audioSpeed));
            f.put("s_pitchSemitones",
                String.valueOf(sp.pitchSemitones));
            f.put("s_audioCompress",
                String.valueOf(sp.audioCompress));
            f.put("s_compressPreset",
                String.valueOf(sp.compressPreset));
            f.put("s_compressTarget",
                String.valueOf(sp.compressTargetBytes));
            f.put("s_aacProfile",
                String.valueOf(sp.aacProfile));
            f.put("s_monoDownmix",
                String.valueOf(sp.monoDownmix));
            f.put("s_audioVolume",
                String.valueOf(sp.audioVolume));
            f.put("s_volumeMode",
                String.valueOf(sp.volumeMode));
            f.put("s_volumeTargetLufs",
                String.valueOf(sp.volumeTargetLufsMilli));
            f.put("s_volumeLimiter",
                String.valueOf(sp.volumeLimiter));
            f.put("s_audioFade",
                String.valueOf(sp.audioFade));
            f.put("s_fadeInMs",
                String.valueOf(sp.fadeInMs));
            f.put("s_fadeOutMs",
                String.valueOf(sp.fadeOutMs));
            f.put("s_fadeCurve",
                String.valueOf(sp.fadeCurve));
            f.put("s_coverTag",
                String.valueOf(sp.coverTag));
            f.put("s_coverFormat",
                String.valueOf(sp.coverFormat));
            f.put("s_coverConvertFormat",
                String.valueOf(sp.coverConvertFormat));
            f.put("s_coverImagePath",
                sp.coverImagePath == null
                    ? "" : sp.coverImagePath);
            f.put("s_coverRemove",
                String.valueOf(sp.coverRemove));
            f.put("s_coverTitle", sp.coverTitle == null
                ? "\u0000keep" : sp.coverTitle);
            f.put("s_coverArtist", sp.coverArtist == null
                ? "\u0000keep" : sp.coverArtist);
            f.put("s_coverAlbum", sp.coverAlbum == null
                ? "\u0000keep" : sp.coverAlbum);
            f.put("s_coverYear", sp.coverYear == null
                ? "\u0000keep" : sp.coverYear);
            f.put("s_coverGenre", sp.coverGenre == null
                ? "\u0000keep" : sp.coverGenre);
            f.put("s_coverTrack", sp.coverTrack == null
                ? "\u0000keep" : sp.coverTrack);
            f.put("s_audioRingtone",
                String.valueOf(sp.audioRingtone));
            f.put("s_ringtoneType",
                String.valueOf(sp.ringtoneType));
            f.put("s_ringtoneName", sp.ringtoneName == null
                ? "" : sp.ringtoneName);
            f.put("s_ringtoneFade",
                String.valueOf(sp.ringtoneFade));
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
            q.gifLoop = Logic.clampGifLoop(
                (int) parseLong(f.get("gifLoop")));
            q.gifSpeedTenths = Logic.clampGifSpeedTenths(
                f.get("gifSpeed") == null ? 10
                    : (int) parseLong(f.get("gifSpeed")));
            q.gifDitherMode = f.get("gifDitherMode") == null
                ? (q.gifDither ? Logic.GIF_DITHER_SMOOTH
                    : Logic.GIF_DITHER_OFF)
                : Logic.clampGifDitherMode(
                    (int) parseLong(f.get("gifDitherMode")));
            q.gifCaption = Logic.cleanGifCaption(
                f.getOrDefault("gifCaption", ""));
            // Step 24: old records have no image fields
            // and restore as non-image jobs, unchanged.
            q.image = Boolean.parseBoolean(f.get("image"));
            q.imageMode = Logic.clampImageMode(
                (int) parseLong(f.get("imageMode")));
            q.imageFormat = Logic.clampImageFormat(
                (int) parseLong(f.get("imageFormat")));
            q.imageQuality = f.get("imageQuality") == null
                ? 82 : Logic.clampImageQuality(
                    (int) parseLong(f.get("imageQuality")));
            q.imageLossless = Boolean.parseBoolean(
                f.get("imageLossless"));
            q.imageTargetBytes =
                parseLong(f.get("imageTarget"));
            q.imageMaxEdge =
                (int) parseLong(f.get("imageMaxEdge"));
            q.imageOutW = (int) parseLong(f.get("imageOutW"));
            q.imageOutH = (int) parseLong(f.get("imageOutH"));
            q.imageExifPolicy = f.get("imageExif") == null
                ? Logic.IMAGE_EXIF_NO_LOCATION
                : Logic.clampImageExifPolicy(
                    (int) parseLong(f.get("imageExif")));
            q.imageBg = Logic.clampImageBg(
                (int) parseLong(f.get("imageBg")));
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
                sp.cropScale = Logic.clampCropScale(Float.parseFloat(
                    f.getOrDefault("s_cropScale", "1")));
            } catch (Exception ignored) {}
            sp.losslessTrim = Boolean.parseBoolean(f.get("s_lossless"));
            sp.remux = Boolean.parseBoolean(f.get("s_remux"));
            sp.audioCopy = Boolean.parseBoolean(f.get("s_audioCopy"));
            sp.softwareDecoder = Boolean.parseBoolean(f.get("s_software"));
            sp.hdrSdr = Boolean.parseBoolean(f.get("s_hdr"));
            sp.platformName = emptyToNull(f.get("s_platform"));
            sp.neverBigger = Boolean.parseBoolean(f.get("s_neverBigger"));
            sp.av1 = Boolean.parseBoolean(f.get("s_av1"));
            sp.hdrKeep = Boolean.parseBoolean(f.get("s_hdrKeep"));
            sp.exactLimit = Boolean.parseBoolean(f.get("s_exact"));
            sp.vbr = Boolean.parseBoolean(f.get("s_vbr"));
            sp.speedSegments =
                Logic.decodeSpeedSegments(f.get("s_speedSegs"));
            sp.expectedOutputBytes =
                parseLong(f.get("s_expected"));
            sp.resultNote = emptyToNull(f.get("s_resultNote"));
            sp.resizeMode = (int) parseLong(f.get("s_resizeMode"));
            sp.exactDimensions =
                Boolean.parseBoolean(f.get("s_exactDims"));
            sp.extractFormat = f.containsKey("s_extractFormat")
                ? (int) parseLong(f.get("s_extractFormat")) : -1;
            sp.extractTrack =
                (int) parseLong(f.get("s_extractTrack"));
            sp.extractTitle = emptyToNull(
                f.get("s_extractTitle"));
            sp.extractArtist = emptyToNull(
                f.get("s_extractArtist"));
            // Step 12: old records have no cut fields and
            // restore as legacy (0), never gaining a fade.
            sp.cutMode = (int) parseLong(f.get("s_cutMode"));
            sp.edgeFadeMs = Logic.clampEdgeFadeMs(
                (int) parseLong(f.get("s_edgeFade")));
            // Step 13: old records have no merge fields
            // and restore as single-file jobs, unchanged.
            try {
                String mergeText = f.get("s_mergeInputs");
                if (mergeText != null
                        && !mergeText.isEmpty()) {
                    org.json.JSONArray mergeArr =
                        new org.json.JSONArray(mergeText);
                    java.util.List<Uri> inputs =
                        new ArrayList<>();
                    for (int i = 0; i < mergeArr.length();
                            i++) {
                        String u = mergeArr.optString(i);
                        if (u != null && !u.isEmpty()) {
                            inputs.add(Uri.parse(u));
                        }
                    }
                    if (inputs.size() >= 2) {
                        sp.mergeInputs = inputs;
                    }
                }
            } catch (Exception ignored) {}
            sp.mergeCanvas =
                (int) parseLong(f.get("s_mergeCanvas"));
            sp.mergeFit = (int) parseLong(f.get("s_mergeFit"));
            sp.audioMerge =
                Boolean.parseBoolean(f.get("s_audioMerge"));
            sp.audioJoinMode =
                (int) parseLong(f.get("s_audioJoinMode"));
            sp.audioJoinMs = Logic.clampAudioJoinMs(
                (int) parseLong(f.get("s_audioJoinMs")));
            sp.audioLoudness = Boolean.parseBoolean(
                f.get("s_audioLoudness"));
            sp.audioRate = (int) parseLong(f.get("s_audioRate"));
            sp.audioChannels =
                (int) parseLong(f.get("s_audioChannels"));
            // Step 14: old records restore as non-convert.
            sp.convertFormat = f.containsKey("s_convertFormat")
                ? (int) parseLong(f.get("s_convertFormat"))
                : -1;
            String ct = f.get("s_convertTitle");
            sp.convertTitle = ct == null
                    || "\u0000keep".equals(ct) ? null : ct;
            String ca = f.get("s_convertArtist");
            sp.convertArtist = ca == null
                    || "\u0000keep".equals(ca) ? null : ca;
            // Step 15: old records restore as non-speed,
            // pitch natural, never gaining a pitch shift.
            sp.audioSpeed =
                Boolean.parseBoolean(f.get("s_audioSpeed"));
            sp.pitchSemitones = Logic.clampPitchSemitones(
                (int) parseLong(f.get("s_pitchSemitones")));
            // Step 16: old records restore as
            // non-compress, never gaining a preset/target.
            sp.audioCompress =
                Boolean.parseBoolean(f.get("s_audioCompress"));
            sp.compressPreset =
                (int) parseLong(f.get("s_compressPreset"));
            sp.compressTargetBytes =
                parseLong(f.get("s_compressTarget"));
            sp.aacProfile =
                (int) parseLong(f.get("s_aacProfile"));
            sp.monoDownmix =
                Boolean.parseBoolean(f.get("s_monoDownmix"));
            // Step 17: old records restore as non-volume;
            // a restored Volume job re-measures on run.
            sp.audioVolume =
                Boolean.parseBoolean(f.get("s_audioVolume"));
            sp.volumeMode =
                (int) parseLong(f.get("s_volumeMode"));
            sp.volumeTargetLufsMilli = f.containsKey(
                    "s_volumeTargetLufs")
                ? (int) parseLong(f.get("s_volumeTargetLufs"))
                : -14000;
            sp.volumeLimiter = !f.containsKey(
                    "s_volumeLimiter")
                || Boolean.parseBoolean(
                    f.get("s_volumeLimiter"));
            // Step 18: old records restore as non-fade.
            sp.audioFade =
                Boolean.parseBoolean(f.get("s_audioFade"));
            sp.fadeInMs = Logic.clampFadeMs(
                (int) parseLong(f.get("s_fadeInMs")));
            sp.fadeOutMs = Logic.clampFadeMs(
                (int) parseLong(f.get("s_fadeOutMs")));
            sp.fadeCurve = Logic.clampFadeCurve(
                (int) parseLong(f.get("s_fadeCurve")));
            // Step 19: old records restore as non-cover.
            sp.coverTag =
                Boolean.parseBoolean(f.get("s_coverTag"));
            sp.coverFormat =
                (int) parseLong(f.get("s_coverFormat"));
            sp.coverConvertFormat =
                f.containsKey("s_coverConvertFormat")
                    ? (int) parseLong(
                        f.get("s_coverConvertFormat"))
                    : -1;
            sp.coverImagePath =
                emptyToNull(f.get("s_coverImagePath"));
            sp.coverRemove = Boolean.parseBoolean(
                f.get("s_coverRemove"));
            String cvt = f.get("s_coverTitle");
            sp.coverTitle = cvt == null
                    || "\u0000keep".equals(cvt) ? null : cvt;
            String cva = f.get("s_coverArtist");
            sp.coverArtist = cva == null
                    || "\u0000keep".equals(cva) ? null : cva;
            String cval = f.get("s_coverAlbum");
            sp.coverAlbum = cval == null
                    || "\u0000keep".equals(cval)
                    ? null : cval;
            String cvy = f.get("s_coverYear");
            sp.coverYear = cvy == null
                    || "\u0000keep".equals(cvy) ? null : cvy;
            String cvg = f.get("s_coverGenre");
            sp.coverGenre = cvg == null
                    || "\u0000keep".equals(cvg) ? null : cvg;
            String cvtr = f.get("s_coverTrack");
            sp.coverTrack = cvtr == null
                    || "\u0000keep".equals(cvtr)
                    ? null : cvtr;
            // Step 20: old records restore as
            // non-ringtone, never setting a tone.
            sp.audioRingtone =
                Boolean.parseBoolean(f.get("s_audioRingtone"));
            sp.ringtoneType = Logic.clampToneType(
                (int) parseLong(f.get("s_ringtoneType")));
            sp.ringtoneName =
                emptyToNull(f.get("s_ringtoneName"));
            sp.ringtoneFade = !f.containsKey("s_ringtoneFade")
                || Boolean.parseBoolean(
                    f.get("s_ringtoneFade"));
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
                if (q != null && failedJobs.size()
                        < Logic.MAX_FAILED_JOBS) {
                    String key = Logic.failedJobKey(
                        q.info.uri.toString(), q.toolLabel,
                        q.outputName);
                    boolean dup = false;
                    for (QueuedJob existing : failedJobs) {
                        if (Logic.failedJobKey(
                                existing.info.uri.toString(),
                                existing.toolLabel,
                                existing.outputName).equals(key)) {
                            dup = true; break;
                        }
                    }
                    if (!dup) failedJobs.add(q);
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
            // Step 27: restored waiting jobs stay Waiting,
            // paused, never dumped into Failed and never
            // silently dropped at a small cap. Resume in
            // Activity runs them in order; nothing auto-runs
            // on open and no output is duplicated.
            queuePaused = sp.getBoolean("queuePaused", false);
            queuePauseReason = sp.getString(
                "queuePauseReason", "");
            if (queuePauseReason == null) queuePauseReason = "";
            if (!jobQueue.isEmpty()) {
                if (!queuePaused) {
                    queuePaused = true;
                    queuePauseReason = "Restored after restart. "
                        + "Tap Resume to run waiting jobs.";
                }
                JobService.queuePaused = true;
                JobService.pauseResumeHandler =
                    this::toggleQueuePaused;
                toast(jobQueue.size()
                    + " queued job(s) restored. "
                    + "Open Activity and tap Resume to run.");
            }
            persistDurableQueue();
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
        CrashReporter.noteTool(toolLabel);
        CrashReporter.noteAction("start job");
        enqueueJob(q);
    }

    private void runJobNow(Engine.JobSpec spec, Store.VideoInfo info,
                           String toolLabel, String outputName,
                           Long limitBytes, boolean audio,
                           JobCallback callback) {
        jobRunning = true;
        cancelRequested = false;
        engine.beginJob();
        jobError = null;
        jobTitle = info.name;
        jobStatus = Logic.jobStatusFor(toolLabel);
        jobProgress = 0;
        notifyJobUi();
        notifyJob(toolLabel, 0, info.sizeBytes, 0, 0);
        executor.execute(() -> {
            String ext = spec.coverTag
                ? Logic.coverExtension(spec.coverFormat,
                    spec.coverConvertFormat)
                : spec.convertFormat >= 0
                ? Logic.extractExtension(spec.convertFormat)
                : spec.extractFormat >= 0
                ? Logic.extractExtension(spec.extractFormat)
                : audio ? "m4a" : "mp4";
            File tmp = new File(getCacheDir(),
                "job_" + System.currentTimeMillis() + "." + ext);
            currentJobTempFile = tmp;
            spec.sourceFps = info.fps;
            // Audio copy fast path: AAC source, no audio edit,
            // and no tight limit forcing audio squeeze.
            spec.audioPassthrough = !audio && !spec.mute
                && spec.volumePercent == 100 && spec.speed == 1f
                && spec.pitchSemitones == 0 && !spec.audioSpeed
                && !spec.audioCompress && !spec.audioVolume
                && !spec.audioFade
                && !spec.coverTag
                && !spec.audioRingtone
                && spec.speedSegments == null
                && Logic.audioCopyPossible(info.audioCodec)
                // v1.12.3 checker: with a size limit the planned
                // audio rate must be honoured. Source AAC rate is
                // unknown, so passthrough could blow the target
                // and defeat every correction retry.
                && limitBytes == null;
            try {
                // Cancel pressed while this task waited on
                // the executor is honoured, never wiped.
                if (cancelRequested) {
                    throw new Exception("Cancelled.");
                }
                // Automatic encoder fallback: if this phone rejects
                // the chosen settings, retry with safer ones instead
                // of failing the whole job. The user sees each step.
                Engine.JobSpec current = spec;
                String fallbackNote = "";
                Exception lastFailure = null;
                boolean encoded = false;
                if (spec.audioMerge
                        && spec.mergeInputs != null
                        && spec.mergeInputs.size() >= 2
                        && !encoded) {
                    // Step 13: Audio Merger runs on its own
                    // AudioMergeEngine inside the same queue:
                    // progress, notification, SaveVerify,
                    // result and history are shared; 100%
                    // only after the saved file is measured.
                    jobStatus = "Merging audio";
                    notifyJobUi();
                    AudioMergeEngine audioMergeEngine =
                        new AudioMergeEngine(this);
                    AudioMergeEngine.Output mergedAudio =
                        audioMergeEngine.run(
                            new AudioMergeEngine.Request(
                                spec.mergeInputs,
                                spec.audioJoinMode,
                                spec.audioJoinMs,
                                spec.audioLoudness,
                                spec.audioBitrate / 1000,
                                spec.audioRate,
                                spec.audioChannels, tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = mergedAudio.note + " ";
                    }
                }
                if (!spec.audioMerge
                        && spec.mergeInputs != null
                        && spec.mergeInputs.size() >= 2) {
                    // Step 07: Video Merger runs on its own
                    // engine inside the same queue, so progress,
                    // notification, SaveVerify, result and
                    // history are the shared ones. 100% only
                    // after the saved file is measured below.
                    jobStatus = "Merging videos";
                    notifyJobUi();
                    VideoMergeEngine mergeEngine =
                        new VideoMergeEngine(this);
                    VideoMergeEngine.Output merged = mergeEngine.run(
                        new VideoMergeEngine.Request(
                            spec.mergeInputs, tmp,
                            spec.mergeCanvas, spec.mergeFit),
                        new ToolEngine.Progress() {
                            @Override public void onProgress(
                                    int percent, String stage) {
                                if (stage != null
                                        && !stage.isEmpty()) {
                                    jobStatus = stage;
                                }
                                updateJobProgress(percent);
                            }
                            @Override public boolean isCancelled() {
                                return cancelRequested;
                            }
                        });
                    if (tmp.length() > 0) {
                        encoded = true;
                        spec.mergeResultNote = merged.note;
                        fallbackNote = merged.note + " ";
                    }
                }
                if (spec.cutMode > 0 && !encoded) {
                    // Step 12: Audio Cutter runs on its own
                    // AudioCutEngine inside the same queue:
                    // Fast copy shows its real frame start,
                    // Exact is PCM trim + optional edge fade.
                    // Progress, notification, SaveVerify,
                    // result and history are shared; 100%
                    // only after the saved file is measured.
                    jobStatus = spec.cutMode
                            == AudioCutEngine.MODE_FAST
                        ? "Copying audio" : "Cutting audio";
                    notifyJobUi();
                    AudioCutEngine cutEngine =
                        new AudioCutEngine(this);
                    AudioCutEngine.Output cut = cutEngine.run(
                        new AudioCutEngine.Request(info,
                            spec.trimStartMs, spec.trimEndMs,
                            spec.cutMode,
                            spec.audioBitrate / 1000,
                            spec.edgeFadeMs, tmp),
                        new ToolEngine.Progress() {
                            @Override public void onProgress(
                                    int percent,
                                    String stage) {
                                if (stage != null
                                        && !stage.isEmpty()) {
                                    jobStatus = stage;
                                }
                                updateJobProgress(
                                    Math.min(99, percent));
                            }
                            @Override
                            public boolean isCancelled() {
                                return cancelRequested;
                            }
                        });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = cut.note + " ";
                    }
                }
                if (spec.audioSpeed && !encoded) {
                    // Step 15: Audio Speed runs on its own
                    // AudioSpeedEngine inside the same queue:
                    // streaming Sonic speed + pitch, tags/
                    // cover carried, measured duration
                    // verify. Progress, notification,
                    // SaveVerify, result and history are
                    // shared; 100% only after measured save.
                    jobStatus = "Changing speed";
                    notifyJobUi();
                    AudioSpeedEngine speedEngine =
                        new AudioSpeedEngine(this, engine);
                    AudioSpeedEngine.Output sped =
                        speedEngine.run(
                            new AudioSpeedEngine.Request(
                                info, spec.speed,
                                spec.pitchSemitones,
                                spec.audioBitrate / 1000, tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = sped.note + " ";
                    }
                }
                if (spec.audioCompress && !encoded) {
                    // Step 16: Compress Audio runs on its
                    // own AudioCompressEngine inside the
                    // same queue (batch = many jobs, each
                    // verified, never bigger, never above
                    // target). Progress, notification,
                    // SaveVerify, result and history are
                    // shared; 100% only after measured
                    // save below.
                    jobStatus = "Compressing audio";
                    notifyJobUi();
                    AudioCompressEngine compressEngine =
                        new AudioCompressEngine(this, engine);
                    AudioCompressEngine.Output compressed =
                        compressEngine.run(
                            new AudioCompressEngine.Request(
                                info, spec.compressPreset,
                                spec.audioBitrate / 1000,
                                spec.monoDownmix,
                                spec.compressTargetBytes,
                                tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = compressed.note + " ";
                    }
                }
                if (spec.audioVolume && !encoded) {
                    // Step 17: Volume runs on its own
                    // LoudnessEngine inside the same queue
                    // (BS.1770 measure, gain or Normalize,
                    // lookahead limiter, saved file
                    // re-measured). Progress, notification,
                    // SaveVerify, result and history are
                    // shared; 100% only after measured
                    // save below.
                    jobStatus = "Changing volume";
                    notifyJobUi();
                    LoudnessEngine volumeEngine =
                        new LoudnessEngine(this);
                    LoudnessEngine.Output adjusted =
                        volumeEngine.run(
                            new LoudnessEngine.Request(
                                info, spec.volumeMode,
                                spec.volumePercent,
                                spec.volumeTargetLufsMilli
                                    / 1000.0,
                                spec.volumeLimiter,
                                spec.audioBitrate / 1000,
                                tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = adjusted.note + " ";
                    }
                }
                if (spec.audioFade && !encoded) {
                    // Step 18: Fade runs on its own
                    // FadeEngine inside the same queue
                    // (curves, streaming holdback, seed
                    // trim). Progress, notification,
                    // SaveVerify, result and history are
                    // shared; 100% only after measured
                    // save below.
                    jobStatus = "Applying fade";
                    notifyJobUi();
                    FadeEngine fadeEngine =
                        new FadeEngine(this);
                    FadeEngine.Output faded =
                        fadeEngine.run(
                            new FadeEngine.Request(
                                info, spec.fadeInMs,
                                spec.fadeOutMs,
                                spec.fadeCurve,
                                spec.trimStartMs,
                                spec.audioBitrate / 1000,
                                tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = faded.note + " ";
                    }
                }
                if (spec.coverTag && !encoded) {
                    // Step 19: Cover runs on its own
                    // CoverTagEngine inside the same queue
                    // (direct tag edit, no re-encode; or
                    // convert first in the same job).
                    // Progress, notification, SaveVerify,
                    // result and history are shared; 100%
                    // only after measured save below.
                    jobStatus = "Saving cover";
                    notifyJobUi();
                    CoverTagEngine coverEngine =
                        new CoverTagEngine(this);
                    CoverTagEngine.Output covered =
                        coverEngine.run(
                            new CoverTagEngine.Request(
                                info, spec.coverFormat,
                                spec.coverConvertFormat,
                                spec.coverImagePath,
                                spec.coverRemove,
                                spec.coverTitle,
                                spec.coverArtist,
                                spec.coverAlbum,
                                spec.coverYear,
                                spec.coverGenre,
                                spec.coverTrack,
                                spec.audioBitrate / 1000,
                                tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = covered.note + " ";
                    }
                }
                if (spec.audioRingtone && !encoded) {
                    // Step 20: Ringtone runs on its own
                    // RingtoneEngine inside the same
                    // queue (trim + optional fade).
                    // Progress, notification, SaveVerify,
                    // result and history are shared; the
                    // tone is set only after the verified
                    // save below, read-back claimed only.
                    jobStatus = "Making ringtone";
                    notifyJobUi();
                    RingtoneEngine toneEngine =
                        new RingtoneEngine(this);
                    RingtoneEngine.Output toned =
                        toneEngine.run(
                            new RingtoneEngine.Request(
                                info, spec.trimStartMs,
                                spec.trimEndMs,
                                spec.ringtoneFade,
                                spec.ringtoneType,
                                spec.ringtoneName,
                                spec.audioBitrate / 1000,
                                tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = toned.note + " ";
                    }
                }
                if (spec.convertFormat >= 0 && !encoded) {
                    // Step 14: To M4A runs on its own
                    // AudioConvertEngine inside the same
                    // queue (batch = many jobs, each with
                    // its own verified output and history).
                    jobStatus = "Converting audio";
                    notifyJobUi();
                    AudioConvertEngine convertEngine =
                        new AudioConvertEngine(this);
                    AudioConvertEngine.Output converted =
                        convertEngine.run(
                            new AudioConvertEngine.Request(
                                info, spec.convertFormat,
                                spec.audioBitrate / 1000,
                                spec.audioCopy,
                                spec.convertTitle,
                                spec.convertArtist, tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = converted.note + " ";
                    }
                }
                if (spec.extractFormat >= 0 && !encoded) {
                    // Step 11: Video Converter runs on its own
                    // AudioExtractEngine inside the same queue:
                    // progress, notification, SaveVerify,
                    // result and history are shared. 100% only
                    // after the saved file is measured below.
                    jobStatus = "Extracting audio";
                    notifyJobUi();
                    AudioExtractEngine extractEngine =
                        new AudioExtractEngine(this);
                    AudioExtractEngine.Output extracted =
                        extractEngine.run(
                            new AudioExtractEngine.Request(
                                info, spec.extractTrack,
                                spec.extractFormat,
                                spec.audioBitrate / 1000,
                                spec.audioCopy,
                                spec.trimStartMs,
                                spec.trimEndMs,
                                spec.extractTitle,
                                spec.extractArtist, tmp),
                            new ToolEngine.Progress() {
                                @Override public void onProgress(
                                        int percent,
                                        String stage) {
                                    if (stage != null
                                            && !stage.isEmpty()) {
                                        jobStatus = stage;
                                    }
                                    updateJobProgress(
                                        Math.min(99, percent));
                                }
                                @Override
                                public boolean isCancelled() {
                                    return cancelRequested;
                                }
                            });
                    if (tmp.length() > 0) {
                        encoded = true;
                        fallbackNote = extracted.note + " ";
                    }
                }
                if ((spec.remux || spec.audioCopy)
                        && spec.extractFormat < 0
                        && spec.convertFormat < 0 && !encoded) {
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
                                : Logic.REMUX_DONE_NOTE + " ")
                                + (engine.lastStreamCopyNote == null
                                    || engine.lastStreamCopyNote
                                        .isEmpty() ? ""
                                    : engine.lastStreamCopyNote
                                        + " ");
                        }
                    } catch (Exception copyFailed) {
                        if (cancelRequested) throw copyFailed;
                        fallbackNote = (spec.audioCopy
                            ? "Audio copy was not possible, so it "
                                + "was re-encoded instead. "
                            : Logic.REMUX_FALLBACK_NOTE + " ");
                        beginAttempt("Compressing");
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
                                + (engine.lastStreamCopyRealStartMs >= 0
                                    ? " Real start "
                                        + Logic.formatDuration(
                                            engine
                                                .lastStreamCopyRealStartMs)
                                        + "."
                                    : "")
                                + " "
                                + (engine.lastStreamCopyNote == null
                                    || engine.lastStreamCopyNote
                                        .isEmpty() ? ""
                                    : engine.lastStreamCopyNote
                                        + " ");
                        }
                    } catch (Exception losslessFailed) {
                        if (cancelRequested) throw losslessFailed;
                        fallbackNote = Logic.LOSSLESS_FALLBACK_NOTE
                            + " ";
                        beginAttempt("Compressing");
                    }
                }
                // v1.11.8 calibration: for a size-limited video
                // job, encode a short slice with the exact plan
                // first, measure this encoder's real rate, and
                // correct the bitrate before the full encode.
                if (limitBytes != null && !audio && !encoded
                        && !spec.removeVideo
                        && Logic.needsCalibration(limitBytes,
                            info.durationMs, spec.videoBitrate,
                            spec.mute ? 0 : spec.audioBitrate)) {
                    try {
                        jobStatus = "Preparing";
                        jobProgress = 0;
                        notifyJobUi();
                        long[] win = Logic.sampleWindow(
                            info.durationMs);
                        Engine.JobSpec cal = spec.copy();
                        cal.trimStartMs = win[0];
                        cal.trimEndMs = win[1];
                        cal.neverBigger = false;
                        File calTmp = new File(getCacheDir(),
                            "cal_" + System.currentTimeMillis()
                                + ".mp4");
                        try {
                            engine.run(cal, calTmp, pct -> {});
                            if (calTmp.length() > 0) {
                                spec.videoBitrate =
                                    Logic.calibratedVideoBitrate(
                                        spec.videoBitrate,
                                        spec.mute ? 0
                                            : spec.audioBitrate,
                                        calTmp.length(), win[2],
                                        info.durationMs,
                                        limitBytes);
                            }
                        } finally {
                            calTmp.delete();
                        }
                        beginAttempt("Compressing");
                    } catch (Exception calFailed) {
                        if (cancelRequested) throw calFailed;
                        // Calibration is an optimisation; the
                        // measured correction loop still guards.
                        beginAttempt("Compressing");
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
                        // Audio retries never raise the chosen
                        // bitrate: a 64k Compress Audio plan must
                        // not silently become 128k on retry.
                        attempt.audioBitrate = Math.min(
                            spec.audioBitrate, step.audioBitrate);
                        if (attempt.removeVideo) {
                            // Volume is the chosen result of the
                            // Volume tool, never reset by a retry.
                            attempt.volumePercent =
                                spec.volumePercent;
                        }
                        attempt.mute = spec.mute || step.mute;
                        attempt.softwareDecoder = step.softwareDecoder;
                        attempt.hdrSdr = step.hdrSdr;
                        // Safer retry drops AV1 / HDR-keep first:
                        // H.264/H.265 SDR is the proven path.
                        attempt.av1 = false;
                        // Step 06: safer retries drop trim
                        // optimization, plain full export.
                        attempt.trimOptimization = false;
                        if (step.hdrSdr) attempt.hdrKeep = false;
                        if (step.clearEffects
                                && !spec.exactDimensions) {
                            attempt.cropToFit = false;
                            attempt.aspect = 0;
                            if (!attempt.removeVideo) {
                                attempt.volumePercent = 100;
                            }
                            // Clearing crop must also clear the
                            // cropped target size, else the retry
                            // still encodes the rejected frame.
                            attempt.targetWidth = 0;
                            attempt.targetHeight = 0;
                        }
                        if (spec.exactDimensions) {
                            // Step 10: stated exact pixels are
                            // the promise. Safer retries change
                            // codec/decoder/audio/HDR only.
                            attempt.cropToFit = spec.cropToFit;
                            attempt.resizeMode = spec.resizeMode;
                            attempt.exactDimensions = true;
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
                            int[] size = spec.exactDimensions
                                ? new int[]{spec.targetWidth,
                                    spec.targetHeight}
                                : Logic.fallbackTargetSize(
                                    spec.targetWidth,
                                    spec.targetHeight, i);
                            attempt.targetWidth = size[0];
                            attempt.targetHeight = size[1];
                            // Attempt 0 is the shown plan: never
                            // raised above it. Density raising is
                            // only a refusal rescue, and never
                            // when a size limit was promised.
                            attempt.videoBitrate =
                                Logic.attemptBitrate(
                                    spec.videoBitrate, size[0],
                                    size[1], info.fps,
                                    limitBytes != null ? 0 : i);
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
                        beginAttempt(
                            "That setting was refused, retrying: "
                                + step.label);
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
                                    + (spec.av1 && !attempt.av1
                                        ? "AV1 was refused by "
                                            + "this phone encoder, "
                                            + "so it finished as "
                                            + (attempt.h265
                                                ? "H.265. "
                                                : "H.264. ")
                                        : "")
                                    + Logic.fallbackChangeNoteFull(
                                        // Audio has no video codec;
                                        // never claim an H.265 change.
                                        attempt.removeVideo
                                            ? attempt.h265 : spec.h265,
                                        attempt.h265,
                                        chosenW, chosenH,
                                        actualW, actualH,
                                        spec.mute, attempt.mute,
                                        spec.frameRate,
                                        attempt.frameRate,
                                        spec.audioBitrate / 1000,
                                        attempt.audioBitrate / 1000,
                                        spec.volumePercent,
                                        attempt.volumePercent,
                                        step.clearEffects
                                            && !attempt.removeVideo)
                                    // Audio/effects already stated
                                    // by fallbackChangeNoteFull;
                                    // engine note adds decoder/HDR
                                    // only, never a duplicate (F-8).
                                    + Logic.fallbackEngineNote(
                                        attempt.softwareDecoder,
                                        attempt.hdrSdr,
                                        false,
                                        i == steps.size() - 1
                                            && !attempt.softwareDecoder,
                                        attempt.audioBitrate,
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
                    throw new Exception("Could not finish this "
                        + (audio ? "audio" : "video") + " after "
                        + steps.size()
                        + " tries, down to the safest settings. "
                        + reason);
                }
                long actual = tmp.length();
                boolean retried = false;
                int corrections = 0;
                // Up to five measured target corrections,
                // keeping the smallest measured file. Each
                // correction is computed from the previous
                // measured attempt, steps resolution down (aspect
                // preserved), and lowers audio when audio alone
                // threatens the limit. One shot is not a promise.
                Engine.JobSpec correctionBase = current;
                long correctionActual = actual;
                int upwardCorrections = 0;
                while (limitBytes != null && !cancelRequested
                        && !spec.audioCompress
                        && !spec.audioVolume
                        && !spec.audioFade
                        && !spec.coverTag
                        && !spec.audioRingtone) {
                    // Step 03 exact: bounded loop keeps the best
                    // measured result under the target. Over
                    // corrects down; far under corrects up for
                    // quality (never pad). Platform keeps its
                    // down-only PASS/OVER loop.
                    int direction = spec.exactLimit
                        ? Logic.exactCorrectionDirection(
                            correctionActual, limitBytes,
                            corrections, upwardCorrections)
                        : Logic.shouldCorrectPlatform(actual,
                            limitBytes, corrections) ? -1 : 0;
                    if (direction == 0) break;
                    corrections++;
                    if (direction > 0) upwardCorrections++;
                    beginAttempt(direction > 0
                        ? "Under target, retrying for better quality"
                        : "Over limit, retrying at corrected quality");
                    Engine.JobSpec retry = correctionBase.copy();
                    int retryAudio = retry.mute ? 0
                        : retry.audioBitrate;
                    long limitRate = info.durationMs > 0
                        ? limitBytes * 8000L / info.durationMs : 0;
                    if (direction < 0 && retryAudio > 0 && limitRate > 0
                            && retryAudio > limitRate * 60L / 100L) {
                        retryAudio = retryAudio > 96_000 ? 96_000
                            : retryAudio > 64_000 ? 64_000
                            : retryAudio > 32_000 ? 32_000
                            : retryAudio > 16_000 ? 16_000
                            : retryAudio > 8_000 ? 8_000 : 0;
                        retry.audioBitrate =
                            Math.max(8_000, retryAudio);
                        retry.mute = retryAudio == 0;
                    }
                    retry.videoBitrate = Logic.retryVideoBitrate(
                        correctionBase.videoBitrate, retryAudio,
                        correctionActual, limitBytes);
                    int retrySide = Logic.shortSide(
                        correctionBase.targetWidth > 0
                            ? correctionBase.targetWidth : info.width,
                        correctionBase.targetHeight > 0
                            ? correctionBase.targetHeight : info.height);
                    int lowerCap = direction < 0
                        ? Logic.nextLowerCap(retrySide) : 0;
                    if (lowerCap > 0) {
                        int[] retrySize = Logic.aspectSize(
                            info.width, info.height, lowerCap,
                            retry.aspect);
                        retry.capShortSide = lowerCap;
                        retry.targetWidth = retrySize[0];
                        retry.targetHeight = retrySize[1];
                    }
                    int retryFps = retry.frameRate > 0
                        ? retry.frameRate
                        : (info.fps > 0 ? info.fps : 30);
                    if (direction < 0) {
                        if (retryFps > 24) retryFps = 24;
                        else if (retryFps > 15) retryFps = 15;
                        else if (retryFps > 12) retryFps = 12;
                        else if (retryFps > 8) retryFps = 8;
                    }
                    retry.frameRate = retryFps;
                    if (retry.targetWidth > 0
                            && retry.targetHeight > 0) {
                        retry.videoBitrate = Logic.clampVideoBitrate(
                            retry.videoBitrate, retry.targetWidth,
                            retry.targetHeight, retryFps);
                    }
                    File retryTmp = new File(getCacheDir(),
                        "job_retry_" + System.currentTimeMillis()
                            + "_" + corrections + "." + ext);
                    currentJobTempFile = retryTmp;
                    try {
                        engine.run(retry, retryTmp, pct -> {
                            updateJobProgress(pct);
                        });
                        if (retryTmp.length() <= 0) break;
                        correctionBase = retry;
                        correctionActual = retryTmp.length();
                        retried = true;
                        boolean keepCandidate = spec.exactLimit
                            ? Logic.isBetterExactCandidate(
                                retryTmp.length(), actual,
                                limitBytes)
                            : retryTmp.length() < actual;
                        if (keepCandidate) {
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
                            current = retry;
                        }
                    } catch (Exception ignored) {
                        // The best finished file is kept. A failed
                        // correction must never lose a good result.
                        if (cancelRequested) throw ignored;
                        break;
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        retryTmp.delete();
                    }
                }
                // Never-bigger for every compress mode, not only
                // Quick: measured output that did not shrink is
                // retried at corrected lower bitrate (twice),
                // keeping the smallest measured file.
                // Audio output alone is not a compress promise:
                // Trim, Convert, Speed and Volume honour the
                // chosen bitrate exactly. Only Compress Audio
                // (and video compress modes) retry smaller.
                boolean compressMode = toolLabel.contains("Compress")
                    || toolLabel.contains("Pass")
                    || toolLabel.contains("Custom")
                    || toolLabel.equals("Batch")
                    || toolLabel.equals("Platform");
                int smallerTries = 0;
                smallerRetriesUsed = 0;
                while (compressMode && !cancelRequested
                        && !spec.audioCompress
                        && !spec.audioVolume
                        && !spec.audioFade
                        && !spec.coverTag
                        && !spec.audioRingtone
                        && smallerTries < 2
                        && Logic.shouldRetrySmaller(actual,
                            info.sizeBytes)) {
                    smallerTries++;
                    smallerRetriesUsed = smallerTries;
                    beginAttempt("Output was not smaller, retrying lower");
                    Engine.JobSpec retry = current.copy();
                    retry.audioPassthrough = false;
                    if (audio || retry.removeVideo) {
                        retry.audioBitrate =
                            Logic.smallerRetryAudioBitrate(
                                current.audioBitrate, actual,
                                info.sizeBytes);
                    } else {
                        retry.videoBitrate =
                            Logic.smallerRetryVideoBitrate(
                                current.videoBitrate,
                                current.mute ? 0 : current.audioBitrate,
                                actual, info.sizeBytes);
                        retry.audioBitrate =
                            Logic.smallerRetryAudioBitrate(
                                current.audioBitrate, actual,
                                info.sizeBytes);
                        int side = Logic.shortSide(
                            current.targetWidth > 0
                                ? current.targetWidth : info.width,
                            current.targetHeight > 0
                                ? current.targetHeight : info.height);
                        int lower = Logic.nextLowerCap(side);
                        if (lower > 0) {
                            int[] rs = Logic.encodeSize(info.width,
                                info.height, lower);
                            retry.capShortSide = lower;
                            retry.targetWidth = rs[0];
                            retry.targetHeight = rs[1];
                        }
                    }
                    File retryTmp = new File(getCacheDir(),
                        "job_smaller_" + System.currentTimeMillis()
                            + "." + ext);
                    currentJobTempFile = retryTmp;
                    try {
                        engine.run(retry, retryTmp,
                            pct -> updateJobProgress(pct));
                        if (retryTmp.length() > 0
                                && retryTmp.length() < actual) {
                            try (java.io.InputStream in =
                                     new java.io.FileInputStream(retryTmp);
                                 java.io.OutputStream out =
                                     new java.io.FileOutputStream(tmp)) {
                                byte[] buf = new byte[64 * 1024];
                                int n;
                                while ((n = in.read(buf)) > 0) {
                                    out.write(buf, 0, n);
                                }
                            }
                            actual = tmp.length();
                            current = retry;
                            retried = true;
                        } else {
                            break;
                        }
                    } catch (Exception ignored) {
                        if (cancelRequested) throw ignored;
                        break;
                    } finally {
                        retryTmp.delete();
                    }
                }
                if (actual <= 0) throw new Exception("Output file was empty.");
                // Step 01 exact-size promise: measured output
                // above the limit is never saved. Calibration +
                // measured corrections already ran; still over
                // means honest fail, tmp deleted in finally.
                if (spec.exactLimit && limitBytes != null
                        && !Logic.exactLimitKept(actual, limitBytes)) {
                    throw new Exception(Logic.exactFailMessage(
                        actual, limitBytes));
                }
                boolean originalReturned = false;
                // A copy of the original may only replace the
                // encode when no edit was requested. Cropped,
                // muted, resized, speed or volume output is kept
                // even when bigger, never silently swapped for
                // the unedited original (forensic D-06).
                boolean specEdits = spec.cropToFit || spec.aspect != 0
                    || spec.mute || spec.volumePercent != 100
                    || spec.speed != 1f || spec.speedSegments != null
                    || spec.capShortSide > 0
                    || (spec.frameRate > 0 && info.fps > 0
                        && spec.frameRate < info.fps)
                    || spec.trimStartMs > 0
                    || (spec.trimEndMs > 0
                        && info.durationMs > 0
                        && spec.trimEndMs < info.durationMs);
                if ((spec.neverBigger || compressMode) && !audio
                        && !specEdits
                        && Logic.neverBiggerAction(actual, info.sizeBytes,
                            info.name, ext)
                            == Logic.NEVER_BIGGER_COPY_ORIGINAL) {
                    // Copy to a separate file first and replace
                    // only on verified length, so a failed copy
                    // can never truncate the measured output.
                    File copyTmp = new File(getCacheDir(),
                        "job_original_" + System.currentTimeMillis()
                            + "." + ext);
                    try {
                        try (java.io.InputStream in =
                                 getContentResolver()
                                     .openInputStream(info.uri);
                             java.io.OutputStream out =
                                 new java.io.FileOutputStream(copyTmp)) {
                            if (in == null) {
                                throw new Exception("no stream");
                            }
                            byte[] buf = new byte[64 * 1024];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n);
                            }
                        }
                        if (copyTmp.length() == info.sizeBytes) {
                            try (java.io.InputStream in =
                                     new java.io.FileInputStream(
                                         copyTmp);
                                 java.io.OutputStream out =
                                     new java.io.FileOutputStream(
                                         tmp)) {
                                byte[] buf = new byte[64 * 1024];
                                int n;
                                while ((n = in.read(buf)) > 0) {
                                    out.write(buf, 0, n);
                                }
                            }
                            if (tmp.length() == info.sizeBytes) {
                                actual = tmp.length();
                                originalReturned = true;
                            }
                        }
                    } catch (Exception copyFailed) {
                        if (cancelRequested) throw copyFailed;
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        copyTmp.delete();
                    }
                }
                // Probe the real output for the spec line. When
                // probing fails the line is labelled as settings,
                // never presented as measured truth.
                Store.VideoInfo probed =
                    Store.videoInfo(this, Uri.fromFile(tmp));
                // Step 10: exact stated pixels, measured on
                // the real output display dimensions before
                // any save. Mismatch = honest failure.
                if (spec.exactDimensions && !audio) {
                    String dimErr = Logic.resizeVerifyError(
                        spec.targetWidth, spec.targetHeight,
                        probed == null ? 0 : probed.width,
                        probed == null ? 0 : probed.height);
                    if (dimErr != null) {
                        throw new Exception(dimErr);
                    }
                }
                boolean autoSave = prefs.autoSave();
                Uri savedUri = null;
                File keptTemp = null;
                boolean saveFailedKept = false;
                // 99 until saved + measured; 100 only when done.
                if (cancelRequested) {
                    throw new Exception("Cancelled.");
                }
                jobStatus = "Saving";
                jobProgress = 99;
                // Live size reads the finished file, not a
                // deleted retry temp (that showed Estimated).
                currentJobTempFile = tmp;
                notifyJobUi();
                if (autoSave) {
                    // Owner 99% Saving stuck (2027-01-01):
                    // the save ran inline with no timeout and
                    // Cancel was only checked after it
                    // returned, so a blocked MediaStore save
                    // hung at 99% forever. Run it watched:
                    // Cancel honoured within 250ms, watchdog
                    // keeps the finished file and lands on
                    // complete with Save retry, never stuck.
                    final SaveVerify.Saved[] box =
                        new SaveVerify.Saved[1];
                    final boolean[] abandoned = {false};
                    Thread saver = new Thread(() -> {
                        SaveVerify.Saved sv =
                            SaveVerify.saveMedia(this, tmp,
                                outputName, prefs.saveFolder(),
                                audio);
                        if (abandoned[0] && sv.uri != null) {
                            MediaRepository.tryDelete(this,
                                sv.uri);
                            return;
                        }
                        box[0] = sv;
                    }, "zyro-saver");
                    saver.setDaemon(true);
                    saver.start();
                    long deadline = System.currentTimeMillis()
                        + Logic.savingTimeoutMs(actual);
                    while (saver.isAlive()
                            && !cancelRequested
                            && System.currentTimeMillis()
                                < deadline) {
                        saver.join(250);
                    }
                    if (saver.isAlive()) {
                        abandoned[0] = true;
                        if (!cancelRequested) {
                            saveFailedKept = true;
                            fallbackNote += "Saving took too "
                                + "long, so the finished file "
                                + "is kept in the app. Tap "
                                + "Save to retry saving only. ";
                        }
                    } else if (box[0] != null) {
                        savedUri = box[0].verified
                            ? box[0].uri : null;
                        if (savedUri == null) {
                            saveFailedKept = true;
                        }
                    } else {
                        saveFailedKept = true;
                    }
                }
                if (!autoSave || saveFailedKept) {
                    keptTemp = new File(getCacheDir(),
                        "result_" + System.currentTimeMillis() + "." + ext);
                    // Rename (same folder) instead of a second
                    // full copy of a possibly huge file.
                    if (!tmp.renameTo(keptTemp)) {
                        try (java.io.InputStream in =
                                 new java.io.FileInputStream(tmp);
                             java.io.OutputStream out =
                                 new java.io.FileOutputStream(keptTemp)) {
                            byte[] buf = new byte[256 * 1024];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n);
                            }
                        }
                    }
                }
                // Step 20: set the tone only after the
                // verified save (or the kept finished
                // file), copy into the tone folder with
                // the right flag, read the actual
                // default back. Outcome joins the note
                // and history; unverified is never
                // called set. Permission missing at job
                // time is save-only, stated plainly.
                if (spec.audioRingtone
                        && spec.ringtoneType
                            != Logic.TONE_SAVE_ONLY) {
                    Uri toneSource = savedUri != null
                        ? savedUri
                        : keptTemp != null
                            ? Uri.fromFile(keptTemp) : null;
                    if (toneSource == null) {
                        fallbackNote += "The tone was not "
                            + "set because the finished "
                            + "file could not be saved. ";
                    } else if (!RingtoneEngine.canSetTone(
                            this)) {
                        fallbackNote += "Saved only: "
                            + "\"Modify system settings\" "
                            + "is not allowed, so the "
                            + Logic.toneTypeLabel(
                                spec.ringtoneType)
                                .toLowerCase(
                                    java.util.Locale.US)
                            + " was not changed. ";
                    } else {
                        NewTools.RingtoneResult tone =
                            RingtoneEngine.applyTone(this,
                                toneSource,
                                spec.ringtoneName,
                                spec.ringtoneType);
                        fallbackNote += tone.message + " ";
                        if (tone.verified) {
                            fallbackNote += "Previous "
                                + Logic.toneTypeLabel(
                                    spec.ringtoneType)
                                    .toLowerCase(
                                        java.util.Locale.US)
                                + " is remembered; restore "
                                + "it in Ringtone. ";
                        }
                    }
                }
                if (cancelRequested) {
                    // Cancel during Saving is honoured at
                    // once, never stuck at 99% then Done.
                    if (savedUri != null) {
                        MediaRepository.tryDelete(this, savedUri);
                    }
                    throw new Exception("Cancelled.");
                }
                Boolean pass = limitBytes == null ? null
                    : Logic.isPass(actual, limitBytes);
                StringBuilder note = new StringBuilder();
                if (saveFailedKept) {
                    note.append("Gallery save did not finish, so "
                        + "the finished file is kept in the app. "
                        + "Tap Save to retry saving only, no "
                        + "re-encoding. ");
                }
                note.append(fallbackNote);
                if (spec.resultNote != null
                        && !spec.resultNote.isEmpty()) {
                    note.append(spec.resultNote).append(" ");
                }
                // Step 09: chosen vs actual codec, measured.
                if ("Convert".equals(toolLabel)
                        && probed != null
                        && probed.codec != null
                        && !spec.videoMime().equals(
                            probed.codec)) {
                    note.append("Chosen ")
                        .append(Logic.codecLabel(
                            spec.videoMime()))
                        .append(", this phone actually "
                            + "saved ")
                        .append(Logic.codecLabel(probed.codec))
                        .append(". ");
                }
                // Step 06 Exact cut honesty: say whether trim
                // optimization actually applied or Media3
                // fell back to a full re-encode.
                if (spec.trimOptimization
                        && "Trim".equals(toolLabel)
                        && (!spec.losslessTrim
                            || fallbackNote.contains(
                                "re-encoded instead"))) {
                    note.append(VideoCutEngine.optimizationNote(
                        engine.lastOptimizationResult))
                        .append(" ");
                }
                int totalRetries = corrections + smallerRetriesUsed;
                if (retried || smallerRetriesUsed > 0) {
                    note.append(totalRetries > 1
                        ? "Auto retried " + totalRetries + " times. "
                        : "Auto retried once. ");
                }
                if (Boolean.TRUE.equals(pass)) {
                    note.append("Measured file is inside the limit.");
                }
                if (Boolean.FALSE.equals(pass)) {
                    note.append("Still over the limit after measured retries; this is the smallest file this phone made. "
                        + "Try a smaller target or lower resolution.");
                }
                if (originalReturned) {
                    note.append("Compressed output was not smaller, so "
                        + "the original copy was saved instead. ");
                }
                if (compressMode && info.sizeBytes > 0
                        && actual >= info.sizeBytes) {
                    note.append("Output is not smaller than the "
                        + "original. It was already small at this "
                        + "quality.");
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
                entry.note = (spec.platformName != null
                        && !spec.platformName.isEmpty()
                        ? spec.platformName + ". " : "")
                    + note.toString().trim();
                if (savedUri != null) {
                HistoryStore.add(this, entry);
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
                if (audio && probed != null
                        && probed.durationMs > 0) {
                    // Measured audio spec from the real output.
                    int fmt = spec.convertFormat >= 0
                        ? spec.convertFormat
                        : spec.extractFormat >= 0
                        ? spec.extractFormat
                        : Logic.EXTRACT_M4A;
                    data.specLine = Logic.extractFormatName(fmt)
                        + " \u00b7 "
                        + Logic.audioCodecLabel(probed.audioCodec)
                        + " \u00b7 "
                        + Logic.formatDuration(probed.durationMs)
                        + (probed.bitrate > 0
                            ? " \u00b7 " + (probed.bitrate / 1000)
                                + " kbps" : "");
                } else if (audio) {
                    int fmt = spec.convertFormat >= 0
                        ? spec.convertFormat
                        : spec.extractFormat >= 0
                        ? spec.extractFormat
                        : Logic.EXTRACT_M4A;
                    data.specLine = "Settings used: "
                        + Logic.extractFormatName(fmt)
                        + (current.audioCopy
                            && fmt == Logic.EXTRACT_M4A
                            ? " \u00b7 AAC \u00b7 copied"
                                + " without re-encoding"
                            : fmt == Logic.EXTRACT_WAV
                                ? " \u00b7 uncompressed PCM"
                                : " \u00b7 "
                                    + (current.audioBitrate
                                        / 1000) + " kbps");
                } else if (probed != null && probed.width > 0) {
                    data.specLine = probed.width + "x" + probed.height
                        + " · " + Logic.codecLabel(probed.codec)
                        + (probed.fps > 0
                            ? " · " + probed.fps + "fps" : "")
                        + (probed.bitrate > 0
                            ? " · " + (probed.bitrate / 1000)
                                + " kbps" : "")
                        + (probed.audioCodec != null
                            ? " · audio kept" : " · no audio");
                } else {
                    int specW = current.targetWidth > 0
                        ? current.targetWidth : info.width;
                    int specH = current.targetHeight > 0
                        ? current.targetHeight : info.height;
                    data.specLine = "Settings used: "
                        + Logic.specLine(specW, specH, current.h265,
                            current.frameRate > 0
                                ? current.frameRate : info.fps,
                            current.videoBitrate / 1000,
                            current.audioBitrate / 1000,
                            current.mute && !audio);
                }
                data.audio = audio;
                data.saved = savedUri != null;
                data.tempFile = keptTemp;
                data.outputName = outputName;
                jobRunning = false;
                notifyJobUi();
                notifyJob(toolLabel, 1, info.sizeBytes, actual, 100);
                onJobSettled(true, null);
                // A saved job may have changed artwork
                // (Cover): never serve a stale thumb.
                thumbCache.evictAll();
                main.post(() -> {
                    hapticSuccess();
                    if (callback != null) callback.onDone(data);
                });
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : ToolError.userMessage(toolLabel, e);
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
        engine.beginJob();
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
                    // Sample mirrors the target plan: fallback
                    // never raises fps back to original/30.
                    attempt.frameRate = sample.frameRate > 0
                        ? (step.frameRate > 0
                            ? Math.min(sample.frameRate, step.frameRate)
                            : sample.frameRate)
                        : step.frameRate;
                    attempt.volumePercent = step.volumePercent;
                    if (i > 0) {
                        // Audio retries never raise the chosen
                        // bitrate: a 64k Compress Audio plan must
                        // not silently become 128k on retry.
                        attempt.audioBitrate = Math.min(
                            spec.audioBitrate, step.audioBitrate);
                        if (attempt.removeVideo) {
                            // Volume is the chosen result of the
                            // Volume tool, never reset by a retry.
                            attempt.volumePercent =
                                spec.volumePercent;
                        }
                        attempt.mute = sample.mute || step.mute;
                        attempt.softwareDecoder = step.softwareDecoder;
                        attempt.hdrSdr = step.hdrSdr;
                        if (step.clearEffects
                                && !spec.exactDimensions) {
                            attempt.cropToFit = false;
                            attempt.aspect = 0;
                            if (!attempt.removeVideo) {
                                attempt.volumePercent = 100;
                            }
                            attempt.targetWidth = 0;
                            attempt.targetHeight = 0;
                        }
                        if (spec.exactDimensions) {
                            // Step 10: stated exact pixels are
                            // the promise. Safer retries change
                            // codec/decoder/audio/HDR only.
                            attempt.cropToFit = spec.cropToFit;
                            attempt.resizeMode = spec.resizeMode;
                            attempt.exactDimensions = true;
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
                            // A sample must mirror the plan.
                            attempt.videoBitrate = Logic.attemptBitrate(
                                sample.videoBitrate, size[0], size[1],
                                info.fps, 0);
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

    /** Output name: clean fixed pattern (original + compressed). */
    String buildOutputName(Store.VideoInfo info, String preset,
                           String extension, int videoKbps, int audioKbps,
                           boolean muted, boolean h265, int height, int fps) {
        Logic.NameContext ctx = new Logic.NameContext();
        ctx.originalName = info.name;
        ctx.date = dateStamp();
        ctx.time = new SimpleDateFormat("HHmm", Locale.US).format(new Date());
        ctx.random = (int) (System.currentTimeMillis() % 10000);
        ctx.height = height > 0 ? height : info.height;
        ctx.fps = fps;
        ctx.videoKbps = videoKbps;
        ctx.audioKbps = audioKbps;
        ctx.encoding = "m4a".equals(extension) ? "AAC"
            : h265 ? "H265" : "H264";
        ctx.muted = muted;
        ctx.preset = preset;
        return Logic.buildFileName(
            new String[]{"name", "compressed"}, ctx, extension);
    }

    /** Manual save for auto-save off results. Returns saved Uri or null. */
    Uri saveResultNow(ResultData data) {
        if (data.tempFile == null || !data.tempFile.exists()) return null;
        SaveVerify.Saved verifiedSave = data.gif
            ? SaveVerify.saveGif(this, data.tempFile, data.outputName)
            : data.image
            ? SaveVerify.saveImageVariant(this, data.tempFile,
                data.outputName,
                Logic.imageFormatMime(data.imageFormat))
            : SaveVerify.saveMedia(this, data.tempFile,
                data.outputName, prefs.saveFolder(), data.audio);
        Uri uri = verifiedSave.verified ? verifiedSave.uri : null;
        if (uri != null) {
            data.outputUri = uri;
            data.saved = true;
            Store.HistoryEntry entry = new Store.HistoryEntry();
            entry.id = System.currentTimeMillis();
            entry.timeMs = System.currentTimeMillis();
            entry.title = data.outputName;
            entry.tool = data.tool;
            entry.inputBytes = data.inputBytes;
            // Step 03 critic: PASS from saved measured
            // bytes, never copied from the temp verdict.
            entry.outputBytes = verifiedSave.bytes;
            data.outputBytes = verifiedSave.bytes;
            entry.outputUri = uri.toString();
            entry.pass = data.limitBytes > 0
                ? Logic.isPass(verifiedSave.bytes,
                    data.limitBytes) : data.pass;
            data.pass = entry.pass;
            entry.note = data.note;
                HistoryStore.add(this, entry);
        }
        return uri;
    }

    /** GIF job: real frames, own GifEngine, same queue. */
    void executeGifJob(Store.VideoInfo info, long startMs, int durationSec,
                       int fps, int maxWidth, JobCallback callback) {
        executeGifJob(info, startMs, startMs + durationSec * 1000L,
            fps, maxWidth, 256, false, 0, callback);
    }

    void executeGifJob(Store.VideoInfo info, long startMs, long endMs,
                       int fps, int maxWidth, int colors,
                       boolean dither, long targetBytes,
                       JobCallback callback) {
        executeGifJob(info, startMs, endMs, fps, maxWidth,
            colors, dither ? Logic.GIF_DITHER_SMOOTH
                : Logic.GIF_DITHER_OFF,
            targetBytes, 0, 10, "", callback);
    }

    /** Step 23: full GIF request with loop, speed, caption
     *  and dither mode. Output name carries the settings so
     *  different GIFs of one video are different jobs, and
     *  the estimate rides the spec for the free-space gate. */
    void executeGifJob(Store.VideoInfo info, long startMs, long endMs,
                       int fps, int maxWidth, int colors,
                       int ditherMode, long targetBytes, int loop,
                       int speedTenths, String caption,
                       JobCallback callback) {
        QueuedJob q = new QueuedJob();
        q.info = info;
        q.toolLabel = "GIF";
        q.gif = true;
        q.gifStartMs = startMs;
        q.gifEndMs = endMs;
        q.gifDurationSec = (int) Math.max(1,
            (endMs - startMs) / 1000);
        q.gifFps = fps;
        q.gifWidth = maxWidth;
        q.gifColors = colors;
        q.gifDitherMode = Logic.clampGifDitherMode(ditherMode);
        q.gifDither = q.gifDitherMode != Logic.GIF_DITHER_OFF;
        q.gifTargetBytes = targetBytes;
        q.gifLoop = Logic.clampGifLoop(loop);
        q.gifSpeedTenths =
            Logic.clampGifSpeedTenths(speedTenths);
        q.gifCaption = Logic.cleanGifCaption(caption);
        GifEngine.Request request = new GifEngine.Request(
            info, startMs, endMs, fps, maxWidth, colors,
            q.gifDitherMode, targetBytes, q.gifLoop,
            q.gifSpeedTenths, q.gifCaption, null);
        q.outputName = buildOutputName(info, "GIF", "gif",
            0, 0, true, true, 0, fps).replace(
                "_compressed.gif",
                Logic.gifOutputSuffix(startMs, endMs, fps,
                    maxWidth, colors, q.gifDitherMode,
                    q.gifLoop, q.gifSpeedTenths,
                    q.gifCaption));
        q.spec = new Engine.JobSpec();
        q.spec.input = info.uri;
        q.spec.expectedOutputBytes = Math.max(
            request.estimateBytes(), targetBytes);
        q.limitBytes = targetBytes > 0 ? targetBytes : null;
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
        engine.beginJob();
        jobError = null;
        jobTitle = info.name;
        jobStatus = "Creating GIF";
        jobProgress = 0;
        notifyJobUi();
        executor.execute(() -> {
            File tmp = new File(getCacheDir(),
                "gif_" + System.currentTimeMillis() + ".gif");
            GifEngine gifEngine = new GifEngine(this);
            try {
                GifEngine.Request request =
                    new GifEngine.Request(info, startMs, endMs,
                        q.gifFps, q.gifWidth, q.gifColors,
                        q.gifDitherMode, q.gifTargetBytes,
                        q.gifLoop, q.gifSpeedTenths,
                        q.gifCaption, tmp);
                GifEngine.Output output = gifEngine.run(
                    request, new ToolEngine.Progress() {
                        @Override public void onProgress(
                                int percent, String stage) {
                            jobStatus = stage;
                            updateJobProgress(percent);
                        }
                        @Override public boolean isCancelled() {
                            return cancelRequested;
                        }
                    });
                // Read back dims/frames/loop and the target
                // gate before anything is saved.
                ToolEngine.Verification verified =
                    gifEngine.verify(request, output);
                if (!verified.ok) {
                    throw new Exception(verified.note);
                }
                long actual = output.file.length();
                String outputName = q.outputName != null
                        && q.outputName.endsWith(".gif")
                    ? q.outputName
                    : buildOutputName(info, "GIF", "gif",
                        0, 0, true, true, 0, output.planFps);
                ResultData data = new ResultData();
                data.title = outputName;
                data.outputName = outputName;
                data.tool = "GIF";
                data.inputBytes = info.sizeBytes;
                data.outputBytes = actual;
                data.inputUri = info.uri;
                data.gif = true;
                data.pass = verified.pass;
                data.limitBytes = q.gifTargetBytes;
                data.note = output.note;
                if (prefs.autoSave()) {
                    SaveVerify.Saved saved =
                        SaveVerify.saveGif(this, tmp,
                            outputName);
                    if (!saved.verified || saved.uri == null) {
                        throw new Exception(
                            "Could not save GIF to "
                                + "Pictures/ZyroCompress.");
                    }
                    data.outputUri = saved.uri;
                    data.saved = true;
                    data.outputBytes = saved.bytes;
                    Store.HistoryEntry entry =
                        new Store.HistoryEntry();
                    entry.id = System.currentTimeMillis();
                    entry.timeMs = System.currentTimeMillis();
                    entry.title = outputName;
                    entry.tool = "GIF";
                    entry.inputBytes = info.sizeBytes;
                    entry.outputBytes = saved.bytes;
                    entry.outputUri = saved.uri.toString();
                    entry.pass = q.gifTargetBytes > 0
                        ? Logic.isPass(saved.bytes,
                            q.gifTargetBytes) : null;
                    data.pass = entry.pass;
                    entry.note = data.note;
                    HistoryStore.add(this, entry);
                } else {
                    File kept = new File(getCacheDir(),
                        "result_" + System.currentTimeMillis()
                            + ".gif");
                    try (java.io.InputStream in =
                             new java.io.FileInputStream(tmp);
                         java.io.OutputStream out =
                             new java.io.FileOutputStream(kept)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    data.saved = false;
                    data.tempFile = kept;
                }
                jobRunning = false;
                notifyJobUi();
                notifyJob("GIF", 1, info.sizeBytes, actual, 100);
                onJobSettled(true, null);
                main.post(() -> {
                    hapticSuccess();
                    if (callback != null) callback.onDone(data);
                });
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null
                        ? "Something went wrong."
                        : e.getMessage());
                jobError = msg;
                notifyJobUi();
                if (!cancelRequested) {
                    notifyJob("GIF", 2, info.sizeBytes, 0, 0);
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

    /** Step 24: image job on the shared queue. Output
     *  name carries mode/format/settings so different
     *  plans for one image are different jobs, and the
     *  estimate rides the spec for the free-space gate. */
    void executeImageJob(Uri uri, String name, long inputBytes,
            int mode, int format, boolean lossless, int quality,
            long targetBytes, int maxEdge, int outW, int outH,
            int exifPolicy, int bg, long estimateBytes,
            JobCallback callback) {
        QueuedJob q = new QueuedJob();
        q.info = new Store.VideoInfo(uri,
            name == null ? "image" : name, inputBytes, 0,
            outW, outH, 0);
        q.toolLabel = Logic.imageToolLabel(mode);
        q.image = true;
        q.imageMode = Logic.clampImageMode(mode);
        q.imageFormat = Logic.clampImageFormat(format);
        q.imageLossless = lossless;
        q.imageQuality = Logic.clampImageQuality(quality);
        q.imageTargetBytes = Math.max(0, targetBytes);
        q.imageMaxEdge = Math.max(0, maxEdge);
        q.imageOutW = Math.max(0, outW);
        q.imageOutH = Math.max(0, outH);
        q.imageExifPolicy =
            Logic.clampImageExifPolicy(exifPolicy);
        q.imageBg = Logic.clampImageBg(bg);
        String base = q.info.name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        int resolved = q.imageFormat == Logic.IMAGE_AUTO
            ? Logic.IMAGE_JPEG : q.imageFormat;
        q.outputName = base + Logic.imageOutputSuffix(
            q.imageMode, resolved, q.imageQuality,
            q.imageTargetBytes, outW, outH,
            q.imageExifPolicy, q.imageBg);
        q.spec = new Engine.JobSpec();
        q.spec.input = uri;
        q.spec.expectedOutputBytes = Math.max(estimateBytes,
            q.imageTargetBytes);
        q.limitBytes = q.imageTargetBytes > 0
            ? q.imageTargetBytes : null;
        q.callback = callback;
        enqueueJob(q);
    }

    private void runImageJobNow(QueuedJob q,
            JobCallback callback) {
        Store.VideoInfo info = q.info;
        jobRunning = true;
        cancelRequested = false;
        engine.beginJob();
        jobError = null;
        jobTitle = info.name;
        jobStatus = q.toolLabel;
        jobProgress = 0;
        notifyJobUi();
        executor.execute(() -> {
            File tmp = new File(getCacheDir(),
                "image_" + System.nanoTime() + ".tmp");
            ImageEngine imageEngine = new ImageEngine(this);
            try {
                ImageEngine.Request request =
                    new ImageEngine.Request(info.uri, info.name,
                        info.sizeBytes, q.imageMode,
                        q.imageFormat, q.imageLossless,
                        q.imageQuality, q.imageTargetBytes,
                        q.imageMaxEdge, q.imageOutW,
                        q.imageOutH, q.imageExifPolicy,
                        q.imageBg, tmp);
                ImageEngine.Output output = imageEngine.run(
                    request, new ToolEngine.Progress() {
                        @Override public void onProgress(
                                int percent, String stage) {
                            jobStatus = stage;
                            updateJobProgress(percent);
                        }
                        @Override public boolean isCancelled() {
                            return cancelRequested;
                        }
                    });
                ToolEngine.Verification verified =
                    imageEngine.verify(request, output);
                if (!verified.ok) {
                    throw new Exception(verified.note);
                }
                // Auto format resolves inside the engine;
                // the saved name carries the real format.
                String outputName = q.outputName;
                String realExt = "." + Logic
                    .imageFormatExtension(output.format);
                int dot = outputName.lastIndexOf('.');
                if (dot > 0) {
                    outputName = outputName.substring(0, dot)
                        + realExt;
                }
                long actual = output.file.length();
                ResultData data = new ResultData();
                data.title = outputName;
                data.outputName = outputName;
                data.tool = q.toolLabel;
                data.inputBytes = info.sizeBytes;
                data.outputBytes = actual;
                data.inputUri = info.uri;
                data.image = true;
                data.imageFormat = output.format;
                data.pass = verified.pass;
                data.limitBytes = q.imageTargetBytes;
                data.note = output.note;
                data.specLine = Logic.imageFormatName(
                        output.format)
                    + " · " + output.width + "x"
                    + output.height + " · "
                    + Logic.imageExactSizeLine(
                        info.sizeBytes, actual);
                if (prefs.autoSave()) {
                    SaveVerify.Saved saved =
                        SaveVerify.saveImageVariant(this, tmp,
                            outputName, Logic.imageFormatMime(
                                output.format));
                    if (!saved.verified || saved.uri == null) {
                        throw new Exception(
                            "Could not save image to "
                                + "Pictures/ZyroCompress.");
                    }
                    data.outputUri = saved.uri;
                    data.saved = true;
                    data.outputBytes = saved.bytes;
                    Store.HistoryEntry entry =
                        new Store.HistoryEntry();
                    entry.id = System.currentTimeMillis();
                    entry.timeMs = System.currentTimeMillis();
                    entry.title = outputName;
                    entry.tool = q.toolLabel;
                    entry.inputBytes = info.sizeBytes;
                    entry.outputBytes = saved.bytes;
                    entry.outputUri = saved.uri.toString();
                    entry.pass = q.imageTargetBytes > 0
                        ? Logic.isPass(saved.bytes,
                            q.imageTargetBytes) : null;
                    data.pass = entry.pass;
                    entry.note = data.note;
                    HistoryStore.add(this, entry);
                } else {
                    File kept = new File(getCacheDir(),
                        "result_" + System.nanoTime() + realExt);
                    try (java.io.InputStream in =
                             new java.io.FileInputStream(tmp);
                         java.io.OutputStream out =
                             new java.io.FileOutputStream(kept)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    data.saved = false;
                    data.tempFile = kept;
                }
                jobRunning = false;
                notifyJobUi();
                notifyJob(q.toolLabel, 1, info.sizeBytes,
                    actual, 100);
                onJobSettled(true, null);
                main.post(() -> {
                    hapticSuccess();
                    if (callback != null) callback.onDone(data);
                });
            } catch (Exception e) {
                jobRunning = false;
                String msg = cancelRequested
                    ? "Cancelled. Nothing was saved."
                    : (e.getMessage() == null
                        ? "Something went wrong."
                        : e.getMessage());
                jobError = msg;
                notifyJobUi();
                if (!cancelRequested) {
                    notifyJob(q.toolLabel, 2, info.sizeBytes,
                        0, 0);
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
        // Pager direction from the leaving tab, so Home ->
        // Compress -> Files arrives from the right and the
        // way back arrives from the left, like the reference.
        if (mainShown && !tab.equals(currentTab)) {
            slideNextDirection = Logic.slideDirection(
                Logic.mainTabIndex(currentTab),
                Logic.mainTabIndex(tab));
        } else {
            slideNextDirection = 0;
        }
        currentTab = tab;
        // Root cause of the direct-to-main Back jump: a tab
        // rebuild used as a stack return cleared every deeper
        // step. Only an explicit tab/root navigation clears;
        // a Back rebuild keeps the remaining steps.
        if (!navigatingBack) navStack.clear();
        settingsReturn = null;
        navigatingBack = false;
        currentScreenRebuild = () -> showMain(tab, true);
        if ("Home".equals(tab)) {
            setBackRoute("Home", null);
        } else {
            setBackRoute(tab, () -> showMain("Home"));
        }
        View screen;
        switch (tab) {
            case "Activity": screen = Screens.activity(this); break;
            case "Compress": screen = Screens.compressHub(this); break;
            case "Files": screen = Screens.files(this); break;
            case "History": screen = Screens.history(this); break;
            case "Settings": screen = Screens.settings(this); break;
            default: screen = Screens.home(this); break;
        }
        setScreen(mainShell(tab, screen));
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

    /**
     * Samsung Gallery dock (v1.12.8): floating pill over content,
     * no reserved row, no background strip in either theme, soft
     * premium shadow on the pill outline only. Scroll down hides,
     * scroll up shows, top always shows. Scrollable screens get
     * bottom clearance inside the scroll range.
     */
    // v1.12.8 Samsung Gallery dock state.
    View dockView;
    private boolean dockHidden = false;
    private boolean imeVisible = false;
    private boolean selectionMode = false;
    private int dockAccumPx = 0;
    int systemBottomInsetPx = 0;
    // Every floating bottom bar (main dock + selection bars)
    // shares one hide/show state and one inset rule.
    private final java.util.WeakHashMap<View, Integer>
        floatingBars = new java.util.WeakHashMap<>();

    void registerFloatingBar(View bar, int baseBottomDp) {
        if (bar == null) return;
        floatingBars.put(bar, baseBottomDp);
        applyFloatingBarInset(bar, baseBottomDp);
        if (floatingEffectivelyHidden()
                && bar.getVisibility() == View.VISIBLE) {
            bar.setVisibility(View.INVISIBLE);
            bar.setTranslationY(0f);
        }
    }
    /** Contextual selection bar replaces the dock (Material 3
     *  contextual bar / Samsung Gallery): never two stacked. */
    void setSelectionMode(boolean active) {
        if (selectionMode == active) return;
        selectionMode = active;
        if (dockView != null && dockView.isAttachedToWindow()) {
            animateFloatingBar(dockView,
                active || floatingEffectivelyHidden());
        }
    }
    boolean floatingBarsHidden() {
        return floatingEffectivelyHidden();
    }
    private boolean floatingEffectivelyHidden() {
        return dockHidden || imeVisible;
    }
    /** Keyboard state from window insets (one path, whole app).
     *  While the IME is up every floating bar stays hidden;
     *  closing it always brings the dock back, never stuck. */
    void setImeVisible(boolean visible) {
        if (imeVisible == visible) return;
        boolean before = floatingEffectivelyHidden();
        imeVisible = visible;
        if (!visible) {
            dockHidden = false;
            dockAccumPx = 0;
        }
        boolean now = floatingEffectivelyHidden();
        if (now != before) animateAllFloatingBars(now);
    }
    private void applyFloatingBarInset(View bar, int baseDp) {
        ViewGroup.LayoutParams raw = bar.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) raw;
            lp.bottomMargin = Ui.dp(this, baseDp)
                + systemBottomInsetPx;
            bar.setLayoutParams(lp);
        }
    }
    private void applyFloatingBarInsets() {
        for (java.util.Map.Entry<View, Integer> e
                : new ArrayList<>(floatingBars.entrySet())) {
            if (e.getKey() != null) {
                applyFloatingBarInset(e.getKey(), e.getValue());
            }
        }
    }

    View mainShell(String tab, View screen) {
        // v1.12.8: Samsung Gallery style. The dock is a floating
        // pill OVER the content (no reserved row, no background
        // strip). Scroll down hides it with a smooth slide,
        // scroll up brings it back, near the top it always shows.
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(Color.TRANSPARENT);
        screen.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(screen);
        // setScreen slides this page; the dock stays still.
        shell.setTag(screen);
        LinearLayout dockRow = Ui.row(this);
        dockRow.setBackgroundColor(Color.TRANSPARENT);
        // v1.14.10 slim dock: 14dp sides so the pill floats
        // clear of the edges instead of spanning near full
        // width like a taskbar (owner light screenshots).
        dockRow.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        dockRow.addView(tabBar(tab));
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        dockLp.gravity = Gravity.BOTTOM;
        dockLp.bottomMargin = Ui.dp(this, 12)
            + systemBottomInsetPx;
        shell.addView(dockRow, dockLp);
        dockView = dockRow;
        selectionMode = false;
        registerFloatingBar(dockRow, 12);
        dockHidden = false;
        dockAccumPx = 0;
        if (imeVisible) {
            dockRow.setVisibility(View.INVISIBLE);
            dockRow.setTranslationY(0f);
        } else {
            dockRow.setTranslationY(0f);
        }
        attachDockScroll(screen, dockRow);
        // Dynamic content added after first layout (Files swap,
        // search results) gets the same hide/show behaviour.
        screen.post(() -> attachDockScroll(screen, dockRow));
        return shell;
    }

    /** Every scrollable area inside a tab screen drives the dock. */
    void attachDockScroll(View v, View dock) {
        if (v instanceof ScrollView) {
            ScrollView sv = (ScrollView) v;
            if (dockScrollViews.containsKey(sv)) {
                View child = sv.getChildCount() > 0
                    ? sv.getChildAt(0) : null;
                if (child != null) attachDockScroll(child, dock);
                return;
            }
            dockScrollViews.put(sv, Boolean.TRUE);
            // v1.14.33 scroll glitch root fix: dock clearance
            // must live INSIDE the scroll content column, not
            // as ScrollView bottom padding. Padding on the
            // ScrollView itself did not give short lists
            // (Manager home, 7-folder list, Output) a real
            // scroll range on the owner phone: the last row
            // sat behind the dock and the finger could not
            // move the list at all, while long grids scrolled
            // fine. Content padding is part of the measured
            // child height, so every list always has range
            // and the last item scrolls clear of the dock.
            // Menu capped scrolls are not page scrolls and
            // keep their own tight height.
            sv.setClipToPadding(false);
            if (!(sv instanceof Ui.CappedScrollView)
                    && sv.getChildCount() > 0) {
                View child = sv.getChildAt(0);
                int clearance = Ui.dp(this, 122);
                if (child.getPaddingBottom() < clearance) {
                    child.setPadding(child.getPaddingLeft(),
                        child.getPaddingTop(),
                        child.getPaddingRight(), clearance);
                }
            }
            final int[] lastY = {sv.getScrollY()};
            sv.setOnScrollChangeListener((view, x, y, ox, oy) -> {
                int dy = y - lastY[0];
                lastY[0] = y;
                // v1.13.2 root-cause fix: drive the CURRENT dock,
                // never the captured one. Files/picker content is
                // built and tagged before mainShell creates the new
                // dock, so the captured dock was stale, every event
                // returned early and the dock never hid in Files.
                View liveDock = dockView;
                // Picker screens have no main dock; their selection
                // bar is a floating bar and must hide/show too.
                if (liveDock == null && floatingBars.isEmpty()) return;
                float density = getResources()
                    .getDisplayMetrics().density;
                if ((dy > 0 && dockAccumPx < 0)
                        || (dy < 0 && dockAccumPx > 0)) {
                    dockAccumPx = 0;
                }
                dockAccumPx += dy;
                int decision = Logic.dockScrollDecision(
                    Math.round(y / density),
                    Math.round(dockAccumPx / density), dockHidden);
                if (decision == -1) setFloatingHidden(true);
                else if (decision == 1) setFloatingHidden(false);
                if (decision != 0) dockAccumPx = 0;
            });
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                attachDockScroll(g.getChildAt(i), dock);
            }
        }
    }

    private void setFloatingHidden(boolean hide) {
        if (dockHidden == hide) return;
        boolean before = floatingEffectivelyHidden();
        dockHidden = hide;
        boolean now = floatingEffectivelyHidden();
        // Scroll state still tracks under the keyboard, but the
        // bars only move when the effective state changes.
        if (now != before) animateAllFloatingBars(now);
    }
    private void animateAllFloatingBars(boolean hide) {
        for (View bar : new ArrayList<>(floatingBars.keySet())) {
            if (bar == null || !bar.isAttachedToWindow()
                    || bar.getVisibility() == View.GONE) continue;
            animateFloatingBar(bar,
                hide || (selectionMode && bar == dockView));
        }
    }
    void applyFloatingState(View bar) {
        if (bar == null || bar.getVisibility() == View.GONE) return;
        animateFloatingBar(bar, floatingEffectivelyHidden());
    }
    private void animateFloatingBar(View bar, boolean hide) {
        // v1.14.42: dock/selection bar swaps instantly.
        // The 260ms slide painted the dock twice over the
        // list in the owner video (double dock).
        bar.animate().cancel();
        bar.setAlpha(1f);
        bar.setTranslationX(0f);
        bar.setTranslationY(0f);
        bar.setVisibility(hide ? View.INVISIBLE : View.VISIBLE);
    }

    /** Show floating bars again (tab change, refresh, select). */
    void showDock() {
        setFloatingHidden(false);
        dockAccumPx = 0;
    }

    View tabBar(String selected) {
        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(Ui.dp(this, 5), Ui.dp(this, 5),
            Ui.dp(this, 5), Ui.dp(this, 5));
        bar.setBackground(Ui.floatingBarSurface(this, palette));
        // v1.12.7: shadow follows the pill outline only. A plain
        // elevation shadow painted a grey rectangle/strip behind
        // the dock corners in white mode (user screenshots).
        Ui.softShadow(bar, palette, 8, 999);
        // v1.14.10: 64dp slim dock (was 72dp). In light mode
        // the old height read as a huge white taskbar pill.
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 64)));
        String[] tabs = {"Home", "Compress", "Files"};
        String[] icons = {"home", "compress", "files"};
        for (int i = 0; i < tabs.length; i++) {
            final String tab = tabs[i];
            boolean sel = tab.equals(selected)
                || ("Files".equals(tab) && "History".equals(selected));
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams itemLp =
                new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            // Selected tint is an inset pill, never a full
            // height oval filling the dock (v1.14.10).
            itemLp.setMargins(Ui.dp(this, 3), Ui.dp(this, 2),
                Ui.dp(this, 3), Ui.dp(this, 2));
            item.setLayoutParams(itemLp);
            if (sel) {
                android.graphics.drawable.GradientDrawable selBg =
                    new android.graphics.drawable.GradientDrawable();
                // v1.14.31: dock selected tint is Samsung blue
                // family in both themes, no pink wash in light.
                selBg.setColor(palette.dark ? 0xFF22335C : 0xFFDCE9FD);
                selBg.setCornerRadius(Ui.dp(this, 999));
                item.setBackground(selBg);
            }
            int idle = palette.muted;
            int active = palette.dark ? 0xFF7FB2FA : 0xFF1B5FD9;
            item.addView(Ui.icon(this, icons[i], 21, sel ? active : idle));
            TextView label = Ui.text(this, tab, 10.5f,
                sel ? active : idle, sel);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            item.addView(label);
            View dot = new View(this);
            dot.setBackground(Ui.solid(this, active, 999));
            LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 4));
            dotLp.topMargin = Ui.dp(this, 2);
            dot.setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
            item.addView(dot, dotLp);
            item.setContentDescription(tab + (sel ? ", selected" : ""));
            item.setSelected(sel);
            Ui.ripple(item, palette, 999);
            Ui.pressable(item);
            item.setOnClickListener(v -> {
                if (!tab.equals(currentTab)) hapticTick(v);
                showMain(tab);
            });
            bar.addView(item);
        }
        return bar;
    }

    /** App header. The logo lives in exactly one in-app place:
     *  the Home header (v1.11.3). Every other tab passes false
     *  and gets the clean name-only header, no empty gap. */
    View header(String subtitle) { return header(subtitle, false); }

    View header(String subtitle, boolean showLogo) {
        return header("Zyro Compress", subtitle, showLogo);
    }

    // v1.14.10: Home keeps the full Zyro Compress title; the
    // Compress tab passes "Compress" only, because that tab
    // holds the compress tools (owner direction).
    View header(String title, String subtitle, boolean showLogo) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, Ui.SPACE_PAGE), Ui.dp(this, 12),
            Ui.dp(this, Ui.SPACE_PAGE), Ui.dp(this, 6));
        row.setGravity(Gravity.CENTER_VERTICAL);
        // Final audit: logo lives in exactly one in-app place,
        // the Home header (showLogo). Other tabs: no logo.
        if (showLogo) {
            Ui.LogoView logo = Ui.logo(this, palette, 38);
            logo.setContentDescription("Zyro Compress logo");
            LinearLayout.LayoutParams logoLp =
                (LinearLayout.LayoutParams) logo.getLayoutParams();
            logoLp.gravity = Gravity.CENTER_VERTICAL;
            logoLp.setMargins(0, 0, Ui.dp(this, 10), 0);
            row.addView(logo);
        }
        LinearLayout col = Ui.column(this);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView appName = Ui.text(this, title, 18,
            palette.text, true);
        appName.setSingleLine(true);
        appName.setEllipsize(null);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            appName.setAutoSizeTextTypeUniformWithConfiguration(
                14, 18, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        }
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
        bell.setBackground(Ui.tintSurface(this, palette,
            Ui.iconColorFor("bell"), 999));
        bell.setLayoutParams(Ui.lp(Ui.dp(this, Ui.TOUCH_MIN),
            Ui.dp(this, Ui.TOUCH_MIN)));
        Ui.IconView bellIcon = Ui.icon(this, "bell", 22, Ui.iconColorFor("bell"));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
            Ui.dp(this, 22), Ui.dp(this, 22));
        blp.gravity = Gravity.CENTER;
        bell.addView(bellIcon, blp);
        if (jobRunning || !failedJobs.isEmpty()) {
            View dot = new View(this);
            dot.setBackground(Ui.gradient(this, 999));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 9), Ui.dp(this, 9));
            dlp.gravity = Gravity.TOP | Gravity.END;
            dlp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 9), 0);
            bell.addView(dot, dlp);
        }
        bell.setContentDescription(failedJobs.isEmpty()
            ? "Activity and notifications"
            : "Activity, " + failedJobs.size()
                + " failed job(s)");
        Ui.ripple(bell, palette, 999);
        Ui.pressable(bell);
        bell.setOnClickListener(v -> {
            hapticTick(v);
            showMain("Activity");
        });
        // Design v5 top bar: Pro pill, bell, Settings gear.
        TextView pro = Ui.text(this, "Pro", 11, Color.WHITE, true);
        pro.setGravity(Gravity.CENTER);
        pro.setBackground(Ui.proPillSurface(this));
        pro.setLayoutParams(Ui.lp(Ui.dp(this, 52), Ui.dp(this, Ui.TOUCH_MIN))); // 48dp touch
        pro.setContentDescription("Pro");
        Ui.ripple(pro, palette, 999);
        Ui.pressable(pro);
        pro.setOnClickListener(v -> {
            hapticTick(v);
            Screens.openPremium(this);
        });
        LinearLayout.LayoutParams proLp =
            (LinearLayout.LayoutParams) pro.getLayoutParams();
        proLp.gravity = Gravity.CENTER_VERTICAL;
        proLp.setMargins(0, 0, Ui.dp(this, 8), 0);
        row.addView(pro);
        LinearLayout.LayoutParams bellLp =
            (LinearLayout.LayoutParams) bell.getLayoutParams();
        bellLp.setMargins(0, 0, Ui.dp(this, 8), 0);
        row.addView(bell);
        FrameLayout gear = new FrameLayout(this);
        gear.setBackground(Ui.tintSurface(this, palette,
            Ui.iconColorFor("settings"), 999));
        gear.setLayoutParams(Ui.lp(Ui.dp(this, Ui.TOUCH_MIN),
            Ui.dp(this, Ui.TOUCH_MIN)));
        Ui.IconView gearIcon = Ui.icon(this, "settings", 22, Ui.iconColorFor("settings"));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
            Ui.dp(this, 22), Ui.dp(this, 22));
        glp.gravity = Gravity.CENTER;
        gear.addView(gearIcon, glp);
        gear.setContentDescription("Settings");
        Ui.ripple(gear, palette, 999);
        Ui.pressable(gear);
        gear.setOnClickListener(v -> {
            hapticTick(v);
            Screens.openSettings(this);
        });
        row.addView(gear);
        return row;
    }

    View backHeader(String title, Runnable onBack) {
        FrameLayout bar = new FrameLayout(this);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8),
            Ui.dp(this, 12), Ui.dp(this, 4));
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
        TextView titleView = Ui.text(this, title, 20, palette.text, true);
        titleView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        titleView.setSingleLine(true);
        FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.gravity = Gravity.CENTER;
        titleLp.setMargins(Ui.dp(this, 52), 0, Ui.dp(this, 8), 0);
        bar.addView(titleView, titleLp);
        return bar;
    }

    ScrollView scroll(LinearLayout col) {
        ScrollView sv = new ScrollView(this);
        // Every page is a vertical LinearLayout: fixed header first,
        // then this scroll area. It must take only the remaining
        // viewport height (0dp + weight), never wrap to the full
        // content height. Wrap height made the viewport as tall as
        // the content, so Android saw no scroll range: Home looked
        // stuck and Batch stayed cut behind the floating dock.
        sv.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setClipChildren(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        // Premium smooth scroll, every screen: no edge glow/stretch
        // fighting the short scroll range (that glow was the visible
        // glitch at the top/bottom), fling stays native and smooth,
        // and the transparent content never uses a stale cache colour
        // over the backdrop.
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setSmoothScrollingEnabled(true);
        sv.setNestedScrollingEnabled(false);
        sv.setFadingEdgeLength(0);
        // No per-frame scrollbar fade work over the backdrop.
        col.setClipChildren(true);
        col.setClipToPadding(true);
        col.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(col);
        return sv;
    }


    // ------------------------------------------------------------ updater

    private String updateActionFrom(Intent intent) {
        if (intent == null) return null;
        // Update extras are trusted only with the one-time token
        // issued by the non-exported trampoline that our own
        // notifications target. A forged intent from another app
        // straight to this exported activity is ignored.
        boolean hasUpdateExtra =
            intent.getBooleanExtra("install_update", false)
            || intent.getBooleanExtra("retry_update", false)
            || intent.getBooleanExtra("prompt_update", false)
            || intent.getBooleanExtra("open_settings", false);
        if (!hasUpdateExtra) return null;
        if (!UpdateTrampolineActivity.consumeToken(
                intent.getStringExtra(
                    UpdateTrampolineActivity.EXTRA_TOKEN))) {
            return null;
        }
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
        if (intent != null && intent.getBooleanExtra(
                JobService.EXTRA_OPEN_ACTIVITY, false)) {
            if (mainShown) showMain("Activity");
            else pendingOpenActivity = true;
            return;
        }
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

    /**
     * v1.14.26 reopen ghost fix. Leaving mid-transition froze
     * the slide animator and the predictive-back preview
     * transform; on return the half-moved screen sat over the
     * settled one. Park clean: every animator cancelled, every
     * transform resting, no pending transition flags, so the
     * first frame back is exactly one screen.
     */
    @Override
    protected void onPause() {
        super.onPause();
        // v1.14.27 music auto-start fix: background pauses EVERY
        // sound source (tool player, fullscreen, Gallery viewer,
        // Compare, audio sheet). Before, onPause paused nothing:
        // audio kept playing with the app closed/backgrounded,
        // and VideoView restarted it by itself on reopen.
        // Nothing resumes on return; only a user play tap does.
        Ui.PlaybackGuard.pauseAll();
        slideNextDirection = 0;
        backNext = false;
        refreshNext = false;
        resetBackPreview();
        if (currentContent != null) Ui.resetTree(currentContent);
        if (dockView != null) Ui.resetView(dockView);
        if (toastView != null) Ui.resetView(toastView);
        if (updateBanner != null) Ui.resetView(updateBanner);
        GalleryViewer.resetAttachedMotion();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // One screen only, resting, before the first frame back:
        // drop any stray child that is not the current screen,
        // the toast or the update banner, and clear transforms.
        if (contentHost != null && currentContent != null) {
            for (int i = contentHost.getChildCount() - 1; i >= 0; i--) {
                View child = contentHost.getChildAt(i);
                if (child != currentContent && child != toastView
                        && child != updateBanner) {
                    Ui.resetTree(child);
                    contentHost.removeViewAt(i);
                }
            }
            Ui.resetTree(currentContent);
            if (dockView != null) Ui.resetView(dockView);
            contentHost.invalidate();
        }
        // Permission grants made in system Settings while Zyro was
        // backgrounded take effect immediately on return. The old
        // manager kept its permission state until Refresh, so
        // Images still asked for storage after Allow all.
        FileManager.refreshAttached();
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
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> sheetOpen = false);
        LinearLayout card = Ui.card(this, palette);
        // Opaque premium sheet with dimmed backdrop, always readable.
        card.setBackground(Ui.sheetSurface(this, palette));
        card.setElevation(Ui.dp(this, 8));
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
                card.addView(Ui.cappedScroll(this,
                    Ui.text(this, shown.toString(),
                        13, palette.text, false), 220));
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
            attrs.windowAnimations = 0;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();
        // Update sheet: Material 3 fade-through scale .96.
        Ui.fadeThroughIn(card, motionEnabled());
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

    void refreshBannerPalette() {
        if (updateBanner == null || bannerKind.isEmpty()) return;
        String kind = bannerKind;
        String title = updateBannerTitle == null ? ""
            : updateBannerTitle.getText().toString();
        String body = updateBannerBody == null ? ""
            : updateBannerBody.getText().toString();
        UpdateLogic.Release rel = bannerRelease;
        if (updateBanner.getParent() != null) {
            ((ViewGroup) updateBanner.getParent())
                .removeView(updateBanner);
        }
        updateBanner = null;
        bannerKind = "";
        showUpdateBanner(kind, rel, title, body);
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
            updateBanner.setElevation(Ui.dp(this, 8));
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
                    android.content.res.ColorStateList.valueOf(Ui.ACCENT));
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
                new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
            updateBannerAction.setLayoutParams(
                new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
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
            Ui.smoothProgress(updateBannerBar, pct, motionEnabled());
        }
        updateBannerLater.setText("updated".equals(kind) ? "OK"
                : "downloading".equals(kind) ? "Hide, keep downloading"
                : "Later");
        updateBannerAction.setText(
                "available".equals(kind) ? "Update"
                : downloading ? "Cancel"
                : "ready".equals(kind) ? "Install"
                : "failed".equals(kind) ? "Retry" : "Check");
        updateBannerAction.setVisibility("updated".equals(kind)
                ? View.GONE : View.VISIBLE);
        if (updateBanner.getParent() == null) {
            contentHost.addView(updateBanner, bannerLayoutParams());
        } else {
            updateBanner.bringToFront();
        }
        if (fresh) {
            Ui.riseIn(this, updateBanner, motionEnabled());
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
        Ui.PlaybackGuard.pauseAll();
        releaseCachedPlayer();
        if (isFinishing()) {
            // Explicit exit stops work cleanly; leaving to Home or
            // another app keeps the foreground job running.
            cancelAllJobs();
            JobService.stop(this);
            JobService.cancelCurrentHandler = null;
            JobService.cancelAllHandler = null;
            JobService.timeoutHandler = null;
            JobService.pauseResumeHandler = null;
            if (engine != null) engine.cancel();
        }
        super.onDestroy();
    }

    ImageView thumbView(Uri uri, int widthDp, int heightDp) {
        return thumbView(uri, widthDp, heightDp, "", "video");
    }

    /** Async thumbnail into an ImageView. v1.14.37: the app's
     *  own premium artwork shows at once for a file with no
     *  cover of its own; a real thumbnail replaces it. */
    ImageView thumbView(Uri uri, int widthDp, int heightDp,
            String name, String kind) {
        ImageView iv = new ImageView(this);
        iv.setBackground(Ui.solid(this, palette.chip, 14));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(Ui.lp(Ui.dp(this, widthDp), Ui.dp(this, heightDp)));
        String key = uri == null ? "" : uri.toString();
        Bitmap cached = thumbCache.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return iv;
        }
        iv.setImageBitmap(Artwork.forFile(name, kind,
            Ui.dp(this, Math.max(widthDp, heightDp))));
        thumbExecutor.execute(() -> {
            Bitmap bmp = Store.thumbnail(this, uri);
            if (bmp == null) {
                bmp = Artwork.forFile(name, kind,
                    Ui.dp(this, Math.max(widthDp, heightDp)));
            }
            thumbCache.put(key, bmp);
            Bitmap shown = bmp;
            main.post(() -> iv.setImageBitmap(shown));
        });
        return iv;
    }
}
