package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 20: Ringtone's own high-level engine.
 *
 * Trim a chosen part (30-second suggestion, player
 * seed honoured), optional soft fade in/out, encode
 * M4A streaming so a very long file is never held
 * whole. The queue saves and verifies the file in
 * Music/ZyroCompress first (SaveVerify, Output
 * history); only then is a copy placed in
 * Ringtones/Notifications/Alarms with the matching
 * IS_RINGTONE/IS_NOTIFICATION/IS_ALARM flag and set
 * with RingtoneManager.setActualDefaultRingtoneUri
 * (official types 1/2/4). The set is claimed only
 * when getActualDefaultRingtoneUri reads back the
 * exact Uri; a phone that limits the change gets a
 * plain not-confirmed note, never a fake success.
 * The previous tone per type is remembered before
 * the first Zyro set and can be restored per type.
 * Without "Modify system settings" access the job
 * is save-only and says so. Original never touched.
 */
public final class RingtoneEngine
        implements ToolEngine<RingtoneEngine.Request,
            RingtoneEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final long startMs;
        public final long endMs;
        public final boolean fadeOn;
        public final int type; // Logic.TONE_*
        public final String name;
        public final int kbps;
        public final File output; // temp, queue saves it

        public Request(Store.VideoInfo info, long startMs,
                long endMs, boolean fadeOn, int type,
                String name, int kbps, File output) {
            this.info = info;
            this.startMs = Math.max(0, startMs);
            this.endMs = Math.max(0, endMs);
            this.fadeOn = fadeOn;
            this.type = Logic.clampToneType(type);
            this.name = Logic.toneNameClean(name,
                info == null ? null : info.name);
            this.kbps = kbps;
            this.output = output;
        }

        public long lengthMs() {
            return Math.max(0, endMs - startMs);
        }

        public long estimateBytes() {
            return Logic.audioEstimateBytes(kbps,
                lengthMs(), 1f);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            return Logic.toneRangeError(info.durationMs,
                startMs, endMs);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;

        Output(File file, String note) {
            this.file = file;
            this.note = note == null ? "" : note;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public RingtoneEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "ringtone";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null
            : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.AUDIO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.AUDIO, info.sizeBytes,
            input.lengthMs(), 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No audio loaded.");
        }
        long est = input.estimateBytes();
        if (est <= 0) {
            return Estimate.unknown(
                "Size estimate unknown.");
        }
        return new Estimate(est, "About "
            + Logic.formatBytes(est) + " estimated.");
    }

    /** Queue spec: range/fade/type/name ride the spec
     *  so persistence restores the same job. */
    public static Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = 1f;
        spec.audioRingtone = true;
        spec.ringtoneType = req.type;
        spec.ringtoneName = req.name;
        spec.ringtoneFade = req.fadeOn;
        spec.trimStartMs = req.startMs;
        spec.trimEndMs = req.endMs;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes());
        return spec;
    }

    /**
     * Exact preview sample: the chosen part encoded
     * with the exact fade, played looped by the
     * screen, so the heard tone is the saved tone.
     * Background only.
     */
    public static void makeSample(Context context,
            Request req, File output) throws Exception {
        RingtoneEngine engine = new RingtoneEngine(context);
        Request sample = new Request(req.info, req.startMs,
            req.endMs, req.fadeOn, Logic.TONE_SAVE_ONLY,
            req.name, req.kbps, output);
        engine.run(sample, null);
    }

    @Override public Output run(Request req,
            Progress progress) throws Exception {
        cancelled.set(false);
        if (req == null || req.info == null) {
            throw new Exception("No audio loaded.");
        }
        String err = req.error();
        if (err != null) throw new Exception(err);
        if (req.output == null) {
            throw new Exception("Output file is not ready.");
        }
        if (progress != null && progress.isCancelled()) {
            throw new Exception("Cancelled");
        }
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context,
                req.info.uri);
        if (tracks.isEmpty()) {
            throw new Exception("This file has no audio "
                + "track this phone can read, so it "
                + "cannot be a ringtone.");
        }
        AudioExtractEngine.Track track = tracks.get(0);

        AudioConvertEngine.Tags tags =
            AudioConvertEngine.readTags(context, req.info.uri);
        boolean coverTooBig = tags.cover != null
            && tags.cover.length > 2_000_000;
        if (coverTooBig) tags.cover = new byte[0];

        int rate = NewTools.snapSampleRate(track.sampleRate);
        int channels = Math.max(1,
            Math.min(2, track.channels));
        long lengthMs = req.lengthMs();
        long[] fade = Logic.toneFadeMs(req.fadeOn, lengthMs);
        long inFrames = fade[0] * rate / 1000;
        long outFrames = fade[1] * rate / 1000;
        NewTools.AacEncoder encoder = null;
        try {
            encoder = new NewTools.AacEncoder(req.output,
                rate, channels, req.kbps * 1000, cancelled,
                null);
            final NewTools.AacEncoder enc = encoder;
            final Logic.FadeStream stream =
                new Logic.FadeStream(channels, inFrames,
                    outFrames, Logic.FADE_CURVE_SMOOTH);
            NewTools.decodeAudioRangeToPcm(context,
                req.info.uri, req.startMs, req.endMs,
                rate, channels, (frames, frameCount) -> {
                    if (cancelled.get() || (progress != null
                            && progress.isCancelled())) {
                        cancelled.set(true);
                        throw new Exception("Cancelled");
                    }
                    float[] out = stream.accept(frames,
                        frameCount);
                    if (out.length > 0) {
                        enc.accept(out,
                            out.length / channels);
                    }
                }, cancelled, ptsUs -> {
                    if (progress != null) {
                        long doneMs = Math.max(0,
                            ptsUs / 1000 - req.startMs);
                        int pct = (int) Math.min(97,
                            2 + doneMs * 95
                                / Math.max(1, lengthMs));
                        progress.onProgress(pct,
                            "Making ringtone");
                    }
                });
            float[] tail = stream.flush();
            if (tail.length > 0) {
                enc.accept(tail, tail.length / channels);
            }
            if (stream.framesIn() <= 0) {
                throw new Exception(
                    "This file produced no sound.");
            }
            enc.finish();
            encoder = null;
        } catch (Exception e) {
            if (encoder != null) encoder.abort();
            //noinspection ResultOfMethodCallIgnored
            req.output.delete();
            throw e;
        }
        if (req.output.length() <= 0) {
            throw new Exception(
                "The saved file was empty.");
        }

        // Title is the user's tone name; artist/album/
        // cover carried, claimed only after read-back.
        AudioExtractEngine.writeM4aTags(req.output,
            req.name, tags.artist, tags.album,
            tags.cover != null && tags.cover.length > 0
                ? tags.cover : null);

        StringBuilder note = new StringBuilder();
        note.append(Logic.toneTypeLabel(req.type))
            .append(" \"").append(req.name).append("\", ")
            .append(Logic.formatDuration(lengthMs))
            .append(" from ")
            .append(Logic.formatDuration(req.startMs))
            .append(req.fadeOn
                ? ", soft fade in and out. "
                : ", no fade. ");
        if (track.channels > 2) {
            note.append("Surround sound was saved as "
                + "stereo. ");
        }
        AudioConvertEngine.Tags back =
            AudioConvertEngine.readTags(context,
                Uri.fromFile(req.output));
        if (req.name.equals(back.title)) {
            note.append("Name written inside the file. ");
        }
        if (tags.cover != null && tags.cover.length > 0) {
            note.append(back.cover != null
                    && back.cover.length > 0
                ? "Cover art kept. "
                : "Cover art could not be written into "
                    + "this file. ");
        } else if (coverTooBig) {
            note.append("Cover art was over 2 MB, so it "
                + "was not carried over. ");
        }
        if (Logic.convertLosslessSource(track.mime)) {
            note.append("Source was lossless; M4A is "
                + "smaller and lossy. ");
        }
        note.append("Saved at ")
            .append(String.format(java.util.Locale.US,
                "%.1f kHz", rate / 1000.0))
            .append(", ")
            .append(channels == 1 ? "mono" : "stereo")
            .append(". ");

        Output result = new Output(req.output,
            note.toString().trim());
        Verification v = verify(req, result);
        if (!v.ok) {
            //noinspection ResultOfMethodCallIgnored
            req.output.delete();
            throw new Exception(v.note);
        }
        return result;
    }

    @Override public void cancel() {
        cancelled.set(true);
    }

    @Override public Verification verify(Request input,
            Output output) {
        if (output == null || output.file == null
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "The saved file was empty.");
        }
        long bytes = output.file.length();
        Store.VideoInfo probed = Store.videoInfo(context,
            Uri.fromFile(output.file));
        if (probed == null || probed.durationMs <= 0
                || probed.audioCodec == null) {
            return new Verification(false, bytes, null,
                "Saved audio could not be read back.");
        }
        if (!Logic.convertResultCodecOk(
                Logic.EXTRACT_M4A, probed.audioCodec)) {
            return new Verification(false, bytes, null,
                "Saved audio is "
                    + Logic.audioCodecLabel(
                        probed.audioCodec)
                    + ", not M4A, so it was not kept.");
        }
        if (!Logic.audioSpeedDurationOk(input.lengthMs(),
                probed.durationMs)) {
            return new Verification(false, bytes, null,
                "Saved length "
                    + Logic.formatDuration(probed.durationMs)
                    + " does not match the chosen "
                    + Logic.formatDuration(input.lengthMs())
                    + ", so it was not kept.");
        }
        return new Verification(true, bytes, null,
            "Measured " + Logic.formatBytes(bytes)
                + ", length "
                + Logic.formatDuration(probed.durationMs)
                + ".");
    }

    // ------------------------------------------------ set / restore

    /** True when Android lets Zyro change the default
     *  tone (WRITE_SETTINGS special access). */
    public static boolean canSetTone(Context context) {
        return NewTools.canWriteSettings(context);
    }

    /**
     * Copy the verified saved file into the tone
     * folder with the right MediaStore flag, set it
     * as the default for its type, and read the
     * actual default back. Result success is true
     * only when read-back matches exactly.
     * Blocking; call off the main thread.
     */
    public static NewTools.RingtoneResult applyTone(
            Context context, Uri savedUri, String name,
            int type) {
        int t = Logic.clampToneType(type);
        if (t == Logic.TONE_SAVE_ONLY) {
            return new NewTools.RingtoneResult(false, false,
                savedUri, null, null, false,
                "Saved only. The phone tone was not "
                    + "changed.");
        }
        return NewTools.setRingtone(context, savedUri,
            Logic.toneNameClean(name, null), t);
    }

    /** Restore the previous tone for one type. */
    public static NewTools.RingtoneResult restoreTone(
            Context context, int type) {
        return NewTools.resetRingtone(context,
            Logic.clampToneType(type));
    }

    /** True when a previous tone is saved for a type. */
    public static boolean hasPreviousTone(
            Context context, int type) {
        return NewTools.hasPreviousRingtone(context,
            Logic.clampToneType(type));
    }

    /** Current default tone name for display, or a
     *  plain label when Android reports none. */
    public static String currentToneName(
            Context context, int type) {
        if (Logic.clampToneType(type)
                == Logic.TONE_SAVE_ONLY) {
            return "None (silent)";
        }
        Uri uri = NewTools.currentRingtoneUri(context,
            Logic.clampToneType(type));
        return NewTools.toneTitle(context,
            uri == null ? "" : uri.toString());
    }
}
