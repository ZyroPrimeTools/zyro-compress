package com.zyro.compress;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Genuine animated GIF89a encoder, our own (no AGPL encoder
 * in a closed app): median-cut palette sampled across frames,
 * Floyd-Steinberg or ordered dithering, changed-pixels-only
 * transparency, per-frame delays, Netscape loop extension
 * and LZW compression. Pure Java so the encoder itself is
 * unit tested off-device. Frames are ARGB ints, streamed one
 * at a time: memory is one frame plus the previous frame,
 * never the whole GIF.
 */
public final class GifEncoder {
    private GifEncoder() {}

    public interface FrameSource {
        /** ARGB pixels, length width*height. Null is an
         *  error, never a silent truncation. */
        int[] frame(int index);
    }

    /** Step 23 encode options. */
    public static final class Options {
        public int maxColors = 256;
        public int ditherMode = Logic.GIF_DITHER_SMOOTH;
        /** -1 play once, 0 forever, n repeat n times. */
        public int loop = 0;
        /** Per-frame delays in centiseconds; null = delayCs. */
        public int[] delaysCs;
        public int delayCs = 8;
        /** Palette sampled across frames by the caller;
         *  null = sample the source here (two passes). */
        public Palette palette;
        /** Write only changed pixels (transparency). */
        public boolean changedPixels = true;
    }

    /** Measured facts read back from a written GIF. */
    public static final class Parsed {
        public int width;
        public int height;
        /** -1 = no loop extension (plays once). */
        public int loop = -1;
        public final List<Integer> delaysCs = new ArrayList<>();
        public int frames() { return delaysCs.size(); }
        public long totalDelayCs() {
            long total = 0;
            for (int d : delaysCs) total += d;
            return total;
        }
    }

    public static void encode(OutputStream out, int width, int height,
                              int frameCount, int delayCs,
                              FrameSource source) throws IOException {
        encode(out, width, height, frameCount, delayCs, source,
            256, false);
    }

    /** Legacy entry: real colour count, dithering on/off. */
    public static void encode(OutputStream out, int width, int height,
                              int frameCount, int delayCs,
                              FrameSource source, int maxColors,
                              boolean dither) throws IOException {
        Options options = new Options();
        options.maxColors = maxColors;
        options.ditherMode = dither
            ? Logic.GIF_DITHER_SMOOTH : Logic.GIF_DITHER_OFF;
        options.delayCs = delayCs;
        encode(out, width, height, frameCount, source, options);
    }

    public static void encode(OutputStream out, int width, int height,
                              int frameCount, FrameSource source,
                              Options options) throws IOException {
        if (width <= 0 || height <= 0 || frameCount <= 0) {
            throw new IOException("Nothing to encode.");
        }
        if (options == null) options = new Options();
        int tableSize = Logic.normalizeGifColors(options.maxColors);
        int tableBits = Integer.numberOfTrailingZeros(tableSize);
        boolean reserveTransparent = options.changedPixels
            && frameCount > 1;
        int realColors = reserveTransparent
            ? tableSize - 1 : tableSize;
        Palette palette = options.palette;
        if (palette == null) {
            palette = samplePalette(source, frameCount,
                width * height, realColors);
        } else if (palette.colors.length > realColors) {
            int[] trimmed = new int[realColors];
            System.arraycopy(palette.colors, 0, trimmed, 0,
                realColors);
            palette = new Palette(trimmed);
        }
        int transparentIndex = tableSize - 1;

        writeAscii(out, "GIF89a");
        writeShort(out, width);
        writeShort(out, height);
        // Global colour table at the chosen size.
        out.write(0x80 | 0x70 | (tableBits - 1));
        out.write(0);    // background
        out.write(0);    // aspect
        for (int c = 0; c < tableSize; c++) {
            int rgb = c < palette.colors.length
                ? palette.colors[c] : 0;
            out.write((rgb >> 16) & 0xFF);
            out.write((rgb >> 8) & 0xFF);
            out.write(rgb & 0xFF);
        }
        int loop = Logic.clampGifLoop(options.loop);
        if (loop >= 0) {
            out.write(0x21); out.write(0xFF); out.write(11);
            writeAscii(out, "NETSCAPE2.0");
            out.write(3); out.write(1);
            writeShort(out, loop);
            out.write(0);
        }

        int[] previous = null;
        for (int i = 0; i < frameCount; i++) {
            int[] pixels = source.frame(i);
            if (pixels == null || pixels.length < width * height) {
                // A missing frame is an error. Truncating
                // silently would save a shorter GIF and call
                // it success.
                throw new IOException(
                    "Frame " + (i + 1) + " could not be read.");
            }
            byte[] indices = indicesFor(pixels, width, height,
                palette, Logic.clampGifDitherMode(
                    options.ditherMode));
            boolean useTransparency = reserveTransparent
                && previous != null;
            if (useTransparency) {
                markUnchanged(pixels, previous, indices,
                    width * height, transparentIndex);
            }
            int delay = options.delaysCs != null
                    && i < options.delaysCs.length
                ? options.delaysCs[i] : options.delayCs;
            // Graphic control: disposal 1 (keep previous
            // frame) so transparent pixels show it through.
            out.write(0x21); out.write(0xF9); out.write(4);
            out.write((1 << 2) | (useTransparency ? 1 : 0));
            writeShort(out, Math.max(2, delay));
            out.write(useTransparency ? transparentIndex : 0);
            out.write(0);
            out.write(0x2C);
            writeShort(out, 0); writeShort(out, 0);
            writeShort(out, width); writeShort(out, height);
            out.write(0); // no local colour table
            lzw(out, indices, Math.max(2, tableBits));
            previous = pixels;
        }
        out.write(0x3B);
        out.flush();
    }

