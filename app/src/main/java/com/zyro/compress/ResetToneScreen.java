package com.zyro.compress;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * Step 21 Reset Tone screen: one card per type
 * (Ringtone / Notification / Alarm) with the current
 * tone, the previous tone and the full saved history
 * by name and time. Every tone can be played before
 * restoring, every restore asks first and is claimed
 * only on phone read-back, a deleted old file is
 * named with the system default offered instead, and
 * Restore all counts only verified restores. The
 * permission is explained before Settings is ever
 * opened; playing never needs it. Files are never
 * deleted here: removing a history record removes
 * only the record, after confirmation. Back keeps
 * scroll and the last result; reopening reads the
 * phone fresh and never auto-plays or auto-restores.
 */
final class ResetToneScreen {
    private ResetToneScreen() {}

    static final class State {
        List<ToneRestoreEngine.Snapshot> snapshots;
        boolean loading;
        int generation;
        int scrollY;
        String note;
        boolean busy;
        String playingKey;
        final boolean[] expanded = new boolean[3];
        int seedType;
    }

    private static State retained;
    private static MediaPlayer player;
    private static final Object PLAY_OWNER =
        "resetTonePreview";
    private static final Handler HANDLER =
        new Handler(Looper.getMainLooper());
    private static Runnable capStop;

    static void show(MainActivity a) {
        show(a, Logic.TONE_SAVE_ONLY);
    }

    static void show(MainActivity a, int seedType) {
        stopPlay();
        if (retained == null) retained = new State();
        State state = retained;
        state.seedType = Logic.clampToneType(seedType);
        if (state.seedType != Logic.TONE_SAVE_ONLY) {
            state.expanded[typeIndex(state.seedType)] = true;
        }
        build(a, state);
        reload(a, state);
    }

    private static int typeIndex(int type) {
        return type == Logic.TONE_NOTIFICATION ? 1
            : type == Logic.TONE_ALARM ? 2 : 0;
    }

    private static void rebuild(MainActivity a,
            State state) {
        a.markRefresh();
        build(a, state);
    }

    private static void reload(MainActivity a,
            State state) {
        int generation = ++state.generation;
        state.loading = true;
        a.thumbExecutor.execute(() -> {
            List<ToneRestoreEngine.Snapshot> fresh =
                ToneRestoreEngine.snapshots(a);
            a.main.post(() -> {
                if (retained != state
                        || generation != state.generation) {
                    return;
                }
                state.loading = false;
                state.snapshots = fresh;
                rebuild(a, state);
            });
        });
    }

    private static TextView sectionLabel(MainActivity a,
            String text) {
        TextView label = Ui.text(a, text, 14.5f,
            a.palette.text, true);
        label.setPadding(0, 0, 0, Ui.dp(a, 8));
        label.setAccessibilityHeading(true);
        return label;
    }

