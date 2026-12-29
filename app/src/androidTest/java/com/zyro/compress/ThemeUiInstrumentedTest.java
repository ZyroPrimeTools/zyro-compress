package com.zyro.compress;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Captures Home, Compress and Settings in both explicit app themes.
 *
 * Screenshots are written through MediaStore into Download/theme-qa.
 * Scoped storage blocks adb from pulling Android/data/<package>, but
 * Download is adb-readable, so CI collects the PNGs from there:
 *   adb pull /sdcard/Download/theme-qa/. build/theme-qa/
 */
@RunWith(AndroidJUnit4.class)
public final class ThemeUiInstrumentedTest {
    private static final String RELATIVE_PATH =
        Environment.DIRECTORY_DOWNLOADS + "/theme-qa";

    @Test(timeout = 90_000)
    public void capturesLightAndDarkScreensForVisualReview() throws Exception {
        assertTrue("MediaStore Downloads needs API 29+, device is "
            + Build.VERSION.SDK_INT, Build.VERSION.SDK_INT >= 29);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences(
            "zyro_compress", Context.MODE_PRIVATE);
        String originalTheme = prefs.getString("theme", "Auto");
        ContentResolver resolver = context.getContentResolver();
        deletePreviousScreenshots(resolver);
        Log.i("ZyroThemeQA", "Screenshot output: MediaStore " + RELATIVE_PATH);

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
                        String name = theme.toLowerCase(java.util.Locale.ROOT) + "-"
                            + tab.toLowerCase(java.util.Locale.ROOT) + ".png";
                        try {
                            writeScreenshot(resolver, name, image);
                        } finally {
                            image.recycle();
                        }
                    }
                }
            }
            int count = countScreenshots(resolver);
            Log.i("ZyroThemeQA", "Screenshot count=" + count
                + " path=" + RELATIVE_PATH);
            assertTrue("Expected exactly six theme screenshots, found "
                + count, count == 6);
        } finally {
            prefs.edit().putString("theme", originalTheme).commit();
        }
    }

    private static void writeScreenshot(ContentResolver resolver, String name,
                                        Bitmap image) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
        values.put(MediaStore.Downloads.MIME_TYPE, "image/png");
        values.put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_PATH);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        assertNotNull("MediaStore insert failed: " + name, uri);
        long bytes;
        try (OutputStream stream = resolver.openOutputStream(uri)) {
            assertNotNull("MediaStore stream failed: " + name, stream);
            assertTrue("Screenshot write failed: " + name,
                image.compress(Bitmap.CompressFormat.PNG, 100, stream));
            stream.flush();
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.Downloads.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
        try (Cursor cursor = resolver.query(uri,
                new String[]{MediaStore.Downloads.SIZE}, null, null, null)) {
            assertTrue("Screenshot row missing: " + name,
                cursor != null && cursor.moveToFirst());
            bytes = cursor.getLong(0);
        }
        Log.i("ZyroThemeQA", "Wrote " + RELATIVE_PATH + "/" + name
            + " bytes=" + bytes);
        assertTrue("Screenshot is empty: " + name, bytes > 10_000);
    }

    private static void deletePreviousScreenshots(ContentResolver resolver) {
        try {
            int deleted = resolver.delete(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                MediaStore.Downloads.RELATIVE_PATH + "=?",
                new String[]{RELATIVE_PATH + "/"});
            Log.i("ZyroThemeQA", "Deleted previous screenshots=" + deleted);
        } catch (Exception e) {
            Log.w("ZyroThemeQA", "Previous screenshot cleanup skipped", e);
        }
    }

    private static int countScreenshots(ContentResolver resolver) {
        try (Cursor cursor = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Downloads._ID},
                MediaStore.Downloads.RELATIVE_PATH + "=?",
                new String[]{RELATIVE_PATH + "/"}, null)) {
            return cursor == null ? 0 : cursor.getCount();
        }
    }
}
