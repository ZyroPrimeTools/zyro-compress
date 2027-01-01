package com.zyro.compress;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;

import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.vorbis.VorbisComment;
import androidx.media3.muxer.BufferInfo;
import androidx.media3.muxer.OggMuxer;
import androidx.media3.muxer.SeekableMuxerOutput;
import androidx.media3.muxer.WavMuxer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 11: Video Converter's own high-level engine.
 * Video in, audio out in M4A / WAV / Opus / MP3.
 *
 * - AAC source into M4A can stream-copy with no
 *   re-encoding when the user picks Fast copy.
 * - Every other path decodes the chosen audio track to
 *   PCM16 with the phone decoder, trims by exact frames,
 *   then encodes: AAC (MediaCodec + MP4 muxer), WAV
 *   (Media3 WavMuxer), Opus (MediaCodec + Media3
 *   OggMuxer, only where an Opus encoder exists), MP3
 *   (LAME, LGPL). An AAC file is never named .mp3.
 * - Title/artist are written as real tags per format:
 *   M4A ilst, WAV INFO, Opus Vorbis comment, MP3 ID3v2.
 * - Original is never overwritten; output is a new file
 *   the queue saves to Music/ZyroCompress and verifies.
 */
public final class AudioExtractEngine
        implements ToolEngine<AudioExtractEngine.Request,
            AudioExtractEngine.Output> {

    public static final class Track {
        public final int index;       // extractor track index
        public final int ordinal;     // 0-based among audio
        public final String mime;
        public final String language;
        public final int channels;
        public final int sampleRate;
        public final int bitrate;     // 0 unknown

        Track(int index, int ordinal, String mime,
                String language, int channels,
                int sampleRate, int bitrate) {
            this.index = index;
            this.ordinal = ordinal;
            this.mime = mime;
            this.language = language;
            this.channels = channels;
            this.sampleRate = sampleRate;
            this.bitrate = bitrate;
        }

        public String label() {
            StringBuilder sb = new StringBuilder();
            sb.append("Track ").append(ordinal + 1)
                .append(" · ")
                .append(Logic.audioCodecLabel(mime));
            if (language != null && !language.isEmpty()
                    && !"und".equals(language)) {
                sb.append(" · ").append(language);
            }
            if (channels > 0) {
                sb.append(" · ").append(channels == 1
                    ? "mono" : channels == 2 ? "stereo"
                    : channels + " channels");
            }
            if (sampleRate > 0) {
                sb.append(" · ").append(sampleRate / 1000)
                    .append(" kHz");
            }
            if (bitrate > 0) {
                sb.append(" · ").append(bitrate / 1000)
                    .append(" kbps");
            }
            return sb.toString();
        }
    }

    public static final class Request {
        public final Store.VideoInfo info;
        public final int trackOrdinal;
        public final int format;
        public final int kbps;
        public final boolean copy;
        public final long trimStartMs;
        public final long trimEndMs;
        public final String title;
        public final String artist;
        public final File output;
        /** Step 12: anti-click edge fade, encode path only.
         *  0 = off. Copy never fades and never claims to. */
        public final int edgeFadeMs;
        /** Step 14: album + cover carried from the source
         *  where the format allows (M4A covr, MP3 APIC,
         *  Opus picture comment; WAV drops cover). */
        public final String album;
        public final byte[] cover;

        public Request(Store.VideoInfo info, int trackOrdinal,
                int format, int kbps, boolean copy,
                long trimStartMs, long trimEndMs,
                String title, String artist, File output) {
            this(info, trackOrdinal, format, kbps, copy,
                trimStartMs, trimEndMs, title, artist, output, 0);
        }

        public Request(Store.VideoInfo info, int trackOrdinal,
                int format, int kbps, boolean copy,
                long trimStartMs, long trimEndMs,
                String title, String artist, File output,
                int edgeFadeMs) {
            this.info = info;
            this.trackOrdinal = trackOrdinal;
            this.format = format;
            this.kbps = kbps;
            this.copy = copy;
            this.trimStartMs = trimStartMs;
            this.trimEndMs = trimEndMs;
            this.title = title == null ? "" : title.trim();
            this.artist = artist == null ? "" : artist.trim();
            this.output = output;
            this.edgeFadeMs = Logic.clampEdgeFadeMs(edgeFadeMs);
            this.album = "";
            this.cover = null;
        }

        public Request(Store.VideoInfo info, int trackOrdinal,
                int format, int kbps, boolean copy,
                long trimStartMs, long trimEndMs,
                String title, String artist, File output,
                int edgeFadeMs, String album, byte[] cover) {
            this.info = info;
            this.trackOrdinal = trackOrdinal;
            this.format = format;
            this.kbps = kbps;
            this.copy = copy;
            this.trimStartMs = trimStartMs;
            this.trimEndMs = trimEndMs;
            this.title = title == null ? "" : title.trim();
            this.artist = artist == null ? "" : artist.trim();
            this.output = output;
            this.edgeFadeMs = Logic.clampEdgeFadeMs(edgeFadeMs);
            this.album = album == null ? "" : album.trim();
            this.cover = cover;
        }

        public long clipMs() {
            return Math.max(0, trimEndMs - trimStartMs);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick a video first.";
            }
            if (info.audioCodec == null
                    && info.audioTracks <= 0) {
                return Logic.extractNoAudioMessage();
            }
            if (clipMs() < 200) {
                return "Selection is too short. Keep at "
                    + "least a moment of audio.";
            }
            if (format == Logic.EXTRACT_MP3
                    && !LameMp3.available()) {
                return "MP3 is not available on this phone. "
                    + "Choose M4A, WAV or Opus.";
            }
            if (format == Logic.EXTRACT_OPUS
                    && !hasOpusEncoder()) {
                return "This phone has no Opus encoder. "
                    + "Choose M4A, WAV or MP3.";
            }
            return null;
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final boolean copied;
        /** Step 12: real first/last copied sample times
         *  for stream copy; -1 when not a copy. */
        public final long realStartMs;
        public final long realEndMs;

        Output(File file, String note, boolean copied) {
            this(file, note, copied, -1, -1);
        }

        Output(File file, String note, boolean copied,
                long realStartMs, long realEndMs) {
            this.file = file;
            this.note = note;
            this.copied = copied;
            this.realStartMs = realStartMs;
            this.realEndMs = realEndMs;
        }
    }

    private final Context context;
    private volatile boolean cancelled;

    public AudioExtractEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "videoConverter";
    }

    @Override public Probe probe(Request input) {
        return new Probe(ToolRegistry.VIDEO,
            input.info.sizeBytes, input.info.durationMs,
            input.info.width, input.info.height);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        List<Track> tracks = probeTracks(context,
            input.info.uri);
        Track t = pickTrack(tracks, input.trackOrdinal);
        long bytes = Logic.extractEstimateBytes(input.format,
            input.copy, input.kbps, input.clipMs(),
            t == null ? 0 : t.sampleRate,
            t == null ? 0 : t.channels,
            t == null ? 0 : t.bitrate / 1000);
        return bytes > 0
            ? new Estimate(bytes, "estimate")
            : Estimate.unknown(
                "size known after copying");
    }

    @Override public void cancel() {
        cancelled = true;
    }

    @Override public Verification verify(Request input,
            Output output) {
        long bytes = output.file == null
            ? 0 : output.file.length();
        boolean ok = bytes > 0;
        String note = output.note;
        if (ok) {
            // Measured truth: the saved audio must probe as
            // audio with a real duration.
            Store.VideoInfo probed = Store.videoInfo(context,
                Uri.fromFile(output.file));
            if (probed == null || probed.durationMs <= 0
                    || probed.audioCodec == null) {
                ok = false;
                note = "Saved audio could not be read back.";
            }
        }
        return new Verification(ok, bytes, null, note);
    }

    /** Every audio track in the file, in file order. */
    public static List<Track> probeTracks(Context context,
            Uri uri) {
        List<Track> out = new ArrayList<>();
        if (context == null || uri == null) return out;
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            int ordinal = 0;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null
                        || !mime.startsWith("audio/")) {
                    continue;
                }
                out.add(new Track(i, ordinal++, mime,
                    f.containsKey(MediaFormat.KEY_LANGUAGE)
                        ? f.getString(MediaFormat.KEY_LANGUAGE)
                        : null,
                    f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                        ? f.getInteger(
                            MediaFormat.KEY_CHANNEL_COUNT) : 0,
                    f.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                        ? f.getInteger(
                            MediaFormat.KEY_SAMPLE_RATE) : 0,
                    f.containsKey(MediaFormat.KEY_BIT_RATE)
                        ? f.getInteger(MediaFormat.KEY_BIT_RATE)
                        : 0));
            }
        } catch (Exception ignored) {
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
        return out;
    }

    static Track pickTrack(List<Track> tracks, int ordinal) {
        if (tracks == null || tracks.isEmpty()) return null;
        int idx = Logic.extractDefaultTrack(tracks.size(),
            ordinal);
        return idx < 0 ? null : tracks.get(idx);
    }

    private static Boolean opusEncoderCache;

    /** True only when this phone truly has an Opus encoder. */
    public static boolean hasOpusEncoder() {
        if (opusEncoderCache != null) return opusEncoderCache;
        boolean found = false;
        try {
            MediaCodecList list = new MediaCodecList(
                MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type
                        : info.getSupportedTypes()) {
                    if ("audio/opus".equalsIgnoreCase(type)) {
                        found = true;
                    }
                }
            }
        } catch (Exception ignored) {}
        opusEncoderCache = found;
        return found;
    }

    @Override public Output run(Request req, Progress progress)
            throws Exception {
        cancelled = false;
        String err = req.error();
        if (err != null) throw new Exception(err);
        List<Track> tracks = probeTracks(context,
            req.info.uri);
        if (tracks.isEmpty()) {
            throw new Exception(
                Logic.extractNoAudioMessage());
        }
        Track track = pickTrack(tracks, req.trackOrdinal);
        if (track == null) {
            throw new Exception(
                Logic.extractNoAudioMessage());
        }
        if (req.output.exists() && !req.output.delete()) {
            throw new Exception(
                "Could not prepare output file.");
        }
        // Step 12: an edge fade can only happen on decoded
        // PCM, so fade forces encode, never copy-and-claim.
        boolean copy = req.copy && req.edgeFadeMs <= 0
            && Logic.extractCopyPossible(req.format,
                track.mime);
        StringBuilder note = new StringBuilder();
        if (tracks.size() > 1) {
            note.append("Audio track ")
                .append(track.ordinal + 1)
                .append(" of ").append(tracks.size())
                .append(" used. ");
        }
        long[] copyReal = {-1, -1};
        if (copy) {
            copyReal = runCopy(req, track, progress);
            note.append("Audio copied without re-encoding, "
                + "quality unchanged. ");
            writeM4aTags(req.output, req.title, req.artist,
                req.album, req.cover);
        } else {
            if (req.copy && req.edgeFadeMs > 0) {
                note.append("Edge fade needs exact "
                    + "re-encoding, so Fast copy was not "
                    + "used. ");
            } else if (req.copy) {
                note.append("Fast copy was not possible for "
                    + "this track, so it was encoded "
                    + "instead. ");
            }
            if (req.edgeFadeMs > 0) {
                note.append(req.edgeFadeMs)
                    .append(" ms edge fade applied. ");
            }
            runEncode(req, track, progress, note);
        }
        if (cancelled
                || (progress != null
                    && progress.isCancelled())) {
            req.output.delete();
            throw new Exception("Cancelled");
        }
        if (req.output.length() <= 0) {
            throw new Exception(
                "Extracted audio came out empty.");
        }
        if (!req.title.isEmpty() || !req.artist.isEmpty()) {
            note.append("Title and artist tags written. ");
        }
        if (progress != null) {
            progress.onProgress(100, "Done");
        }
        return new Output(req.output,
            note.toString().trim(), copy,
            copyReal[0], copyReal[1]);
    }

    // ------------------------------------------------ copy

    /** Returns {realStartMs, realEndMs} of copied samples. */
    private long[] runCopy(Request req, Track track,
            Progress progress) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            ex.setDataSource(context, req.info.uri, null);
            ex.selectTrack(track.index);
            muxer = new MediaMuxer(
                req.output.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outTrack = muxer.addTrack(
                ex.getTrackFormat(track.index));
            ex.seekTo(req.trimStartMs * 1000,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            muxer.start();
            ByteBuffer buffer =
                ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info =
                new MediaCodec.BufferInfo();
            long endUs = req.trimEndMs * 1000;
            long spanUs = Math.max(1,
                endUs - req.trimStartMs * 1000);
            long offsetUs = -1;
            long lastPts = -1;
            long realStartUs = -1;
            long realEndUs = -1;
            boolean wrote = false;
            while (!cancelled && !(progress != null
                    && progress.isCancelled())) {
                if (ex.getSampleTrackIndex() < 0) break;
                long ptsUs = ex.getSampleTime();
                if (ptsUs > endUs) break;
                info.offset = 0;
                info.size = ex.readSampleData(buffer, 0);
                if (info.size < 0) break;
                if (offsetUs < 0) offsetUs = ptsUs;
                long outPts = Math.max(0, ptsUs - offsetUs);
                outPts = Math.max(outPts, lastPts + 1);
                lastPts = outPts;
                info.presentationTimeUs = outPts;
                info.flags = ex.getSampleFlags();
                muxer.writeSampleData(outTrack, buffer, info);
                if (realStartUs < 0) realStartUs = ptsUs;
                realEndUs = ptsUs;
                wrote = true;
                if (progress != null) {
                    int pct = (int) Math.max(0, Math.min(99,
                        (ptsUs - req.trimStartMs * 1000)
                            * 100 / spanUs));
                    progress.onProgress(pct,
                        "Copying audio");
                }
                ex.advance();
            }
            if (!wrote) {
                throw new Exception(
                    "Audio copy produced no output.");
            }
            muxer.stop();
            muxer.release();
            muxer = null;
            return new long[]{
                realStartUs < 0 ? -1 : realStartUs / 1000,
                realEndUs < 0 ? -1 : realEndUs / 1000};
        } finally {
            try { if (muxer != null) muxer.stop(); }
            catch (Exception ignored) {}
            try { if (muxer != null) muxer.release(); }
            catch (Exception ignored) {}
            ex.release();
        }
    }

    // ------------------------------------------------ encode

    /** PCM sink per format. Frames are interleaved PCM16. */
    private interface PcmSink {
        void write(short[] pcm, int frames, long ptsUs)
            throws Exception;
        void finish() throws Exception;
        void abort();
    }

    private void runEncode(Request req, Track track,
            Progress progress, StringBuilder note)
            throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec decoder = null;
        PcmSink sink = null;
        try {
            ex.setDataSource(context, req.info.uri, null);
            MediaFormat format = ex.getTrackFormat(track.index);
            ex.selectTrack(track.index);
            int srcRate = track.sampleRate > 0
                ? track.sampleRate : 44100;
            int srcChannels = track.channels > 0
                ? track.channels : 2;
            int outChannels = Math.min(2, srcChannels);
            if (srcChannels > 2) {
                note.append("Surround sound was mixed down "
                    + "to stereo. ");
            }
            int outRate = outputRate(req.format, srcRate);
            sink = openSink(req, outRate, outChannels);
            decoder = MediaCodec.createDecoderByType(track.mime);
            // Ask for 16-bit PCM so 24-bit FLAC/WAV never
            // misreads as 16-bit frames (Step 14 critic).
            format.setInteger(MediaFormat.KEY_PCM_ENCODING,
                android.media.AudioFormat.ENCODING_PCM_16BIT);
            decoder.configure(format, null, null, 0);
            decoder.start();
            ex.seekTo(req.trimStartMs * 1000,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            long startUs = req.trimStartMs * 1000;
            long endUs = req.trimEndMs * 1000;
            long spanUs = Math.max(1, endUs - startUs);
            MediaCodec.BufferInfo info =
                new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            int decChannels = srcChannels;
            int pcmEncoding = 2;
            // Step 12: edge fade holds back the last fade
            // frames so the end ramp lands on the real end.
            EdgeFadeWriter writer = new EdgeFadeWriter(sink,
                outRate, outChannels,
                Logic.edgeFadeFrames(req.edgeFadeMs, outRate));
            long deadline = System.currentTimeMillis()
                + 6L * 3600_000;
            Resampler resampler = new Resampler(srcRate,
                outRate, outChannels);
            while (!outputDone) {
                if (cancelled || (progress != null
                        && progress.isCancelled())) {
                    throw new Exception("Cancelled");
                }
                if (System.currentTimeMillis() > deadline) {
                    throw new Exception(
                        "Extraction took too long.");
                }
                if (!inputDone) {
                    int inIndex =
                        decoder.dequeueInputBuffer(10_000);
                    if (inIndex >= 0) {
                        ByteBuffer in =
                            decoder.getInputBuffer(inIndex);
                        long pts = ex.getSampleTime();
                        int read = in == null || pts > endUs
                            ? -1 : ex.readSampleData(in, 0);
                        if (read < 0) {
                            decoder.queueInputBuffer(inIndex,
                                0, 0, 0, MediaCodec
                                    .BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            decoder.queueInputBuffer(inIndex,
                                0, read, pts, 0);
                            ex.advance();
                        }
                    }
                }
                int outIndex =
                    decoder.dequeueOutputBuffer(info, 10_000);
                if (outIndex == MediaCodec
                        .INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat out = decoder.getOutputFormat();
                    if (out.containsKey(
                            MediaFormat.KEY_CHANNEL_COUNT)) {
                        decChannels = Math.max(1, out.getInteger(
                            MediaFormat.KEY_CHANNEL_COUNT));
                    }
                    if (out.containsKey("pcm-encoding")) {
                        pcmEncoding =
                            out.getInteger("pcm-encoding");
                    }
                } else if (outIndex >= 0) {
                    ByteBuffer out =
                        decoder.getOutputBuffer(outIndex);
                    if (out != null && info.size > 0) {
                        long ptsUs = info.presentationTimeUs;
                        short[] pcm = toPcm16(out, info,
                            decChannels, pcmEncoding);
                        int frames = decChannels > 0
                            ? pcm.length / decChannels : 0;
                        // Exact trim by frames, rational maths
                        // (no truncated frameUs drift on long
                        // or VBR files, Step 12).
                        int skip = 0;
                        if (ptsUs < startUs && srcRate > 0) {
                            skip = (int) Math.min(frames,
                                (startUs - ptsUs) * srcRate
                                    / 1_000_000L);
                        }
                        int keep = frames - skip;
                        if (srcRate > 0) {
                            long chunkEndUs = ptsUs
                                + (long) frames * 1_000_000L
                                    / srcRate;
                            if (chunkEndUs > endUs) {
                                keep = Math.min(keep,
                                    (int) Math.max(0,
                                        (endUs - Math.max(ptsUs,
                                            startUs)) * srcRate
                                            / 1_000_000L));
                            }
                        }
                        if (keep > 0) {
                            short[] slice = sliceChannels(pcm,
                                decChannels, outChannels,
                                skip, keep);
                            short[] ready =
                                resampler.process(slice,
                                    keep, false);
                            if (ready.length > 0) {
                                writer.write(ready,
                                    ready.length
                                        / outChannels);
                            }
                        }
                        if (progress != null) {
                            int pct = (int) Math.max(0,
                                Math.min(99,
                                    (ptsUs - startUs) * 100
                                        / spanUs));
                            progress.onProgress(pct,
                                "Extracting audio");
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex,
                        false);
                    if ((info.flags & MediaCodec
                            .BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            short[] tail = resampler.process(new short[0], 0,
                true);
            if (tail.length > 0) {
                writer.write(tail,
                    tail.length / outChannels);
            }
            writer.finish();
            if (writer.framesWritten() <= 0) {
                throw new Exception(
                    "No audio was found in that part.");
            }
            sink.finish();
            sink = null;
            note.append(Logic.extractFormatName(req.format))
                .append(" encoded at ")
                .append(req.format == Logic.EXTRACT_WAV
                    ? "uncompressed PCM"
                    : req.kbps + " kbps")
                .append(". ");
        } catch (Exception e) {
            if (sink != null) sink.abort();
            throw e;
        } finally {
            try { if (decoder != null) decoder.stop(); }
            catch (Exception ignored) {}
            try { if (decoder != null) decoder.release(); }
            catch (Exception ignored) {}
            ex.release();
        }
    }

    private static int outputRate(int format, int srcRate) {
        // One truth with Logic (Step 14 estimate gate).
        return Logic.convertOutputRate(format, srcRate);
    }

    private static short[] toPcm16(ByteBuffer out,
            MediaCodec.BufferInfo info, int channels,
            int pcmEncoding) {
        out.position(info.offset);
        out.limit(info.offset + info.size);
        out.order(ByteOrder.LITTLE_ENDIAN);
        if (pcmEncoding == 4) {
            int samples = info.size / 4;
            short[] pcm = new short[samples];
            for (int i = 0; i < samples; i++) {
                float v = out.getFloat(info.offset + i * 4);
                v = Math.max(-1f, Math.min(1f, v));
                pcm[i] = (short) Math.round(v * 32767f);
            }
            return pcm;
        }
        int samples = info.size / 2;
        short[] pcm = new short[samples];
        for (int i = 0; i < samples; i++) {
            pcm[i] = out.getShort(info.offset + i * 2);
        }
        return pcm;
    }

    /** Channel slice + downmix to mono/stereo. */
    private static short[] sliceChannels(short[] pcm,
            int inChannels, int outChannels, int skipFrames,
            int frames) {
        short[] out = new short[frames * outChannels];
        for (int i = 0; i < frames; i++) {
            int src = (skipFrames + i) * inChannels;
            if (outChannels == 1) {
                long sum = 0;
                for (int c = 0; c < inChannels; c++) {
                    sum += pcm[src + c];
                }
                out[i] = (short) (sum / inChannels);
            } else if (inChannels == 1) {
                out[i * 2] = pcm[src];
                out[i * 2 + 1] = pcm[src];
            } else {
                out[i * 2] = pcm[src];
                out[i * 2 + 1] = pcm[src + 1];
            }
        }
        return out;
    }

    /**
     * Step 12 anti-click edge fade over a PCM sink. The
     * start ramp is applied by absolute frame index as
     * chunks arrive; the last fadeFrames are held back so
     * the end ramp lands on the real final frame, not on
     * an estimated total. Fade 0 is a plain pass-through.
     */
    private static final class EdgeFadeWriter {
        private final PcmSink sink;
        private final int rate;
        private final int channels;
        private final long fadeFrames;
        private short[] pending = new short[0];
        private long seenFrames;
        private long writtenFrames;

        EdgeFadeWriter(PcmSink sink, int rate, int channels,
                long fadeFrames) {
            this.sink = sink;
            this.rate = rate;
            this.channels = Math.max(1, channels);
            this.fadeFrames = Math.max(0, fadeFrames);
        }

        long framesWritten() { return writtenFrames; }

        void write(short[] pcm, int frames) throws Exception {
            if (frames <= 0) return;
            if (fadeFrames <= 0) {
                sink.write(pcm, frames,
                    writtenFrames * 1_000_000L / rate);
                writtenFrames += frames;
                seenFrames += frames;
                return;
            }
            // Start ramp only; total unknown yet, so pass a
            // huge total and let finish() do the end ramp.
            Logic.applyEdgeFade(pcm, channels, seenFrames,
                Long.MAX_VALUE / 4, fadeFrames);
            seenFrames += frames;
            short[] all = new short[pending.length
                + frames * channels];
            System.arraycopy(pending, 0, all, 0,
                pending.length);
            System.arraycopy(pcm, 0, all, pending.length,
                frames * channels);
            int totalFrames = all.length / channels;
            int flush = (int) Math.max(0,
                totalFrames - fadeFrames);
            if (flush > 0) {
                short[] out = new short[flush * channels];
                System.arraycopy(all, 0, out, 0, out.length);
                sink.write(out, flush,
                    writtenFrames * 1_000_000L / rate);
                writtenFrames += flush;
            }
            int keep = totalFrames - flush;
            pending = new short[keep * channels];
            System.arraycopy(all, flush * channels, pending,
                0, pending.length);
        }

        void finish() throws Exception {
            if (fadeFrames <= 0 || pending.length == 0) {
                pending = new short[0];
                return;
            }
            int frames = pending.length / channels;
            for (int i = 0; i < frames; i++) {
                long fromEnd = frames - 1L - i;
                float gain = Math.min(1f,
                    (fromEnd + 1f) / (fadeFrames + 1f));
                if (gain >= 1f) continue;
                for (int c = 0; c < channels; c++) {
                    int idx = i * channels + c;
                    pending[idx] = (short) Math.round(
                        pending[idx] * gain);
                }
            }
            sink.write(pending, frames,
                writtenFrames * 1_000_000L / rate);
            writtenFrames += frames;
            pending = new short[0];
        }
    }

    /** Linear resampler, stateful across chunks. */
    private static final class Resampler {
        private final int inRate;
        private final int outRate;
        private final int channels;
        private short[] carry = new short[0];
        private double position;

        Resampler(int inRate, int outRate, int channels) {
            this.inRate = inRate;
            this.outRate = outRate;
            this.channels = channels;
        }

        short[] process(short[] pcm, int frames,
                boolean flush) {
            if (inRate == outRate) return pcm;
            int total = carry.length / channels + frames;
            short[] all = new short[total * channels];
            System.arraycopy(carry, 0, all, 0, carry.length);
            System.arraycopy(pcm, 0, all, carry.length,
                frames * channels);
            double step = (double) inRate / outRate;
            java.util.List<Short> out =
                new java.util.ArrayList<>();
            double pos = position;
            while (pos + 1 < total
                    || (flush && pos < total)) {
                int i = (int) pos;
                double frac = pos - i;
                int next = Math.min(i + 1, total - 1);
                for (int c = 0; c < channels; c++) {
                    double v = all[i * channels + c]
                        * (1 - frac)
                        + all[next * channels + c] * frac;
                    out.add((short) Math.round(v));
                }
                pos += step;
            }
            int consumed = Math.min(total, (int) pos);
            int remain = total - consumed;
            carry = new short[remain * channels];
            System.arraycopy(all, consumed * channels, carry,
                0, remain * channels);
            position = pos - consumed;
            short[] result = new short[out.size()];
            for (int i = 0; i < out.size(); i++) {
                result[i] = out.get(i);
            }
            return result;
        }
    }

    // ------------------------------------------------ sinks

    private PcmSink openSink(Request req, int rate,
            int channels) throws Exception {
        switch (req.format) {
            case Logic.EXTRACT_WAV:
                return new WavSink(req, rate, channels);
            case Logic.EXTRACT_OPUS:
                return new OpusSink(req, rate, channels);
            case Logic.EXTRACT_MP3:
                return new Mp3Sink(req, rate, channels);
            default:
                return new AacSink(req, rate, channels);
        }
    }

    /** AAC encode into M4A, then real ilst tags. */
    private final class AacSink implements PcmSink {
        private final Request req;
        private final MediaCodec encoder;
        private final MediaMuxer muxer;
        private int outTrack = -1;
        private boolean muxerStarted;
        private final int rate;
        private final int channels;

        AacSink(Request req, int rate, int channels)
                throws Exception {
            this.req = req;
            this.rate = rate;
            this.channels = channels;
            MediaFormat format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels);
            format.setInteger(MediaFormat.KEY_BIT_RATE,
                req.kbps * 1000);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,
                256 * 1024);
            encoder = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_AUDIO_AAC);
            encoder.configure(format, null, null,
                MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            muxer = new MediaMuxer(
                req.output.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }

        @Override public void write(short[] pcm, int frames,
                long ptsUs) throws Exception {
            feedEncoder(encoder, pcm, frames, ptsUs, rate, channels,
                (buffer, info) -> {
                    if (!muxerStarted) return;
                    muxer.writeSampleData(outTrack, buffer,
                        info);
                }, format -> {
                    outTrack = muxer.addTrack(format);
                    muxer.start();
                    muxerStarted = true;
                });
        }

        @Override public void finish() throws Exception {
            drainEncoder(encoder, (buffer, info) -> {
                if (muxerStarted && info.size > 0) {
                    muxer.writeSampleData(outTrack, buffer,
                        info);
                }
            }, format -> {
                if (!muxerStarted) {
                    outTrack = muxer.addTrack(format);
                    muxer.start();
                    muxerStarted = true;
                }
            });
            try { encoder.stop(); } catch (Exception ignored) {}
            encoder.release();
            if (muxerStarted) muxer.stop();
            muxer.release();
            writeM4aTags(req.output, req.title, req.artist,
                req.album, req.cover);
        }

        @Override public void abort() {
            try { encoder.stop(); } catch (Exception ignored) {}
            try { encoder.release(); } catch (Exception ignored) {}
            try { muxer.release(); } catch (Exception ignored) {}
        }
    }

    /** WAV through Media3 WavMuxer + INFO tags. */
    private final class WavSink implements PcmSink {
        private final Request req;
        private final FileOutputStream stream;
        private final WavMuxer muxer;
        private final int track;

        WavSink(Request req, int rate, int channels)
                throws Exception {
            this.req = req;
            stream = new FileOutputStream(req.output);
            muxer = new WavMuxer(
                SeekableMuxerOutput.of(stream));
            Format format = new Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setSampleRate(rate)
                .setChannelCount(channels)
                .setPcmEncoding(androidx.media3.common.C
                    .ENCODING_PCM_16BIT)
                .build();
            track = muxer.addTrack(format);
        }

        @Override public void write(short[] pcm, int frames,
                long ptsUs) throws Exception {
            ByteBuffer buf = ByteBuffer.allocate(frames * 2
                * (pcm.length / Math.max(1, frames)));
            buf.order(ByteOrder.LITTLE_ENDIAN);
            for (short s : pcm) buf.putShort(s);
            buf.flip();
            muxer.writeSampleData(track, buf,
                new BufferInfo(ptsUs, buf.remaining(), 0));
        }

        @Override public void finish() throws Exception {
            muxer.close();
            stream.close();
            writeWavInfoTags(req.output, req.title,
                req.artist, req.album);
        }

        @Override public void abort() {
            try { muxer.close(); } catch (Exception ignored) {}
            try { stream.close(); } catch (Exception ignored) {}
        }
    }

    /** Opus encode into Ogg through Media3 OggMuxer. */
    private final class OpusSink implements PcmSink {
        private final Request req;
        private final MediaCodec encoder;
        private final FileOutputStream stream;
        private final OggMuxer muxer;
        private int outTrack = -1;

        OpusSink(Request req, int rate, int channels)
                throws Exception {
            this.req = req;
            MediaFormat format = MediaFormat.createAudioFormat(
                "audio/opus", rate, channels);
            format.setInteger(MediaFormat.KEY_BIT_RATE,
                req.kbps * 1000);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,
                256 * 1024);
            encoder = MediaCodec.createEncoderByType(
                "audio/opus");
            encoder.configure(format, null, null,
                MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            stream = new FileOutputStream(req.output);
            muxer = new OggMuxer.Builder(stream.getChannel())
                .setVendorString("Zyro Compress")
                .build();
            if (!req.title.isEmpty()) {
                muxer.addMetadataEntry(new VorbisComment(
                    "TITLE", req.title));
            }
            if (!req.artist.isEmpty()) {
                muxer.addMetadataEntry(new VorbisComment(
                    "ARTIST", req.artist));
            }
            if (!req.album.isEmpty()) {
                muxer.addMetadataEntry(new VorbisComment(
                    "ALBUM", req.album));
            }
            String coverMime = Logic.coverMime(req.cover);
            if (coverMime != null) {
                byte[] block = Logic.flacPictureBlock(
                    coverMime, req.cover);
                if (block.length > 0) {
                    muxer.addMetadataEntry(new VorbisComment(
                        "METADATA_BLOCK_PICTURE",
                        android.util.Base64.encodeToString(
                            block,
                            android.util.Base64.NO_WRAP)));
                }
            }
            this.rate = rate;
            this.channels = channels;
        }

        private final int rate;
        private final int channels;

        private void ensureTrack(MediaFormat outFormat)
                throws Exception {
            if (outTrack >= 0) return;
            Format.Builder builder = new Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_OPUS)
                .setSampleRate(rate)
                .setChannelCount(channels);
            List<byte[]> init = new ArrayList<>();
            for (String key : new String[]{"csd-0", "csd-1",
                    "csd-2"}) {
                if (outFormat.containsKey(key)) {
                    ByteBuffer b = outFormat.getByteBuffer(key);
                    if (b != null) {
                        byte[] bytes = new byte[b.remaining()];
                        b.get(bytes);
                        init.add(bytes);
                    }
                }
            }
            if (!init.isEmpty()) {
                builder.setInitializationData(init);
            }
            outTrack = muxer.addTrack(builder.build());
        }

        @Override public void write(short[] pcm, int frames,
                long ptsUs) throws Exception {
            feedEncoder(encoder, pcm, frames, ptsUs, rate, channels,
                (buffer, info) -> {
                    if (outTrack < 0) return;
                    muxer.writeSampleData(outTrack, buffer,
                        new BufferInfo(info.presentationTimeUs,
                            info.size, info.flags));
                }, this::ensureTrack);
        }

        @Override public void finish() throws Exception {
            drainEncoder(encoder, (buffer, info) -> {
                if (outTrack >= 0 && info.size > 0) {
                    muxer.writeSampleData(outTrack, buffer,
                        new BufferInfo(info.presentationTimeUs,
                            info.size, info.flags));
                }
            }, this::ensureTrack);
            try { encoder.stop(); } catch (Exception ignored) {}
            encoder.release();
            muxer.close();
            stream.close();
        }

        @Override public void abort() {
            try { encoder.stop(); } catch (Exception ignored) {}
            try { encoder.release(); } catch (Exception ignored) {}
            try { muxer.close(); } catch (Exception ignored) {}
            try { stream.close(); } catch (Exception ignored) {}
        }
    }

    /** MP3 through LAME + ID3v2 tags written first. */
    private final class Mp3Sink implements PcmSink {
        private final LameMp3.Encoder encoder;
        private final FileOutputStream stream;

        Mp3Sink(Request req, int rate, int channels)
                throws Exception {
            stream = new FileOutputStream(req.output);
            byte[] id3 = id3v2(req.title, req.artist,
                req.album, req.cover);
            if (id3.length > 0) stream.write(id3);
            encoder = new LameMp3.Encoder(rate, channels,
                req.kbps);
        }

        @Override public void write(short[] pcm, int frames,
                long ptsUs) throws Exception {
            byte[] mp3 = encoder.encode(pcm, frames);
            if (mp3.length > 0) stream.write(mp3);
        }

        @Override public void finish() throws Exception {
            byte[] tail = encoder.flush();
            if (tail.length > 0) stream.write(tail);
            encoder.close();
            stream.close();
        }

        @Override public void abort() {
            try { encoder.close(); } catch (Exception ignored) {}
            try { stream.close(); } catch (Exception ignored) {}
        }
    }

    private interface EncodedOut {
        void onSample(ByteBuffer buffer,
            MediaCodec.BufferInfo info) throws Exception;
    }

    private interface FormatOut {
        void onFormat(MediaFormat format) throws Exception;
    }

    private void feedEncoder(MediaCodec encoder, short[] pcm,
            int frames, long ptsUs, int rate, int channels,
            EncodedOut out, FormatOut formatOut)
            throws Exception {
        ByteBuffer bytes = ByteBuffer.allocate(pcm.length * 2);
        bytes.order(ByteOrder.LITTLE_ENDIAN);
        for (short s : pcm) bytes.putShort(s);
        bytes.flip();
        int offset = 0;
        while (offset < bytes.limit()) {
            int inIndex = encoder.dequeueInputBuffer(10_000);
            if (inIndex < 0) {
                drainAvailable(encoder, out, formatOut);
                continue;
            }
            ByteBuffer in = encoder.getInputBuffer(inIndex);
            int capacity = in == null ? 0 : in.capacity();
            int chunk = Math.min(capacity,
                bytes.limit() - offset);
            in.clear();
            ByteBuffer slice = bytes.duplicate();
            slice.position(offset);
            slice.limit(offset + chunk);
            in.put(slice);
            long chunkPts = ptsUs + (channels > 0
                && rate > 0
                ? (offset / 2 / channels) * 1_000_000L / rate
                : 0);
            encoder.queueInputBuffer(inIndex, 0, chunk,
                chunkPts, 0);
            offset += chunk;
            drainAvailable(encoder, out, formatOut);
        }
    }

    private void drainAvailable(MediaCodec encoder,
            EncodedOut out, FormatOut formatOut)
            throws Exception {
        MediaCodec.BufferInfo info =
            new MediaCodec.BufferInfo();
        while (true) {
            int index = encoder.dequeueOutputBuffer(info, 0);
            if (index == MediaCodec
                    .INFO_OUTPUT_FORMAT_CHANGED) {
                formatOut.onFormat(encoder.getOutputFormat());
            } else if (index >= 0) {
                ByteBuffer buffer =
                    encoder.getOutputBuffer(index);
                if (buffer != null && info.size > 0
                        && (info.flags & MediaCodec
                            .BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    buffer.position(info.offset);
                    buffer.limit(info.offset + info.size);
                    out.onSample(buffer, info);
                }
                encoder.releaseOutputBuffer(index, false);
            } else {
                break;
            }
        }
    }

    private void drainEncoder(MediaCodec encoder,
            EncodedOut out, FormatOut formatOut)
            throws Exception {
        int inIndex = encoder.dequeueInputBuffer(10_000);
        if (inIndex >= 0) {
            encoder.queueInputBuffer(inIndex, 0, 0, 0,
                MediaCodec.BUFFER_FLAG_END_OF_STREAM);
        }
        MediaCodec.BufferInfo info =
            new MediaCodec.BufferInfo();
        long deadline = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < deadline) {
            int index =
                encoder.dequeueOutputBuffer(info, 10_000);
            if (index == MediaCodec
                    .INFO_OUTPUT_FORMAT_CHANGED) {
                formatOut.onFormat(encoder.getOutputFormat());
            } else if (index >= 0) {
                ByteBuffer buffer =
                    encoder.getOutputBuffer(index);
                if (buffer != null && info.size > 0
                        && (info.flags & MediaCodec
                            .BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    buffer.position(info.offset);
                    buffer.limit(info.offset + info.size);
                    out.onSample(buffer, info);
                }
                encoder.releaseOutputBuffer(index, false);
                if ((info.flags & MediaCodec
                        .BUFFER_FLAG_END_OF_STREAM) != 0) {
                    return;
                }
            }
        }
        throw new Exception("Audio encoder did not finish.");
    }

    // ------------------------------------------------ tags

    /** ID3v2.3 TIT2/TPE1/TALB/APIC, UTF-16 with BOM. */
    static byte[] id3v2(String title, String artist) {
        return id3v2(title, artist, "", null);
    }

    static byte[] id3v2(String title, String artist,
            String album, byte[] cover) {
        java.io.ByteArrayOutputStream frames =
            new java.io.ByteArrayOutputStream();
        writeId3Frame(frames, "TIT2", title);
        writeId3Frame(frames, "TPE1", artist);
        writeId3Frame(frames, "TALB", album);
        writeId3Apic(frames, cover);
        if (frames.size() == 0) return new byte[0];
        byte[] body = frames.toByteArray();
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        out.write('I'); out.write('D'); out.write('3');
        out.write(3); out.write(0); out.write(0);
        int size = body.length;
        out.write((size >> 21) & 0x7F);
        out.write((size >> 14) & 0x7F);
        out.write((size >> 7) & 0x7F);
        out.write(size & 0x7F);
        out.write(body, 0, body.length);
        return out.toByteArray();
    }

    private static void writeId3Frame(
            java.io.ByteArrayOutputStream out, String id,
            String value) {
        if (value == null || value.trim().isEmpty()) return;
        byte[] text = value.trim().getBytes(
            StandardCharsets.UTF_16);
        out.write(id.getBytes(StandardCharsets.US_ASCII),
            0, 4);
        int size = text.length + 1;
        out.write((size >> 24) & 0xFF);
        out.write((size >> 16) & 0xFF);
        out.write((size >> 8) & 0xFF);
        out.write(size & 0xFF);
        out.write(0); out.write(0);
        out.write(1); // UTF-16 with BOM
        out.write(text, 0, text.length);
    }

    /** ID3 APIC front cover, JPEG/PNG only. Pure bytes. */
    private static void writeId3Apic(
            java.io.ByteArrayOutputStream out, byte[] cover) {
        String mime = Logic.coverMime(cover);
        if (mime == null) return;
        byte[] mimeBytes = mime.getBytes(
            StandardCharsets.US_ASCII);
        // encoding 0 (Latin-1), mime, NUL, picture type 3
        // (front cover), empty description NUL, image.
        int size = 1 + mimeBytes.length + 1 + 1 + 1
            + cover.length;
        out.write("APIC".getBytes(StandardCharsets.US_ASCII),
            0, 4);
        out.write((size >> 24) & 0xFF);
        out.write((size >> 16) & 0xFF);
        out.write((size >> 8) & 0xFF);
        out.write(size & 0xFF);
        out.write(0); out.write(0);
        out.write(0);
        out.write(mimeBytes, 0, mimeBytes.length);
        out.write(0);
        out.write(3);
        out.write(0);
        out.write(cover, 0, cover.length);
    }

    /** WAV LIST/INFO INAM/IART appended, RIFF size fixed. */
    static void writeWavInfoTags(File file, String title,
            String artist) {
        writeWavInfoTags(file, title, artist, "");
    }

    static void writeWavInfoTags(File file, String title,
            String artist, String album) {
        if ((title == null || title.trim().isEmpty())
                && (artist == null
                    || artist.trim().isEmpty())
                && (album == null
                    || album.trim().isEmpty())) {
            return;
        }
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "rw")) {
            byte[] head = new byte[12];
            if (raf.length() < 12) return;
            raf.readFully(head);
            if (!"RIFF".equals(new String(head, 0, 4,
                    StandardCharsets.US_ASCII))) {
                return;
            }
            java.io.ByteArrayOutputStream info =
                new java.io.ByteArrayOutputStream();
            writeInfoChunk(info, "INAM", title);
            writeInfoChunk(info, "IART", artist);
            writeInfoChunk(info, "IPRD", album);
            if (info.size() == 0) return;
            byte[] body = info.toByteArray();
            raf.seek(raf.length());
            raf.write("LIST".getBytes(
                StandardCharsets.US_ASCII));
            writeLe32(raf, body.length + 4);
            raf.write("INFO".getBytes(
                StandardCharsets.US_ASCII));
            raf.write(body);
            if ((body.length & 1) == 1) raf.write(0);
            long riffSize = raf.length() - 8;
            raf.seek(4);
            writeLe32(raf, (int) riffSize);
        } catch (Exception ignored) {
            // Tags are best-effort on WAV; audio stays valid.
        }
    }

    private static void writeInfoChunk(
            java.io.ByteArrayOutputStream out, String id,
            String value) {
        if (value == null || value.trim().isEmpty()) return;
        byte[] text = (value.trim() + "\0").getBytes(
            StandardCharsets.UTF_8);
        out.write(id.getBytes(StandardCharsets.US_ASCII),
            0, 4);
        out.write(text.length & 0xFF);
        out.write((text.length >> 8) & 0xFF);
        out.write((text.length >> 16) & 0xFF);
        out.write((text.length >> 24) & 0xFF);
        out.write(text, 0, text.length);
        if ((text.length & 1) == 1) out.write(0);
    }

    private static void writeLe32(RandomAccessFile raf,
            int value) throws Exception {
        raf.write(value & 0xFF);
        raf.write((value >> 8) & 0xFF);
        raf.write((value >> 16) & 0xFF);
        raf.write((value >> 24) & 0xFF);
    }

    /**
     * M4A iTunes tags: moov/udta/meta/ilst with ©nam/©ART.
     * Rebuilds moov and shifts stco/co64 when moov sits
     * before mdat, same rule as the cover writer.
     */
    static void writeM4aTags(File file, String title,
            String artist) {
        writeM4aTags(file, title, artist, "", null);
    }

    static void writeM4aTags(File file, String title,
            String artist, String album, byte[] cover) {
        if ((title == null || title.trim().isEmpty())
                && (artist == null
                    || artist.trim().isEmpty())
                && (album == null
                    || album.trim().isEmpty())
                && Logic.coverMime(cover) == null) {
            return;
        }
        try {
            byte[] all = java.nio.file.Files.readAllBytes(
                file.toPath());
            // Find top-level moov and mdat.
            int moovAt = -1, moovSize = 0, mdatAt = -1;
            int pos = 0;
            while (pos + 8 <= all.length) {
                long size = readU32(all, pos);
                String type = new String(all, pos + 4, 4,
                    StandardCharsets.US_ASCII);
                if (size < 8 || pos + size > all.length) {
                    return;
                }
                if ("moov".equals(type)) {
                    moovAt = pos;
                    moovSize = (int) size;
                }
                if ("mdat".equals(type)) mdatAt = pos;
                pos += size;
            }
            if (moovAt < 0) return;
            byte[] moov = java.util.Arrays.copyOfRange(all,
                moovAt, moovAt + moovSize);
            byte[] ilst = buildIlst(title, artist, album,
                cover);
            byte[] meta = buildBox("meta",
                concat(new byte[]{0, 0, 0, 0},
                    buildBox("hdlr", hdlrPayload()), ilst));
            byte[] udta = buildBox("udta", meta);
            // Drop an existing udta so tags never duplicate.
            byte[] moovBody = stripChildBox(moov, "udta");
            byte[] newMoov = buildBox("moov",
                concat(moovBody, udta));
            int delta = newMoov.length - moovSize;
            if (delta != 0 && mdatAt > moovAt) {
                shiftChunkOffsets(newMoov, delta);
            }
            java.io.ByteArrayOutputStream out =
                new java.io.ByteArrayOutputStream();
            out.write(all, 0, moovAt);
            out.write(newMoov);
            out.write(all, moovAt + moovSize,
                all.length - moovAt - moovSize);
            java.nio.file.Files.write(file.toPath(),
                out.toByteArray());
        } catch (Exception ignored) {
            // Audio stays valid even if tags cannot be added.
        }
    }

    private static byte[] hdlrPayload() {
        // version/flags, pre_defined, handler 'mdir',
        // reserved x3, name "Zyro\0"
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        out.write(new byte[4], 0, 4);
        out.write(new byte[4], 0, 4);
        out.write("mdir".getBytes(StandardCharsets.US_ASCII),
            0, 4);
        out.write(new byte[12], 0, 12);
        out.write("Zyro\0".getBytes(
            StandardCharsets.US_ASCII), 0, 5);
        return out.toByteArray();
    }

    private static byte[] buildIlst(String title,
            String artist, String album, byte[] cover) {
        java.io.ByteArrayOutputStream body =
            new java.io.ByteArrayOutputStream();
        writeIlstText(body, "\u00A9nam", title);
        writeIlstText(body, "\u00A9ART", artist);
        writeIlstText(body, "\u00A9alb", album);
        writeIlstCover(body, cover);
        return buildBox("ilst", body.toByteArray());
    }

    /** covr data atom: type 13 JPEG, 14 PNG. */
    private static void writeIlstCover(
            java.io.ByteArrayOutputStream out, byte[] cover) {
        String mime = Logic.coverMime(cover);
        if (mime == null) return;
        java.io.ByteArrayOutputStream data =
            new java.io.ByteArrayOutputStream();
        int type = "image/png".equals(mime) ? 14 : 13;
        data.write(new byte[]{0, 0, 0, (byte) type}, 0, 4);
        data.write(new byte[4], 0, 4);
        data.write(cover, 0, cover.length);
        byte[] box = buildBox("covr",
            buildBox("data", data.toByteArray()));
        out.write(box, 0, box.length);
    }

    private static void writeIlstText(
            java.io.ByteArrayOutputStream out, String atom,
            String value) {
        if (value == null || value.trim().isEmpty()) return;
        byte[] text = value.trim().getBytes(
            StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream data =
            new java.io.ByteArrayOutputStream();
        // data atom: type flags (1 = UTF-8), locale, text
        data.write(new byte[]{0, 0, 0, 1}, 0, 4);
        data.write(new byte[4], 0, 4);
        data.write(text, 0, text.length);
        byte[] box = buildBox(atom,
            buildBox("data", data.toByteArray()));
        out.write(box, 0, box.length);
    }

    private static byte[] buildBox(String type, byte[] body) {
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        int size = body.length + 8;
        out.write((size >> 24) & 0xFF);
        out.write((size >> 16) & 0xFF);
        out.write((size >> 8) & 0xFF);
        out.write(size & 0xFF);
        // Atom types are Latin-1 (© = 0xA9).
        byte[] typeBytes = type.getBytes(
            StandardCharsets.ISO_8859_1);
        out.write(typeBytes, 0, 4);
        out.write(body, 0, body.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static long readU32(byte[] data, int at) {
        return ((data[at] & 0xFFL) << 24)
            | ((data[at + 1] & 0xFFL) << 16)
            | ((data[at + 2] & 0xFFL) << 8)
            | (data[at + 3] & 0xFFL);
    }

    /** moov body without one child box type. */
    private static byte[] stripChildBox(byte[] moov,
            String dropType) {
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        int pos = 8;
        while (pos + 8 <= moov.length) {
            long size = readU32(moov, pos);
            if (size < 8 || pos + size > moov.length) break;
            String type = new String(moov, pos + 4, 4,
                StandardCharsets.ISO_8859_1);
            if (!dropType.equals(type)) {
                out.write(moov, pos, (int) size);
            }
            pos += size;
        }
        return out.toByteArray();
    }

    /** Shift stco/co64 entries inside moov by delta. */
    private static void shiftChunkOffsets(byte[] moov,
            int delta) {
        shiftInRange(moov, 8, moov.length, delta);
    }

    private static void shiftInRange(byte[] data, int start,
            int end, int delta) {
        int pos = start;
        while (pos + 8 <= end) {
            long size = readU32(data, pos);
            if (size < 8 || pos + size > end) return;
            String type = new String(data, pos + 4, 4,
                StandardCharsets.ISO_8859_1);
            if ("stco".equals(type) || "co64".equals(type)) {
                boolean wide = "co64".equals(type);
                int countAt = pos + 12;
                if (countAt + 4 <= pos + size) {
                    long count = readU32(data, countAt);
                    int entry = countAt + 4;
                    for (long i = 0; i < count; i++) {
                        if (wide) {
                            if (entry + 8 > pos + size) break;
                            long value = 0;
                            for (int b = 0; b < 8; b++) {
                                value = (value << 8)
                                    | (data[entry + b]
                                        & 0xFFL);
                            }
                            value += delta;
                            for (int b = 7; b >= 0; b--) {
                                data[entry + b] =
                                    (byte) (value & 0xFF);
                                value >>= 8;
                            }
                            entry += 8;
                        } else {
                            if (entry + 4 > pos + size) break;
                            long value = readU32(data, entry)
                                + delta;
                            data[entry] =
                                (byte) (value >> 24);
                            data[entry + 1] =
                                (byte) (value >> 16);
                            data[entry + 2] =
                                (byte) (value >> 8);
                            data[entry + 3] = (byte) value;
                            entry += 4;
                        }
                    }
                }
            } else if (isContainer(type)) {
                shiftInRange(data, pos + 8,
                    (int) (pos + size), delta);
            }
            pos += size;
        }
    }

    private static boolean isContainer(String type) {
        switch (type) {
            case "trak": case "mdia": case "minf":
            case "stbl": case "edts": case "dinf":
                return true;
            default:
                return false;
        }
    }
}
