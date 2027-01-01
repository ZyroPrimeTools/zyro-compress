package com.zyro.compress;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.Uri;
import android.os.Build;

import androidx.exifinterface.media.ExifInterface;
import androidx.heifwriter.AvifWriter;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 24: Image's own high-level engine (Compress,
 * Resize and Convert parts on the shared base).
 *
 * Quality first: no silent size cap, the plan on screen
 * is the plan encoded. Compress runs a measured quality
 * search for a target size (exact-gated, never above)
 * and never saves a file bigger than the original;
 * when nothing can shrink honestly the job fails with
 * the smallest size stated and nothing is saved.
 * EXIF rotation (all 8 orientations, flips included)
 * is baked upright once, then the photo-details choice
 * is applied and read back: keep details, remove
 * location (default) or remove all details. Formats
 * are JPEG, PNG, WebP (lossy and lossless) and AVIF
 * only where the phone really has an AV1 encoder
 * (Android 14+, AndroidX AvifWriter), probe plus
 * read-back verified, else honestly unavailable.
 * Large photos decode sampled (memory-safe, 50MP
 * included) and the note states it when sampling
 * shrinks the output. Animated inputs save the first
 * frame only and say so. Original never overwritten.
 *
 * jpegli / MozJPEG were evaluated for this step and
 * not adopted: both are permissive (BSD-3 / IJG-BSD)
 * and smaller, but each needs a native build for
 * arm64 + arm32 with 16KB alignment and its own
 * license pack; the platform JPEG encoder plus the
 * measured quality search is the clean, verified
 * path here. Recorded in AUDIT_STEP24.md.
 */
