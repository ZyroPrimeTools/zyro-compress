package com.zyro.compress;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Captures Home, Compress and Settings in both explicit app themes. */
@RunWith(AndroidJUnit4.class)
public final class ThemeUiInstrumentedTest {
    @Test(timeout = 90_000)
    public void capturesLightAndDarkScreensForVisualReview() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences(
            "zyro_compress", Context.MODE_PRIVATE);
        String originalTheme = prefs.getString("theme", "Auto");
        // This API creates/resolves /Android/data/<package>/files/theme-qa,
        // the exact directory collected by verify.yml.
        File outputDir = context.getExternalFilesDir("theme-qa");
        assertNotNull("Theme screenshot directory unavailable", outputDir);
        boolean created = outputDir.isDirectory() || outputDir.mkdirs();
        Log.i("ZyroThemeQA", "Screenshot output directory: "
            + outputDir.getAbsolutePath() + " exists=" + outputDir.isDirectory()
            + " mkdirs=" + created);
        assertTrue("Could not create screenshot directory: "
            + outputDir.getAbsolutePath(), outputDir.isDirectory());

        try {
            for (String theme : new String[]{"Light", "Dark"}) {
                assertTrue("Could not set " + theme + " theme",
                    prefs.edit().putString("theme", theme).commit());
                try (ActivityScenario<MainActivity> scenario =
                         ActivityScenario.launch(MainActivity.class)) {
                    for (String tab : new String[]{"Home", "Compress", "Settings"}) {
                        CountDownLatch ready = new CountDownLatch(1);
                        scenario.onActivity(activity -> {
                            activity.showMain(tab, true);
                            ready.countDown();
                        });
                        assertTrue("Screen did not settle: " + theme + " / " + tab,
                            ready.await(8, TimeUnit.SECONDS));
                        InstrumentationRegistry.getInstrumentation()
                            .waitForIdleSync();
                        Thread.sleep(250);

                        Bitmap image = InstrumentationRegistry.getInstrumentation()
                            .getUiAutomation().takeScreenshot();
                        assertNotNull("Screenshot missing: " + theme + " / " + tab,
                            image);
                        File file = new File(outputDir,
                            theme.toLowerCase(java.util.Locale.ROOT) + "-"
                                + tab.toLowerCase(java.util.Locale.ROOT) + ".png");
                        try (FileOutputStream stream = new FileOutputStream(file)) {
                            assertTrue("Screenshot write failed: " + file,
                                image.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            stream.flush();
                        } finally {
                            image.recycle();
                        }
                        assertTrue("Screenshot is empty: " + file,
                            file.isFile() && file.length() > 10_000);
                    }
                }
            }
            File[] screenshots = outputDir.listFiles((dir, name) -> name.endsWith(".png"));
            assertNotNull("Could not list screenshot output directory", screenshots);
            Log.i("ZyroThemeQA", "Screenshot count=" + screenshots.length
                + " directory=" + outputDir.getAbsolutePath());
            assertTrue("Expected exactly six theme screenshots, found "
                + screenshots.length, screenshots.length == 6);
        } finally {
            prefs.edit().putString("theme", originalTheme).commit();
        }
    }
}
