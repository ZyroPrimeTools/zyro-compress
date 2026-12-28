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
import androidx.media3.common.audio.SonicAudioProcessor;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.SpeedChangeEffect;
import androidx.media3.transformer.Codec;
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
        public int targetHeight = 0;      // 0 = keep original
        public int frameRate = 0;         // 0 = keep original
        public boolean mute = false;
        public boolean removeVideo = false;
        public long trimStartMs = 0;
        public long trimEndMs = 0;
        public float speed = 1f;

        public JobSpec copy() {
            JobSpec s = new JobSpec();
            s.input = input; s.videoBitrate = videoBitrate;
            s.audioBitrate = audioBitrate; s.h265 = h265;
            s.targetHeight = targetHeight; s.frameRate = frameRate;
            s.mute = mute; s.removeVideo = removeVideo;
            s.trimStartMs = trimStartMs; s.trimEndMs = trimEndMs;
            s.speed = speed;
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
        if (spec.targetHeight > 0 && !spec.removeVideo) {
            videoEffects.add(Presentation.createForHeight(spec.targetHeight));
        }
        if (spec.frameRate > 0 && !spec.removeVideo) {
            // EditedMediaItem.setFrameRate is ignored for video inputs,
            // so real frame dropping does the framerate reduction.
            videoEffects.add(
                FrameDropEffect.createDefaultFrameDropEffect(spec.frameRate));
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

        DefaultEncoderFactory.Builder delegateBuilder =
            new DefaultEncoderFactory.Builder(context).setEnableFallback(true);
        if (spec.videoBitrate > 0) {
            delegateBuilder.setRequestedVideoEncoderSettings(
                new VideoEncoderSettings.Builder()
                    .setBitrate(spec.videoBitrate).build());
        }
        final DefaultEncoderFactory delegate = delegateBuilder.build();
        // Wrap so the chosen audio bitrate is genuinely applied.
        Codec.EncoderFactory encoderFactory = new Codec.EncoderFactory() {
            @Override
            public Codec createForAudioEncoding(Format format)
                    throws ExportException {
                return delegate.createForAudioEncoding(
                    format.buildUpon().setAverageBitrate(spec.audioBitrate).build());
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
                    failure.set(new Exception(friendlyError(exception)));
                    latch.countDown();
                }
            })
            .build();
        transformer = t;
        t.start(edited.build(), output.getAbsolutePath());
        if (listener != null) listener.onProgress(0);
        main.postDelayed(poller, 400);
    }

    private String friendlyError(Exception e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String low = msg.toLowerCase();
        if (low.contains("cancel")) return "Cancelled";
        if (low.contains("codec") || low.contains("encoder")) {
            return "This phone could not encode that setting. "
                + "Try H.264 or a lower resolution.";
        }
        if (low.contains("format") || low.contains("unsupported")) {
            return "This video format is not supported by the phone encoder.";
        }
        return "Compression failed. " + msg.substring(0, Math.min(140, msg.length()));
    }
}
