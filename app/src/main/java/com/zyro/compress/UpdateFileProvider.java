package com.zyro.compress;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves the downloaded update APK from the app cache to the system
 * installer. Only files inside cache/updates are exposed, read only.
 * (No androidx FileProvider dependency in this no-Gradle build.)
 */
public class UpdateFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.zyro.compress.updates";

    public static Uri uriFor(Context c, File apk) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(apk.getName())
                .build();
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")
                || !name.endsWith(".apk")) {
            throw new FileNotFoundException("Not an update file");
        }
        File dir = Updater.updateDir(getContext());
        File f = new File(dir, name);
        try {
            String dirPath = dir.getCanonicalPath();
            if (!f.getCanonicalPath().startsWith(dirPath
                    + File.separator)) {
                throw new FileNotFoundException("Not an update file");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException("Not an update file");
        }
        if (!f.isFile()) throw new FileNotFoundException(name);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri u, String[] p, String s,
                                  String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s,
                                String[] a) { return 0; }
}
