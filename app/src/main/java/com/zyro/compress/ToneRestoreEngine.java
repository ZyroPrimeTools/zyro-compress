package com.zyro.compress;

import android.content.Context;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 21: Reset Tone's own high-level engine.
 *
 * History per type (Ringtone / Notification / Alarm),
 * newest first, in the same shared storage the
 * Ringtone tool writes: every Zyro set records the
 * tone it replaced and the tone it made, with name
 * and time, and a restore records the tone it
 * displaced, so undo is always possible and no entry
 * is ever deleted by restoring. Legacy single-slot
 * previous/ours records migrate into history with no
 * invented date. A restore is claimed only when
 * RingtoneManager.getActualDefaultRingtoneUri reads
 * back the exact Uri; a deleted old file is named
 * before anything is set and the phone default is
 * offered instead. Files are never changed or
 * deleted here: removing a history record removes
 * only the record, and only when the user asks.
 */
public final class ToneRestoreEngine
        implements ToolEngine<ToneRestoreEngine.Request,
            ToneRestoreEngine.Result> {

    /** One saved tone in history. uri "" is silent. */
    public static final class Entry {
        public final int type;
        public final String uri;
        public final String name;
        public final long timeMs;
        public final String source;
        public final boolean exists;
        public final boolean isCurrent;

        Entry(int type, String uri, String name,
                long timeMs, String source,
                boolean exists, boolean isCurrent) {
            this.type = type;
            this.uri = uri == null ? "" : uri;
            this.name = name == null ? "" : name;
            this.timeMs = Math.max(0, timeMs);
            this.source = source == null
                ? Logic.TONE_SRC_PREVIOUS : source;
            this.exists = exists;
            this.isCurrent = isCurrent;
        }

        public boolean silent() {
            return uri.isEmpty();
        }

        public String displayName() {
            if (silent()) return "None (silent)";
            return name.isEmpty() ? "Saved tone" : name;
        }
    }

    /** Everything one type card shows, read fresh. */
    public static final class Snapshot {
        public final int type;
        public final String currentUri;
        public final String currentName;
        public final boolean currentExists;
        public final List<Entry> history;
        /** Newest entry that is not already current. */
        public final Entry restoreTarget;

        Snapshot(int type, String currentUri,
                String currentName, boolean currentExists,
                List<Entry> history, Entry restoreTarget) {
            this.type = type;
            this.currentUri = currentUri == null
                ? "" : currentUri;
            this.currentName = currentName;
            this.currentExists = currentExists;
            this.history = history;
            this.restoreTarget = restoreTarget;
        }

        public boolean currentSilent() {
            return currentUri.isEmpty();
        }

        public boolean hasHistory() {
            return !history.isEmpty();
        }
    }

    public static final class Request {
        public final int type;
        /** Entry Uri to restore; "" is silent. */
        public final String targetUri;
        public final String targetName;
        public final boolean systemDefault;

        public Request(int type, String targetUri,
                String targetName, boolean systemDefault) {
            this.type = Logic.clampToneType(type);
            this.targetUri = targetUri == null
                ? "" : targetUri;
            this.targetName = targetName == null
                ? "" : targetName;
            this.systemDefault = systemDefault;
        }
    }

    public static final class Result {
        public final int type;
        public final boolean success;
        public final boolean verified;
        public final boolean needsWriteSettings;
        public final boolean deleted;
        public final String restoredUri;
        public final String message;

        Result(int type, boolean success, boolean verified,
                boolean needsWriteSettings, boolean deleted,
                String restoredUri, String message) {
            this.type = type;
            this.success = success;
            this.verified = verified;
            this.needsWriteSettings = needsWriteSettings;
            this.deleted = deleted;
            this.restoredUri = restoredUri == null
                ? "" : restoredUri;
            this.message = message == null ? "" : message;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public ToneRestoreEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "resetTone";
    }

    @Override public Probe probe(Request input) {
        return new Probe(ToolRegistry.NONE, 0, 0, 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        return Estimate.unknown(
            "No file is made; the phone tone changes.");
    }

    @Override public Result run(Request input,
            Progress progress) {
        cancelled.set(false);
        if (progress != null) {
            progress.onProgress(10, "Restoring tone");
        }
        Result result = input.systemDefault
            ? restoreSystemDefault(input.type)
            : restore(input.type, input.targetUri,
                input.targetName);
        if (progress != null) {
            progress.onProgress(result.verified ? 100 : 90,
                result.verified ? "Restored"
                    : "Not confirmed");
        }
        return result;
    }

    @Override public void cancel() {
        cancelled.set(true);
    }

    @Override public Verification verify(Request input,
            Result output) {
        boolean ok = output != null && output.verified;
        return new Verification(ok, 0, null,
            output == null ? "Nothing was restored."
                : output.message);
    }

    // ------------------------------------------------ read

    public static boolean canSetTone(Context context) {
        return NewTools.canWriteSettings(context);
    }

    /** Fresh snapshot for one type. Blocking (queries);
     *  call off the main thread. */
    public static Snapshot snapshot(Context context,
            int type) {
        int t = Logic.clampToneType(type);
        Uri current = NewTools.currentRingtoneUri(context, t);
        String currentUri = current == null
            ? "" : current.toString();
        String currentName = current == null
            ? "None (silent)"
            : NewTools.toneTitle(context, currentUri);
        boolean currentExists = NewTools.toneUriExists(
            context, currentUri);
        List<String[]> raw = Logic.toneHistoryDecode(
            NewTools.toneHistoryEncoded(context, t));
        List<Entry> history = new ArrayList<>();
        for (String[] e : raw) {
            long time = 0;
            try {
                time = Long.parseLong(e[2]);
            } catch (Exception ignored) {}
            String name = e[1];
            if (name.isEmpty() && !e[0].isEmpty()) {
                name = NewTools.toneTitle(context, e[0]);
            }
            history.add(new Entry(t, e[0], name, time, e[3],
                NewTools.toneUriExists(context, e[0]),
                e[0].equals(currentUri)));
        }
        String[] targetRaw = Logic.toneHistoryRestoreTarget(
            raw, currentUri);
        Entry target = null;
        if (targetRaw != null) {
            for (Entry e : history) {
                if (e.uri.equals(targetRaw[0])) {
                    target = e;
                    break;
                }
            }
        }
        return new Snapshot(t, currentUri, currentName,
            currentExists, history, target);
    }

    public static List<Snapshot> snapshots(
            Context context) {
        List<Snapshot> out = new ArrayList<>();
        out.add(snapshot(context, Logic.TONE_RINGTONE));
        out.add(snapshot(context, Logic.TONE_NOTIFICATION));
        out.add(snapshot(context, Logic.TONE_ALARM));
        return out;
    }

    /** Phone default Uri for a type, or null when the
     *  phone default itself is silent. */
    public static Uri systemDefaultUri(int type) {
        switch (Logic.clampToneType(type)) {
            case Logic.TONE_NOTIFICATION:
                return Settings.System
                    .DEFAULT_NOTIFICATION_URI;
            case Logic.TONE_ALARM:
                return Settings.System
                    .DEFAULT_ALARM_ALERT_URI;
            case Logic.TONE_RINGTONE:
                return Settings.System.DEFAULT_RINGTONE_URI;
            default:
                return null;
        }
    }

    public static String systemDefaultName(
            Context context, int type) {
        Uri resolved = null;
        try {
            resolved = RingtoneManager.getDefaultUri(
                Logic.clampToneType(type));
        } catch (Exception ignored) {}
        if (resolved == null) {
            return "System default (silent)";
        }
        return "System default: "
            + NewTools.toneTitle(context,
                resolved.toString());
    }

    // ------------------------------------------------ restore

    /**
     * Restore one history entry. Decision order is the
     * shared Logic truth: nothing saved, already
     * current, deleted file, missing permission, then
     * set + read-back. The displaced current tone is
     * recorded in history only after a verified
     * restore, so a failed attempt changes nothing.
     * Blocking; call off the main thread.
     */
    public Result restore(int type, String targetUri,
            String targetName) {
        int t = Logic.clampToneType(type);
        String label = Logic.toneTypeLabel(t)
            .toLowerCase(java.util.Locale.US);
        if (t == Logic.TONE_SAVE_ONLY) {
            return new Result(t, false, false, false,
                false, "", "Pick Ringtone, Notification "
                    + "or Alarm first.");
        }
        Uri current = NewTools.currentRingtoneUri(context, t);
        String currentUri = current == null
            ? "" : current.toString();
        String target = targetUri == null ? "" : targetUri;
        boolean exists = NewTools.toneUriExists(
            context, target);
        int decision = Logic.toneRestoreDecision(
            currentUri, target, exists,
            NewTools.canWriteSettings(context), true);
        if (decision == Logic.TONE_RESTORE_ALREADY) {
            return new Result(t, false, false, false,
                false, target,
                "That is already your " + label + ".");
        }
        if (decision == Logic.TONE_RESTORE_DELETED) {
            return new Result(t, false, false, false,
                true, target,
                "That tone file is missing on your phone, "
                    + "so it cannot be restored. Use the "
                    + "system default, or remove it from "
                    + "history. No file was changed.");
        }
        if (decision
                == Logic.TONE_RESTORE_NO_PERMISSION) {
            return new Result(t, false, false, true,
                false, target,
                "Allow \"Modify system settings\" to "
                    + "restore the " + label + ".");
        }
        String currentName = current == null
            ? "None (silent)"
            : NewTools.toneTitle(context, currentUri);
        try {
            RingtoneManager.setActualDefaultRingtoneUri(
                context, t,
                target.isEmpty() ? null : Uri.parse(target));
        } catch (Exception e) {
            return new Result(t, false, false, false,
                false, target,
                "Android refused to restore it: "
                    + e.getMessage());
        }
        Uri actual = NewTools.currentRingtoneUri(context, t);
        String actualUri = actual == null
            ? "" : actual.toString();
        boolean verified = actualUri.equals(target);
        if (!verified) {
            return new Result(t, false, false, false,
                false, target,
                "Restore was not confirmed by this phone. "
                    + "Your history is unchanged; pick the "
                    + "tone in phone Settings if needed."
                    + (target.isEmpty()
                        ? " Some phones keep the system "
                            + "default instead of silence."
                        : ""));
        }
        // Verified: displaced tone becomes history, so
        // this restore can itself be undone.
        NewTools.recordToneHistory(context, t, currentUri,
            currentName, Logic.TONE_SRC_BEFORE_RESTORE);
        NewTools.syncToneLegacy(context, t, currentUri,
            target);
        String name = target.isEmpty() ? "None (silent)"
            : targetName == null || targetName.isEmpty()
                ? NewTools.toneTitle(context, target)
                : targetName;
        return new Result(t, true, true, false, false,
            target,
            Logic.toneTypeLabel(t) + " restored to \""
                + name + "\" and confirmed by the phone.");
    }

    /** Restore the phone's own default for a type. */
    public Result restoreSystemDefault(int type) {
        int t = Logic.clampToneType(type);
        String label = Logic.toneTypeLabel(t)
            .toLowerCase(java.util.Locale.US);
        if (t == Logic.TONE_SAVE_ONLY) {
            return new Result(t, false, false, false,
                false, "", "Pick Ringtone, Notification "
                    + "or Alarm first.");
        }
        if (!NewTools.canWriteSettings(context)) {
            return new Result(t, false, false, true,
                false, "",
                "Allow \"Modify system settings\" to "
                    + "restore the " + label + ".");
        }
        Uri current = NewTools.currentRingtoneUri(context, t);
        String currentUri = current == null
            ? "" : current.toString();
        String currentName = current == null
            ? "None (silent)"
            : NewTools.toneTitle(context, currentUri);
        Uri fallback = systemDefaultUri(t);
        Uri resolved = null;
        try {
            resolved = RingtoneManager.getDefaultUri(t);
        } catch (Exception ignored) {}
        try {
            RingtoneManager.setActualDefaultRingtoneUri(
                context, t, fallback);
        } catch (Exception e) {
            return new Result(t, false, false, false,
                false, "",
                "Android refused to restore it: "
                    + e.getMessage());
        }
        Uri actual = NewTools.currentRingtoneUri(context, t);
        String actualUri = actual == null
            ? "" : actual.toString();
        boolean verified = Logic.toneSystemDefaultVerified(
            actualUri,
            fallback == null ? "" : fallback.toString(),
            resolved == null ? "" : resolved.toString());
        if (!verified) {
            return new Result(t, false, false, false,
                false, actualUri,
                "System default was not confirmed by this "
                    + "phone. Your history is unchanged.");
        }
        NewTools.recordToneHistory(context, t, currentUri,
            currentName, Logic.TONE_SRC_BEFORE_RESTORE);
        NewTools.recordToneHistory(context, t, actualUri,
            systemDefaultName(context, t),
            Logic.TONE_SRC_SYSTEM);
        NewTools.syncToneLegacy(context, t, currentUri,
            actualUri);
        return new Result(t, true, true, false, false,
            actualUri,
            Logic.toneTypeLabel(t)
                + " restored to the system default and "
                + "confirmed by the phone.");
    }

    /**
     * Restore every type that has a previous tone.
     * One type failing never stops the others; the
     * summary counts only read-back verified restores.
     */
    public List<Result> restoreAll(
            List<Snapshot> snapshots) {
        List<Result> out = new ArrayList<>();
        if (snapshots == null) return out;
        for (Snapshot s : snapshots) {
            if (s.restoreTarget == null) continue;
            // Deleted file: skipped, never counted as
            // a failed restore the user did not choose.
            if (!s.restoreTarget.exists
                    && !s.restoreTarget.silent()) {
                continue;
            }
            if (cancelled.get()) break;
            out.add(restore(s.type, s.restoreTarget.uri,
                s.restoreTarget.displayName()));
        }
        return out;
    }

    public static String restoreAllSummary(
            List<Result> results) {
        if (results == null || results.isEmpty()) {
            return "Nothing saved to restore yet.";
        }
        int ok = 0;
        StringBuilder failed = new StringBuilder();
        for (Result r : results) {
            if (r.verified) {
                ok++;
            } else {
                if (failed.length() > 0) failed.append(", ");
                failed.append(Logic.toneTypeLabel(r.type));
            }
        }
        if (ok == results.size()) {
            return ok + " of " + results.size()
                + " tones restored and confirmed.";
        }
        return ok + " of " + results.size()
            + " restored. Not confirmed: " + failed + ".";
    }

    /**
     * Forget one history record. Only the record is
     * removed; the tone file itself is never touched.
     */
    public static void removeFromHistory(
            Context context, int type, String uri) {
        NewTools.removeToneHistory(context,
            Logic.clampToneType(type),
            uri == null ? "" : uri);
    }
}
