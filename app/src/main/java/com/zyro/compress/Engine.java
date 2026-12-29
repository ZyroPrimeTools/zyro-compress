package com.zyro.compress;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.audio.SonicAudioProcessor;
import androidx.media3.effect.Crop;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.GaussianBlurWithFrameOverlaid;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.SpeedChangeEffect;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.transformer.DefaultAssetLoaderFactory;
import androidx.media3.transformer.DefaultDecoderFactory;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.EncoderSelector;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.AudioEncoderSettings;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ExportException;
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
    private static final String TAG = "ZyroEngine";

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
        public int aspect = 0;            // aspect code, 0 original
        public int fitMode = Logic.FIT_CROP; // crop, blur or matte
        public float panX = 0f;           // crop pan -1..1
        public float panY = 0f;
        public boolean losslessTrim = false; // stream copy if possible
        public boolean remux = false; // same-codec stream copy convert
        public boolean audioCopy = false; // AAC extract stream copy
        public boolean softwareDecoder = false; // software decoder only
        public boolean hdrSdr = false;    // force HDR input to SDR
        public String platformName;       // for the Send Ready report
        public boolean neverBigger = false; // Quick guard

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
            s.aspect = aspect; s.fitMode = fitMode;
            s.panX = panX; s.panY = panY;
            s.losslessTrim = losslessTrim;
            s.remux = remux; s.audioCopy = audioCopy;
            s.softwareDecoder = softwareDecoder; s.hdrSdr = hdrSdr;
            s.platformName = platformName; s.neverBigger = neverBigger;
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
            if (spec.aspect != 0 && spec.cropToFit
                    && spec.sourceWidth > 0 && spec.sourceHeight > 0) {
                // Aspect fit, exactly as previewed on the player.
                if (spec.fitMode == Logic.FIT_BLUR) {
                    // Whole frame sharp over a blurred fill of
                    // itself, then centre-cropped to the target.
                    float scale = Logic.blurOverlayScale(
                        spec.sourceWidth, spec.sourceHeight, spec.aspect);
                    if (scale < 0.999f) {
                        videoEffects.add(
                            new GaussianBlurWithFrameOverlaid(
                                4f, scale, scale));
                    }
                    videoEffects.add(Presentation
                        .createForWidthAndHeight(spec.targetWidth,
                            spec.targetHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
                } else if (spec.fitMode == Logic.FIT_MATTE) {
                    // Whole frame inside matte bars, nothing cut.
                    videoEffects.add(Presentation
                        .createForWidthAndHeight(spec.targetWidth,
                            spec.targetHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT));
                } else {
                    // Crop at the panned rectangle the user dragged,
                    // then exact size. Crop uses normalised device
                    // coordinates, -1..1, y up.
                    int[] rect = Logic.cropRect(spec.sourceWidth,
                        spec.sourceHeight, spec.aspect,
                        spec.panX, spec.panY);
                    if (rect[2] < spec.sourceWidth
                            || rect[3] < spec.sourceHeight) {
                        float left = -1f + 2f * rect[0]
                            / spec.sourceWidth;
                        float right = -1f + 2f * (rect[0] + rect[2])
                            / spec.sourceWidth;
                        float top = 1f - 2f * rect[1]
                            / spec.sourceHeight;
                        float bottom = 1f - 2f * (rect[1] + rect[3])
                            / spec.sourceHeight;
                        videoEffects.add(
                            new Crop(left, right, bottom, top));
                    }
                    videoEffects.add(Presentation
                        .createForWidthAndHeight(spec.targetWidth,
                            spec.targetHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT));
                }
            } else {
                // Exact even size, aspect preserved by encodeSize.
                videoEffects.add(Presentation.createForWidthAndHeight(
                    spec.targetWidth, spec.targetHeight,
                    spec.cropToFit
                        ? Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                        : Presentation.LAYOUT_SCALE_TO_FIT));
            }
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
            : encoderSafeBitrate(spec.h265,
                Logic.clampVideoBitrate(spec.videoBitrate,
                spec.targetWidth > 0 ? spec.targetWidth
                    : spec.sourceWidth,
                spec.targetHeight > 0 ? spec.targetHeight
                    : spec.sourceHeight,
                spec.frameRate));
        int safeAudioBitrate = Logic.clampAudioBitrate(spec.audioBitrate,
            maxAacBitrate());
        DefaultEncoderFactory.Builder delegateBuilder =
            new DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
                // Use Google's chipset-specific CodecDB Lite guidance
                // for encoder choice/B-frame settings when available.
                // Missing device data falls back to Media3 defaults.
                .setEnableCodecDbLite(true)
                .setRequestedAudioEncoderSettings(
                    new AudioEncoderSettings.Builder()
                        .setBitrate(safeAudioBitrate).build());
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
        // A software-decoder retry must not also force a software
        // encoder. Keep Media3's hardware-first encoder selection and
        // its enabled format/codec fallback chain independent.
        DefaultEncoderFactory encoderFactory = delegateBuilder.build();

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
                    // Never hide the real cause: full code, codec info
                    // and cause chain go to logcat so CI/device logs
                    // show exactly which codec failed and why.
                    Log.e(TAG, "Export failed code="
                        + exception.getErrorCodeName()
                        + " codecInfo=" + exception.codecInfo
                        + " softwareDecoder=" + spec.softwareDecoder
                        + " chain=" + chain, exception);
                    failure.set(new Exception(Logic.exportErrorMessage(
                        exception.getErrorCodeName(), chain), exception));
                    latch.countDown();
                }
            })
            .setAssetLoaderFactory(new DefaultAssetLoaderFactory(
                context,
                new DefaultDecoderFactory.Builder(context)
                    .setEnableDecoderFallback(true)
                    .setListener((codecName, initExceptions) ->
                        Log.i(TAG, "Decoder initialized: " + codecName
                            + " softwareDecoder=" + spec.softwareDecoder
                            + " initExceptions=" + initExceptions))
                    .setMediaCodecSelector(spec.softwareDecoder
                        ? softwareDecoderSelector()
                        : MediaCodecSelector.DEFAULT)
                    .build(),
                Clock.DEFAULT, null))
            .setMaxDelayBetweenMuxerSamplesMs(
                androidx.media3.common.C.TIME_UNSET)
            .build();
        transformer = t;
        // Composition so HDR input can be forced to SDR on the
        // safest retries instead of failing frame processing.
        Composition composition = new Composition.Builder(
                new EditedMediaItemSequence.Builder(edited.build()).build())
            .setHdrMode(spec.hdrSdr
                ? Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
                : Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build();
        t.start(composition, output.getAbsolutePath());
        if (listener != null) listener.onProgress(0);
        main.postDelayed(poller, 400);
    }

    /**
     * Strict software-only decoder selector. A retry marked as a
     * software-codec retry must never silently fall back to hardware:
     * doing so made the UI claim a software retry even when Media3
     * could still select the same rejected hardware decoder.
     */
    private static MediaCodecSelector softwareDecoderSelector() {
        return (mimeType, requiresSecureDecoder,
                requiresTunnelingDecoder) -> {
            java.util.List<MediaCodecInfo> available =
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType,
                    requiresSecureDecoder, requiresTunnelingDecoder);
            boolean video = mimeType != null
                && mimeType.startsWith("video/");
            if (!video) {
                // Software retry is about the video decoder. Keep
                // the default audio decoder so an audio software
                // decoder quirk cannot kill the whole job.
                return available;
            }
            // Strict software retry. Do not trust the
            // softwareOnly flag alone: on the Android 11
            // emulator it is false for the platform software
            // decoder, so filtering on it returned an empty
            // list and Media3 failed with "No decoders for
            // format" even though the default selector decodes
            // the same file fine. A decoder counts as software
            // when the flag says so, or when it is a platform
            // software component by name (c2.android.* /
            // OMX.google.*). Hardware-accelerated decoders are
            // never returned: the strict rule stays strict.
            java.util.List<MediaCodecInfo> software =
                new ArrayList<>();
            for (MediaCodecInfo info : available) {
                Log.i("ZyroEngine", "decoder candidate mime="
                    + mimeType + " name=" + info.name
                    + " softwareOnly=" + info.softwareOnly
                    + " hardwareAccelerated="
                    + info.hardwareAccelerated
                    + " vendor=" + info.vendor);
                if (info.hardwareAccelerated) continue;
                boolean platformSoftware = info.name != null
                    && (info.name.startsWith("c2.android.")
                        || info.name.startsWith("OMX.google."));
                if (info.softwareOnly || platformSoftware) {
                    software.add(info);
                }
            }
            if (software.isEmpty() && !available.isEmpty()
                    && !available.get(0).hardwareAccelerated) {
                // No decoder claims to be software, but the
                // default decoder is not hardware accelerated
                // either (emulator): it is the software path,
                // so strict retry may use exactly that one.
                Log.i("ZyroEngine", "strict software retry using"
                    + " non-hardware default decoder "
                    + available.get(0).name);
                software.add(available.get(0));
            }
            return software;
        };
    }

    /** Clamp bitrate into this phone encoder's real supported
     *  range for the mime type, queried from MediaCodecList.
     *  Encoders reject configure() outside their range. */
    public static int encoderSafeBitrate(boolean h265, int bitrate) {
        if (bitrate <= 0) return bitrate;
        String mime = h265 ? MimeTypes.VIDEO_H265
            : MimeTypes.VIDEO_H264;
        int lo = 0, hi = Integer.MAX_VALUE;
        try {
            android.media.MediaCodecList list = new android.media
                .MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!mime.equals(type)) continue;
                    android.media.MediaCodecInfo.CodecCapabilities caps =
                        info.getCapabilitiesForType(type);
                    if (caps != null
                            && caps.getVideoCapabilities() != null) {
                        android.util.Range<Integer> r = caps
                            .getVideoCapabilities().getBitrateRange();
                        if (r != null) {
                            lo = Math.max(lo, r.getLower());
                            hi = Math.min(hi, r.getUpper());
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        if (hi < lo) return bitrate;
        return Math.max(lo, Math.min(hi, bitrate));
    }

    private static int cachedMaxAac = -1;
    private static Boolean cachedH265;

    /**
     * Highest AAC bitrate this phone encoder truly supports, so
     * a 320k chip is only shown when 320k will really be encoded.
     */
    public static int maxAacBitrate() {
        if (cachedMaxAac > 0) return cachedMaxAac;
        int best = 192_000;
        try {
            android.media.MediaCodecList list = new android.media
                .MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!MimeTypes.AUDIO_AAC.equals(type)) continue;
                    android.media.MediaCodecInfo.CodecCapabilities caps =
                        info.getCapabilitiesForType(type);
                    if (caps != null && caps.getAudioCapabilities() != null) {
                        android.util.Range<Integer> range = caps
                            .getAudioCapabilities().getBitrateRange();
                        if (range != null) {
                            best = Math.max(best, range.getUpper());
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        cachedMaxAac = Math.min(Logic.MAX_AUDIO_BITRATE, best);
        return cachedMaxAac;
    }

    /** True when this phone has a real H.265 encoder. */
    public static boolean hasH265Encoder() {
        if (cachedH265 != null) return cachedH265;
        boolean found = false;
        try {
            android.media.MediaCodecList list = new android.media
                .MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (MimeTypes.VIDEO_H265.equals(type)) found = true;
                }
            }
        } catch (Exception ignored) {}
        cachedH265 = found;
        return found;
    }

    /** Real encoder capability summary for Smart Best. Queries
     *  supported size, frame rate, bitrate range and, on API 29+,
     *  performance points. Empty fields stay honest. */
    public static String encoderCapabilitySummary(boolean h265,
                                                  int width, int height,
                                                  int fps) {
        String mime = h265 ? MimeTypes.VIDEO_H265
            : MimeTypes.VIDEO_H264;
        int maxW = 0, maxH = 0, maxFps = 0, minK = 0, maxK = 0;
        boolean perf = false;
        try {
            android.media.MediaCodecList list = new android.media
                .MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!mime.equals(type)) continue;
                    android.media.MediaCodecInfo.CodecCapabilities caps =
                        info.getCapabilitiesForType(type);
                    if (caps == null || caps.getVideoCapabilities() == null) {
                        continue;
                    }
                    android.media.MediaCodecInfo.VideoCapabilities vc =
                        caps.getVideoCapabilities();
                    if (vc.getSupportedWidths() != null) {
                        maxW = Math.max(maxW, vc.getSupportedWidths().getUpper());
                    }
                    if (vc.getSupportedHeights() != null) {
                        maxH = Math.max(maxH, vc.getSupportedHeights().getUpper());
                    }
                    if (vc.getSupportedFrameRates() != null) {
                        maxFps = Math.max(maxFps,
                            vc.getSupportedFrameRates().getUpper());
                    }
                    if (vc.getBitrateRange() != null) {
                        int lo = vc.getBitrateRange().getLower() / 1000;
                        int hi = vc.getBitrateRange().getUpper() / 1000;
                        minK = minK == 0 ? lo : Math.min(minK, lo);
                        maxK = Math.max(maxK, hi);
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 29
                            && vc.getSupportedPerformancePoints() != null
                            && !vc.getSupportedPerformancePoints().isEmpty()) {
                        perf = true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return Logic.capabilityNote(h265, maxW, maxH, maxFps,
            minK, maxK, perf);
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
     * Lossless trim by stream copy: MediaExtractor samples written
     * straight to MediaMuxer, no decode, no re-encode. Only for
     * MP4-family video with AAC audio; anything else throws so the
     * caller re-encodes and says so. The start snaps back to the
     * nearest keyframe, which is the honest price of lossless.
     * Blocking, call off the main thread.
     */
    public File runLosslessTrim(Uri input, long startMs, long endMs,
                                File output,
                                ProgressListener listener)
            throws Exception {
        return runStreamCopy(input, startMs, endMs, output, listener,
            true);
    }

    /**
     * Stream copy remux or audio extract: samples copied without
     * decode or re-encode. includeVideo false copies AAC audio
     * only into an M4A container. Anything the MP4 muxer cannot
     * hold throws, so the caller re-encodes and says so.
     */
    public File runStreamCopy(Uri input, long startMs, long endMs,
                              File output,
                              ProgressListener listener,
                              boolean includeVideo)
            throws Exception {
        cancelled = false;
        if (output.exists() && !output.delete()) {
            throw new Exception("Could not prepare output file.");
        }
        android.media.MediaExtractor extractor =
            new android.media.MediaExtractor();
        android.media.MediaMuxer muxer = null;
        try {
            extractor.setDataSource(context, input, null);
            int videoTrack = -1, audioTrack = -1;
            String videoMime = null, audioMime = null;
            int rotation = 0;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                android.media.MediaFormat format =
                    extractor.getTrackFormat(i);
                String mime = format.getString(
                    android.media.MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i;
                    videoMime = mime;
                    if (format.containsKey(
                            android.media.MediaFormat.KEY_ROTATION)) {
                        rotation = format.getInteger(
                            android.media.MediaFormat.KEY_ROTATION);
                    }
                } else if (mime.startsWith("audio/") && audioTrack < 0) {
                    audioTrack = i;
                    audioMime = mime;
                }
            }
            if (includeVideo) {
                if (videoTrack < 0
                        || !Logic.losslessTrimMimeOk(videoMime,
                            audioMime)) {
                    throw new Exception(
                        "Lossless copy is not possible for this file.");
                }
            } else if (audioTrack < 0
                    || !Logic.audioCopyPossible(audioMime)) {
                throw new Exception(
                    "Audio copy is not possible for this file.");
            }
            if (includeVideo) extractor.selectTrack(videoTrack);
            if (audioTrack >= 0) extractor.selectTrack(audioTrack);
            muxer = new android.media.MediaMuxer(
                output.getAbsolutePath(),
                android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outVideo = includeVideo ? muxer.addTrack(
                extractor.getTrackFormat(videoTrack)) : -1;
            int outAudio = audioTrack >= 0
                ? muxer.addTrack(extractor.getTrackFormat(audioTrack))
                : -1;
            if (rotation != 0) muxer.setOrientationHint(rotation);
            // Snap start back to the keyframe at or before it.
            extractor.seekTo(startMs * 1000,
                android.media.MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            muxer.start();
            int bufferSize = 1024 * 1024;
            for (int track : new int[]{videoTrack, audioTrack}) {
                if (track < 0) continue;
                android.media.MediaFormat format =
                    extractor.getTrackFormat(track);
                if (format.containsKey(
                        android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    bufferSize = Math.max(bufferSize, Math.min(
                        8 * 1024 * 1024, format.getInteger(
                            android.media.MediaFormat
                                .KEY_MAX_INPUT_SIZE)));
                }
            }
            java.nio.ByteBuffer buffer =
                java.nio.ByteBuffer.allocate(bufferSize);
            android.media.MediaCodec.BufferInfo info =
                new android.media.MediaCodec.BufferInfo();
            long offsetUs = -1;
            long endUs = endMs > startMs ? endMs * 1000 : Long.MAX_VALUE;
            long spanUs = Math.max(1, endUs - startMs * 1000);
            boolean wroteVideo = false;
            boolean wroteAudio = false;
            while (!cancelled) {
                int track = extractor.getSampleTrackIndex();
                if (track < 0) break;
                long ptsUs = extractor.getSampleTime();
                if (ptsUs > endUs) break;
                info.offset = 0;
                info.size = extractor.readSampleData(buffer, 0);
                if (info.size < 0) break;
                if (offsetUs < 0) offsetUs = ptsUs;
                info.presentationTimeUs = Math.max(0, ptsUs - offsetUs);
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(
                    track == videoTrack ? outVideo : outAudio,
                    buffer, info);
                if (track == videoTrack) wroteVideo = true;
                if (track == audioTrack) wroteAudio = true;
                if (listener != null && endUs != Long.MAX_VALUE) {
                    int pct = (int) Math.max(0, Math.min(100,
                        (ptsUs - startMs * 1000) * 100 / spanUs));
                    listener.onProgress(pct);
                }
                extractor.advance();
            }
            if (cancelled) throw new Exception("Cancelled");
            if ((includeVideo ? !wroteVideo : !wroteAudio)
                    || output.length() <= 0) {
                throw new Exception(
                    "Stream copy produced no output.");
            }
            if (listener != null) listener.onProgress(100);
            return output;
        } finally {
            try { if (muxer != null) muxer.stop(); }
            catch (Exception ignored) {}
            try { if (muxer != null) muxer.release(); }
            catch (Exception ignored) {}
            extractor.release();
        }
    }

    /**
     * Genuine GIF creation: extract real frames from the video and
     * encode them with GifEncoder. Blocking, call off the main thread.
     */
    public File runGif(Uri input, long startMs, int durationSec, int fps,
                       int maxWidth, int srcW, int srcH, File output,
                       ProgressListener listener) throws Exception {
        return runGif(input, startMs,
            startMs + durationSec * 1000L, fps, maxWidth, srcW, srcH,
            256, false, output, listener);
    }

    /** GIF with exact end trim, colour count and dithering. */
    public File runGif(Uri input, long startMs, long endMs, int fps,
                       int maxWidth, int srcW, int srcH, int colors,
                       boolean dither, File output,
                       ProgressListener listener) throws Exception {
        cancelled = false;
        final long[] times = Logic.gifFrameTimesRange(startMs, endMs,
            fps);
        final int[] size = Logic.gifSize(srcW, srcH, maxWidth);
        final int w = size[0], h = size[1];
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(output)) {
            GifEncoder.encode(out, w, h, times.length,
                Logic.gifDelayCs(fps),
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
                }, colors, dither);
        }
        if (cancelled) throw new Exception("Cancelled");
        if (output.length() <= 0) throw new Exception("GIF came out empty.");
        return output;
    }

}
