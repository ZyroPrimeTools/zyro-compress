package com.zyro.compress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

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
        File externalCache = context.getExternalCacheDir();
        assertNotNull("External cache directory unavailable", externalCache);
        File input = new File(externalCache, "zyro-ci-input.mp4");
        assertTrue("CI sample video missing: " + input, input.isFile());
        assertTrue("CI sample video is empty", input.length() > 0);

        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = Uri.fromFile(input);
        spec.sourceWidth = 320;
        spec.sourceHeight = 240;
        spec.targetWidth = 160;
        spec.targetHeight = 120;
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
            assertEquals("160", metadata.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            assertEquals("120", metadata.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
        } finally {
            metadata.release();
            //noinspection ResultOfMethodCallIgnored
            output.delete();
        }
    }
}
