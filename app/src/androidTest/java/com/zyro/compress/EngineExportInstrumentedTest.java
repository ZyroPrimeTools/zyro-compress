package com.zyro.compress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.view.Surface;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;

/** Real Media3 encode smoke tests on an Android emulator/device. */
@RunWith(AndroidJUnit4.class)
public final class EngineExportInstrumentedTest {

    @Test(timeout = 180_000)
    public void transcodesWithDefaultDecoder() throws Exception {
        transcode(false);
    }

    @Test(timeout = 180_000)
    public void transcodesWithStrictSoftwareDecoder() throws Exception {
        transcode(true);
    }

    private static void transcode(boolean softwareDecoder) throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File input = resolveInput(context);
        assertTrue("CI sample video missing: " + input, input.isFile());
        assertTrue("CI sample video is empty", input.length() > 0);

        // CI #320 evidence: the emulator H.264 encoder rejects
        // 160x120 outright (ERROR_CODE_ENCODING_FORMAT_
        // UNSUPPORTED), below its supported minimum. Probe the
        // real AVC encoders and transcode to the largest
        // candidate size they actually support, never a size
        // guessed in the test.
        int[] target = supportedTargetSize();
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = Uri.fromFile(input);
        spec.sourceWidth = 320;
        spec.sourceHeight = 240;
        spec.targetWidth = target[0];
        spec.targetHeight = target[1];
        spec.videoBitrate = 300_000;
        spec.audioBitrate = 96_000;
        spec.h265 = false;
        spec.frameRate = 30;
        spec.softwareDecoder = softwareDecoder;

        File output = new File(context.getCacheDir(),
            "zyro-ci-output-" + (softwareDecoder ? "software" : "default") + ".mp4");
        Engine engine = new Engine(context);
        try {
            engine.run(spec, output, null);
        } catch (Exception e) {
            engine.cancel();
            throw e;
        }

        assertTrue("Encoder did not create an output file", output.isFile());
        assertTrue("Encoded output is empty", output.length() > 0);

        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        try {
            metadata.setDataSource(output.getAbsolutePath());
            assertEquals(String.valueOf(target[0]),
                metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            assertEquals(String.valueOf(target[1]),
                metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String duration = metadata.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION);
            assertTrue("Encoded output has no duration",
                duration != null && Long.parseLong(duration) > 0);
        } finally {
            metadata.release();
            //noinspection ResultOfMethodCallIgnored
            output.delete();
        }
    }

    /** Largest candidate the device's AVC encoders support. */
    private static int[] supportedTargetSize() {
        int[][] candidates = {
            {320, 240}, {288, 216}, {256, 192},
            {240, 176}, {192, 144}, {176, 144}};
        java.util.List<MediaCodecInfo.VideoCapabilities> caps =
            new java.util.ArrayList<>();
        for (MediaCodecInfo info : new android.media.MediaCodecList(
                android.media.MediaCodecList.REGULAR_CODECS)
                .getCodecInfos()) {
            if (!info.isEncoder()) continue;
            for (String type : info.getSupportedTypes()) {
                if (MediaFormat.MIMETYPE_VIDEO_AVC.equals(type)) {
                    MediaCodecInfo.VideoCapabilities vc = info
                        .getCapabilitiesForType(type)
                        .getVideoCapabilities();
                    if (vc != null) caps.add(vc);
                }
            }
        }
        assertTrue("No AVC encoder on this device", !caps.isEmpty());
        // Diagnostic: which encoders/modes this device declares,
        // so a format-unsupported failure is self-explaining.
        for (MediaCodecInfo info : new android.media.MediaCodecList(
                android.media.MediaCodecList.REGULAR_CODECS)
                .getCodecInfos()) {
            if (!info.isEncoder()) continue;
            for (String type : info.getSupportedTypes()) {
                if (!MediaFormat.MIMETYPE_VIDEO_AVC.equals(type)) {
                    continue;
                }
                MediaCodecInfo.EncoderCapabilities ec = info
                    .getCapabilitiesForType(type)
                    .getEncoderCapabilities();
                android.util.Log.i("ZyroEngineTest",
                    "AVC encoder " + info.getName()
                    + " CBR=" + (ec != null && ec
                        .isBitrateModeSupported(MediaCodecInfo
                            .EncoderCapabilities.BITRATE_MODE_CBR))
                    + " VBR=" + (ec != null && ec
                        .isBitrateModeSupported(MediaCodecInfo
                            .EncoderCapabilities.BITRATE_MODE_VBR)));
            }
        }
        // Prefer a size every AVC encoder supports, so whichever
        // encoder Media3 picks can encode it.
        for (int[] c : candidates) {
            boolean all = true;
            for (MediaCodecInfo.VideoCapabilities vc : caps) {
                if (!vc.isSizeSupported(c[0], c[1])) all = false;
            }
            if (all) return c;
        }
        for (int[] c : candidates) {
            for (MediaCodecInfo.VideoCapabilities vc : caps) {
                if (vc.isSizeSupported(c[0], c[1])) return c;
            }
        }
        throw new AssertionError(
            "No candidate size supported by any AVC encoder");
    }