    private static void build(MainActivity a,
            State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Reset Tone", () -> {
            stopPlay();
            state.playingKey = null;
            a.goBack();
        }));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        col.addView(Ui.text(a,
            "Bring back the tone you had before Zyro, "
                + "for ringtone, notification and alarm. "
                + "Play any tone first. Files are never "
                + "deleted here.",
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 14));

        if (!ToneRestoreEngine.canSetTone(a)) {
            permissionCard(a, col, state);
        }
        if (state.note != null) {
            LinearLayout note = Ui.card(a, a.palette);
            TextView noteText = Ui.text(a, state.note,
                12.5f, a.palette.text, false);
            noteText.setAccessibilityLiveRegion(
                View.ACCESSIBILITY_LIVE_REGION_POLITE);
            note.addView(noteText);
            col.addView(note);
            col.addView(Ui.spacer(a, 14));
        }
        if (state.snapshots == null) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a,
                "Reading your tones...",
                13.5f, a.palette.muted, false));
            col.addView(card);
        } else {
            boolean anyHistory = false;
            for (ToneRestoreEngine.Snapshot s
                    : state.snapshots) {
                if (s.hasHistory()) anyHistory = true;
                typeCard(a, col, state, s);
            }
            if (!anyHistory) {
                emptyCard(a, col, state);
            }
        }
        col.addView(Ui.spacer(a, 8));
        col.addView(Ui.text(a,
            "Restoring moves the current tone into "
                + "history, so you can undo. A tone is "
                + "called restored only after the phone "
                + "confirms it.",
            12, a.palette.muted, false));

        page.addView(scroll);
        View bar = restoreAllBar(a, state);
        if (bar != null) page.addView(bar);
        a.enterSubScreen("ResetTone",
            () -> {
                build(a, state);
                reload(a, state);
            });
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0,
            state.scrollY));
    }

    // ------------------------------------------------ cards

    private static void permissionCard(MainActivity a,
            LinearLayout col, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            "One permission needed"));
        card.addView(Ui.text(a,
            "Android needs \"Modify system settings\" so "
                + "Zyro can change your tones. Playing a "
                + "tone here needs no permission, and "
                + "nothing changes until you tap Restore "
                + "and confirm.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        TextView allow = Ui.tonalButton(a, a.palette,
            "Allow in Settings", v -> {
                try {
                    a.startActivity(
                        NewTools.writeSettingsIntent(a));
                    a.toast("Allow Zyro Compress, then "
                        + "come back and tap Restore.");
                } catch (Exception e) {
                    a.toast("Could not open Settings on "
                        + "this phone.");
                }
            });
        allow.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(allow);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void emptyCard(MainActivity a,
            LinearLayout col, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(sectionLabel(a,
            "Nothing saved yet"));
        card.addView(Ui.text(a,
            "Zyro has not changed any tone yet, so there "
                + "is no previous tone to bring back. "
                + "Set one in Ringtone and the tone it "
                + "replaces will be saved here.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        TextView open = Ui.tonalButton(a, a.palette,
            "Open Ringtone", v -> {
                stopPlay();
                state.playingKey = null;
                Screens.openRingtone(a);
            });
        open.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(open);
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static void typeCard(MainActivity a,
            LinearLayout col, State state,
            ToneRestoreEngine.Snapshot s) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(a,
            Logic.toneTypeLabel(s.type), 16,
            a.palette.text, true);
        title.setAccessibilityHeading(true);
        title.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);
        String status = s.restoreTarget == null
            ? s.hasHistory() ? "Already restored"
                : "Nothing saved"
            : "Previous saved";
        head.addView(Ui.text(a, status, 12,
            a.palette.muted, false));
        card.addView(head);
        card.addView(Ui.spacer(a, 10));

        // Now
        card.addView(Ui.text(a, "Now", 12,
            a.palette.muted, true));
        card.addView(Ui.spacer(a, 4));
        card.addView(toneRow(a, state, s.type,
            s.currentUri, s.currentName,
            s.currentSilent()
                ? "Silent. Nothing to play."
                : s.currentExists
                    ? "Current " + Logic.toneTypeLabel(s.type)
                        .toLowerCase(Locale.US) + "."
                    : "This file is missing on your phone. "
                        + "Restore a previous tone below.",
            s.currentExists && !s.currentSilent()));
        card.addView(Ui.spacer(a, 12));

        // Previous
        card.addView(Ui.text(a, "Previous", 12,
            a.palette.muted, true));
        card.addView(Ui.spacer(a, 4));
        ToneRestoreEngine.Entry target = s.restoreTarget;
        if (target == null) {
            card.addView(Ui.text(a, s.hasHistory()
                    ? "The saved tone is already your "
                        + Logic.toneTypeLabel(s.type)
                            .toLowerCase(Locale.US) + "."
                    : "No previous tone saved by Zyro yet.",
                12.5f, a.palette.muted, false));
        } else {
            card.addView(toneRow(a, state, s.type,
                target.uri, target.displayName(),
                Logic.toneSourceLabel(target.source)
                    + " - " + Logic.toneHistoryTimeLabel(
                        target.timeMs,
                        System.currentTimeMillis())
                    + (target.exists ? ""
                        : ". This file is missing on "
                            + "your phone."),
                target.exists && !target.silent()));
            card.addView(Ui.spacer(a, 10));
            if (state.busy) {
                card.addView(Ui.primaryButtonDisabled(a,
                    a.palette, "Restoring..."));
            } else if (!target.exists
                    && !target.silent()) {
                card.addView(Ui.primaryButtonDisabled(a,
                    a.palette, "Restore previous"));
                card.addView(Ui.spacer(a, 8));
                card.addView(missingActions(a, state, s,
                    target));
            } else {
                card.addView(Ui.primaryButton(a,
                    "Restore previous",
                    v -> confirmRestore(a, state, s,
                        target)));
            }
        }

        // History
        if (s.history.size() > 1
                || (s.history.size() == 1
                    && target == null)) {
            card.addView(Ui.spacer(a, 14));
            card.addView(Ui.text(a, "History", 12,
                a.palette.muted, true));
            int index = typeIndex(s.type);
            int limit = state.expanded[index]
                ? s.history.size()
                : Math.min(5, s.history.size());
            for (int i = 0; i < limit; i++) {
                ToneRestoreEngine.Entry e =
                    s.history.get(i);
                card.addView(Ui.spacer(a, 8));
                card.addView(historyRow(a, state, s, e));
            }
            if (s.history.size() > 5) {
                card.addView(Ui.spacer(a, 8));
                TextView more = Ui.tonalButton(a,
                    a.palette,
                    state.expanded[index]
                        ? "Show less history"
                        : "Show all " + s.history.size()
                            + " saved tones",
                    v -> {
                        state.expanded[index] =
                            !state.expanded[index];
                        rebuild(a, state);
                    });
                more.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                card.addView(more);
            }
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));
    }

    private static View toneRow(MainActivity a,
            State state, int type, String uri,
            String name, String detail, boolean playable) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        LinearLayout text = Ui.column(a);
        TextView nameView = Ui.text(a, name, 15,
            a.palette.text, false);
        nameView.setMaxLines(2);
        text.addView(nameView);
        text.addView(Ui.text(a, detail, 12,
            a.palette.muted, false));
        text.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);
        if (playable) {
            row.addView(playButton(a, state, type, uri,
                name));
        }
        return row;
    }

    private static View historyRow(MainActivity a,
            State state, ToneRestoreEngine.Snapshot s,
            ToneRestoreEngine.Entry e) {
        LinearLayout box = Ui.column(a);
        String detail = Logic.toneSourceLabel(e.source)
            + " - " + Logic.toneHistoryTimeLabel(e.timeMs,
                System.currentTimeMillis())
            + (e.isCurrent ? ". Current tone." : "")
            + (!e.exists && !e.silent()
                ? ". File missing." : "");
        box.addView(toneRow(a, state, s.type, e.uri,
            e.displayName(), detail,
            e.exists && !e.silent()));
        if (!e.isCurrent && !state.busy) {
            LinearLayout actions = Ui.row(a);
            if (e.exists || e.silent()) {
                TextView restore = Ui.tonalButton(a,
                    a.palette, "Restore",
                    v -> confirmRestore(a, state, s, e));
                restore.setContentDescription(
                    "Restore " + Logic.toneTypeLabel(s.type)
                        .toLowerCase(Locale.US) + ", "
                        + e.displayName());
                restore.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                actions.addView(restore);
                actions.addView(Ui.hSpacer(a, 8));
            } else {
                TextView fallback = Ui.tonalButton(a,
                    a.palette, "Use system default",
                    v -> confirmSystemDefault(a, state, s));
                fallback.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                actions.addView(fallback);
                actions.addView(Ui.hSpacer(a, 8));
            }
            TextView remove = Ui.tonalButton(a, a.palette,
                "Remove from history",
                v -> confirmRemove(a, state, s, e));
            remove.setContentDescription(
                "Remove from history, "
                    + e.displayName());
            remove.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    Ui.dp(a, Ui.TOUCH_MIN), 1f));
            actions.addView(remove);
            box.addView(Ui.spacer(a, 6));
            box.addView(actions);
        }
        return box;
    }

    private static View missingActions(MainActivity a,
            State state, ToneRestoreEngine.Snapshot s,
            ToneRestoreEngine.Entry target) {
        LinearLayout row = Ui.row(a);
        TextView fallback = Ui.tonalButton(a, a.palette,
            "Use system default",
            v -> confirmSystemDefault(a, state, s));
        fallback.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(fallback);
        row.addView(Ui.hSpacer(a, 8));
        TextView remove = Ui.tonalButton(a, a.palette,
            "Remove from history",
            v -> confirmRemove(a, state, s, target));
        remove.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                Ui.dp(a, Ui.TOUCH_MIN), 1f));
        row.addView(remove);
        return row;
    }

    private static View restoreAllBar(MainActivity a,
            State state) {
        if (state.snapshots == null) return null;
        int restorable = 0;
        for (ToneRestoreEngine.Snapshot s
                : state.snapshots) {
            if (s.restoreTarget != null
                    && (s.restoreTarget.exists
                        || s.restoreTarget.silent())) {
                restorable++;
            }
        }
        if (restorable < 2) return null;
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a,
            a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 10), Ui.dp(a, 10));
        TextView summary = Ui.text(a,
            restorable + " tones can go back", 13.5f,
            a.palette.text, true);
        summary.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        TextView button = Ui.text(a,
            state.busy ? "Restoring..." : "Restore all",
            14.5f, android.graphics.Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(Ui.solid(a, Ui.ACCENT_DEEP,
            999));
        button.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);
        button.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Ui.dp(a, 52)));
        Ui.ripple(button, a.palette, 999);
        button.setContentDescription("Restore all tones");
        if (!state.busy) {
            button.setOnClickListener(v -> {
                a.hapticTick(v);
                confirmRestoreAll(a, state);
            });
        }
        bar.addView(button);
        return bar;
    }

    // ------------------------------------------------ play

    private static View playButton(MainActivity a,
            State state, int type, String uri,
            String name) {
        String key = type + "|" + uri;
        boolean playing = key.equals(state.playingKey)
            && player != null;
        return Ui.iconAction(a, a.palette,
            playing ? "pause" : "play",
            (playing ? "Pause " : "Play ")
                + Logic.toneTypeLabel(type)
                    .toLowerCase(Locale.US) + ", " + name,
            Ui.ACCENT,
            v -> {
                if (playing) {
                    stopPlay();
                    state.playingKey = null;
                    rebuild(a, state);
                } else {
                    play(a, state, type, uri, name);
                }
            });
    }

    private static void play(MainActivity a, State state,
            int type, String uri, String name) {
        stopPlay();
        state.playingKey = type + "|" + uri;
        Ui.PlaybackGuard.register(PLAY_OWNER, () -> {
            stopPlay();
            state.playingKey = null;
            a.main.post(() -> {
                if (retained == state) rebuild(a, state);
            });
        });
        Ui.PlaybackGuard.claim(PLAY_OWNER);
        try {
            player = new MediaPlayer();
            int usage = type == Logic.TONE_ALARM
                ? AudioAttributes.USAGE_ALARM
                : type == Logic.TONE_NOTIFICATION
                    ? AudioAttributes.USAGE_NOTIFICATION
                    : AudioAttributes
                        .USAGE_NOTIFICATION_RINGTONE;
            player.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes
                        .CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(a, Uri.parse(uri));
            // Ringtone and alarm loop like the phone
            // plays them; notification plays once.
            player.setLooping(
                type != Logic.TONE_NOTIFICATION);
            player.setOnErrorListener((mp, what, extra) -> {
                stopPlay();
                state.playingKey = null;
                state.note = "\"" + name + "\" could not "
                    + "be played. The file may be missing "
                    + "or damaged.";
                rebuild(a, state);
                return true;
            });
            player.setOnCompletionListener(mp -> {
                stopPlay();
                state.playingKey = null;
                rebuild(a, state);
            });
            player.setOnPreparedListener(mp -> {
                if (mp == player) mp.start();
            });
            player.prepareAsync();
            // Preview cap: a long tone stops after
            // 30 seconds, stated in the note on play.
            capStop = () -> {
                if (player != null) {
                    stopPlay();
                    state.playingKey = null;
                    a.toast("Preview stopped after "
                        + "30 seconds.");
                    rebuild(a, state);
                }
            };
            HANDLER.postDelayed(capStop, 30_000);
        } catch (Exception e) {
            stopPlay();
            state.playingKey = null;
            state.note = "\"" + name + "\" could not be "
                + "played. The file may be missing or "
                + "damaged.";
        }
        rebuild(a, state);
    }

    private static void stopPlay() {
        if (capStop != null) {
            HANDLER.removeCallbacks(capStop);
            capStop = null;
        }
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); }
            catch (Exception ignored) {}
            player = null;
        }
    }

    // ------------------------------------------------ actions

    private static boolean permissionGate(
            MainActivity a, State state, String label) {
        if (ToneRestoreEngine.canSetTone(a)) return true;
        // Posted: the confirm sheet is still open while
        // its positive action runs, and one sheet at a
        // time would swallow this dialog.
        a.main.post(() -> Screens.confirmDialog(a,
            "One permission needed",
            "Android needs \"Modify system settings\" so "
                + "Zyro can change your " + label + ". "
                + "Nothing changes until you allow it "
                + "and confirm the restore.",
            "Allow in Settings", () -> {
                try {
                    a.startActivity(
                        NewTools.writeSettingsIntent(a));
                    a.toast("Allow Zyro Compress, then "
                        + "come back and tap Restore.");
                } catch (Exception e) {
                    a.toast("Could not open Settings on "
                        + "this phone.");
                }
            }));
        return false;
    }

    private static void confirmRestore(MainActivity a,
            State state, ToneRestoreEngine.Snapshot s,
            ToneRestoreEngine.Entry target) {
        if (state.busy) return;
        stopPlay();
        state.playingKey = null;
        String label = Logic.toneTypeLabel(s.type)
            .toLowerCase(Locale.US);
        rebuild(a, state);
        Screens.confirmDialog(a,
            "Restore " + label + "?",
            "Now: " + s.currentName + "\nAfter: "
                + target.displayName()
                + (target.silent()
                    ? ". Your " + label
                        + " will be silent." : "")
                + "\nYour current tone moves to history, "
                + "so you can undo. No file is deleted.",
            "Restore", () -> {
                if (!permissionGate(a, state, label)) {
                    rebuild(a, state);
                    return;
                }
                runRestore(a, state, () ->
                    new ToneRestoreEngine(a).restore(
                        s.type, target.uri,
                        target.displayName()));
            });
    }

    private static void confirmSystemDefault(
            MainActivity a, State state,
            ToneRestoreEngine.Snapshot s) {
        if (state.busy) return;
        stopPlay();
        state.playingKey = null;
        String label = Logic.toneTypeLabel(s.type)
            .toLowerCase(Locale.US);
        a.thumbExecutor.execute(() -> {
            String fallback =
                ToneRestoreEngine.systemDefaultName(a,
                    s.type);
            a.main.post(() -> {
                Screens.confirmDialog(a,
                    "Use system default?",
                    "Now: " + s.currentName + "\nAfter: "
                        + fallback + "\nYour current tone "
                        + "moves to history, so you can "
                        + "undo. No file is deleted.",
                    "Use system default", () -> {
                        if (!permissionGate(a, state,
                                label)) {
                            rebuild(a, state);
                            return;
                        }
                        runRestore(a, state, () ->
                            new ToneRestoreEngine(a)
                                .restoreSystemDefault(
                                    s.type));
                    });
            });
        });
    }

    private static void confirmRestoreAll(
            MainActivity a, State state) {
        if (state.busy || state.snapshots == null) return;
        stopPlay();
        state.playingKey = null;
        StringBuilder body = new StringBuilder();
        for (ToneRestoreEngine.Snapshot s
                : state.snapshots) {
            if (s.restoreTarget == null) continue;
            if (body.length() > 0) body.append('\n');
            body.append(Logic.toneTypeLabel(s.type))
                .append(": ").append(s.currentName)
                .append(" -> ")
                .append(s.restoreTarget.displayName());
            if (!s.restoreTarget.exists
                    && !s.restoreTarget.silent()) {
                body.append(" (file missing, will be "
                    + "skipped)");
            }
        }
        body.append("\nCurrent tones move to history, "
            + "so you can undo. No file is deleted.");
        rebuild(a, state);
        Screens.confirmDialog(a, "Restore all tones?",
            body.toString(), "Restore all", () -> {
            if (!permissionGate(a, state, "tones")) {
                rebuild(a, state);
                return;
            }
            List<ToneRestoreEngine.Snapshot> snaps =
                state.snapshots;
            state.busy = true;
            state.note = "Restoring...";
            rebuild(a, state);
            new Thread(() -> {
                List<ToneRestoreEngine.Result> results =
                    new ToneRestoreEngine(a)
                        .restoreAll(snaps);
                String summary =
                    ToneRestoreEngine.restoreAllSummary(
                        results);
                a.main.post(() -> {
                    state.busy = false;
                    state.note = summary;
                    a.toast(summary);
                    reload(a, state);
                    rebuild(a, state);
                });
            }).start();
        });
    }

    private interface RestoreCall {
        ToneRestoreEngine.Result run();
    }

    private static void runRestore(MainActivity a,
            State state, RestoreCall call) {
        state.busy = true;
        state.note = "Restoring...";
        rebuild(a, state);
        new Thread(() -> {
            ToneRestoreEngine.Result result = call.run();
            a.main.post(() -> {
                state.busy = false;
                state.note = result.message;
                a.toast(result.message);
                reload(a, state);
                rebuild(a, state);
            });
        }).start();
    }

    private static void confirmRemove(MainActivity a,
            State state, ToneRestoreEngine.Snapshot s,
            ToneRestoreEngine.Entry entry) {
        if (state.busy) return;
        stopPlay();
        state.playingKey = null;
        rebuild(a, state);
        Screens.confirmDialog(a,
            "Remove from history?",
            "\"" + entry.displayName() + "\" will be "
                + "forgotten by Zyro. The tone file "
                + "itself is not deleted or changed.",
            "Remove record", () -> {
                ToneRestoreEngine.removeFromHistory(a,
                    s.type, entry.uri);
                state.note = "Removed from history. "
                    + "The file was not touched.";
                reload(a, state);
                rebuild(a, state);
            });
    }
}
