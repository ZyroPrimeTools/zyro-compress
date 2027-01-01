package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;

/**
 * Step 09: Video Codec's own high-level engine.
 *
 * Remux (stream copy, no quality loss) only when codec,
 * size, quality and audio already match and the HDR choice
 * matches the source; else transcode on Media3 Transformer
 * through the shared queue. AV1 only with a hardware
 * encoder (MediaCodecList isHardwareAccelerated, official
 * Android media-sharing guide); H.265 only with a real
 * encoder; neither is ever faked with a silent fallback
 * choice. HDR keep (HDR_MODE_KEEP_HDR in Engine) or
 * tone-map SDR, honest in the warning and result note.
 * 10-bit sources are probed from the track profile and
 * named; H.264 output is 8-bit and warned. Audio MP4
 * cannot copy (non-AAC) is transcoded to AAC and said
 * plainly. Queue/notification/SaveVerify/result/Output
 * are the shared ones; 100% only after the saved MP4 is
 * read back and measured. Original never overwritten;
 * free space checked by the queue against the estimate.
 */
public final class CodecConvertEngine
        implements ToolEngine<CodecConvertEngine.Request,
            CodecConvertEngine.Output> {

    /** Real source facts beyond Store.VideoInfo. */
    public static final class SourceProbe {
        public int profile = -1;
        public boolean tenBit;
        public boolean hdr;
        public int audioBitrate;
        public int audioChannels;
        public int audioSampleRate;
        public int audioTracks;
        public int subtitleTracks;
    }

    public static final class Request {
        public final Store.VideoInfo info;
        public final int codecCode; // 0 H.264 1 H.265 2 AV1
        public final String quality;
        public final int bitrateKbps; // 0 auto
        public final int height;      // 0 original
        public final boolean hdrKeep;
        public final int audioKbps;
        public final boolean phoneH265;
        public final boolean phoneAv1Hardware;
        public final SourceProbe probe; // may be null
        public final File output;

        public Request(Store.VideoInfo info, int codecCode,
                String quality, int bitrateKbps, int height,
                boolean hdrKeep, int audioKbps,
                boolean phoneH265, boolean phoneAv1Hardware,
                SourceProbe probe, File output) {
            this.info = info;
            this.codecCode = codecCode;
            this.quality = quality == null ? "Original" : quality;
            this.bitrateKbps = Math.max(0, bitrateKbps);
            this.height = Math.max(0, height);
            this.hdrKeep = hdrKeep;
            this.audioKbps = audioKbps > 0 ? audioKbps : 128;
            this.phoneH265 = phoneH265;
            this.phoneAv1Hardware = phoneAv1Hardware;
            this.probe = probe;
            this.output = output;
        }

        public boolean tenBit() {
            if (probe != null) return probe.tenBit;
            return info != null && info.hdr;
        }

        public boolean remux() {
            if (info == null) return false;
            return Logic.codecRemuxGate(info.codec, codecCode,
                info.audioCodec, height == 0,
                "Original".equals(quality) && bitrateKbps == 0,
                info.hdr, hdrKeep);
        }

        public String error() {
            if (info == null) return "No video loaded.";
            return Logic.codecPlanError(info.durationMs,
                codecCode, phoneH265, phoneAv1Hardware, height,
                Logic.shortSide(info.width, info.height));
        }
    }

    public static final class Output {
        public final File file;
        public final boolean remux;
        public final String note;

        Output(File file, boolean remux, String note) {
            this.file = file;
            this.remux = remux;
            this.note = note == null ? "" : note;
        }
    }

    private final Context context;
    private final Engine engine;

    public CodecConvertEngine(Context context) {
        this.context = context.getApplicationContext();
        this.engine = new Engine(context);
    }

    public CodecConvertEngine(Context context, Engine shared) {
        this.context = context.getApplicationContext();
        this.engine = shared != null ? shared : new Engine(context);
    }

    @Override public String toolId() { return "codec"; }

    /** Probe profile/10-bit/HDR/audio truth. Background only. */
    public static SourceProbe probeSource(Context context,
            Store.VideoInfo info) {
        SourceProbe p = new SourceProbe();
        if (info == null) return p;
        p.hdr = info.hdr;
        p.audioTracks = info.audioTracks;
        p.subtitleTracks = info.subtitleTracks;
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, info.uri, null);
            int audio = 0, subs = 0;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && p.profile < 0) {
                    if (f.containsKey(MediaFormat.KEY_PROFILE)) {
                        p.profile = f.getInteger(
                            MediaFormat.KEY_PROFILE);
                    }
                    if (f.containsKey(
                            MediaFormat.KEY_COLOR_TRANSFER)) {
                        p.hdr = Logic.isHdrTransfer(f.getInteger(
                            MediaFormat.KEY_COLOR_TRANSFER));
                    }
                } else if (mime.startsWith("audio/")) {
                    audio++;
                    if (p.audioChannels == 0) {
                        if (f.containsKey(
                                MediaFormat.KEY_BIT_RATE)) {
                            p.audioBitrate = f.getInteger(
                                MediaFormat.KEY_BIT_RATE);
                        }
                        if (f.containsKey(
                                MediaFormat.KEY_CHANNEL_COUNT)) {
                            p.audioChannels = f.getInteger(
                                MediaFormat.KEY_CHANNEL_COUNT);
                        }
                        if (f.containsKey(
                                MediaFormat.KEY_SAMPLE_RATE)) {
                            p.audioSampleRate = f.getInteger(
                                MediaFormat.KEY_SAMPLE_RATE);
                        }
                    }
                } else if (mime.startsWith("text/")
                        || mime.contains("subtitle")
                        || mime.contains("tx3g")) {
                    subs++;
                }
            }
            if (audio > 0) p.audioTracks = audio;
            p.subtitleTracks = Math.max(p.subtitleTracks, subs);
        } catch (Exception ignored) {
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
        p.tenBit = Logic.isTenBitSource(info.codec, p.profile,
            p.hdr);
        return p;
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.VIDEO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.VIDEO, info.sizeBytes,
            info.durationMs, info.width, info.height);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        Engine.JobSpec spec = specFor(input);
        long est = Logic.codecEstimateBytes(input.remux(),
            input.info.sizeBytes, spec.videoBitrate,
            spec.audioBitrate, input.info.durationMs,
            input.info.audioCodec != null);
        return est > 0
            ? new Estimate(est, (input.remux()
                    ? "Copy, no quality loss, about "
                    : "About ") + Logic.formatBytes(est)
                + ", estimate only.")
            : Estimate.unknown("Size estimate unknown.");
    }

    /** Job spec for the shared queue. */
    public static Engine.JobSpec specFor(Request req) {
        Store.VideoInfo info = req.info;
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.h265 = req.codecCode == 1;
        spec.av1 = req.codecCode == 2;
        // H.264 cannot hold HDR; tone-map honestly.
        spec.hdrKeep = info.hdr && req.hdrKeep
            && req.codecCode != 0;
        spec.audioBitrate = req.audioKbps * 1000;
        spec.volumePercent = 100;
        spec.mute = false;
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        spec.sourceFps = info.fps;
        spec.vbr = true; // quality mode
        boolean originalSize = req.height == 0;
        boolean originalQuality = "Original".equals(req.quality)
            && req.bitrateKbps == 0;
        spec.remux = req.remux();
        int side = originalSize
            ? Logic.shortSide(info.width, info.height)
            : req.height;
        if (req.bitrateKbps > 0) {
            spec.videoBitrate = req.bitrateKbps * 1000;
        } else if (originalQuality && info.bitrate > 0) {
            int audioBps = info.audioCodec != null
                ? Math.max(64_000, req.audioKbps * 1000) : 0;
            spec.videoBitrate = Math.max(
                Logic.MIN_VIDEO_BITRATE, info.bitrate - audioBps);
        } else {
            spec.videoBitrate = Logic.codecSuggestedBitrate(
                side > 0 ? side : 1080,
                info.fps > 0 ? info.fps : 30, req.codecCode,
                originalQuality ? "High" : req.quality);
        }
        if (!originalSize) {
            int[] size = Logic.encodeSize(info.width,
                info.height, req.height);
            spec.capShortSide = req.height;
            spec.targetWidth = size[0];
            spec.targetHeight = size[1];
        }
        if (spec.remux) {
            spec.trimStartMs = 0;
            spec.trimEndMs = info.durationMs;
        }
        long est = Logic.codecEstimateBytes(spec.remux,
            info.sizeBytes, spec.videoBitrate,
            spec.audioBitrate, info.durationMs,
            info.audioCodec != null);
        spec.expectedOutputBytes = Math.max(0, est);
        spec.resultNote = resultNote(req);
        return spec;
    }

    /** Plain result note: what was chosen and what changed. */
    public static String resultNote(Request req) {
        Store.VideoInfo info = req.info;
        StringBuilder sb = new StringBuilder();
        sb.append("Converted to ")
            .append(Logic.codecTargetName(req.codecCode))
            .append(" MP4. ");
        if (req.remux()) {
            sb.append("Copy, no quality loss. ");
        } else if (Logic.audioNeedsTranscode(info.audioCodec)) {
            sb.append("Sound converted from ")
                .append(Logic.audioCodecLabel(info.audioCodec))
                .append(" to AAC. ");
        }
        if (info.hdr && !req.remux()) {
            sb.append(req.hdrKeep && req.codecCode != 0
                ? "HDR kept when this phone could edit HDR. "
                : "HDR tone-mapped to standard colour. ");
        }
        if (req.tenBit() && req.codecCode == 0
                && !req.remux()) {
            sb.append("10-bit source saved as 8-bit H.264. ");
        }
        if (info.audioTracks > 1 || info.subtitleTracks > 0) {
            sb.append("Extra audio or subtitle tracks were "
                + "not kept. ");
        }
        return sb.toString().trim();
    }

    /** Source info card line, real facts only. */
    public static String sourceInfoLine(Store.VideoInfo info,
            SourceProbe probe) {
        if (info == null) return "No video loaded.";
        StringBuilder sb = new StringBuilder();
        sb.append(Logic.codecLabel(info.codec));
        if (probe != null && probe.tenBit) sb.append(" 10-bit");
        if (info.width > 0 && info.height > 0) {
            sb.append(" · ").append(info.width).append('x')
                .append(info.height);
        }
        if (info.fps > 0) {
            sb.append(" · ").append(info.fps).append(" fps");
        }
        if (info.bitrate > 0) {
            sb.append(" · about ")
                .append(info.bitrate / 1000).append(" kbps");
        }
        sb.append(" · ").append(Logic.formatBytes(info.sizeBytes));
        sb.append(" · ")
            .append(Logic.formatDuration(info.durationMs));
        if (info.hdr) sb.append(" · HDR");
        sb.append(" · ").append(info.audioCodec == null
            ? "no audio"
            : Logic.audioCodecLabel(info.audioCodec)
                + " audio");
        return sb.toString();
    }

    @Override public Output run(Request input,
            Progress progress) throws Exception {
        if (input == null || input.info == null) {
            throw new Exception("No video loaded.");
        }
        String err = input.error();
        if (err != null) throw new Exception(err);
        if (input.output == null) {
            throw new Exception("Output file is not ready.");
        }
        if (progress != null && progress.isCancelled()) {
            throw new Exception("Cancelled");
        }
        Engine.JobSpec spec = specFor(input);
        if (spec.remux) {
            engine.runStreamCopy(input.info.uri, 0,
                input.info.durationMs, input.output,
                pct -> {
                    if (progress != null) {
                        progress.onProgress(pct, "Copying");
                    }
                }, true);
        } else {
            engine.run(spec, input.output, pct -> {
                if (progress != null) {
                    progress.onProgress(pct, "Converting");
                }
            });
        }
        return new Output(input.output, spec.remux,
            resultNote(input));
    }

    @Override public void cancel() { engine.cancel(); }

    @Override public Verification verify(Request input,
            Output output) {
        long bytes = output != null && output.file != null
            ? output.file.length() : 0;
        return new Verification(bytes > 0, bytes, null,
            bytes > 0 ? output.note
                : "Converted file was empty.");
    }
}
