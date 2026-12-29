package com.zyro.compress;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.media3.common.Effect;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.audio.SonicAudioProcessor;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.SpeedChangeEffect;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.transformer.Codec;
import androidx.media3.transformer.DefaultAssetLoaderFactory;
import androidx.media3.transformer.DefaultDecoderFactory;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.EncoderSelector;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Hardware transcoding through Jetpack Media3 Transformer. */
public final class Engine {

    public static final class JobSpec {
        public Uri input;
        public int videoBitrate = 0;      // 0 = encoder default
        public int audioBitrate = 128_000;
        public boolean h265 = true;
        public int targetHeight = 0;      // exact output height, 0 = original
        public int targetWidth = 0;       // exact output width, 0 = original
        public int capShortSide = 0;      // resolution cap for fallback plan
        public int sourceWidth = 0;
        public int sourceHeight = 0;
        public int frameRate = 0;         // 0 = keep original
        public boolean mute = false;
        public boolean removeVideo = false;
        public long trimStartMs = 0;
        public long trimEndMs = 0;
        public float speed = 1f;
        public int volumePercent = 100;
        public boolean cropToFit = false; // aspect ratio crop
        public boolean softwareCodec = false; // software decoder+encoder
        public boolean hdrSdr = false;    // force HDR input to SDR

        public JobSpec copy() {
            JobSpec s = new JobSpec();
            s.input = input; s.videoBitrate = videoBitrate;
            s.audioBitrate = audioBitrate; s.h265 = h265;
            s.targetHeight = targetHeight; s.targetWidth = targetWidth;
            s.capShortSide = capShortSide;
            s.sourceWidth = sourceWidth; s.sourceHeight = sourceHeight;
            s.frameRate = frameRate;
            s.mute = mute; s.removeVideo = removeVideo;
            s.trimStartMs = trimStartMs; s.trimEndMs = trimEndMs;
            s.speed = speed; s.volumePercent = volumePercent;
            s.cropToFit = cropToFit;
            s.softwareCodec = softwareCodec; s.hdrSdr = hdrSdr;
            return s;
        }
    }

    public interface ProgressListener { void onProgress(int percent); }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Transformer transformer;
    private volatile boolean cancelled;

    public Engine(Context context) {
        this.context = context.getApplicationContext();
    }

    public void cancel() {
        cancelled = true;
        main.post(() -> {
            Transformer t = transformer;
            if (t != null) {
                try { t.cancel(); } catch (Exception ignored) {}
            }
        });
    }

    public boolean wasCancelled() { return cancelled; }

