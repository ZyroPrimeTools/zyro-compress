package com.zyro.compress;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Step 30: shared real waveform extraction for the Audio
 * Player and, later, the audio tools (cutter/fade). The
 * file is decoded on a background thread with the phone's
 * own MediaCodec decoders (MP3, M4A/AAC, FLAC, OGG Vorbis,
 * Opus) or read as raw PCM (WAV), and each bucket keeps
 * the real loudest sample in its slice of the track.
 * Nothing is drawn from a seed or a guess: a file that
 * cannot be decoded returns no peaks and the player shows
 * its plain progress line instead of fake bars.
 *
 * Results are cached in memory by file + bucket count, so
 * returning to a track (or A/B switching) is instant.
 * Call extract() off the UI thread only.
 */
public final class WaveformExtractor {
    private WaveformExtractor() {}

    public static final int DEFAULT_BUCKETS = 96;

    private static final int CACHE_MAX = 24;
    private static final Map<String, float[]> CACHE =
        new LinkedHashMap<String, float[]>(CACHE_MAX, 0.75f,
            true) {
            @Override protected boolean removeEldestEntry(
                    Map.Entry<String, float[]> eldest) {
                return size() > CACHE_MAX;
            }
        };

    /** Cached peaks for this file, or null. UI-thread safe. */
    public static float[] cached(Uri uri, int buckets) {
        return cached(uri, buckets, 0);
    }

    /** Step 11: cache key carries the audio track ordinal,
     *  so a multi-track video never shows another track's
     *  waveform. */
    public static float[] cached(Uri uri, int buckets,
            int trackOrdinal) {
        if (uri == null) return null;
        synchronized (CACHE) {
            return CACHE.get(uri + "|" + buckets + "|"
                + trackOrdinal);
        }
    }

    /**
     * Decode and return normalised 0..1 peaks, or an empty
     * array when the file cannot be decoded here. Background
     * thread only; cancelled is polled so a closed player
     * stops the decode instead of finishing it for nobody.
     */
    public static float[] extract(Context context, Uri uri,
            int buckets, BooleanSupplier cancelled) {
        return extract(context, uri, buckets, 0, cancelled);
    }

    /** Step 11: peaks of one chosen audio track. */
    public static float[] extract(Context context, Uri uri,
            int buckets, int trackOrdinal,
            BooleanSupplier cancelled) {
        if (context == null || uri == null || buckets <= 0) {
            return new float[0];
        }
        float[] hit = cached(uri, buckets, trackOrdinal);
        if (hit != null) return hit;
        float[] peaks = decode(context, uri, buckets,
            trackOrdinal, cancelled);
        if (peaks.length > 0) {
            synchronized (CACHE) {
                CACHE.put(uri + "|" + buckets + "|"
                    + trackOrdinal, peaks);
            }
        }
        return peaks;
    }

