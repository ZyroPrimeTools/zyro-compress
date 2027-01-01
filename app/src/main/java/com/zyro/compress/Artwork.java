package com.zyro.compress;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.LruCache;

/**
 * The app's own premium thumbnail artwork (v1.14.37, owner
 * screenshot: audio files with no cover of their own showed a
 * plain grey speaker on a pale tile). A file with no embedded
 * picture now gets artwork made for it: a rich diagonal
 * gradient chosen from its name (same file, same colours,
 * every time; different files, different colours), soft glow,
 * a glass circle with a clean music note and a wave of bars
 * seeded by the name, and the file's first letter large and
 * faint behind it. A real embedded cover always wins; this is
 * only the honest stand-in, never presented as the file's own
 * picture. Video and image placeholders use the same family
 * (play / picture glyph) so no grey tile is left anywhere.
 *
 * Generated bitmaps are cached by kind+name in a small bounded
 * cache, so scrolling a grid of coverless audio stays fast and
 * never regenerates the same artwork.
 */
final class Artwork {

    private Artwork() {}

    /** Premium gradient pairs (deep -> bright). Samsung-blue
     *  family with violet/indigo/cyan neighbours; no pink, no
     *  orange, no green theme colour (owner rules). */
    static final int[][] PALETTES = {
        {0xFF12275E, 0xFF2F7CF6}, // Samsung blue
        {0xFF241259, 0xFF7A4FE0}, // violet
        {0xFF0B2E4F, 0xFF1FA8C9}, // deep cyan
        {0xFF1B1450, 0xFF4A5FE0}, // indigo
        {0xFF33104A, 0xFF9A4FD0}, // plum
        {0xFF0E2A3A, 0xFF2E8FB8}, // steel teal-blue
        {0xFF101E4A, 0xFF3E9BE0}, // sky navy
        {0xFF2A0E44, 0xFF6A4FE0}, // royal purple
        {0xFF0A2E3E, 0xFF1F8FC9}, // steel blue
        {0xFF1E1040, 0xFF845EF0}, // lavender deep
        {0xFF0C2450, 0xFF2F6FE0}, // cobalt
        {0xFF2E1245, 0xFF7A5FE0}, // deep violet
    };

    private static final LruCache<String, Bitmap> CACHE =
        new LruCache<String, Bitmap>(16 * 1024 * 1024) {
            @Override protected int sizeOf(String key,
                    Bitmap bmp) {
                return bmp.getByteCount();
            }
        };

    /** Artwork for a file name and kind ("audio"/"video"/
     *  "image"), square, cached. Size is bucketed so grid,
     *  list, queue and player share one bitmap family. */
    static Bitmap forFile(String name, String kind, int sizePx) {
        int size = sizePx <= 160 ? 192 : 384;
        String key = "v2|" + kind + "|" + size + "|"
            + (name == null ? "" : name);
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap bmp = draw(name, kind, size);
        CACHE.put(key, bmp);
        return bmp;
    }