    /**
     * Blocking run, call from a background thread. Transformer itself is
     * started on the main thread as Media3 requires.
     * Throws Exception with a user-readable message on failure.
     */
    public File run(JobSpec spec, File output, ProgressListener listener)
            throws Exception {
        cancelled = false;
        if (output.exists() && !output.delete()) {
            throw new Exception("Could not prepare output file.");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> failure = new AtomicReference<>();
        AtomicReference<Boolean> done = new AtomicReference<>(false);

        main.post(() -> {
            try {
                startOnMain(spec, output, listener, latch, failure, done);
            } catch (Exception e) {
                failure.set(e);
                latch.countDown();
            }
        });

        // Generous ceiling so a stuck encoder cannot hang the queue forever.
        if (!latch.await(2, TimeUnit.HOURS)) {
            cancel();
            throw new Exception("Compression timed out.");
        }
        if (failure.get() != null) throw failure.get();
        if (cancelled) throw new Exception("Cancelled");
        return output;
    }

    private void startOnMain(JobSpec spec, File output,
                             ProgressListener listener,
                             CountDownLatch latch,
                             AtomicReference<Exception> failure,
                             AtomicReference<Boolean> done) {
        MediaItem.Builder mediaItem = new MediaItem.Builder().setUri(spec.input);
        if (spec.trimStartMs > 0 || spec.trimEndMs > 0) {
            MediaItem.ClippingConfiguration.Builder clip =
                new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(spec.trimStartMs);
            if (spec.trimEndMs > spec.trimStartMs) {
                clip.setEndPositionMs(spec.trimEndMs);
            }
            mediaItem.setClippingConfiguration(clip.build());
        }

        List<AudioProcessor> audioProcessors = new ArrayList<>();
        List<Effect> videoEffects = new ArrayList<>();
        if (spec.targetWidth > 0 && spec.targetHeight > 0
                && !spec.removeVideo) {
            // Exact even size, aspect preserved by Logic.encodeSize.
            videoEffects.add(Presentation.createForWidthAndHeight(
                spec.targetWidth, spec.targetHeight,
                spec.cropToFit
                    ? Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    : Presentation.LAYOUT_SCALE_TO_FIT));
        }
        if (spec.frameRate > 0 && !spec.removeVideo) {
            // EditedMediaItem.setFrameRate is ignored for video inputs,
            // so real frame dropping does the framerate reduction.
            videoEffects.add(
                FrameDropEffect.createDefaultFrameDropEffect(spec.frameRate));
        }
        if (spec.volumePercent != 100 && !spec.mute) {
            audioProcessors.add(new VolumeProcessor(spec.volumePercent / 100f));
        }
        if (spec.speed != 1f) {
            SonicAudioProcessor sonic = new SonicAudioProcessor();
            sonic.setSpeed(spec.speed);
            audioProcessors.add(sonic);
            if (!spec.removeVideo) videoEffects.add(new SpeedChangeEffect(spec.speed));
        }

        EditedMediaItem.Builder edited = new EditedMediaItem.Builder(mediaItem.build())
            .setRemoveAudio(spec.mute)
            .setRemoveVideo(spec.removeVideo);
        if (spec.frameRate > 0 && !spec.removeVideo) {
            edited.setFrameRate(spec.frameRate);
        }
        if (!audioProcessors.isEmpty() || !videoEffects.isEmpty()) {
            edited.setEffects(new Effects(audioProcessors, videoEffects));
        }

        int safeVideoBitrate = spec.removeVideo ? spec.videoBitrate
            : Logic.clampVideoBitrate(spec.videoBitrate,
                spec.targetWidth > 0 ? spec.targetWidth
                    : spec.sourceWidth,
                spec.targetHeight > 0 ? spec.targetHeight
                    : spec.sourceHeight,
                spec.frameRate);
        int safeAudioBitrate = Logic.clampAudioBitrate(spec.audioBitrate);
        DefaultEncoderFactory.Builder delegateBuilder =
            new DefaultEncoderFactory.Builder(context).setEnableFallback(true);
        if (safeVideoBitrate > 0 && !spec.removeVideo) {
            // Capped operating rate: Media3 otherwise requests an
            // unbounded rate some Qualcomm encoders reject outright.
            delegateBuilder.setRequestedVideoEncoderSettings(
                new VideoEncoderSettings.Builder()
                    .setBitrate(safeVideoBitrate)
                    .setEncoderPerformanceParameters(30,
                        androidx.media3.common.C
                            .MEDIA_CODEC_PRIORITY_NON_REALTIME)
                    .build());
        }
        if (spec.softwareCodec) {
            delegateBuilder.setVideoEncoderSelector(
                softwareEncoderSelector());
        }
        final DefaultEncoderFactory delegate = delegateBuilder.build();
        // Wrap so the chosen audio bitrate is genuinely applied.
        Codec.EncoderFactory encoderFactory = new Codec.EncoderFactory() {
            @Override
            public Codec createForAudioEncoding(Format format)
                    throws ExportException {
                return delegate.createForAudioEncoding(
                    format.buildUpon()
                        .setAverageBitrate(safeAudioBitrate).build());
            }
            @Override
            public Codec createForVideoEncoding(Format format)
                    throws ExportException {
                return delegate.createForVideoEncoding(format);
            }
        };

        ProgressHolder holder = new ProgressHolder();
        Runnable poller = new Runnable() {
            @Override public void run() {
                if (done.get()) return;
                Transformer t = transformer;
                if (t != null
                        && t.getProgress(holder)
                            == Transformer.PROGRESS_STATE_AVAILABLE
                        && listener != null) {
                    listener.onProgress(Math.max(0, Math.min(100, holder.progress)));
                }
                main.postDelayed(this, 400);
            }
        };

        Transformer t = new Transformer.Builder(context)
            .setVideoMimeType(spec.h265 ? MimeTypes.VIDEO_H265 : MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(new Transformer.Listener() {
                @Override
                public void onCompleted(Composition composition,
                                        ExportResult result) {
                    done.set(true);
                    latch.countDown();
                }
                @Override
                public void onError(Composition composition,
                                    ExportResult result,
                                    ExportException exception) {
                    done.set(true);
                    String chain = flattenChain(exception);
                    failure.set(new Exception(Logic.exportErrorMessage(
                        exception.getErrorCodeName(), chain)));
                    latch.countDown();
                }
            })
            .setAssetLoaderFactory(new DefaultAssetLoaderFactory(
                context,
                new DefaultDecoderFactory.Builder(context)
                    .setEnableDecoderFallback(true)
                    .setMediaCodecSelector(spec.softwareCodec
                        ? softwareDecoderSelector()
                        : MediaCodecSelector.DEFAULT)
                    .build(),
                Clock.DEFAULT))
            .setMaxDelayBetweenMuxerSamplesMs(
                androidx.media3.common.C.TIME_UNSET)
            .build();
        transformer = t;
        // Composition so HDR input can be forced to SDR on the
        // safest retries instead of failing frame processing.
        Composition composition = new Composition.Builder(
                new EditedMediaItemSequence(edited.build()))
            .setHdrMode(spec.hdrSdr
                ? Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
                : Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build();
        t.start(composition, output.getAbsolutePath());
        if (listener != null) listener.onProgress(0);
        main.postDelayed(poller, 400);
    }

    /** Software decoders first: they accept sizes hardware rejects. */
    private static MediaCodecSelector softwareDecoderSelector() {
        return (mimeType, requiresSecureDecoder,
                requiresTunnelingDecoder) -> {
            java.util.List<MediaCodecInfo> infos =
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType,
                    requiresSecureDecoder, requiresTunnelingDecoder);
            java.util.List<MediaCodecInfo> sorted =
                new ArrayList<>(infos);
            sorted.sort((x, y) -> Boolean.compare(
                y.softwareOnly, x.softwareOnly));
            return sorted;
        };
    }

    /** Software encoders first, hardware kept as fallback. */
    private static EncoderSelector softwareEncoderSelector() {
        return mimeType -> {
            java.util.List<android.media.MediaCodecInfo> infos =
                new ArrayList<>(
                    EncoderSelector.DEFAULT.selectEncoderInfos(mimeType));
            infos.sort((x, y) -> Boolean.compare(
                isSoftwareEncoder(y), isSoftwareEncoder(x)));
            return com.google.common.collect.ImmutableList.copyOf(infos);
        };
    }

    private static boolean isSoftwareEncoder(
            android.media.MediaCodecInfo info) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            return info.isSoftwareOnly();
        }
        String name = info.getName();
        return name.startsWith("c2.android") || name.startsWith("OMX.google");
    }

