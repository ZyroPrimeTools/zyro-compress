package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.List;

/**
 * Step 15: Audio Speed's own high-level engine.
 *
 * Streaming Sonic processing in the Media3 Transformer
 * pipeline (Engine): audio is decoded, time-stretched /
 * pitch-shifted and AAC-encoded in chunks, so a very
 * long audiobook is never loaded whole into memory.
 * Speed 0.1x-4x keeps pitch natural; optional pitch
 * control -12..+12 semitones (factor 2^(n/12)) shifts
 * the voice without changing speed or length. Preview
 * uses the same speed+pitch, so what is heard is what
 * saves.
 *
 * Honesty: fresh plan is neutral 1x + pitch 0 and a
 * no-op save is blocked, extreme speeds carry a plain
 * quality note, title/artist/album/cover are carried
 * into the M4A and only claimed after read-back, and
 * the measured output duration must match the speed
 * maths before the queue saves it. Queue/notification/
 * SaveVerify/result/Output are the shared ones; 100%
 * only after the saved M4A is read back and measured.
 * Original never overwritten; free space checked by
 * the screen/queue against the real estimate (0.1x is
 * about ten times longer).
 */
public final class AudioSpeedEngine
        implements ToolEngine<AudioSpeedEngine.Request,
            AudioSpeedEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final float speed;
        public final int pitchSemitones;
        public final int kbps;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, float speed,
                int pitchSemitones, int kbps, File output) {
            this.info = info;
            this.speed = Logic.clampSpeed(speed);
            this.pitchSemitones =
                Logic.clampPitchSemitones(pitchSemitones);
            this.kbps = kbps;
            this.output = output;
        }

        public long outputDurationMs() {
            return Logic.audioSpeedDurationMs(
                info == null ? 0 : info.durationMs, speed);
        }

        public long estimateBytes() {
            return Logic.audioEstimateBytes(kbps,
                info == null ? 0 : info.durationMs, speed);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            return Logic.audioSpeedPlanError(
                info.durationMs, speed, pitchSemitones);
        }
    }

    public static final class Output {
        public final File file;
        public final long outputDurationMs;
        public final String note;

        Output(File file, long outputDurationMs,
                String note) {
            this.file = file;
            this.outputDurationMs = outputDurationMs;
            this.note = note == null ? "" : note;
        }
    }

    private final Context context;
    private final Engine engine;
    private final boolean sharedEngine;
    private volatile boolean cancelled;

    public AudioSpeedEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
        this.sharedEngine = false;
    }

    /** Queue passes its shared Engine so Cancel reaches
     *  the running Transformer (Step 08 pattern). */
    public AudioSpeedEngine(Context context, Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared
            : new Engine(context);
        this.sharedEngine = shared != null;
    }

    @Override public String toolId() {
        return "audioSpeed";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null
            : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.AUDIO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.AUDIO, info.sizeBytes,
            info.durationMs, 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No audio loaded.");
        }
        long est = input.estimateBytes();
        return est > 0
            ? new Estimate(est, "About "
                + Logic.formatBytes(est) + ", new length "
                + Logic.formatDuration(
                    input.outputDurationMs())
                + ", estimate only.")
            : Estimate.unknown("Size estimate unknown.");
    }

    /** Queue spec: audio-only streaming Sonic job. */
    public static Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = req.speed;
        spec.audioSpeed = true;
        spec.pitchSemitones = req.pitchSemitones;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes());
        return spec;
    }

    /** Plain result note: what really changed. Tags/cover
     *  lines are appended in run() only after read-back. */
    public static String resultNote(Request req) {
        StringBuilder sb = new StringBuilder();
        sb.append("Speed ").append(Logic.speedLabel(req.speed))
            .append(", pitch ")
            .append(Logic.pitchLabel(req.pitchSemitones)
                .toLowerCase(java.util.Locale.US))
            .append(". Length ")
            .append(Logic.speedDurationText(
                req.info.durationMs))
            .append(" to ")
            .append(Logic.speedDurationText(
                req.outputDurationMs()))
            .append(". ");
        if (req.pitchSemitones == 0) {
            sb.append("Audio pitch kept natural. ");
        }
        String quality = Logic.audioSpeedQualityNote(
            req.speed, req.pitchSemitones);
        if (!quality.isEmpty()) {
            sb.append(quality).append(" ");
        }
        String longNote = Logic.audioSpeedLongNote(
            req.info.durationMs, req.speed);
        if (!longNote.isEmpty()) {
            sb.append(longNote).append(" ");
        }
        return sb.toString().trim();
    }

    @Override public Output run(Request req,
            Progress progress) throws Exception {
        cancelled = false;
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
                + "track this phone can read, so its speed "
                + "cannot be changed.");
        }
        AudioConvertEngine.Tags tags =
            AudioConvertEngine.readTags(context, req.info.uri);
        boolean coverTooBig = tags.cover != null
            && tags.cover.length > 2_000_000;
        if (coverTooBig) tags.cover = new byte[0];
        int usedKbps = req.kbps;
        String retryNote = "";
        boolean firstAttempt = true;
        while (true) {
            Engine.JobSpec spec = specFor(
                new Request(req.info, req.speed,
                    req.pitchSemitones, usedKbps, req.output));
            // Shared queue engine already began the job;
            // beginning again would clear a Cancel pressed
            // before this run started. Retries begin fresh
            // only after a non-cancel failure.
            if (!sharedEngine || !firstAttempt) {
                engine.beginJob();
            }
            firstAttempt = false;
            try {
                engine.run(spec, req.output, pct -> {
                    if (progress != null) {
                        progress.onProgress(
                            Math.min(99, pct),
                            "Changing speed");
                    }
                });
                break;
            } catch (Exception e) {
                if (cancelled || (progress != null
                        && progress.isCancelled())) {
                    throw e;
                }
                // Encoder reject at an extreme rate/bitrate
                // (e.g. high kbps on an 8 kHz voice note):
                // retry the next lower chip, said plainly
                // (Step 14 pattern), never fail silently.
                int lower = Logic.convertLowerKbps(
                    Logic.EXTRACT_M4A, usedKbps,
                    Engine.maxAacBitrate() / 1000);
                if (lower <= 0) throw e;
                retryNote = "This phone refused "
                    + usedKbps + " kbps for this file, so "
                    + lower + " kbps was used. ";
                usedKbps = lower;
            }
        }
        if (req.output.length() <= 0) {
            throw new Exception("The speed file was empty.");
        }
        // Carry tags/cover into the M4A (Step 11 writer),
        // then claim only what read-back proves.
        AudioExtractEngine.writeM4aTags(req.output,
            tags.title, tags.artist, tags.album,
            tags.cover != null && tags.cover.length > 0
                ? tags.cover : null);
        StringBuilder note = new StringBuilder(
            resultNote(req));
        note.append(" ").append(retryNote);
        AudioConvertEngine.Tags back =
            AudioConvertEngine.readTags(context,
                Uri.fromFile(req.output));
        boolean tagsExpected = !tags.title.isEmpty()
            || !tags.artist.isEmpty()
            || !tags.album.isEmpty();
        boolean tagsBack = (!tags.title.isEmpty()
                && tags.title.equals(back.title))
            || (!tags.artist.isEmpty()
                && tags.artist.equals(back.artist))
            || (!tags.album.isEmpty()
                && tags.album.equals(back.album));
        if (tagsExpected && tagsBack) {
            note.append("Title, artist and album tags "
                + "kept where present. ");
        } else if (tagsExpected) {
            note.append("Tags could not be written into "
                + "this file; the sound is complete. ");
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
        } else if (tags.cover != null) {
            note.append("Cover art was not JPEG or PNG, "
                + "so it was not carried over. ");
        }
        if (Logic.convertLosslessSource(tracks.get(0).mime)) {
            note.append("Source was lossless; M4A is "
                + "smaller and lossy. ");
        }
        if (Logic.convertVoiceNote(
                tracks.get(0).sampleRate)) {
            note.append("Voice-note source; changing speed "
                + "cannot add detail that was never "
                + "recorded. ");
        }
        // Measured output rate/channels, never assumed.
        List<AudioExtractEngine.Track> outTracks =
            AudioExtractEngine.probeTracks(context,
                Uri.fromFile(req.output));
        if (!outTracks.isEmpty()
                && outTracks.get(0).sampleRate > 0) {
            AudioExtractEngine.Track ot = outTracks.get(0);
            note.append("Saved at ")
                .append(String.format(java.util.Locale.US,
                    "%.1f kHz", ot.sampleRate / 1000.0))
                .append(", ")
                .append(ot.channels == 1 ? "mono"
                    : ot.channels == 2 ? "stereo"
                    : ot.channels + " channels")
                .append(". ");
        }
        Output result = new Output(req.output,
            req.outputDurationMs(),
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
        cancelled = true;
        engine.cancel();
    }

    @Override public Verification verify(Request input,
            Output output) {
        if (output == null || output.file == null
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "The speed file was empty.");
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
        long expected = input.outputDurationMs();
        if (!Logic.audioSpeedDurationOk(expected,
                probed.durationMs)) {
            return new Verification(false, bytes, null,
                "Saved length "
                    + Logic.formatDuration(probed.durationMs)
                    + " does not match "
                    + Logic.speedLabel(input.speed)
                    + " speed (expected about "
                    + Logic.formatDuration(expected)
                    + "), so it was not kept.");
        }
        return new Verification(true, bytes, null,
            "Measured " + Logic.formatBytes(bytes)
                + ", length "
                + Logic.formatDuration(probed.durationMs)
                + ".");
    }
}
