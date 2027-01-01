package com.zyro.compress;

import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Step 27 Activity screen. One place for every job:
 * Running, Waiting, Failed and Done sections with a tool
 * filter, the real signed saved-space total, retry /
 * cancel / open / share / clear history, the app-update
 * notice, and honest deleted-file rows. All counts,
 * totals and filtering come from ActivityRepository;
 * this screen only converts live state and renders.
 * Filter, paging and scroll survive rebuild and Back.
 */
final class ActivityScreen {
    private ActivityScreen() {}

    static final class State {
        String filter = "All";
        final int[] shown = {
            ActivityRepository.PAGE_SIZE,
            ActivityRepository.PAGE_SIZE,
            ActivityRepository.PAGE_SIZE,
            ActivityRepository.PAGE_SIZE};
        int scrollY;
        /** Probed done-file state by item key. */
        final Map<String, Integer> fileStates = new HashMap<>();
        boolean probing;
    }

    private static State retained;

    static State state() {
        if (retained == null) retained = new State();
        return retained;
    }

    // -------------------------------------------------- snapshot

    /** Live queue + history + update, one snapshot. */
    static ActivityRepository.Snapshot snapshot(MainActivity a) {
        State state = state();
        ActivityRepository.Item running = null;
        MainActivity.QueuedJob current = a.currentJob;
        if (current != null || a.jobRunning) {
            String title = current != null && current.info != null
                ? current.info.name : a.jobTitle;
            String tool = current != null
                ? current.toolLabel : a.jobTitle;
            running = new ActivityRepository.Item(
                ActivityRepository.RUNNING, tool, title,
                a.jobStatus, a.jobStartedMs,
                current != null && current.info != null
                    ? current.info.sizeBytes : 0,
                0, "", null, a.jobProgress, a.jobEtaMs,
                "running:" + (current == null ? title
                    : jobKey(current)));
        }
        List<ActivityRepository.Item> waiting = new ArrayList<>();
        synchronized (a.jobQueue) {
            for (MainActivity.QueuedJob q : a.jobQueue) {
                waiting.add(jobItem(
                    ActivityRepository.WAITING, q));
            }
        }
        List<ActivityRepository.Item> failed = new ArrayList<>();
        synchronized (a.failedJobs) {
            for (MainActivity.QueuedJob q : a.failedJobs) {
                failed.add(jobItem(
                    ActivityRepository.FAILED, q));
            }
        }
        List<ActivityRepository.Item> done = new ArrayList<>();
        for (Store.HistoryEntry e : HistoryStore.load(a)) {
            ActivityRepository.Item item =
                new ActivityRepository.Item(
                    ActivityRepository.DONE, e.tool, e.title,
                    e.note, e.timeMs, e.inputBytes,
                    e.outputBytes, e.outputUri, e.pass,
                    100, 0, "done:" + e.id + ":"
                        + (e.outputUri == null
                            ? "" : e.outputUri));
            Integer probed = state.fileStates.get(item.key);
            if (probed != null) item.fileState = probed;
            done.add(item);
        }
        String[] update = updateNotice(a);
        return ActivityRepository.build(running, waiting,
            failed, done, state.filter, a.queuePaused,
            a.queuePauseReason, update[0], update[1]);
    }

    private static String jobKey(MainActivity.QueuedJob q) {
        return (q.info == null || q.info.uri == null
                ? "" : q.info.uri.toString())
            + "|" + q.toolLabel + "|" + q.outputName
            + "|" + q.queuedAtMs;
    }

    private static ActivityRepository.Item jobItem(int section,
            MainActivity.QueuedJob q) {
        return new ActivityRepository.Item(section,
            q.toolLabel,
            q.info == null ? q.outputName : q.info.name,
            section == ActivityRepository.FAILED
                ? (q.error == null || q.error.isEmpty()
                    ? "Could not finish." : q.error)
                : "",
            q.queuedAtMs,
            q.info == null ? 0 : q.info.sizeBytes,
            0, "", null, 0, -1,
            (section == ActivityRepository.FAILED
                ? "failed:" : "waiting:") + jobKey(q));
    }

