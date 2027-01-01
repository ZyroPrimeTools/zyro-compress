package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 18: Fade's own high-level engine.
 *
 * Linear, exponential and smooth S curves over a
 * streaming 32-bit float decode -> fade -> AAC encode
 * pipeline. Only the fade-out length (max 15 s) is
 * held back, so a whole file is never held in memory
 * or in a temp PCM file, however long it is. The
 * drawn curve, the start/end preview samples and the
 * saved file all use the same Logic fade maths, so
 * what the owner sees and hears is what saves.
 *
 * Fades are 0-15 s each, default 3 s. Together they
 * never overlap longer than the file: on a short file
 * they shrink in proportion and the real lengths are
 * stated on screen and in the result note, never a
 * silent clamp. A player seed (Fade this part) starts
 * the result at that moment and fades in from there.
 * Tags/cover are carried and only claimed after
 * read-back. Queue/notification/SaveVerify/result/
 * Output are the shared ones; 100% only after the
 * saved M4A is measured. Original never overwritten.
 */
public final class FadeEngine
        implements ToolEngine<FadeEngine.Request,
            FadeEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final int fadeInMs;
        public final int fadeOutMs;
        public final int curve;
        public final long startMs; // Fade this part seed
        public final int kbps;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, int fadeInMs,
                int fadeOutMs, int curve, long startMs,
                int kbps, File output) {
            this.info = info;
            this.fadeInMs = Logic.clampFadeMs(fadeInMs);
            this.fadeOutMs = Logic.clampFadeMs(fadeOutMs);
            this.curve = Logic.clampFadeCurve(curve);
            this.startMs = Math.max(0, startMs);
            this.kbps = kbps;
            this.output = output;
        }

        /** Result length after any seed trim. */
        public long resultMs() {
            if (info == null) return 0;
            return Math.max(0, info.durationMs - startMs);
        }

        /** Real fade lengths on this file. */
        public long[] effectiveMs() {
            return Logic.effectiveFadeMs(fadeInMs,
                fadeOutMs, resultMs());
        }

        public long estimateBytes() {
            return Logic.audioEstimateBytes(kbps,
                resultMs(), 1f);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            if (startMs > 0
                    && startMs >= info.durationMs) {
                return "That moment is at the end of "
                    + "the file. Pick an earlier point.";
            }
            return Logic.fadePlanError(resultMs(),
                fadeInMs, fadeOutMs);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final long effectiveInMs;
        public final long effectiveOutMs;

        Output(File file, String note, long effectiveInMs,
                long effectiveOutMs) {
            this.file = file;
            this.note = note == null ? "" : note;
            this.effectiveInMs = effectiveInMs;
            this.effectiveOutMs = effectiveOutMs;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public FadeEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "fade";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null
            : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.AUDIO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.AUDIO, info.sizeBytes,
            input.resultMs(), 0, 0);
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

    /** Queue spec: fades/curve/seed ride the spec so
     *  persistence restores the same job. */
    public static Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = 1f;
        spec.audioFade = true;
        spec.fadeInMs = req.fadeInMs;
        spec.fadeOutMs = req.fadeOutMs;
        spec.fadeCurve = req.curve;
        spec.trimStartMs = req.startMs;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes());
        return spec;
    }

    /**
     * Real encoded preview sample of the result start
     * or end only, with the exact curve and lengths of
     * the plan, so the heard fade matches the drawn
     * curve. windowStartMs/windowEndMs are in result
     * time; the seed offset is added for decoding and
     * gains use result positions. Background only.
     */
    public static void makeSample(Context context,
            Request req, long windowStartMs,
            long windowEndMs, File output) throws Exception {
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context,
                req.info.uri);
        if (tracks.isEmpty()) {
            throw new Exception("No audio track to sample.");
        }
        AudioExtractEngine.Track track = tracks.get(0);
        int rate = NewTools.snapSampleRate(track.sampleRate);
        int channels = Math.max(1,
            Math.min(2, track.channels));
        long resultMs = req.resultMs();
        long[] eff = req.effectiveMs();
        long totalFrames = resultMs * rate / 1000;
        long inFrames = eff[0] * rate / 1000;
        long outFrames = eff[1] * rate / 1000;
        long windowStartFrame = windowStartMs * rate / 1000;
        AtomicBoolean stop = new AtomicBoolean(false);
        NewTools.AacEncoder encoder = null;
        try {
            encoder = new NewTools.AacEncoder(output, rate,
                channels, req.kbps * 1000, stop, null);
            final NewTools.AacEncoder enc = encoder;
            final long[] frameIndex = {windowStartFrame};
            NewTools.decodeAudioRangeToPcm(context,
                req.info.uri, req.startMs + windowStartMs,
                req.startMs + windowEndMs, rate, channels,
                (frames, frameCount) -> {
                    float[] out = new float[
                        frameCount * channels];
                    for (int i = 0; i < frameCount; i++) {
                        double g = Logic.fadeGainAt(
                            frameIndex[0] + i, totalFrames,
                            inFrames, outFrames, req.curve);
                        for (int ch = 0; ch < channels;
                                ch++) {
                            out[i * channels + ch] = (float)
                                (frames[i * channels + ch]
                                    * g);
                        }
                    }
                    frameIndex[0] += frameCount;
                    enc.accept(out, frameCount);
                }, stop, ptsUs -> { });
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
                + "track this phone can read, so it "
                + "cannot be faded.");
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
        long resultMs = req.resultMs();
        long[] eff = req.effectiveMs();
        long inFrames = eff[0] * rate / 1000;
        long outFrames = eff[1] * rate / 1000;
        NewTools.AacEncoder encoder = null;
        try {
            encoder = new NewTools.AacEncoder(req.output,
                rate, channels, req.kbps * 1000, cancelled,
                null);
            final NewTools.AacEncoder enc = encoder;
            final Logic.FadeStream stream =
                new Logic.FadeStream(channels, inFrames,
                    outFrames, req.curve);
            NewTools.decodeAudioRangeToPcm(context,
                req.info.uri, req.startMs, -1, rate,
                channels, (frames, frameCount) -> {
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
                                / Math.max(1, resultMs));
                        progress.onProgress(pct,
                            "Applying fade");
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

        // Tags/cover into the M4A, claimed only after
        // read-back (Step 14-17 pattern).
        AudioExtractEngine.writeM4aTags(req.output,
            tags.title, tags.artist, tags.album,
            tags.cover != null && tags.cover.length > 0
                ? tags.cover : null);

        StringBuilder note = new StringBuilder();
        note.append("Fade in ")
            .append(Logic.fadeSecondsLabel(eff[0])
                .toLowerCase(java.util.Locale.US))
            .append(", fade out ")
            .append(Logic.fadeSecondsLabel(eff[1])
                .toLowerCase(java.util.Locale.US))
            .append(", ")
            .append(Logic.fadeCurveLabel(req.curve)
                .toLowerCase(java.util.Locale.US))
            .append(" curve. ");
        if (Logic.fadeWasClamped(req.fadeInMs,
                req.fadeOutMs, resultMs)) {
            note.append("This file is only ")
                .append(Logic.formatDuration(resultMs))
                .append(", so the fades were shortened "
                    + "to fit inside it. ");
        }
        if (req.startMs > 0) {
            note.append("Starts at ")
                .append(Logic.formatDuration(req.startMs))
                .append(" as chosen in the player. ");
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
            note.toString().trim(), eff[0], eff[1]);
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
        if (!Logic.audioSpeedDurationOk(input.resultMs(),
                probed.durationMs)) {
            return new Verification(false, bytes, null,
                "Saved length "
                    + Logic.formatDuration(probed.durationMs)
                    + " does not match the expected "
                    + Logic.formatDuration(input.resultMs())
                    + ", so it was not kept.");
        }
        return new Verification(true, bytes, null,
            "Measured " + Logic.formatBytes(bytes)
                + ", length "
                + Logic.formatDuration(probed.durationMs)
                + ".");
    }
}