    private static Bitmap draw(String name, String kind, int s) {
        int[] pal = PALETTES[Logic.artworkPaletteIndex(
            name, PALETTES.length)];
        Bitmap bmp = Bitmap.createBitmap(s, s,
            Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Rich diagonal gradient.
        p.setShader(new LinearGradient(0, 0, s, s,
            new int[]{pal[0], pal[1]},
            new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        p.setShader(null);

        // Soft glow top-right, gentle shade bottom-left.
        p.setShader(new RadialGradient(s * 0.82f, s * 0.12f,
            s * 0.75f, 0x33FFFFFF, 0x00FFFFFF,
            Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        p.setShader(new RadialGradient(s * 0.05f, s * 0.98f,
            s * 0.8f, 0x44000000, 0x00000000,
            Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        p.setShader(null);

        // Fine diagonal sheen lines, barely there
        // (v1.14.40 owner pics: they were too visible).
        p.setColor(0x08FFFFFF);
        p.setStrokeWidth(Math.max(1f, s * 0.005f));
        for (int i = -1; i < 4; i++) {
            float x = s * (i * 0.30f);
            c.drawLine(x, s, x + s * 0.55f, 0, p);
        }

        // First letter, large and faint, per-file identity.
        String letter = Logic.artworkLetter(name);
        if (!letter.isEmpty()) {
            Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
            lp.setColor(0x14FFFFFF);
            lp.setFakeBoldText(true);
            lp.setTextSize(s * 0.62f);
            lp.setTextAlign(Paint.Align.CENTER);
            c.drawText(letter, s * 0.78f,
                s * 0.52f - (lp.ascent() + lp.descent()) / 2f,
                lp);
        }

        // Glass circle in the middle.
        float cx = s * 0.5f, cy = s * 0.44f, r = s * 0.235f;
        p.setColor(0x33FFFFFF);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.008f));
        p.setColor(0x66FFFFFF);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(Color.WHITE);
        if ("video".equals(kind)) {
            Path tri = new Path();
            tri.moveTo(cx - r * 0.32f, cy - r * 0.48f);
            tri.lineTo(cx - r * 0.32f, cy + r * 0.48f);
            tri.lineTo(cx + r * 0.55f, cy);
            tri.close();
            c.drawPath(tri, p);
        } else if ("image".equals(kind)) {
            // Sun + mountains, clean and simple.
            c.drawCircle(cx + r * 0.34f, cy - r * 0.34f,
                r * 0.20f, p);
            Path m = new Path();
            m.moveTo(cx - r * 0.62f, cy + r * 0.45f);
            m.lineTo(cx - r * 0.18f, cy - r * 0.12f);
            m.lineTo(cx + r * 0.10f, cy + r * 0.20f);
            m.lineTo(cx + r * 0.34f, cy - r * 0.02f);
            m.lineTo(cx + r * 0.62f, cy + r * 0.45f);
            m.close();
            c.drawPath(m, p);
        } else {
            drawNote(c, p, cx, cy, r);
        }

        // Wave of bars along the bottom, seeded by the name,
        // audio only (video/image keep a clean foot so the
        // duration and name badges stay readable).
        if ("audio".equals(kind)) {
            int[] heights = Logic.artworkWaveHeights(name, 17);
            float barW = s * 0.026f;
            float gap = s * 0.021f;
            float total = heights.length * barW
                + (heights.length - 1) * gap;
            float x = (s - total) / 2f;
            float base = s * 0.88f;
            p.setColor(0xB3FFFFFF);
            for (int h : heights) {
                float bh = s * (0.035f + 0.11f * h / 100f);
                c.drawRoundRect(new RectF(x, base - bh,
                    x + barW, base), barW / 2f, barW / 2f, p);
                x += barW + gap;
            }
        }
        return bmp;
    }

    /** A clean double music note centred in the glass circle. */
    private static void drawNote(Canvas c, Paint p,
            float cx, float cy, float r) {
        float stemW = r * 0.13f;
        float top = cy - r * 0.52f;
        float leftX = cx - r * 0.34f;
        float rightX = cx + r * 0.34f;
        // Beam joining the stems, slightly slanted.
        Path beam = new Path();
        beam.moveTo(leftX, top + r * 0.10f);
        beam.lineTo(rightX + stemW, top - r * 0.06f);
        beam.lineTo(rightX + stemW, top + r * 0.16f);
        beam.lineTo(leftX, top + r * 0.32f);
        beam.close();
        c.drawPath(beam, p);
        // Stems.
        c.drawRect(leftX, top + r * 0.10f, leftX + stemW,
            cy + r * 0.34f, p);
        c.drawRect(rightX, top - r * 0.02f, rightX + stemW,
            cy + r * 0.22f, p);
        // Note heads, tilted ovals.
        c.save();
        c.rotate(-18, leftX, cy + r * 0.42f);
        c.drawOval(new RectF(leftX - r * 0.30f, cy + r * 0.26f,
            leftX + r * 0.16f, cy + r * 0.58f), p);
        c.restore();
        c.save();
        c.rotate(-18, rightX, cy + r * 0.30f);
        c.drawOval(new RectF(rightX - r * 0.30f, cy + r * 0.14f,
            rightX + r * 0.16f, cy + r * 0.46f), p);
        c.restore();
    }
}
