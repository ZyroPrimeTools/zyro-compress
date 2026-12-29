package com.zyro.compress;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class Store {
    private Store() {}

    public static final class VideoInfo {
        public final Uri uri;
        public final String name;
        public final long sizeBytes;
        public final long durationMs;
        public final int width;
        public final int height;
        public final int bitrate;
        public final int fps;       // real source frame rate, 0 unknown
        public final String codec;  // real source codec mime, may be null
        public final String audioCodec; // real audio mime, may be null
        public final long dateModifiedMs;

        public VideoInfo(Uri uri, String name, long sizeBytes, long durationMs,
                         int width, int height, int bitrate) {
            this(uri, name, sizeBytes, durationMs, width, height,
                bitrate, 0, null, null, 0);
        }

        public VideoInfo(Uri uri, String name, long sizeBytes, long durationMs,
                         int width, int height, int bitrate, int fps,
                         String codec) {
            this(uri, name, sizeBytes, durationMs, width, height,
                bitrate, fps, codec, null, 0);
        }

        public VideoInfo(Uri uri, String name, long sizeBytes,
                         long durationMs, int width, int height,
                         int bitrate, int fps, String codec,
                         String audioCodec, long dateModifiedMs) {
            this.uri = uri; this.name = name; this.sizeBytes = sizeBytes;
            this.durationMs = durationMs; this.width = width;
            this.height = height; this.bitrate = bitrate;
            this.fps = fps; this.codec = codec;
            this.audioCodec = audioCodec;
            this.dateModifiedMs = dateModifiedMs;
        }

        public String resolutionLabel() {
            // Short side decides: a 1080x2400 portrait recording is
            // 1080p, not 4K.
            return Logic.resolutionLabel(width, height);
        }
    }

    public static final class HistoryEntry {
        public long id, timeMs, inputBytes, outputBytes;
        public String title, tool, outputUri, note;
        public Boolean pass;
    }

    public static final class Prefs {
        private final SharedPreferences sp;
        public Prefs(Context c) {
            sp = c.getSharedPreferences("zyro_compress", Context.MODE_PRIVATE);
        }
        public String theme() { return sp.getString("theme", "Auto"); }
        public void theme(String v) { sp.edit().putString("theme", v).apply(); }
        public String saveFolder() { return sp.getString("saveFolder", "Movies"); }
        public void saveFolder(String v) { sp.edit().putString("saveFolder", v).apply(); }
        public String namePattern() { return sp.getString("namePattern", "name_compressed"); }
        public void namePattern(String v) { sp.edit().putString("namePattern", v).apply(); }
        public boolean h265() { return sp.getBoolean("h265", true); }
        public void h265(boolean v) { sp.edit().putBoolean("h265", v).apply(); }
        public int height() { return sp.getInt("height", 0); }
        public void height(int v) { sp.edit().putInt("height", v).apply(); }
        public int fps() { return sp.getInt("fps", 0); }
        public void fps(int v) { sp.edit().putInt("fps", v).apply(); }
        public int audioKbps() { return sp.getInt("audioKbps", Logic.DEFAULT_AUDIO_KBPS); }
        public void audioKbps(int v) { sp.edit().putInt("audioKbps", v).apply(); }
        public boolean mute() { return sp.getBoolean("mute", false); }
        public void mute(boolean v) { sp.edit().putBoolean("mute", v).apply(); }
        public boolean haptics() { return sp.getBoolean("haptics", true); }
        public void haptics(boolean v) { sp.edit().putBoolean("haptics", v).apply(); }
        public boolean reduceMotion() { return sp.getBoolean("reduceMotion", false); }
        public void reduceMotion(boolean v) { sp.edit().putBoolean("reduceMotion", v).apply(); }
        // General (Compressor level)
        public boolean autoSave() { return sp.getBoolean("autoSave", true); }
        public void autoSave(boolean v) { sp.edit().putBoolean("autoSave", v).apply(); }
        public String units() { return sp.getString("units", "Auto"); }
        public void units(String v) { sp.edit().putString("units", v).apply(); }
        public boolean showBitrate() { return sp.getBoolean("showBitrate", false); }
        public void showBitrate(boolean v) { sp.edit().putBoolean("showBitrate", v).apply(); }
        public boolean showSavedHome() { return sp.getBoolean("showSavedHome", true); }
        public void showSavedHome(boolean v) { sp.edit().putBoolean("showSavedHome", v).apply(); }
        public boolean quickAutoStart() { return sp.getBoolean("quickAutoStart", false); }
        public void quickAutoStart(boolean v) { sp.edit().putBoolean("quickAutoStart", v).apply(); }
        public boolean showPresetTabs() { return sp.getBoolean("showPresetTabs", true); }
        public void showPresetTabs(boolean v) { sp.edit().putBoolean("showPresetTabs", v).apply(); }
        public String nameTokens() { return sp.getString("nameTokens", "name,compressed"); }
        public void nameTokens(String v) { sp.edit().putString("nameTokens", v).apply(); }
        public String namePrefix() { return sp.getString("namePrefix", ""); }
        public void namePrefix(String v) { sp.edit().putString("namePrefix", v).apply(); }
        public String nameSuffix() { return sp.getString("nameSuffix", ""); }
        public void nameSuffix(String v) { sp.edit().putString("nameSuffix", v).apply(); }
        // Video / audio defaults
        public int targetRatio() { return sp.getInt("targetRatio", 70); }
        public void targetRatio(int v) { sp.edit().putInt("targetRatio", v).apply(); }
        public int volumePercent() { return sp.getInt("volumePercent", 100); }
        public void volumePercent(int v) { sp.edit().putInt("volumePercent", v).apply(); }
        // Editable presets, stored encoded, newline separated
        public java.util.List<Logic.QualityPreset> qualityPresets() {
            String raw = sp.getString("qualityPresets", "");
            java.util.List<Logic.QualityPreset> out = new java.util.ArrayList<>();
            if (raw != null && !raw.isEmpty()) {
                for (String line : raw.split("\n")) {
                    Logic.QualityPreset q = Logic.QualityPreset.decode(line);
                    if (q != null) out.add(q);
                }
            }
            if (out.isEmpty()) {
                for (Logic.QualityPreset q : Logic.defaultQualityPresets()) out.add(q);
            }
            return out;
        }
        public void qualityPresets(java.util.List<Logic.QualityPreset> list) {
            StringBuilder sb = new StringBuilder();
            for (Logic.QualityPreset q : list) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(q.encode());
            }
            sp.edit().putString("qualityPresets", sb.toString()).apply();
        }
        public java.util.List<Logic.TargetPreset> targetPresets() {
            String raw = sp.getString("targetPresets", "");
            java.util.List<Logic.TargetPreset> out = new java.util.ArrayList<>();
            if (raw != null && !raw.isEmpty()) {
                for (String line : raw.split("\n")) {
                    Logic.TargetPreset t = Logic.TargetPreset.decode(line);
                    if (t != null) out.add(t);
                }
            }
            if (out.isEmpty()) {
                for (Logic.TargetPreset t : Logic.defaultTargetPresets()) out.add(t);
            }
            return out;
        }
        public void targetPresets(java.util.List<Logic.TargetPreset> list) {
            StringBuilder sb = new StringBuilder();
            for (Logic.TargetPreset t : list) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(t.encode());
            }
            sp.edit().putString("targetPresets", sb.toString()).apply();
        }
        public void resetSection(String section) {
            SharedPreferences.Editor e = sp.edit();
            switch (section) {
                case "general":
                    e.remove("autoSave").remove("saveFolder").remove("units")
                     .remove("showBitrate").remove("showSavedHome")
                     .remove("showPresetTabs").remove("nameTokens")
                     .remove("namePrefix").remove("nameSuffix")
                     .remove("namePattern");
                    break;
                case "presets":
                    e.remove("qualityPresets").remove("targetPresets");
                    break;
                case "video":
                    e.remove("h265").remove("height").remove("fps")
                     .remove("targetRatio");
                    break;
                case "audio":
                    e.remove("audioKbps").remove("mute").remove("volumePercent");
                    break;
                default:
                    break;
            }
            e.apply();
        }
        public void reset() { sp.edit().clear().apply(); }
    }

    public static VideoInfo videoInfo(Context context, Uri uri) {
        String name = "video.mp4";
        long size = 0;
        try (Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int si = c.getColumnIndex(OpenableColumns.SIZE);
                if (ni >= 0 && c.getString(ni) != null) name = c.getString(ni);
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
            }
        } catch (Exception ignored) {}
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            long duration = meta(r, MediaMetadataRetriever.METADATA_KEY_DURATION);
            int w = (int) meta(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            int h = (int) meta(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            int rot = (int) meta(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (rot == 90 || rot == 270) { int t = w; w = h; h = t; }
            long bitrate = meta(r, MediaMetadataRetriever.METADATA_KEY_BITRATE);
            if (size <= 0 && bitrate > 0) size = bitrate * duration / 8000;
            // Real frame rate and codec from the track itself, so
            // Smart Best and Quick stop guessing.
            int fps = 0;
            String codec = null;
            String audioCodec = null;
            android.media.MediaExtractor extractor =
                new android.media.MediaExtractor();
            try {
                extractor.setDataSource(context, uri, null);
                for (int i = 0; i < extractor.getTrackCount(); i++) {
                    android.media.MediaFormat format =
                        extractor.getTrackFormat(i);
                    String mime = format.getString(
                        android.media.MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("video/")
                            && codec == null) {
                        codec = mime;
                        if (format.containsKey(
                                android.media.MediaFormat.KEY_FRAME_RATE)) {
                            fps = format.getInteger(
                                android.media.MediaFormat.KEY_FRAME_RATE);
                        }
                    } else if (mime != null
                            && mime.startsWith("audio/")
                            && audioCodec == null) {
                        audioCodec = mime;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { extractor.release(); } catch (Exception ignored) {}
            }
            return new VideoInfo(uri, name, size, duration, w, h,
                (int) bitrate, fps, codec, audioCodec, 0);
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    private static long meta(MediaMetadataRetriever r, int key) {
        try {
            String v = r.extractMetadata(key);
            return v == null ? 0 : Long.parseLong(v);
        } catch (Exception e) { return 0; }
    }

    public static Bitmap thumbnail(Context context, Uri uri) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return context.getContentResolver()
                    .loadThumbnail(uri, new Size(640, 360), null);
            } catch (Exception ignored) {}
        }
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            return r.getFrameAtTime(1_000_000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    /** MediaStore collection that exists on this Android version.
     *  VOLUME_EXTERNAL_PRIMARY is API 29+; older versions use the
     *  classic external content URI. Referencing the constant is
     *  inlined by the compiler, but getContentUri(String) itself
     *  only exists from API 29, so it stays behind the guard. */
    private static Uri videoCollection() {
        if (Build.VERSION.SDK_INT >= 29) {
            return MediaStore.Video.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
    }

    private static Uri audioCollection() {
        if (Build.VERSION.SDK_INT >= 29) {
            return MediaStore.Audio.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
    }

    private static Uri imageCollection() {
        if (Build.VERSION.SDK_INT >= 29) {
            return MediaStore.Images.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
    }

    private static boolean copyFile(File from, OutputStream out)
            throws Exception {
        try (InputStream in = new FileInputStream(from)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        return true;
    }

    /** Android 7-9 save: real file in the public folder, then a
     *  MediaStore row so gallery apps see it. Needs
     *  WRITE_EXTERNAL_STORAGE (maxSdk 28 in the manifest). */
    private static Uri saveLegacy(Context context, File file,
                                  String displayName, String relativeDir,
                                  String mime, Uri collection) {
        try {
            File dir = new File(
                Environment.getExternalStoragePublicDirectory(
                    relativeDir.substring(0,
                        relativeDir.indexOf('/'))),
                relativeDir.substring(relativeDir.indexOf('/') + 1));
            if (!dir.exists() && !dir.mkdirs()) return null;
            File dest = new File(dir, displayName);
            int suffix = 1;
            String base = displayName;
            String ext = "";
            int dot = displayName.lastIndexOf('.');
            if (dot > 0) {
                base = displayName.substring(0, dot);
                ext = displayName.substring(dot);
            }
            while (dest.exists()) {
                dest = new File(dir, base + " (" + suffix++ + ")" + ext);
            }
            try (OutputStream out = new FileOutputStream(dest)) {
                copyFile(file, out);
            }
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                dest.getName());
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.DATA,
                dest.getAbsolutePath());
            values.put(MediaStore.MediaColumns.SIZE, dest.length());
            Uri uri = context.getContentResolver().insert(
                collection, values);
            if (uri == null) {
                // File is saved; ask the media scanner so it still
                // appears in gallery apps.
                android.media.MediaScannerConnection.scanFile(
                    context, new String[]{dest.getAbsolutePath()},
                    new String[]{mime}, null);
                return Uri.fromFile(dest);
            }
            return uri;
        } catch (Exception e) {
            return null;
        }
    }

    private static Uri saveModern(Context context, File file,
                                  String displayName, String relative,
                                  String mime, Uri collection) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relative);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = context.getContentResolver().insert(collection, values);
        if (uri == null) return null;
        try (OutputStream out =
                 context.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new Exception("no stream");
            copyFile(file, out);
        } catch (Exception e) {
            try { context.getContentResolver().delete(uri, null, null); }
            catch (Exception ignored) {}
            return null;
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        context.getContentResolver().update(uri, values, null, null);
        return uri;
    }

    /** Copy a finished temp file into shared storage. Returns its Uri. */
    public static Uri saveToGallery(Context context, File file, String displayName,
                                    String folder, boolean audio) {
        String relative;
        if (audio) relative = Environment.DIRECTORY_MUSIC + "/ZyroCompress";
        else if ("DCIM".equals(folder)) relative = Environment.DIRECTORY_DCIM + "/ZyroCompress";
        else if ("Download".equals(folder)) relative = Environment.DIRECTORY_DOWNLOADS + "/ZyroCompress";
        else relative = Environment.DIRECTORY_MOVIES + "/ZyroCompress";
        Uri collection = audio ? audioCollection() : videoCollection();
        String mime = audio ? "audio/mp4" : "video/mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            return saveModern(context, file, displayName, relative,
                mime, collection);
        }
        return saveLegacy(context, file, displayName, relative, mime,
            collection);
    }

    /** Save a GIF into Pictures/ZyroCompress. */
    public static Uri saveGifToGallery(Context context, File file,
                                       String displayName) {
        String relative = Environment.DIRECTORY_PICTURES + "/ZyroCompress";
        if (Build.VERSION.SDK_INT >= 29) {
            return saveModern(context, file, displayName, relative,
                "image/gif", imageCollection());
        }
        return saveLegacy(context, file, displayName, relative,
            "image/gif", imageCollection());
    }

    /** One frame at a time position, scaled to fit maxWidth. */
    public static Bitmap frameAt(Context context, Uri uri, long timeMs,
                                 int maxWidth) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            Bitmap frame = r.getFrameAtTime(timeMs * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) return null;
            if (frame.getWidth() > maxWidth) {
                int h = Math.max(2, Math.round(
                    frame.getHeight() * (float) maxWidth / frame.getWidth()));
                Bitmap scaled = Bitmap.createScaledBitmap(
                    frame, maxWidth, h, true);
                if (scaled != frame) frame.recycle();
                return scaled;
            }
            return frame;
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    /** Copy an untouched original (already under the limit) to gallery. */
    public static Uri copyOriginalToGallery(Context context, Uri source,
                                            String displayName, String folder) {
        File tmp = new File(context.getCacheDir(),
            "copy_" + System.currentTimeMillis() + ".mp4");
        try (InputStream in = context.getContentResolver().openInputStream(source);
             OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) return null;
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Exception e) {
            return null;
        }
        Uri uri = saveToGallery(context, tmp, displayName, folder, false);
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        return uri;
    }

    /** Result of a full Smart Scan: every video found, honest
     *  totals, and whether the scan finished or was cancelled.
     *  An incomplete scan is never reported as complete. */
    public static final class ScanResult {
        public final List<VideoInfo> videos = new ArrayList<>();
        public long totalBytes = 0;
        public boolean complete = false;
        public boolean cancelled = false;
    }

    /** Every video on every external volume, biggest first.
     *  No arbitrary ceiling: pagination is the cursor itself,
     *  rows stream in and the caller renders incrementally.
     *  Duplicate URIs across volumes are dropped, zero-size and
     *  deleted rows are skipped, and a cancelled scan says so. */
    public static ScanResult scanAllVideos(Context context,
            java.util.concurrent.atomic.AtomicBoolean cancelled) {
        ScanResult result = new ScanResult();
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean volumeFailed = false;
        List<Uri> collections = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                for (String volume :
                        MediaStore.getExternalVolumeNames(context)) {
                    collections.add(MediaStore.Video.Media
                        .getContentUri(volume));
                }
            } catch (Exception ignored) {}
            if (collections.isEmpty()) collections.add(videoCollection());
        } else {
            collections.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        }
        // DURATION / WIDTH / HEIGHT columns exist from API 29 in
        // MediaStore.Video; older versions get 0 and the setup
        // screen reads real values from the file itself.
        boolean rich = Build.VERSION.SDK_INT >= 29;
        String[] projection = rich
            ? new String[]{
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_MODIFIED}
            : new String[]{
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED};
        for (Uri collection : collections) {
            if (cancelled != null && cancelled.get()) {
                result.cancelled = true;
                return result;
            }
            try (Cursor c = context.getContentResolver().query(
                    collection, projection, null, null,
                    MediaStore.Video.Media.SIZE + " DESC")) {
                if (c == null) { volumeFailed = true; continue; }
                int idI = c.getColumnIndexOrThrow(
                    MediaStore.Video.Media._ID);
                int nameI = c.getColumnIndexOrThrow(
                    MediaStore.Video.Media.DISPLAY_NAME);
                int sizeI = c.getColumnIndexOrThrow(
                    MediaStore.Video.Media.SIZE);
                int durI = rich ? c.getColumnIndex(
                    MediaStore.Video.Media.DURATION) : -1;
                int wI = rich ? c.getColumnIndex(
                    MediaStore.Video.Media.WIDTH) : -1;
                int hI = rich ? c.getColumnIndex(
                    MediaStore.Video.Media.HEIGHT) : -1;
                int dateI = c.getColumnIndex(
                    MediaStore.Video.Media.DATE_MODIFIED);
                while (c.moveToNext()) {
                    if (cancelled != null && cancelled.get()) {
                        result.cancelled = true;
                        return result;
                    }
                    long size = c.getLong(sizeI);
                    if (size <= 0) continue;
                    Uri uri = ContentUris.withAppendedId(
                        collection, c.getLong(idI));
                    if (!seen.add(uri.toString())) continue;
                    String name = c.getString(nameI);
                    result.videos.add(new VideoInfo(uri,
                        name == null ? "video.mp4" : name, size,
                        durI >= 0 ? c.getLong(durI) : 0,
                        wI >= 0 ? c.getInt(wI) : 0,
                        hI >= 0 ? c.getInt(hI) : 0, 0, 0, null, null,
                        dateI >= 0 ? c.getLong(dateI) * 1000L : 0));
                    result.totalBytes += size;
                }
            } catch (Exception ignored) {
                // One unreadable volume must not hide the others,
                // but the scan is then not complete.
                volumeFailed = true;
                continue;
            }
        }
        result.videos.sort((x, y) ->
            Long.compare(y.sizeBytes, x.sizeBytes));
        result.complete = !result.cancelled && !volumeFailed;
        return result;
    }

    /** Kept for compatibility; limit <= 0 means no ceiling. */
    public static List<VideoInfo> scanLargeVideos(Context context, int limit) {
        ScanResult r = scanAllVideos(context, null);
        if (limit > 0 && r.videos.size() > limit) {
            return new ArrayList<>(r.videos.subList(0, limit));
        }
        return r.videos;
    }

    public static List<HistoryEntry> loadHistory(Context context) {
        SharedPreferences sp = context.getSharedPreferences(
            "zyro_history", Context.MODE_PRIVATE);
        String raw = sp.getString("entries", "[]");
        List<HistoryEntry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                HistoryEntry e = new HistoryEntry();
                e.id = o.optLong("id");
                e.timeMs = o.optLong("time");
                e.title = o.optString("title");
                e.tool = o.optString("tool");
                e.inputBytes = o.optLong("in");
                e.outputBytes = o.optLong("out");
                e.outputUri = o.optString("uri");
                e.pass = o.has("pass") && !o.isNull("pass")
                    ? o.optBoolean("pass") : null;
                e.note = o.optString("note");
                list.add(e);
            }
        } catch (Exception ignored) {}
        return list;
    }

    public static void saveHistory(Context context, List<HistoryEntry> entries) {
        JSONArray arr = new JSONArray();
        int count = 0;
        for (HistoryEntry e : entries) {
            if (++count > 200) break;
            JSONObject o = new JSONObject();
            try {
                o.put("id", e.id); o.put("time", e.timeMs);
                o.put("title", e.title); o.put("tool", e.tool);
                o.put("in", e.inputBytes); o.put("out", e.outputBytes);
                o.put("uri", e.outputUri);
                if (e.pass != null) o.put("pass", e.pass.booleanValue());
                o.put("note", e.note);
            } catch (Exception ignored) {}
            arr.put(o);
        }
        context.getSharedPreferences("zyro_history", Context.MODE_PRIVATE)
            .edit().putString("entries", arr.toString()).apply();
    }
}
