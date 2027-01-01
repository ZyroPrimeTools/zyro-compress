package com.zyro.compress;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
        // Step 01 probe truth: rotation degrees, HDR (PQ/HLG),
        // real audio/subtitle track counts. 0/false when unknown.
        public final int rotation;
        public final boolean hdr;
        public final int audioTracks;
        public final int subtitleTracks;
        // Tool 01 A1: probed first audio track bitrate, 0 unknown.
        public final int audioBitrate;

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
            this(uri, name, sizeBytes, durationMs, width, height,
                bitrate, fps, codec, audioCodec, dateModifiedMs,
                0, false, audioCodec != null ? 1 : 0, 0);
        }

        public VideoInfo(Uri uri, String name, long sizeBytes,
                         long durationMs, int width, int height,
                         int bitrate, int fps, String codec,
                         String audioCodec, long dateModifiedMs,
                         int rotation, boolean hdr,
                         int audioTracks, int subtitleTracks) {
            this.uri = uri; this.name = name; this.sizeBytes = sizeBytes;
            this.durationMs = durationMs; this.width = width;
            this.height = height; this.bitrate = bitrate;
            this.fps = fps; this.codec = codec;
            this.audioCodec = audioCodec;
            this.dateModifiedMs = dateModifiedMs;
            this.rotation = rotation;
            this.hdr = hdr;
            this.audioTracks = Math.max(0, audioTracks);
            this.subtitleTracks = Math.max(0, subtitleTracks);
            this.audioBitrate = 0;
        }

        public VideoInfo(Uri uri, String name, long sizeBytes,
                         long durationMs, int width, int height,
                         int bitrate, int fps, String codec,
                         String audioCodec, long dateModifiedMs,
                         int rotation, boolean hdr,
                         int audioTracks, int subtitleTracks,
                         int audioBitrate) {
            this.uri = uri; this.name = name; this.sizeBytes = sizeBytes;
            this.durationMs = durationMs; this.width = width;
            this.height = height; this.bitrate = bitrate;
            this.fps = fps; this.codec = codec;
            this.audioCodec = audioCodec;
            this.dateModifiedMs = dateModifiedMs;
            this.rotation = rotation;
            this.hdr = hdr;
            this.audioTracks = Math.max(0, audioTracks);
            this.subtitleTracks = Math.max(0, subtitleTracks);
            this.audioBitrate = Math.max(0, audioBitrate);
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
        public boolean h265() { return sp.getBoolean("h265", false); } // v1.11.9 fast default H.264; H.265 stays a choice + extreme auto
        public void h265(boolean v) { sp.edit().putBoolean("h265", v).apply(); }
        public int height() { return sp.getInt("height", 0); }
        public void height(int v) { sp.edit().putInt("height", v).apply(); }
        public int fps() { return sp.getInt("fps", 0); }
        public void fps(int v) { sp.edit().putInt("fps", v).apply(); }
        public int audioKbps() { return sp.getInt("audioKbps", Logic.DEFAULT_AUDIO_KBPS); }
        public void audioKbps(int v) { sp.edit().putInt("audioKbps", v).apply(); }
        public boolean haptics() { return sp.getBoolean("haptics", true); }
        public void haptics(boolean v) { sp.edit().putBoolean("haptics", v).apply(); }
        public boolean reduceMotion() { return sp.getBoolean("reduceMotion", false); }
        public void reduceMotion(boolean v) { sp.edit().putBoolean("reduceMotion", v).apply(); }
        public boolean autoSave() { return sp.getBoolean("autoSave", true); }
        public void autoSave(boolean v) { sp.edit().putBoolean("autoSave", v).apply(); }
        public boolean quickAutoStart() { return sp.getBoolean("quickAutoStart", false); }
        // Tool 1 editable target chips (decimal MB, csv) +
        // filename pattern. Defaults = owner frame chips.
        public int[] a1TargetMb() {
            int[] out = Logic.A1_TARGET_MB.clone();
            String raw = sp.getString("a1TargetMb", "");
            if (raw != null && !raw.isEmpty()) {
                String[] parts = raw.split(",");
                for (int i = 0; i < out.length
                        && i < parts.length; i++) {
                    out[i] = Logic.a1EditableTargetMb(
                        parts[i], out[i]);
                }
            }
            return out;
        }
        public void a1TargetMb(int[] values) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Logic.A1_TARGET_MB.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(Logic.a1EditableTargetMb(
                    values != null && i < values.length
                        ? String.valueOf(values[i]) : "",
                    Logic.A1_TARGET_MB[i]));
            }
            sp.edit().putString("a1TargetMb", sb.toString())
                .apply();
        }
        public String a1FilenamePattern() {
            return sp.getString("a1FilenamePattern",
                "{name}_compressed");
        }
        public void a1FilenamePattern(String v) {
            sp.edit().putString("a1FilenamePattern",
                v == null || v.trim().isEmpty()
                    ? "{name}_compressed" : v.trim()).apply();
        }
        public void quickAutoStart(boolean v) { sp.edit().putBoolean("quickAutoStart", v).apply(); }
        // Step 31: media permission was asked at least once.
        // Persisted so a permanently-denied state still offers
        // the Settings route after process death.
        public boolean mediaAsked() {
            return sp.getBoolean("mediaAsked", false);
        }
        public void mediaAsked(boolean v) {
            sp.edit().putBoolean("mediaAsked", v).apply();
        }
        public boolean crashReports() { return sp.getBoolean("crashReports", true); }
        public void crashReports(boolean v) { sp.edit().putBoolean("crashReports", v).apply(); }
        // Files Favourites (v1.14.18): media URIs, newline
        // joined, in the order they were favourited.
        public java.util.List<String> favouriteKeys() {
            return Logic.decodeFavourites(
                sp.getString("favouriteKeys", ""));
        }
        public void favouriteKeys(java.util.List<String> keys) {
            sp.edit().putString("favouriteKeys",
                Logic.encodeFavourites(keys)).apply();
        }
        public boolean isFavourite(String key) {
            return key != null && favouriteKeys().contains(key);
        }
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
            // Step 26: deleting every preset stays deleted,
            // same as target presets. Defaults only before
            // the store was ever written.
            if (out.isEmpty() && !sp.contains("qualityPresets")) {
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
            // Step 03: deleting every preset stays deleted.
            // Defaults only before the store was ever written.
            if (out.isEmpty() && !sp.contains("targetPresets")) {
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
        // Step 26: versioned per-tool PresetStore. First load
        // migrates the legacy quality/target lists (kept in
        // place, never deleted) plus factory built-ins; every
        // save also syncs the legacy lists back so the older
        // Platform/Custom setup chips always show the truth.
        public PresetStore.Data presetStore() {
            String raw = sp.getString("presetStoreV1", "");
            if (raw != null && !raw.isEmpty()) {
                PresetStore.ImportResult r =
                    PresetStore.parseImport(raw);
                if (r.data != null) return r.data;
            }
            PresetStore.Data data = PresetStore.migrate(
                sp.contains("qualityPresets")
                    ? sp.getString("qualityPresets", "") : null,
                sp.contains("targetPresets")
                    ? sp.getString("targetPresets", "") : null);
            savePresetStore(data);
            return data;
        }
        public void savePresetStore(PresetStore.Data data) {
            if (data == null) return;
            StringBuilder quality = new StringBuilder();
            for (PresetStore.Preset p : data.forTool("platform")) {
                if (quality.length() > 0) quality.append('\n');
                quality.append(new Logic.QualityPreset(p.name,
                    p.getInt("height", 0), p.getInt("fps", 0),
                    p.getInt("sizePercent", 40),
                    p.getInt("audioKbps", 192)).encode());
            }
            StringBuilder targets = new StringBuilder();
            for (PresetStore.Preset p : data.forTool("custom")) {
                double mb = p.getDouble("targetMb", 0);
                if (mb <= 0) continue;
                if (targets.length() > 0) targets.append('\n');
                targets.append(new Logic.TargetPreset(
                    p.name, mb).encode());
            }
            sp.edit()
                .putString("presetStoreV1",
                    PresetStore.exportJson(data))
                .putString("qualityPresets", quality.toString())
                .putString("targetPresets", targets.toString())
                .apply();
        }
        // Step 03 Custom recent sizes (decimal bytes, newest
        // first, capped in Logic). Saved size presets reuse
        // targetPresets above, the same store Presets edits.
        public java.util.List<Long> recentCustomSizes() {
            return Logic.decodeRecentCustomSizes(
                sp.getString("recentCustomSizes", ""));
        }
        public void addRecentCustomSize(long targetBytes) {
            sp.edit().putString("recentCustomSizes",
                Logic.encodeRecentCustomSizes(
                    Logic.addRecentCustomSize(
                        recentCustomSizes(), targetBytes)))
                .apply();
        }
        // Step 29 resume position: per-video place, kept in
        // its own small store, capped so it can never grow
        // without bound. Logic.resumePositionMs decides if a
        // saved place is worth resuming; near the end the
        // entry is cleared instead of saved.
        public long resumePosition(String uriKey) {
            if (uriKey == null) return 0;
            return sp.getLong("resume_" + uriKey.hashCode(), 0);
        }
        public void resumePosition(String uriKey, long positionMs,
                                   long durationMs) {
            if (uriKey == null) return;
            String key = "resume_" + uriKey.hashCode();
            if (Logic.resumePositionMs(positionMs, durationMs)
                    <= 0) {
                sp.edit().remove(key).apply();
                return;
            }
            java.util.Map<String, ?> all = sp.getAll();
            int count = 0;
            for (String k : all.keySet()) {
                if (k.startsWith("resume_")) count++;
            }
            SharedPreferences.Editor edit = sp.edit();
            if (count >= 200 && !sp.contains(key)) {
                for (String k : all.keySet()) {
                    if (k.startsWith("resume_")) {
                        edit.remove(k);
                        break;
                    }
                }
            }
            edit.putLong(key, positionMs).apply();
        }
        public void clearResume(String uriKey) {
            if (uriKey == null) return;
            sp.edit().remove("resume_" + uriKey.hashCode())
                .apply();
        }

        public void reset() {
            // Settings reset never deletes Files Favourites.
            String favourites = sp.getString("favouriteKeys", "");
            boolean crash = sp.getBoolean("crashReports", true);
            sp.edit().clear()
                .putString("favouriteKeys", favourites)
                .putBoolean("crashReports", crash).apply();
        }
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
            boolean hdr = false;
            int audioTracks = 0;
            int subtitleTracks = 0;
            int audioBitrate = 0;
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
                        if (format.containsKey(android.media
                                .MediaFormat.KEY_COLOR_TRANSFER)) {
                            hdr = Logic.isHdrTransfer(format
                                .getInteger(android.media.MediaFormat
                                    .KEY_COLOR_TRANSFER));
                        }
                    } else if (mime != null
                            && mime.startsWith("audio/")) {
                        audioTracks++;
                        if (audioCodec == null) {
                            audioCodec = mime;
                            if (format.containsKey(android.media
                                    .MediaFormat.KEY_BIT_RATE)) {
                                audioBitrate = format.getInteger(
                                    android.media.MediaFormat
                                        .KEY_BIT_RATE);
                            }
                        }
                    } else if (mime != null
                            && (mime.startsWith("text/")
                                || mime.contains("subtitle")
                                || mime.contains("tx3g"))) {
                        subtitleTracks++;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { extractor.release(); } catch (Exception ignored) {}
            }
            return new VideoInfo(uri, name, size, duration, w, h,
                (int) bitrate, fps, codec, audioCodec, 0,
                rot, hdr, audioTracks, subtitleTracks,
                audioBitrate);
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

    /**
     * Thumbnail with real fallbacks (v1.14.9). Owner device:
     * Output Folder image/video cells and the viewer filmstrip
     * stayed blank dark while Manager thumbs loaded. The old
     * path had exactly one chance for images: loadThumbnail at
     * 640x360, then a video-frame retriever that can never
     * decode a still image. Any loadThumbnail refusal (size,
     * pending row, OEM thumbnailer) meant a blank cell forever.
     * Now: square loadThumbnail (the size family the Manager
     * grid proves on device), then direct sampled decode of
     * the real file for images, then retriever frame / cover
     * art for video and audio. Null only on real failure.
     */
    public static Bitmap thumbnail(Context context, Uri uri) {
        if (context == null || uri == null) return null;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Bitmap bmp = context.getContentResolver()
                    .loadThumbnail(uri, new Size(512, 512), null);
                if (bmp != null) return bmp;
            } catch (Exception ignored) {}
        }
        Bitmap still = decodeSampled(context, uri, 512);
        if (still != null) return still;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            Bitmap frame = r.getFrameAtTime(0,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) {
                frame = r.getFrameAtTime(1_000_000,
                    MediaMetadataRetriever.OPTION_CLOSEST);
            }
            if (frame != null) return frame;
            byte[] art = r.getEmbeddedPicture();
            if (art != null) {
                // Sampled: a huge embedded cover must
                // never decode full-size into a thumb.
                BitmapFactory.Options bounds =
                    new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(art, 0,
                    art.length, bounds);
                int sample = 1;
                while (Math.max(bounds.outWidth,
                        bounds.outHeight)
                        / (sample * 2) >= 512) {
                    sample *= 2;
                }
                BitmapFactory.Options opts =
                    new BitmapFactory.Options();
                opts.inSampleSize = sample;
                return BitmapFactory.decodeByteArray(
                    art, 0, art.length, opts);
            }
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    /** Direct sampled decode of a still image from its real
     *  stream; null for video/audio or unreadable files. */
    public static Bitmap decodeSampled(Context context, Uri uri,
                                       int maxEdge) {
        try {
            BitmapFactory.Options bounds =
                new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight)
                    / (sample * 2) >= maxEdge) {
                sample *= 2;
            }
            BitmapFactory.Options options =
                new BitmapFactory.Options();
            options.inSampleSize = sample;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                return BitmapFactory.decodeStream(
                    in, null, options);
            }
        } catch (Exception | OutOfMemoryError e) {
            return null;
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
            byte[] buf = new byte[256 * 1024];
            int n;
            int zeroReads = 0;
            while ((n = in.read(buf)) != -1) {
                if (n == 0) {
                    if (++zeroReads > 100) {
                        throw new java.io.IOException(
                            "source stream stalled");
                    }
                    continue;
                }
                zeroReads = 0;
                out.write(buf, 0, n);
            }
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
            displayName = Logic.safeDisplayName(displayName);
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
            if (dest.length() != file.length()) {
                dest.delete();
                return null;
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
        displayName = Logic.safeDisplayName(displayName);
        // Unique name: MediaStore auto-renames on some OEMs and
        // rejects duplicates on others; a timestamp suffix on
        // retry avoids the reject path entirely.
        for (int attempt = 0; attempt < 3; attempt++) {
            String name = attempt == 0 ? displayName
                : Logic.uniqueDisplayName(displayName,
                    System.currentTimeMillis() + attempt);
            Uri uri = saveModernOnce(context, file, name, relative,
                mime, collection);
            if (uri != null) return uri;
        }
        return null;
    }

    private static Uri saveModernOnce(Context context, File file,
                                  String displayName, String relative,
                                  String mime, Uri collection) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relative);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri;
        try {
            uri = context.getContentResolver().insert(collection, values);
        } catch (Exception e) {
            return null;
        }
        if (uri == null) return null;
        long written = 0;
        try (InputStream in = new FileInputStream(file);
             OutputStream out =
                 context.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new Exception("no stream");
            byte[] buf = new byte[256 * 1024];
            int n;
            int zeroReads = 0;
            while ((n = in.read(buf)) != -1) {
                if (n == 0) {
                    if (++zeroReads > 100) {
                        throw new Exception(
                            "source stream stalled");
                    }
                    continue;
                }
                zeroReads = 0;
                out.write(buf, 0, n);
                written += n;
            }
            out.flush();
        } catch (Exception e) {
            try { context.getContentResolver().delete(uri, null, null); }
            catch (Exception ignored) {}
            return null;
        }
        if (written != file.length()) {
            try { context.getContentResolver().delete(uri, null, null); }
            catch (Exception ignored) {}
            return null;
        }
        // v1.11.9 ROOT FIX: MediaStore SIZE column is often 0/stale
        // while IS_PENDING=1 (Samsung especially) until publish +
        // scan. The old code compared SIZE before publishing and
        // deleted a perfectly copied file, reporting "Could not
        // save to gallery". Verify by written byte count (above)
        // and file descriptor stat, never by the SIZE column.
        long stat = -1;
        try (android.os.ParcelFileDescriptor pfd = context
                .getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd != null) stat = pfd.getStatSize();
        } catch (Exception ignored) {}
        if (stat > 0 && stat != file.length()) {
            try { context.getContentResolver().delete(uri, null, null); }
            catch (Exception ignored) {}
            return null;
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        try {
            context.getContentResolver().update(uri, values, null, null);
        } catch (Exception ignored) {
            // Publish update failing does not mean bytes are lost;
            // the pending row still holds the full file and the
            // scanner publishes it. Keep the Uri.
        }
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
        // Step 11: audio mime follows the real format in
        // the file name, never a blanket audio/mp4.
        int audioFormat = audio
            ? Logic.extractFormatForName(displayName) : -1;
        String mime = audio
            ? (audioFormat >= 0
                ? Logic.extractMime(audioFormat)
                : "audio/mp4")
            : "video/mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            Uri uri = saveModern(context, file, displayName, relative,
                mime, collection);
            if (uri == null && !audio
                    && !relative.startsWith(
                        Environment.DIRECTORY_MOVIES)) {
                // Chosen folder refused (Download/DCIM policy on
                // some OEMs): fall back to Movies/ZyroCompress.
                uri = saveModern(context, file, displayName,
                    Environment.DIRECTORY_MOVIES + "/ZyroCompress",
                    mime, collection);
            }
            return uri;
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

    /** Save a compressed JPEG into Pictures/ZyroCompress. */
    public static Uri saveImageToGallery(Context context, File file,
                                         String displayName) {
        String relative = Environment.DIRECTORY_PICTURES + "/ZyroCompress";
        if (Build.VERSION.SDK_INT >= 29) {
            return saveModern(context, file, displayName, relative,
                "image/jpeg", imageCollection());
        }
        return saveLegacy(context, file, displayName, relative,
            "image/jpeg", imageCollection());
    }

    /** Save a resized/converted image (JPEG/PNG/WEBP). */
    public static Uri saveImageVariant(Context context, File file,
                                       String displayName,
                                       String mime) {
        String relative = Environment.DIRECTORY_PICTURES
            + "/ZyroCompress";
        if (Build.VERSION.SDK_INT >= 29) {
            return saveModern(context, file, displayName, relative,
                mime, imageCollection());
        }
        return saveLegacy(context, file, displayName, relative,
            mime, imageCollection());
    }

    /** One frame at a time position, scaled to fit maxWidth. */
    public static Bitmap frameAt(Context context, Uri uri, long timeMs,
                                 int maxWidth) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            // Closest frame, not keyframe-snapped (D-25/F-8).
            Bitmap frame = r.getFrameAtTime(timeMs * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST);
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

    public static List<HistoryEntry> loadHistory(Context context) {
        SharedPreferences sp = context.getSharedPreferences(
            "zyro_history", Context.MODE_PRIVATE);
        String raw = sp.getString("entries", "[]");
        List<HistoryEntry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
              try {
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
              } catch (Exception ignored) {
                // One corrupt entry never empties history (D-27).
              }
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
