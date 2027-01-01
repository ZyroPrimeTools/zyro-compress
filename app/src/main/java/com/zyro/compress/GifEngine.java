package com.zyro.compress;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 23: GIF's own high-level engine.
 *
 * Real frames from the video, streamed one at a time
 * through our own GIF89a encoder (no AGPL encoder in a
 * closed app): palette sampled across the whole clip,
 * Smooth / Ordered / Off dithering, changed-pixels-only
 * transparency, per-frame delays whose total matches the
 * chosen range and speed, loop forever / once / repeat,
 * and an optional caption rendered into every frame.
 * Presets Small / Balanced / Sharp sit over the same
 * fps / width / colours controls. A target size is
 * exact-gated: measured attempts step smaller until the
 * file fits, and if even the smallest plan is over, the
 * job fails honestly with the smallest size stated and
 * nothing is saved. Queue, notification, SaveVerify,
 * result and Output Folder are the shared ones; 100%
 * only after the saved GIF is read back and measured.
 * Original never overwritten.
 */
public final class GifEngine
        implements ToolEngine<GifEngine.Request,
            GifEngine.Output> {

    public static final class Request {
        public final Store.VideoInfo info;
        public final long startMs;
        public final long endMs;
        public final int fps;
        public final int width;
        public final int colors;
        public final int ditherMode;
        public final long targetBytes;
        public final int loop;
        public final int speedTenths;
        public final String caption;
        public final File output; // temp file, queue saves it

        public Request(Store.VideoInfo info, long startMs,
                long endMs, int fps, int width, int colors,
                int ditherMode, long targetBytes, int loop,
                int speedTenths, String caption, File output) {
            this.info = info;
            this.startMs = Math.max(0, startMs);
            this.endMs = Math.max(this.startMs, endMs);
            this.fps = fps;
            this.width = width;
            this.colors = Logic.normalizeGifColors(colors);
            this.ditherMode =
                Logic.clampGifDitherMode(ditherMode);
            this.targetBytes = Math.max(0, targetBytes);
            this.loop = Logic.clampGifLoop(loop);
            this.speedTenths =
                Logic.clampGifSpeedTenths(speedTenths);
            this.caption = Logic.cleanGifCaption(caption);
            this.output = output;
        }

        /** Plan actually encoded first: target stepping is
         *  applied up front, then measured attempts follow. */
        public int[] plan() {
            if (targetBytes > 0 && info != null) {
                return Logic.gifPlanForTarget(targetBytes,
                    startMs, endMs, fps, width, colors,
                    ditherMode != Logic.GIF_DITHER_OFF,
                    info.width, info.height);
            }
            return new int[]{fps, width, colors};
        }

        public int[] outputSize() {
            int[] plan = plan();
            return info == null ? new int[]{plan[1], plan[1]}
                : Logic.gifOutputSize(info.width, info.height,
                    plan[1]);
        }

        public int frameCount() {
            return Logic.gifFrameTimesRange(startMs, endMs,
                plan()[0]).length;
        }

        public long estimateBytes() {
            int[] plan = plan();
            int[] size = outputSize();
            long est = Logic.gifEstimateBytes(size[0], size[1],
                frameCount(), plan[2],
                ditherMode != Logic.GIF_DITHER_OFF);
            // Caption text adds detail the estimate must not
            // hide.
            if (!caption.isEmpty()) est = est * 11 / 10;
            return est;
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick a video first.";
            }
            return Logic.gifPlanError(info.durationMs,
                startMs, endMs, fps);
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final int frames;
        public final int width;
        public final int height;
        public final int planFps;
        public final int planWidth;
        public final int planColors;
        public final long bytes;

        Output(File file, String note, int frames, int width,
                int height, int planFps, int planWidth,
                int planColors, long bytes) {
            this.file = file;
            this.note = note == null ? "" : note;
            this.frames = frames;
            this.width = width;
            this.height = height;
            this.planFps = planFps;
            this.planWidth = planWidth;
            this.planColors = planColors;
            this.bytes = bytes;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public GifEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "gif";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null
            : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.VIDEO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.VIDEO, info.sizeBytes,
            Math.max(0, input.endMs - input.startMs),
            info.width, info.height);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No video loaded.");
        }
        long est = input.estimateBytes();
        if (est <= 0) {
            return Estimate.unknown(
                "Size estimate unknown.");
        }
        return new Estimate(est, "About "
            + Logic.formatBytes(est)
            + " estimated (estimate).");
    }

    @Override public void cancel() {
        cancelled.set(true);
    }

    /** One retriever for the whole job: frames, palette
     *  samples and caption all read the same source. */
    private static final class Frames {
        final MediaMetadataRetriever retriever =
            new MediaMetadataRetriever();
        final Request request;
        final int width;
        final int height;
        final long[] times;
        int[] previousPixels;
        int repeatedFrames;

        Frames(Context context, Request request, int fps,
                int width, int height) throws Exception {
            this.request = request;
            this.width = width;
            this.height = height;
            this.times = Logic.gifFrameTimesRange(
                request.startMs, request.endMs, fps);
            retriever.setDataSource(context,
                request.info.uri);
        }

        int[] pixelsAt(long timeMs) {
            Bitmap frame = null;
            try {
                frame = retriever.getFrameAtTime(timeMs * 1000,
                    MediaMetadataRetriever.OPTION_CLOSEST);
            } catch (Exception ignored) {}
            if (frame == null) return null;
            Bitmap exact = frame;
            if (frame.getWidth() != width
                    || frame.getHeight() != height) {
                exact = Bitmap.createScaledBitmap(frame,
                    width, height, true);
            }
            if (!request.caption.isEmpty()) {
                Bitmap captioned = exact.copy(
                    Bitmap.Config.ARGB_8888, true);
                if (captioned != null) {
                    drawCaption(captioned, request.caption);
                    if (exact != frame) exact.recycle();
                    exact = captioned;
                }
            }
            int[] pixels = new int[width * height];
            exact.getPixels(pixels, 0, width, 0, 0,
                width, height);
            if (exact != frame) exact.recycle();
            frame.recycle();
            return pixels;
        }

        int[] frame(int index) {
            int[] pixels = pixelsAt(times[index]);
            if (pixels == null && index > 0) {
                pixels = pixelsAt(
                    Math.max(0, times[index] - 500));
            }
            if (pixels == null) {
                if (previousPixels == null) return null;
                // Hold the previous moment, counted and
                // stated, rather than failing the whole GIF
                // for one unreadable frame.
                repeatedFrames++;
                return previousPixels;
            }
            previousPixels = pixels;
            return pixels;
        }

        void release() {
            try { retriever.release(); }
            catch (Exception ignored) {}
        }
    }

    /** Bounded palette sample: at most about 8192 pixels
     *  retained per sampled frame, so 16 samples stay near
     *  half a megabyte even for a tall 640px GIF. */
    static int[] boundedSample(int[] pixels) {
        if (pixels == null || pixels.length <= 8192) {
            return pixels;
        }
        int step = (pixels.length + 8191) / 8192;
        int[] out = new int[(pixels.length + step - 1) / step];
        for (int i = 0, j = 0; i < pixels.length; i += step) {
            out[j++] = pixels[i];
        }
        return out;
    }

    /** Caption bar rendered into the frame: white bold text
     *  on a dark strip, sized to the frame, one line. The
     *  preview uses this same drawing, so what is seen is
     *  what saves. */
    static void drawCaption(Bitmap bitmap, String caption) {
        String clean = Logic.cleanGifCaption(caption);
        if (clean.isEmpty()) return;
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        float textSize = Math.max(12f,
            Math.min(w / 14f, h / 9f));
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xFFFFFFFF);
        text.setFakeBoldText(true);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(textSize);
        while (textSize > 6f
                && text.measureText(clean) > w * 0.92f) {
            textSize -= 1f;
            text.setTextSize(textSize);
        }
        float barHeight = textSize * 1.7f;
        Paint bar = new Paint();
        bar.setColor(0xB314161D);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawRect(0, h - barHeight, w, h, bar);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float baseline = h - barHeight / 2f
            - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(clean, w / 2f, baseline, text);
    }

    @Override public Output run(Request input,
            Progress progress) throws Exception {
        cancelled.set(false);
        String error = input == null ? "Pick a video first."
            : input.error();
        if (error != null) throw new Exception(error);
        int[] plan = input.plan();
        File best = null;
        long bestBytes = Long.MAX_VALUE;
        int[] bestPlan = plan;
        int repeated = 0;
        try {
            for (int attempt = 0; attempt < 16; attempt++) {
                if (cancelled.get()
                        || (progress != null
                            && progress.isCancelled())) {
                    throw new Exception("Cancelled");
                }
                File attemptFile = new File(
                    input.output.getParentFile(),
                    input.output.getName()
                        + ".attempt" + attempt);
                int[] size = Logic.gifOutputSize(
                    input.info.width, input.info.height,
                    plan[1]);
                Frames frames = new Frames(context, input,
                    plan[0], size[0], size[1]);
                try {
                    if (progress != null) {
                        progress.onProgress(
                            attempt == 0 ? 2 : 5,
                            attempt == 0
                                ? "Reading frames"
                                : "Over target, making "
                                    + "GIF smaller");
                    }
                    // Palette sampled across the clip first,
                    // so late colours are in the table.
                    int sampleCount = Math.min(
                        frames.times.length, 16);
                    List<int[]> samples = new ArrayList<>();
                    for (int s = 0; s < sampleCount; s++) {
                        if (cancelled.get()
                                || (progress != null
                                    && progress.isCancelled())) {
                            throw new Exception("Cancelled");
                        }
                        int index = sampleCount == 1 ? 0
                            : (int) Math.round(s
                                * (frames.times.length - 1.0)
                                / (sampleCount - 1));
                        int[] sample = frames.frame(index);
                        if (sample == null) {
                            throw new Exception(
                                "Frames could not be read "
                                    + "from this video.");
                        }
                        samples.add(boundedSample(sample));
                    }
                    int tableSize = Logic.normalizeGifColors(
                        plan[2]);
                    GifEncoder.Options options =
                        new GifEncoder.Options();
                    options.maxColors = plan[2];
                    options.ditherMode = input.ditherMode;
                    options.loop = input.loop;
                    options.delaysCs = Logic.gifDelaySequence(
                        frames.times.length, plan[0],
                        input.speedTenths);
                    options.palette =
                        GifEncoder.paletteFromSamples(samples,
                            frames.times.length > 1
                                ? tableSize - 1 : tableSize);
                    options.changedPixels = true;
                    frames.previousPixels = null;
                    frames.repeatedFrames = 0;
                    final int totalFrames =
                        frames.times.length;
                    try (FileOutputStream out =
                            new FileOutputStream(attemptFile)) {
                        GifEncoder.encode(out, size[0], size[1],
                            totalFrames, index -> {
                                if (cancelled.get()
                                        || (progress != null
                                            && progress
                                                .isCancelled())) {
                                    cancelled.set(true);
                                    return null;
                                }
                                int[] pixels =
                                    frames.frame(index);
                                if (progress != null) {
                                    progress.onProgress(
                                        5 + (index + 1) * 90
                                            / totalFrames,
                                        "Making GIF");
                                }
                                return pixels;
                            }, options);
                    }
                    repeated = frames.repeatedFrames;
                } finally {
                    frames.release();
                }
                long actual = attemptFile.length();
                if (actual <= 0) {
                    attemptFile.delete();
                    throw new Exception("GIF came out empty.");
                }
                if (actual < bestBytes) {
                    if (best != null) best.delete();
                    best = attemptFile;
                    bestBytes = actual;
                    bestPlan = plan;
                } else {
                    attemptFile.delete();
                }
                int decision = Logic.gifTargetDecision(
                    bestBytes, input.targetBytes,
                    Logic.gifSmallestPlan(plan[0], plan[1],
                        plan[2]));
                if (decision == 0) break;
                if (decision == 2) {
                    if (best != null) best.delete();
                    throw new Exception("Smallest GIF is "
                        + Logic.formatBytes(bestBytes)
                        + ", still over the "
                        + Logic.formatBytes(input.targetBytes)
                        + " target. Nothing was saved. "
                        + "Shorten the clip or raise the "
                        + "target.");
                }
                plan = Logic.gifNextSmallerPlan(plan[0],
                    plan[1], plan[2]);
            }
            if (best == null) {
                throw new Exception("GIF came out empty.");
            }
            if (input.targetBytes > 0
                    && bestBytes > input.targetBytes) {
                best.delete();
                throw new Exception("Smallest GIF is "
                    + Logic.formatBytes(bestBytes)
                    + ", still over the "
                    + Logic.formatBytes(input.targetBytes)
                    + " target. Nothing was saved. "
                    + "Shorten the clip or raise the "
                    + "target.");
            }
            if (input.output.exists()) input.output.delete();
            if (!best.renameTo(input.output)) {
                try (FileInputStream in =
                        new FileInputStream(best);
                     FileOutputStream out =
                        new FileOutputStream(input.output)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                best.delete();
            }
            int[] size = Logic.gifOutputSize(
                input.info.width, input.info.height,
                bestPlan[1]);
            int frames = Logic.gifFrameTimesRange(
                input.startMs, input.endMs, bestPlan[0]).length;
            StringBuilder note = new StringBuilder();
            note.append(frames).append(" frames · ")
                .append(Logic.formatDuration(
                    input.endMs - input.startMs))
                .append(" · ").append(size[0]).append("x")
                .append(size[1]).append(" · ")
                .append(Logic.gifPlanLabel(bestPlan[0],
                    size[0], bestPlan[2],
                    input.ditherMode
                        != Logic.GIF_DITHER_OFF))
                .append(" · ")
                .append(Logic.gifLoopLabel(input.loop))
                .append(" · ")
                .append(Logic.gifSpeedLabel(
                    input.speedTenths));
            if (!input.caption.isEmpty()) {
                note.append(" · caption \"")
                    .append(input.caption).append("\"");
            }
            if (input.targetBytes > 0) {
                note.append(" · inside ")
                    .append(Logic.formatBytes(
                        input.targetBytes))
                    .append(" target");
            }
            if (repeated > 0) {
                note.append(" · ").append(repeated)
                    .append(repeated == 1
                        ? " frame held" : " frames held")
                    .append(" (unreadable moment)");
            }
            note.append(" · Pictures/ZyroCompress");
            if (progress != null) {
                progress.onProgress(100, "GIF ready");
            }
            return new Output(input.output, note.toString(),
                frames, size[0], size[1], bestPlan[0],
                bestPlan[1], bestPlan[2],
                input.output.length());
        } catch (Exception e) {
            if (best != null) best.delete();
            if (cancelled.get()) {
                throw new Exception("Cancelled");
            }
            throw e;
        }
    }

    /** Preview GIF at up to 320px with the same timing,
     *  colours, loop, speed and caption as the plan. */
    public File preview(Request input, File output)
            throws Exception {
        int[] plan = input.plan();
        int previewWidth = Math.min(plan[1], 320);
        Request previewRequest = new Request(input.info,
            input.startMs, input.endMs, plan[0], previewWidth,
            plan[2], input.ditherMode, 0, input.loop,
            input.speedTenths, input.caption, output);
        run(previewRequest, null);
        return output;
    }

    @Override public Verification verify(Request input,
            Output output) throws Exception {
        if (output == null || output.file == null
                || !output.file.exists()
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "GIF came out empty.");
        }
        GifEncoder.Parsed parsed;
        try (FileInputStream in =
                new FileInputStream(output.file)) {
            parsed = GifEncoder.parse(in);
        }
        boolean ok = parsed.width == output.width
            && parsed.height == output.height
            && parsed.frames() == output.frames
            && parsed.loop == Logic.clampGifLoop(input.loop);
        Boolean pass = input.targetBytes > 0
            ? output.file.length() <= input.targetBytes
            : null;
        if (Boolean.FALSE.equals(pass)) ok = false;
        return new Verification(ok, output.file.length(),
            pass, ok ? output.note
                : "Saved GIF did not match the plan.");
    }
}