    private static float[] decode(Context context, Uri uri,
            int buckets, int trackOrdinal,
            BooleanSupplier cancelled) {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            int track = -1;
            MediaFormat format = null;
            int ordinal = 0;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    if (ordinal == trackOrdinal) {
                        track = i;
                        format = f;
                        break;
                    }
                    ordinal++;
                }
            }
            if (track < 0 || format == null) return new float[0];
            ex.selectTrack(track);
            int sampleRate = format.containsKey(
                    MediaFormat.KEY_SAMPLE_RATE)
                ? format.getInteger(
                    MediaFormat.KEY_SAMPLE_RATE) : 0;
            int channels = format.containsKey(
                    MediaFormat.KEY_CHANNEL_COUNT)
                ? format.getInteger(
                    MediaFormat.KEY_CHANNEL_COUNT) : 0;
            long durationMs = format.containsKey(
                    MediaFormat.KEY_DURATION)
                ? format.getLong(MediaFormat.KEY_DURATION) / 1000
                : 0;
            if (durationMs <= 0) {
                durationMs = retrieverDurationMs(context, uri);
            }
            if (sampleRate <= 0 || channels <= 0
                    || durationMs <= 0) {
                return new float[0];
            }
            long totalFrames = durationMs * sampleRate / 1000;
            if (totalFrames <= 0) return new float[0];
            String mime = format.getString(MediaFormat.KEY_MIME);
            float[] peaks = new float[buckets];
            boolean ok = "audio/raw".equals(mime)
                ? readRawPcm(ex, format, channels, totalFrames,
                    peaks, cancelled)
                : decodeWithCodec(ex, format, mime, channels,
                    totalFrames, peaks, cancelled);
            return ok ? Logic.normalizePeaks(peaks)
                : new float[0];
        } catch (Exception e) {
            return new float[0];
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
    }

    private static void addFrame(float[] peaks, long frameIndex,
            long totalFrames, float level) {
        int bucket = (int) Math.min(peaks.length - 1,
            Math.max(0, frameIndex * peaks.length
                / Math.max(1, totalFrames)));
        if (level > peaks[bucket]) peaks[bucket] = level;
    }

    /** WAV: samples are already PCM, read them directly. */
    private static boolean readRawPcm(MediaExtractor ex,
            MediaFormat format, int channels, long totalFrames,
            float[] peaks, BooleanSupplier cancelled) {
        int pcmEncoding = format.containsKey("pcm-encoding")
            ? format.getInteger("pcm-encoding") : 2;
        ByteBuffer buf = ByteBuffer.allocate(256 * 1024);
        long frame = 0;
        boolean any = false;
        while (true) {
            if (cancelled != null
                    && cancelled.getAsBoolean()) {
                return false;
            }
            buf.clear();
            int read = ex.readSampleData(buf, 0);
            if (read <= 0) break;
            buf.limit(read);
            buf.order(ByteOrder.LITTLE_ENDIAN);
            if (pcmEncoding == 4) { // float PCM
                int frames = read / (4 * channels);
                for (int i = 0; i < frames; i++) {
                    float level = 0f;
                    for (int c = 0; c < channels; c++) {
                        level = Math.max(level, Math.abs(
                            buf.getFloat((i * channels + c)
                                * 4)));
                    }
                    addFrame(peaks, frame + i, totalFrames,
                        Math.min(1f, level));
                }
                frame += frames;
            } else { // 16-bit PCM, the WAV standard
                int frames = read / (2 * channels);
                for (int i = 0; i < frames; i++) {
                    float level = 0f;
                    for (int c = 0; c < channels; c++) {
                        level = Math.max(level, Math.abs(
                            buf.getShort((i * channels + c)
                                * 2) / 32768f));
                    }
                    addFrame(peaks, frame + i, totalFrames,
                        level);
                }
                frame += frames;
            }
            any = true;
            if (!ex.advance()) break;
        }
        return any;
    }

    /** Compressed audio: the phone's own decoder to PCM. */
    private static boolean decodeWithCodec(MediaExtractor ex,
            MediaFormat format, String mime, int channels,
            long totalFrames, float[] peaks,
            BooleanSupplier cancelled) throws Exception {
        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        try {
            codec.configure(format, null, null, 0);
            codec.start();
            MediaCodec.BufferInfo info =
                new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            boolean any = false;
            long frame = 0;
            int outChannels = channels;
            int pcmEncoding = 2;
            long deadline = System.currentTimeMillis()
                + 10 * 60_000L;
            while (!outputDone) {
                if (cancelled != null
                        && cancelled.getAsBoolean()) {
                    return false;
                }
                if (System.currentTimeMillis() > deadline) {
                    return false;
                }
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10_000);
                    if (inIndex >= 0) {
                        ByteBuffer in =
                            codec.getInputBuffer(inIndex);
                        int read = in == null ? -1
                            : ex.readSampleData(in, 0);
                        if (read < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0,
                                0, MediaCodec
                                    .BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0,
                                read, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info,
                    10_000);
                if (outIndex == MediaCodec
                        .INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat out = codec.getOutputFormat();
                    if (out.containsKey(
                            MediaFormat.KEY_CHANNEL_COUNT)) {
                        outChannels = Math.max(1,
                            out.getInteger(MediaFormat
                                .KEY_CHANNEL_COUNT));
                    }
                    if (out.containsKey("pcm-encoding")) {
                        pcmEncoding =
                            out.getInteger("pcm-encoding");
                    }
                } else if (outIndex >= 0) {
                    ByteBuffer out =
                        codec.getOutputBuffer(outIndex);
                    if (out != null && info.size > 0) {
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        out.order(ByteOrder.LITTLE_ENDIAN);
                        if (pcmEncoding == 4) {
                            int frames = info.size
                                / (4 * outChannels);
                            for (int i = 0; i < frames; i++) {
                                float level = 0f;
                                for (int c = 0;
                                        c < outChannels; c++) {
                                    level = Math.max(level,
                                        Math.abs(out.getFloat(
                                            info.offset
                                            + (i * outChannels
                                                + c) * 4)));
                                }
                                addFrame(peaks, frame + i,
                                    totalFrames,
                                    Math.min(1f, level));
                            }
                            frame += frames;
                        } else {
                            int frames = info.size
                                / (2 * outChannels);
                            for (int i = 0; i < frames; i++) {
                                float level = 0f;
                                for (int c = 0;
                                        c < outChannels; c++) {
                                    level = Math.max(level,
                                        Math.abs(out.getShort(
                                            info.offset
                                            + (i * outChannels
                                                + c) * 2)
                                            / 32768f));
                                }
                                addFrame(peaks, frame + i,
                                    totalFrames, level);
                            }
                            frame += frames;
                        }
                        any = true;
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec
                            .BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            return any;
        } finally {
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
        }
    }

    private static long retrieverDurationMs(Context context,
                                            Uri uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            String v = r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION);
            return v == null ? 0 : Long.parseLong(v);
        } catch (Exception e) {
            return 0;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }
}
