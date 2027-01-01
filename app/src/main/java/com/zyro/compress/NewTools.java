package com.zyro.compress;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;

import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.AudioEncoderSettings;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Real media-operation helpers for the newer tools (audio merger,
 * fade in/out, ringtone set/reset,
 * batch convert). No UI screens live here; integration code calls
 * these and renders progress/results itself.
 *
 * <p>Contract shared by the file-producing operations:
 * <ul>
 *   <li>Synchronous methods block and must be called off the main
 *       thread. The {@code *Async} wrappers run them on one shared
 *       background thread (jobs queue sequentially, so two codec
 *       jobs never fight) and deliver callbacks on the main thread.</li>
 *   <li>Output is written to the caller-supplied cache file (see
 *       {@link #cacheOutput}). Nothing is published to shared
 *       storage here; the caller saves with
 *       {@link #saveAudioToGallery} / {@link #saveVideoToGallery}
 *       (which delegate to the existing {@link Store} helpers) or
 *       its own flow.</li>
 *   <li>Progress is 0..100, de-duplicated, and posted to the main
 *       thread. 100 is only reported after the output file has been
 *       finalized and measured non-empty.</li>
 *   <li>Cancellation is cooperative through the supplied
 *       {@link AtomicBoolean} (or {@link TaskHandle#cancel()}).
 *       A cancelled/failed job deletes its partial output file and
 *       throws {@link CancelledException} / a readable
 *       {@link Exception}; it never reports fake success.</li>
 * </ul>
 *
 * <p>Honest limits, per tool, are documented on each method. In
 * short: audio output is always AAC in an M4A (MP4) container
 * because that is what the platform encoder + MediaMuxer produce
 * reliably; there is no MP3 encoder on Android. Video merge
 * re-encodes through Media3 Transformer. Cover (Step 19, CoverTagEngine) only edits
 * non-fragmented MP4/M4A metadata boxes and never touches the
 * audio samples.
 */
public final class NewTools {
    private NewTools() {}

    private static final String TAG = "ZyroNewTools";

    // ------------------------------------------------------------ API types

    /** Progress 0..100 with a short stage label for the UI. */
    public interface Progress {
        void onProgress(int percent, String stage);
    }

    /** Async result callback, always invoked on the main thread. */
    public interface Callback<T> {
        void onSuccess(T result);
        void onError(Exception error);
        /** Default: surfaces as an error so old callers still see it. */
        default void onCancelled() { onError(new CancelledException()); }
    }

    /** Thrown by synchronous methods when the cancel flag is set. */
    public static final class CancelledException extends Exception {
        public CancelledException() { super("Cancelled"); }
    }

    /** Handle for an async job: cooperative cancel + state. */
    public static final class TaskHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Future<?> future;
        private volatile boolean started;
        private volatile Runnable cancelledCallback;

        public void cancel() {
            cancelled.set(true);
            Future<?> f = future;
            if (f != null && !started && f.cancel(false)) {
                Runnable cb = cancelledCallback;
                if (cb != null) postMain(cb);
            }
        }
        public boolean isCancelled() { return cancelled.get(); }
        public boolean isDone() {
            Future<?> f = future;
            return f != null && f.isDone();
        }
        AtomicBoolean flag() { return cancelled; }
    }

    /** Audio encode options shared by merger/fade/batch audio. */
    public static final class AudioOptions {
        /** AAC bitrate; clamped to the phone encoder's real cap. */
        public int bitrate = Logic.DEFAULT_AUDIO_KBPS * 1000;
        /** 0 = keep the first input's rate (snapped to an AAC rate). */
        public int sampleRate = 0;
        /** 0 = keep the first input's channels (max 2), else 1 or 2. */
        public int channels = 0;
        /** Silence inserted between merged tracks (merger only). */
        public long gapMs = 0;
    }

    /** Real audio-track facts read from the file itself. */
    public static final class AudioInfo {
        public final String mime;        // may be null if unreadable
        public final int sampleRate;     // 0 unknown
        public final int channels;       // 0 unknown
        public final long durationMs;    // 0 unknown
        AudioInfo(String mime, int sampleRate, int channels,
                  long durationMs) {
            this.mime = mime;
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.durationMs = durationMs;
        }
        public boolean hasAudio() { return mime != null; }
    }

    // ------------------------------------------------------------ infra

    /** One shared worker: media jobs run sequentially, never in
     *  parallel, so hardware codecs are never double-booked. */
    private static final ExecutorService WORKER =
        Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "zyro-newtools");
            t.setDaemon(true);
            return t;
        });

    private interface Work<T> {
        T run(AtomicBoolean cancelled) throws Exception;
    }

    private static <T> TaskHandle submitAsync(Work<T> work,
                                              Callback<T> callback) {
        TaskHandle handle = new TaskHandle();
        if (callback != null) {
            handle.cancelledCallback = callback::onCancelled;
        }
        handle.future = WORKER.submit(() -> {
            handle.started = true;
            try {
                T result = work.run(handle.flag());
                if (callback != null) {
                    postMain(() -> callback.onSuccess(result));
                }
            } catch (CancelledException e) {
                if (callback != null) {
                    postMain(callback::onCancelled);
                }
            } catch (Exception e) {
                Log.e(TAG, "job failed: " + e.getMessage(), e);
                if (callback != null) {
                    postMain(() -> callback.onError(e));
                }
            }
        });
        // Cancel may have raced ahead of the future assignment.
        if (handle.isCancelled() && !handle.started
                && handle.future.cancel(false)) {
            Runnable cb = handle.cancelledCallback;
            if (cb != null) postMain(cb);
        }
        return handle;
    }

    private static void postMain(Runnable r) {
        Looper main = Looper.getMainLooper();
        if (main == null || Looper.myLooper() == main) {
            r.run();
        } else {
            new Handler(main).post(r);
        }
    }

    /** De-duplicated progress posted to the main thread. */
    private static final class Reporter {
        private final Progress listener;
        private int last = -1;
        Reporter(Progress listener) { this.listener = listener; }
        void report(int percent, String stage) {
            if (listener == null) return;
            int p = Math.max(0, Math.min(100, percent));
            if (p == last && p != 100) return;
            last = p;
            postMain(() -> listener.onProgress(p, stage));
        }
    }

    private static AtomicBoolean flag(AtomicBoolean cancelled) {
        return cancelled != null ? cancelled : new AtomicBoolean(false);
    }

    private static void checkCancelled(AtomicBoolean cancelled)
            throws CancelledException {
        if (cancelled.get()) throw new CancelledException();
    }

    private static void requireBackground(String what) throws Exception {
        if (Looper.myLooper() != null
                && Looper.myLooper() == Looper.getMainLooper()) {
            throw new Exception(what
                + " must run off the main thread; use the Async form.");
        }
    }

    static File prepareOutput(File output) throws Exception {
        if (output == null) throw new Exception("No output file.");
        File parent = output.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new Exception("Could not create output folder.");
        }
        if (output.exists() && !output.delete()) {
            throw new Exception("Could not prepare output file.");
        }
        return output;
    }

    private static void deleteQuietly(File f) {
        if (f != null) {
            try { f.delete(); } catch (Exception ignored) {}
        }
    }

    private static void verifyOutput(File output, String what)
            throws Exception {
        if (!output.exists() || output.length() <= 0) {
            deleteQuietly(output);
            throw new Exception(what + " produced no output.");
        }
    }

    /**
     * A fresh cache file for a job output, e.g.
     * {@code cacheOutput(context, "merged", ".m4a")}. The caller
     * owns it afterwards: save it, then delete it.
     */
    public static File cacheOutput(Context context, String prefix,
                                   String extension) {
        File dir = new File(context.getCacheDir(), "newtools");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        String safePrefix = Logic.safeDisplayName(
            prefix == null ? "zyro" : prefix).replaceAll("\\..*$", "");
        String ext = extension == null ? ".tmp"
            : (extension.startsWith(".") ? extension : "." + extension);
        return new File(dir, safePrefix + "_"
            + System.currentTimeMillis() + ext);
    }

    /** Save a finished M4A through the existing Store helper
     *  (Music/ZyroCompress, verified byte count). Null on failure. */
    public static Uri saveAudioToGallery(Context context, File file,
                                         String displayName) {
        return Store.saveToGallery(context, file, displayName,
            "Movies", true);
    }

    /** Save a finished MP4 through the existing Store helper. */
    public static Uri saveVideoToGallery(Context context, File file,
                                         String displayName,
                                         String folder) {
        return Store.saveToGallery(context, file, displayName,
            folder, false);
    }

    /**
     * Probe the first audio track of an audio or video file.
     * Returns an {@link AudioInfo} with {@code hasAudio() == false}
     * when the file has no readable audio track; never guesses.
     */
    public static AudioInfo probeAudio(Context context, Uri uri) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, uri, null);
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("audio/")) continue;
                int rate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 0;
                int channels =
                    format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                        ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        : 0;
                long durationMs = format.containsKey(
                        MediaFormat.KEY_DURATION)
                    ? format.getLong(MediaFormat.KEY_DURATION) / 1000 : 0;
                if (durationMs <= 0) {
                    durationMs = retrieverDurationMs(context, uri);
                }
                return new AudioInfo(mime, rate, channels, durationMs);
            }
        } catch (Exception ignored) {
        } finally {
            try { extractor.release(); } catch (Exception ignored) {}
        }
        return new AudioInfo(null, 0, 0, 0);
    }

    private static long retrieverDurationMs(Context context, Uri uri) {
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

    /** Snap a sample rate to one AAC-LC encoders accept. */
    static int snapSampleRate(int rate) {
        int[] supported = {8000, 11025, 12000, 16000, 22050, 24000,
            32000, 44100, 48000};
        if (rate <= 0) return 44100;
        int best = supported[0];
        for (int s : supported) {
            if (Math.abs(s - rate) < Math.abs(best - rate)) best = s;
        }
        // Rates above 48k (e.g. 96k FLAC) resample down to 48k,
        // the AAC-LC ceiling on Android encoders.
        return rate > 48000 ? 48000 : best;
    }

    // ------------------------------------------------------------ PCM core

    /** Receives interleaved float frames in the target format. */
    interface PcmSink {
        void accept(float[] frames, int frameCount) throws Exception;
    }

    /** Gain multiplier for an absolute output frame index. */
    private interface GainCurve {
        float gainAt(long frameIndex);
    }

    /**
     * Streaming linear-interpolation resampler. Input frames are
     * already channel-converted to the target channel count.
     * Linear interpolation is honest, click-free for rate changes
     * like 48k to 44.1k, and avoids holding a whole track in RAM;
     * it is not a mastering-grade sinc resampler, which is fine
     * for a phone merge/fade tool re-encoding to AAC anyway.
     */
    private static final class Resampler {
        private final int inRate;
        private final int outRate;
        private final int channels;
        private float[] pending = new float[8192];
        private int pendingFrames = 0;
        private double readPos = 0; // fractional frame index in pending

        Resampler(int inRate, int outRate, int channels) {
            this.inRate = inRate;
            this.outRate = outRate;
            this.channels = channels;
        }

        void add(float[] frames, int frameCount, PcmSink sink)
                throws Exception {
            if (inRate == outRate) {
                sink.accept(frames, frameCount);
                return;
            }
            ensureCapacity(pendingFrames + frameCount);
            System.arraycopy(frames, 0, pending,
                pendingFrames * channels, frameCount * channels);
            pendingFrames += frameCount;
            emit(sink, false);
        }

        void flush(PcmSink sink) throws Exception {
            if (inRate == outRate) return;
            emit(sink, true);
            pendingFrames = 0;
            readPos = 0;
        }

        private void ensureCapacity(int frames) {
            int needed = frames * channels;
            if (needed <= pending.length) return;
            int size = pending.length;
            while (size < needed) size *= 2;
            pending = Arrays.copyOf(pending, size);
        }

        private void emit(PcmSink sink, boolean endOfStream)
                throws Exception {
            double step = (double) inRate / outRate;
            // Estimate output frames so one sink call carries a chunk.
            int estimate = (int) ((pendingFrames - readPos) / step) + 2;
            if (estimate <= 0) return;
            float[] out = new float[estimate * channels];
            int outFrames = 0;
            while (true) {
                int index = (int) Math.floor(readPos);
                if (endOfStream) {
                    if (index >= pendingFrames) break;
                } else if (index + 1 >= pendingFrames) {
                    break; // need the next frame to interpolate
                }
                if (outFrames == estimate) {
                    sink.accept(out, outFrames);
                    outFrames = 0;
                }
                double frac = readPos - index;
                int next = Math.min(index + 1, pendingFrames - 1);
                for (int ch = 0; ch < channels; ch++) {
                    float a = pending[index * channels + ch];
                    float b = pending[next * channels + ch];
                    out[outFrames * channels + ch] =
                        (float) (a + (b - a) * frac);
                }
                outFrames++;
                readPos += step;
            }
            if (outFrames > 0) sink.accept(out, outFrames);
            int consumed = Math.min(pendingFrames,
                (int) Math.floor(readPos));
            if (consumed > 0) {
                System.arraycopy(pending, consumed * channels, pending,
                    0, (pendingFrames - consumed) * channels);
                pendingFrames -= consumed;
                readPos -= consumed;
            }
        }
    }

    /** Convert interleaved frames between channel counts (1..n to
     *  1 or 2). Surround sources keep front L/R; mono duplicates. */
    private static float[] convertChannels(float[] in, int frames,
                                           int srcChannels,
                                           int dstChannels) {
        if (srcChannels == dstChannels) return in;
        float[] out = new float[frames * dstChannels];
        for (int i = 0; i < frames; i++) {
            if (dstChannels == 1) {
                float sum = 0;
                for (int ch = 0; ch < srcChannels; ch++) {
                    sum += in[i * srcChannels + ch];
                }
                out[i] = sum / srcChannels;
            } else if (srcChannels == 1) {
                out[i * 2] = in[i];
                out[i * 2 + 1] = in[i];
            } else {
                out[i * 2] = in[i * srcChannels];
                out[i * 2 + 1] = in[i * srcChannels + 1];
            }
        }
        return out;
    }

    /**
     * Decode the first audio track of {@code uri} to float PCM in
     * the target rate/channels and stream it to {@code sink}.
     * Works for any codec the phone has a decoder for (AAC, MP3,
     * Opus, Vorbis, FLAC, AMR, WAV/PCM, audio inside MP4/MKV...).
     * {@code progressPtsUs} receives decoder presentation times.
     */
    static void decodeAudioToPcm(Context context, Uri uri,
            int targetRate, int targetChannels, PcmSink sink,
            AtomicBoolean cancelled,
            java.util.function.LongConsumer progressPtsUs)
            throws Exception {
        decodeAudioRangeToPcm(context, uri, 0, -1, targetRate,
            targetChannels, sink, cancelled, progressPtsUs);
    }

    /** Step 13: decode only [startMs, endMs) (endMs < 0 =
     *  to the end), exact-sample trimmed after a sync seek,
     *  for join previews. Same streaming pipeline. */
    static void decodeAudioRangeToPcm(Context context, Uri uri,
            long startMs, long endMs, int targetRate,
            int targetChannels, PcmSink sink,
            AtomicBoolean cancelled,
            java.util.function.LongConsumer progressPtsUs)
            throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        try {
            extractor.setDataSource(context, uri, null);
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    format = f;
                    break;
                }
            }
            if (track < 0 || format == null) {
                throw new Exception("No audio track in this file.");
            }
            String mime = format.getString(MediaFormat.KEY_MIME);
            extractor.selectTrack(track);
            if (startMs > 0) {
                extractor.seekTo(startMs * 1000,
                    MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            }
            // Ask for 16-bit PCM; float output is handled too when a
            // decoder insists on it.
            try {
                format.setInteger(MediaFormat.KEY_PCM_ENCODING,
                    AudioFormat.ENCODING_PCM_16BIT);
            } catch (Exception ignored) {}
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(format, null, null, 0);
            decoder.start();

            int srcRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                : targetRate;
            int srcChannels =
                format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            int encoding = AudioFormat.ENCODING_PCM_16BIT;
            Resampler resampler =
                new Resampler(srcRate, targetRate, targetChannels);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputEos = false;
            boolean outputEos = false;
            long lastActivityMs = System.currentTimeMillis();
            while (!outputEos) {
                checkCancelled(cancelled);
                if (!inputEos) {
                    int inIndex = decoder.dequeueInputBuffer(10_000);
                    if (inIndex >= 0) {
                        ByteBuffer in = decoder.getInputBuffer(inIndex);
                        int size = 0;
                        if (in != null) {
                            in.clear();
                            long sampleUs =
                                extractor.getSampleTime();
                            size = endMs >= 0
                                    && sampleUs > endMs * 1000
                                ? -1
                                : extractor.readSampleData(in, 0);
                        }
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputEos = true;
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size,
                                Math.max(0, extractor.getSampleTime()), 0);
                            extractor.advance();
                        }
                        lastActivityMs = System.currentTimeMillis();
                    }
                }
                int outIndex = decoder.dequeueOutputBuffer(info, 10_000);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFormat = decoder.getOutputFormat();
                    int newRate = outFormat.containsKey(
                            MediaFormat.KEY_SAMPLE_RATE)
                        ? outFormat.getInteger(
                            MediaFormat.KEY_SAMPLE_RATE) : srcRate;
                    int newChannels = outFormat.containsKey(
                            MediaFormat.KEY_CHANNEL_COUNT)
                        ? outFormat.getInteger(
                            MediaFormat.KEY_CHANNEL_COUNT) : srcChannels;
                    if (outFormat.containsKey(
                            MediaFormat.KEY_PCM_ENCODING)) {
                        encoding = outFormat.getInteger(
                            MediaFormat.KEY_PCM_ENCODING);
                    }
                    if (newRate != srcRate
                            || newChannels != srcChannels) {
                        resampler.flush(sink);
                        srcRate = newRate;
                        srcChannels = newChannels;
                        resampler = new Resampler(srcRate, targetRate,
                            targetChannels);
                    }
                    lastActivityMs = System.currentTimeMillis();
                } else if (outIndex >= 0) {
                    lastActivityMs = System.currentTimeMillis();
                    if (info.size > 0
                            && (info.flags
                                & MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
                                == 0) {
                        ByteBuffer out = decoder.getOutputBuffer(outIndex);
                        if (out != null) {
                            out.position(info.offset);
                            out.limit(info.offset + info.size);
                            out.order(ByteOrder.LITTLE_ENDIAN);
                            float[] frames = pcmToFloat(out, encoding,
                                srcChannels);
                            int frameCount = srcChannels > 0
                                ? frames.length / srcChannels : 0;
                            if (frameCount > 0) {
                                float[] converted = convertChannels(
                                    frames, frameCount, srcChannels,
                                    targetChannels);
                                int skip = 0;
                                int keep = frameCount;
                                long ptsUs =
                                    info.presentationTimeUs;
                                if (startMs > 0 && srcRate > 0
                                        && ptsUs < startMs * 1000) {
                                    skip = (int) Math.min(
                                        frameCount,
                                        (startMs * 1000 - ptsUs)
                                            * srcRate / 1_000_000L);
                                }
                                if (endMs >= 0 && srcRate > 0) {
                                    long chunkEndUs = ptsUs
                                        + (long) frameCount
                                            * 1_000_000L / srcRate;
                                    if (chunkEndUs > endMs * 1000) {
                                        keep = (int) Math.max(0,
                                            Math.min(frameCount,
                                                (endMs * 1000
                                                    - Math.max(ptsUs,
                                                        startMs * 1000))
                                                    * srcRate
                                                    / 1_000_000L)
                                                + skip);
                                    }
                                }
                                keep = Math.min(keep - skip,
                                    frameCount - skip);
                                if (keep > 0) {
                                    float[] slice = skip == 0
                                            && keep == frameCount
                                        ? converted
                                        : java.util.Arrays
                                            .copyOfRange(converted,
                                                skip
                                                    * targetChannels,
                                                (skip + keep)
                                                    * targetChannels);
                                    resampler.add(slice, keep,
                                        sink);
                                }
                            }
                        }
                        if (progressPtsUs != null) {
                            progressPtsUs.accept(
                                info.presentationTimeUs);
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false);
                    if ((info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputEos = true;
                    }
                }
                if (System.currentTimeMillis() - lastActivityMs
                        > 30_000) {
                    throw new Exception(
                        "Audio decoder stopped responding.");
                }
            }
            resampler.flush(sink);
        } finally {
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                try { decoder.release(); } catch (Exception ignored) {}
            }
            extractor.release();
        }
    }

    private static float[] pcmToFloat(ByteBuffer buffer, int encoding,
                                      int channels) {
        if (channels <= 0) return new float[0];
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            int count = buffer.remaining() / 4;
            float[] out = new float[count];
            for (int i = 0; i < count; i++) out[i] = buffer.getFloat();
            return out;
        }
        if (encoding == AudioFormat.ENCODING_PCM_8BIT) {
            int count = buffer.remaining();
            float[] out = new float[count];
            for (int i = 0; i < count; i++) {
                out[i] = ((buffer.get() & 0xFF) - 128) / 128f;
            }
            return out;
        }
        if (encoding == 21) {
            // ENCODING_PCM_24BIT_PACKED (API 31+): 3-byte
            // little-endian samples. Never read as 16-bit.
            int count = buffer.remaining() / 3;
            float[] out = new float[count];
            for (int i = 0; i < count; i++) {
                int v = (buffer.get() & 0xFF)
                    | ((buffer.get() & 0xFF) << 8)
                    | (buffer.get() << 16);
                out[i] = v / 8388608f;
            }
            return out;
        }
        if (encoding == 22) {
            // ENCODING_PCM_32BIT (API 31+).
            int count = buffer.remaining() / 4;
            float[] out = new float[count];
            for (int i = 0; i < count; i++) {
                out[i] = buffer.getInt() / 2147483648f;
            }
            return out;
        }
        // Default: 16-bit signed little-endian (what we requested).
        int count = buffer.remaining() / 2;
        float[] out = new float[count];
        for (int i = 0; i < count; i++) {
            out[i] = buffer.getShort() / 32768f;
        }
        return out;
    }

    /**
     * AAC encoder + MP4 muxer fed with float PCM frames. Owns the
     * output file until {@link #finish()} finalizes it; on
     * {@link #abort()} the partial file is deleted.
     */
    static final class AacEncoder implements PcmSink {
        private final File output;
        private final int sampleRate;
        private final int channels;
        private final AtomicBoolean cancelled;
        private final GainCurve gain; // may be null (unity)
        private MediaCodec encoder;
        private MediaMuxer muxer;
        private int muxerTrack = -1;
        private boolean muxerStarted = false;
        private long framesQueued = 0;
        private long samplesWritten = 0;
        private final ByteArrayOutputStream pendingPcm =
            new ByteArrayOutputStream();
        private int pendingFrames = 0;
        private static final int CHUNK_FRAMES = 8192;

        AacEncoder(File output, int sampleRate, int channels,
                   int bitrate, AtomicBoolean cancelled,
                   GainCurve gain) throws Exception {
            this.output = output;
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.cancelled = cancelled;
            this.gain = gain;
            int safeBitrate = Logic.clampAudioBitrate(bitrate,
                Engine.maxAacBitrate());
            MediaFormat format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels);
            format.setInteger(MediaFormat.KEY_BIT_RATE, safeBitrate);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,
                CHUNK_FRAMES * channels * 2);
            encoder = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_AUDIO_AAC);
            encoder.configure(format, null, null,
                MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            muxer = new MediaMuxer(output.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }

        @Override
        public void accept(float[] frames, int frameCount)
                throws Exception {
            for (int i = 0; i < frameCount; i++) {
                float g = gain == null ? 1f
                    : gain.gainAt(framesQueued + pendingFrames);
                for (int ch = 0; ch < channels; ch++) {
                    float sample = frames[i * channels + ch] * g;
                    if (sample > 1f) sample = 1f;
                    if (sample < -1f) sample = -1f;
                    int v = Math.round(sample * 32767f);
                    pendingPcm.write(v & 0xFF);
                    pendingPcm.write((v >> 8) & 0xFF);
                }
                pendingFrames++;
                if (pendingFrames >= CHUNK_FRAMES) flushPending();
            }
        }

        void acceptSilence(long frameCount) throws Exception {
            float[] zeros = new float[CHUNK_FRAMES * channels];
            long left = frameCount;
            while (left > 0) {
                int chunk = (int) Math.min(CHUNK_FRAMES, left);
                accept(zeros, chunk);
                left -= chunk;
            }
        }

        long framesQueued() { return framesQueued + pendingFrames; }

        private void flushPending() throws Exception {
            if (pendingFrames == 0) return;
            byte[] pcm = pendingPcm.toByteArray();
            int frames = pendingFrames;
            pendingPcm.reset();
            pendingFrames = 0;
            feed(pcm, frames, false);
        }

        private void feed(byte[] pcm, int frames, boolean eos)
                throws Exception {
            long ptsUs = framesQueued * 1_000_000L / sampleRate;
            int offset = 0;
            long stallStart = System.currentTimeMillis();
            while (offset < pcm.length || eos) {
                checkCancelled(cancelled);
                int inIndex = encoder.dequeueInputBuffer(10_000);
                if (inIndex < 0) {
                    drain(false);
                    if (System.currentTimeMillis() - stallStart
                            > 30_000) {
                        throw new Exception(
                            "Audio encoder stopped responding.");
                    }
                    continue;
                }
                stallStart = System.currentTimeMillis();
                ByteBuffer in = encoder.getInputBuffer(inIndex);
                int capacity = in == null ? 0 : in.capacity();
                int chunk = Math.min(capacity, pcm.length - offset);
                // Keep chunks frame-aligned.
                chunk -= chunk % (channels * 2);
                if (chunk <= 0 && !eos) {
                    throw new Exception(
                        "Audio encoder buffer too small.");
                }
                in.clear();
                if (chunk > 0) in.put(pcm, offset, chunk);
                long chunkPts = ptsUs
                    + (offset / (channels * 2)) * 1_000_000L
                        / sampleRate;
                boolean last = eos && offset + chunk >= pcm.length;
                encoder.queueInputBuffer(inIndex, 0, chunk, chunkPts,
                    last ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                offset += chunk;
                if (last) break;
                drain(false);
            }
            framesQueued += frames;
            drain(false);
        }

        private void drain(boolean endOfStream) throws Exception {
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long stallStart = System.currentTimeMillis();
            while (true) {
                checkCancelled(cancelled);
                int outIndex = encoder.dequeueOutputBuffer(info,
                    endOfStream ? 10_000 : 0);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) {
                        throw new Exception(
                            "Audio encoder format changed twice.");
                    }
                    muxerTrack = muxer.addTrack(
                        encoder.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                    stallStart = System.currentTimeMillis();
                } else if (outIndex >= 0) {
                    stallStart = System.currentTimeMillis();
                    ByteBuffer out = encoder.getOutputBuffer(outIndex);
                    if (info.size > 0 && out != null
                            && (info.flags
                                & MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
                                == 0) {
                        if (!muxerStarted) {
                            throw new Exception(
                                "Audio encoder produced data before "
                                    + "its format.");
                        }
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        muxer.writeSampleData(muxerTrack, out, info);
                        samplesWritten++;
                    }
                    encoder.releaseOutputBuffer(outIndex, false);
                    if ((info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            != 0) {
                        return;
                    }
                } else if (!endOfStream) {
                    return;
                }
                if (endOfStream && System.currentTimeMillis()
                        - stallStart > 30_000) {
                    throw new Exception(
                        "Audio encoder stopped responding.");
                }
            }
        }

        /** Finalize the M4A. Throws (and deletes the file) when no
         *  audio samples were actually written. */
        File finish() throws Exception {
            flushPending();
            feed(new byte[0], 0, true);
            drain(true);
            releaseCodec();
            if (!muxerStarted || samplesWritten == 0) {
                abortMuxer();
                deleteQuietly(output);
                throw new Exception(
                    "No audio could be encoded from this file.");
            }
            muxer.stop();
            muxer.release();
            muxer = null;
            verifyOutput(output, "Audio encode");
            return output;
        }

        void abort() {
            releaseCodec();
            abortMuxer();
            deleteQuietly(output);
        }

        private void releaseCodec() {
            if (encoder != null) {
                try { encoder.stop(); } catch (Exception ignored) {}
                try { encoder.release(); } catch (Exception ignored) {}
                encoder = null;
            }
        }

        private void abortMuxer() {
            if (muxer != null) {
                try { muxer.stop(); } catch (Exception ignored) {}
                try { muxer.release(); } catch (Exception ignored) {}
                muxer = null;
            }
        }
    }

    private static int[] targetFormat(Context context, List<Uri> inputs,
                                      AudioOptions options)
            throws Exception {
        AudioInfo first = probeAudio(context, inputs.get(0));
        if (!first.hasAudio()) {
            throw new Exception("No audio track in the first file.");
        }
        int rate = options != null && options.sampleRate > 0
            ? snapSampleRate(options.sampleRate)
            : snapSampleRate(first.sampleRate);
        int channels = options != null && options.channels > 0
            ? Math.max(1, Math.min(2, options.channels))
            : Math.max(1, Math.min(2,
                first.channels > 0 ? first.channels : 2));
        return new int[]{rate, channels};
    }

    // ------------------------------------------------------------ fade in/out

    /**
     * Apply a linear fade-in and/or fade-out to one audio file and
     * encode M4A. Two passes for exactness: decode to a temporary
     * raw PCM file in cache (counting real frames, so the fade-out
     * lands exactly at the end even when container duration metadata
     * lies), then stream it through the gain ramp into the AAC
     * encoder. Temp PCM is ~176 KB per second of stereo 44.1 kHz
     * audio and is deleted afterwards; very long files need that
     * much free cache space, checked up front when duration is
     * known.
     *
     * <p>Fade durations longer than the file are clamped to the
     * file length; overlapping fades multiply, which is the natural
     * result. At least one fade must be &gt; 0.
     */
    public static File fadeAudio(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            AudioOptions options, Progress progress,
            AtomicBoolean cancelled) throws Exception {
        return fadeAudio(context, input, output, fadeInMs,
            fadeOutMs, 0, 0, options, progress, cancelled);
    }

    /** Step 30 Fade this part: startMs > 0 trims the result
     *  to begin at that moment, then fades in from there
     *  and out at the end. Original is never touched. */
    public static File fadeAudio(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            long startMs, AudioOptions options,
            Progress progress,
            AtomicBoolean cancelled) throws Exception {
        return fadeAudio(context, input, output, fadeInMs,
            fadeOutMs, startMs, 0, options, progress,
            cancelled);
    }

    /** Full form: endMs > startMs also trims the end
     *  (ringtone from here uses start..start+30s). Zero
     *  fades with a start point is a plain trim. */
    public static File fadeAudio(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            long startMs, long endMs, AudioOptions options,
            Progress progress,
            AtomicBoolean cancelled) throws Exception {
        requireBackground("Fade");
        AtomicBoolean cancel = flag(cancelled);
        if (input == null) throw new Exception("No audio file picked.");
        if (fadeInMs <= 0 && fadeOutMs <= 0 && startMs <= 0) {
            throw new Exception("Set a fade in or fade out first.");
        }
        AudioOptions opts = options != null ? options : new AudioOptions();
        prepareOutput(output);
        Reporter reporter = new Reporter(progress);
        int[] target = targetFormat(context,
            Collections.singletonList(input), opts);
        int rate = target[0];
        int channels = target[1];
        AudioInfo info = probeAudio(context, input);
        if (info.durationMs > 0) {
            long pcmBytes = info.durationMs / 1000 * rate * channels * 2;
            long free = output.getAbsoluteFile().getParentFile() == null
                ? Long.MAX_VALUE
                : output.getAbsoluteFile().getParentFile()
                    .getUsableSpace();
            if (free > 0 && pcmBytes > free) {
                throw new Exception(
                    "Not enough free space for the fade pass.");
            }
        }
        File pcmTemp = new File(output.getAbsoluteFile().getParentFile(),
            output.getName() + ".pcm.tmp");
        deleteQuietly(pcmTemp);
        AacEncoder encoder = null;
        try {
            // Pass 1: decode to raw PCM16 temp, count real frames.
            final long[] totalFrames = {0};
            try (FileOutputStream pcmOut =
                     new FileOutputStream(pcmTemp)) {
                PcmSink fileSink = (frames, frameCount) -> {
                    byte[] bytes = new byte[frameCount * channels * 2];
                    int p = 0;
                    for (int i = 0; i < frameCount * channels; i++) {
                        float s = Math.max(-1f, Math.min(1f, frames[i]));
                        int v = Math.round(s * 32767f);
                        bytes[p++] = (byte) (v & 0xFF);
                        bytes[p++] = (byte) ((v >> 8) & 0xFF);
                    }
                    pcmOut.write(bytes);
                    totalFrames[0] += frameCount;
                };
                decodeAudioToPcm(context, input, rate, channels,
                    fileSink, cancel, ptsUs -> {
                        if (info.durationMs > 0) {
                            reporter.report((int) Math.min(49,
                                ptsUs / 1000 * 50 / info.durationMs),
                                "Reading audio");
                        }
                    });
            }
            if (totalFrames[0] <= 0) {
                throw new Exception(
                    "No audio could be read from this file.");
            }
            reporter.report(50, "Applying fade");
            long startFrames = startMs > 0
                ? Math.min(totalFrames[0] - 1,
                    startMs * rate / 1000) : 0;
            if (startFrames > 0) {
                totalFrames[0] -= startFrames;
            }
            if (endMs > startMs) {
                long keepFrames = (endMs - startMs)
                    * rate / 1000;
                if (keepFrames > 0) {
                    totalFrames[0] = Math.min(
                        totalFrames[0], keepFrames);
                }
            }
            long fadeInFrames = Math.min(totalFrames[0],
                Math.max(0, fadeInMs) * rate / 1000);
            long fadeOutFrames = Math.min(totalFrames[0],
                Math.max(0, fadeOutMs) * rate / 1000);
            GainCurve gain = frameIndex -> {
                float g = 1f;
                if (fadeInFrames > 0 && frameIndex < fadeInFrames) {
                    g *= (float) frameIndex / fadeInFrames;
                }
                long fromEnd = totalFrames[0] - 1 - frameIndex;
                if (fadeOutFrames > 0 && fromEnd < fadeOutFrames) {
                    g *= Math.max(0f,
                        (float) fromEnd / fadeOutFrames);
                }
                return g;
            };
            // Pass 2: stream temp PCM through the gain ramp.
            encoder = new AacEncoder(output, rate, channels,
                opts.bitrate, cancel, gain);
            byte[] buffer = new byte[8192 * channels * 2];
            long framesDone = 0;
            try (FileInputStream pcmIn = new FileInputStream(pcmTemp)) {
                if (startFrames > 0) {
                    long skipBytes = startFrames * channels * 2;
                    while (skipBytes > 0) {
                        long skipped = pcmIn.skip(skipBytes);
                        if (skipped <= 0) break;
                        skipBytes -= skipped;
                    }
                }
                int read;
                while ((read = pcmIn.read(buffer)) > 0) {
                    checkCancelled(cancel);
                    int frames = read / (channels * 2);
                    float[] samples = new float[frames * channels];
                    for (int i = 0; i < frames * channels; i++) {
                        int v = (buffer[i * 2] & 0xFF)
                            | (buffer[i * 2 + 1] << 8);
                        samples[i] = v / 32768f;
                    }
                    if (framesDone + frames
                            > totalFrames[0]) {
                        int keep = (int) Math.max(0,
                            totalFrames[0] - framesDone);
                        if (keep <= 0) break;
                        float[] part = new float[
                            keep * channels];
                        System.arraycopy(samples, 0, part, 0,
                            part.length);
                        encoder.accept(part, keep);
                        framesDone += keep;
                        break;
                    }
                    encoder.accept(samples, frames);
                    framesDone += frames;
                    reporter.report(50 + (int) Math.min(49,
                        framesDone * 50 / totalFrames[0]),
                        "Applying fade");
                }
            }
            File result = encoder.finish();
            encoder = null;
            reporter.report(100, "Fade applied");
            return result;
        } catch (Exception e) {
            if (encoder != null) encoder.abort();
            else deleteQuietly(output);
            throw e;
        } finally {
            deleteQuietly(pcmTemp);
        }
    }

    public static TaskHandle fadeAudioAsync(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            AudioOptions options, Progress progress,
            Callback<File> callback) {
        return fadeAudioAsync(context, input, output, fadeInMs,
            fadeOutMs, 0, 0, options, progress, callback);
    }

    public static TaskHandle fadeAudioAsync(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            long startMs, AudioOptions options,
            Progress progress, Callback<File> callback) {
        return fadeAudioAsync(context, input, output, fadeInMs,
            fadeOutMs, startMs, 0, options, progress, callback);
    }

    public static TaskHandle fadeAudioAsync(Context context, Uri input,
            File output, long fadeInMs, long fadeOutMs,
            long startMs, long endMs, AudioOptions options,
            Progress progress, Callback<File> callback) {
        Context app = context.getApplicationContext();
        return submitAsync(cancel -> fadeAudio(app, input, output,
            fadeInMs, fadeOutMs, startMs, endMs, options,
            progress, cancel), callback);
    }

    // ------------------------------------------------------------ ringtone

    /** Outcome of a ringtone set/reset attempt. */
    public static final class RingtoneResult {
        public final boolean success;
        /** True when WRITE_SETTINGS access is missing; open
         *  {@link #settingsIntent} and retry after the user grants. */
        public final boolean needsWriteSettings;
        /** The MediaStore Uri that was set (null when not set). */
        public final Uri ringtoneUri;
        /** The default that was in place before (may be null). */
        public final Uri previousUri;
        public final Intent settingsIntent;
        /** Step 20: true only when the actual default
         *  read back exactly as set/restored. Success
         *  means verified; anything else is stated. */
        public final boolean verified;
        public final String message;

        RingtoneResult(boolean success, boolean needsWriteSettings,
                       Uri ringtoneUri, Uri previousUri,
                       Intent settingsIntent, boolean verified,
                       String message) {
            this.success = success;
            this.needsWriteSettings = needsWriteSettings;
            this.ringtoneUri = ringtoneUri;
            this.previousUri = previousUri;
            this.settingsIntent = settingsIntent;
            this.verified = verified;
            this.message = message;
        }
    }

    // Separate prefs file on purpose: Store.Prefs.reset() must not
    // wipe the saved previous ringtone.
    private static final String RINGTONE_PREFS = "zyro_newtools";
    private static final String KEY_PREV_PREFIX = "prev_ringtone_";
    private static final String KEY_OURS_PREFIX = "our_ringtone_";
    // Step 21: history list per type, same shared
    // storage as Ringtone; legacy prev/ours keys stay
    // synced for the Ringtone screen.
    private static final String KEY_HISTORY_PREFIX =
        "history_tone_";
    private static final String SILENT = "";

    private static SharedPreferences ringtonePrefs(Context context) {
        return context.getSharedPreferences(RINGTONE_PREFS,
            Context.MODE_PRIVATE);
    }

    /** True when the app may change system settings (ringtone).
     *  WRITE_SETTINGS is already declared in the manifest; on
     *  Android 6+ the user must also grant it on the special
     *  access screen, which {@link #writeSettingsIntent} opens. */
    public static boolean canWriteSettings(Context context) {
        return Build.VERSION.SDK_INT < 23
            || Settings.System.canWrite(context);
    }

    /** Intent for the "Modify system settings" grant screen. */
    public static Intent writeSettingsIntent(Context context) {
        Intent intent = new Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    /** Current default Uri for a RingtoneManager type, or null. */
    public static Uri currentRingtoneUri(Context context, int type) {
        try {
            return RingtoneManager.getActualDefaultRingtoneUri(
                context, type);
        } catch (Exception e) {
            return null;
        }
    }

    /** Display title for a tone Uri; silent and unknown
     *  tones get plain labels, never a fake name. */
    public static String toneTitle(Context context,
            String uriString) {
        if (uriString == null || uriString.isEmpty()) {
            return "None (silent)";
        }
        Uri uri = Uri.parse(uriString);
        String title = null;
        try (Cursor c = context.getContentResolver().query(
                uri, new String[]{
                    MediaStore.Audio.Media.TITLE},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                title = c.getString(0);
            }
        } catch (Exception ignored) {}
        if (title == null || title.trim().isEmpty()) {
            try {
                android.media.Ringtone ring =
                    RingtoneManager.getRingtone(context, uri);
                if (ring != null) {
                    title = ring.getTitle(context);
                }
            } catch (Exception ignored) {}
        }
        if (title == null || title.trim().isEmpty()) {
            String segment = uri.getLastPathSegment();
            title = segment == null || segment.isEmpty()
                ? "System tone" : segment;
        }
        return title.trim();
    }

    /**
     * True when a saved tone can still be played: silent
     * always can, system/settings Uris are the phone's
     * own, a MediaStore row must still exist, a file
     * must still be on disk. A deleted old file is
     * reported missing instead of blindly restored.
     */
    public static boolean toneUriExists(Context context,
            String uriString) {
        if (uriString == null || uriString.isEmpty()) {
            return true;
        }
        Uri uri = Uri.parse(uriString);
        String scheme = uri.getScheme();
        if ("file".equals(scheme)) {
            String path = uri.getPath();
            return path != null && new File(path).exists();
        }
        if ("android.resource".equals(scheme)) return true;
        if ("content".equals(scheme)) {
            String authority = uri.getAuthority();
            if (authority != null
                    && authority.startsWith("settings")) {
                return true;
            }
            try (Cursor c = context.getContentResolver()
                    .query(uri, new String[]{
                        MediaStore.MediaColumns._ID},
                        null, null, null)) {
                if (c != null) return c.moveToFirst();
            } catch (SecurityException e) {
                // Unknown, not deleted: system tones
                // must never false-positive as missing.
                return true;
            } catch (Exception ignored) {}
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                return in != null;
            } catch (SecurityException e) {
                return true;
            } catch (Exception e) {
                return false;
            }
        }
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Encoded history for a type, migrating the legacy
     * single-slot previous/ours records on first read.
     * Migrated entries carry time 0 ("Saved earlier"):
     * no date is invented for them.
     */
    public static String toneHistoryEncoded(
            Context context, int type) {
        SharedPreferences prefs = ringtonePrefs(context);
        String encoded = prefs.getString(
            KEY_HISTORY_PREFIX + type, null);
        if (encoded != null) return encoded;
        String migrated = "";
        String ours = prefs.getString(
            KEY_OURS_PREFIX + type, null);
        boolean hasPrev = prefs.contains(
            KEY_PREV_PREFIX + type);
        String prev = hasPrev
            ? prefs.getString(KEY_PREV_PREFIX + type, SILENT)
            : null;
        if (hasPrev) {
            migrated = Logic.toneHistoryAdd(migrated,
                prev == null ? SILENT : prev,
                toneTitle(context, prev), 0,
                Logic.TONE_SRC_PREVIOUS);
        }
        if (ours != null && !ours.isEmpty()) {
            migrated = Logic.toneHistoryAdd(migrated, ours,
                toneTitle(context, ours), 0,
                Logic.TONE_SRC_ZYRO);
        }
        prefs.edit().putString(KEY_HISTORY_PREFIX + type,
            migrated).commit();
        return migrated;
    }

    /** Record one tone in history, newest first. */
    public static void recordToneHistory(Context context,
            int type, String uri, String name,
            String source) {
        String encoded = toneHistoryEncoded(context, type);
        String updated = Logic.toneHistoryAdd(encoded,
            uri == null ? SILENT : uri, name,
            System.currentTimeMillis(), source);
        ringtonePrefs(context).edit()
            .putString(KEY_HISTORY_PREFIX + type, updated)
            .commit();
    }

    /** Forget one history record only; the tone file
     *  itself is never touched. */
    public static void removeToneHistory(Context context,
            int type, String uri) {
        String target = uri == null ? SILENT : uri;
        java.util.List<String[]> entries =
            Logic.toneHistoryDecode(
                toneHistoryEncoded(context, type));
        entries.removeIf(e -> target.equals(e[0]));
        SharedPreferences prefs = ringtonePrefs(context);
        SharedPreferences.Editor editor = prefs.edit()
            .putString(KEY_HISTORY_PREFIX + type,
                Logic.toneHistoryEncode(entries));
        // Keep legacy keys honest: a forgotten record
        // must not resurrect as "previous saved".
        if (target.equals(prefs.getString(
                KEY_PREV_PREFIX + type, null))) {
            editor.remove(KEY_PREV_PREFIX + type);
        }
        if (target.equals(prefs.getString(
                KEY_OURS_PREFIX + type, null))) {
            editor.remove(KEY_OURS_PREFIX + type);
        }
        editor.commit();
    }

    /**
     * Keep the legacy prev/ours keys in step after a
     * verified restore, so the Ringtone screen's
     * per-type restore toggles back to the tone that
     * was displaced instead of losing it.
     */
    public static void syncToneLegacy(Context context,
            int type, String displacedUri,
            String restoredUri) {
        SharedPreferences.Editor editor =
            ringtonePrefs(context).edit();
        editor.putString(KEY_PREV_PREFIX + type,
            displacedUri == null ? SILENT : displacedUri);
        if (restoredUri == null || restoredUri.isEmpty()) {
            editor.remove(KEY_OURS_PREFIX + type);
        } else {
            editor.putString(KEY_OURS_PREFIX + type,
                restoredUri);
        }
        editor.commit();
    }


    /**
     * Set an audio file as the default ringtone (or notification /
     * alarm when {@code type} says so).
     *
     * <p>Real flow: check WRITE_SETTINGS access first (returns
     * {@code needsWriteSettings} with the grant intent, copying
     * nothing); save the current default for
     * {@link #resetRingtone} — but only the first time, so setting
     * a second Zyro ringtone never overwrites the original
     * pre-Zyro default; copy the source into MediaStore under
     * Ringtones/Notifications/Alarms with the matching
     * IS_RINGTONE/IS_NOTIFICATION/IS_ALARM flag (Store's gallery
     * save cannot be reused here because it targets Music and sets
     * no ringtone flag); then
     * {@code RingtoneManager.setActualDefaultRingtoneUri} and verify
     * by reading the actual default back.
     *
     * <p>Blocking (file copy); call off the main thread. The copied
     * MediaStore row is kept after a later reset so the user can
     * re-pick it; it is one small audio file in Ringtones.
     * On Android 7-9 the legacy public-folder path needs the
     * WRITE_EXTERNAL_STORAGE runtime permission (already in the
     * manifest with maxSdk 28); without it the copy fails and the
     * result says so.
     */
    public static RingtoneResult setRingtone(Context context,
            Uri source, String displayName, int type) {
        if (source == null) {
            return new RingtoneResult(false, false, null, null, null,
                false, "No audio file picked.");
        }
        if (!canWriteSettings(context)) {
            return new RingtoneResult(false, true, null,
                currentRingtoneUri(context, type),
                writeSettingsIntent(context), false,
                "Allow \"Modify system settings\" to set a tone.");
        }
        SharedPreferences prefs = ringtonePrefs(context);
        Uri current = currentRingtoneUri(context, type);
        String ours = prefs.getString(KEY_OURS_PREFIX + type, null);
        boolean currentIsOurs = current != null && ours != null
            && ours.equals(current.toString());
        String savedPrev = prefs.getString(
            KEY_PREV_PREFIX + type, null);
        String keep = Logic.tonePreviousToKeep(
            current == null ? null : current.toString(),
            ours,
            savedPrev == null || savedPrev.isEmpty()
                ? null : savedPrev);
        Uri previousToSave = keep == null
            ? null : Uri.parse(keep);
        Uri copied;
        try {
            copied = copyToRingtoneStore(context, source, displayName,
                type);
        } catch (Exception e) {
            return new RingtoneResult(false, false, null,
                previousToSave, null, false,
                "Could not copy the tone: " + e.getMessage());
        }
        if (copied == null) {
            return new RingtoneResult(false, false, null,
                previousToSave, null, false,
                "Could not copy the tone into system storage.");
        }
        try {
            RingtoneManager.setActualDefaultRingtoneUri(context, type,
                copied);
        } catch (Exception e) {
            return new RingtoneResult(false, false, copied,
                previousToSave, null, false,
                "Copied to " + Logic.toneFolderName(type)
                    + ", but Android refused to set it: "
                    + e.getMessage());
        }
        Uri actual = currentRingtoneUri(context, type);
        boolean verified = Logic.toneSetVerified(
            actual == null ? null : actual.toString(),
            copied.toString());
        if (verified) {
            // Records change only after the phone
            // confirms: an unverified or refused set
            // leaves previous/ours/history untouched.
            if (!currentIsOurs) {
                prefs.edit().putString(
                    KEY_PREV_PREFIX + type,
                    current == null ? SILENT
                        : current.toString()).commit();
                recordToneHistory(context, type,
                    current == null ? SILENT
                        : current.toString(),
                    toneTitle(context,
                        current == null ? SILENT
                            : current.toString()),
                    Logic.TONE_SRC_PREVIOUS);
            }
            recordToneHistory(context, type,
                copied.toString(),
                Logic.toneNameClean(displayName, null),
                Logic.TONE_SRC_ZYRO);
            prefs.edit().putString(KEY_OURS_PREFIX + type,
                copied.toString()).commit();
        }
        // Step 20 honesty: success only on read-back.
        // Some phones limit the change; then the copy
        // is in the tone folder and the note says the
        // default was not confirmed.
        return new RingtoneResult(verified, false, copied,
            previousToSave, null, verified,
            verified
                ? Logic.toneTypeLabel(type)
                    + " set and confirmed by the phone."
                : "Saved to " + Logic.toneFolderName(type)
                    + ", but this phone did not confirm "
                    + "the new " + Logic.toneTypeLabel(type)
                        .toLowerCase(java.util.Locale.US)
                    + ". Pick it in phone Settings if "
                    + "needed.");
    }

    /** Convenience: default ringtone type. */
    public static RingtoneResult setRingtone(Context context,
            Uri source, String displayName) {
        return setRingtone(context, source, displayName,
            RingtoneManager.TYPE_RINGTONE);
    }

    public static TaskHandle setRingtoneAsync(Context context,
            Uri source, String displayName, int type,
            Callback<RingtoneResult> callback) {
        Context app = context.getApplicationContext();
        return submitAsync(cancel -> setRingtone(app, source,
            displayName, type), callback);
    }

    /**
     * Restore the default that was in place before Zyro first set
     * one (saved in prefs by {@link #setRingtone}). Fails honestly
     * when nothing was saved or WRITE_SETTINGS access is missing.
     * Step 21: a saved Uri whose file was deleted outside the
     * app is refused plainly instead of blindly set, and a
     * verified restore records the displaced tone in history
     * instead of deleting the records.
     */
    public static RingtoneResult resetRingtone(Context context,
                                               int type) {
        if (Logic.clampToneType(type)
                == Logic.TONE_SAVE_ONLY) {
            return new RingtoneResult(false, false, null,
                null, null, false,
                "Pick Ringtone, Notification or Alarm "
                    + "first.");
        }
        SharedPreferences prefs = ringtonePrefs(context);
        if (!prefs.contains(KEY_PREV_PREFIX + type)) {
            return new RingtoneResult(false, false,
                currentRingtoneUri(context, type), null, null,
                false,
                "No previous " + Logic.toneTypeLabel(type)
                    .toLowerCase(java.util.Locale.US)
                    + " was saved by Zyro.");
        }
        if (!canWriteSettings(context)) {
            return new RingtoneResult(false, true,
                currentRingtoneUri(context, type), null,
                writeSettingsIntent(context), false,
                "Allow \"Modify system settings\" to restore "
                    + "the previous tone.");
        }
        String saved = prefs.getString(KEY_PREV_PREFIX + type, SILENT);
        Uri restore = saved == null || saved.isEmpty() ? null
            : Uri.parse(saved);
        if (restore != null
                && !toneUriExists(context, saved)) {
            return new RingtoneResult(false, false,
                currentRingtoneUri(context, type), restore,
                null, false,
                "That previous tone file is missing on "
                    + "your phone, so it cannot be "
                    + "restored. Open Reset Tone to use "
                    + "the system default instead.");
        }
        Uri displaced = currentRingtoneUri(context, type);
        String displacedUri = displaced == null
            ? SILENT : displaced.toString();
        try {
            RingtoneManager.setActualDefaultRingtoneUri(context, type,
                restore);
        } catch (Exception e) {
            return new RingtoneResult(false, false,
                currentRingtoneUri(context, type), restore, null,
                false,
                "Android refused to restore it: " + e.getMessage());
        }
        Uri actual = currentRingtoneUri(context, type);
        boolean verified = restore == null ? actual == null
            : actual != null
                && actual.toString().equals(restore.toString());
        if (verified) {
            recordToneHistory(context, type, displacedUri,
                toneTitle(context, displacedUri),
                Logic.TONE_SRC_BEFORE_RESTORE);
            syncToneLegacy(context, type, displacedUri,
                saved == null ? SILENT : saved);
        }
        // Unverified restore keeps the saved previous
        // so the owner can try again; success is
        // read-back only.
        return new RingtoneResult(verified, false, actual,
            restore, null, verified,
            verified ? "Previous "
                    + Logic.toneTypeLabel(type)
                        .toLowerCase(java.util.Locale.US)
                    + " restored and confirmed."
                : "Restore was not confirmed by this "
                    + "phone. The previous tone is still "
                    + "remembered.");
    }

    public static RingtoneResult resetRingtone(Context context) {
        return resetRingtone(context, RingtoneManager.TYPE_RINGTONE);
    }

    /** True when a previous tone is remembered for a
     *  type (Step 20 per-type restore). */
    public static boolean hasPreviousRingtone(
            Context context, int type) {
        if (Logic.clampToneType(type)
                == Logic.TONE_SAVE_ONLY) {
            return false;
        }
        return ringtonePrefs(context)
            .contains(KEY_PREV_PREFIX + type);
    }

    private static Uri copyToRingtoneStore(Context context, Uri source,
            String displayName, int type) throws Exception {
        String mime = context.getContentResolver().getType(source);
        if (mime == null || !mime.startsWith("audio/")) {
            mime = "audio/mp4";
        }
        String base = displayName == null ? "Zyro Ringtone"
            : displayName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = Logic.safeDisplayName(base);
        String name = base + extensionForMime(mime);
        String dir = type == RingtoneManager.TYPE_NOTIFICATION
            ? Environment.DIRECTORY_NOTIFICATIONS
            : type == RingtoneManager.TYPE_ALARM
                ? Environment.DIRECTORY_ALARMS
                : Environment.DIRECTORY_RINGTONES;

        long sourceBytes = -1;
        try (android.os.ParcelFileDescriptor pfd = context
                .getContentResolver().openFileDescriptor(source, "r")) {
            if (pfd != null) sourceBytes = pfd.getStatSize();
        } catch (Exception ignored) {}

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.Audio.Media.TITLE, base);
        values.put(MediaStore.Audio.Media.IS_MUSIC, 0);
        int[] toneFlags = Logic.toneFlags(type);
        values.put(MediaStore.Audio.Media.IS_RINGTONE,
            toneFlags[0]);
        values.put(MediaStore.Audio.Media.IS_NOTIFICATION,
            toneFlags[1]);
        values.put(MediaStore.Audio.Media.IS_ALARM,
            toneFlags[2]);

        if (Build.VERSION.SDK_INT >= 29) {
            Uri collection = MediaStore.Audio.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, dir);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = context.getContentResolver().insert(collection,
                values);
            if (uri == null) return null;
            long written = copyUriToUri(context, source, uri);
            if (written <= 0
                    || (sourceBytes > 0 && written != sourceBytes)) {
                try {
                    context.getContentResolver().delete(uri, null,
                        null);
                } catch (Exception ignored) {}
                return null;
            }
            ContentValues publish = new ContentValues();
            publish.put(MediaStore.MediaColumns.IS_PENDING, 0);
            try {
                context.getContentResolver().update(uri, publish,
                    null, null);
            } catch (Exception ignored) {}
            return uri;
        }
        // Android 7-9: real file in the public folder + MediaStore
        // row (same pattern as Store.saveLegacy).
        File folder = Environment.getExternalStoragePublicDirectory(dir);
        if (!folder.exists() && !folder.mkdirs()) return null;
        File dest = new File(folder, name);
        int suffix = 1;
        while (dest.exists()) {
            dest = new File(folder,
                base + " (" + suffix++ + ")" + extensionForMime(mime));
        }
        long written;
        try (InputStream in =
                 context.getContentResolver().openInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            if (in == null) return null;
            written = copyStream(in, out);
        }
        if (written <= 0
                || (sourceBytes > 0 && written != sourceBytes)) {
            deleteQuietly(dest);
            return null;
        }
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, dest.getName());
        values.put(MediaStore.MediaColumns.DATA,
            dest.getAbsolutePath());
        values.put(MediaStore.MediaColumns.SIZE, dest.length());
        Uri uri = context.getContentResolver().insert(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            android.media.MediaScannerConnection.scanFile(context,
                new String[]{dest.getAbsolutePath()},
                new String[]{mime}, null);
            return Uri.fromFile(dest);
        }
        return uri;
    }

    private static String extensionForMime(String mime) {
        switch (mime) {
            case "audio/mpeg": return ".mp3";
            case "audio/ogg": return ".ogg";
            case "audio/wav":
            case "audio/x-wav": return ".wav";
            case "audio/aac": return ".aac";
            case "audio/flac": return ".flac";
            case "audio/amr": return ".amr";
            case "audio/mp4":
            default: return ".m4a";
        }
    }

    private static long copyStream(InputStream in, OutputStream out)
            throws IOException {
        byte[] buf = new byte[256 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            total += n;
        }
        out.flush();
        return total;
    }

    private static long copyUriToUri(Context context, Uri source,
                                     Uri dest) throws Exception {
        try (InputStream in =
                 context.getContentResolver().openInputStream(source);
             OutputStream out =
                 context.getContentResolver().openOutputStream(dest)) {
            if (in == null || out == null) return -1;
            return copyStream(in, out);
        }
    }
}
