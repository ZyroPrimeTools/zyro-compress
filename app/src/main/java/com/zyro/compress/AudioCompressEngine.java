package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Step 16: Compress Audio's own high-level engine.
 *
 * Presets Voice (mono 64k AAC-LC), Music (stereo 128k
 * AAC-LC) and Smallest (mono 32k), custom bitrate chips
 * kept from the old screen, and a target-MB mode whose
 * bitrate is computed from the exact byte target.
 * HE-AAC is used only at very low bitrate and only when
 * this phone's AAC encoder really lists the HE profile
 * (MediaCodecList profileLevels); otherwise AAC-LC is
 * used and the note says so. The saved profile is read
 * back before any HE-AAC claim is made.
 *
 * Honesty gates, all measured: output is never saved
 * bigger than the source and never above a target.
 * Over-target / not-smaller encodes are corrected at a
 * measured lower bitrate (bounded), far-under-target
 * corrects up once for quality keeping the best file
 * under the target, and still-over means honest fail
 * with nothing saved. Tags/cover are carried and only
 * claimed after read-back. Queue/notification/
 * SaveVerify/result/Output are the shared ones; 100%
 * only after the saved M4A is measured. Original is
 * never overwritten.
 */
public final class AudioCompressEngine
        implements ToolEngine<AudioCompressEngine.Request,
            AudioCompressEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final int preset;
        public final int kbps;
        public final boolean mono;
        public final long targetBytes; // 0 = no target
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, int preset,
                int kbps, boolean mono, long targetBytes,
                File output) {
            this.info = info;
            this.preset = preset;
            this.kbps = kbps;
            this.mono = mono;
            this.targetBytes = Math.max(0, targetBytes);
            this.output = output;
        }

        public long estimateBytes() {
            return info == null ? 0
                : Logic.audioEstimateBytes(kbps,
                    info.durationMs, 1f);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            return Logic.audioCompressPlanError(
                info.sizeBytes, info.durationMs, preset,
                kbps, targetBytes);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final int usedKbps;
        public final int profile;

        Output(File file, String note, int usedKbps,
                int profile) {
            this.file = file;
            this.note = note == null ? "" : note;
            this.usedKbps = usedKbps;
            this.profile = profile;
        }
    }

    private final Context context;
    private final Engine engine;
    private final boolean sharedEngine;
    private volatile boolean cancelled;

    public AudioCompressEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
        this.sharedEngine = false;
    }

    /** Queue passes its shared Engine so Cancel reaches
     *  the running Transformer (Step 08 pattern). */
    public AudioCompressEngine(Context context,
            Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared
            : new Engine(context);
        this.sharedEngine = shared != null;
    }

    @Override public String toolId() {
        return "audioCompress";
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
        if (est <= 0) {
            return Estimate.unknown(
                "Size estimate unknown.");
        }
        String saving = Logic.audioCompressSavingText(
            input.info.sizeBytes, est);
        return new Estimate(est, "About "
            + Logic.formatBytes(est) + " estimated"
            + (saving.isEmpty() ? "." : ", "
                + saving.toLowerCase(
                    java.util.Locale.US) + "."));
    }

    /** Queue spec: preset/target/profile/mono all ride
     *  the spec so persistence restores the same job. */
    public Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = 1f;
        spec.neverBigger = true;
        spec.exactLimit = req.targetBytes > 0;
        spec.audioCompress = true;
        spec.compressPreset = req.preset;
        spec.compressTargetBytes = req.targetBytes;
        spec.aacProfile = Logic.audioCompressProfile(
            req.preset, req.kbps,
            Engine.hasHeAacEncoder());
        spec.monoDownmix = req.mono;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes());
        return spec;
    }

    private Engine.JobSpec attemptSpec(Request req,
            int kbps, int profile) {
        Engine.JobSpec spec = specFor(new Request(req.info,
            req.preset, kbps, req.mono, req.targetBytes,
            req.output));
        spec.aacProfile = profile;
        return spec;
    }

    /** Saved AAC profile read back, 0 when not stated. */
    static int readAacProfile(File file) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            for (int i = 0;
                    i < extractor.getTrackCount(); i++) {
                MediaFormat format =
                    extractor.getTrackFormat(i);
                String mime = format.getString(
                    MediaFormat.KEY_MIME);
                if (mime != null
                        && mime.startsWith("audio/")) {
                    if (format.containsKey(
                            MediaFormat.KEY_AAC_PROFILE)) {
                        return format.getInteger(
                            MediaFormat.KEY_AAC_PROFILE);
                    }
                    return 0;
                }
            }
        } catch (Exception ignored) {
        } finally {
            extractor.release();
        }
        return 0;
    }

    private static void copyFile(File from, File to)
            throws Exception {
        try (InputStream in = new FileInputStream(from);
             OutputStream out =
                 new FileOutputStream(to)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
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
                + "track this phone can read, so it "
                + "cannot be compressed.");
        }
        AudioExtractEngine.Track track = tracks.get(0);
        AudioConvertEngine.Tags tags =
            AudioConvertEngine.readTags(context, req.info.uri);
        boolean coverTooBig = tags.cover != null
            && tags.cover.length > 2_000_000;
        if (coverTooBig) tags.cover = new byte[0];
        // Critic: a large cover written after encoding
        // must never push a target result over its limit.
        boolean coverDroppedForTarget = false;
        if (req.targetBytes > 0 && tags.cover != null
                && tags.cover.length > req.targetBytes / 4) {
            tags.cover = new byte[0];
            coverDroppedForTarget = true;
        }

        boolean heSupported = Engine.hasHeAacEncoder();
        int profile = Logic.audioCompressProfile(
            req.preset, req.kbps, heSupported);
        long limit = req.targetBytes > 0
            ? req.targetBytes
            : req.info.sizeBytes > 0
                ? req.info.sizeBytes - 1 : Long.MAX_VALUE;
        int kbps = req.kbps;
        int usedKbps = kbps;
        int usedProfile = profile;
        StringBuilder notes = new StringBuilder();
        if (profile != Logic.AAC_PROFILE_HE
                && req.kbps <= Logic.AUDIO_HE_MAX_KBPS
                && req.preset != Logic.AUDIO_PRESET_MUSIC
                && !heSupported) {
            notes.append(Logic.AUDIO_HE_UNSUPPORTED_NOTE)
                .append(" ");
        }

        File dir = req.output.getParentFile();
        File attemptFile = new File(dir,
            "compress_attempt_" + System.nanoTime()
                + ".m4a");
        File bestFile = new File(dir,
            "compress_best_" + System.nanoTime() + ".m4a");
        long bestBytes = 0;
        int bestKbps = kbps;
        int bestProfile = profile;
        int corrections = 0;
        int upward = 0;
        boolean heRefused = false;
        boolean firstAttempt = true;
        try {
            while (true) {
                if (cancelled || (progress != null
                        && progress.isCancelled())) {
                    throw new Exception("Cancelled");
                }
                Engine.JobSpec spec =
                    attemptSpec(req, kbps, profile);
                if (!sharedEngine || !firstAttempt) {
                    engine.beginJob();
                }
                firstAttempt = false;
                try {
                    engine.run(spec, attemptFile, pct -> {
                        if (progress != null) {
                            progress.onProgress(
                                Math.min(99, pct),
                                "Compressing audio");
                        }
                    });
                } catch (Exception e) {
                    if (cancelled || (progress != null
                            && progress.isCancelled())) {
                        throw e;
                    }
                    if (profile == Logic.AAC_PROFILE_HE) {
                        // Encoder refused HE-AAC despite
                        // listing it: AAC-LC at the same
                        // bitrate, said plainly, and HE is
                        // never retried in this job.
                        heRefused = true;
                        profile = Logic.AAC_PROFILE_LC;
                        notes.append("This phone refused "
                            + "HE-AAC for this file, so "
                            + "AAC-LC was used. ");
                        continue;
                    }
                    int lower = Math.max(8,
                        kbps * 3 / 4);
                    if (lower >= kbps) throw e;
                    notes.append("This phone refused ")
                        .append(kbps)
                        .append(" kbps for this file, so ")
                        .append(lower)
                        .append(" kbps was used. ");
                    kbps = lower;
                    continue;
                }
                long actual = attemptFile.length();
                if (actual <= 0) {
                    throw new Exception(
                        "The compressed file was empty.");
                }
                boolean keep = bestBytes <= 0
                    || (req.targetBytes > 0
                        ? Logic.isBetterExactCandidate(
                            actual, bestBytes, limit)
                        : actual < bestBytes);
                if (keep) {
                    copyFile(attemptFile, bestFile);
                    bestBytes = actual;
                    bestKbps = kbps;
                    bestProfile = profile;
                }
                // Measured correction direction.
                int direction = 0;
                if (actual > limit && corrections < 3) {
                    direction = -1;
                } else if (req.targetBytes > 0
                        && actual < limit * 85L / 100L
                        && upward < 1 && corrections < 3) {
                    direction = 1;
                }
                if (direction == 0) break;
                corrections++;
                if (direction > 0) upward++;
                int next = Logic.audioCompressCorrectedKbps(
                    kbps, actual, limit);
                if (direction > 0) {
                    // Quality step up, bounded, still
                    // gated by the measured best-under.
                    next = Math.min(next,
                        kbps + Math.max(8, kbps / 2));
                }
                if (next == kbps) break;
                kbps = next;
                profile = heRefused
                    ? Logic.AAC_PROFILE_LC
                    : Logic.audioCompressProfile(
                        req.preset, kbps, heSupported);
                if (progress != null) {
                    progress.onProgress(0, direction > 0
                        ? "Under target, retrying for "
                            + "better quality"
                        : "Over the limit, retrying lower");
                }
            }
            if (bestBytes <= 0) {
                throw new Exception(
                    "The compressed file was empty.");
            }
            if (!Logic.audioCompressResultOk(bestBytes,
                    req.info.sizeBytes, req.targetBytes)) {
                if (req.targetBytes > 0
                        && bestBytes > req.targetBytes) {
                    throw new Exception(
                        Logic.exactFailMessage(bestBytes,
                            req.targetBytes)
                        + " Nothing was saved.");
                }
                throw new Exception("This file could not "
                    + "be made smaller than the original ("
                    + Logic.formatBytes(bestBytes)
                    + " against "
                    + Logic.formatBytes(req.info.sizeBytes)
                    + "), so nothing was saved. It is "
                    + "already small; share it unchanged.");
            }
            copyFile(bestFile, req.output);
            usedKbps = bestKbps;
            usedProfile = bestProfile;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            attemptFile.delete();
            //noinspection ResultOfMethodCallIgnored
            bestFile.delete();
        }

        // Tags/cover into the M4A, claimed only after
        // read-back (Step 14/15 pattern).
        AudioExtractEngine.writeM4aTags(req.output,
            tags.title, tags.artist, tags.album,
            tags.cover != null && tags.cover.length > 0
                ? tags.cover : null);
        StringBuilder note = new StringBuilder();
        note.append(Logic.audioPresetName(req.preset))
            .append(" · ").append(usedKbps).append(" kbps");
        int savedProfile = readAacProfile(req.output);
        if (savedProfile == Logic.AAC_PROFILE_HE) {
            note.append(" · HE-AAC. ");
            note.append(Logic.AUDIO_HE_COMPAT_NOTE)
                .append(" ");
        } else if (usedProfile == Logic.AAC_PROFILE_HE) {
            note.append(" · AAC-LC (this phone saved "
                + "AAC-LC, not HE-AAC). ");
        } else {
            note.append(" · AAC-LC. ");
        }
        if (req.mono && track.channels > 1) {
            note.append("Stereo became mono. ");
        }
        note.append(notes);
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
        } else if (coverDroppedForTarget) {
            note.append("Cover art was large against "
                + "your target size, so it was not "
                + "carried over; the sound fits the "
                + "target. ");
        } else if (coverTooBig) {
            note.append("Cover art was over 2 MB, so it "
                + "was not carried over. ");
        } else if (tags.cover != null) {
            note.append("Cover art was not JPEG or PNG, "
                + "so it was not carried over. ");
        }
        if (Logic.convertLosslessSource(track.mime)) {
            note.append("Source was lossless; M4A is "
                + "smaller and lossy. ");
        }
        if (Logic.convertVoiceNote(track.sampleRate)) {
            note.append("Voice-note sample rate is kept; "
                + "compressing cannot add detail that "
                + "was never recorded. ");
        }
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
        if (req.targetBytes > 0) {
            note.append("Measured ")
                .append(Logic.formatBytes(
                    req.output.length()))
                .append(", inside your ")
                .append(Logic.formatBytes(req.targetBytes))
                .append(" target. ");
        }
        Output result = new Output(req.output,
            note.toString().trim(), usedKbps,
            savedProfile == Logic.AAC_PROFILE_HE
                ? Logic.AAC_PROFILE_HE
                : Logic.AAC_PROFILE_LC);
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
                "The compressed file was empty.");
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
        if (!Logic.audioSpeedDurationOk(
                input.info.durationMs, probed.durationMs)) {
            return new Verification(false, bytes, null,
                "Saved length "
                    + Logic.formatDuration(probed.durationMs)
                    + " does not match the original "
                    + Logic.formatDuration(
                        input.info.durationMs)
                    + ", so it was not kept.");
        }
        if (!Logic.audioCompressResultOk(bytes,
                input.info.sizeBytes, input.targetBytes)) {
            return new Verification(false, bytes,
                Boolean.FALSE,
                "Measured " + Logic.formatBytes(bytes)
                    + " is not smaller than the original"
                    + (input.targetBytes > 0
                        ? " or is above the target" : "")
                    + ", so it was not kept.");
        }
        Boolean pass = input.targetBytes > 0
            ? Boolean.TRUE : null;
        return new Verification(true, bytes, pass,
            "Measured " + Logic.formatBytes(bytes)
                + ", length "
                + Logic.formatDuration(probed.durationMs)
                + ".");
    }
}
