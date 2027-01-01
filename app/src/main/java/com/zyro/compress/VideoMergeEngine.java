package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import androidx.media3.common.audio.ChannelMixingMatrix;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.GaussianBlurWithFrameOverlaid;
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

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Step 07: Video Merger's own high-level engine.
 *
 * Probe every clip first (codec, display size with rotation,
 * fps, HDR, audio format, codec-config bytes), then one
 * honest plan:
 *  - Fast join ONLY when Logic.mergeFastJoinBlocker proves
 *    every clip identical (codec, size, fps, rotation, HDR,
 *    audio format and codec-config bytes) and the chosen
 *    canvas needs no normalize: Media3 transmux, no
 *    re-encode, and ExportResult.videoConversionProcess is
 *    checked so the result note never claims fast when the
 *    phone actually re-encoded.
 *  - Otherwise a real normalize re-encode: one canvas,
 *    whole frame fitted with bars or over a blurred fill
 *    (never silent crop), one frame rate, one AAC audio
 *    track. Video and audio run as two sequences; a clip
 *    with no audio gets generated silence of exactly its
 *    length in the audio sequence, so joins stay in sync.
 *  - HDR mixed with SDR tone-maps to SDR and says so; all
 *    HDR keeps HDR. Crossfade is not offered: a clean join
 *    keeps every frame and the audio in sync, no fake option.
 * Originals are never overwritten.
 */
