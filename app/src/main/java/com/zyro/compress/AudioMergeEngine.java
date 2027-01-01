package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 13: Audio Merger's own high-level engine.
 *
 * Every track is decoded to PCM and streamed (never held
 * whole in memory) through one mixer into one AAC encode:
 * - common sample rate (highest track rate, AAC ceiling
 *   48 kHz, or the user's pick) and common channels
 *   (stereo if any track is stereo; mono is duplicated
 *   into both ears honestly, never fake width, and a
 *   mono first track no longer silently makes the whole
 *   merge mono);
 * - joins are Clean, a silence Gap, or an equal-power
 *   Crossfade (cos/sin gains, squared sum 1, so unrelated
 *   tracks keep steady level), 0-10 s, capped at half of
 *   each neighbouring track and shown at its real length;
 * - optional loudness match measures each track's RMS and
 *   peak first (streaming), then applies a capped,
 *   peak-safe gain toward the median RMS. Labelled
 *   measured, never a guess;
 * - a broken track is named before anything is encoded,
 *   never silently skipped (the total length would lie).
 *
 * Output is M4A (AAC) to Music/ZyroCompress through the
 * shared queue: notification, SaveVerify, 100% only after
 * the saved file is measured. Originals never touched.
 */
public final class AudioMergeEngine
        implements ToolEngine<AudioMergeEngine.Request,
            AudioMergeEngine.Output> {

    public static final class Request {
        public final List<Uri> uris;
        public final int joinMode;
        public final int joinMs;
        public final boolean loudness;
        public final int kbps;
        public final int chosenRate;     // 0 = auto
        public final int chosenChannels; // 0 auto, 1, 2
        public final File output;

        public Request(List<Uri> uris, int joinMode, int joinMs,
                boolean loudness, int kbps, int chosenRate,
                int chosenChannels, File output) {
            this.uris = uris == null ? new ArrayList<>()
                : new ArrayList<>(uris);
            this.joinMode = joinMode
                    == Logic.AUDIO_JOIN_CROSSFADE
                ? Logic.AUDIO_JOIN_CROSSFADE
                : Logic.AUDIO_JOIN_GAP;
            this.joinMs = Logic.clampAudioJoinMs(joinMs);
            this.loudness = loudness;
            this.kbps = kbps;
            this.chosenRate = chosenRate;
            this.chosenChannels = chosenChannels;
            this.output = output;
        }

        public String error() {
            return Logic.audioMergeError(uris.size());
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final long totalMs;
        public final float[] gains;

        Output(File file, String note, long totalMs,
                float[] gains) {
            this.file = file;
            this.note = note;
            this.totalMs = totalMs;
            this.gains = gains;
        }
    }

    /** Real per-track facts for the screen, probed once
     *  in the background. error != null = broken track,
     *  named, merge blocked until removed. */
    public static final class TrackProbe {
        public Uri uri;
        public String name;
        public String mime;
        public int sampleRate;
        public int channels;
        public long durationMs;
        public long sizeBytes;
        public String error;
    }

    /** The plan the screen shows and the engine runs:
     *  one source of truth, no screen/engine drift. */
    public static final class Plan {
        public int rate;
        public int channels;
        public long totalMs = -1;
        public long estimateBytes;
        public long[] joinPointsMs = new long[0];
        public long[] effectiveFadeMs = new long[0];
        public boolean anyMono;
        public boolean anySurround;
        public boolean anyResample;
        public String error;
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public AudioMergeEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "audioMerger";
    }

    @Override public Probe probe(Request input) {
        List<TrackProbe> probes = probeAll(context, input.uris);
        long size = 0;
        long[] durations = durationsOf(probes);
        for (TrackProbe p : probes) {
            size += Math.max(0, p.sizeBytes);
        }
        long total = Logic.audioMergeTotalMs(durations,
            input.joinMode, input.joinMs);
        return new Probe(ToolRegistry.AUDIO, size,
            Math.max(0, total), 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        long bytes = Logic.audioEstimateBytes(input.kbps,
            probe.durationMs, 1f);
        return bytes > 0
            ? new Estimate(bytes, "estimate")
            : Estimate.unknown("size known after merging");
    }

    @Override public void cancel() {
        cancelled.set(true);
    }

    @Override public Verification verify(Request input,
            Output output) {
        long bytes = output.file == null
            ? 0 : output.file.length();
        boolean ok = bytes > 0;
        String note = output.note;
        if (ok) {
            Store.VideoInfo probed = Store.videoInfo(context,
                Uri.fromFile(output.file));
            if (probed == null || probed.durationMs <= 0
                    || probed.audioCodec == null) {
                ok = false;
                note = "Saved audio could not be read back.";
            } else if (output.totalMs > 0) {
                long tolerance = Math.max(600,
                    output.totalMs / 50);
                if (Math.abs(probed.durationMs
                        - output.totalMs) > tolerance) {
                    ok = false;
                    note = "Saved audio length "
                        + Logic.formatDuration(
                            probed.durationMs)
                        + " does not match the merged length "
                        + Logic.formatDuration(output.totalMs)
                        + ", so it was not kept.";
                }
            }
        }
        return new Verification(ok, bytes, null, note);
    }

    // ------------------------------------------------ probe/plan

    public static List<TrackProbe> probeAll(Context context,
            List<Uri> uris) {
        List<TrackProbe> out = new ArrayList<>();
        if (uris == null) return out;
        for (Uri uri : uris) {
            TrackProbe p = new TrackProbe();
            p.uri = uri;
            try {
                Store.VideoInfo info =
                    Store.videoInfo(context, uri);
                if (info != null) {
                    p.name = info.name;
                    p.sizeBytes = info.sizeBytes;
                    p.durationMs = info.durationMs;
                }
            } catch (Exception ignored) {}
            NewTools.AudioInfo audio =
                NewTools.probeAudio(context, uri);
            p.mime = audio.mime;
            p.sampleRate = audio.sampleRate;
            p.channels = audio.channels;
            if (audio.durationMs > 0) {
                p.durationMs = audio.durationMs;
            }
            if (p.name == null || p.name.isEmpty()) {
                String seg = uri == null ? null
                    : uri.getLastPathSegment();
                p.name = seg == null ? "Audio" : seg;
            }
            if (!audio.hasAudio()) {
                p.error = "Could not read this track.";
            } else if (p.durationMs <= 0) {
                p.error = "No readable length in this track.";
            }
            out.add(p);
        }
        return out;
    }

    static long[] durationsOf(List<TrackProbe> probes) {
        long[] durations = new long[probes.size()];
        for (int i = 0; i < probes.size(); i++) {
            durations[i] = probes.get(i).durationMs;
        }
        return durations;
    }

    public static Plan plan(List<TrackProbe> probes,
            int joinMode, int joinMs, int kbps,
            int chosenRate, int chosenChannels) {
        Plan plan = new Plan();
        if (probes == null || probes.isEmpty()) {
            plan.error = Logic.audioMergeError(0);
            return plan;
        }
        plan.error = Logic.audioMergeError(probes.size());
        int[] rates = new int[probes.size()];
        int[] channels = new int[probes.size()];
        for (int i = 0; i < probes.size(); i++) {
            TrackProbe p = probes.get(i);
            rates[i] = p.sampleRate;
            channels[i] = p.channels;
            if (p.channels == 1) plan.anyMono = true;
            if (p.channels > 2) plan.anySurround = true;
            if (plan.error == null && p.error != null) {
                plan.error = "Track " + (i + 1) + " ("
                    + p.name + ") could not be read. "
                    + "Remove it to continue.";
            }
        }
        plan.rate = NewTools.snapSampleRate(
            Logic.audioMergeRate(chosenRate, rates));
        plan.channels = Logic.audioMergeChannels(
            chosenChannels, channels);
        for (int r : rates) {
            if (r > 0 && r != plan.rate) {
                plan.anyResample = true;
            }
        }
        long[] durations = durationsOf(probes);
        plan.totalMs = Logic.audioMergeTotalMs(durations,
            joinMode, joinMs);
        plan.joinPointsMs = Logic.audioMergeJoinPointsMs(
            durations, joinMode, joinMs);
        plan.effectiveFadeMs =
            new long[Math.max(0, probes.size() - 1)];
        if (joinMode == Logic.AUDIO_JOIN_CROSSFADE) {
            for (int i = 0;
                    i < plan.effectiveFadeMs.length; i++) {
                plan.effectiveFadeMs[i] =
                    Logic.audioCrossfadeMs(joinMs,
                        durations[i], durations[i + 1]);
            }
        }
        plan.estimateBytes = plan.totalMs > 0
            ? Logic.audioEstimateBytes(kbps, plan.totalMs, 1f)
            : 0;
        return plan;
    }

    /** Queue spec; durable fields carry the whole merge
     *  so a restored job merges exactly as chosen. */
    public Engine.JobSpec specFor(Request req, Plan plan) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.uris.isEmpty() ? null
            : req.uris.get(0);
        spec.mergeInputs = new ArrayList<>(req.uris);
        spec.audioMerge = true;
        spec.audioJoinMode = req.joinMode;
        spec.audioJoinMs = req.joinMs;
        spec.audioLoudness = req.loudness;
        spec.audioRate = req.chosenRate;
        spec.audioChannels = req.chosenChannels;
        spec.removeVideo = true;
        spec.audioBitrate = req.kbps * 1000;
        spec.expectedOutputBytes = plan == null ? 0
            : plan.estimateBytes;
        return spec;
    }

    // ------------------------------------------------ run

    @Override public Output run(Request req, Progress progress)
            throws Exception {
        cancelled.set(false);
        String err = req.error();
        if (err != null) throw new Exception(err);
        if (req.output == null) {
            throw new Exception("Could not prepare output file.");
        }
        List<TrackProbe> probes = probeAll(context, req.uris);
        Plan plan = plan(probes, req.joinMode, req.joinMs,
            req.kbps, req.chosenRate, req.chosenChannels);
        if (plan.error != null) throw new Exception(plan.error);

        float[] gains = new float[probes.size()];
        java.util.Arrays.fill(gains, 1f);
        if (req.loudness) {
            measureLoudness(req, probes, plan, gains, progress);
        }
        checkCancelled(progress);

        NewTools.prepareOutput(req.output);
        NewTools.AacEncoder encoder = null;
        Mixer mixer = null;
        try {
            encoder = new NewTools.AacEncoder(req.output,
                plan.rate, plan.channels, req.kbps * 1000,
                cancelled, null);
            mixer = new Mixer(encoder, plan.channels,
                plan.rate, plan.totalMs, req.loudness,
                progress);
            long gapFrames = req.joinMode
                    == Logic.AUDIO_JOIN_GAP
                ? Logic.clampAudioJoinMs(req.joinMs)
                    * (long) plan.rate / 1000
                : 0;
            for (int i = 0; i < probes.size(); i++) {
                checkCancelled(progress);
                if (i > 0 && gapFrames > 0) {
                    mixer.silence(gapFrames);
                }
                long fadeInMs = i == 0 ? 0
                    : plan.effectiveFadeMs[i - 1];
                long fadeOutMs = i == probes.size() - 1 ? 0
                    : plan.effectiveFadeMs[i];
                mixer.beginTrack(gains[i],
                    fadeInMs * plan.rate / 1000,
                    fadeOutMs * plan.rate / 1000);
                final int index = i;
                try {
                    NewTools.decodeAudioToPcm(context,
                        probes.get(i).uri, plan.rate,
                        plan.channels, mixer, cancelled,
                        ptsUs -> { });
                } catch (Exception decodeFailed) {
                    if (cancelled.get()
                            || isCancelled(progress)) {
                        throw new Exception("Cancelled");
                    }
                    throw new Exception("Track " + (index + 1)
                        + " (" + probes.get(index).name
                        + ") could not be read: "
                        + decodeFailed.getMessage(),
                        decodeFailed);
                }
                if (mixer.trackFrames() <= 0) {
                    throw new Exception("Track " + (i + 1)
                        + " (" + probes.get(i).name
                        + ") produced no sound, so the merge "
                        + "was not saved short.");
                }
                mixer.endTrack();
                report(progress, mixer.percent(),
                    "Merging track " + (i + 1) + " of "
                        + probes.size());
            }
            mixer.flushOut();
            File result = encoder.finish();
            encoder = null;
            Output out = new Output(result,
                noteFor(req, probes, plan, gains),
                plan.totalMs, gains);
            Verification v = verify(req, out);
            if (!v.ok) {
                req.output.delete();
                throw new Exception(v.note);
            }
            report(progress, 99, "Merged");
            return out;
        } catch (Exception e) {
            if (encoder != null) encoder.abort();
            else req.output.delete();
            throw e;
        }
    }

    private String noteFor(Request req,
            List<TrackProbe> probes, Plan plan,
            float[] gains) {
        StringBuilder note = new StringBuilder();
        note.append(probes.size()).append(" tracks merged");
        if (req.joinMode == Logic.AUDIO_JOIN_CROSSFADE
                && req.joinMs > 0) {
            long shortest = Long.MAX_VALUE;
            for (long f : plan.effectiveFadeMs) {
                shortest = Math.min(shortest, f);
            }
            note.append(" with ")
                .append(Logic.audioJoinMsLabel(req.joinMs))
                .append(" equal-power crossfades");
            if (shortest < req.joinMs) {
                note.append(" (shortest join ")
                    .append(Logic.formatDuration(shortest))
                    .append(" where a track is short)");
            }
        } else if (req.joinMs > 0) {
            note.append(" with ")
                .append(Logic.audioJoinMsLabel(req.joinMs))
                .append(" silence between tracks");
        } else {
            note.append(" with clean joins");
        }
        note.append(". ");
        if (req.loudness) {
            float min = Float.MAX_VALUE;
            float max = 0;
            for (float g : gains) {
                min = Math.min(min, g);
                max = Math.max(max, g);
            }
            note.append("Loudness matched from measured "
                + "track levels (")
                .append(Logic.gainDbLabel(min))
                .append(" to ")
                .append(Logic.gainDbLabel(max))
                .append(", peak-safe). ");
        }
        note.append(plan.channels == 2 ? "Stereo" : "Mono")
            .append(" M4A at ")
            .append(String.format(java.util.Locale.US,
                "%.1f", plan.rate / 1000.0))
            .append(" kHz, ").append(req.kbps)
            .append(" kbps. ");
        if (plan.anyMono && plan.channels == 2) {
            note.append("Mono tracks play in both ears. ");
        }
        if (plan.anySurround) {
            note.append("Surround tracks were mixed to "
                + "stereo front channels. ");
        }
        if (plan.anyResample) {
            note.append("Tracks were resampled to one "
                + "rate; pitch and speed are unchanged. ");
        }
        return note.toString().trim();
    }

    /** First pass: stream-decode each track measuring RMS
     *  and peak, then capped peak-safe gains to the median.
     *  Nothing is stored; a broken track fails here by
     *  name, before any encode. */
    private void measureLoudness(Request req,
            List<TrackProbe> probes, Plan plan,
            float[] gains, Progress progress) throws Exception {
        double[] rms = new double[probes.size()];
        double[] peak = new double[probes.size()];
        for (int i = 0; i < probes.size(); i++) {
            checkCancelled(progress);
            report(progress,
                (int) (i * 25L / probes.size()),
                "Measuring loudness, track " + (i + 1)
                    + " of " + probes.size());
            final double[] sumSq = {0};
            final double[] pk = {0};
            final long[] samples = {0};
            try {
                NewTools.decodeAudioToPcm(context,
                    probes.get(i).uri, plan.rate,
                    plan.channels, (frames, frameCount) -> {
                        int count = frameCount * plan.channels;
                        for (int s = 0; s < count; s++) {
                            double v = frames[s];
                            sumSq[0] += v * v;
                            double a = Math.abs(v);
                            if (a > pk[0]) pk[0] = a;
                        }
                        samples[0] += count;
                        if (isCancelled(progress)) {
                            cancelled.set(true);
                        }
                    }, cancelled, ptsUs -> { });
            } catch (Exception decodeFailed) {
                if (cancelled.get() || isCancelled(progress)) {
                    throw new Exception("Cancelled");
                }
                throw new Exception("Track " + (i + 1) + " ("
                    + probes.get(i).name
                    + ") could not be read: "
                    + decodeFailed.getMessage(),
                    decodeFailed);
            }
            if (samples[0] <= 0) {
                throw new Exception("Track " + (i + 1)
                    + " (" + probes.get(i).name
                    + ") produced no sound.");
            }
            rms[i] = samples[0] > 0
                ? Math.sqrt(sumSq[0] / samples[0]) : 0;
            peak[i] = pk[0];
        }
        double target = Logic.loudnessTargetRms(rms);
        for (int i = 0; i < probes.size(); i++) {
            gains[i] = Logic.loudnessGain(rms[i], peak[i],
                target);
        }
    }

    /** Measure one track's gain set for the screen/preview
     *  without merging. Background thread only. */
    public static float[] measureGains(Context context,
            List<TrackProbe> probes, Plan plan,
            AtomicBoolean cancel) throws Exception {
        AudioMergeEngine engine = new AudioMergeEngine(context);
        Request req = new Request(new ArrayList<>(),
            Logic.AUDIO_JOIN_GAP, 0, true, 192, 0, 0, null);
        float[] gains = new float[probes.size()];
        java.util.Arrays.fill(gains, 1f);
        if (cancel != null && cancel.get()) return gains;
        engine.measureLoudness(req, probes, plan, gains, null);
        return gains;
    }

    // ------------------------------------------------ join preview

    /**
     * Render the real join transition to PCM for preview:
     * up to 4 s of the outgoing tail, the actual gap or
     * equal-power crossfade with the chosen gains, then
     * up to 4 s of the incoming head. What plays is what
     * the merge will sound like at that join.
     * Returns interleaved float frames at plan rate.
     */
    public static float[] renderJoinPreview(Context context,
            TrackProbe prev, TrackProbe next, Plan plan,
            int joinMode, int joinMs, float prevGain,
            float nextGain) throws Exception {
        int rate = plan.rate;
        int channels = plan.channels;
        long fadeMs = joinMode == Logic.AUDIO_JOIN_CROSSFADE
            ? Logic.audioCrossfadeMs(joinMs, prev.durationMs,
                next.durationMs)
            : 0;
        long gapMs = joinMode == Logic.AUDIO_JOIN_GAP
            ? Logic.clampAudioJoinMs(joinMs) : 0;
        long prevWindowMs = Math.min(prev.durationMs,
            4000 + fadeMs);
        long nextWindowMs = Math.min(next.durationMs,
            4000 + fadeMs);
        float[] prevPcm = decodeWindow(context, prev.uri,
            Math.max(0, prev.durationMs - prevWindowMs),
            prev.durationMs, rate, channels, prevGain);
        float[] nextPcm = decodeWindow(context, next.uri, 0,
            nextWindowMs, rate, channels, nextGain);
        int prevFrames = prevPcm.length / channels;
        int nextFrames = nextPcm.length / channels;
        int fadeFrames = (int) Math.min(
            fadeMs * rate / 1000,
            Math.min(prevFrames, nextFrames));
        int gapFrames = (int) (gapMs * rate / 1000);
        int totalFrames = prevFrames + gapFrames + nextFrames
            - fadeFrames;
        float[] out = new float[Math.max(0, totalFrames)
            * channels];
        int prevKeep = prevFrames - fadeFrames;
        System.arraycopy(prevPcm, 0, out, 0,
            prevKeep * channels);
        int at = prevKeep;
        for (int i = 0; i < fadeFrames; i++) {
            float[] g = Logic.crossfadeGains(
                (i + 0.5) / (double) fadeFrames);
            for (int c = 0; c < channels; c++) {
                out[(at + i) * channels + c] =
                    prevPcm[(prevKeep + i) * channels + c] * g[0]
                    + nextPcm[i * channels + c] * g[1];
            }
        }
        at += fadeFrames + gapFrames;
        int nextKeep = nextFrames - fadeFrames;
        if (nextKeep > 0) {
            System.arraycopy(nextPcm, fadeFrames * channels,
                out, at * channels, nextKeep * channels);
        }
        return out;
    }

    private static float[] decodeWindow(Context context,
            Uri uri, long startMs, long endMs, int rate,
            int channels, float gain) throws Exception {
        final java.util.ArrayList<float[]> chunks =
            new ArrayList<>();
        final int[] total = {0};
        NewTools.decodeAudioRangeToPcm(context, uri, startMs,
            endMs, rate, channels, (frames, frameCount) -> {
                float[] copy = new float[frameCount * channels];
                for (int i = 0; i < copy.length; i++) {
                    copy[i] = frames[i] * gain;
                }
                chunks.add(copy);
                total[0] += copy.length;
            }, new AtomicBoolean(false), ptsUs -> { });
        float[] out = new float[total[0]];
        int at = 0;
        for (float[] chunk : chunks) {
            System.arraycopy(chunk, 0, out, at, chunk.length);
            at += chunk.length;
        }
        return out;
    }

    // ------------------------------------------------ mixer

    /**
     * Streaming mixer sink. The outgoing tail (next join's
     * crossfade) is held back in a ring buffer; the
     * incoming head is mixed over it with equal-power
     * gains. Memory is bounded by one crossfade (max
     * 10 s) plus one output chunk, however long the
     * tracks are.
     */
    static final class Mixer implements NewTools.PcmSink {
        private final NewTools.AacEncoder encoder;
        private final int channels;
        private final int rate;
        private final long totalMs;
        private final boolean loudnessPhase;
        private final Progress progress;
        private float gain = 1f;
        private long fadeInFrames;
        private long fadeOutFrames;
        private long inPos;
        private float[] held = new float[0];
        private int heldFrames;
        private float[] ring = new float[0];
        private int ringHead;
        private int ringCount;
        private final float[] outBuf;
        private int outFrames;
        long emittedFrames;

        long trackFrames() { return inPos; }

        Mixer(NewTools.AacEncoder encoder, int channels,
                int rate, long totalMs, boolean loudnessPhase,
                Progress progress) {
            this.encoder = encoder;
            this.channels = channels;
            this.rate = rate;
            this.totalMs = totalMs;
            this.loudnessPhase = loudnessPhase;
            this.progress = progress;
            this.outBuf = new float[8192 * channels];
        }

        void beginTrack(float trackGain, long fadeIn,
                long fadeOut) {
            gain = trackGain;
            fadeInFrames = fadeIn;
            fadeOutFrames = fadeOut;
            inPos = 0;
            ring = new float[(int) Math.max(0, fadeOut)
                * channels];
            ringHead = 0;
            ringCount = 0;
        }

        @Override public void accept(float[] frames,
                int frameCount) throws Exception {
            if (progress != null && progress.isCancelled()) {
                throw new Exception("Cancelled");
            }
            for (int i = 0; i < frameCount; i++) {
                if (inPos < fadeInFrames && heldFrames > 0) {
                    float[] g = Logic.crossfadeGains(
                        (inPos + 0.5) / (double) fadeInFrames);
                    for (int c = 0; c < channels; c++) {
                        float heldSample = inPos < heldFrames
                            ? held[(int) inPos * channels + c]
                            : 0f;
                        emit(heldSample * g[0]
                            + frames[i * channels + c]
                                * gain * g[1], c);
                    }
                    finishFrame();
                } else if (fadeOutFrames > 0) {
                    if (ringCount == fadeOutFrames) {
                        emitRingOldest();
                    }
                    int slot = (int) ((ringHead + ringCount)
                        % fadeOutFrames);
                    for (int c = 0; c < channels; c++) {
                        ring[slot * channels + c] =
                            frames[i * channels + c] * gain;
                    }
                    ringCount++;
                } else {
                    for (int c = 0; c < channels; c++) {
                        emit(frames[i * channels + c] * gain, c);
                    }
                    finishFrame();
                }
                inPos++;
            }
        }

        void endTrack() throws Exception {
            if (inPos < fadeInFrames && heldFrames > 0) {
                // Decoded shorter than its stated length:
                // fade the rest of the held tail out alone,
                // honestly, instead of dropping it.
                for (long pos = inPos; pos < heldFrames;
                        pos++) {
                    float[] g = Logic.crossfadeGains(
                        (pos + 0.5) / (double) fadeInFrames);
                    for (int c = 0; c < channels; c++) {
                        emit(held[(int) pos * channels + c]
                            * g[0], c);
                    }
                    finishFrame();
                }
                held = new float[0];
                heldFrames = 0;
                return;
            }
            held = new float[ringCount * channels];
            heldFrames = ringCount;
            for (int i = 0; i < ringCount; i++) {
                int slot = (int) ((ringHead + i)
                    % Math.max(1, fadeOutFrames));
                System.arraycopy(ring, slot * channels, held,
                    i * channels, channels);
            }
            ringCount = 0;
            ringHead = 0;
        }

        void silence(long frames) throws Exception {
            flushOut();
            encoder.acceptSilence(frames);
            emittedFrames += frames;
        }

        void flushOut() throws Exception {
            if (outFrames > 0) {
                encoder.accept(outBuf, outFrames);
                outFrames = 0;
            }
        }

        int percent() {
            if (totalMs <= 0 || rate <= 0) return 50;
            long totalFrames = totalMs * rate / 1000;
            if (totalFrames <= 0) return 50;
            int base = loudnessPhase ? 25 : 0;
            int span = loudnessPhase ? 74 : 99;
            long done = Math.min(emittedFrames, totalFrames);
            return base + (int) (done * span / totalFrames);
        }

        private void emitRingOldest() throws Exception {
            for (int c = 0; c < channels; c++) {
                emit(ring[ringHead * channels + c], c);
            }
            finishFrame();
            ringHead = (int) ((ringHead + 1) % fadeOutFrames);
            ringCount--;
        }

        private void emit(float sample, int channel) {
            outBuf[outFrames * channels + channel] =
                Math.max(-1f, Math.min(1f, sample));
        }

        private void finishFrame() throws Exception {
            outFrames++;
            emittedFrames++;
            if (outFrames >= 8192) flushOut();
        }
    }

    private boolean isCancelled(Progress progress) {
        return progress != null && progress.isCancelled();
    }

    private void checkCancelled(Progress progress)
            throws Exception {
        if (cancelled.get() || isCancelled(progress)) {
            cancelled.set(true);
            throw new Exception("Cancelled");
        }
    }

    private void report(Progress progress, int percent,
            String stage) {
        if (progress != null) {
            progress.onProgress(
                Math.max(0, Math.min(99, percent)), stage);
        }
    }
}
