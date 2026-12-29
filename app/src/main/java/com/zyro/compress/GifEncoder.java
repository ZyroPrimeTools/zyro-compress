package com.zyro.compress;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Genuine animated GIF89a encoder: median-cut 256 colour palette per
 * frame plus LZW compression, Netscape loop extension. Pure Java so
 * the encoder itself is unit tested off-device. Frames are ARGB ints.
 */
public final class GifEncoder {
    private GifEncoder() {}

    public interface FrameSource {
        /** ARGB pixels, length width*height, or null to stop. */
        int[] frame(int index);
    }

    public static void encode(OutputStream out, int width, int height,
                              int frameCount, int delayCs,
                              FrameSource source) throws IOException {
        encode(out, width, height, frameCount, delayCs, source,
            256, false);
    }

    /**
     * Encode with a real colour count and optional Floyd-Steinberg
     * dithering. The local colour table written per frame is the
     * chosen size, so fewer colours truly make a smaller file.
     */
    public static void encode(OutputStream out, int width, int height,
                              int frameCount, int delayCs,
                              FrameSource source, int maxColors,
                              boolean dither) throws IOException {
        if (width <= 0 || height <= 0 || frameCount <= 0) {
            throw new IOException("Nothing to encode.");
        }
        writeAscii(out, "GIF89a");
        writeShort(out, width);
        writeShort(out, height);
        out.write(0x70); // no global colour table, 8 bit colour res
        out.write(0);    // background
        out.write(0);    // aspect
        // Netscape loop forever
        out.write(0x21); out.write(0xFF); out.write(11);
        writeAscii(out, "NETSCAPE2.0");
        out.write(3); out.write(1);
        writeShort(out, 0);
        out.write(0);

        for (int i = 0; i < frameCount; i++) {
            int[] pixels = source.frame(i);
            if (pixels == null || pixels.length < width * height) {
                if (i == 0) throw new IOException("No frames could be read.");
                break;
            }
            int colors = Logic.normalizeGifColors(maxColors);
            Palette palette = medianCut(pixels, width * height,
                colors);
            byte[] indices = dither
                ? ditherIndices(pixels, width, height, palette)
                : nearestIndices(pixels, width * height, palette);
            // Graphic control extension
            out.write(0x21); out.write(0xF9); out.write(4);
            out.write(0); // disposal none, no transparency
            writeShort(out, Math.max(2, delayCs));
            out.write(0);
            out.write(0);
            // Image descriptor with local colour table at the
            // chosen size: descriptor low bits are log2(size) - 1.
            int tableSize = Logic.normalizeGifColors(maxColors);
            int tableBits = Integer.numberOfTrailingZeros(tableSize);
            out.write(0x2C);
            writeShort(out, 0); writeShort(out, 0);
            writeShort(out, width); writeShort(out, height);
            out.write(0x80 | (tableBits - 1));
            for (int c = 0; c < tableSize; c++) {
                int rgb = c < palette.colors.length ? palette.colors[c] : 0;
                out.write((rgb >> 16) & 0xFF);
                out.write((rgb >> 8) & 0xFF);
                out.write(rgb & 0xFF);
            }
            lzw(out, indices, Math.max(2, tableBits));
        }
        out.write(0x3B);
        out.flush();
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

    /**
     * Floyd-Steinberg error diffusion: the colour error of each
     * pixel is pushed to neighbours, so gradients stay smooth
     * even at 32 colours instead of banding.
     */
    private static byte[] ditherIndices(int[] pixels, int width,
                                        int height,
                                        Palette palette) {
        int count = width * height;
        float[] work = new float[count * 3];
        for (int i = 0; i < count; i++) {
            int rgb = pixels[i] & 0xFFFFFF;
            work[i * 3] = (rgb >> 16) & 0xFF;
            work[i * 3 + 1] = (rgb >> 8) & 0xFF;
            work[i * 3 + 2] = rgb & 0xFF;
        }
        byte[] indices = new byte[count];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int r = clamp255(Math.round(work[i * 3]));
                int g = clamp255(Math.round(work[i * 3 + 1]));
                int b = clamp255(Math.round(work[i * 3 + 2]));
                int idx = palette.nearest((r << 16) | (g << 8) | b);
                indices[i] = (byte) idx;
                int chosen = palette.colors[idx];
                float er = r - ((chosen >> 16) & 0xFF);
                float eg = g - ((chosen >> 8) & 0xFF);
                float eb = b - (chosen & 0xFF);
                spread(work, width, height, x + 1, y,
                    er, eg, eb, 7f / 16f);
                spread(work, width, height, x - 1, y + 1,
                    er, eg, eb, 3f / 16f);
                spread(work, width, height, x, y + 1,
                    er, eg, eb, 5f / 16f);
                spread(work, width, height, x + 1, y + 1,
                    er, eg, eb, 1f / 16f);
            }
        }
        return indices;
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static void spread(float[] work, int width, int height,
                               int x, int y, float er, float eg,
                               float eb, float factor) {
        if (x < 0 || x >= width || y < 0 || y >= height) return;
        int i = (y * width + x) * 3;
        work[i] += er * factor;
        work[i + 1] += eg * factor;
        work[i + 2] += eb * factor;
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

    static Palette medianCut(int[] argb, int count) {
        return medianCut(argb, count, 256);
    }

    static Palette medianCut(int[] argb, int count, int maxColors) {
        // Sample for speed on large frames.
        int step = Math.max(1, count / 20000);
        Box first = new Box();
        for (int i = 0; i < count; i += step) first.add(argb[i] & 0xFFFFFF);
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