public final class VideoMergeEngine
        implements ToolEngine<VideoMergeEngine.Request,
            VideoMergeEngine.Output> {

    private static final String TAG = "ZyroMerge";

    public static final class ClipProbe {
        public Uri uri;
        public String name;
        public long sizeBytes;
        public long durationMs;
        public int width;        // display, rotation applied
        public int height;
        public int fps;
        public int rotation;
        public boolean hdr;
        public String videoMime;
        public boolean hasAudio;
        public String audioMime;
        public int sampleRate;
        public int channels;
        public int codecConfigHash;
        public boolean readable;
        public String error;
    }

    public static final class Request {
        public final List<Uri> inputs;
        public final File output;
        public final int canvasChoice;
        public final int fitMode;

        public Request(List<Uri> inputs, File output,
                       int canvasChoice, int fitMode) {
            this.inputs = inputs;
            this.output = output;
            this.canvasChoice = canvasChoice;
            this.fitMode = fitMode;
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final boolean fastJoined;
        public final int outWidth;
        public final int outHeight;
        public final long totalMs;

        Output(File file, String note, boolean fastJoined,
               int outWidth, int outHeight, long totalMs) {
            this.file = file;
            this.note = note;
            this.fastJoined = fastJoined;
            this.outWidth = outWidth;
            this.outHeight = outHeight;
            this.totalMs = totalMs;
        }
    }

    /** The whole merge plan, shown on screen before starting. */
    public static final class Plan {
        public int outWidth;
        public int outHeight;
        public int fps;
        public int sampleRate;
        public long totalMs;
        public int videoBitrate;
        public int audioBitrate;
        public long estimateBytes;
        public String fastBlocker;   // null = fast join possible
        public boolean silenceNeeded;
        public boolean anyAudio;
        public boolean anyHdr;
        public boolean allHdr;
        public boolean h265;

        public boolean fastJoin() { return fastBlocker == null; }
    }

    private final Context context;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile Transformer transformer;

    public VideoMergeEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() { return "videoMerger"; }

    // ------------------------------------------------------------ probe

    public static List<ClipProbe> probeAll(Context context,
                                           List<Uri> inputs) {
        List<ClipProbe> out = new ArrayList<>();
        if (inputs == null) return out;
        for (int i = 0; i < inputs.size(); i++) {
            out.add(probeClip(context, inputs.get(i), i));
        }
        return out;
    }

    public static ClipProbe probeClip(Context context, Uri uri,
                                      int index) {
        ClipProbe p = new ClipProbe();
        p.uri = uri;
        Store.VideoInfo info = null;
        try { info = Store.videoInfo(context, uri); }
        catch (Exception ignored) {}
        if (info != null) {
            p.name = info.name;
            p.sizeBytes = info.sizeBytes;
            p.durationMs = info.durationMs;
            p.width = info.width;
            p.height = info.height;
            p.fps = info.fps;
            p.rotation = info.rotation;
            p.hdr = info.hdr;
            p.videoMime = info.codec;
            p.hasAudio = info.audioTracks > 0
                || info.audioCodec != null;
            p.audioMime = info.audioCodec;
        }
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            boolean sawVideo = false;
            for (int t = 0; t < ex.getTrackCount(); t++) {
                MediaFormat f = ex.getTrackFormat(t);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && !sawVideo) {
                    sawVideo = true;
                    p.videoMime = mime;
                    int w = getInt(f, MediaFormat.KEY_WIDTH);
                    int h = getInt(f, MediaFormat.KEY_HEIGHT);
                    int rot = getInt(f, MediaFormat.KEY_ROTATION);
                    if (rot != 0) p.rotation = rot;
                    if (w > 0 && h > 0) {
                        boolean swap = p.rotation == 90
                            || p.rotation == 270;
                        p.width = swap ? h : w;
                        p.height = swap ? w : h;
                    }
                    int rate = getInt(f, MediaFormat.KEY_FRAME_RATE);
                    if (rate > 0) p.fps = rate;
                    long durUs = getLong(f, MediaFormat.KEY_DURATION);
                    if (durUs > 0 && p.durationMs <= 0) {
                        p.durationMs = durUs / 1000;
                    }
                    p.codecConfigHash = csdHash(f);
                    int transfer = getInt(f,
                        MediaFormat.KEY_COLOR_TRANSFER);
                    if (transfer == MediaFormat.COLOR_TRANSFER_ST2084
                            || transfer
                                == MediaFormat.COLOR_TRANSFER_HLG) {
                        p.hdr = true;
                    }
                } else if (mime.startsWith("audio/")
                        && !p.hasAudio) {
                    p.hasAudio = true;
                    p.audioMime = mime;
                    p.sampleRate = getInt(f,
                        MediaFormat.KEY_SAMPLE_RATE);
                    p.channels = getInt(f,
                        MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
            p.readable = sawVideo;
            p.error = Logic.mergeClipError(index, true, sawVideo,
                p.durationMs);
        } catch (Exception e) {
            p.readable = false;
            p.error = Logic.mergeClipError(index, false, false, 0);
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
        if (p.name == null && uri != null) {
            p.name = uri.getLastPathSegment();
        }
        return p;
    }

    private static int getInt(MediaFormat f, String key) {
        try {
            return f.containsKey(key) ? f.getInteger(key) : 0;
        } catch (Exception e) { return 0; }
    }

    private static long getLong(MediaFormat f, String key) {
        try {
            return f.containsKey(key) ? f.getLong(key) : 0;
        } catch (Exception e) { return 0; }
    }

    private static int csdHash(MediaFormat f) {
        int hash = 1;
        for (int i = 0; i < 3; i++) {
            try {
                ByteBuffer csd = f.getByteBuffer("csd-" + i);
                if (csd != null) {
                    byte[] bytes = new byte[csd.remaining()];
                    csd.duplicate().get(bytes);
                    hash = 31 * hash + Arrays.hashCode(bytes);
                }
            } catch (Exception ignored) {}
        }
        return hash;
    }

    // ------------------------------------------------------------ plan

    public static Plan plan(List<ClipProbe> clips,
                            int canvasChoice) {
        Plan plan = new Plan();
        int n = clips == null ? 0 : clips.size();
        int[][] dims = new int[n][];
        int[] fps = new int[n];
        int[] rotation = new int[n];
        boolean[] hdr = new boolean[n];
        boolean[] hasAudio = new boolean[n];
        String[] vMime = new String[n];
        String[] aMime = new String[n];
        int[] rate = new int[n];
        int[] chan = new int[n];
        long[] durations = new long[n];
        long totalBytes = 0;
        boolean csdEqual = n > 0;
        plan.allHdr = n > 0;
        for (int i = 0; i < n; i++) {
            ClipProbe c = clips.get(i);
            dims[i] = new int[]{c.width, c.height};
            fps[i] = c.fps;
            rotation[i] = c.rotation;
            hdr[i] = c.hdr;
            hasAudio[i] = c.hasAudio;
            vMime[i] = c.videoMime;
            aMime[i] = c.audioMime;
            rate[i] = c.sampleRate;
            chan[i] = c.channels;
            durations[i] = c.durationMs;
            totalBytes += Math.max(0, c.sizeBytes);
            if (c.codecConfigHash != clips.get(0).codecConfigHash) {
                csdEqual = false;
            }
            if (c.hasAudio) plan.anyAudio = true;
            if (c.hdr) plan.anyHdr = true; else plan.allHdr = false;
        }
        int[] canvas = Logic.mergeCanvasSize(dims, canvasChoice);
        plan.outWidth = canvas[0];
        plan.outHeight = canvas[1];
        plan.fps = Logic.mergeTargetFps(fps);
        plan.sampleRate = Logic.mergeTargetSampleRate(hasAudio);
        plan.totalMs = Logic.mergeTotalMs(durations);
        plan.silenceNeeded = Logic.mergeSilenceNeeded(hasAudio);
        plan.h265 = n > 0;
        for (ClipProbe c : clips) {
            if (!MimeTypes.VIDEO_H265.equals(c.videoMime)) {
                plan.h265 = false;
            }
        }
        String blocker = Logic.mergeFastJoinBlocker(vMime, dims,
            fps, rotation, hdr, hasAudio, aMime, rate, chan,
            csdEqual);
        if (blocker == null && n > 0
                && (plan.outWidth != dims[0][0]
                    || plan.outHeight != dims[0][1])) {
            blocker = "Chosen output size needs re-encoding.";
        }
        plan.fastBlocker = blocker;
        plan.audioBitrate = plan.anyAudio ? 160_000 : 0;
        plan.videoBitrate = Logic.mergeVideoBitrate(totalBytes,
            plan.totalMs, plan.outWidth, plan.outHeight, plan.fps);
        plan.estimateBytes = plan.fastJoin()
            ? totalBytes
            : Logic.mergeEstimateBytes(plan.videoBitrate,
                plan.audioBitrate, plan.totalMs);
        return plan;
    }

    @Override public Probe probe(Request input) {
        List<ClipProbe> clips = probeAll(context, input.inputs);
        long size = 0, dur = 0;
        for (ClipProbe c : clips) {
            size += Math.max(0, c.sizeBytes);
            dur += Math.max(0, c.durationMs);
        }
        Plan p = plan(clips, input.canvasChoice);
        return new Probe(ToolRegistry.VIDEO, size, dur,
            p.outWidth, p.outHeight);
    }

    @Override public Estimate estimate(Request input, Probe probe) {
        List<ClipProbe> clips = probeAll(context, input.inputs);
        Plan p = plan(clips, input.canvasChoice);
        if (p.estimateBytes <= 0) {
            return Estimate.unknown("Size estimate not known yet.");
        }
        return new Estimate(p.estimateBytes, p.fastJoin()
            ? "Fast join, no re-encode. About this size."
            : "About this size at the chosen quality.");
    }

    @Override public void cancel() {
        cancelled.set(true);
        Transformer t = transformer;
        if (t != null) {
            new Handler(Looper.getMainLooper()).post(() -> {
                try { t.cancel(); } catch (Exception ignored) {}
            });
        }
    }

    // ------------------------------------------------------------ run

    @Override public Output run(Request input, Progress progress)
            throws Exception {
        if (input == null || input.inputs == null
                || input.inputs.size() < 2) {
            throw new Exception("Pick at least 2 videos to merge.");
        }
        List<ClipProbe> clips = probeAll(context, input.inputs);
        for (ClipProbe c : clips) {
            if (c.error != null) throw new Exception(c.error);
        }
        Plan plan = plan(clips, input.canvasChoice);
        File output = input.output;
        if (output.getParentFile() != null) {
            output.getParentFile().mkdirs();
        }
        if (output.exists()) output.delete();

        File silence = null;
        try {
            Composition composition;
            if (plan.fastJoin()) {
                List<EditedMediaItem> items = new ArrayList<>();
                for (ClipProbe c : clips) {
                    items.add(new EditedMediaItem.Builder(
                        MediaItem.fromUri(c.uri)).build());
                }
                composition = new Composition.Builder(
                    EditedMediaItemSequence
                        .withAudioAndVideoFrom(items))
                    .setTransmuxVideo(true)
                    .setTransmuxAudio(true)
                    .setHdrMode(plan.allHdr
                        ? Composition.HDR_MODE_KEEP_HDR
                        : Composition
                            .HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                    .build();
            } else {
                composition = normalizeComposition(clips, plan,
                    input.fitMode);
                silence = lastSilenceFile;
            }
            ExportResult result = export(composition, output,
                plan, progress);
            Verification v = verify(input, new Output(output, "",
                false, plan.outWidth, plan.outHeight,
                plan.totalMs));
            if (!v.ok) {
                output.delete();
                throw new Exception(v.note);
            }
            boolean transmuxed = result != null
                && result.videoConversionProcess
                    == ExportResult.CONVERSION_PROCESS_TRANSMUXED;
            StringBuilder note = new StringBuilder();
            note.append(clips.size()).append(" videos joined. ");
            if (plan.fastJoin() && transmuxed) {
                note.append("Fast join: copied without "
                    + "re-encoding, original quality kept. ");
            } else if (plan.fastJoin()) {
                note.append("This phone re-encoded instead of "
                    + "fast joining. ");
            } else {
                note.append("Re-encoded to ")
                    .append(plan.outWidth).append("x")
                    .append(plan.outHeight).append(" at ")
                    .append(plan.fps).append("fps. ")
                    .append(plan.fastBlocker).append(' ');
            }
            if (plan.silenceNeeded) {
                note.append("Silence was added where a clip "
                    + "had no audio, so sound stays in sync. ");
            }
            if (plan.anyHdr && !plan.allHdr) {
                note.append("HDR clips were converted to "
                    + "standard colour to match the rest. ");
            } else if (plan.allHdr) {
                note.append("HDR kept. ");
            }
            return new Output(output, note.toString().trim(),
                plan.fastJoin() && transmuxed,
                plan.outWidth, plan.outHeight, plan.totalMs);
        } catch (Exception e) {
            output.delete();
            throw e;
        } finally {
            if (silence != null) silence.delete();
            if (lastSilenceFile != null) {
                lastSilenceFile.delete();
                lastSilenceFile = null;
            }
        }
    }

    private File lastSilenceFile;

    private Composition normalizeComposition(
            List<ClipProbe> clips, Plan plan, int fitMode)
            throws Exception {
        List<EditedMediaItem> videoItems = new ArrayList<>();
        List<EditedMediaItem> audioItems = new ArrayList<>();
        long maxSilentMs = 0;
        for (ClipProbe c : clips) {
            if (!c.hasAudio && plan.anyAudio) {
                maxSilentMs = Math.max(maxSilentMs, c.durationMs);
            }
        }
        File silence = null;
        if (maxSilentMs > 0) {
            silence = new File(context.getCacheDir(),
                "merge_silence_" + System.currentTimeMillis()
                    + ".wav");
            writeSilentWav(silence, maxSilentMs);
            lastSilenceFile = silence;
        }
        for (ClipProbe c : clips) {
            List<Effect> effects = new ArrayList<>();
            boolean sameSize = c.width == plan.outWidth
                && c.height == plan.outHeight;
            if (!sameSize) {
                if (fitMode == Logic.MERGE_FIT_BLUR) {
                    float[] scale = Logic.mergeBlurScale(
                        c.width, c.height,
                        plan.outWidth, plan.outHeight);
                    if (scale[0] < 0.999f || scale[1] < 0.999f) {
                        effects.add(new GaussianBlurWithFrameOverlaid(
                            4f, scale[0], scale[1]));
                    }
                    effects.add(Presentation
                        .createForWidthAndHeight(plan.outWidth,
                            plan.outHeight,
                            Presentation
                                .LAYOUT_SCALE_TO_FIT_WITH_CROP));
                } else {
                    effects.add(Presentation
                        .createForWidthAndHeight(plan.outWidth,
                            plan.outHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT));
                }
            }
            if (c.fps > plan.fps) {
                effects.add(FrameDropEffect
                    .createDefaultFrameDropEffect(plan.fps));
            }
            EditedMediaItem.Builder video =
                new EditedMediaItem.Builder(
                    MediaItem.fromUri(c.uri))
                    .setRemoveAudio(true)
                    .setFrameRate(plan.fps);
            if (!effects.isEmpty()) {
                video.setEffects(new Effects(
                    Collections.emptyList(), effects));
            }
            videoItems.add(video.build());

            if (plan.anyAudio) {
                if (c.hasAudio) {
                    MediaItem audioItem = new MediaItem.Builder()
                        .setUri(c.uri)
                        .setClippingConfiguration(
                            new MediaItem.ClippingConfiguration
                                .Builder()
                                .setStartPositionMs(0)
                                .setEndPositionMs(c.durationMs)
                                .build())
                        .build();
                    audioItems.add(new EditedMediaItem.Builder(
                        audioItem).setRemoveVideo(true).build());
                } else {
                    MediaItem silentItem = new MediaItem.Builder()
                        .setUri(Uri.fromFile(silence))
                        .setClippingConfiguration(
                            new MediaItem.ClippingConfiguration
                                .Builder()
                                .setStartPositionMs(0)
                                .setEndPositionMs(c.durationMs)
                                .build())
                        .build();
                    ChannelMixingAudioProcessor monoToStereo =
                        new ChannelMixingAudioProcessor();
                    monoToStereo.putChannelMixingMatrix(
                        ChannelMixingMatrix
                            .createForConstantGain(1, 2));
                    List<AudioProcessor> processors =
                        new ArrayList<>();
                    processors.add(monoToStereo);
                    audioItems.add(new EditedMediaItem.Builder(
                        silentItem).setRemoveVideo(true)
                        .setEffects(new Effects(processors,
                            Collections.emptyList()))
                        .build());
                }
            }
        }
        List<EditedMediaItemSequence> sequences =
            new ArrayList<>();
        sequences.add(EditedMediaItemSequence
            .withVideoFrom(videoItems));
        if (plan.anyAudio) {
            sequences.add(EditedMediaItemSequence
                .withAudioFrom(audioItems));
        }
        return new Composition.Builder(sequences)
            .setHdrMode(plan.allHdr
                ? Composition.HDR_MODE_KEEP_HDR
                : Composition
                    .HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build();
    }

    /** Real silence: 48 kHz mono 16-bit PCM WAV, exact length. */
    static void writeSilentWav(File file, long durationMs)
            throws Exception {
        int sampleRate = 48000;
        long frames = sampleRate * Math.max(1, durationMs) / 1000;
        long dataBytes = frames * 2;
        try (FileOutputStream out = new FileOutputStream(file)) {
            byte[] header = new byte[44];
            writeAscii(header, 0, "RIFF");
            putLe32(header, 4, 36 + dataBytes);
            writeAscii(header, 8, "WAVEfmt ");
            putLe32(header, 16, 16);
            putLe16(header, 20, 1);          // PCM
            putLe16(header, 22, 1);          // mono
            putLe32(header, 24, sampleRate);
            putLe32(header, 28, sampleRate * 2);
            putLe16(header, 32, 2);
            putLe16(header, 34, 16);
            writeAscii(header, 36, "data");
            putLe32(header, 40, dataBytes);
            out.write(header);
            byte[] zeros = new byte[64 * 1024];
            long left = dataBytes;
            while (left > 0) {
                int chunk = (int) Math.min(zeros.length, left);
                out.write(zeros, 0, chunk);
                left -= chunk;
            }
        }
    }

    private static void writeAscii(byte[] b, int at, String s) {
        for (int i = 0; i < s.length(); i++) {
            b[at + i] = (byte) s.charAt(i);
        }
    }

    private static void putLe32(byte[] b, int at, long v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
        b[at + 2] = (byte) (v >> 16);
        b[at + 3] = (byte) (v >> 24);
    }

    private static void putLe16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    private ExportResult export(Composition composition,
            File output, Plan plan, Progress progress)
            throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> failure =
            new AtomicReference<>();
        AtomicReference<ExportResult> exported =
            new AtomicReference<>();
        AtomicBoolean done = new AtomicBoolean(false);
        Handler main = new Handler(Looper.getMainLooper());
        ProgressHolder holder = new ProgressHolder();
        Runnable poller = new Runnable() {
            @Override public void run() {
                if (done.get()) return;
                Transformer t = transformer;
                if (t != null && t.getProgress(holder)
                        == Transformer.PROGRESS_STATE_AVAILABLE
                        && progress != null) {
                    progress.onProgress(
                        Math.min(99, holder.progress),
                        "Merging videos");
                }
                if (!done.get()) main.postDelayed(this, 400);
            }
        };
        main.post(() -> {
            try {
                DefaultEncoderFactory.Builder encoders =
                    new DefaultEncoderFactory.Builder(context)
                        .setEnableFallback(true)
                        .setEnableCodecDbLite(true)
                        .setRequestedVideoEncoderSettings(
                            new VideoEncoderSettings.Builder()
                                .setBitrate(plan.videoBitrate)
                                .build());
                if (plan.anyAudio) {
                    encoders.setRequestedAudioEncoderSettings(
                        new AudioEncoderSettings.Builder()
                            .setBitrate(plan.audioBitrate)
                            .build());
                }
                Transformer t = new Transformer.Builder(context)
                    .setVideoMimeType(plan.h265
                        ? MimeTypes.VIDEO_H265
                        : MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoders.build())
                    .setMaxDelayBetweenMuxerSamplesMs(C.TIME_UNSET)
                    .addListener(new Transformer.Listener() {
                        @Override public void onCompleted(
                                Composition c,
                                ExportResult result) {
                            exported.set(result);
                            done.set(true);
                            latch.countDown();
                        }
                        @Override public void onError(
                                Composition c,
                                ExportResult result,
                                ExportException exception) {
                            done.set(true);
                            String chain =
                                Engine.flattenChain(exception);
                            Log.e(TAG, "Merge failed code="
                                + exception.getErrorCodeName()
                                + " chain=" + chain, exception);
                            failure.set(new Exception(
                                Logic.exportErrorMessage(
                                    exception.getErrorCodeName(),
                                    chain, false), exception));
                            latch.countDown();
                        }
                    })
                    .build();
                transformer = t;
                if (cancelled.get()
                        || (progress != null
                            && progress.isCancelled())) {
                    done.set(true);
                    failure.set(new Exception("Cancelled"));
                    latch.countDown();
                    return;
                }
                t.start(composition, output.getAbsolutePath());
                if (progress != null) {
                    progress.onProgress(0, "Merging videos");
                }
                main.postDelayed(poller, 400);
            } catch (Exception e) {
                done.set(true);
                failure.set(e);
                latch.countDown();
            }
        });
        long deadline = System.currentTimeMillis()
            + 2L * 3600 * 1000;
        long cancelSeenAt = 0;
        try {
            while (!latch.await(250, TimeUnit.MILLISECONDS)) {
                boolean stop = cancelled.get()
                    || (progress != null && progress.isCancelled());
                if (stop) {
                    if (cancelSeenAt == 0) {
                        cancelSeenAt = System.currentTimeMillis();
                        cancel();
                    }
                    if (System.currentTimeMillis() - cancelSeenAt
                            > 10_000) {
                        throw new Exception("Cancelled");
                    }
                }
                if (System.currentTimeMillis() > deadline) {
                    cancel();
                    throw new Exception("Video merge timed out.");
                }
            }
        } finally {
            done.set(true);
            main.removeCallbacks(poller);
            transformer = null;
        }
        if (failure.get() != null) throw failure.get();
        if (cancelled.get()) throw new Exception("Cancelled");
        return exported.get();
    }

    @Override public Verification verify(Request input,
                                         Output output) {
        File file = output == null ? null : output.file;
        if (file == null || !file.exists() || file.length() <= 0) {
            return new Verification(false, 0, null,
                "Merged file was empty. Nothing was saved.");
        }
        ClipProbe merged = probeClip(context,
            Uri.fromFile(file), 0);
        if (!merged.readable) {
            return new Verification(false, file.length(), null,
                "Merged file could not be read back. "
                    + "Nothing was saved.");
        }
        long expected = output.totalMs;
        long tolerance = Math.max(1500, expected / 50);
        if (expected > 0
                && Math.abs(merged.durationMs - expected)
                    > tolerance) {
            return new Verification(false, file.length(), null,
                "Merged length did not match the clips. "
                    + "Nothing was saved.");
        }
        return new Verification(true, file.length(), null,
            "Merged file measured and read back.");
    }
}