    /** Pixels that barely moved since the previous frame
     *  become transparent: only changed pixels are written. */
    static void markUnchanged(int[] pixels, int[] previous,
            byte[] indices, int count, int transparentIndex) {
        for (int i = 0; i < count; i++) {
            int now = pixels[i];
            int before = previous[i];
            if (Math.abs(((now >> 16) & 0xFF)
                    - ((before >> 16) & 0xFF)) <= 4
                    && Math.abs(((now >> 8) & 0xFF)
                        - ((before >> 8) & 0xFF)) <= 4
                    && Math.abs((now & 0xFF)
                        - (before & 0xFF)) <= 4) {
                indices[i] = (byte) transparentIndex;
            }
        }
    }

    private static byte[] indicesFor(int[] pixels, int width,
            int height, Palette palette, int ditherMode) {
        switch (ditherMode) {
            case Logic.GIF_DITHER_SMOOTH:
                return ditherIndices(pixels, width, height,
                    palette);
            case Logic.GIF_DITHER_ORDERED:
                return orderedIndices(pixels, width, height,
                    palette);
            default:
                return nearestIndices(pixels, width * height,
                    palette);
        }
    }

    private static byte[] nearestIndices(int[] pixels, int count,
                                         Palette palette) {
        byte[] indices = new byte[count];
        Map<Integer, Integer> cache = new HashMap<>();
        for (int px = 0; px < count; px++) {
            int rgb = pixels[px] & 0xFFFFFF;
            Integer idx = cache.get(rgb);
            if (idx == null) {
                idx = palette.nearest(rgb);
                cache.put(rgb, idx);
            }
            indices[px] = (byte) (int) idx;
        }
        return indices;
    }

    private static final int[][] BAYER4 = {
        {0, 8, 2, 10}, {12, 4, 14, 6},
        {3, 11, 1, 9}, {15, 7, 13, 5}};

