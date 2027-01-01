package com.zyro.compress;

/**
 * Step 11: real MP3 encoding through the LAME library
 * (LGPL v2, notice in Settings > Open source licenses).
 * libzyrolame.so is built from official LAME 3.100 by
 * tools/build_lame.sh, 16 KB page aligned, arm64 + arm32.
 * When the library cannot load (unknown ABI), MP3 is
 * honestly unavailable in the UI; an AAC file is never
 * named .mp3.
 */
public final class LameMp3 {
    private static final boolean LOADED;
    static {
        boolean ok = false;
        try {
            System.loadLibrary("zyrolame");
            ok = true;
        } catch (Throwable ignored) {
            ok = false;
        }
        LOADED = ok;
    }

    private LameMp3() {}

    public static boolean available() {
        return LOADED;
    }

    public static String version() {
        if (!LOADED) return "";
        try {
            String v = nativeVersion();
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    private static native long nativeInit(int sampleRate,
        int channels, int kbps);
    private static native int nativeEncode(long handle,
        short[] pcm, int frames, byte[] out);
    private static native int nativeFlush(long handle,
        byte[] out);
    private static native void nativeClose(long handle);
    private static native String nativeVersion();

    /** One MP3 encode session. Not thread-safe. */
    public static final class Encoder implements AutoCloseable {
        private long handle;
        private final byte[] scratch;

        public Encoder(int sampleRate, int channels, int kbps)
                throws Exception {
            if (!LOADED) {
                throw new Exception(
                    "MP3 encoder is not available on this phone.");
            }
            handle = nativeInit(sampleRate, channels, kbps);
            if (handle == 0) {
                throw new Exception(
                    "MP3 encoder could not start at "
                    + kbps + " kbps.");
            }
            scratch = new byte[256 * 1024];
        }

        /** Encode interleaved PCM16 frames; returns MP3 bytes
         *  in a fresh array (possibly empty while buffering). */
        public byte[] encode(short[] pcm, int frames)
                throws Exception {
            int need = (int) (frames * 1.25) + 7200;
            byte[] out = need <= scratch.length
                ? scratch : new byte[need];
            int written = nativeEncode(handle, pcm, frames, out);
            if (written < 0) {
                throw new Exception("MP3 encoding failed.");
            }
            byte[] result = new byte[written];
            System.arraycopy(out, 0, result, 0, written);
            return result;
        }

        public byte[] flush() throws Exception {
            int written = nativeFlush(handle, scratch);
            if (written < 0) {
                throw new Exception("MP3 encoding failed.");
            }
            byte[] result = new byte[written];
            System.arraycopy(scratch, 0, result, 0, written);
            return result;
        }

        @Override public void close() {
            if (handle != 0) {
                nativeClose(handle);
                handle = 0;
            }
        }
    }
}