    /** Flattened cause chain so the real failing stage is visible. */
    static String flattenChain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        Throwable cur = t;
        int depth = 0;
        while (cur != null && depth++ < 8) {
            if (sb.length() > 0) sb.append(" <- ");
            sb.append(cur.getClass().getSimpleName());
            if (cur.getMessage() != null) {
                sb.append(": ").append(cur.getMessage());
            }
            cur = cur.getCause();
        }
        String out = sb.toString();
        return out.length() > 500 ? out.substring(0, 500) : out;
    }

    /** Real PCM gain so the volume setting genuinely changes audio. */
    static final class VolumeProcessor extends BaseAudioProcessor {
        private final float gain;
        private boolean pcm16;
        VolumeProcessor(float gain) { this.gain = gain; }
        @Override
        protected AudioFormat onConfigure(AudioFormat input) {
            // C.ENCODING_PCM_16BIT == 2
            pcm16 = input.encoding == 2;
            return input;
        }
        @Override public boolean isActive() { return pcm16 && gain != 1f; }
        @Override public void queueInput(java.nio.ByteBuffer input) {
            int remaining = input.remaining();
            java.nio.ByteBuffer out = replaceOutputBuffer(remaining);
            java.nio.ByteOrder order = input.order();
            input.order(java.nio.ByteOrder.LITTLE_ENDIAN);
            out.order(java.nio.ByteOrder.LITTLE_ENDIAN);
            while (input.remaining() >= 2) {
                int sample = input.getShort();
                int scaled = Math.round(sample * gain);
                if (scaled > Short.MAX_VALUE) scaled = Short.MAX_VALUE;
                if (scaled < Short.MIN_VALUE) scaled = Short.MIN_VALUE;
                out.putShort((short) scaled);
            }
            if (input.hasRemaining()) out.put(input.get());
            input.order(order);
            out.flip();
        }
    }

    /**
     * Genuine GIF creation: extract real frames from the video and
     * encode them with GifEncoder. Blocking, call off the main thread.
     */
    public File runGif(Uri input, long startMs, int durationSec, int fps,
                       int maxWidth, int srcW, int srcH, File output,
                       ProgressListener listener) throws Exception {
        cancelled = false;
        final long[] times = Logic.gifFrameTimes(startMs, durationSec, fps);
        final int[] size = Logic.gifSize(srcW, srcH, maxWidth);
        final int w = size[0], h = size[1];
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(output)) {
            GifEncoder.encode(out, w, h, times.length, Logic.gifDelayCs(fps),
                index -> {
                    if (cancelled) return null;
                    android.graphics.Bitmap frame =
                        Store.frameAt(context, input, times[index], w);
                    if (frame == null) {
                        // Hold the previous moment rather than failing the
                        // whole GIF for one unreadable frame.
                        frame = Store.frameAt(context, input,
                            Math.max(0, times[index] - 500), w);
                    }
                    if (frame == null) return null;
                    android.graphics.Bitmap exact = frame;
                    if (frame.getWidth() != w || frame.getHeight() != h) {
                        exact = android.graphics.Bitmap.createScaledBitmap(
                            frame, w, h, true);
                    }
                    int[] pixels = new int[w * h];
                    exact.getPixels(pixels, 0, w, 0, 0, w, h);
                    if (exact != frame) exact.recycle();
                    frame.recycle();
                    if (listener != null) {
                        listener.onProgress(
                            (index + 1) * 100 / times.length);
                    }
                    return pixels;
                });
        }
        if (cancelled) throw new Exception("Cancelled");
        if (output.length() <= 0) throw new Exception("GIF came out empty.");
        return output;
    }

}
