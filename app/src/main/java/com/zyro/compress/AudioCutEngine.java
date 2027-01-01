package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.File;
import java.util.List;

/**
 * Step 12: Audio Cutter's own high-level engine.
 *
 * Two honest modes, same contract as Video Cutter:
 * - Fast copy: AAC stream copied into M4A without
 *   re-encoding, quality unchanged. A copy can only start
 *   on an encoded frame, so the real frame start (at or
 *   before the requested Start) is probed before saving
 *   and shown on screen and in the result note.
 * - Exact cut: the sound is decoded to PCM, trimmed by
 *   exact samples, optionally faded 10-50 ms at both
 *   edges to remove clicks, and re-encoded to M4A. MP3
 *   (including variable bitrate), FLAC, Opus and WAV
 *   always take this path and the screen says why;
 *   MediaMuxer cannot mux those formats, so a lossless
 *   copy of them is never promised.
 *
 * Execution reuses the Step 11 PCM pipeline
 * (AudioExtractEngine) instead of duplicating a decoder,
 * resampler and AAC sink; this engine owns probing,
 * planning, frame-boundary truth, estimates and verify.
 * Original is never overwritten.
 */
public final class AudioCutEngine
        implements ToolEngine<AudioCutEngine.Request,
            AudioCutEngine.Output> {

    public static final int MODE_FAST = 1;
    public static final int MODE_EXACT = 2;

    public static final class Request {
        public final Store.VideoInfo info;
        public final long startMs;
        public final long endMs;
        public final int mode;
        public final int kbps;
        public final int edgeFadeMs;
        public final File output;

        public Request(Store.VideoInfo info, long startMs,
                long endMs, int mode, int kbps,
                int edgeFadeMs, File output) {
            this.info = info;
            this.startMs = startMs;
            this.endMs = endMs;
            this.mode = mode;
            this.kbps = kbps;
            this.edgeFadeMs = Logic.clampEdgeFadeMs(edgeFadeMs);
            this.output = output;
        }

        public long clipMs() {
            return Math.max(0, endMs - startMs);
        }

        public boolean copyWanted() {
            return mode == MODE_FAST && edgeFadeMs <= 0;
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            if (info.audioCodec == null) {
                return "This file has no readable audio track.";
            }
            String range = Logic.audioCutError(startMs, endMs,
                info.durationMs);
            if (range != null) return range;
            if (mode == MODE_FAST && edgeFadeMs > 0) {
                return "Edge fade needs Exact cut. "
                    + "Fast copy cannot fade.";
            }
            return null;
        }

        /** Labelled estimate; copy is proportional to the
         *  source, exact is bitrate maths. 0 = unknown. */
        public long estimateBytes() {
            if (copyWanted()
                    && Logic.audioCutCopyPossible(
                        info.audioCodec)) {
                long est = Logic.cutEstimateBytes(
                    info.sizeBytes, info.durationMs, clipMs());
                return est > 0 ? est : 0;
            }
            return Logic.audioEstimateBytes(kbps, clipMs(), 1f);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final boolean copied;
        public final long realStartMs;
        public final long realEndMs;

        Output(File file, String note, boolean copied,
                long realStartMs, long realEndMs) {
            this.file = file;
            this.note = note;
            this.copied = copied;
            this.realStartMs = realStartMs;
            this.realEndMs = realEndMs;
        }
    }

    /** Real source facts for the screen, probed once. */
    public static final class Source {
        public String mime;
        public int sampleRate;
        public int channels;
        public int bitrate;
        public long frameMs = -1;
        public boolean copyPossible;
    }

    private final Context context;
    private volatile boolean cancelled;
    private AudioExtractEngine inner;

    public AudioCutEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "audioCutter";
    }

    @Override public Probe probe(Request input) {
        return new Probe(ToolRegistry.AUDIO,
            input.info.sizeBytes, input.info.durationMs, 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        long bytes = input.estimateBytes();
        return bytes > 0
            ? new Estimate(bytes, "estimate")
            : Estimate.unknown("size known after copying");
    }

    @Override public void cancel() {
        cancelled = true;
        if (inner != null) inner.cancel();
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
            } else {
                long expected = output.copied
                        && output.realEndMs > output.realStartMs
                    ? output.realEndMs - output.realStartMs
                    : input.clipMs();
                long tolerance = Math.max(300,
                    expected / 20);
                if (Math.abs(probed.durationMs - expected)
                        > tolerance) {
                    ok = false;
                    note = "Saved audio length "
                        + Logic.formatDuration(
                            probed.durationMs)
                        + " does not match the cut "
                        + Logic.formatDuration(expected)
                        + ", so it was not kept.";
                }
            }
        }
        return new Verification(ok, bytes, null, note);
    }

    /** Probe the first audio track's real facts. */
    public static Source probeSource(Context context, Uri uri) {
        Source src = new Source();
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context, uri);
        if (!tracks.isEmpty()) {
            AudioExtractEngine.Track t = tracks.get(0);
            src.mime = t.mime;
            src.sampleRate = t.sampleRate;
            src.channels = t.channels;
            src.bitrate = t.bitrate;
        }
        src.frameMs = Logic.audioFrameMs(src.mime,
            src.sampleRate);
        src.copyPossible =
            Logic.audioCutCopyPossible(src.mime);
        return src;
    }

    /**
     * Real Fast-copy start: seek to the sync sample at or
     * before the requested start (official MediaExtractor
     * SEEK_TO_PREVIOUS_SYNC) and read its presentation
     * time. -1 when it cannot be probed; the screen then
     * says the start can begin a fraction earlier instead
     * of inventing a number. Background thread only.
     */
    public static long probeRealStartMs(Context context,
            Uri uri, long requestedStartMs) {
        if (context == null || uri == null) return -1;
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            int track = -1;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    break;
                }
            }
            if (track < 0) return -1;
            ex.selectTrack(track);
            ex.seekTo(Math.max(0, requestedStartMs) * 1000,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            long ptsUs = ex.getSampleTime();
            return ptsUs < 0 ? -1 : ptsUs / 1000;
        } catch (Exception e) {
            return -1;
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
    }

    /** Queue spec for one cut; durable fields carry mode
     *  and fade so a restored job cuts exactly as chosen. */
    public Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = req.kbps * 1000;
        spec.trimStartMs = req.startMs;
        spec.trimEndMs = req.endMs;
        spec.audioCopy = req.copyWanted()
            && Logic.audioCutCopyPossible(req.info.audioCodec);
        spec.cutMode = req.mode;
        spec.edgeFadeMs = req.edgeFadeMs;
        spec.expectedOutputBytes = req.estimateBytes();
        return spec;
    }

    @Override public Output run(Request req, Progress progress)
            throws Exception {
        cancelled = false;
        String err = req.error();
        if (err != null) throw new Exception(err);
        if (req.output == null) {
            throw new Exception("Could not prepare output file.");
        }
        boolean copy = req.copyWanted()
            && Logic.audioCutCopyPossible(req.info.audioCodec);
        inner = new AudioExtractEngine(context);
        AudioExtractEngine.Output out;
        boolean copyFellBack = false;
        try {
            out = inner.run(
                new AudioExtractEngine.Request(req.info, 0,
                    Logic.EXTRACT_M4A, req.kbps, copy,
                    req.startMs, req.endMs, "", "", req.output,
                    copy ? 0 : req.edgeFadeMs),
                progress);
        } catch (Exception copyFailed) {
            if (!copy || cancelled
                    || (progress != null
                        && progress.isCancelled())
                    || "Cancelled".equals(
                        copyFailed.getMessage())) {
                throw copyFailed;
            }
            // Copy was possible on paper but this file
            // refused it: exact PCM instead, and the note
            // says so. Never a fake lossless label.
            copyFellBack = true;
            inner = new AudioExtractEngine(context);
            out = inner.run(
                new AudioExtractEngine.Request(req.info, 0,
                    Logic.EXTRACT_M4A, req.kbps, false,
                    req.startMs, req.endMs, "", "", req.output,
                    req.edgeFadeMs),
                progress);
        }
        if (cancelled
                || (progress != null
                    && progress.isCancelled())) {
            req.output.delete();
            throw new Exception("Cancelled");
        }
        StringBuilder note = new StringBuilder();
        if (out.copied) {
            note.append(Logic.audioCutCopyNote(req.startMs,
                out.realStartMs)).append(' ');
            if (out.realEndMs > out.realStartMs) {
                note.append("Real end ")
                    .append(Logic.formatDuration(
                        out.realEndMs))
                    .append(". ");
            }
        } else {
            if (copyFellBack) {
                note.append("Fast copy was not possible for "
                    + "this file, so the cut was exact "
                    + "re-encoded instead. ");
            } else if (req.mode == MODE_FAST) {
                note.append("Fast copy is not possible for "
                    + Logic.audioCodecLabel(req.info.audioCodec)
                    + " into M4A, so the cut was exact "
                    + "re-encoded instead. ");
            } else {
                note.append("Exact cut at ")
                    .append(Logic.formatDuration(req.startMs))
                    .append(" to ")
                    .append(Logic.formatDuration(req.endMs))
                    .append(". ");
            }
            if (req.edgeFadeMs > 0) {
                note.append(req.edgeFadeMs)
                    .append(" ms edge fade applied. ");
            }
        }
        Output result = new Output(out.file,
            note.toString().trim(), out.copied,
            out.realStartMs, out.realEndMs);
        Verification v = verify(req, result);
        if (!v.ok) {
            req.output.delete();
            throw new Exception(v.note);
        }
        if (progress != null) {
            progress.onProgress(99, "Cut ready");
        }
        return result;
    }
}
