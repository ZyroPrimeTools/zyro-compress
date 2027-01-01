package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 17: Volume's own high-level engine.
 *
 * Measures integrated loudness the ITU-R BS.1770 way
 * (K-weighting, 400 ms gated blocks, channel weights;
 * see Logic.LoudnessMeter) plus sample peak, then
 * either applies the chosen 10-200% gain (shown in dB)
 * or Normalize to a chosen LUFS target such as -14.
 * Processing is 32-bit float streaming decode -> gain
 * -> lookahead limiter -> AAC encode; a whole file is
 * never held in memory, however long it is.
 *
 * The limiter (on by default) holds sample peaks at
 * -1 dB with a soft knee, so 200% stays clean instead
 * of harsh-clipping. Limiter off is the owner's choice
 * and is labelled as clipping risk; normalize without
 * it stops at the ceiling and says what it can reach.
 * Silent files are refused plainly; already-clipped
 * sources are named and never claimed repaired.
 * Tags/cover are carried and only claimed after
 * read-back. The saved file is re-measured before the
 * result note states its loudness. Queue/notification/
 * SaveVerify/result/Output are the shared ones; 100%
 * only after the saved M4A is measured. Original is
 * never overwritten.
 */
public final class LoudnessEngine
        implements ToolEngine<LoudnessEngine.Request,
            LoudnessEngine.Output> {

    public static final class Measurement {
        public final double lufs;
        public final double peakDb;
        public final double peakLinear;
        public final boolean clipped;
        public final boolean silent;
        public final int sampleRate;
        public final int channels;

        Measurement(double lufs, double peakDb,
                double peakLinear, boolean clipped,
                boolean silent, int sampleRate,
                int channels) {
            this.lufs = lufs;
            this.peakDb = peakDb;
            this.peakLinear = peakLinear;
            this.clipped = clipped;
            this.silent = silent;
            this.sampleRate = sampleRate;
            this.channels = channels;
        }
    }

    public static final class Request {
        public final Store.VideoInfo info;
        public final int mode;
        public final int percent;
        public final double targetLufs;
        public final boolean limiter;
        public final int kbps;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, int mode,
                int percent, double targetLufs,
                boolean limiter, int kbps, File output) {
            this.info = info;
            this.mode = mode;
            this.percent = Logic.clampVolumePercent(percent);
            this.targetLufs = targetLufs;
            this.limiter = limiter;
            this.kbps = kbps;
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
            return Logic.volumePlanError(info.durationMs,
                mode, percent, targetLufs, Double.NaN);
        }

        /** Gain in dB once the source is measured. */
        public double gainDb(Measurement measured) {
            if (mode == Logic.VOLUME_MODE_NORMALIZE
                    && measured != null) {
                return Logic.normalizeGainDb(measured.lufs,
                    measured.peakDb, targetLufs, limiter);
            }
            return Logic.percentToDb(percent);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final double gainDb;
        public final Measurement before;
        public final Measurement after;

        Output(File file, String note, double gainDb,
                Measurement before, Measurement after) {
            this.file = file;
            this.note = note == null ? "" : note;
            this.gainDb = gainDb;
            this.before = before;
            this.after = after;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public LoudnessEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "volume";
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
        return new Estimate(est, "About "
            + Logic.formatBytes(est) + " estimated.");
    }

    /** Queue spec: mode/percent/target/limiter ride the
     *  spec so persistence restores the same job; the
     *  engine re-measures on run, so normalize gain is
     *  always from the real file, never a stale number. */
    public static Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = req.percent;
        spec.speed = 1f;
        spec.audioVolume = true;
        spec.volumeMode = req.mode;
        spec.volumeTargetLufsMilli =
            (int) Math.round(req.targetLufs * 1000);
        spec.volumeLimiter = req.limiter;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes());
        return spec;
    }

    /**
     * Stream-decode and measure BS.1770 integrated
     * loudness + sample peak at the file's own rate
     * (capped 48 kHz, the AAC ceiling) and channels
     * (surround keeps its channels for weighting).
     * Background thread only.
     */
    public static Measurement measure(Context context,
            Uri uri, AtomicBoolean cancel) throws Exception {
        return measure(context, uri, cancel, null);
    }

    static Measurement measure(Context context, Uri uri,
            AtomicBoolean cancel, Progress progress)
            throws Exception {
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context, uri);
        if (tracks.isEmpty()) {
            throw new Exception("This file has no audio "
                + "track this phone can read.");
        }
        AudioExtractEngine.Track track = tracks.get(0);
        int rate = NewTools.snapSampleRate(track.sampleRate);
        int channels = Math.max(1,
            Math.min(6, track.channels));
        Logic.LoudnessMeter meter =
            new Logic.LoudnessMeter(rate, channels);
        AtomicBoolean stop = cancel != null ? cancel
            : new AtomicBoolean(false);
        NewTools.decodeAudioToPcm(context, uri, rate,
            channels, (frames, frameCount) -> {
                meter.accept(frames, frameCount);
                if (stop.get() || (progress != null
                        && progress.isCancelled())) {
                    stop.set(true);
                    throw new Exception("Cancelled");
                }
            }, stop, ptsUs -> { });
        if (meter.totalFrames() <= 0) {
            throw new Exception(
                "This file produced no sound.");
        }
        return new Measurement(meter.integratedLufs(),
            meter.peakDb(), meter.peakLinear(),
            meter.alreadyClipped(), meter.silent(),
            rate, channels);
    }

    /**
     * Real encoded A/B sample: the exact gain, limiter
     * and bitrate of the plan over one window, so what
     * the owner hears is what will save. Background only.
     */
    public static void makeSample(Context context,
            Store.VideoInfo info, double gainDb,
            boolean limiter, int kbps, long startMs,
            long endMs, File output) throws Exception {
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context, info.uri);
        if (tracks.isEmpty()) {
            throw new Exception("No audio track to sample.");
        }
        AudioExtractEngine.Track track = tracks.get(0);
        int rate = NewTools.snapSampleRate(track.sampleRate);
        int channels = Math.max(1,
            Math.min(2, track.channels));
        double gainLinear = Logic.dbToLinear(gainDb);
        AtomicBoolean stop = new AtomicBoolean(false);
        NewTools.AacEncoder encoder = null;
        try {
            encoder = new NewTools.AacEncoder(output, rate,
                channels, kbps * 1000, stop, null);
            final NewTools.AacEncoder enc = encoder;
            final Logic.Limiter lim = limiter
                ? new Logic.Limiter(rate, channels,
                    Logic.VOLUME_CEILING_DB) : null;
            NewTools.decodeAudioRangeToPcm(context, info.uri,
                startMs, endMs, rate, channels,
                (frames, frameCount) -> {
                    if (lim != null) {
                        float[] out = lim.process(frames,
                            frameCount, gainLinear);
                        if (out.length > 0) {
                            enc.accept(out,
                                out.length / channels);
                        }
                    } else {
                        float[] out = new float[
                            frameCount * channels];
                        for (int i = 0;
                                i < frameCount * channels;
                                i++) {
                            out[i] = (float)
                                (frames[i] * gainLinear);
                        }
                        enc.accept(out, frameCount);
                    }
                }, stop, ptsUs -> { });
            if (lim != null) {
                float[] tail = lim.flush();
                if (tail.length > 0) {
                    enc.accept(tail, tail.length / channels);
                }
            }
            enc.finish();
            encoder = null;
        } catch (Exception e) {
            if (encoder != null) encoder.abort();
            //noinspection ResultOfMethodCallIgnored
            output.delete();
            throw e;
        }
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
                + "track this phone can read, so its "
                + "volume cannot be changed.");
        }
        AudioExtractEngine.Track track = tracks.get(0);

        if (progress != null) {
            progress.onProgress(2, "Measuring loudness");
        }
        Measurement before = measure(context, req.info.uri,
            cancelled, progress);
        String planErr = Logic.volumePlanError(
            req.info.durationMs, req.mode, req.percent,
            req.targetLufs, before.lufs);
        if (planErr != null) throw new Exception(planErr);
        double gainDb = req.gainDb(before);
        if (req.mode == Logic.VOLUME_MODE_NORMALIZE
                && Math.abs(gainDb) < 0.1) {
            throw new Exception("Already about "
                + Logic.lufsLabel(before.lufs)
                + ", so nothing needs to change.");
        }
        double gainLinear = Logic.dbToLinear(gainDb);

        AudioConvertEngine.Tags tags =
            AudioConvertEngine.readTags(context, req.info.uri);
        boolean coverTooBig = tags.cover != null
            && tags.cover.length > 2_000_000;
        if (coverTooBig) tags.cover = new byte[0];

        int rate = NewTools.snapSampleRate(track.sampleRate);
        int channels = Math.max(1,
            Math.min(2, track.channels));
        NewTools.AacEncoder encoder = null;
        try {
            encoder = new NewTools.AacEncoder(req.output,
                rate, channels, req.kbps * 1000, cancelled,
                null);
            final NewTools.AacEncoder enc = encoder;
            final Logic.Limiter limiter = req.limiter
                ? new Logic.Limiter(rate, channels,
                    Logic.VOLUME_CEILING_DB) : null;
            final long totalMs = Math.max(1,
                req.info.durationMs);
            NewTools.decodeAudioToPcm(context, req.info.uri,
                rate, channels, (frames, frameCount) -> {
                    if (cancelled.get() || (progress != null
                            && progress.isCancelled())) {
                        cancelled.set(true);
                        throw new Exception("Cancelled");
                    }
                    if (limiter != null) {
                        float[] out = limiter.process(frames,
                            frameCount, gainLinear);
                        if (out.length > 0) {
                            enc.accept(out,
                                out.length / channels);
                        }
                    } else {
                        float[] out =
                            new float[frameCount * channels];
                        for (int i = 0;
                                i < frameCount * channels;
                                i++) {
                            out[i] = (float)
                                (frames[i] * gainLinear);
                        }
                        enc.accept(out, frameCount);
                    }
                }, cancelled, ptsUs -> {
                    if (progress != null) {
                        int pct = (int) Math.min(97,
                            5 + ptsUs / 1000 * 92 / totalMs);
                        progress.onProgress(pct,
                            "Changing volume");
                    }
                });
            if (limiter != null) {
                float[] tail = limiter.flush();
                if (tail.length > 0) {
                    enc.accept(tail, tail.length / channels);
                }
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

        // Tags/cover into the M4A, claimed only after
        // read-back (Step 14/15/16 pattern).
        AudioExtractEngine.writeM4aTags(req.output,
            tags.title, tags.artist, tags.album,
            tags.cover != null && tags.cover.length > 0
                ? tags.cover : null);

        // Re-measure the saved file: the note states
        // measured loudness, never the prediction.
        Measurement after = null;
        try {
            after = measure(context,
                Uri.fromFile(req.output), cancelled);
        } catch (Exception ignored) {
            // Verify below still gates codec/length; the
            // note then omits after-loudness honestly.
        }

        StringBuilder note = new StringBuilder();
        if (req.mode == Logic.VOLUME_MODE_NORMALIZE) {
            note.append("Normalized to ")
                .append(Logic.normalizeTargetLabel(
                    req.targetLufs))
                .append(", gain ")
                .append(Logic.dbLabel(gainDb))
                .append(". ");
        } else {
            note.append("Volume ")
                .append(req.percent).append("% (")
                .append(Logic.dbLabel(gainDb))
                .append("). ");
        }
        note.append("Measured ")
            .append(Logic.lufsLabel(before.lufs))
            .append(", ")
            .append(Logic.peakDbLabel(before.peakDb));
        if (after != null) {
            note.append(" to ")
                .append(Logic.lufsLabel(after.lufs))
                .append(", ")
                .append(Logic.peakDbLabel(after.peakDb));
        }
        note.append(". ");
        if (req.limiter) {
            note.append("Limiter held peaks at ")
                .append(String.format(java.util.Locale.US,
                    "%.0f dB", Logic.VOLUME_CEILING_DB))
                .append(" sample peak. ");
        } else if (Logic.predictedPeakDb(before.peakDb,
                gainDb, false) > 0) {
            note.append("Limiter was off, so the "
                + "loudest parts clip as chosen. ");
        } else {
            note.append("Limiter off; no clipping "
                + "expected at this volume. ");
        }
        if (req.mode == Logic.VOLUME_MODE_NORMALIZE
                && !req.limiter
                && Logic.normalizePeakLimited(before.lufs,
                    before.peakDb, req.targetLufs)) {
            note.append("Peak ceiling stopped it short "
                + "of the target; turn the limiter on "
                + "to reach it. ");
        }
        if (before.clipped) {
            note.append("Source was already clipped; "
                + "volume cannot repair distortion "
                + "that is already there. ");
        }
        if (track.channels > 2) {
            note.append("Surround sound was saved as "
                + "stereo. ");
        }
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
            note.toString().trim(), gainDb, before, after);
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
        if (output.after != null
                && output.after.peakDb > 0.1) {
            return new Verification(false, bytes, null,
                "Saved peaks measured above full scale, "
                    + "so it was not kept.");
        }
        return new Verification(true, bytes, null,
            "Measured " + Logic.formatBytes(bytes)
                + ", length "
                + Logic.formatDuration(probed.durationMs)
                + (output.after != null
                    ? ", " + Logic.lufsLabel(
                        output.after.lufs) : "")
                + ".");
    }
}
