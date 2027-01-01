package com.zyro.compress;

import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Step 31 own engine: the ONE media repository behind the
 * Manager, every tool picker and the Output Folder.
 *
 * Before this, FileManager queried MediaStore itself with a
 * per-type cap (a bigger library simply lost its tail),
 * thumbnails lived only in a memory cache, nothing refreshed
 * when media changed outside the app, and delete/move/rename
 * of another app's file just failed on Android 11+ because
 * the system consent flow was never used.
 *
 * Now: paged queries (Logic.MEDIA_PAGE_SIZE rows a page,
 * DATE_MODIFIED DESC with _ID tiebreak so pages are stable,
 * read until a short page: no total cap, 10,000+ files),
 * live refresh through a ContentObserver, background
 * thumbnails with a bounded disk cache under the memory
 * cache, and the official Android 11+ consent intents
 * (MediaStore.createDeleteRequest / createWriteRequest,
 * developer.android.com shared-storage guide).
 *
 * Pure decisions (paging, access state, consent need) live
 * in Logic so run-tests.sh verifies them on the JVM.
 */
public final class MediaRepository {
    private MediaRepository() {}

    public static final int KIND_VIDEO = 1;
    public static final int KIND_AUDIO = 2;
    public static final int KIND_IMAGE = 3;

    /** One media row, exactly what Manager/picker render. */
    public static final class Row {
        public Uri uri;
        public long id;
        public String name;
        public long sizeBytes;
        public long durationMs;
        public long dateMs;
        public int width;
        public int height;
        public String bucket;
        public String relPath;
        public boolean audio;
        public boolean image;
    }