    /** Update notice: live banner first, then a found
     *  release that was not dismissed. Never invented. */
    private static String[] updateNotice(MainActivity a) {
        if (a.bannerKind != null && !a.bannerKind.isEmpty()
                && a.updateBannerTitle != null) {
            String title = a.updateBannerTitle.getText()
                .toString().trim();
            String body = a.updateBannerBody == null ? ""
                : a.updateBannerBody.getText().toString().trim();
            if (!title.isEmpty()) return new String[]{title, body};
        }
        try {
            UpdateLogic.Release rel = Updater.pendingRelease(a);
            if (rel.usable()
                    && rel.versionCode
                        > Updater.currentVersionCode(a)
                    && !Updater.isDismissed(a, rel.versionCode)) {
                return new String[]{
                    "Update available: v" + rel.versionName,
                    "Open Settings to update. Your files and "
                        + "history stay as they are."};
            }
        } catch (Exception ignored) {}
        return new String[]{"", ""};
    }

    // -------------------------------------------------- screen

    static View view(MainActivity a) {
        State state = state();
        ActivityRepository.Snapshot snap = snapshot(a);
        state.filter = snap.filter;

        LinearLayout page = Ui.column(a);
        LinearLayout col = Screens.padded(a, Ui.column(a));
        ScrollView scroll = a.scroll(col);
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        String headline = !snap.running.isEmpty()
                ? "In progress"
            : snap.queuePaused && !snap.waiting.isEmpty()
                ? "Paused"
            : !snap.failed.isEmpty() ? "Needs attention"
            : snap.total() > 0 || snap.hasUpdate()
                ? "All clear" : "Nothing yet";
        col.addView(Screens.compactHead(a, "ACTIVITY",
            headline, null));

        // Saved total + counts, measured and signed.
        LinearLayout summary = Ui.card(a, a.palette);
        summary.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        List<ActivityRepository.Item> allDone = allDone(a);
        summary.addView(Ui.text(a,
            ActivityRepository.savedTotalLabel(allDone),
            16, a.palette.text, true));
        summary.addView(Ui.spacer(a, 4));
        summary.addView(Ui.text(a,
            ("All".equals(snap.filter) ? ""
                : "Showing " + snap.filter + ": ")
                + snap.running.size() + " running \u00b7 "
                + snap.waiting.size() + " waiting \u00b7 "
                + snap.failed.size() + " failed \u00b7 "
                + snap.done.size() + " done",
            12.5f, a.palette.muted, false));
        col.addView(summary);
        col.addView(Ui.spacer(a, 14));

        if (snap.hasUpdate()) {
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 14));
            card.addView(Ui.text(a, snap.updateTitle, 15,
                a.palette.text, true));
            if (!snap.updateBody.isEmpty()) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, snap.updateBody, 12.5f,
                    a.palette.muted, false));
            }
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Open update in Settings",
                v -> a.showMain("Settings")));
            card.setContentDescription(
                "App update. " + snap.updateTitle);
            col.addView(card);
            col.addView(Ui.spacer(a, 14));
        }

        if (snap.queuePaused && !snap.waiting.isEmpty()) {
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 14));
            card.addView(Ui.text(a, "Queue paused", 15,
                a.palette.text, true));
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                snap.pauseReason.isEmpty()
                    ? "Waiting jobs start when you resume."
                    : snap.pauseReason,
                12.5f, a.palette.muted, false));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.primaryButton(a, "Resume queue",
                v -> {
                    a.setQueuePaused(false, "");
                    a.showMain("Activity", true);
                }));
            col.addView(card);
            col.addView(Ui.spacer(a, 14));
        }

        // Tool filter: only tools that really appear.
        if (snap.tools.size() > 1) {
            HorizontalScrollView strip =
                new HorizontalScrollView(a);
            strip.setHorizontalScrollBarEnabled(false);
            strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout chips = Ui.row(a);
            for (String tool : snap.tools) {
                int count = "All".equals(tool)
                    ? snap.total()
                    : snap.toolCounts.containsKey(tool)
                        ? snap.toolCounts.get(tool) : 0;
                TextView chip = Ui.chip(a, a.palette,
                    tool + " " + count,
                    tool.equals(snap.filter), v -> {
                        state.filter = tool;
                        for (int i = 0; i < state.shown.length;
                                i++) {
                            state.shown[i] =
                                ActivityRepository.PAGE_SIZE;
                        }
                        state.scrollY = 0;
                        a.showMain("Activity", true);
                    });
                chip.setLayoutParams(new LinearLayout
                    .LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                chip.setContentDescription(tool + ", " + count
                    + " jobs"
                    + (tool.equals(snap.filter)
                        ? ", selected" : ""));
                chips.addView(chip);
            }
            strip.addView(chips);
            col.addView(strip);
            col.addView(Ui.spacer(a, 6));
        }

        if (snap.total() == 0 && !snap.hasUpdate()) {
            LinearLayout card = Ui.card(a, a.palette);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile2(a, a.palette,
                "activity", 52));
            card.addView(iconRow);
            card.addView(Ui.spacer(a, 14));
            TextView t = Ui.text(a, "No jobs yet", 17,
                a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            card.addView(t);
            card.addView(Ui.spacer(a, 6));
            TextView sub = Ui.text(a,
                "Running, waiting, failed and finished jobs "
                    + "from every tool show here, with live "
                    + "progress and time left (estimate).",
                12.5f, a.palette.muted, false);
            sub.setGravity(Gravity.CENTER);
            card.addView(sub);
            card.addView(Ui.spacer(a, 16));
            card.addView(Ui.primaryButton(a,
                "Compress a video",
                v -> Screens.quickPick(a)));
            col.addView(card);
        } else if (snap.total() == 0) {
            col.addView(Ui.text(a,
                "No jobs for " + snap.filter + ".",
                13, a.palette.muted, false));
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Clear filter", v -> {
                    state.filter = "All";
                    state.scrollY = 0;
                    a.showMain("Activity", true);
                }));
        }

        addRunning(a, col, snap);
        addWaiting(a, col, snap);
        addFailed(a, col, snap);
        addDone(a, col, snap);

        page.addView(scroll);
        if (state.scrollY > 0) {
            int y = state.scrollY;
            scroll.post(() -> scroll.scrollTo(0, y));
        }
        probeDoneFiles(a, snap);
        return page;
    }

    private static List<ActivityRepository.Item> allDone(
            MainActivity a) {
        List<ActivityRepository.Item> done = new ArrayList<>();
        for (Store.HistoryEntry e : HistoryStore.load(a)) {
            done.add(new ActivityRepository.Item(
                ActivityRepository.DONE, e.tool, e.title,
                e.note, e.timeMs, e.inputBytes, e.outputBytes,
                e.outputUri, e.pass, 100, 0, "done:" + e.id));
        }
        return done;
    }

    private static void sectionHead(MainActivity a,
            LinearLayout col, int section, int count) {
        col.addView(Ui.sectionLabel(a, a.palette,
            ActivityRepository.sectionTitle(section, count)));
    }

    private static void showMore(MainActivity a,
            LinearLayout col, int section,
            List<ActivityRepository.Item> items) {
        State state = state();
        if (!ActivityRepository.hasMore(items,
                state.shown[section])) {
            return;
        }
        int left = items.size() - state.shown[section];
        col.addView(Ui.tonalButtonFull(a, a.palette,
            "Show more (" + left + " more)", v -> {
                state.shown[section] =
                    ActivityRepository.nextShown(
                        state.shown[section], items.size());
                a.showMain("Activity", true);
            }));
        col.addView(Ui.spacer(a, 10));
    }

    private static LinearLayout rowCard(MainActivity a,
            String title, String meta, String meta2) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        TextView name = Ui.text(a, title, 13.5f,
            a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils
            .TruncateAt.END);
        card.addView(name);
        if (meta != null && !meta.isEmpty()) {
            card.addView(Ui.spacer(a, 3));
            TextView m = Ui.text(a, meta, 12,
                a.palette.muted, false);
            m.setSingleLine(true);
            m.setEllipsize(android.text.TextUtils
                .TruncateAt.END);
            card.addView(m);
        }
        if (meta2 != null && !meta2.isEmpty()) {
            card.addView(Ui.spacer(a, 3));
            TextView m2 = Ui.text(a, meta2, 12,
                a.palette.muted, false);
            m2.setMaxLines(2);
            m2.setEllipsize(android.text.TextUtils
                .TruncateAt.END);
            card.addView(m2);
        }
        return card;
    }

    private static void addRunning(MainActivity a,
            LinearLayout col,
            ActivityRepository.Snapshot snap) {
        if (snap.running.isEmpty()) return;
        sectionHead(a, col, ActivityRepository.RUNNING,
            snap.running.size());
        // Live card paints progress in place; its ETA line
        // is labelled an estimate in Logic.jobTimeLabel.
        col.addView(Screens.jobCard(a,
            () -> a.showMain("Activity", true)));
        col.addView(Ui.spacer(a, 10));
        if (!snap.waiting.isEmpty() && !snap.queuePaused) {
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Pause after this job", v -> {
                    a.setQueuePaused(true,
                        "Paused. The current job finishes, "
                            + "the next one waits.");
                    a.showMain("Activity", true);
                }));
            col.addView(Ui.spacer(a, 10));
        }
    }

    private static void addWaiting(MainActivity a,
            LinearLayout col,
            ActivityRepository.Snapshot snap) {
        if (snap.waiting.isEmpty()) return;
        State state = state();
        sectionHead(a, col, ActivityRepository.WAITING,
            snap.waiting.size());
        List<MainActivity.QueuedJob> queue;
        synchronized (a.jobQueue) {
            queue = new ArrayList<>(a.jobQueue);
        }
        List<ActivityRepository.Item> page =
            ActivityRepository.page(snap.waiting,
                state.shown[ActivityRepository.WAITING]);
        for (ActivityRepository.Item item : page) {
            int index = 0;
            for (int i = 0; i < queue.size(); i++) {
                if (jobKey(queue.get(i)).equals(item.key)) {
                    index = i;
                    break;
                }
            }
            LinearLayout card = rowCard(a, item.title,
                item.tool + " \u00b7 "
                    + ActivityRepository.waitingLine(item,
                        index, snap.queuePaused),
                index == 0 && a.jobEtaMs >= 0
                    ? "Starts in about "
                        + Logic.playerTime(a.jobEtaMs)
                        + " (estimate)"
                    : "");
            card.addView(Ui.spacer(a, 10));
            TextView cancel = Ui.tonalButton(a, a.palette,
                "Cancel this job", v -> {
                    MainActivity.QueuedJob q =
                        findJob(queue, item);
                    if (q != null) a.removeQueuedJob(q);
                    a.showMain("Activity", true);
                });
            cancel.setTextColor(Ui.ERROR);
            cancel.setLayoutParams(new LinearLayout
                .LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, Ui.TOUCH_MIN)));
            card.addView(cancel);
            card.setContentDescription(item.title + ", "
                + item.tool + ", waiting");
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        showMore(a, col, ActivityRepository.WAITING,
            snap.waiting);
        col.addView(Ui.tonalButtonFull(a, a.palette,
            "Cancel all jobs", v ->
                Screens.confirmDialog(a, "Cancel all jobs?",
                    "The running job stops and every waiting "
                        + "job is cancelled. Finished jobs "
                        + "and your files stay untouched.",
                    "Cancel all", () -> {
                        a.cancelAllJobs();
                        a.showMain("Activity", true);
                    })));
        col.addView(Ui.spacer(a, 10));
    }

    private static void addFailed(MainActivity a,
            LinearLayout col,
            ActivityRepository.Snapshot snap) {
        if (snap.failed.isEmpty()) return;
        State state = state();
        sectionHead(a, col, ActivityRepository.FAILED,
            snap.failed.size());
        List<MainActivity.QueuedJob> failed;
        synchronized (a.failedJobs) {
            failed = new ArrayList<>(a.failedJobs);
        }
        List<ActivityRepository.Item> page =
            ActivityRepository.page(snap.failed,
                state.shown[ActivityRepository.FAILED]);
        for (ActivityRepository.Item item : page) {
            LinearLayout card = rowCard(a, item.title,
                item.tool, item.detail);
            card.addView(Ui.spacer(a, 12));
            LinearLayout actions = Ui.row(a);
            TextView retry = Ui.primaryButton(a, "Retry",
                v -> {
                    MainActivity.QueuedJob q =
                        findJob(failed, item);
                    if (q != null) a.retryFailedJob(q);
                    a.showMain("Activity", true);
                });
            retry.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP),
                    1f));
            actions.addView(retry);
            actions.addView(Ui.hSpacer(a, 12));
            TextView dismiss = Ui.tonalButton(a, a.palette,
                "Dismiss", v -> {
                    MainActivity.QueuedJob q =
                        findJob(failed, item);
                    if (q != null) a.dismissFailedJob(q);
                    a.showMain("Activity", true);
                });
            dismiss.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP),
                    1f));
            actions.addView(dismiss);
            card.addView(actions);
            card.setContentDescription(item.title + ", "
                + item.tool + ", failed. " + item.detail);
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        showMore(a, col, ActivityRepository.FAILED,
            snap.failed);
        if (snap.failed.size() > 1) {
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Retry all failed", v -> {
                    List<MainActivity.QueuedJob> retry =
                        new ArrayList<>();
                    synchronized (a.failedJobs) {
                        retry.addAll(a.failedJobs);
                    }
                    for (MainActivity.QueuedJob q : retry) {
                        a.retryFailedJob(q);
                    }
                    a.showMain("Activity", true);
                }));
            col.addView(Ui.spacer(a, 10));
        }
    }

    private static MainActivity.QueuedJob findJob(
            List<MainActivity.QueuedJob> jobs,
            ActivityRepository.Item item) {
        for (MainActivity.QueuedJob q : jobs) {
            if (item.key.endsWith(jobKey(q))) return q;
        }
        return null;
    }

    private static void addDone(MainActivity a,
            LinearLayout col,
            ActivityRepository.Snapshot snap) {
        if (snap.done.isEmpty()) return;
        State state = state();
        sectionHead(a, col, ActivityRepository.DONE,
            snap.done.size());
        List<Store.HistoryEntry> history =
            HistoryStore.load(a);
        List<ActivityRepository.Item> page =
            ActivityRepository.page(snap.done,
                state.shown[ActivityRepository.DONE]);
        for (ActivityRepository.Item item : page) {
            boolean missing = item.fileState
                == ActivityRepository.FILE_MISSING;
            String when = item.timeMs > 0
                ? new SimpleDateFormat("d MMM, h:mm a",
                    Locale.US).format(new Date(item.timeMs))
                : "";
            LinearLayout card = rowCard(a, item.title,
                item.tool + " \u00b7 "
                    + ActivityRepository.doneSizeLine(item)
                    + (when.isEmpty() ? "" : " \u00b7 " + when),
                missing
                    ? ActivityRepository.missingLine(item)
                    : item.detail);
            if (item.pass != null && !missing) {
                card.addView(Ui.spacer(a, 8));
                LinearLayout badgeRow = Ui.row(a);
                badgeRow.addView(Ui.passBadge(a, a.palette,
                    item.pass));
                card.addView(badgeRow);
            }
            card.addView(Ui.spacer(a, 12));
            LinearLayout actions = Ui.row(a);
            if (missing) {
                TextView remove = Ui.tonalButton(a, a.palette,
                    "Remove from history", v -> {
                        removeHistory(a, item);
                        a.toast("Removed from history. "
                            + "No file was deleted.");
                        a.showMain("Activity", true);
                    });
                remove.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                actions.addView(remove);
            } else {
                TextView open = Ui.primaryButton(a, "Open",
                    v -> openDone(a, history, item));
                open.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        Ui.dp(a,
                            Logic.DIALOG_BUTTON_HEIGHT_DP),
                        1f));
                actions.addView(open);
                actions.addView(Ui.hSpacer(a, 12));
                TextView share = Ui.tonalButton(a, a.palette,
                    "Share", v -> shareDone(a, item));
                share.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        Ui.dp(a,
                            Logic.DIALOG_BUTTON_HEIGHT_DP),
                        1f));
                actions.addView(share);
            }
            card.addView(actions);
            card.setContentDescription(item.title + ", "
                + item.tool + ", done"
                + (missing ? ". File deleted or moved" : ""));
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        showMore(a, col, ActivityRepository.DONE, snap.done);
        TextView clear = Ui.tonalButtonFull(a, a.palette,
            "Clear history", v ->
                Screens.confirmDialog(a, "Clear history?",
                    "Finished-job history clears here and in "
                        + "Output Folder. Your files stay "
                        + "exactly where they are; nothing is "
                        + "deleted. Running, waiting and "
                        + "failed jobs are not touched.",
                    "Clear history", () -> {
                        HistoryStore.save(a, new ArrayList<>());
                        state.fileStates.clear();
                        a.toast("History cleared. "
                            + "Files were not deleted.");
                        a.showMain("Activity", true);
                    }));
        clear.setTextColor(Ui.ERROR);
        col.addView(clear);
        col.addView(Ui.spacer(a, 10));
    }

    private static Store.HistoryEntry findEntry(
            List<Store.HistoryEntry> history,
            ActivityRepository.Item item) {
        for (Store.HistoryEntry e : history) {
            String key = "done:" + e.id + ":"
                + (e.outputUri == null ? "" : e.outputUri);
            if (key.equals(item.key)) return e;
        }
        return null;
    }

    private static void removeHistory(MainActivity a,
            ActivityRepository.Item item) {
        List<Store.HistoryEntry> history =
            HistoryStore.load(a);
        Store.HistoryEntry entry = findEntry(history, item);
        if (entry != null) {
            history.remove(entry);
            HistoryStore.save(a, history);
        }
        state().fileStates.remove(item.key);
    }

    /** Finished items open in the right player/viewer:
     *  the same Output Folder route, audio queue included. */
    private static void openDone(MainActivity a,
            List<Store.HistoryEntry> history,
            ActivityRepository.Item item) {
        Store.HistoryEntry entry = findEntry(history, item);
        if (entry == null || entry.outputUri == null
                || entry.outputUri.isEmpty()) {
            a.toast("That finished file is not available.");
            return;
        }
        if (Screens.openOutputGallery(a, history, entry,
                () -> a.showMain("Activity", true))) {
            return;
        }
        // Unknown type: hand it to the system with the
        // real mime, never a guessed video label.
        try {
            Uri uri = Uri.parse(entry.outputUri);
            String mime = a.getContentResolver().getType(uri);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri,
                mime == null ? "*/*" : mime);
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(intent);
        } catch (Exception e) {
            markMissing(a, item);
            a.toast("File deleted or moved: " + item.title);
            a.showMain("Activity", true);
        }
    }

    private static void shareDone(MainActivity a,
            ActivityRepository.Item item) {
        if (item.outputUri.isEmpty()) {
            a.toast("That finished file is not available.");
            return;
        }
        try {
            Uri uri = Uri.parse(item.outputUri);
            String mime = a.getContentResolver().getType(uri);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mime == null ? "*/*" : mime);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.setClipData(android.content.ClipData
                .newRawUri("file", uri));
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(intent,
                "Share"));
        } catch (Exception e) {
            markMissing(a, item);
            a.toast("Could not share that file. "
                + "It may have been deleted or moved.");
            a.showMain("Activity", true);
        }
    }

    private static void markMissing(MainActivity a,
            ActivityRepository.Item item) {
        state().fileStates.put(item.key,
            ActivityRepository.FILE_MISSING);
    }

    /**
     * Deleted-output probe for the visible Done page only,
     * in the background, cached by item key. A permission
     * refusal is unknown, never "deleted".
     */
    private static void probeDoneFiles(MainActivity a,
            ActivityRepository.Snapshot snap) {
        State state = state();
        if (state.probing) return;
        List<ActivityRepository.Item> page =
            ActivityRepository.page(snap.done,
                state.shown[ActivityRepository.DONE]);
        List<ActivityRepository.Item> todo = new ArrayList<>();
        for (ActivityRepository.Item item : page) {
            Integer known = state.fileStates.get(item.key);
            if (!item.outputUri.isEmpty()
                    && (known == null || known.intValue()
                        != ActivityRepository.FILE_EXISTS)) {
                // Re-check missing too: a restored file
                // heals instead of staying deleted forever.
                todo.add(item);
            }
        }
        if (todo.isEmpty()) return;
        state.probing = true;
        a.thumbExecutor.execute(() -> {
            boolean changed = false;
            for (ActivityRepository.Item item : todo) {
                int probed = probeOne(a, item.outputUri);
                Integer old = state.fileStates.put(
                    item.key, probed);
                if (old == null || old.intValue() != probed) {
                    changed = true;
                }
            }
            state.probing = false;
            if (changed) {
                a.runOnUiThread(() -> {
                    if ("Activity".equals(a.currentTab)) {
                        a.showMain("Activity", true);
                    }
                });
            }
        });
    }

    private static int probeOne(MainActivity a, String uriText) {
        try {
            Uri uri = Uri.parse(uriText);
            if ("file".equals(uri.getScheme())) {
                String path = uri.getPath();
                return path != null && new File(path).exists()
                    ? ActivityRepository.FILE_EXISTS
                    : ActivityRepository.FILE_MISSING;
            }
            try (android.database.Cursor cursor =
                    a.getContentResolver().query(uri,
                        new String[]{"_id"}, null, null, null)) {
                if (cursor == null) {
                    return ActivityRepository.FILE_UNKNOWN;
                }
                return cursor.moveToFirst()
                    ? ActivityRepository.FILE_EXISTS
                    : ActivityRepository.FILE_MISSING;
            }
        } catch (SecurityException e) {
            return ActivityRepository.FILE_UNKNOWN;
        } catch (Exception e) {
            return ActivityRepository.FILE_MISSING;
        }
    }
}