public final class ImageEngine
        implements ToolEngine<ImageEngine.Request,
            ImageEngine.Output> {

    public static final class Request {
        public final Uri uri;
        public final String name;
        public final long inputBytes;
        public final int mode;      // Logic.IMAGE_*
        public final int format;    // Logic.IMAGE_JPEG..
        public final boolean lossless; // WebP lossless
        public final int quality;
        public final long targetBytes; // Compress, 0 none
        public final int maxLongEdge;  // Compress cap, 0 none
        public final int outW;      // Resize exact, 0 auto
        public final int outH;
        public final int exifPolicy;
        public final int bg;        // transparency colour
        public final File output;   // temp file, queue saves

        public Request(Uri uri, String name, long inputBytes,
                int mode, int format, boolean lossless,
                int quality, long targetBytes, int maxLongEdge,
                int outW, int outH, int exifPolicy, int bg,
                File output) {
            this.uri = uri;
            this.name = name == null ? "image" : name;
            this.inputBytes = Math.max(0, inputBytes);
            this.mode = Logic.clampImageMode(mode);
            this.format = Logic.clampImageFormat(format);
            this.lossless = lossless;
            this.quality = Logic.clampImageQuality(quality);
            this.targetBytes = Math.max(0, targetBytes);
            this.maxLongEdge = Math.max(0, maxLongEdge);
            this.outW = Math.max(0, outW);
            this.outH = Math.max(0, outH);
            this.exifPolicy =
                Logic.clampImageExifPolicy(exifPolicy);
            this.bg = Logic.clampImageBg(bg);
            this.output = output;
        }
    }

    public static final class Output {
        public final File file;
        public final int format;
        public final int width;
        public final int height;
        public final long bytes;
        public final int qualityUsed;
        public final String note;

        Output(File file, int format, int width, int height,
                long bytes, int qualityUsed, String note) {
            this.file = file;
            this.format = format;
            this.width = width;
            this.height = height;
            this.bytes = bytes;
            this.qualityUsed = qualityUsed;
            this.note = note == null ? "" : note;
        }
    }

    /** What one image really is, measured by probe(). */
    public static final class Info {
        public int rawW, rawH;       // stored pixels
        public int width, height;    // display (upright)
        public int orientation = 1;
        public String mime = "";
        public long bytes;
        public boolean hasAlpha;
        public boolean hasLocation;
        public boolean hasDetails;
        public boolean animated;
        public int frames;           // 0 unknown
        public boolean readable;
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);

    public ImageEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() { return "image"; }

    @Override public void cancel() { cancelled.set(true); }

    // ------------------------------------------------ probe

    /** Bounds, orientation, EXIF presence, alpha and
     *  animation truth without decoding full pixels. */
    public Info probeInfo(Uri uri, String name,
            long knownBytes) {
        Info info = new Info();
        info.bytes = Math.max(0, knownBytes);
        if (info.bytes <= 0) {
            // Never-bigger gate needs a real input size:
            // query it, else count the stream. A size of
            // zero must never disable the gate.
            try (android.database.Cursor cursor = context
                    .getContentResolver().query(uri,
                        new String[]{android.provider
                            .OpenableColumns.SIZE},
                        null, null, null)) {
                if (cursor != null && cursor.moveToFirst()
                        && !cursor.isNull(0)) {
                    info.bytes = cursor.getLong(0);
                }
            } catch (Exception ignored) {}
        }
        if (info.bytes <= 0) {
            try (InputStream in = context
                    .getContentResolver()
                    .openInputStream(uri)) {
                if (in != null) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                    }
                    info.bytes = total;
                }
            } catch (Exception ignored) {}
        }
        try {
            BitmapFactory.Options bounds =
                new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in != null) {
                    BitmapFactory.decodeStream(in, null,
                        bounds);
                }
            }
            info.rawW = bounds.outWidth;
            info.rawH = bounds.outHeight;
            info.mime = bounds.outMimeType == null
                ? "" : bounds.outMimeType;
            info.readable = info.rawW > 0 && info.rawH > 0;
        } catch (Exception ignored) {}
        if (info.mime.isEmpty()) {
            try {
                String type = context.getContentResolver()
                    .getType(uri);
                if (type != null) info.mime = type;
            } catch (Exception ignored) {}
        }
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in != null) {
                ExifInterface exif = new ExifInterface(in);
                info.orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
                info.hasLocation = exif.getLatLong() != null
                    || exif.getAttribute(
                        ExifInterface.TAG_GPS_LATITUDE)
                        != null;
                info.hasDetails = info.hasLocation
                    || exif.getAttribute(
                        ExifInterface.TAG_DATETIME_ORIGINAL)
                        != null
                    || exif.getAttribute(
                        ExifInterface.TAG_MAKE) != null
                    || exif.getAttribute(
                        ExifInterface.TAG_MODEL) != null;
            }
        } catch (Exception ignored) {}
        int[] display = Logic.imageDisplaySize(info.rawW,
            info.rawH, info.orientation);
        info.width = display[0];
        info.height = display[1];
        info.animated = Logic.imageAnimatedLikely(
            info.mime, name);
        if (!info.animated
                && ("image/webp".equals(info.mime)
                    || "image/png".equals(info.mime))) {
            info.animated = sniffAnimated(uri, info.mime);
        }
        if (info.animated) {
            info.frames = sniffFrameCount(uri, info.mime);
        }
        if (info.readable) {
            info.hasAlpha = sniffAlpha(uri);
        }
        return info;
    }

    /** Animated WebP carries an ANIM chunk, APNG an
     *  acTL chunk; both sit near the file head. */
    private boolean sniffAnimated(Uri uri, String mime) {
        byte[] head = readHead(uri, 64 * 1024);
        if (head == null) return false;
        String marker = "image/webp".equals(mime)
            ? "ANIM" : "acTL";
        return containsAscii(head, marker);
    }

    private int sniffFrameCount(Uri uri, String mime) {
        if (!"image/gif".equals(mime)) return 0;
        byte[] data = readHead(uri, 4 * 1024 * 1024);
        if (data == null || data.length < 13) return 0;
        // Count GIF image descriptors (0x2C at block
        // starts is approximate; the count is only a
        // label, never a promise about the output).
        int count = 0;
        for (int i = 13; i < data.length - 1; i++) {
            if (data[i] == 0x21 && data[i + 1] == (byte) 0xF9) {
                count++;
            }
        }
        return count > 1 ? count : 0;
    }

    private byte[] readHead(Uri uri, int max) {
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out =
                new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while (out.size() < max
                    && (n = in.read(buf)) > 0) {
                out.write(buf, 0,
                    Math.min(n, max - out.size()));
            }
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean containsAscii(byte[] data,
            String marker) {
        byte[] m = marker.getBytes(
            java.nio.charset.StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i + m.length <= data.length; i++) {
            for (int j = 0; j < m.length; j++) {
                if (data[i + j] != m[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    /** Real transparency: small sampled decode, scan
     *  for any pixel that is not fully opaque. */
    private boolean sniffAlpha(Uri uri) {
        Bitmap small = decodeSampled(uri, 256);
        if (small == null) return false;
        try {
            if (!small.hasAlpha()) return false;
            int stepX = Math.max(1, small.getWidth() / 64);
            int stepY = Math.max(1, small.getHeight() / 64);
            for (int y = 0; y < small.getHeight();
                    y += stepY) {
                for (int x = 0; x < small.getWidth();
                        x += stepX) {
                    if ((small.getPixel(x, y) >>> 24) < 255) {
                        return true;
                    }
                }
            }
            return false;
        } finally {
            small.recycle();
        }
    }

    @Override public Probe probe(Request input) {
        Info info = probeInfo(input.uri, input.name,
            input.inputBytes);
        return new Probe(ToolRegistry.IMAGE, info.bytes, 0,
            info.width, info.height);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        int[] size = plannedSize(input, probe.width,
            probe.height);
        long bytes = Logic.imageEstimateBytes(size[0],
            size[1], resolvedFormat(input, false),
            input.quality, input.lossless);
        return new Estimate(bytes,
            "About " + Logic.formatBytes(bytes)
                + " estimated. The saved file is measured.");
    }

    /** Exact output pixels the plan will encode. */
    public int[] plannedSize(Request req, int width,
            int height) {
        if (width <= 0 || height <= 0) {
            return new int[]{0, 0};
        }
        switch (req.mode) {
            case Logic.IMAGE_RESIZE:
                if (req.outW > 0 || req.outH > 0) {
                    return Logic.imageCustomSize(width,
                        height, req.outW, req.outH, false);
                }
                return new int[]{width, height};
            case Logic.IMAGE_COMPRESS:
                return Logic.imageLongEdgeSize(width, height,
                    req.maxLongEdge);
            default:
                return new int[]{width, height};
        }
    }

    private int resolvedFormat(Request req, boolean alpha) {
        if (req.format != Logic.IMAGE_AUTO) return req.format;
        return Logic.imageAutoFormat(alpha, "", req.inputBytes,
            0, 0);
    }

    // ------------------------------------------------ AVIF

    private static Boolean cachedAv1Encoder;

    /** True only when this phone really lists an AV1
     *  encoder for AvifWriter (Android 14+ mandate).
     *  One still frame, so a software encoder is fine;
     *  the encode itself is read back and verified. */
    public static boolean hasAv1Encoder() {
        if (cachedAv1Encoder != null) return cachedAv1Encoder;
        boolean found = false;
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                MediaCodecList list = new MediaCodecList(
                    MediaCodecList.REGULAR_CODECS);
                for (MediaCodecInfo info
                        : list.getCodecInfos()) {
                    if (!info.isEncoder()) continue;
                    for (String type
                            : info.getSupportedTypes()) {
                        if ("video/av01".equals(type)) {
                            found = true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        cachedAv1Encoder = found;
        return found;
    }

    public static boolean avifAvailable() {
        return Logic.imageAvifAvailable(
            Build.VERSION.SDK_INT, hasAv1Encoder());
    }

    // ------------------------------------------------ decode

    /** Sampled decode, upright. BitmapFactory never
     *  applies EXIF orientation, so the matrix below is
     *  the one and only rotation: no double-rotate. */
    public Bitmap decodeUpright(Uri uri, int targetLongEdge,
            Info info) throws Exception {
        BitmapFactory.Options opts =
            new BitmapFactory.Options();
        opts.inSampleSize = Logic.imageSampleSize(
            info.rawW, info.rawH, targetLongEdge);
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap raw;
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) {
                throw new Exception(
                    "Could not open this image.");
            }
            raw = BitmapFactory.decodeStream(in, null, opts);
        }
        if (raw == null) {
            throw new Exception(
                "This image could not be read on this "
                    + "phone. It may use a format Android "
                    + "cannot open here.");
        }
        Bitmap upright = applyOrientation(raw,
            info.orientation);
        if (upright != raw) raw.recycle();
        return upright;
    }

    private Bitmap decodeSampled(Uri uri, int longEdge) {
        try {
            BitmapFactory.Options bounds =
                new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            BitmapFactory.Options opts =
                new BitmapFactory.Options();
            opts.inSampleSize = Logic.imageSampleSize(
                bounds.outWidth, bounds.outHeight, longEdge);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = context.getContentResolver()
                    .openInputStream(uri)) {
                if (in == null) return null;
                return BitmapFactory.decodeStream(in, null,
                    opts);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** All 8 EXIF orientations, flips and transpose
     *  included (the old flow handled only 90/180/270). */
    static Bitmap applyOrientation(Bitmap bitmap,
            int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            default:
                return bitmap;
        }
        return Bitmap.createBitmap(bitmap, 0, 0,
            bitmap.getWidth(), bitmap.getHeight(), matrix,
            true);
    }

    private static Bitmap scaleTo(Bitmap bitmap, int w,
            int h) {
        if (bitmap.getWidth() == w
                && bitmap.getHeight() == h) {
            return bitmap;
        }
        Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
            w, h, true);
        if (scaled != bitmap) bitmap.recycle();
        return scaled;
    }

    /** Transparency onto the chosen colour (JPEG/AVIF). */
    private static Bitmap flatten(Bitmap bitmap, int bg) {
        Bitmap flat = Bitmap.createBitmap(bitmap.getWidth(),
            bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(flat);
        canvas.drawColor(Logic.IMAGE_BG_COLORS[
            Logic.clampImageBg(bg)]);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(bitmap, 0, 0, paint);
        bitmap.recycle();
        return flat;
    }

    // ------------------------------------------------ encode

    /** One measured encode attempt into memory. AVIF
     *  writes through AvifWriter to a temp file. */
    private byte[] encode(Bitmap bitmap, int format,
            int quality, boolean lossless) throws Exception {
        if (format == Logic.IMAGE_AVIF) {
            return encodeAvif(bitmap, quality);
        }
        Bitmap.CompressFormat cf;
        int q = Logic.clampImageQuality(quality);
        switch (format) {
            case Logic.IMAGE_PNG:
                cf = Bitmap.CompressFormat.PNG;
                q = 100; // PNG ignores quality, lossless
                break;
            case Logic.IMAGE_WEBP:
                if (Build.VERSION.SDK_INT >= 30) {
                    cf = lossless
                        ? Bitmap.CompressFormat.WEBP_LOSSLESS
                        : Bitmap.CompressFormat.WEBP_LOSSY;
                } else {
                    // Pre-30 legacy WEBP: quality 100 is
                    // lossless, below is lossy.
                    cf = Bitmap.CompressFormat.WEBP;
                    if (lossless) q = 100;
                }
                break;
            default:
                cf = Bitmap.CompressFormat.JPEG;
                break;
        }
        ByteArrayOutputStream out =
            new ByteArrayOutputStream();
        if (!bitmap.compress(cf, q, out)) {
            throw new Exception("Could not save as "
                + Logic.imageFormatName(format)
                + " on this phone.");
        }
        return out.toByteArray();
    }

    private byte[] encodeAvif(Bitmap bitmap, int quality)
            throws Exception {
        if (!avifAvailable()) {
            throw new Exception(Logic
                .imageAvifUnavailableNote(
                    Build.VERSION.SDK_INT));
        }
        File tmp = new File(context.getCacheDir(),
            "avif_" + System.nanoTime() + ".avif");
        try {
            AvifWriter writer = new AvifWriter.Builder(
                    tmp.getAbsolutePath(), bitmap.getWidth(),
                    bitmap.getHeight(),
                    AvifWriter.INPUT_MODE_BITMAP)
                .setQuality(Logic.clampImageQuality(quality))
                .setMaxImages(1)
                .build();
            writer.start();
            writer.addBitmap(bitmap);
            writer.stop(15_000);
            if (!tmp.isFile() || tmp.length() == 0) {
                throw new Exception(
                    "This phone could not save AVIF. "
                        + "JPEG, PNG and WebP still work.");
            }
            byte[] bytes = new byte[(int) tmp.length()];
            try (InputStream in =
                    new java.io.FileInputStream(tmp)) {
                int off = 0;
                int n;
                while (off < bytes.length
                        && (n = in.read(bytes, off,
                            bytes.length - off)) > 0) {
                    off += n;
                }
            }
            return bytes;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    // ------------------------------------------------ EXIF

    private static final String[] COPY_TAGS = {
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
    };

    /** Apply the details choice to our own output copy,
     *  then read it back. Returns a plain note; throws
     *  when location survives a remove choice. */
    private String applyExifPolicy(Request req, Info info,
            File outFile, int format, int outW, int outH)
            throws Exception {
        if (format == Logic.IMAGE_AVIF) {
            // AvifWriter EXIF is not proven here; say so
            // instead of claiming details were kept.
            return req.exifPolicy == Logic.IMAGE_EXIF_KEEP
                ? "AVIF saved without photo details; "
                    + "location is not in the new file."
                : "Location is not in the new file.";
        }
        java.util.Map<String, String> kept =
            new java.util.LinkedHashMap<>();
        if (req.exifPolicy != Logic.IMAGE_EXIF_NONE) {
            try (InputStream in = context
                    .getContentResolver()
                    .openInputStream(req.uri)) {
                if (in != null) {
                    ExifInterface src = new ExifInterface(in);
                    for (String tag : COPY_TAGS) {
                        if (!Logic.imageExifTagKept(tag,
                                req.exifPolicy)) {
                            continue;
                        }
                        String value = src.getAttribute(tag);
                        if (value != null) {
                            kept.put(tag, value);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        ExifInterface dst = new ExifInterface(
            outFile.getAbsolutePath());
        for (java.util.Map.Entry<String, String> e
                : kept.entrySet()) {
            dst.setAttribute(e.getKey(), e.getValue());
        }
        // Upright pixels: orientation is normal now, and
        // the pixel size is the real output size.
        dst.setAttribute(ExifInterface.TAG_ORIENTATION,
            String.valueOf(
                ExifInterface.ORIENTATION_NORMAL));
        dst.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION,
            String.valueOf(outW));
        dst.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION,
            String.valueOf(outH));
        dst.saveAttributes();
        // Read back and verify the promise.
        ExifInterface check = new ExifInterface(
            outFile.getAbsolutePath());
        boolean locationThere = check.getLatLong() != null
            || check.getAttribute(
                ExifInterface.TAG_GPS_LATITUDE) != null;
        if (locationThere
                && req.exifPolicy
                    != Logic.IMAGE_EXIF_KEEP) {
            throw new Exception(
                "Location could not be removed from the "
                    + "new file, so nothing was saved.");
        }
        if (req.exifPolicy == Logic.IMAGE_EXIF_KEEP
                && info.hasLocation && !locationThere) {
            return "Photo details kept where the format "
                + "supports them; location could not be "
                + "carried into this format.";
        }
        switch (req.exifPolicy) {
            case Logic.IMAGE_EXIF_KEEP:
                return info.hasDetails
                    ? "Photo details kept."
                    : "No photo details were in the "
                        + "original.";
            case Logic.IMAGE_EXIF_NONE:
                return "All photo details removed.";
            default:
                return info.hasLocation
                    ? "Location removed. Date and camera "
                        + "kept."
                    : "No location was in the original.";
        }
    }

    // ------------------------------------------------ run

    @Override public Output run(Request req,
            Progress progress) throws Exception {
        cancelled.set(false);
        Info info = probeInfo(req.uri, req.name,
            req.inputBytes);
        if (!info.readable) {
            throw new Exception(
                "This image could not be read on this "
                    + "phone. It may use a format Android "
                    + "cannot open here.");
        }
        int format = req.format == Logic.IMAGE_AUTO
            ? Logic.imageAutoFormat(info.hasAlpha, info.mime,
                info.bytes, info.width, info.height)
            : req.format;
        if (format == Logic.IMAGE_AVIF && !avifAvailable()) {
            throw new Exception(Logic
                .imageAvifUnavailableNote(
                    Build.VERSION.SDK_INT));
        }
        progress.onProgress(10, "Reading image");
        int[] plan = plannedSize(req, info.width,
            info.height);
        int targetEdge = Math.max(plan[0], plan[1]);
        Bitmap bitmap = decodeUpright(req.uri, targetEdge,
            info);
        StringBuilder note = new StringBuilder();
        try {
            // Memory-safe sampling may have shrunk a huge
            // photo below the plan; state it, never hide.
            if (bitmap.getWidth() < plan[0]
                    || bitmap.getHeight() < plan[1]) {
                plan = Logic.imageLongEdgeSize(
                    bitmap.getWidth(), bitmap.getHeight(),
                    targetEdge);
                note.append("Large photo decoded "
                    + "memory-safe at ")
                    .append(bitmap.getWidth()).append("x")
                    .append(bitmap.getHeight()).append(". ");
            }
            bitmap = scaleTo(bitmap, plan[0], plan[1]);
            boolean flattenNeeded = info.hasAlpha
                && (format == Logic.IMAGE_JPEG
                    || format == Logic.IMAGE_AVIF);
            if (flattenNeeded) {
                bitmap = flatten(bitmap, req.bg);
                note.append("Transparent areas saved on ")
                    .append(Logic.IMAGE_BG_NAMES[req.bg]
                        .toLowerCase(java.util.Locale.US))
                    .append(". ");
            }
            if (info.animated) {
                note.append("Animated image saved as its "
                    + "first frame only. ");
            }
            progress.onProgress(35, "Saving image");
            byte[] best = null;
            int qualityUsed = req.quality;
            if (req.mode == Logic.IMAGE_COMPRESS
                    && req.targetBytes > 0
                    && format != Logic.IMAGE_PNG
                    && !req.lossless) {
                // Measured quality search, exact-gated.
                int lo = 30, hi = 95;
                int quality = 82;
                byte[] smallest = null;
                int smallestQuality = quality;
                for (int attempt = 0; attempt < 8; attempt++) {
                    if (cancelled.get()
                            || progress.isCancelled()) {
                        throw new Exception("Cancelled.");
                    }
                    byte[] bytes = encode(bitmap, format,
                        quality, false);
                    if (smallest == null
                            || bytes.length
                                < smallest.length) {
                        smallest = bytes;
                        smallestQuality = quality;
                    }
                    if (bytes.length <= req.targetBytes
                            && (best == null
                                || bytes.length
                                    > best.length)) {
                        best = bytes;
                        qualityUsed = quality;
                    }
                    int next = Logic.imageNextQuality(lo, hi,
                        quality, bytes.length,
                        req.targetBytes);
                    if (next < 0) break;
                    if (bytes.length > req.targetBytes) {
                        hi = Math.min(hi, quality - 1);
                    } else {
                        lo = Math.max(lo, quality + 1);
                    }
                    quality = next;
                    progress.onProgress(
                        35 + attempt * 6,
                        "Fitting target size");
                }
                if (best == null) {
                    // Try smaller pixels once before failing.
                    int[] smaller = Logic.imageLongEdgeSize(
                        plan[0], plan[1],
                        Math.max(320,
                            (int) (targetEdge * 0.7)));
                    if (smaller[0] < plan[0]) {
                        Bitmap smallBitmap = scaleTo(
                            bitmap, smaller[0], smaller[1]);
                        bitmap = smallBitmap;
                        plan = smaller;
                        byte[] bytes = encode(bitmap, format,
                            55, false);
                        if (bytes.length
                                <= req.targetBytes) {
                            best = bytes;
                            qualityUsed = 55;
                            note.append("Saved at ")
                                .append(plan[0]).append("x")
                                .append(plan[1])
                                .append(" to fit the target. ");
                        } else if (bytes.length
                                < smallest.length) {
                            smallest = bytes;
                            smallestQuality = 55;
                        }
                    }
                }
                if (best == null) {
                    throw new Exception(
                        "Target is too small. Smallest "
                            + "possible is about "
                            + Logic.formatBytes(
                                smallest.length)
                            + ". Nothing was saved.");
                }
            } else {
                best = encode(bitmap, format, req.quality,
                    req.lossless);
                qualityUsed = req.quality;
                // Compress quality mode: step quality down
                // while the result is not truly smaller.
                if (req.mode == Logic.IMAGE_COMPRESS
                        && info.bytes > 0
                        && best.length >= info.bytes
                        && format != Logic.IMAGE_PNG
                        && !req.lossless) {
                    int quality = req.quality;
                    while (best.length >= info.bytes
                            && quality > 40) {
                        quality -= 12;
                        byte[] bytes = encode(bitmap, format,
                            quality, false);
                        if (bytes.length < best.length) {
                            best = bytes;
                            qualityUsed = quality;
                        }
                        if (cancelled.get()
                                || progress.isCancelled()) {
                            throw new Exception(
                                "Cancelled.");
                        }
                    }
                }
            }
            if (req.mode == Logic.IMAGE_COMPRESS
                    && !Logic.imageCompressAcceptable(
                        best.length, info.bytes,
                        req.targetBytes)) {
                throw new Exception(req.targetBytes > 0
                    && best.length > req.targetBytes
                    ? "Target is too small for "
                        + Logic.imageFormatName(format)
                        + " (about "
                        + Logic.formatBytes(best.length)
                        + "). Try JPEG or WebP, or a "
                        + "bigger target. Nothing was saved."
                    : "This image is already "
                        + Logic.formatBytes(info.bytes)
                        + ". Compressing would not make it "
                        + "smaller, so nothing was saved.");
            }
            progress.onProgress(75, "Checking photo details");
            File out = req.output;
            if (out == null) {
                out = new File(context.getCacheDir(),
                    "image_" + System.nanoTime() + "."
                        + Logic.imageFormatExtension(format));
            }
            try (FileOutputStream fos =
                    new FileOutputStream(out)) {
                fos.write(best);
            }
            String exifNote = applyExifPolicy(req, info, out,
                format, plan[0], plan[1]);
            note.append(exifNote);
            // EXIF writing can grow the file; the gates
            // are re-checked on the real final bytes.
            long finalBytes = out.length();
            if (req.mode == Logic.IMAGE_COMPRESS
                    && !Logic.imageCompressAcceptable(
                        finalBytes, info.bytes,
                        req.targetBytes)) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                throw new Exception(
                    req.targetBytes > 0
                        ? "Target is too small once photo "
                            + "details are written. Nothing "
                            + "was saved."
                        : "This image is already "
                            + Logic.formatBytes(info.bytes)
                            + ". Compressing would not make "
                            + "it smaller, so nothing was "
                            + "saved.");
            }
            progress.onProgress(90, "Verifying image");
            return new Output(out, format, plan[0], plan[1],
                finalBytes, qualityUsed, note.toString());
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    @Override public Verification verify(Request req,
            Output output) {
        if (output == null || output.file == null
                || !output.file.isFile()
                || output.file.length() == 0) {
            return new Verification(false, 0, null,
                "The saved image could not be read back.");
        }
        BitmapFactory.Options bounds =
            new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(
            output.file.getAbsolutePath(), bounds);
        boolean dimsOk = bounds.outWidth == output.width
            && bounds.outHeight == output.height;
        if (!dimsOk) {
            return new Verification(false,
                output.file.length(), null,
                "Saved image size does not match the plan ("
                    + bounds.outWidth + "x"
                    + bounds.outHeight + " instead of "
                    + output.width + "x" + output.height
                    + "). Nothing was kept.");
        }
        Boolean pass = null;
        if (req.targetBytes > 0) {
            pass = output.file.length() <= req.targetBytes;
            if (!pass) {
                return new Verification(false,
                    output.file.length(), false,
                    "Saved image is over the target size. "
                        + "Nothing was kept.");
            }
        }
        if (req.mode == Logic.IMAGE_COMPRESS
                && req.inputBytes > 0
                && output.file.length() >= req.inputBytes) {
            return new Verification(false,
                output.file.length(), false,
                "Compressed image would not be smaller. "
                    + "Nothing was kept.");
        }
        return new Verification(true, output.file.length(),
            pass, output.note);
    }

    /** Screen preview: real encode at the current
     *  settings on a preview-size bitmap, so the wipe
     *  after-side and its size are measured, not drawn
     *  from a guess. Returns {bytes, bitmap-as-object}
     *  through the holder; caller recycles. */
    public static final class Preview {
        public Bitmap bitmap;
        public long bytes;
        public int width;
        public int height;
    }

    public Preview preview(Request req, Info info,
            int previewLongEdge) throws Exception {
        int format = req.format == Logic.IMAGE_AUTO
            ? Logic.imageAutoFormat(info.hasAlpha, info.mime,
                info.bytes, info.width, info.height)
            : req.format;
        int[] plan = plannedSize(req, info.width,
            info.height);
        int edge = Math.min(previewLongEdge,
            Math.max(plan[0], plan[1]));
        Bitmap bitmap = decodeUpright(req.uri, edge, info);
        int[] shown = Logic.imageLongEdgeSize(
            bitmap.getWidth(), bitmap.getHeight(), edge);
        bitmap = scaleTo(bitmap, shown[0], shown[1]);
        if (info.hasAlpha
                && (format == Logic.IMAGE_JPEG
                    || format == Logic.IMAGE_AVIF)) {
            bitmap = flatten(bitmap, req.bg);
        }
        Preview preview = new Preview();
        preview.bitmap = bitmap;
        preview.width = plan[0];
        preview.height = plan[1];
        // Measured at full plan pixels when the plan is
        // preview-sized; larger plans scale the measured
        // bytes by pixel ratio and stay labelled About.
        byte[] encoded = encode(bitmap, format,
            req.quality, req.lossless);
        long planPixels = (long) plan[0] * plan[1];
        long shownPixels = (long) shown[0] * shown[1];
        preview.bytes = shownPixels > 0
                && planPixels > shownPixels
            ? Math.round(encoded.length
                * (planPixels / (double) shownPixels))
            : encoded.length;
        return preview;
    }
}
