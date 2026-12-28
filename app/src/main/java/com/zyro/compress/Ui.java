package com.zyro.compress;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Locked design system: deep navy, blue, violet, pink Liquid Glass.
 * No green anywhere. Compact cards, hairline borders, one primary
 * gradient button per screen.
 */
public final class Ui {
    private Ui() {}

    public static final int BLUE = 0xFF2F7BFF;
    public static final int VIOLET = 0xFF7C5CFF;
    public static final int PINK = 0xFFE84FA3;

    public static final class Palette {
        public final boolean dark;
        public final int bgTop, bgBottom, text, muted, card, cardBorder, chip;
        Palette(boolean dark, int bgTop, int bgBottom, int text, int muted,
                int card, int cardBorder, int chip) {
            this.dark = dark; this.bgTop = bgTop; this.bgBottom = bgBottom;
            this.text = text; this.muted = muted; this.card = card;
            this.cardBorder = cardBorder; this.chip = chip;
        }
    }

    public static final Palette DARK = new Palette(true,
        0xFF0B0B22, 0xFF070714, 0xFFF4F4FF, 0xFFA9A9CC,
        0x14FFFFFF, 0x2BFFFFFF, 0x1AFFFFFF);
    public static final Palette LIGHT = new Palette(false,
        0xFFF4F5FC, 0xFFE9EBF8, 0xFF14142E, 0xFF5B5B7A,
        0xB3FFFFFF, 0x1A14142E, 0x1414142E);

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static GradientDrawable gradient(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{BLUE, VIOLET, PINK});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable glass(Context c, Palette p, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.card);
        d.setCornerRadius(dp(c, radiusDp));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        return d;
    }

    public static GradientDrawable solid(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static TextView text(Context c, String s, float sizeSp, int color,
                                boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",
            bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Gradient wordmark text via shader, measured after layout. */
    public static TextView gradientText(Context c, String s, float sizeSp) {
        TextView t = text(c, s, sizeSp, Color.WHITE, true);
        t.post(() -> {
            float w = Math.max(1, t.getWidth());
            t.getPaint().setShader(new LinearGradient(0, 0, w, 0,
                new int[]{BLUE, VIOLET, PINK}, null, Shader.TileMode.CLAMP));
            t.invalidate();
        });
        return t;
    }

    public static TextView sectionLabel(Context c, Palette p, String s) {
        TextView t = text(c, s.toUpperCase(), 11, p.muted, true);
        t.setLetterSpacing(0.14f);
        return t;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static View spacer(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(lp(1, dp(c, heightDp)));
        return v;
    }

    public static View hSpacer(Context c, int widthDp) {
        View v = new View(c);
        v.setLayoutParams(lp(dp(c, widthDp), 1));
        return v;
    }

    /** Frosted glass card container. */
    public static LinearLayout card(Context c, Palette p) {
        LinearLayout l = column(c);
        l.setBackground(glass(c, p, 22));
        int pad = dp(c, 16);
        l.setPadding(pad, pad, pad, pad);
        l.setLayoutParams(matchWrap());
        return l;
    }

    public static TextView primaryButton(Context c, String label,
                                         View.OnClickListener click) {
        TextView b = text(c, label, 15.5f, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(gradient(c, 17));
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54)));
        b.setOnClickListener(click);
        b.setClickable(true);
        return b;
    }

    public static TextView tonalButton(Context c, Palette p, String label,
                                       View.OnClickListener click) {
        TextView b = text(c, label, 13.5f, p.text, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.chip);
        d.setCornerRadius(dp(c, 14));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        b.setBackground(d);
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 44)));
        b.setOnClickListener(click);
        b.setClickable(true);
        return b;
    }

    public static TextView chip(Context c, Palette p, String label,
                                boolean selected, View.OnClickListener click) {
        TextView b = text(c, label, 12.5f, selected ? Color.WHITE : p.text, true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        if (selected) {
            b.setBackground(gradient(c, 999));
        } else {
            GradientDrawable d = new GradientDrawable();
            d.setColor(p.chip);
            d.setCornerRadius(dp(c, 999));
            d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
            b.setBackground(d);
        }
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        LinearLayout.LayoutParams params =
            lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 38));
        params.setMargins(0, 0, dp(c, 8), dp(c, 8));
        b.setLayoutParams(params);
        b.setOnClickListener(click);
        b.setClickable(true);
        return b;
    }

    public static TextView passBadge(Context c, boolean pass) {
        TextView b = text(c, pass ? "PASS ✓" : "OVER LIMIT", 11, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(pass ? gradient(c, 999)
            : solid(c, 0xFF6B4FA1, 999));
        b.setPadding(dp(c, 11), dp(c, 5), dp(c, 11), dp(c, 5));
        b.setLayoutParams(lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    /** Gradient icon tile with a white system glyph. */
    public static FrameLayout iconTile(Context c, int drawableRes, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{0x592F7BFF, 0x59E84FA3});
        d.setCornerRadius(dp(c, sizeDp * 0.32f));
        d.setStroke(Math.max(1, dp(c, 1)), 0x24FFFFFF);
        f.setBackground(d);
        f.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        ImageView iv = new ImageView(c);
        iv.setImageResource(drawableRes);
        iv.setColorFilter(Color.WHITE);
        int pad = dp(c, sizeDp * 0.26f);
        iv.setPadding(pad, pad, pad, pad);
        f.addView(iv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        return f;
    }

    /** Ambient backdrop: vertical navy gradient plus soft colour glows. */
    public static final class Backdrop extends FrameLayout {
        private final Palette p;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Backdrop(Context c, Palette p) {
            super(c);
            this.p = p;
            setWillNotDraw(false);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                p.bgTop, p.bgBottom, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            float a = p.dark ? 0.20f : 0.14f;
            glow(canvas, w * 0.05f, h * 0.02f, w * 0.85f, BLUE, a);
            glow(canvas, w * 1.0f, h * 0.32f, w * 0.8f, PINK, a * 0.8f);
            glow(canvas, w * 0.4f, h * 1.02f, w * 0.9f, VIOLET, a * 0.7f);
        }
        private void glow(Canvas canvas, float x, float y, float r,
                          int color, float alpha) {
            int c = Color.argb((int) (alpha * 255), Color.red(color),
                Color.green(color), Color.blue(color));
            paint.setShader(new RadialGradient(x, y, r,
                c, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, paint);
        }
    }

    /**
     * Logo A: white play triangle squeezed between two rounded bars on a
     * blue to violet to pink gradient. squeeze 0..1 animates the bars in.
     */
    public static final class LogoView extends View {
        private float squeeze = 0f;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public LogoView(Context c) { super(c); }
        public void setSqueeze(float s) { squeeze = s; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float r = w * 0.27f;
            RectF rect = new RectF(0, 0, w, h);
            paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{BLUE, VIOLET, PINK}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, paint);
            // top glass light
            paint.setShader(new LinearGradient(0, 0, 0, h * 0.45f,
                0x33FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.save();
            Path clip = new Path();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawRect(0, 0, w, h * 0.45f, paint);
            canvas.restore();
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            float barW = w * 0.52f, barH = h * 0.085f, cx = w / 2f;
            float topY = h * (0.215f + 0.045f * squeeze);
            float botY = h * (0.70f - 0.045f * squeeze);
            canvas.drawRoundRect(new RectF(cx - barW / 2, topY,
                cx + barW / 2, topY + barH), barH / 2, barH / 2, paint);
            canvas.drawRoundRect(new RectF(cx - barW / 2, botY,
                cx + barW / 2, botY + barH), barH / 2, barH / 2, paint);
            Path play = new Path();
            play.moveTo(w * 0.415f, h * 0.375f);
            play.lineTo(w * 0.665f, h * 0.5f);
            play.lineTo(w * 0.415f, h * 0.625f);
            play.quadTo(w * 0.385f, h * 0.64f, w * 0.385f, h * 0.60f);
            play.lineTo(w * 0.385f, h * 0.40f);
            play.quadTo(w * 0.385f, h * 0.36f, w * 0.415f, h * 0.375f);
            play.close();
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.008f));
            paint.setColor(0x40FFFFFF);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    public static LogoView logo(Context c, int sizeDp) {
        LogoView v = new LogoView(c);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }
}