    /** Every external volume collection for one kind. */
    public static List<Uri> collections(Context ctx, int kind) {
        List<Uri> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                for (String volume : MediaStore
                        .getExternalVolumeNames(ctx)) {
                    out.add(kind == KIND_AUDIO
                        ? MediaStore.Audio.Media
                            .getContentUri(volume)
                        : kind == KIND_IMAGE
                        ? MediaStore.Images.Media
                            .getContentUri(volume)
                        : MediaStore.Video.Media
                            .getContentUri(volume));
                }
            } catch (Exception ignored) {}
        }
        if (out.isEmpty()) {
            out.add(kind == KIND_AUDIO
                ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                : kind == KIND_IMAGE
                ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        }
        return out;
    }

    /**
     * Load one kind completely, page by page. Background
     * thread only. Rows arrive through {@code sink} in
     * newest-first order, deduped across volumes (same file
     * on two volumes shows once). Returns rows delivered;
     * a SecurityException on one volume contributes nothing
     * from that volume and never hides the rest.
     */
    /** Step 04: honest load outcome for Smart Scan. */
    public static final class LoadResult {
        public int delivered;
        public boolean complete = true;
        public boolean cancelled;
    }

    public static int loadKind(Context ctx, int kind,
            Consumer<Row> sink) {
        return loadKindEx(ctx, kind, sink, null, null).delivered;
    }

    /** Paged load with cancel + progress (rows delivered so
     *  far, after each page). A failed volume marks the load
     *  incomplete instead of silently pretending. */
    public static LoadResult loadKindEx(Context ctx, int kind,
            Consumer<Row> sink,
            java.util.function.BooleanSupplier cancelled,
            java.util.function.IntConsumer progress) {
        LoadResult load = new LoadResult();
        boolean audio = kind == KIND_AUDIO;
        boolean image = kind == KIND_IMAGE;
        boolean rich = Build.VERSION.SDK_INT >= 29;
        List<String> cols = new ArrayList<>();
        cols.add(MediaStore.MediaColumns._ID);
        cols.add(MediaStore.MediaColumns.DISPLAY_NAME);
        cols.add(MediaStore.MediaColumns.SIZE);
        cols.add(MediaStore.MediaColumns.DATE_MODIFIED);
        cols.add(MediaStore.MediaColumns.DATE_ADDED);
        cols.add(MediaStore.MediaColumns.MIME_TYPE);
        if (!audio) {
            cols.add(MediaStore.MediaColumns.WIDTH);
            cols.add(MediaStore.MediaColumns.HEIGHT);
        }
        if (!image && (audio || rich)) cols.add("duration");
        if (audio) cols.add(MediaStore.Audio.Media.TITLE);
        if (rich) {
            cols.add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME);
            cols.add(MediaStore.MediaColumns.RELATIVE_PATH);
        } else {
            cols.add(MediaStore.MediaColumns.DATA);
        }
        String[] projection = cols.toArray(new String[0]);
        Set<String> seen = new HashSet<>();
        int delivered = 0;
        for (Uri collection : collections(ctx, kind)) {
            if (cancelled != null && cancelled.getAsBoolean()) {
                load.cancelled = true;
                load.complete = false;
                load.delivered = delivered;
                return load;
            }
            int page = 0;
            while (true) {
                int offset = Logic.mediaPageOffset(page);
                int rowsInPage = 0;
                try (Cursor c = queryPage(ctx, collection,
                        projection, offset,
                        Logic.MEDIA_PAGE_SIZE)) {
                    if (c == null) break;
                    int idI = c.getColumnIndex(
                        MediaStore.MediaColumns._ID);
                    int nameI = c.getColumnIndex(
                        MediaStore.MediaColumns.DISPLAY_NAME);
                    int sizeI = c.getColumnIndex(
                        MediaStore.MediaColumns.SIZE);
                    int modI = c.getColumnIndex(
                        MediaStore.MediaColumns.DATE_MODIFIED);
                    int addI = c.getColumnIndex(
                        MediaStore.MediaColumns.DATE_ADDED);
                    int durI = c.getColumnIndex("duration");
                    int widthI = c.getColumnIndex(
                        MediaStore.MediaColumns.WIDTH);
                    int heightI = c.getColumnIndex(
                        MediaStore.MediaColumns.HEIGHT);
                    int titleI = audio ? c.getColumnIndex(
                        MediaStore.Audio.Media.TITLE) : -1;
                    int bucketI = rich ? c.getColumnIndex(
                        MediaStore.MediaColumns
                            .BUCKET_DISPLAY_NAME) : -1;
                    int relI = rich ? c.getColumnIndex(
                        MediaStore.MediaColumns.RELATIVE_PATH)
                        : -1;
                    int dataI = rich ? -1 : c.getColumnIndex(
                        MediaStore.MediaColumns.DATA);
                    while (c.moveToNext()) {
                        if (cancelled != null
                                && cancelled.getAsBoolean()) {
                            load.cancelled = true;
                            load.complete = false;
                            load.delivered = delivered;
                            return load;
                        }
                        rowsInPage++;
                        long size = sizeI >= 0
                            ? c.getLong(sizeI) : 0;
                        if (size <= 0 || idI < 0) continue;
                        String name = nameI >= 0
                            ? c.getString(nameI) : null;
                        if ((name == null
                                || name.trim().isEmpty())
                                && titleI >= 0) {
                            name = c.getString(titleI);
                        }
                        if (name == null
                                || name.trim().isEmpty()) {
                            name = audio ? "Untitled audio"
                                : image ? "Untitled image"
                                : "Untitled video";
                        }
                        long duration = durI >= 0
                            ? Math.max(0, c.getLong(durI)) : 0;
                        String rel = relI >= 0
                            ? c.getString(relI) : null;
                        String bucket = bucketI >= 0
                            ? c.getString(bucketI) : null;
                        if (bucket == null
                                || bucket.trim().isEmpty()) {
                            bucket = bucketFromPath(rel);
                        }
                        if ((bucket == null
                                || bucket.trim().isEmpty())
                                && dataI >= 0) {
                            bucket = bucketFromData(
                                c.getString(dataI));
                            if (rel == null) {
                                rel = parentPath(
                                    c.getString(dataI));
                            }
                        }
                        if (bucket == null
                                || bucket.trim().isEmpty()) {
                            bucket = "Internal storage";
                        }
                        Uri uri = ContentUris.withAppendedId(
                            collection, c.getLong(idI));
                        String key = (audio ? "a|"
                            : image ? "i|" : "v|")
                            + Logic.scanDedupeKey(rel, name,
                                size, duration);
                        if (!seen.add(key)
                                || !seen.add("uri|" + uri)) {
                            continue;
                        }
                        Row row = new Row();
                        row.uri = uri;
                        row.id = c.getLong(idI);
                        row.name = name;
                        row.sizeBytes = size;
                        row.durationMs = duration;
                        long mod = modI >= 0
                            ? c.getLong(modI) : 0;
                        long add = addI >= 0
                            ? c.getLong(addI) : 0;
                        row.dateMs = Math.max(mod, add) * 1000L;
                        row.bucket = bucket;
                        row.relPath = rel;
                        row.audio = audio;
                        row.image = image;
                        row.width = widthI >= 0
                            ? Math.max(0, c.getInt(widthI)) : 0;
                        row.height = heightI >= 0
                            ? Math.max(0, c.getInt(heightI)) : 0;
                        sink.accept(row);
                        delivered++;
                    }
                } catch (SecurityException ignored) {
                    // Permission revoked mid-query: this volume
                    // contributes nothing; the state UI in the
                    // Manager explains access honestly.
                    load.complete = false;
                    break;
                } catch (Exception ignored) {
                    // One unreadable volume never hides the rest.
                    load.complete = false;
                    break;
                }
                if (progress != null) progress.accept(delivered);
                // Legacy fallback returns the whole volume
                // in one cursor: complete, never page again.
                if (rowsInPage > Logic.MEDIA_PAGE_SIZE) break;
                if (!Logic.mediaHasMore(rowsInPage)) break;
                page++;
            }
        }
        load.delivered = delivered;
        if (load.cancelled) load.complete = false;
        return load;
    }

    /** One page, stable order. API 30+ uses the official
     *  QUERY_ARG_LIMIT/OFFSET bundle; older versions use the
     *  sort-order LIMIT form the provider accepts. */
    private static Cursor queryPage(Context ctx, Uri collection,
            String[] projection, int offset, int limit) {
        try {
            return queryPageStrict(ctx, collection,
                projection, offset, limit);
        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            // Provider rejected paging: first page falls
            // back to the legacy unpaged query so the
            // volume never silently shows zero files.
            if (offset > 0) throw e;
            return ctx.getContentResolver().query(collection,
                projection, null, null,
                MediaStore.MediaColumns.DATE_MODIFIED
                    + " DESC, "
                    + MediaStore.MediaColumns._ID + " DESC");
        }
    }

    private static Cursor queryPageStrict(Context ctx,
            Uri collection, String[] projection, int offset,
            int limit) {
        if (Build.VERSION.SDK_INT >= 30) {
            Bundle args = new Bundle();
            args.putStringArray(
                android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                new String[]{
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns._ID});
            args.putInt(
                android.content.ContentResolver
                    .QUERY_ARG_SORT_DIRECTION,
                android.content.ContentResolver
                    .QUERY_SORT_DIRECTION_DESCENDING);
            args.putInt(
                android.content.ContentResolver.QUERY_ARG_LIMIT,
                limit);
            args.putInt(
                android.content.ContentResolver.QUERY_ARG_OFFSET,
                offset);
            return ctx.getContentResolver().query(collection,
                projection, args, null);
        }
        return ctx.getContentResolver().query(collection,
            projection, null, null,
            MediaStore.MediaColumns.DATE_MODIFIED + " DESC, "
                + MediaStore.MediaColumns._ID + " DESC LIMIT "
                + limit + " OFFSET " + offset);
    }

    private static String bucketFromPath(String rel) {
        if (rel == null) return null;
        String[] parts = rel.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (!parts[i].trim().isEmpty()) {
                return parts[i].trim();
            }
        }
        return null;
    }

    private static String parentPath(String data) {
        if (data == null) return null;
        File parent = new File(data).getParentFile();
        return parent == null ? null : parent.getPath();
    }

    private static String bucketFromData(String data) {
        String parent = parentPath(data);
        if (parent == null) return null;
        String name = new File(parent).getName();
        return name == null || name.isEmpty() ? null : name;
    }

    // ------------------------------------------------ live refresh

    /**
     * Watch video/audio/image collections; {@code onChanged}
     * runs on the main thread, debounced by the caller.
     * Unregister with the returned observer on detach so a
     * dead Manager never reloads.
     */
    public static ContentObserver observe(Context ctx,
            Runnable onChanged) {
        ContentObserver observer = new ContentObserver(
            new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange) {
                onChanged.run();
            }
            @Override public void onChange(boolean selfChange,
                    Uri uri) {
                onChanged.run();
            }
        };
        try {
            for (int kind : new int[]{KIND_VIDEO, KIND_AUDIO,
                    KIND_IMAGE}) {
                for (Uri collection : collections(ctx, kind)) {
                    ctx.getContentResolver()
                        .registerContentObserver(collection,
                            true, observer);
                }
            }
        } catch (Exception ignored) {}
        return observer;
    }

    public static void unobserve(Context ctx,
            ContentObserver observer) {
        if (observer == null) return;
        try {
            ctx.getContentResolver()
                .unregisterContentObserver(observer);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------ thumbnails

    private static int thumbWrites = 0;
    private static final long THUMB_DISK_MAX = 64L * 1024 * 1024;

    private static File thumbDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "manager-thumbs");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static File thumbFile(Context ctx, String key) {
        // SHA-256 name: a 32-bit hashCode collision would
        // show another file's thumbnail.
        try {
            byte[] digest = java.security.MessageDigest
                .getInstance("SHA-256").digest(
                    key.getBytes(java.nio.charset
                        .StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format(Locale.US,
                    "%02x", b));
            }
            return new File(thumbDir(ctx), hex + ".jpg");
        } catch (Exception e) {
            return new File(thumbDir(ctx),
                Integer.toHexString(key.hashCode()) + ".jpg");
        }
    }

    /** Disk-cached thumbnail, background thread only. The
     *  key carries size+date, so a changed file never shows
     *  a stale picture. */
    public static Bitmap thumbFromDisk(Context ctx, String key) {
        try {
            File f = thumbFile(ctx, key);
            if (!f.isFile() || f.length() <= 0) return null;
            Bitmap bmp = BitmapFactory.decodeFile(f.getPath());
            if (bmp != null) f.setLastModified(
                System.currentTimeMillis());
            return bmp;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    public static void thumbToDisk(Context ctx, String key,
            Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return;
        try {
            File f = thumbFile(ctx, key);
            // Atomic publish: concurrent writers never
            // interleave into one corrupt JPEG.
            File tmp = new File(f.getParentFile(),
                f.getName() + "." + Thread.currentThread()
                    .getId() + ".tmp");
            try (FileOutputStream out =
                    new FileOutputStream(tmp)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, out);
            }
            if (!tmp.renameTo(f)) tmp.delete();
            if (++thumbWrites % 50 == 0) pruneThumbs(ctx);
        } catch (Exception ignored) {}
    }

    /** Keep the disk cache bounded: oldest first out. */
    private static void pruneThumbs(Context ctx) {
        try {
            File[] files = thumbDir(ctx).listFiles();
            if (files == null) return;
            long total = 0;
            for (File f : files) total += f.length();
            if (total <= THUMB_DISK_MAX) return;
            java.util.Arrays.sort(files, (x, y) ->
                Long.compare(x.lastModified(),
                    y.lastModified()));
            for (File f : files) {
                if (total <= THUMB_DISK_MAX) break;
                long len = f.length();
                if (f.delete()) total -= len;
            }
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------ consent flow

    /** System delete-consent intent (Android 11+), or null
     *  below API 30 / empty list. On approval the system
     *  has already deleted the items; do not retry. */
    public static PendingIntent deleteRequest(Context ctx,
            List<Uri> uris) {
        if (!Logic.needsMediaConsentFlow(Build.VERSION.SDK_INT)
                || uris == null || uris.isEmpty()) {
            return null;
        }
        try {
            return MediaStore.createDeleteRequest(
                ctx.getContentResolver(), uris);
        } catch (Exception e) {
            return null;
        }
    }

    /** System write-consent intent for move/rename. */
    public static PendingIntent writeRequest(Context ctx,
            List<Uri> uris) {
        if (!Logic.needsMediaConsentFlow(Build.VERSION.SDK_INT)
                || uris == null || uris.isEmpty()) {
            return null;
        }
        try {
            return MediaStore.createWriteRequest(
                ctx.getContentResolver(), uris);
        } catch (Exception e) {
            return null;
        }
    }

    /** Direct delete attempt. True only when a row really
     *  went. Background thread for many files. */
    public static boolean tryDelete(Context ctx, Uri uri) {
        try {
            return ctx.getContentResolver()
                .delete(uri, null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static String kindWord(int kind) {
        return kind == KIND_AUDIO ? "audio"
            : kind == KIND_IMAGE ? "image" : "video";
    }

    public static String kindWord(boolean audio, boolean image) {
        return audio ? "audio" : image ? "image" : "video";
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US);
    }
}