    /**
     * Input resolution order, most reliable first in practice:
     * 1. A sample already staged in the app external cache.
     * 2. A sample pushed by CI to /data/local/tmp, copied into cache
     *    (scoped storage blocks shell staging into /sdcard/Android/data).
     * 3. A sample generated on-device with MediaCodec + MediaMuxer,
     *    so the test never depends on external staging at all.
     */
    private static File resolveInput(Context context) throws Exception {
        File externalCache = context.getExternalCacheDir();
        assertNotNull("External cache directory unavailable", externalCache);
        File staged = new File(externalCache, "zyro-ci-input.mp4");
        if (staged.isFile() && staged.length() > 0) {
            return staged;
        }
        File cacheInput = new File(context.getCacheDir(), "zyro-ci-input.mp4");
        File tmp = new File("/data/local/tmp/zyro-ci-input.mp4");
        if (tmp.isFile() && tmp.length() > 0) {
            try {
                copy(tmp, cacheInput);
                if (cacheInput.length() > 0) {
                    return cacheInput;
                }
            } catch (Exception ignored) {
                // Fall through to on-device generation.
            }
        }
        generateSample(cacheInput);
        return cacheInput;
    }

    private static void copy(File from, File to) throws Exception {
        try (InputStream in = new FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }

    /** Generates a 320x240, 30fps, 3s H.264 sample with moving content. */
    private static void generateSample(File output) throws Exception {
        int width = 320;
        int height = 240;
        int fps = 30;
        int frames = fps * 3;
        MediaFormat format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, 600_000);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);

        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        MediaMuxer muxer = null;
        Surface surface = null;
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            surface = codec.createInputSurface();
            codec.start();
            muxer = new MediaMuxer(output.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int track = -1;
            boolean muxerStarted = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            Paint paint = new Paint();
            for (int frame = 0; frame < frames; frame++) {
                Canvas canvas = surface.lockCanvas(null);
                try {
                    canvas.drawColor(Color.rgb(20, 24, 60));
                    paint.setColor(Color.rgb(90 + frame * 2 % 160, 140, 255));
                    float x = (frame * 4) % width;
                    canvas.drawRect(x, 60, x + 80, 180, paint);
                    paint.setColor(Color.WHITE);
                    paint.setTextSize(28);
                    canvas.drawText("Zyro CI " + frame, 16, 40, paint);
                } finally {
                    surface.unlockCanvasAndPost(canvas);
                }
                long ptsUs = frame * 1_000_000L / fps;
                track = drain(codec, muxer, info, track, ptsUs, false);
                if (track >= 0 && !muxerStarted) {
                    muxerStarted = true;
                }
                Thread.sleep(1000L / fps);
            }
            codec.signalEndOfInputStream();
            drain(codec, muxer, info, track, 0, true);
        } finally {
            if (surface != null) {
                surface.release();
            }
            try {
                codec.stop();
            } catch (Exception ignored) {
            }
            codec.release();
            if (muxer != null) {
                try {
                    muxer.stop();
                } catch (Exception ignored) {
                }
                muxer.release();
            }
        }
    }

    private static int drain(MediaCodec codec, MediaMuxer muxer,
                             MediaCodec.BufferInfo info, int track,
                             long ptsUs, boolean endOfStream) {
        while (true) {
            int index = codec.dequeueOutputBuffer(info, endOfStream ? 10_000 : 0);
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.getOutputFormat());
                muxer.start();
            } else if (index >= 0) {
                ByteBuffer buffer = codec.getOutputBuffer(index);
                if (buffer != null && info.size > 0 && track >= 0) {
                    buffer.position(info.offset);
                    buffer.limit(info.offset + info.size);
                    if (info.presentationTimeUs == 0 && ptsUs > 0) {
                        info.presentationTimeUs = ptsUs;
                    }
                    muxer.writeSampleData(track, buffer, info);
                }
                codec.releaseOutputBuffer(index, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    return track;
                }
            } else {
                return track;
            }
        }
    }
}