    /** Ordered (Bayer) dithering: a fixed pattern threshold,
     *  crisper edges than error diffusion, still smooth
     *  gradients at low colour counts. */
    private static byte[] orderedIndices(int[] pixels, int width,
            int height, Palette palette) {
        byte[] indices = new byte[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int rgb = pixels[i] & 0xFFFFFF;
                int offset = (BAYER4[y & 3][x & 3] - 8) * 4;
                int r = clamp255(((rgb >> 16) & 0xFF) + offset);
                int g = clamp255(((rgb >> 8) & 0xFF) + offset);
                int b = clamp255((rgb & 0xFF) + offset);
                indices[i] = (byte) palette.nearest(
                    (r << 16) | (g << 8) | b);
            }
        }
        return indices;
    }

    /**
     * Floyd-Steinberg error diffusion: the colour error of each
     * pixel is pushed to neighbours, so gradients stay smooth
     * even at 32 colours instead of banding. Two rows of
     * float work, never the whole frame.
     */
    private static byte[] ditherIndices(int[] pixels, int width,
                                        int height,
                                        Palette palette) {
        byte[] indices = new byte[width * height];
        float[] current = new float[width * 3];
        float[] next = new float[width * 3];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int rgb = pixels[i] & 0xFFFFFF;
                float r = ((rgb >> 16) & 0xFF) + current[x * 3];
                float g = ((rgb >> 8) & 0xFF) + current[x * 3 + 1];
                float b = (rgb & 0xFF) + current[x * 3 + 2];
                int ri = clamp255(Math.round(r));
                int gi = clamp255(Math.round(g));
                int bi = clamp255(Math.round(b));
                int idx = palette.nearest(
                    (ri << 16) | (gi << 8) | bi);
                indices[i] = (byte) idx;
                int chosen = palette.colors[idx];
                float er = ri - ((chosen >> 16) & 0xFF);
                float eg = gi - ((chosen >> 8) & 0xFF);
                float eb = bi - (chosen & 0xFF);
                if (x + 1 < width) {
                    current[(x + 1) * 3] += er * 7f / 16f;
                    current[(x + 1) * 3 + 1] += eg * 7f / 16f;
                    current[(x + 1) * 3 + 2] += eb * 7f / 16f;
                }
                if (x > 0) {
                    next[(x - 1) * 3] += er * 3f / 16f;
                    next[(x - 1) * 3 + 1] += eg * 3f / 16f;
                    next[(x - 1) * 3 + 2] += eb * 3f / 16f;
                }
                next[x * 3] += er * 5f / 16f;
                next[x * 3 + 1] += eg * 5f / 16f;
                next[x * 3 + 2] += eb * 5f / 16f;
                if (x + 1 < width) {
                    next[(x + 1) * 3] += er / 16f;
                    next[(x + 1) * 3 + 1] += eg / 16f;
                    next[(x + 1) * 3 + 2] += eb / 16f;
                }
            }
            float[] swap = current;
            current = next;
            next = swap;
            java.util.Arrays.fill(next, 0f);
        }
        return indices;
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    // ------------------------------------------------------------ palette

    static final class Palette {
        final int[] colors;
        Palette(int[] colors) { this.colors = colors; }
        int nearest(int rgb) {
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            int best = 0;
            long bestDist = Long.MAX_VALUE;
            for (int i = 0; i < colors.length; i++) {
                int cr = (colors[i] >> 16) & 0xFF;
                int cg = (colors[i] >> 8) & 0xFF;
                int cb = colors[i] & 0xFF;
                long dr = r - cr, dg = g - cg, db = b - cb;
                long d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
                if (d < bestDist) { bestDist = d; best = i; }
            }
            return best;
        }
    }

    private static final class Box {
        final List<Integer> pixels = new ArrayList<>();
        int rMin = 255, rMax = 0, gMin = 255, gMax = 0, bMin = 255, bMax = 0;
        void add(int rgb) {
            pixels.add(rgb);
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            rMin = Math.min(rMin, r); rMax = Math.max(rMax, r);
            gMin = Math.min(gMin, g); gMax = Math.max(gMax, g);
            bMin = Math.min(bMin, b); bMax = Math.max(bMax, b);
        }
        int range() {
            return Math.max(rMax - rMin,
                Math.max(gMax - gMin, bMax - bMin));
        }
        int average() {
            long r = 0, g = 0, b = 0;
            for (int rgb : pixels) {
                r += (rgb >> 16) & 0xFF;
                g += (rgb >> 8) & 0xFF;
                b += rgb & 0xFF;
            }
            int n = Math.max(1, pixels.size());
            return ((int) (r / n) << 16) | ((int) (g / n) << 8)
                | (int) (b / n);
        }
    }

    /** Palette from frames sampled across the whole clip,
     *  so a colour that only appears late still gets a
     *  palette entry instead of shifting mid-GIF. */
    public static Palette paletteFromSamples(
            List<int[]> samples, int maxColors) {
        List<Integer> all = new ArrayList<>();
        if (samples != null) {
            int total = 0;
            for (int[] sample : samples) {
                if (sample != null) total += sample.length;
            }
            int step = Math.max(1, total / 60000);
            for (int[] sample : samples) {
                if (sample == null) continue;
                for (int i = 0; i < sample.length; i += step) {
                    all.add(sample[i] & 0xFFFFFF);
                }
            }
        }
        if (all.isEmpty()) all.add(0);
        return medianCut(all, maxColors);
    }

    private static Palette samplePalette(FrameSource source,
            int frameCount, int pixelsPerFrame, int maxColors)
            throws IOException {
        int sampleFrames = Math.min(frameCount, 16);
        List<int[]> samples = new ArrayList<>();
        for (int s = 0; s < sampleFrames; s++) {
            int index = sampleFrames == 1 ? 0
                : (int) Math.round(s * (frameCount - 1.0)
                    / (sampleFrames - 1));
            int[] frame = source.frame(index);
            if (frame == null || frame.length < pixelsPerFrame) {
                throw new IOException("Frame " + (index + 1)
                    + " could not be read.");
            }
            samples.add(frame);
        }
        return paletteFromSamples(samples, maxColors);
    }

    static Palette medianCut(int[] argb, int count) {
        return medianCut(argb, count, 256);
    }

    static Palette medianCut(int[] argb, int count, int maxColors) {
        int step = Math.max(1, count / 20000);
        List<Integer> sampled = new ArrayList<>();
        for (int i = 0; i < count; i += step) {
            sampled.add(argb[i] & 0xFFFFFF);
        }
        return medianCut(sampled, maxColors);
    }

    private static Palette medianCut(List<Integer> sampled,
            int maxColors) {
        Box first = new Box();
        for (int rgb : sampled) first.add(rgb);
        List<Box> boxes = new ArrayList<>();
        boxes.add(first);
        int limit = Math.max(2, Math.min(256, maxColors));
        while (boxes.size() < limit) {
            Box target = null;
            for (Box box : boxes) {
                if (box.pixels.size() > 1 && box.range() > 0
                        && (target == null || box.range() > target.range())) {
                    target = box;
                }
            }
            if (target == null) break;
            int rRange = target.rMax - target.rMin;
            int gRange = target.gMax - target.gMin;
            int bRange = target.bMax - target.bMin;
            final int shift = rRange >= gRange && rRange >= bRange ? 16
                : gRange >= bRange ? 8 : 0;
            target.pixels.sort((x, y) ->
                Integer.compare((x >> shift) & 0xFF, (y >> shift) & 0xFF));
            int mid = target.pixels.size() / 2;
            Box a = new Box(), b = new Box();
            for (int i = 0; i < target.pixels.size(); i++) {
                (i < mid ? a : b).add(target.pixels.get(i));
            }
            boxes.remove(target);
            boxes.add(a);
            boxes.add(b);
        }
        int[] colors = new int[boxes.size()];
        for (int i = 0; i < boxes.size(); i++) colors[i] = boxes.get(i).average();
        return new Palette(colors);
    }

    // ------------------------------------------------------------ parse

    /** Read back dims, loop and per-frame delays. Throws on
     *  anything that is not a complete GIF89a. */
    public static Parsed parse(byte[] gif) throws IOException {
        if (gif == null) throw new IOException("Not a GIF file.");
        return parse(new java.io.ByteArrayInputStream(gif));
    }

    /** Streaming read-back: image data is skipped, never
     *  held, so a large GIF verifies in bounded memory. */
    public static Parsed parse(java.io.InputStream in)
            throws IOException {
        byte[] header = readFully(in, 13);
        if (header[0] != 'G' || header[1] != 'I'
                || header[2] != 'F') {
            throw new IOException("Not a GIF file.");
        }
        Parsed parsed = new Parsed();
        parsed.width = u16(header, 6);
        parsed.height = u16(header, 8);
        int packed = header[10] & 0xFF;
        if ((packed & 0x80) != 0) {
            skipFully(in, 3L * (1 << ((packed & 0x07) + 1)));
        }
        int pendingDelay = -1;
        while (true) {
            int marker = in.read();
            if (marker < 0) {
                throw new IOException("GIF is incomplete.");
            }
            if (marker == 0x3B) {
                return parsed;
            } else if (marker == 0x21) {
                int label = in.read();
                if (label < 0) {
                    throw new IOException("GIF is incomplete.");
                }
                if (label == 0xF9) {
                    byte[] block = readSubBlock(in);
                    if (block.length >= 3) {
                        pendingDelay = u16(block, 1);
                    }
                    skipSubBlocks(in);
                } else if (label == 0xFF) {
                    byte[] app = readSubBlock(in);
                    String name = new String(app,
                        java.nio.charset.StandardCharsets
                            .US_ASCII);
                    byte[] sub = readSubBlock(in);
                    if (name.startsWith("NETSCAPE")
                            && sub.length >= 3
                            && (sub[0] & 0xFF) == 1) {
                        parsed.loop = u16(sub, 1);
                    }
                    skipSubBlocks(in);
                } else {
                    skipSubBlocks(in);
                }
            } else if (marker == 0x2C) {
                byte[] descriptor = readFully(in, 9);
                int imagePacked = descriptor[8] & 0xFF;
                if ((imagePacked & 0x80) != 0) {
                    skipFully(in,
                        3L * (1 << ((imagePacked & 0x07) + 1)));
                }
                if (in.read() < 0) {
                    throw new IOException("GIF is incomplete.");
                }
                skipSubBlocks(in);
                parsed.delaysCs.add(
                    pendingDelay >= 0 ? pendingDelay : 0);
                pendingDelay = -1;
            } else {
                throw new IOException(
                    "GIF structure is damaged.");
            }
        }
    }

    private static int u16(byte[] data, int pos) {
        return (data[pos] & 0xFF)
            | ((data[pos + 1] & 0xFF) << 8);
    }

    private static byte[] readFully(java.io.InputStream in,
            int count) throws IOException {
        byte[] data = new byte[count];
        int read = 0;
        while (read < count) {
            int n = in.read(data, read, count - read);
            if (n <= 0) {
                throw new IOException("GIF is incomplete.");
            }
            read += n;
        }
        return data;
    }

    private static void skipFully(java.io.InputStream in,
            long count) throws IOException {
        long left = count;
        byte[] buf = new byte[8192];
        while (left > 0) {
            int n = in.read(buf, 0,
                (int) Math.min(buf.length, left));
            if (n <= 0) {
                throw new IOException("GIF is incomplete.");
            }
            left -= n;
        }
    }

    private static byte[] readSubBlock(java.io.InputStream in)
            throws IOException {
        int size = in.read();
        if (size < 0) {
            throw new IOException("GIF is incomplete.");
        }
        return size == 0 ? new byte[0] : readFully(in, size);
    }

    private static void skipSubBlocks(java.io.InputStream in)
            throws IOException {
        while (true) {
            int size = in.read();
            if (size < 0) {
                throw new IOException("GIF is incomplete.");
            }
            if (size == 0) return;
            skipFully(in, size);
        }
    }

    // ------------------------------------------------------------ LZW

    private static void lzw(OutputStream out, byte[] indices, int minCodeSize)
            throws IOException {
        out.write(minCodeSize);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int clear = 1 << minCodeSize;
        int eoi = clear + 1;
        Map<Integer, Integer> table = new HashMap<>();
        int nextCode = eoi + 1;
        int codeSize = minCodeSize + 1;
        BitWriter bits = new BitWriter(data);
        bits.write(clear, codeSize);
        int prefix = indices[0] & 0xFF;
        for (int i = 1; i < indices.length; i++) {
            int k = indices[i] & 0xFF;
            int key = (prefix << 8) | k;
            Integer code = table.get(key);
            if (code != null) {
                prefix = code;
            } else {
                bits.write(prefix, codeSize);
                if (nextCode < 4096) {
                    table.put(key, nextCode++);
                    if (nextCode > (1 << codeSize) && codeSize < 12) {
                        codeSize++;
                    }
                } else {
                    bits.write(clear, codeSize);
                    table.clear();
                    nextCode = eoi + 1;
                    codeSize = minCodeSize + 1;
                }
                prefix = k;
            }
        }
        bits.write(prefix, codeSize);
        bits.write(eoi, codeSize);
        bits.flush();
        byte[] bytes = data.toByteArray();
        for (int off = 0; off < bytes.length; off += 255) {
            int len = Math.min(255, bytes.length - off);
            out.write(len);
            out.write(bytes, off, len);
        }
        out.write(0);
    }

    private static final class BitWriter {
        private final ByteArrayOutputStream out;
        private int buffer = 0;
        private int bitsInBuffer = 0;
        BitWriter(ByteArrayOutputStream out) { this.out = out; }
        void write(int code, int size) {
            buffer |= code << bitsInBuffer;
            bitsInBuffer += size;
            while (bitsInBuffer >= 8) {
                out.write(buffer & 0xFF);
                buffer >>>= 8;
                bitsInBuffer -= 8;
            }
        }
        void flush() {
            if (bitsInBuffer > 0) out.write(buffer & 0xFF);
            buffer = 0;
            bitsInBuffer = 0;
        }
    }

    private static void writeAscii(OutputStream out, String s)
            throws IOException {
        for (int i = 0; i < s.length(); i++) out.write(s.charAt(i));
    }

    private static void writeShort(OutputStream out, int v)
            throws IOException {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }
}
