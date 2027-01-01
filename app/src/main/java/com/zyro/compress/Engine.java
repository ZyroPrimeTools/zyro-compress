package com.zyro.compress;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.SpeedParameters;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.SpeedProvider;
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
        public boolean h265 = false; // fast default; caller sets H.265 when chosen/extreme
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
        public float cropScale = 1f; // 0.35..1 frame size
        public boolean losslessTrim = false; // stream copy if possible
        public boolean remux = false; // same-codec stream copy convert
        public boolean audioCopy = false; // AAC extract stream copy
        public boolean softwareDecoder = false; // software decoder only
        public boolean hdrSdr = false;    // force HDR input to SDR
        public String platformName;       // for the Send Ready report
        public boolean neverBigger = false; // Quick guard
        public boolean audioPassthrough = false; // AAC copy, no re-encode
        public int sourceFps = 0;
        // Step 01 Compress Video choices.
        public boolean av1 = false;      // hardware AV1 only, gated in UI
        public boolean hdrKeep = false;  // keep HDR, else tone-map SDR
        public boolean exactLimit = false; // never save over limit
        public boolean trimOptimization = false; // Step 06 exact cut edge-only try
        public boolean vbr = false;      // quality mode VBR, target CBR
        // Step 07 Video Merger: ordered clips + canvas/fit.
        // Non-null mergeInputs routes the queue job to
        // VideoMergeEngine instead of the single-file path.
        public List<Uri> mergeInputs = null;
        public int mergeCanvas = Logic.MERGE_CANVAS_AUTO;
        public int mergeFit = Logic.MERGE_FIT_BLUR;
        public String mergeResultNote = null;
        // Step 08 Video Speed: real segments {startMs,endMs,
        // speedMilli} on Media3 SpeedParameters, pitch kept.
        // Non-null routes video speed to the current API
        // instead of legacy Sonic+SpeedChangeEffect.
        public long[][] speedSegments = null;
        public long expectedOutputBytes = 0; // free-space gate
        // Step 10 Resize: Fit/Crop/Pad + exact stated pixels.
        // Fallback may change codec/decoder, never dimensions.
        public int resizeMode = Logic.RESIZE_FIT;
        public boolean exactDimensions = false;
        public String resultNote = null; // tool's honest note
        // Step 11 Video Converter: format code >= 0 routes
        // the queue job to AudioExtractEngine. Track is the
        // audio ordinal; title/artist become real tags.
        public int extractFormat = -1;
        public int extractTrack = 0;
        public String extractTitle = null;
        public String extractArtist = null;
        // Step 12 Audio Cutter: cutMode > 0 routes the
        // queue job to AudioCutEngine (1 Fast copy,
        // 2 Exact PCM). edgeFadeMs 0 = off, encode only.
        public int cutMode = 0;
        public int edgeFadeMs = 0;
        // Step 13 Audio Merger: audioMerge routes
        // mergeInputs to AudioMergeEngine (not the video
        // merger). Join/gap/crossfade, loudness, rate and
        // channels persist with the queue job.
        public boolean audioMerge = false;
        public int audioJoinMode = Logic.AUDIO_JOIN_GAP;
        public int audioJoinMs = 0;
        public boolean audioLoudness = false;
        public int audioRate = 0;
        public int audioChannels = 0;
        // Step 14 To M4A: convertFormat >= 0 routes the
        // queue job to AudioConvertEngine (batch is many
        // jobs). Null title/artist keeps the source tags.
        public int convertFormat = -1;
        public String convertTitle = null;
        public String convertArtist = null;
        // Step 15 Audio Speed: audioSpeed routes the queue
        // job to AudioSpeedEngine (streaming Sonic speed +
        // pitch semitones, tags/cover carried, measured
        // duration verify). Pitch 0 = natural.
        public boolean audioSpeed = false;
        public int pitchSemitones = 0;
        // Step 16 Compress Audio: audioCompress routes the
        // queue job to AudioCompressEngine (presets Voice
        // mono / Music / Smallest, target-MB exact gate,
        // HE-AAC only where the encoder truly supports it).
        // aacProfile/monoDownmix also drive the A/B sample
        // encode so the sample mirrors the plan exactly.
        public boolean audioCompress = false;
        public int compressPreset = 1;
        public long compressTargetBytes = 0;
        public int aacProfile = 0; // 0 default, 2 LC, 5 HE
        public boolean monoDownmix = false;
        // Step 17 Volume: audioVolume routes the queue
        // job to LoudnessEngine (BS.1770 measure, gain
        // 10-200% or Normalize to target LUFS, lookahead
        // limiter). Engine re-measures on run.
        public boolean audioVolume = false;
        public int volumeMode = 0; // 0 gain, 1 normalize
        public int volumeTargetLufsMilli = -14000;
        public boolean volumeLimiter = true;
        // Step 18 Fade: audioFade routes the queue job
        // to FadeEngine (linear/exponential/smooth
        // curves, streaming holdback). trimStartMs is
        // the Fade-this-part seed.
        public boolean audioFade = false;
        public int fadeInMs = 3000;
        public int fadeOutMs = 3000;
        public int fadeCurve = Logic.FADE_CURVE_SMOOTH;
        // Step 19 Cover: coverTag routes the queue job
        // to CoverTagEngine (M4A covr / MP3 APIC / Opus
        // picture comment, no re-encode direct; other
        // formats convert first in the same job). The
        // staged square JPEG lives in app-private files;
        // only its path rides the spec.
        public boolean coverTag = false;
        public int coverFormat = 0;
        public int coverConvertFormat = -1;
        public String coverImagePath = null;
        public boolean coverRemove = false;
        public String coverTitle = null;
        public String coverArtist = null;
        public String coverAlbum = null;
        public String coverYear = null;
        public String coverGenre = null;
        public String coverTrack = null;
        // Step 20 Ringtone: audioRingtone routes the
        // queue job to RingtoneEngine (trim + optional
        // fade). ringtoneType 0 = save only, else
        // RingtoneManager type 1/2/4 set after the
        // verified save, read-back claimed only.
        public boolean audioRingtone = false;
        public int ringtoneType = 0;
        public String ringtoneName = null;
        public boolean ringtoneFade = true;

        /** Output video mime from the codec choice. */
        public String videoMime() {
            return av1 ? MimeTypes.VIDEO_AV1
                : h265 ? MimeTypes.VIDEO_H265 : MimeTypes.VIDEO_H264;
        }

        /** 0 H.264, 1 H.265, 2 AV1 (planner/time maths). */
        public int codecCode() {
            return av1 ? 2 : h265 ? 1 : 0;
        }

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
            s.panX = panX; s.panY = panY; s.cropScale = cropScale;
            s.losslessTrim = losslessTrim;
            s.remux = remux; s.audioCopy = audioCopy;
            s.softwareDecoder = softwareDecoder; s.hdrSdr = hdrSdr;
            s.platformName = platformName; s.neverBigger = neverBigger;
            s.audioPassthrough = audioPassthrough; s.sourceFps = sourceFps;
            s.av1 = av1; s.hdrKeep = hdrKeep;
            s.exactLimit = exactLimit; s.vbr = vbr;
            s.trimOptimization = trimOptimization;
            s.mergeInputs = mergeInputs == null ? null
                : new ArrayList<>(mergeInputs);
            s.mergeCanvas = mergeCanvas; s.mergeFit = mergeFit;
            s.mergeResultNote = mergeResultNote;
            if (speedSegments != null) {
                s.speedSegments = new long[speedSegments.length][];
                for (int i = 0; i < speedSegments.length; i++) {
                    s.speedSegments[i] = speedSegments[i] == null
                        ? null : speedSegments[i].clone();
                }
            }
            s.expectedOutputBytes = expectedOutputBytes;
            s.resizeMode = resizeMode;
            s.exactDimensions = exactDimensions;
            s.resultNote = resultNote;
            s.extractFormat = extractFormat;
            s.extractTrack = extractTrack;
            s.extractTitle = extractTitle;
            s.extractArtist = extractArtist;
            s.cutMode = cutMode;
            s.edgeFadeMs = edgeFadeMs;
            s.audioMerge = audioMerge;
            s.audioJoinMode = audioJoinMode;
            s.audioJoinMs = audioJoinMs;
            s.audioLoudness = audioLoudness;
            s.audioRate = audioRate;
            s.audioChannels = audioChannels;
            s.convertFormat = convertFormat;
            s.convertTitle = convertTitle;
            s.convertArtist = convertArtist;
            s.audioSpeed = audioSpeed;
            s.pitchSemitones = pitchSemitones;
            s.audioCompress = audioCompress;
            s.compressPreset = compressPreset;
            s.compressTargetBytes = compressTargetBytes;
            s.aacProfile = aacProfile;
            s.monoDownmix = monoDownmix;
            s.audioVolume = audioVolume;
            s.volumeMode = volumeMode;
            s.volumeTargetLufsMilli = volumeTargetLufsMilli;
            s.volumeLimiter = volumeLimiter;
            s.audioFade = audioFade;
            s.fadeInMs = fadeInMs;
            s.fadeOutMs = fadeOutMs;
            s.fadeCurve = fadeCurve;
            s.coverTag = coverTag;
            s.coverFormat = coverFormat;
            s.coverConvertFormat = coverConvertFormat;
            s.coverImagePath = coverImagePath;
            s.coverRemove = coverRemove;
            s.coverTitle = coverTitle;
            s.coverArtist = coverArtist;
            s.coverAlbum = coverAlbum;
            s.coverYear = coverYear;
            s.coverGenre = coverGenre;
            s.coverTrack = coverTrack;
            s.audioRingtone = audioRingtone;
            s.ringtoneType = ringtoneType;
            s.ringtoneName = ringtoneName;
            s.ringtoneFade = ringtoneFade;
            return s;
        }
    }

    public interface ProgressListener { void onProgress(int percent); }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Transformer transformer;
    private volatile boolean cancelled;
    private volatile Runnable poller;
    // Quarantine: a force-stopped Transformer whose callback has
    // not fired yet. No new export starts until it answers or a
    // bounded wait expires, so two Transformers never run codecs
    // at the same time (forensic D-04).
    private volatile boolean orphanActive;
    private volatile boolean orphanCallbackSeen;

    public Engine(Context context) {
        this.context = context.getApplicationContext();
    }

    public void cancel() {
        cancelled = true;
        // Real stop, owner video 2027-01-02: one cancel post
        // could be missed while the codec was busy and the
        // encode kept running behind the setup screen. Keep
        // asking the same Transformer every 400ms until its
        // callback clears the reference (bounded 12s). The
        // run() watchdog only gives up after 10s, so the UI
        // stays on Cancelling until the process truly ends
        // or the quarantine bound is hit.
        final long stopAt = System.currentTimeMillis() + 12_000;
        Runnable[] again = new Runnable[1];
        again[0] = () -> {
            Transformer t = transformer;
            if (t != null) {
                try { t.cancel(); } catch (Exception ignored) {}
            }
            if (cancelled && transformer != null
                    && System.currentTimeMillis() < stopAt) {
                main.postDelayed(again[0], 400);
            }
        };
        main.post(again[0]);
    }

    public boolean isCancelled() { return cancelled; }


    /** Called once when a fresh job starts. Attempts inside the
     *  job never reset the flag, so a Cancel pressed between
     *  attempts (or before the encoder starts) is never lost. */
    public void beginJob() {
        cancelled = false;
        // Never discard the only reference to a live orphan.
        if (!orphanActive) transformer = null;
    }

    /** Force-stop the current export and quarantine it until its
     *  callback fires. Safe to call from the background thread. */
    private void forceStop(java.util.concurrent.atomic
            .AtomicReference<Boolean> done) {
        if (done != null) done.set(true);
        Runnable p = poller;
        poller = null;
        if (p != null) main.removeCallbacks(p);
        final Transformer t = transformer;
        if (t == null) return;
        orphanActive = true;
        orphanCallbackSeen = false;
        main.post(() -> {
            try { t.cancel(); } catch (Exception ignored) {}
        });
    }

    private void orphanAnswered() {
        orphanCallbackSeen = true;
        orphanActive = false;
        if (transformer != null && cancelled) transformer = null;
    }

    /**
     * Blocking run, call from a background thread. Transformer itself is
     * started on the main thread as Media3 requires.
     * Throws Exception with a user-readable message on failure.
     */
    public File run(JobSpec spec, File output, ProgressListener listener)
            throws Exception {
        if (cancelled) throw new Exception("Cancelled");
        long orphanDeadline = System.currentTimeMillis() + 10_000;
        while (!Logic.engineReuseAllowed(orphanActive,
                orphanCallbackSeen)) {
            if (cancelled) throw new Exception("Cancelled");
            if (System.currentTimeMillis() > orphanDeadline) {
                throw new Exception(
                    "Previous job is still stopping. "
                        + "Try again in a moment.");
            }
            Thread.sleep(100);
        }
        orphanActive = false;
        orphanCallbackSeen = false;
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

        // Generous ceiling so a stuck encoder cannot hang the queue
        // forever. Cancel watchdog: Transformer.cancel() normally
        // reports through onError, but if a codec never answers,
        // the job must still stop instead of hanging at 1%.
        long deadline = System.currentTimeMillis()
            + 2L * 3600 * 1000;
        long cancelSeenAt = 0;
        try {
            while (!latch.await(250, TimeUnit.MILLISECONDS)) {
                long now = System.currentTimeMillis();
                if (cancelled && cancelSeenAt == 0) {
                    cancelSeenAt = now;
                }
                int decision = Logic.engineWaitDecision(cancelled,
                    cancelSeenAt, now, deadline);
                if (decision == Logic.ENGINE_THROW_CANCELLED) {
                    throw new Exception("Cancelled");
                }
                if (decision == Logic.ENGINE_THROW_TIMEOUT) {
                    throw new Exception("Compression timed out.");
                }
            }
        } catch (Exception e) {
            // Cancel watchdog / timeout / interrupt: stop the
            // Transformer and its poller, quarantine the orphan.
            forceStop(done);
            throw e;
        }
        Runnable finishedPoller = poller;
        poller = null;
        if (finishedPoller != null) {
            main.removeCallbacks(finishedPoller);
        }
        transformer = null;
        if (failure.get() != null) throw failure.get();
        if (cancelled) throw new Exception("Cancelled");
        return output;
    }

    private void startOnMain(JobSpec spec, File output,
                             ProgressListener listener,
                             CountDownLatch latch,
                             AtomicReference<Exception> failure,
                             AtomicReference<Boolean> done) {
        if (cancelled) {
            done.set(true);
            failure.set(new Exception("Cancelled"));
            latch.countDown();
            return;
        }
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
                        spec.panX, spec.panY, spec.cropScale);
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
            } else if (Logic.needsPresentation(spec.targetWidth,
                    spec.targetHeight, spec.sourceWidth,
                    spec.sourceHeight, spec.aspect, spec.cropToFit)) {
                // Exact even size, aspect preserved by encodeSize.
                // v1.11.9: same-size jobs add NO GL effect at all;
                // the hardware encoder path stays clean/fast.
                videoEffects.add(Presentation.createForWidthAndHeight(
                    spec.targetWidth, spec.targetHeight,
                    (spec.cropToFit
                        || spec.resizeMode == Logic.RESIZE_CROP)
                        ? Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                        : Presentation.LAYOUT_SCALE_TO_FIT));
            }
        }
        if (spec.frameRate > 0 && !spec.removeVideo
                && (spec.sourceFps <= 0
                    || spec.frameRate < spec.sourceFps)) {
            // EditedMediaItem.setFrameRate is ignored for video inputs,
            // so real frame dropping does the framerate reduction.
            videoEffects.add(
                FrameDropEffect.createDefaultFrameDropEffect(spec.frameRate));
        }
        if (spec.volumePercent != 100 && !spec.mute) {
            audioProcessors.add(new VolumeProcessor(spec.volumePercent / 100f));
        }
        if (spec.monoDownmix && !spec.mute) {
            // Step 16 Voice/Smallest: real mono downmix in
            // the pipeline (Media3 ChannelMixing), constant
            // power so loudness stays honest. Matrices for
            // every plausible input count; mono input has
            // no matrix and passes through unchanged.
            androidx.media3.common.audio
                .ChannelMixingAudioProcessor mixer =
                new androidx.media3.common.audio
                    .ChannelMixingAudioProcessor();
            for (int in = 2; in <= 8; in++) {
                mixer.putChannelMixingMatrix(
                    androidx.media3.common.audio
                        .ChannelMixingMatrix
                        .createForConstantPower(in, 1));
            }
            audioProcessors.add(mixer);
        }
        // Step 08: video speed on the current Media3 API.
        // EditedMediaItem.setSpeed(SpeedParameters) with a
        // segment SpeedProvider keeps audio/video in sync
        // across before/part/after and maintains pitch
        // (official Media3 1.11 speed API; Sonic is the
        // pitch engine underneath). Audio-only speed keeps
        // the proven legacy Sonic path below.
        boolean speedPlan = spec.speedSegments != null
            && spec.speedSegments.length > 0
            && !spec.removeVideo;
        if ((spec.speed != 1f || spec.pitchSemitones != 0)
                && !speedPlan) {
            // Streaming Sonic in the Transformer pipeline:
            // audio is processed in chunks, never loaded
            // whole (Step 15 long-audiobook rule). Speed
            // keeps pitch; pitch factor 2^(n/12) shifts
            // voice without changing length.
            SonicAudioProcessor sonic = new SonicAudioProcessor();
            sonic.setSpeed(Logic.clampSpeed(spec.speed));
            sonic.setPitch(Logic.pitchFactor(
                spec.pitchSemitones));
            audioProcessors.add(sonic);
            if (!spec.removeVideo) videoEffects.add(new SpeedChangeEffect(spec.speed));
        }

        EditedMediaItem.Builder edited = new EditedMediaItem.Builder(mediaItem.build())
            .setRemoveAudio(spec.mute)
            .setRemoveVideo(spec.removeVideo);
        if (speedPlan) {
            final long[][] segments = spec.speedSegments;
            SpeedProvider provider = new SpeedProvider() {
                @Override public float getSpeed(long timeUs) {
                    return Logic.speedMilliAtMs(segments,
                        Math.max(0, timeUs / 1000)) / 1000f;
                }
                @Override public long getNextSpeedChangeTimeUs(
                        long timeUs) {
                    long next = Logic.speedNextChangeMs(segments,
                        Math.max(0, timeUs / 1000));
                    return next < 0
                        ? androidx.media3.common.C.TIME_UNSET
                        : next * 1000;
                }
            };
            edited.setSpeed(new SpeedParameters(provider, true));
        }
        if (spec.frameRate > 0 && !spec.removeVideo) {
            edited.setFrameRate(spec.frameRate);
        }
        if (!audioProcessors.isEmpty() || !videoEffects.isEmpty()) {
            edited.setEffects(new Effects(audioProcessors, videoEffects));
        }

        int safeVideoBitrate = spec.removeVideo ? spec.videoBitrate
            : encoderSafeBitrate(spec.videoMime(),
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
                    audioEncoderSettings(spec,
                        safeAudioBitrate));
        if (safeVideoBitrate > 0 && !spec.removeVideo) {
            // Capped operating rate: Media3 otherwise requests an
            // unbounded rate some Qualcomm encoders reject outright.
            delegateBuilder.setRequestedVideoEncoderSettings(
                new VideoEncoderSettings.Builder()
                    .setBitrate(safeVideoBitrate)
                    // Step 01: Quality mode VBR for best quality
                    // per bit; exact/platform target mode CBR,
                    // which holds the requested bitrate far
                    // tighter and protects the size promise.
                    // Official: VideoEncoderSettings.BitrateMode
                    // (developer.android.com).
                    .setBitrateMode(negotiatedBitrateMode(
                        spec.videoMime(), spec.vbr))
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
        Runnable pollerRunnable = new Runnable() {
            @Override public void run() {
                if (done.get()) return;
                Transformer t = transformer;
                if (t != null
                        && t.getProgress(holder)
                            == Transformer.PROGRESS_STATE_AVAILABLE
                        && listener != null) {
                    listener.onProgress(Math.max(0, Math.min(100, holder.progress)));
                }
                if (poller == this) main.postDelayed(this, 400);
            }
        };

        poller = pollerRunnable;
        Transformer.Builder tb = new Transformer.Builder(context)
            .setVideoMimeType(spec.videoMime());
        // Step 06 Exact cut: official Media3 trim optimization
        // (experimentalSetTrimOptimizationEnabled, developer.
        // android.com Transformer.Builder): transcode as little
        // as possible at the cut edge, transmux the rest;
        // single-asset MP4 only, no effects guarantee. When
        // segments cannot stitch, Media3 itself falls back to
        // unoptimized full export; optimizationResult says so.
        if (spec.trimOptimization) {
            tb.experimentalSetTrimOptimizationEnabled(true);
        }
        // v1.11.9: forcing AAC mime re-encodes audio every job.
        // When source is AAC and no audio edit/bitrate squeeze is
        // needed, leave mime unset so Media3 transmuxes (copies)
        // audio while video encodes. Official Transformer
        // transmuxing behaviour, checked 2026-12-30.
        if (!spec.audioPassthrough || !audioProcessors.isEmpty()) {
            tb.setAudioMimeType(MimeTypes.AUDIO_AAC);
        }
        Transformer t = tb
            .setEncoderFactory(encoderFactory)
            .addListener(new Transformer.Listener() {
                @Override
                public void onCompleted(Composition composition,
                                        ExportResult result) {
                    lastOptimizationResult =
                        result.optimizationResult;
                    done.set(true);
                    orphanAnswered();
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
                        exception.getErrorCodeName(), chain,
                        spec.removeVideo), exception));
                    orphanAnswered();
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
            // Step 01 HDR choice: keep HDR when the owner chose
            // it (official HDR_MODE_KEEP_HDR, falls back to
            // tone-map when the phone cannot edit HDR), else
            // tone-map to SDR. Safest retries force SDR.
            .setHdrMode(spec.hdrSdr
                ? Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
                : spec.hdrKeep
                    ? Composition.HDR_MODE_KEEP_HDR
                    : Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build();
        t.start(composition, output.getAbsolutePath());
        if (listener != null) listener.onProgress(0);
        main.postDelayed(pollerRunnable, 400);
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

    /** CI #321 root cause: Media3 DefaultEncoderFactory hard-
     *  filters encoders by requested bitrate mode before any
     *  configure() call; if no selected encoder declares CBR,
     *  export fails ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED even
     *  at a supported size (Android 11 emulator AVC encoder).
     *  Keep CBR where an encoder Media3 would select declares
     *  it (Samsung hardware path unchanged); only where CBR is
     *  impossible fall back to VBR at the same bitrate, which
     *  the measured exact-size correction loop still guards. */
    static int negotiatedBitrateMode(String mime, boolean wantVbr) {
        int vbr = android.media.MediaCodecInfo
            .EncoderCapabilities.BITRATE_MODE_VBR;
        int cbr = android.media.MediaCodecInfo
            .EncoderCapabilities.BITRATE_MODE_CBR;
        if (wantVbr || mime == null) return vbr;
        try {
            java.util.List<android.media.MediaCodecInfo> all =
                new java.util.ArrayList<>();
            java.util.List<android.media.MediaCodecInfo> hardware =
                new java.util.ArrayList<>();
            for (android.media.MediaCodecInfo info :
                    new android.media.MediaCodecList(
                        android.media.MediaCodecList.REGULAR_CODECS)
                        .getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!mime.equals(type)) continue;
                    all.add(info);
                    // Media3 EncoderSelector.DEFAULT: hardware
                    // encoders only when any exist, else software.
                    if (android.os.Build.VERSION.SDK_INT >= 29
                            && info.isHardwareAccelerated()) {
                        hardware.add(info);
                    }
                }
            }
            java.util.List<android.media.MediaCodecInfo> selected =
                hardware.isEmpty() ? all : hardware;
            for (android.media.MediaCodecInfo info : selected) {
                android.media.MediaCodecInfo.CodecCapabilities caps =
                    info.getCapabilitiesForType(mime);
                if (caps != null
                        && caps.getEncoderCapabilities() != null
                        && caps.getEncoderCapabilities()
                            .isBitrateModeSupported(cbr)) {
                    return cbr;
                }
            }
            if (!selected.isEmpty()) {
                Log.i(TAG, "No selected " + mime
                    + " encoder declares CBR; using VBR at same"
                    + " bitrate (encoders=" + selected.size() + ")");
                return vbr;
            }
        } catch (Exception ignored) {}
        return cbr;
    }

    /** Clamp bitrate into this phone encoder's real supported
     *  range for the mime type, queried from MediaCodecList.
     *  Encoders reject configure() outside their range. */
    public static int encoderSafeBitrate(boolean h265, int bitrate) {
        return encoderSafeBitrate(h265 ? MimeTypes.VIDEO_H265
            : MimeTypes.VIDEO_H264, bitrate);
    }

    public static int encoderSafeBitrate(String mime, int bitrate) {
        if (bitrate <= 0 || mime == null) return bitrate;
        // Ceiling only: the lowest upper bound across encoders,
        // so whichever encoder Media3 picks accepts the bitrate.
        // Never raise above the plan (D-16, re-audit F-4).
        int ceiling = Integer.MAX_VALUE;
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
                        if (r != null && r.getUpper() > 0) {
                            ceiling = Math.min(ceiling,
                                r.getUpper());
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        if (ceiling == Integer.MAX_VALUE) return bitrate;
        return Math.min(ceiling, bitrate);
    }

    private static int cachedMaxAac = -1;
    private static Boolean cachedH265;

    /**
     * Highest AAC bitrate this phone encoder truly supports, so
     * a 320k chip is only shown when 320k will really be encoded.
     */
    public static int maxAacBitrate() {
        if (cachedMaxAac > 0) return cachedMaxAac;
        // Guaranteed cap: lowest upper bound across AAC
        // encoders; unknown stays 0, never invented (D-16/F-4).
        int best = Integer.MAX_VALUE;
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
                        if (range != null && range.getUpper() > 0) {
                            best = Math.min(best, range.getUpper());
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        if (best == Integer.MAX_VALUE) best = 0;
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

    private static Boolean cachedAv1Hw;

    /**
     * True only when this phone has a HARDWARE AV1 encoder
     * (official MediaCodecList + isHardwareAccelerated check,
     * developer.android.com media sharing guide). A software
     * AV1 encoder is never offered: it would be painfully slow
     * and hot. API 29+ for isHardwareAccelerated.
     */
    public static boolean hasAv1HardwareEncoder() {
        if (cachedAv1Hw != null) return cachedAv1Hw;
        boolean found = false;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.media.MediaCodecList list = new android.media
                    .MediaCodecList(
                        android.media.MediaCodecList.REGULAR_CODECS);
                for (android.media.MediaCodecInfo info
                        : list.getCodecInfos()) {
                    if (!info.isEncoder()) continue;
                    if (!info.isHardwareAccelerated()) continue;
                    for (String type : info.getSupportedTypes()) {
                        if (MimeTypes.VIDEO_AV1.equals(type)) {
                            found = true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        cachedAv1Hw = found;
        return found;
    }


    /** Requested audio settings: bitrate always, AAC
     *  profile only when the plan names one (Step 16:
     *  LC = 2, HE = 5, official CodecProfileLevel values
     *  through Media3 AudioEncoderSettings.setProfile). */
    static AudioEncoderSettings audioEncoderSettings(
            JobSpec spec, int safeAudioBitrate) {
        AudioEncoderSettings.Builder builder =
            new AudioEncoderSettings.Builder()
                .setBitrate(safeAudioBitrate);
        if (spec.aacProfile == Logic.AAC_PROFILE_LC
                || spec.aacProfile == Logic.AAC_PROFILE_HE) {
            builder.setProfile(spec.aacProfile);
        }
        return builder.build();
    }

    private static Boolean cachedHeAac;

    /**
     * True only when an AAC encoder on this phone really
     * lists the HE-AAC profile (official MediaCodecList +
     * CodecCapabilities.profileLevels, AACObjectHE).
     * Unknown means not offered, never guessed.
     */
    public static boolean hasHeAacEncoder() {
        if (cachedHeAac != null) return cachedHeAac;
        boolean found = false;
        try {
            android.media.MediaCodecList list =
                new android.media.MediaCodecList(
                    android.media.MediaCodecList
                        .REGULAR_CODECS);
            for (android.media.MediaCodecInfo info
                    : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type
                        : info.getSupportedTypes()) {
                    if (!MimeTypes.AUDIO_AAC.equals(type)) {
                        continue;
                    }
                    android.media.MediaCodecInfo
                        .CodecCapabilities caps =
                        info.getCapabilitiesForType(type);
                    if (caps == null
                            || caps.profileLevels == null) {
                        continue;
                    }
                    for (android.media.MediaCodecInfo
                            .CodecProfileLevel level
                            : caps.profileLevels) {
                        if (level.profile
                                == android.media
                                    .MediaCodecInfo
                                    .CodecProfileLevel
                                    .AACObjectHE) {
                            found = true;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        cachedHeAac = found;
        return found;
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
        private boolean pcmFloat;
        VolumeProcessor(float gain) { this.gain = gain; }
        @Override
        protected AudioFormat onConfigure(AudioFormat input) {
            // C.ENCODING_PCM_16BIT == 2, C.ENCODING_PCM_FLOAT == 4
            pcm16 = input.encoding == 2;
            pcmFloat = input.encoding == 4;
            return input;
        }
        @Override public boolean isActive() {
            return (pcm16 || pcmFloat) && gain != 1f;
        }
        @Override public void queueInput(java.nio.ByteBuffer input) {
            int remaining = input.remaining();
            java.nio.ByteBuffer out = replaceOutputBuffer(remaining);
            java.nio.ByteOrder order = input.order();
            input.order(java.nio.ByteOrder.LITTLE_ENDIAN);
            out.order(java.nio.ByteOrder.LITTLE_ENDIAN);
            if (pcmFloat) {
                while (input.remaining() >= 4) {
                    float scaled = input.getFloat() * gain;
                    if (scaled > 1f) scaled = 1f;
                    if (scaled < -1f) scaled = -1f;
                    out.putFloat(scaled);
                }
            } else {
                while (input.remaining() >= 2) {
                    int sample = input.getShort();
                    int scaled = Math.round(sample * gain);
                    if (scaled > Short.MAX_VALUE) {
                        scaled = Short.MAX_VALUE;
                    }
                    if (scaled < Short.MIN_VALUE) {
                        scaled = Short.MIN_VALUE;
                    }
                    out.putShort((short) scaled);
                }
            }
            while (input.hasRemaining()) out.put(input.get());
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
    public volatile String lastStreamCopyNote = "";
    /** Step 06: real first/last video sample times of the last
     *  stream copy, so Fast mode can show its true start. */
    public volatile long lastStreamCopyRealStartMs = -1;
    public volatile long lastStreamCopyRealEndMs = -1;
    /** Step 06: ExportResult.optimizationResult of last export. */
    public volatile int lastOptimizationResult = -1;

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
        if (cancelled) throw new Exception("Cancelled");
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
            lastStreamCopyRealStartMs = -1;
            lastStreamCopyRealEndMs = -1;
            long lastVideoPts = -1, lastAudioPts = -1;
            int extraTracks = Math.max(0, extractor.getTrackCount()
                - (videoTrack >= 0 ? 1 : 0)
                - (audioTrack >= 0 ? 1 : 0));
            lastStreamCopyNote = extraTracks > 0
                ? "Extra tracks in the original were not copied."
                : "";
            boolean videoPastEnd = !includeVideo;
            boolean audioPastEnd = audioTrack < 0;
            while (!cancelled) {
                int track = extractor.getSampleTrackIndex();
                if (track < 0) break;
                long ptsUs = extractor.getSampleTime();
                if (ptsUs > endUs) {
                    // Step 06: one track running past the end
                    // must not drop the other track's in-range
                    // samples (B-frame / audio interleave).
                    if (track == videoTrack) videoPastEnd = true;
                    if (track == audioTrack) audioPastEnd = true;
                    if (videoPastEnd && audioPastEnd) break;
                    extractor.advance();
                    continue;
                }
                info.offset = 0;
                info.size = extractor.readSampleData(buffer, 0);
                if (info.size < 0) break;
                if (offsetUs < 0) offsetUs = ptsUs;
                long outPts = Math.max(0, ptsUs - offsetUs);
                // Monotonic PTS per track, no duplicate 0 (D-17).
                if (track == videoTrack) {
                    outPts = Math.max(outPts, lastVideoPts + 1);
                    lastVideoPts = outPts;
                } else {
                    outPts = Math.max(outPts, lastAudioPts + 1);
                    lastAudioPts = outPts;
                }
                info.presentationTimeUs = outPts;
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(
                    track == videoTrack ? outVideo : outAudio,
                    buffer, info);
                if (track == videoTrack) {
                    wroteVideo = true;
                    if (lastStreamCopyRealStartMs < 0) {
                        lastStreamCopyRealStartMs = ptsUs / 1000;
                    }
                    lastStreamCopyRealEndMs = ptsUs / 1000;
                }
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
                    || (audioTrack >= 0 && !wroteAudio)) {
                throw new Exception(
                    "Stream copy produced no output.");
            }
            // Stop (finalize) the muxer before accepting; a
            // finalize failure must fail the copy, not be
            // swallowed after success was already reported.
            muxer.stop();
            muxer.release();
            muxer = null;
            if (output.length() <= 0) {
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
}
