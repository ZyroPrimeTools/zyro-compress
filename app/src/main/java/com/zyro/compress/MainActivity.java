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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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

    FrameLayout root;
    String currentTab = "Home";
    boolean mainShown = false;

    // Updater UI state (Settings card + prompt + install flow).
    TextView updateStatusView;
    ProgressBar updateProgressBar;
    TextView updateActionBtn;
    File pendingInstallFile;
    String pendingInstallVersion = "";
    boolean pendingInstallAfterPermission = false;
    int updatePromptShownFor = -1;
    String pendingUpdateAction = null;

    // Job state, shown on setup screens and Activity tab.
    volatile boolean jobRunning = false;
    volatile String jobTitle = "";
    volatile String jobStatus = "";
    volatile int jobProgress = 0;
    volatile String jobError = null;
    volatile boolean cancelRequested = false;

    interface JobUiListener { void onJobChanged(); }
    volatile JobUiListener jobUiListener;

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
        root = new FrameLayout(this);
        setContentView(root);
        // Background update check job (15 min, network required) plus a
        // throttled launch check after the splash. Tools stay offline;
        // internet is used only for updates from GitHub.
        Updater.scheduleBackgroundCheck(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                Manifest.permission.POST_NOTIFICATIONS}, 1004);
        }
        pendingUpdateAction = updateActionFrom(getIntent());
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
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    void haptic(View v) {
        if (prefs.haptics()) {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    }

    void setScreen(View content) {
        jobUiListener = null;
        Ui.Backdrop backdrop = new Ui.Backdrop(this, palette);
        backdrop.addView(content, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        root.removeAllViews();
        root.addView(backdrop);
    }

    // ------------------------------------------------------------ picking

    void pickVideo(PickCallback callback) {
        pickCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(
            Intent.createChooser(intent, "Select a video"), REQ_PICK_ONE);
    }

    void pickVideos(PickManyCallback callback) {
        pickManyCallback = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(
            Intent.createChooser(intent, "Select videos"), REQ_PICK_MANY);
    }

    void pickVideoInfo(java.util.function.Consumer<Store.VideoInfo> action) {
        pickVideo(uri -> {
            Store.VideoInfo info = Store.videoInfo(this, uri);
            if (info == null || info.durationMs <= 0) {
                toast("Could not read that video. Try another file.");
            } else {
                action.accept(info);
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_PICK_ONE && data.getData() != null
                && pickCallback != null) {
            pickCallback.onPicked(data.getData());
        } else if (requestCode == REQ_PICK_MANY && pickManyCallback != null) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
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
        jobRunning = true;
        cancelRequested = false;
        jobError = null;
        jobTitle = info.name;
        jobStatus = "Compressing";
        jobProgress = 0;
        notifyJobUi();
        executor.execute(() -> {
            String ext = audio ? "m4a" : "mp4";
            File tmp = new File(getCacheDir(),
                "job_" + System.currentTimeMillis() + "." + ext);
            try {
                Engine.JobSpec current = spec;
                engine.run(current, tmp, pct -> {
                    jobProgress = pct;
                    notifyJobUi();
                });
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
                    engine.run(retry, tmp, pct -> {
                        jobProgress = pct;
                        notifyJobUi();
                    });
                    actual = tmp.length();
                    retried = true;
                }
                if (actual <= 0) throw new Exception("Output file was empty.");
                Uri savedUri = Store.saveToGallery(
                    this, tmp, outputName, prefs.saveFolder(), audio);
                if (savedUri == null) {
                    throw new Exception("Could not save to gallery.");
                }
                Boolean pass = limitBytes == null ? null
                    : Logic.isPass(actual, limitBytes);
                StringBuilder note = new StringBuilder();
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
                entry.outputUri = savedUri.toString();
                entry.pass = pass;
                entry.note = note.toString().trim();
                List<Store.HistoryEntry> history = Store.loadHistory(this);
                history.add(0, entry);
                Store.saveHistory(this, history);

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
        Ui.LogoView logo = Ui.logo(this, 128);
        LinearLayout logoRow = Ui.row(this);
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(logo);
        col.addView(logoRow);
        col.addView(Ui.spacer(this, 30));

        LinearLayout nameRow = Ui.row(this);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.addView(Ui.text(this, "ZYRO ", 31, palette.text, true));
        nameRow.addView(Ui.gradientText(this, "Compress", 31));
        nameRow.setAlpha(0f);
        col.addView(nameRow);
        col.addView(Ui.spacer(this, 7));
        TextView sub = Ui.text(this, "VIDEO COMPRESSOR", 11, palette.muted, true);
        sub.setLetterSpacing(0.32f);
        sub.setGravity(Gravity.CENTER);
        sub.setAlpha(0f);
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
        TextView tag = Ui.text(this, "Bhejne ke qabil. Check karke.", 13,
            palette.muted, false);
        tag.setGravity(Gravity.CENTER);
        tag.setAlpha(0f);
        col.addView(tag);

        setScreen(col);

        // Squeeze animation: bars press in, name reveals, line fills.
        final long start = System.currentTimeMillis() + 120;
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
                    (System.currentTimeMillis() - start - 300) / 1150f));
                FrameLayout.LayoutParams flp =
                    (FrameLayout.LayoutParams) fill.getLayoutParams();
                flp.width = (int) (Ui.dp(MainActivity.this, 168) * load);
                fill.setLayoutParams(flp);
                if (System.currentTimeMillis() - start < 1500) {
                    main.postDelayed(this, 16);
                } else {
                    showMain("Home");
                }
            }
        };
        main.postDelayed(anim, 120);
    }

    // ------------------------------------------------------------ main shell

    void showMain(String tab) {
        currentTab = tab;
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
            jobUiListener = () -> {
                if ("Activity".equals(currentTab)) showMain("Activity");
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
        String[] tabs = {"Home", "Activity", "History", "Settings"};
        int[] icons = {
            android.R.drawable.ic_menu_myplaces,
            android.R.drawable.ic_media_play,
            android.R.drawable.ic_menu_recent_history,
            android.R.drawable.ic_menu_preferences,
        };
        for (int i = 0; i < tabs.length; i++) {
            final String tab = tabs[i];
            boolean sel = tab.equals(selected);
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER);
            if (sel) item.setBackground(Ui.gradient(this, 18));
            item.setPadding(Ui.dp(this, 18), Ui.dp(this, 8),
                Ui.dp(this, 18), Ui.dp(this, 8));
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            iv.setColorFilter(sel ? Color.WHITE : palette.muted);
            iv.setLayoutParams(Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22)));
            item.addView(iv);
            TextView label = Ui.text(this, tab, 10.5f,
                sel ? Color.WHITE : palette.muted, true);
            label.setGravity(Gravity.CENTER);
            item.addView(label);
            item.setOnClickListener(v -> showMain(tab));
            bar.addView(item);
        }
        return bar;
    }

    View header(String subtitle) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 18),
            Ui.dp(this, 20), Ui.dp(this, 8));
        row.addView(Ui.logo(this, 42));
        row.addView(Ui.hSpacer(this, 12));
        LinearLayout col = Ui.column(this);
        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.text(this, "ZYRO ", 19, palette.text, true));
        nameRow.addView(Ui.gradientText(this, "Compress", 19));
        col.addView(nameRow);
        col.addView(Ui.text(this, subtitle, 11.5f, palette.muted, false));
        row.addView(col);
        return row;
    }

    View backHeader(String title, Runnable onBack) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 16),
            Ui.dp(this, 16), Ui.dp(this, 10));
        FrameLayout back = new FrameLayout(this);
        back.setBackground(Ui.glass(this, palette, 13));
        back.setLayoutParams(Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        TextView arrow = Ui.text(this, "←", 19, palette.text, true);
        arrow.setGravity(Gravity.CENTER);
        back.addView(arrow, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        back.setOnClickListener(v -> onBack.run());
        row.addView(back);
        row.addView(Ui.hSpacer(this, 14));
        row.addView(Ui.text(this, title, 20, palette.text, true));
        return row;
    }

    ScrollView scroll(LinearLayout col) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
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
                    main.postDelayed(() -> promptUpdate(rel), 350);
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
            if (rel.usable()) promptUpdate(rel);
            else checkUpdatesManual();
        } else if (st == Updater.State.DOWNLOADING
                || st == Updater.State.CHECKING) {
            toast(Updater.stateMessage());
        } else {
            checkUpdatesManual();
        }
    }

    void installPendingUpdate() {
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
        if (isFinishing() || rel == null) return;
        if (updatePromptShownFor == rel.versionCode
                && Updater.state() == Updater.State.AVAILABLE) {
            // Already prompted this session; Settings button reopens it
            // only through an explicit tap, handled by resetting below.
        }
        updatePromptShownFor = rel.versionCode;
        android.app.Dialog dialog = new android.app.Dialog(this);
        LinearLayout card = Ui.card(this, palette);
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
            showMain("Settings");
            Updater.downloadUpdate(this, rel, updateCallback(true));
        }));
        card.addView(Ui.spacer(this, 10));
        LinearLayout laterRow = Ui.row(this);
        laterRow.setGravity(Gravity.CENTER);
        laterRow.addView(Ui.tonalButton(this, palette, "Later", v -> {
            updatePromptShownFor = -1;
            dialog.dismiss();
        }));
        card.addView(laterRow);
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.9),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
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
        switch (Updater.state()) {
            case READY:
                updateActionBtn.setText("Install update "
                    + Updater.stateVersion());
                break;
            case AVAILABLE:
                updateActionBtn.setText("Update " + Updater.stateVersion()
                    + " available");
                break;
            case DOWNLOADING:
                updateActionBtn.setText("Downloading... "
                    + Math.max(0, Updater.statePercent()) + "%");
                break;
            case CHECKING:
                updateActionBtn.setText("Checking...");
                break;
            default:
                updateActionBtn.setText("Check for updates");
        }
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
            }
            @Override public void onUpdateAvailable(UpdateLogic.Release rel) {
                main.post(() -> {
                    setUpdateStatus("Update " + rel.versionName
                        + " is available.");
                    if (manual || updatePromptShownFor != rel.versionCode) {
                        promptUpdate(rel);
                    }
                });
            }
            @Override public void onReadyToInstall(File apk, String v) {
                main.post(() -> {
                    pendingInstallFile = apk;
                    pendingInstallVersion = v;
                    setUpdateStatus("Update " + v
                        + " downloaded and verified. Ready to install.");
                    if (manual) {
                        toast("Update " + v + " ready. Tap Install update.");
                    } else if (!"Settings".equals(currentTab)) {
                        toast("Zyro update " + v
                            + " ready. Open Settings to install.");
                    }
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
                    if (manual) toast(message);
                });
            }
        };
    }

    /** Async thumbnail into an ImageView with gradient placeholder. */
    ImageView thumbView(Uri uri, int widthDp, int heightDp) {
        ImageView iv = new ImageView(this);
        iv.setBackground(Ui.gradient(this, 14));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(Ui.lp(Ui.dp(this, widthDp), Ui.dp(this, heightDp)));
        thumbExecutor.execute(() -> {
            Bitmap bmp = Store.thumbnail(this, uri);
            if (bmp != null) main.post(() -> iv.setImageBitmap(bmp));
        });
        return iv;
    }
}
