package com.zyro.compress;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.InputStream;

/**
 * Step 28 shared base: the one save-and-verify helper.
 * Saving reuses Store's proven MediaStore paths (pending row,
 * unique name, folder fallback, legacy Android); after the
 * save it reads the saved file back and counts real bytes.
 * A result is only "saved" when the bytes on storage match
 * the finished file, so no tool can report a fake success.
 */
public final class SaveVerify {
    private SaveVerify() {}

    public static final class Saved {
        public final Uri uri;
        public final long bytes;      // measured on storage
        public final boolean verified;

        Saved(Uri uri, long bytes, boolean verified) {
            this.uri = uri;
            this.bytes = bytes;
            this.verified = verified;
        }
    }

    /** Count real readable bytes behind a content Uri, -1
     *  when it cannot be opened at all. */
    public static long readableBytes(Context context, Uri uri) {
        if (context == null || uri == null) return -1;
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) return -1;
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            int zeroReads = 0;
            while ((n = in.read(buf)) != -1) {
                if (n == 0) {
                    // A stream returning 0 forever must
                    // never hang the Saving phase.
                    if (++zeroReads > 100) return -1;
                    continue;
                }
                zeroReads = 0;
                total += n;
            }
            return total;
        } catch (Exception e) {
            return -1;
        }
    }

    private static Saved finish(Context context, Uri uri,
                                File file) {
        if (uri == null) return new Saved(null, 0, false);
        long expected = file == null ? 0 : file.length();
        // Owner 99% Saving stuck (2027-01-01): verifying by
        // re-reading the whole file back through MediaStore
        // can block on Samsung scan/thumbnail work with no
        // timeout. The copy already counted written bytes;
        // verify by file-descriptor stat size instead, a
        // measured size with no full re-read.
        long actual = -1;
        try (android.os.ParcelFileDescriptor pfd = context
                .getContentResolver()
                .openFileDescriptor(uri, "r")) {
            if (pfd != null) actual = pfd.getStatSize();
        } catch (Exception ignored) {}
        if (actual <= 0 && "file".equals(uri.getScheme())) {
            actual = new File(uri.getPath()).length();
        }
        boolean ok = expected > 0 && actual == expected;
        return new Saved(uri, Math.max(0, actual), ok);
    }

    /** Video/audio result into the user's save folder. */
    public static Saved saveMedia(Context context, File file,
            String displayName, String folder, boolean audio) {
        Uri uri = Store.saveToGallery(context, file,
            displayName, folder, audio);
        return finish(context, uri, file);
    }

    /** Step 03: unchanged original copy, verified end to
     *  end. The copy is measured before and after saving;
     *  an unmeasured copy is never reported as saved/PASS. */
    public static Saved copyOriginalVerified(Context context,
            Uri source, String displayName, String folder) {
        return copyOriginalVerified(context, source,
            displayName, folder, false);
    }

    /** Step 16: audio unchanged copy into Music, same
     *  verified end-to-end rule as the video copy. */
    public static Saved copyOriginalVerified(Context context,
            Uri source, String displayName, String folder,
            boolean audio) {
        java.io.File tmp = new java.io.File(
            context.getCacheDir(),
            "copy_" + System.currentTimeMillis()
                + (audio ? ".m4a" : ".mp4"));
        try (InputStream in = context.getContentResolver()
                    .openInputStream(source);
             java.io.OutputStream out =
                    new java.io.FileOutputStream(tmp)) {
            if (in == null) return new Saved(null, 0, false);
            byte[] buf = new byte[64 * 1024];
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
        } catch (Exception e) {
            tmp.delete();
            return new Saved(null, 0, false);
        }
        try {
            if (tmp.length() <= 0) {
                return new Saved(null, 0, false);
            }
            return saveMedia(context, tmp, displayName,
                folder, audio);
        } finally {
            tmp.delete();
        }
    }

    /** Image result (JPEG) into Pictures/ZyroCompress. */
    public static Saved saveImage(Context context, File file,
                                  String displayName) {
        Uri uri = Store.saveImageToGallery(context, file,
            displayName);
        return finish(context, uri, file);
    }

    /** Resized/converted image with its real mime type. */
    public static Saved saveImageVariant(Context context,
            File file, String displayName, String mime) {
        Uri uri = Store.saveImageVariant(context, file,
            displayName, mime);
        return finish(context, uri, file);
    }

    /** GIF result into Pictures/ZyroCompress. */
    public static Saved saveGif(Context context, File file,
                                String displayName) {
        Uri uri = Store.saveGifToGallery(context, file,
            displayName);
        return finish(context, uri, file);
    }
}
