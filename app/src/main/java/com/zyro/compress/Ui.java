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
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.app.Dialog;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.SeekBar;
import android.widget.VideoView;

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

    // Design tokens, one source for every screen and sheet.
    public static final int RADIUS_CARD = 22;
    public static final int RADIUS_SHEET = 26;
    public static final int RADIUS_CHIP = 999;
    public static final int SPACE_PAGE = 20;
    public static final int SPACE_SECTION = 16;
    public static final int TOUCH_MIN = 48; // Material minimum touch target

    /** Opaque sheet surface. Background never shows through a sheet. */
    public static GradientDrawable sheetSurface(Context c, Palette p) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            p.dark ? new int[]{0xFF202B40, 0xFF121A2B}
                   : new int[]{0xFFFFFFFF, 0xFFF7F9FF});
        d.setCornerRadius(dp(c, RADIUS_SHEET));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        return d;
    }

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
        0xFF11182A, 0xFF090F1D, 0xFFF7F8FC, 0xFFB7C0D2,
        0x20FFFFFF, 0x55FFFFFF, 0x26FFFFFF);
    public static final Palette LIGHT = new Palette(false,
        0xFFF4F6FC, 0xFFE9EDF8, 0xFF111827, 0xFF525D73,
        0xFFFFFFFF, 0x3D465B78, 0xFFE9EDF7);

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
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            p.dark ? new int[]{0x24FFFFFF, 0x14FFFFFF}
                   : new int[]{0xFFFFFFFF, 0xFFF7F9FE});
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
        t.setLineSpacing(0f, 1.12f);
        t.setLetterSpacing(bold ? -0.01f : 0f);
        return t;
    }

    /** Gradient wordmark text via shader, measured after layout. */
    public static TextView gradientText(Context c, String s, float sizeSp) {
        TextView t = text(c, s, sizeSp, Color.WHITE, true);
        Runnable paintShader = () -> {
            float w = Math.max(1, t.getWidth());
            t.getPaint().setShader(new LinearGradient(0, 0, w, 0,
                new int[]{BLUE, VIOLET, PINK}, null, Shader.TileMode.CLAMP));
            t.invalidate();
        };
        t.post(paintShader);
        t.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, orr, ob) -> {
            if (r - l != orr - ol) paintShader.run();
        });
        return t;
    }

    public static TextView sectionLabel(Context c, Palette p, String s) {
        TextView t = text(c, s.toUpperCase(), 11, p.muted, true);
        t.setLetterSpacing(0.14f);
        // Breathing room is part of the label itself, so no screen
        // can glue SORT or TYPE to the chip row above it again.
        t.setPadding(dp(c, 2), dp(c, Logic.SECTION_LABEL_TOP_DP),
            dp(c, 2), dp(c, Logic.SECTION_LABEL_BOTTOM_DP));
        return t;
    }

    /** Slim drawn surface inside a full 48dp touch box. */
    public static InsetDrawable slimSurface(Context c,
            android.graphics.drawable.Drawable surface, int insetDp) {
        return new InsetDrawable(surface, 0, dp(c, insetDp), 0,
            dp(c, insetDp));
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
        l.setElevation(dp(c, p.dark ? 8 : 7));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            l.setOutlineAmbientShadowColor(p.dark ? 0xFF000000 : 0xFF52627A);
            l.setOutlineSpotShadowColor(p.dark ? 0xFF000000 : 0xFF52627A);
        }
        pressable(l);
        return l;
    }

    public static TextView primaryButton(Context c, String label,
                                         View.OnClickListener click) {
        TextView b = text(c, label, 15.5f, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(gradient(c, 17));
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54)));
        ripple(b, null, 17);
        pressable(b);
        b.setOnClickListener(v -> {
            if (c instanceof MainActivity) ((MainActivity) c).haptic(v);
            click.onClick(v);
        });
        b.setClickable(true);
        return b;
    }

    /** Primary button in its disabled state: muted surface, muted
     *  text, same size, no ripple, no click. A full-gradient button
     *  must never look ready when its action cannot run yet. */
    public static TextView primaryButtonDisabled(Context c, Palette p,
                                                 String label) {
        TextView b = text(c, label, 15.5f, p.muted, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.dark ? 0x14FFFFFF : 0x0F14142E);
        d.setCornerRadius(dp(c, 17));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        b.setBackground(d);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54)));
        b.setEnabled(false);
        b.setClickable(false);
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
        b.setBackground(slimSurface(c, d, Logic.TONAL_VISUAL_INSET_DP));
        b.setSingleLine(true);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, TOUCH_MIN)));
        slimRipple(b, p, 14, Logic.TONAL_VISUAL_INSET_DP);
        b.setPadding(dp(c, Logic.TONAL_H_PADDING_DP), 0,
            dp(c, Logic.TONAL_H_PADDING_DP), 0);
        pressable(b);
        b.setOnClickListener(v -> {
            if (c instanceof MainActivity) ((MainActivity) c).hapticTick(v);
            click.onClick(v);
        });
        b.setClickable(true);
        return b;
    }

    /** Full width tonal action, exactly primary button size. Dialog
     *  and sheet pairs use this so Cancel/Later is never the small
     *  poor relation beside a big confirming button. */
    public static TextView tonalButtonFull(Context c, Palette p,
                                           String label,
                                           View.OnClickListener click) {
        TextView b = tonalButton(c, p, label, click);
        b.setTextSize(15.5f);
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.dark ? 0x1FFFFFFF : 0x1414142E);
        d.setCornerRadius(dp(c, Logic.DIALOG_BUTTON_RADIUS_DP));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        b.setBackground(d);
        ripple(b, p, Logic.DIALOG_BUTTON_RADIUS_DP);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT,
            dp(c, Logic.DIALOG_BUTTON_HEIGHT_DP)));
        return b;
    }

    /**
     * Material switch drawn in one view: on is gradient track with
     * knob right and a check, off is muted track with knob left and
     * a cross. The old pill plus knob child broke because screen
     * reset zeroed the knob translation, leaving a gradient track
     * with the knob left, unreadable as on or off. Drawing state
     * here can never be reset away.
     */
    public static final class ToggleView extends View {
        private boolean on;
        private float fraction;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator animator;
        public ToggleView(Context c, Palette p, boolean initial) {
            super(c);
            on = initial;
            fraction = Logic.toggleKnobFraction(initial);
            // 60x48 hit area, 52x32 track drawn centred inside.
            setLayoutParams(lp(dp(c, Logic.TOGGLE_TOUCH_WIDTH_DP),
                dp(c, Logic.TOGGLE_TOUCH_HEIGHT_DP)));
            setMinimumWidth(dp(c, Logic.TOGGLE_TOUCH_WIDTH_DP));
            setMinimumHeight(dp(c, Logic.TOGGLE_TOUCH_HEIGHT_DP));
            setContentDescription(initial ? "On" : "Off");
            setClickable(true);
        }
        public boolean isOn() { return on; }
        public void setOn(boolean value, boolean animate) {
            on = value;
            setContentDescription(value ? "On" : "Off");
            float target = Logic.toggleKnobFraction(value);
            if (animator != null) animator.cancel();
            if (!animate) { fraction = target; invalidate(); return; }
            animator = ValueAnimator.ofFloat(fraction, target);
            animator.setDuration(180);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                fraction = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        @Override public void onInitializeAccessibilityNodeInfo(
                android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Switch");
            info.setCheckable(true);
            info.setChecked(on);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = Math.min(getWidth(),
                dp(getContext(), Logic.TOGGLE_WIDTH_DP));
            float h = Math.min(getHeight(),
                dp(getContext(), Logic.TOGGLE_HEIGHT_DP));
            float left = (getWidth() - w) / 2f;
            float top = (getHeight() - h) / 2f;
            float r = h / 2f;
            canvas.save();
            canvas.translate(left, top);
            if (fraction > 0.02f) {
                paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{BLUE, VIOLET, PINK}, null,
                    Shader.TileMode.CLAMP));
            } else {
                paint.setShader(null);
                paint.setColor(Logic.toggleTrackColor(false, true));
            }
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, paint);
            paint.setShader(null);
            float knobR = h / 2f - dp(getContext(), 4);
            float cx = r + fraction * (w - h);
            paint.setColor(Color.WHITE);
            paint.setShadowLayer(dp(getContext(), 3), 0,
                dp(getContext(), 1), 0x55000000);
            canvas.drawCircle(cx, r, knobR, paint);
            paint.clearShadowLayer();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(on ? VIOLET : 0xFF8A8AA8);
            float s = knobR * 0.42f;
            if (on) {
                canvas.drawLine(cx - s, r, cx - s * 0.25f, r + s * 0.8f, paint);
                canvas.drawLine(cx - s * 0.25f, r + s * 0.8f,
                    cx + s, r - s * 0.8f, paint);
            } else {
                canvas.drawLine(cx - s * 0.7f, r - s * 0.7f,
                    cx + s * 0.7f, r + s * 0.7f, paint);
                canvas.drawLine(cx + s * 0.7f, r - s * 0.7f,
                    cx - s * 0.7f, r + s * 0.7f, paint);
            }
            canvas.restore();
        }
    }

    /** Brand seek bar: violet thumb and progress, never system teal. */
    public static void styleSeekBar(SeekBar bar, Palette p) {
        bar.setProgressTintList(ColorStateList.valueOf(PINK));
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setProgressBackgroundTintList(
            ColorStateList.valueOf(p.dark ? 0x66FFFFFF : 0x443D465B));
        bar.setSplitTrack(false);
        bar.setPadding(dp(bar.getContext(), 14), 0,
            dp(bar.getContext(), 14), 0);
    }

    public static TextView chip(Context c, Palette p, String label,
                                boolean selected, View.OnClickListener click) {
        TextView b = text(c, label, Logic.CHIP_TEXT_SP,
            selected ? Color.WHITE : p.text, true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        android.graphics.drawable.Drawable surface;
        if (selected) {
            surface = gradient(c, Logic.CHIP_RADIUS_DP);
        } else {
            GradientDrawable d = new GradientDrawable();
            d.setColor(p.chip);
            d.setCornerRadius(dp(c, Logic.CHIP_RADIUS_DP));
            d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
            surface = d;
        }
        b.setBackground(slimSurface(c, surface,
            Logic.CHIP_VISUAL_INSET_DP));
        LinearLayout.LayoutParams params =
            lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, Logic.CHIP_HEIGHT_DP));
        params.setMargins(0, 0, dp(c, 8), 0);
        b.setLayoutParams(params);
        b.setSelected(selected);
        b.setContentDescription(label + (selected ? ", selected" : ""));
        slimRipple(b, p, Logic.CHIP_RADIUS_DP,
            Logic.CHIP_VISUAL_INSET_DP);
        // Padding AFTER the ripple background: setBackground applies
        // the drawable padding and wiped the side padding, so the
        // pill shrank to text width and text spilled past its
        // rounded ends (user 7:27 screenshots). Never reorder.
        b.setPadding(dp(c, Logic.CHIP_H_PADDING_DP), 0,
            dp(c, Logic.CHIP_H_PADDING_DP), 0);
        pressable(b);
        b.setOnClickListener(v -> {
            if (c instanceof MainActivity) ((MainActivity) c).hapticTick(v);
            click.onClick(v);
        });
        b.setClickable(true);
        return b;
    }

    public static TextView passBadge(Context c, Palette p, boolean pass) {
        return passBadge(c, p, pass, pass ? "PASS" : "OVER LIMIT");
    }

    public static TextView passBadge(Context c, Palette p, boolean pass,
                                     String label) {
        TextView b = text(c, label, 11, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        boolean dark = p == null || p.dark;
        GradientDrawable badge = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            pass ? (dark ? new int[]{0x402F7BFF, 0x40E84FA3}
                         : new int[]{0x2E2F7BFF, 0x38E84FA3})
                 : new int[]{0x406B4FA1, 0x406B4FA1});
        badge.setCornerRadius(dp(c, 10));
        badge.setStroke(Math.max(1, dp(c, 1)),
            pass ? (dark ? PINK : 0xFFC2187A) : 0xFF6B4FA1);
        b.setBackground(badge);
        b.setTextColor(pass ? (dark ? 0xFFF0A6CE : 0xFFB0126B)
                            : (dark ? Color.WHITE : 0xFF4A3577));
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
        private Palette from;
        private Palette to;
        private float blend = 1f;
        private ValueAnimator animator;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Backdrop(Context c, Palette p) {
            super(c);
            from = p;
            to = p;
            setWillNotDraw(false);
        }
        /** Crossfade the whole backdrop between themes, never a blink. */
        public void setPalette(Palette p, boolean animate) {
            if (p == to && blend >= 1f) return;
            if (animator != null) animator.cancel();
            from = currentPalette();
            to = p;
            if (!animate) {
                blend = 1f;
                from = p;
                invalidate();
                return;
            }
            blend = 0f;
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(220);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                blend = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(
                        android.animation.Animator animation) {
                    // Never rest at a partial blend: that is a
                    // half-dark, half-light ghost backdrop.
                    blend = 1f;
                    from = to;
                    invalidate();
                }
            });
            animator.start();
        }
        private Palette currentPalette() {
            if (blend >= 1f) return to;
            return new Palette(blend > 0.5f ? to.dark : from.dark,
                lerpColor(from.bgTop, to.bgTop, blend),
                lerpColor(from.bgBottom, to.bgBottom, blend),
                to.text, to.muted, to.card, to.cardBorder, to.chip);
        }
        private static int lerpColor(int a, int b, float t) {
            return Color.argb(
                Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            int top = lerpColor(from.bgTop, to.bgTop, blend);
            int bottom = lerpColor(from.bgBottom, to.bgBottom, blend);
            paint.setShader(new LinearGradient(0, 0, 0, h,
                top, bottom, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            float darkMix = (from.dark ? 1f - blend : 0f)
                + (to.dark ? blend : 0f);
            float a = 0.035f + 0.025f * darkMix;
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

    /** Letterspaced small label, board style. */
    public static TextView spacedLabel(Context c, String s, float sizeSp,
                                       int color, float spacing) {
        TextView t = text(c, s, sizeSp, color, true);
        t.setLetterSpacing(spacing);
        return t;
    }

    /**
     * Premium press effect: a soft highlight clipped to the exact
     * rounded shape of the card, row, chip or button. It never grows
     * into a big circle across the whole card on hold.
     */
    public static void ripple(View v, Palette p) {
        ripple(v, p, 18);
    }

    /**
     * Cancel any running animator and restore the resting transform.
     * Android does not run end actions on cancel, so every cancel in
     * the app goes through here or a partial alpha/scale survives as
     * a blurry ghost.
     */
    public static void resetView(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.animate().setListener(null);
        v.setAlpha(Logic.REST_ALPHA);
        v.setScaleX(Logic.REST_SCALE);
        v.setScaleY(Logic.REST_SCALE);
        v.setTranslationX(Logic.REST_TRANSLATION);
        v.setTranslationY(Logic.REST_TRANSLATION);
    }

    /** Reset a whole subtree before it leaves the window. */
    public static void resetTree(View v) {
        if (v == null) return;
        resetView(v);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                resetTree(group.getChildAt(i));
            }
        }
    }

    /** setBackground applies the drawable padding over the view
     *  padding. Preserve the view padding so text never loses its
     *  side space and spills past a pill or card edge. */
    public static void setBackgroundKeepPadding(View v,
            android.graphics.drawable.Drawable d) {
        int l = v.getPaddingLeft(), t = v.getPaddingTop();
        int r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setBackground(d);
        v.setPadding(l, t, r, b);
    }

    public static void ripple(View v, Palette p, float radiusDp) {
        // Wrapping a ripple in another ripple doubles the hold glow.
        if (v.getBackground() instanceof RippleDrawable) return;
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(v.getContext(), radiusDp));
        boolean dark = p == null || p.dark;
        RippleDrawable ripple = new RippleDrawable(
            ColorStateList.valueOf(dark ? 0x2EFFFFFF : 0x1F14142E),
            v.getBackground(), mask);
        setBackgroundKeepPadding(v, ripple);
    }

    /** Ripple clipped to the slim drawn surface, not touch box. */
    public static void slimRipple(View v, Palette p, float radiusDp,
                                  int insetDp) {
        if (v.getBackground() instanceof RippleDrawable) return;
        GradientDrawable maskShape = new GradientDrawable();
        maskShape.setColor(Color.WHITE);
        maskShape.setCornerRadius(dp(v.getContext(), radiusDp));
        android.graphics.drawable.Drawable mask = insetDp > 0
            ? new InsetDrawable(maskShape, 0,
                dp(v.getContext(), insetDp), 0,
                dp(v.getContext(), insetDp))
            : maskShape;
        boolean dark = p == null || p.dark;
        setBackgroundKeepPadding(v, new RippleDrawable(
            ColorStateList.valueOf(dark ? 0x2EFFFFFF : 0x1F14142E),
            v.getBackground(), mask));
    }

    /** Foreground version for custom-drawn surfaces like the hero. */
    public static void foregroundRipple(View v, float radiusDp) {
        if (v.getForeground() instanceof RippleDrawable) return;
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(v.getContext(), radiusDp));
        v.setForeground(new RippleDrawable(
            ColorStateList.valueOf(0x33FFFFFF), null, mask));
    }

    /**
     * Gentle press scale, the way premium apps answer a touch.
     * Small controls only: scaling a large card blurs its text and
     * shows the backdrop at its edges, which reads as a blurry
     * double screen on hold. Large surfaces answer with the clipped
     * ripple alone. Every exit path (up, cancel, drag out, detach)
     * restores scale 1, so a cancelled animator can never leave a
     * view shrunk or translucent.
     */
    public static void pressable(View v) {
        v.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    resetView(view);
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    resetView(view);
                }
            });
        v.setOnTouchListener((view, event) -> {
            if (!view.isClickable() || !view.isEnabled()) return false;
            boolean reduce = view.getContext() instanceof MainActivity
                && !((MainActivity) view.getContext()).motionEnabled();
            if (reduce) return false;
            float density = view.getResources().getDisplayMetrics().density;
            float target = Logic.pressScaleFor(
                Math.round(view.getWidth() / density),
                Math.round(view.getHeight() / density));
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (target >= 1f) break;
                    view.animate().cancel();
                    view.setAlpha(Logic.REST_ALPHA);
                    view.animate().scaleX(target).scaleY(target)
                        .setDuration(90)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float x = event.getX(), y = event.getY();
                    boolean inside = x >= 0 && y >= 0
                        && x <= view.getWidth() && y <= view.getHeight();
                    if (!inside) settlePress(view);
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    settlePress(view);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private static void settlePress(View view) {
        view.animate().cancel();
        view.setAlpha(Logic.REST_ALPHA);
        if (view.getScaleX() == 1f && view.getScaleY() == 1f) return;
        view.animate().scaleX(1f).scaleY(1f)
            .setDuration(140)
            .setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> resetView(view))
            .start();
    }

    /**
     * One consistent gradient line-icon set drawn on canvas, replacing
     * dated system glyphs. Names: compress, trim, convert, history,
     * home, files, settings, bell, play, scan, batch, custom, resize,
     * audio, gif, speed, compare, search, chevron, share, trash, check,
     * plus, spark, clock, folder, sliders, star, info, x, arrow.
     */
    public static final class IconView extends View {
        private String name;
        public void setIconName(String n) { name = n; invalidate(); }
        private final int color; // 0 = gradient
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public IconView(Context c, String name, int color) {
            super(c);
            this.name = name;
            this.color = color;
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            canvas.translate((w - 24 * u) / 2f, (h - 24 * u) / 2f);
            canvas.scale(u, u);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            if (color == 0) {
                paint.setShader(new LinearGradient(0, 0, 24, 24,
                    new int[]{BLUE, VIOLET, PINK}, null,
                    Shader.TileMode.CLAMP));
            } else {
                paint.setShader(null);
                paint.setColor(color);
            }
            Path p = new Path();
            switch (name) {
                case "compress":
                    line(canvas, 5, 5, 19, 5); line(canvas, 5, 19, 19, 19);
                    p.moveTo(10, 9); p.lineTo(16, 12); p.lineTo(10, 15);
                    p.close(); fillPath(canvas, p); break;
                case "trim":
                    circle(canvas, 6, 7, 2.6f); circle(canvas, 6, 17, 2.6f);
                    line(canvas, 8.2f, 8.6f, 20, 18);
                    line(canvas, 8.2f, 15.4f, 20, 6); break;
                case "convert":
                    p.moveTo(4, 8); p.lineTo(16, 8);
                    p.moveTo(13, 4.5f); p.lineTo(16.5f, 8); p.lineTo(13, 11.5f);
                    p.moveTo(20, 16); p.lineTo(8, 16);
                    p.moveTo(11, 12.5f); p.lineTo(7.5f, 16); p.lineTo(11, 19.5f);
                    canvas.drawPath(p, paint); break;
                case "history":
                case "clock":
                    circle(canvas, 12, 12, 8.5f);
                    line(canvas, 12, 7.5f, 12, 12); line(canvas, 12, 12, 15.5f, 14);
                    break;
                case "home":
                    p.moveTo(4, 11); p.lineTo(12, 4); p.lineTo(20, 11);
                    p.moveTo(6.5f, 9.5f); p.lineTo(6.5f, 20); p.lineTo(17.5f, 20);
                    p.lineTo(17.5f, 9.5f);
                    canvas.drawPath(p, paint); break;
                case "files":
                case "folder":
                    p.moveTo(3.5f, 7); p.lineTo(9, 7); p.lineTo(11, 9.5f);
                    p.lineTo(20.5f, 9.5f); p.lineTo(20.5f, 18.5f);
                    p.lineTo(3.5f, 18.5f); p.close();
                    canvas.drawPath(p, paint); break;
                case "settings":
                case "sliders":
                    line(canvas, 4, 7, 20, 7); line(canvas, 4, 12, 20, 12);
                    line(canvas, 4, 17, 20, 17);
                    circle(canvas, 9, 7, 2.2f); circle(canvas, 15, 12, 2.2f);
                    circle(canvas, 8, 17, 2.2f); break;
                case "bell":
                    p.moveTo(6, 16); p.lineTo(6, 11);
                    p.cubicTo(6, 7, 8.5f, 4.5f, 12, 4.5f);
                    p.cubicTo(15.5f, 4.5f, 18, 7, 18, 11);
                    p.lineTo(18, 16); p.lineTo(20, 18.5f); p.lineTo(4, 18.5f);
                    p.close(); canvas.drawPath(p, paint);
                    line(canvas, 10, 21, 14, 21); break;
                case "play":
                    p.moveTo(8, 5.5f); p.lineTo(19, 12); p.lineTo(8, 18.5f);
                    p.close(); fillPath(canvas, p); break;
                case "pause": {
                    Paint.Style oldStyle = paint.getStyle();
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(new RectF(7, 5, 10.5f, 19),
                        1.2f, 1.2f, paint);
                    canvas.drawRoundRect(new RectF(13.5f, 5, 17, 19),
                        1.2f, 1.2f, paint);
                    paint.setStyle(oldStyle);
                    break;
                }
                case "rewind":
                    p.moveTo(11, 6); p.lineTo(5, 12); p.lineTo(11, 18);
                    p.close(); fillPath(canvas, p);
                    p.reset();
                    p.moveTo(19, 6); p.lineTo(13, 12); p.lineTo(19, 18);
                    p.close(); fillPath(canvas, p); break;
                case "forward":
                    p.moveTo(13, 6); p.lineTo(19, 12); p.lineTo(13, 18);
                    p.close(); fillPath(canvas, p);
                    p.reset();
                    p.moveTo(5, 6); p.lineTo(11, 12); p.lineTo(5, 18);
                    p.close(); fillPath(canvas, p); break;
                case "fullscreen":
                    p.moveTo(4, 9); p.lineTo(4, 4); p.lineTo(9, 4);
                    p.moveTo(15, 4); p.lineTo(20, 4); p.lineTo(20, 9);
                    p.moveTo(20, 15); p.lineTo(20, 20); p.lineTo(15, 20);
                    p.moveTo(9, 20); p.lineTo(4, 20); p.lineTo(4, 15);
                    canvas.drawPath(p, paint); break;
                case "scan":
                    circle(canvas, 11, 11, 6.5f);
                    line(canvas, 16, 16, 20.5f, 20.5f); break;
                case "batch":
                    rect(canvas, 4, 8, 13, 20, 2.5f);
                    p.moveTo(8, 8); p.lineTo(8, 5.5f);
                    p.quadTo(8, 4, 9.5f, 4); p.lineTo(18.5f, 4);
                    p.quadTo(20, 4, 20, 5.5f); p.lineTo(20, 15);
                    canvas.drawPath(p, paint); break;
                case "custom":
                    line(canvas, 12, 4, 12, 20); line(canvas, 4, 12, 20, 12);
                    circle(canvas, 12, 12, 8.5f); break;
                case "resize":
                    p.moveTo(9, 4); p.lineTo(4, 4); p.lineTo(4, 9);
                    p.moveTo(15, 20); p.lineTo(20, 20); p.lineTo(20, 15);
                    p.moveTo(4, 4); p.lineTo(10, 10);
                    p.moveTo(20, 20); p.lineTo(14, 14);
                    canvas.drawPath(p, paint); break;
                case "audio":
                    p.moveTo(4, 10); p.lineTo(8, 10); p.lineTo(14, 5);
                    p.lineTo(14, 19); p.lineTo(8, 14); p.lineTo(4, 14);
                    p.close(); canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(17, 9); p.quadTo(19.5f, 12, 17, 15);
                    canvas.drawPath(p, paint); break;
                case "gif":
                    rect(canvas, 3.5f, 5, 20.5f, 19, 3);
                    p.moveTo(10, 9.5f); p.lineTo(15.5f, 12); p.lineTo(10, 14.5f);
                    p.close(); fillPath(canvas, p); break;
                case "speed":
                    p.moveTo(4, 18); p.arcTo(new RectF(4, 5, 20, 21), 180, 180);
                    canvas.drawPath(p, paint);
                    line(canvas, 12, 13, 16, 8.5f);
                    circle(canvas, 12, 13, 1.4f); break;
                case "compare":
                    rect(canvas, 3.5f, 5, 11, 19, 2);
                    rect(canvas, 13, 5, 20.5f, 19, 2); break;
                case "search":
                    circle(canvas, 11, 11, 6.5f);
                    line(canvas, 16, 16, 20.5f, 20.5f); break;
                case "back":
                    p.moveTo(15, 5); p.lineTo(8, 12); p.lineTo(15, 19);
                    canvas.drawPath(p, paint); break;
                case "chevron":
                    p.moveTo(9, 5); p.lineTo(16, 12); p.lineTo(9, 19);
                    canvas.drawPath(p, paint); break;
                case "share":
                    line(canvas, 12, 15, 12, 4);
                    p.moveTo(7.5f, 8); p.lineTo(12, 3.5f); p.lineTo(16.5f, 8);
                    canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(5, 13); p.lineTo(5, 19.5f); p.lineTo(19, 19.5f);
                    p.lineTo(19, 13); canvas.drawPath(p, paint); break;
                case "trash":
                    line(canvas, 4, 7, 20, 7);
                    p.moveTo(6, 7); p.lineTo(7, 20); p.lineTo(17, 20);
                    p.lineTo(18, 7); canvas.drawPath(p, paint);
                    line(canvas, 9.5f, 7, 9.5f, 4.5f);
                    line(canvas, 14.5f, 7, 14.5f, 4.5f); break;
                case "check":
                    p.moveTo(4.5f, 12.5f); p.lineTo(9.5f, 17.5f);
                    p.lineTo(19.5f, 6.5f); canvas.drawPath(p, paint); break;
                case "plus":
                    line(canvas, 12, 5, 12, 19); line(canvas, 5, 12, 19, 12);
                    break;
                case "spark":
                    p.moveTo(12, 3.5f); p.lineTo(14, 10); p.lineTo(20.5f, 12);
                    p.lineTo(14, 14); p.lineTo(12, 20.5f); p.lineTo(10, 14);
                    p.lineTo(3.5f, 12); p.lineTo(10, 10); p.close();
                    canvas.drawPath(p, paint); break;
                case "star":
                    p.moveTo(12, 4); p.lineTo(14.6f, 9.6f); p.lineTo(20.5f, 10.2f);
                    p.lineTo(16, 14); p.lineTo(17.4f, 20); p.lineTo(12, 16.8f);
                    p.lineTo(6.6f, 20); p.lineTo(8, 14); p.lineTo(3.5f, 10.2f);
                    p.lineTo(9.4f, 9.6f); p.close();
                    canvas.drawPath(p, paint); break;
                case "info":
                    circle(canvas, 12, 12, 8.5f);
                    line(canvas, 12, 11, 12, 16.5f);
                    circle(canvas, 12, 7.8f, 0.6f); break;
                case "x":
                    line(canvas, 6, 6, 18, 18); line(canvas, 18, 6, 6, 18);
                    break;
                case "arrow":
                    line(canvas, 4, 12, 19, 12);
                    p.moveTo(14, 6); p.lineTo(20, 12); p.lineTo(14, 18);
                    canvas.drawPath(p, paint); break;
                case "shield":
                    p.moveTo(12, 3.5f); p.lineTo(19, 6);
                    p.lineTo(19, 12);
                    p.cubicTo(19, 16.5f, 16, 19.5f, 12, 21);
                    p.cubicTo(8, 19.5f, 5, 16.5f, 5, 12);
                    p.lineTo(5, 6); p.close();
                    canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(8.8f, 12); p.lineTo(11.2f, 14.4f);
                    p.lineTo(15.4f, 9.6f);
                    canvas.drawPath(p, paint);
                    break;
                case "lock":
                    rect(canvas, 5, 10.5f, 19, 20, 2.5f);
                    p.moveTo(8, 10.5f); p.lineTo(8, 8);
                    p.cubicTo(8, 5.2f, 9.8f, 3.8f, 12, 3.8f);
                    p.cubicTo(14.2f, 3.8f, 16, 5.2f, 16, 8);
                    p.lineTo(16, 10.5f);
                    canvas.drawPath(p, paint);
                    circle(canvas, 12, 15.2f, 1.3f);
                    break;
                case "gauge":
                    rect(canvas, 4, 6, 20, 18, 3);
                    line(canvas, 4, 12, 20, 12); break;
                default:
                    circle(canvas, 12, 12, 7);
            }
        }
        private void line(Canvas c, float x1, float y1, float x2, float y2) {
            c.drawLine(x1, y1, x2, y2, paint);
        }
        private void circle(Canvas c, float x, float y, float r) {
            c.drawCircle(x, y, r, paint);
        }
        private void rect(Canvas c, float l, float t, float r, float b,
                          float rad) {
            c.drawRoundRect(new RectF(l, t, r, b), rad, rad, paint);
        }
        private void fillPath(Canvas c, Path p) {
            Paint.Style old = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(p, paint);
            paint.setStyle(old);
        }
    }

    public static IconView icon(Context c, String name, int sizeDp) {
        IconView v = new IconView(c, name, 0);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    public static IconView icon(Context c, String name, int sizeDp, int color) {
        IconView v = new IconView(c, name, color);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** Glass icon tile with a gradient line icon, board style. */
    public static FrameLayout iconTile2(Context c, Palette p, String name,
                                        int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            p.dark ? new int[]{0x2E2F7BFF, 0x2EE84FA3}
                   : new int[]{0x592F7BFF, 0x59E84FA3});
        d.setCornerRadius(dp(c, sizeDp * 0.32f));
        d.setStroke(Math.max(1, dp(c, 1)),
            p.dark ? 0x33FFFFFF : 0x407C5CFF);
        f.setBackground(d);
        f.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        IconView iv = icon(c, name, Math.round(sizeDp * 0.58f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(c, Math.round(sizeDp * 0.58f)),
            dp(c, Math.round(sizeDp * 0.58f)));
        lp.gravity = Gravity.CENTER;
        f.addView(iv, lp);
        return f;
    }

    /**
     * Platform Pass hero background: rich gradient, big translucent
     * play ribbon sweeping from the right, soft glow, hairline border.
     */
    public static final class HeroView extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean flip;
        public HeroView(Context c) { this(c, false); }
        public HeroView(Context c, boolean flip) {
            super(c);
            this.flip = flip;
            setWillNotDraw(false);
            setElevation(dp(c, 10));
            pressable(this);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float r = dp(getContext(), 26);
            RectF rect = new RectF(0, 0, w, h);
            Path clip = new Path();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            paint.setShader(new LinearGradient(flip ? w : 0, 0, flip ? 0 : w, h,
                new int[]{0xFF173FA8, 0xFF2563EB, 0xFF6D3DF5, 0xFFD6338F},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            // sweeping play ribbon
            Path ribbon = new Path();
            ribbon.moveTo(w * 0.58f, h * 1.05f);
            ribbon.cubicTo(w * 0.72f, h * 0.55f, w * 0.80f, h * 0.42f,
                w * 1.02f, h * 0.30f);
            ribbon.lineTo(w * 1.02f, h * 0.72f);
            ribbon.cubicTo(w * 0.86f, h * 0.82f, w * 0.76f, h * 0.95f,
                w * 0.72f, h * 1.05f);
            ribbon.close();
            paint.setShader(new LinearGradient(w * 0.55f, h, w, 0,
                new int[]{0x00FFFFFF, 0x59FFFFFF, 0x26FFFFFF}, null,
                Shader.TileMode.CLAMP));
            canvas.drawPath(ribbon, paint);
            // play triangle ghost, kept small and soft so the card
            // never looks like a big empty triangle
            Path play = new Path();
            play.moveTo(w * 0.79f, h * 0.27f);
            play.lineTo(w * 0.93f, h * 0.50f);
            play.lineTo(w * 0.79f, h * 0.73f);
            play.close();
            paint.setShader(null);
            paint.setColor(0x1FFFFFFF);
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.004f));
            paint.setColor(0x2EFFFFFF);
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.FILL);
            // top light
            paint.setShader(new LinearGradient(0, 0, 0, h * 0.5f,
                0x2EFFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h * 0.5f, paint);
            canvas.restore();
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(getContext(), 1)));
            paint.setColor(0x40FFFFFF);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** Bottom wave glow for splash, board style. */
    public static final class WaveView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public WaveView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            Path wave = new Path();
            wave.moveTo(0, h);
            wave.cubicTo(w * 0.25f, h * 0.25f, w * 0.45f, h * 0.9f,
                w * 0.72f, h * 0.45f);
            wave.cubicTo(w * 0.88f, h * 0.2f, w * 0.96f, h * 0.35f, w, h * 0.3f);
            wave.lineTo(w, h);
            wave.close();
            paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x332F7BFF, 0x337C5CFF, 0x33E84FA3}, null,
                Shader.TileMode.CLAMP));
            canvas.drawPath(wave, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.004f));
            paint.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{BLUE, VIOLET, PINK}, null, Shader.TileMode.CLAMP));
            Path edge = new Path();
            edge.moveTo(0, h);
            edge.cubicTo(w * 0.25f, h * 0.25f, w * 0.45f, h * 0.9f,
                w * 0.72f, h * 0.45f);
            edge.cubicTo(w * 0.88f, h * 0.2f, w * 0.96f, h * 0.35f, w, h * 0.3f);
            canvas.drawPath(edge, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }


    /**
     * Wrapping chip container. Chips never clip at the right edge:
     * when a chip does not fit, it moves to the next row. This replaces
     * horizontal chip scrollers, which cut chips in half on device.
     */
    public static final class FlowLayout extends ViewGroup {
        private final int hGap;
        private final int vGap;
        public FlowLayout(Context c) {
            super(c);
            hGap = dp(c, 8);
            // Chip touch boxes already carry the slim visual inset;
            // another row gap made stacked chips look oversized.
            vGap = dp(c, Logic.FLOW_ROW_GAP_DP);
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int maxW = MeasureSpec.getSize(widthSpec)
                - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                measureChild(child, widthSpec, heightSpec);
                int cw = child.getMeasuredWidth();
                int ch = child.getMeasuredHeight();
                if (x > 0 && x + cw > maxW) {
                    x = 0;
                    y += rowH + vGap;
                    rowH = 0;
                }
                x += cw + hGap;
                rowH = Math.max(rowH, ch);
            }
            int height = y + rowH + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                resolveSize(height, heightSpec));
        }
        @Override protected void onLayout(boolean changed, int l, int t,
                                          int r, int b) {
            int maxW = r - l - getPaddingLeft() - getPaddingRight();
            int x = getPaddingLeft();
            int y = getPaddingTop();
            int rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                int cw = child.getMeasuredWidth();
                int ch = child.getMeasuredHeight();
                if (x > getPaddingLeft()
                        && x - getPaddingLeft() + cw > maxW) {
                    x = getPaddingLeft();
                    y += rowH + vGap;
                    rowH = 0;
                }
                child.layout(x, y, x + cw, y + ch);
                x += cw + hGap;
                rowH = Math.max(rowH, ch);
            }
        }
    }

    public static FlowLayout flow(Context c) {
        FlowLayout f = new FlowLayout(c);
        f.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return f;
    }

    /**
     * Premium in-app back button: glass circle, gradient hairline ring,
     * clean chevron. Same on every screen.
     */
    public static final class BackButton extends FrameLayout {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public BackButton(Context c, Palette p) {
            super(c);
            palette = p;
            setWillNotDraw(false);
            setContentDescription("Back");
            setLayoutParams(lp(dp(c, TOUCH_MIN), dp(c, TOUCH_MIN)));
            setElevation(dp(c, 5));
            IconView chevron = icon(c, "back", 22,
                p.dark ? Color.WHITE : 0xFF14142E);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(c, 22), dp(c, 22));
            lp.gravity = Gravity.CENTER;
            addView(chevron, lp);
        }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w, h) / 2f - 1f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, w, h,
                palette.dark ? new int[]{0x2EFFFFFF, 0x14FFFFFF}
                             : new int[]{0xE6FFFFFF, 0xB3FFFFFF},
                null, Shader.TileMode.CLAMP));
            canvas.drawCircle(w / 2f, h / 2f, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(getContext(), 1)));
            paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x802F7BFF, 0x807C5CFF, 0x80E84FA3}, null,
                Shader.TileMode.CLAMP));
            canvas.drawCircle(w / 2f, h / 2f, r, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            super.onDraw(canvas);
        }
    }

    /**
     * Platform brand glyphs drawn as clean vectors in the design
     * system. Recognizable shapes and brand colors, no green, no
     * copied logo files. key comes from Logic.platformIconKey.
     */
    public static final class PlatformIconView extends View {
        private final String key;
        private final boolean onGradient;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public PlatformIconView(Context c, String key, boolean onGradient) {
            super(c);
            this.key = key;
            this.onGradient = onGradient;
        }
        private int brand() {
            if (onGradient) return Color.WHITE;
            switch (key) {
                case "telegram": return 0xFF2AABEE;
                case "facebook": return 0xFF3B82F6;
                case "messenger": return 0xFFA855F7;
                case "instagram": return PINK;
                case "tiktok": return 0xFFFE2C55;
                case "discord": return 0xFF5865F2;
                case "youtube": return 0xFFFF4E45;
                case "whatsapp": return 0xFF1287C9;
                case "github": return 0xFF9D8CFF;
                case "x": return 0xFFB9B9D9;
                default: return VIOLET;
            }
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            canvas.translate((w - 24 * u) / 2f, (h - 24 * u) / 2f);
            canvas.scale(u, u);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setShader(null);
            paint.setColor(brand());
            Path p = new Path();
            switch (key) {
                case "whatsapp": {
                    canvas.drawCircle(12, 11, 7.5f, paint);
                    p.moveTo(6.5f, 16.5f); p.lineTo(5, 20.5f);
                    p.lineTo(9.5f, 18.8f); canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(9.2f, 8.2f);
                    p.cubicTo(9.2f, 12.5f, 11.5f, 14.8f, 15.8f, 14.8f);
                    canvas.drawPath(p, paint);
                    break;
                }
                case "discord": {
                    p.moveTo(5, 6); p.lineTo(19, 6); p.lineTo(20, 17);
                    p.lineTo(15.5f, 20); p.lineTo(14.8f, 17.5f);
                    p.lineTo(9.2f, 17.5f); p.lineTo(8.5f, 20);
                    p.lineTo(4, 17); p.close();
                    canvas.drawPath(p, paint);
                    dot(canvas, 9, 12); dot(canvas, 15, 12);
                    break;
                }
                case "email": {
                    rect(canvas, 3.5f, 6, 20.5f, 18, 2.5f);
                    p.moveTo(4.5f, 7.5f); p.lineTo(12, 13);
                    p.lineTo(19.5f, 7.5f); canvas.drawPath(p, paint);
                    break;
                }
                case "tiktok": {
                    p.moveTo(14, 4); p.lineTo(14, 15);
                    canvas.drawPath(p, paint);
                    canvas.drawCircle(10.5f, 15.5f, 3.5f, paint);
                    p.reset();
                    p.moveTo(14, 4);
                    p.cubicTo(15, 7, 17, 8.5f, 20, 8.8f);
                    canvas.drawPath(p, paint);
                    break;
                }
                case "youtube": {
                    rect(canvas, 3, 6, 21, 18, 4.5f);
                    p.moveTo(10.2f, 9.3f); p.lineTo(15.8f, 12);
                    p.lineTo(10.2f, 14.7f); p.close();
                    fill(canvas, p);
                    break;
                }
                case "x": {
                    paint.setStrokeWidth(2.4f);
                    canvas.drawLine(5, 4.5f, 19, 19.5f, paint);
                    canvas.drawLine(19, 4.5f, 5, 19.5f, paint);
                    break;
                }
                case "instagram": {
                    rect(canvas, 4, 4, 20, 20, 5.5f);
                    canvas.drawCircle(12, 12, 3.8f, paint);
                    dot(canvas, 17.2f, 6.8f);
                    break;
                }
                case "telegram": {
                    canvas.drawCircle(12, 12, 9, paint);
                    p.moveTo(17.5f, 7.5f); p.lineTo(8, 11.8f);
                    p.lineTo(11.2f, 13.2f); p.lineTo(12.4f, 16.8f);
                    p.lineTo(14.6f, 14.2f); p.lineTo(17.5f, 7.5f);
                    canvas.drawPath(p, paint);
                    break;
                }
                case "facebook": {
                    canvas.drawCircle(12, 12, 9, paint);
                    p.moveTo(15, 8.5f); p.lineTo(13.2f, 8.5f);
                    p.cubicTo(11.8f, 8.5f, 11.2f, 9.4f, 11.2f, 10.8f);
                    p.lineTo(11.2f, 20);
                    canvas.drawPath(p, paint);
                    canvas.drawLine(8.8f, 13.2f, 14.2f, 13.2f, paint);
                    break;
                }
                case "messenger": {
                    p.moveTo(12, 4);
                    p.cubicTo(6.8f, 4, 3.8f, 7.6f, 3.8f, 12);
                    p.cubicTo(3.8f, 15, 5.4f, 17.4f, 8, 18.6f);
                    p.lineTo(7.6f, 21.4f); p.lineTo(11, 19.6f);
                    p.cubicTo(11.3f, 19.7f, 11.7f, 19.7f, 12, 19.7f);
                    p.cubicTo(17.2f, 19.7f, 20.2f, 16.2f, 20.2f, 12);
                    p.cubicTo(20.2f, 7.6f, 17.2f, 4, 12, 4);
                    p.close(); canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(8, 13.8f); p.lineTo(11.2f, 10.4f);
                    p.lineTo(13.2f, 12.6f); p.lineTo(16.2f, 9.8f);
                    canvas.drawPath(p, paint);
                    break;
                }
                case "github": {
                    canvas.drawCircle(12, 13, 7.5f, paint);
                    p.moveTo(6.2f, 8.2f); p.lineTo(5.4f, 4.6f);
                    p.lineTo(9, 6.2f);
                    p.moveTo(17.8f, 8.2f); p.lineTo(18.6f, 4.6f);
                    p.lineTo(15, 6.2f);
                    canvas.drawPath(p, paint);
                    dot(canvas, 9.4f, 12.6f); dot(canvas, 14.6f, 12.6f);
                    break;
                }
                case "bluesky": {
                    p.moveTo(12, 11);
                    p.cubicTo(9, 6.5f, 5.5f, 5, 4, 6);
                    p.cubicTo(5, 11, 7.5f, 15, 12, 17);
                    p.cubicTo(16.5f, 15, 19, 11, 20, 6);
                    p.cubicTo(18.5f, 5, 15, 6.5f, 12, 11);
                    canvas.drawPath(p, paint);
                    break;
                }
                case "reels": {
                    rect(canvas, 5, 4, 19, 20, 3.5f);
                    canvas.drawLine(5, 8.5f, 19, 8.5f, paint);
                    p.moveTo(10.2f, 11.2f); p.lineTo(15, 14);
                    p.lineTo(10.2f, 16.8f); p.close();
                    fill(canvas, p);
                    break;
                }
                case "stories": {
                    canvas.drawCircle(12, 12, 8.5f, paint);
                    canvas.drawCircle(12, 12, 4.2f, paint);
                    break;
                }
                case "target": {
                    canvas.drawCircle(12, 12, 8.5f, paint);
                    canvas.drawCircle(12, 12, 4.5f, paint);
                    dot(canvas, 12, 12);
                    break;
                }
                case "star": {
                    p.moveTo(12, 4); p.lineTo(14.6f, 9.6f);
                    p.lineTo(20.5f, 10.2f); p.lineTo(16, 14);
                    p.lineTo(17.4f, 20); p.lineTo(12, 16.8f);
                    p.lineTo(6.6f, 20); p.lineTo(8, 14);
                    p.lineTo(3.5f, 10.2f); p.lineTo(9.4f, 9.6f);
                    p.close(); canvas.drawPath(p, paint);
                    break;
                }
                default: {
                    canvas.drawCircle(12, 12, 7.5f, paint);
                    p.moveTo(9.8f, 9.5f); p.lineTo(15.2f, 12);
                    p.lineTo(9.8f, 14.5f); p.close();
                    fill(canvas, p);
                }
            }
        }
        private void dot(Canvas c, float x, float y) {
            Paint.Style old = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(x, y, 1.15f, paint);
            paint.setStyle(old);
        }
        private void rect(Canvas c, float l, float t, float r, float b,
                          float rad) {
            c.drawRoundRect(new RectF(l, t, r, b), rad, rad, paint);
        }
        private void fill(Canvas c, Path p) {
            Paint.Style old = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(p, paint);
            paint.setStyle(old);
        }
    }

    public static PlatformIconView platformIcon(Context c, String key,
                                                int sizeDp,
                                                boolean onGradient) {
        PlatformIconView v = new PlatformIconView(c, key, onGradient);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /**
     * Shared preview player: poster thumb, play/pause, seek bar,
     * 10s skip both ways, time, fullscreen. Used by setup and tools.
     * Releases itself when detached so screens never leak a player.
     */
    public static final class PlayerView extends FrameLayout {
        private final VideoView video;
        private final ImageView poster;
        private boolean previewFailed = false;
        private final SeekBar seek;
        private final TextView time;
        private final IconView playBtn;
        private IconView centerPlay;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private boolean scrubbing;
        private final Uri uri;
        private long lastToggleMs = 0;
        private boolean fullscreenOpen = false;
        // Speed chip, auto-hide controls, buffering, aspect overlay,
        // trim selection loop. No alpha animation anywhere: the bar
        // shows and hides instantly, never a ghost fade.
        private android.media.MediaPlayer mediaPlayer;
        private float speed = 1f;
        private TextView speedChip;
        private LinearLayout controlBar;
        private android.widget.ProgressBar bufferingView;
        private boolean buffering = false;
        private long lastControlTouchMs =
            android.os.SystemClock.elapsedRealtime();
        private AspectOverlay aspectOverlay;
        private long rangeStartMs = -1;
        private long rangeEndMs = -1;

        interface PanListener { void onPan(float panX, float panY); }
        /** True while the activity moves this player into a rebuilt
         *  screen, so detach must not kill playback or flash black. */
        boolean reuseDetach = false;

        Uri playerUri() { return uri; }

        void setPlayerHeight(int heightDp) {
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(getContext(), heightDp)));
        }

        /** Seek the preview, used by trim handles and manual time. */
        public void seekToMs(long ms) {
            poster.setVisibility(GONE);
            video.seekTo((int) Math.max(0, ms));
            showControls();
            update();
        }

        public int positionMs() {
            return Math.max(0, video.getCurrentPosition());
        }

        public boolean isPlayingNow() { return video.isPlaying(); }

        /** Preview at the chosen Speed tool value, live. */
        public void setPreviewSpeed(float value) {
            speed = Logic.clampSpeed(value);
            if (speedChip != null) {
                speedChip.setText(Logic.playerSpeedLabel(speed));
            }
            applySpeed();
        }

        public float previewSpeed() { return speed; }

        public void pauseNow() {
            video.pause();
            stopRange();
            showControls();
            update();
        }

        /** Play only the trim selection, looping until paused. */
        public void playRange(long startMs, long endMs) {
            rangeStartMs = startMs;
            rangeEndMs = endMs;
            poster.setVisibility(GONE);
            video.seekTo((int) Math.max(0, startMs));
            video.start();
            showControls();
            update();
        }

        public void stopRange() {
            rangeStartMs = -1;
            rangeEndMs = -1;
        }

        public boolean rangeActive() { return rangeEndMs > rangeStartMs
            && rangeStartMs >= 0; }

        /**
         * Live aspect preview over the player: crop rectangle with
         * drag pan, or the sharp-frame rectangle for Blur and
         * Matte. Aspect 0 clears it.
         */
        public void setAspectOverlay(int aspect, int fitMode,
                                     int srcW, int srcH,
                                     float panX, float panY,
                                     PanListener listener) {
            if (aspect == 0 || srcW <= 0 || srcH <= 0) {
                if (aspectOverlay != null) {
                    aspectOverlay.setVisibility(GONE);
                }
                return;
            }
            if (aspectOverlay == null) {
                aspectOverlay = new AspectOverlay(getContext());
                FrameLayout.LayoutParams olp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
                olp.setMargins(0, 0, 0, dp(getContext(), 76));
                addView(aspectOverlay, olp);
                // Controls bar stays on top of the overlay.
                if (controlBar != null) bringChildToFront(controlBar);
            if (centerPlay != null) bringChildToFront(centerPlay);
            if (controlBar != null) bringChildToFront(controlBar);
            }
            aspectOverlay.setVisibility(VISIBLE);
            aspectOverlay.configure(aspect, fitMode, srcW, srcH,
                panX, panY, listener);
        }

        /** Crop and fit frame drawn over the live video. */
        final class AspectOverlay extends View {
            private int aspect, fitMode, srcW, srcH;
            private float panX, panY;
            private PanListener listener;
            private float downX, downY, startPanX, startPanY;
            private boolean dragged;
            private final Paint scrim = new Paint();
            private final Paint border = new Paint();
            private final Paint labelPaint = new Paint();

            AspectOverlay(Context c) {
                super(c);
                scrim.setColor(0x8C05050F);
                border.setColor(VIOLET);
                border.setStyle(Paint.Style.STROKE);
                border.setStrokeWidth(dp(c, 2));
                border.setAntiAlias(true);
                labelPaint.setColor(Color.WHITE);
                labelPaint.setTextSize(dp(c, 12));
                labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
                labelPaint.setAntiAlias(true);
                setContentDescription("Aspect preview, drag to pan");
            }

            void configure(int aspect, int fitMode, int srcW, int srcH,
                           float panX, float panY,
                           PanListener listener) {
                this.aspect = aspect;
                this.fitMode = fitMode;
                this.srcW = srcW;
                this.srcH = srcH;
                this.panX = panX;
                this.panY = panY;
                this.listener = listener;
                // Blur preview keeps the fill visible under a
                // lighter scrim; crop and matte mask solidly.
                scrim.setColor(fitMode == Logic.FIT_BLUR
                    ? 0x5905050F : 0x8C05050F);
                invalidate();
            }

            /** Displayed video rectangle, fit centred in the view. */
            private RectF videoRect() {
                float vw = getWidth(), vh = getHeight();
                float scale = Math.min(vw / srcW, vh / srcH);
                float w = srcW * scale, h = srcH * scale;
                float left = (vw - w) / 2f, top = (vh - h) / 2f;
                return new RectF(left, top, left + w, top + h);
            }

            private RectF frameRect(RectF video) {
                if (fitMode == Logic.FIT_CROP) {
                    int[] r = Logic.cropRect(srcW, srcH, aspect,
                        panX, panY);
                    float sx = video.width() / srcW;
                    float sy = video.height() / srcH;
                    return new RectF(video.left + r[0] * sx,
                        video.top + r[1] * sy,
                        video.left + (r[0] + r[2]) * sx,
                        video.top + (r[1] + r[3]) * sy);
                }
                // Blur and Matte: target frame fills the video
                // height or width, sharp frame sits inside it.
                double ratio = Logic.aspectRatio(aspect);
                float tw, th;
                if (video.width() / video.height() > ratio) {
                    th = video.height();
                    tw = (float) (th * ratio);
                } else {
                    tw = video.width();
                    th = (float) (tw / ratio);
                }
                float tl = video.centerX() - tw / 2f;
                float tt = video.centerY() - th / 2f;
                float[] inner = Logic.fitInnerRect(srcW, srcH, aspect);
                return new RectF(tl + inner[0] * tw,
                    tt + inner[1] * th,
                    tl + inner[2] * tw,
                    tt + inner[3] * th);
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (srcW <= 0 || getWidth() <= 0) return;
                RectF video = videoRect();
                RectF frame = frameRect(video);
                // Solid scrim outside the kept frame. This is a
                // static mask, not an animated alpha fade.
                canvas.drawRect(video.left, video.top,
                    video.right, frame.top, scrim);
                canvas.drawRect(video.left, frame.bottom,
                    video.right, video.bottom, scrim);
                canvas.drawRect(video.left, frame.top,
                    frame.left, frame.bottom, scrim);
                canvas.drawRect(frame.right, frame.top,
                    video.right, frame.bottom, scrim);
                canvas.drawRect(frame, border);
                String label = Logic.aspectLabel(aspect) + " "
                    + Logic.fitLabel(fitMode)
                    + (fitMode == Logic.FIT_CROP
                        ? " \u00b7 drag to pan" : "");
                float tw = labelPaint.measureText(label)
                    + dp(getContext(), 16);
                float lx = Math.max(video.left + dp(getContext(), 8),
                    Math.min(frame.left + dp(getContext(), 8),
                        video.right - tw - dp(getContext(), 8)));
                float ly = Math.max(video.top + dp(getContext(), 8),
                    frame.top + dp(getContext(), 8));
                Paint chipBg = new Paint();
                chipBg.setColor(0xCC0B0B22);
                chipBg.setAntiAlias(true);
                canvas.drawRoundRect(lx, ly, lx + tw,
                    ly + dp(getContext(), 24), dp(getContext(), 12),
                    dp(getContext(), 12), chipBg);
                canvas.drawText(label, lx + dp(getContext(), 8),
                    ly + dp(getContext(), 16), labelPaint);
            }

            @Override public boolean onTouchEvent(MotionEvent e) {
                if (fitMode != Logic.FIT_CROP) return false;
                RectF video = videoRect();
                int[] r = Logic.cropRect(srcW, srcH, aspect,
                    panX, panY);
                float travelX = (srcW - r[2]) * video.width() / srcW;
                float travelY = (srcH - r[3]) * video.height() / srcH;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getX();
                        downY = e.getY();
                        startPanX = panX;
                        startPanY = panY;
                        dragged = false;
                        if (getParent() != null) {
                            getParent()
                                .requestDisallowInterceptTouchEvent(true);
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getX() - downX) > dp(getContext(), 4)
                                || Math.abs(e.getY() - downY)
                                    > dp(getContext(), 4)) {
                            dragged = true;
                        }
                        if (dragged) {
                            panX = Logic.panAfterDrag(startPanX,
                                e.getX() - downX, travelX);
                            panY = Logic.panAfterDrag(startPanY,
                                e.getY() - downY, travelY);
                            invalidate();
                            if (listener != null) {
                                listener.onPan(panX, panY);
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (getParent() != null) {
                            getParent()
                                .requestDisallowInterceptTouchEvent(false);
                        }
                        if (!dragged) toggle();
                        return true;
                    default:
                        return super.onTouchEvent(e);
                }
            }
        }

        public PlayerView(Context c, Palette p, Uri uri, int heightDp) {
            super(c);
            this.uri = uri;
            setBackground(solid(c, 0xFF05050F, 18));
            setClipToOutline(true);
            video = new VideoView(c);
            video.setVideoURI(uri);
            addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            // Poster frame over the player until the first real
            // frame renders. A bare VideoView is pure black before
            // play, and stays black when the phone decoder cannot
            // read the video at its original size.
            poster = new ImageView(c);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            poster.setBackground(gradient(c, 18));
            addView(poster, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            new Thread(() -> {
                android.graphics.Bitmap bmp = Store.thumbnail(c, uri);
                if (bmp != null) {
                    poster.post(() -> poster.setImageBitmap(bmp));
                }
            }).start();

            LinearLayout bar = column(c);
            controlBar = bar;
            GradientDrawable scrim = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x0005050F, 0xB305050F, 0xE605050F});
            bar.setBackground(scrim);
            bar.setPadding(dp(c, 10), dp(c, 14), dp(c, 10), dp(c, 8));
            seek = new SeekBar(c);
            styleSeekBar(seek, p);
            seek.setMax(1000);
            seek.setContentDescription("Seek");
            seek.setLayoutParams(lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(c, Logic.SLIDER_TOUCH_HEIGHT_DP)));
            bar.addView(seek);
            LinearLayout controls = row(c);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            View back = iconCtrl(c, "rewind", "Back 10 seconds");
            playBtn = new IconView(c, "play", Color.WHITE);
            playBtn.setLayoutParams(lp(dp(c, 52), dp(c, TOUCH_MIN)));
            playBtn.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
            playBtn.setContentDescription("Play or pause");
            playBtn.setClickable(true);
            pressable(playBtn);
            View fwd = iconCtrl(c, "forward", "Forward 10 seconds");
            time = text(c, "0:00 / 0:00", 12, Color.WHITE, true);
            time.setSingleLine(true);
            time.setEllipsize(android.text.TextUtils.TruncateAt.END);
            time.setPadding(dp(c, 8), 0, dp(c, 8), 0);
            speedChip = text(c, Logic.playerSpeedLabel(speed), 12.5f,
                Color.WHITE, true);
            speedChip.setGravity(Gravity.CENTER);
            speedChip.setMinHeight(dp(c, TOUCH_MIN));
            speedChip.setMinWidth(dp(c, 52));
            speedChip.setBackground(solid(c, 0x33FFFFFF, 999));
            speedChip.setPadding(dp(c, 10), 0, dp(c, 10), 0);
            speedChip.setContentDescription("Playback speed");
            pressable(speedChip);
            speedChip.setOnClickListener(v -> {
                speed = Logic.nextPlayerSpeed(speed);
                speedChip.setText(Logic.playerSpeedLabel(speed));
                applySpeed();
                showControls();
            });
            View full = iconCtrl(c, "fullscreen", "Fullscreen");
            controls.addView(back);
            controls.addView(playBtn);
            controls.addView(fwd);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            time.setLayoutParams(tlp);
            controls.addView(time);
            controls.addView(speedChip);
            controls.addView(full);
            bar.addView(controls);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            addView(bar, blp);
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));

            centerPlay = new IconView(c, "play", Color.WHITE);
            centerPlay.setBackground(gradient(c, 999));
            centerPlay.setPadding(dp(c, 20), dp(c, 20), dp(c, 20), dp(c, 20));
            centerPlay.setContentDescription("Play");
            centerPlay.setClickable(true);
            pressable(centerPlay);
            centerPlay.setOnClickListener(v -> toggle());
            FrameLayout.LayoutParams cpLp = new FrameLayout.LayoutParams(
                dp(c, 68), dp(c, 68), Gravity.CENTER);
            addView(centerPlay, cpLp);
            bufferingView = new android.widget.ProgressBar(c);
            bufferingView.getIndeterminateDrawable().setColorFilter(
                VIOLET, android.graphics.PorterDuff.Mode.SRC_IN);
            bufferingView.setVisibility(GONE);
            bufferingView.setContentDescription("Buffering");
            FrameLayout.LayoutParams bufLp = new FrameLayout.LayoutParams(
                dp(c, 44), dp(c, 44), Gravity.CENTER);
            addView(bufferingView, bufLp);
            bringChildToFront(centerPlay);
            bringChildToFront(controlBar);

            back.setOnClickListener(v -> { showControls(); skip(-10_000); });
            fwd.setOnClickListener(v -> { showControls(); skip(10_000); });
            playBtn.setOnClickListener(v -> toggle());
            // Single tap shows or hides controls, double tap left or
            // right skips 10 seconds, double tap centre plays/pauses.
            android.view.GestureDetector gestures =
                new android.view.GestureDetector(c,
                    new android.view.GestureDetector
                        .SimpleOnGestureListener() {
                        @Override public boolean onDown(MotionEvent e) {
                            return true;
                        }
                        @Override public boolean onSingleTapConfirmed(
                                MotionEvent e) {
                            if (controlBar.getVisibility() == VISIBLE
                                    && video.isPlaying()) {
                                hideControls();
                            } else {
                                showControls();
                            }
                            return true;
                        }
                        @Override public boolean onDoubleTap(
                                MotionEvent e) {
                            int skipMs = Logic.doubleTapSkipMs(
                                e.getX(), getWidth());
                            showControls();
                            if (skipMs == 0) toggle();
                            else skip(skipMs);
                            return true;
                        }
                    });
            android.view.View.OnTouchListener gestureTouch = (v, e) ->
                gestures.onTouchEvent(e);
            video.setOnTouchListener(gestureTouch);
            poster.setOnTouchListener(gestureTouch);
            full.setOnClickListener(v -> fullscreen(c));
            video.setOnPreparedListener(mp -> {
                mediaPlayer = mp;
                applySpeed();
                mp.setOnInfoListener((player, what, extra) -> {
                    if (what == android.media.MediaPlayer
                            .MEDIA_INFO_VIDEO_RENDERING_START) {
                        poster.setVisibility(GONE);
                    }
                    buffering = Logic.bufferingFromInfo(what, buffering);
                    bufferingView.setVisibility(
                        buffering ? VISIBLE : GONE);
                    return false;
                });
                if (video.getCurrentPosition() == 0) video.seekTo(1);
                update();
            });
            video.setOnErrorListener((mp, what, extra) -> {
                // Keep the poster and say so, never a black box
                // with a system error dialog over it.
                previewFailed = true;
                poster.setVisibility(VISIBLE);
                time.setText("Preview not available on this phone");
                playBtn.setIconName("play");
                return true;
            });
            video.setOnCompletionListener(mp -> {
                playBtn.setIconName("play");
                update();
            });
            seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar s, int progress, boolean fromUser) {
                        if (fromUser && video.getDuration() > 0) {
                            time.setText(Logic.playerTime(
                                progress * video.getDuration() / 1000)
                                + " / " + Logic.playerTime(
                                    video.getDuration()));
                        }
                    }
                    @Override public void onStartTrackingTouch(SeekBar s) {
                        scrubbing = true;
                        showControls();
                    }
                    @Override public void onStopTrackingTouch(SeekBar s) {
                        scrubbing = false;
                        if (video.getDuration() > 0) {
                            video.seekTo(s.getProgress()
                                * video.getDuration() / 1000);
                        }
                        update();
                    }
                });
            handler.post(ticker);
        }

        private View iconCtrl(Context c, String name, String desc) {
            IconView t = new IconView(c, name, Color.WHITE);
            t.setLayoutParams(lp(dp(c, 52), dp(c, TOUCH_MIN)));
            t.setPadding(dp(c, 13), dp(c, 10), dp(c, 13), dp(c, 10));
            t.setContentDescription(desc);
            t.setClickable(true);
            pressable(t);
            return t;
        }

        private TextView ctrl(Context c, String label, String desc) {
            TextView t = text(c, label, 13, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(c, TOUCH_MIN));
            t.setMinWidth(dp(c, 52));
            t.setContentDescription(desc);
            pressable(t);
            return t;
        }

        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (rangeActive() && video.isPlaying()
                        && Logic.trimLoopRestart(
                            video.getCurrentPosition(),
                            rangeStartMs, rangeEndMs)) {
                    video.seekTo((int) rangeStartMs);
                }
                if (Logic.controlsHideDue(video.isPlaying(),
                        lastControlTouchMs,
                        android.os.SystemClock.elapsedRealtime())) {
                    hideControls();
                }
                update();
                handler.postDelayed(this, 500);
            }
        };

        private void showControls() {
            lastControlTouchMs =
                android.os.SystemClock.elapsedRealtime();
            if (controlBar != null) {
                controlBar.setVisibility(VISIBLE);
            }
        }

        private void hideControls() {
            if (controlBar != null && video.isPlaying()) {
                controlBar.setVisibility(GONE);
            }
        }

        private void applySpeed() {
            if (mediaPlayer == null) return;
            try {
                mediaPlayer.setPlaybackParams(
                    mediaPlayer.getPlaybackParams().setSpeed(speed));
            } catch (Exception ignored) {}
        }

        private void update() {
            int dur = Math.max(0, video.getDuration());
            int pos = Math.max(0, video.getCurrentPosition());
            if (!scrubbing && dur > 0) seek.setProgress(pos * 1000 / dur);
            time.setText(Logic.playerTime(pos) + " / "
                + Logic.playerTime(dur));
            playBtn.setIconName(video.isPlaying() ? "pause" : "play");
            if (centerPlay != null) {
                centerPlay.setVisibility(video.isPlaying() || previewFailed
                    ? GONE : VISIBLE);
            }
        }

        private void toggle() {
            long now = android.os.SystemClock.elapsedRealtime();
            if (!Logic.shouldAcceptToggle(lastToggleMs, now)) return;
            lastToggleMs = now;
            if (previewFailed) {
                time.setText("Preview not available on this phone");
                return;
            }
            poster.setVisibility(GONE);
            if (video.isPlaying()) {
                video.pause();
                stopRange();
            } else {
                video.start();
            }
            showControls();
            update();
        }

        private void skip(int deltaMs) {
            video.seekTo(Logic.seekClamp(video.getCurrentPosition(),
                deltaMs, video.getDuration()));
            update();
        }

        private void fullscreen(Context c) {
            if (fullscreenOpen) return;
            fullscreenOpen = true;
            int pos = video.getCurrentPosition();
            boolean wasPlaying = video.isPlaying();
            video.pause();
            Dialog dialog = new Dialog(c,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            FrameLayout root = new FrameLayout(c);
            root.setBackgroundColor(Color.BLACK);
            VideoView big = new VideoView(c);
            big.setVideoURI(uri);
            root.addView(big, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            TextView close = ctrl(c, "Close", "Close fullscreen");
            close.setBackground(solid(c, 0xB30B0B22, 999));
            close.setPadding(dp(c, 18), 0, dp(c, 18), 0);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
            clp.setMargins(0, dp(c, 18), dp(c, 18), 0);
            root.addView(close, clp);
            close.setOnClickListener(v -> dialog.dismiss());
            big.setOnClickListener(v -> {
                if (big.isPlaying()) big.pause(); else big.start();
            });
            big.setOnErrorListener((mp, what, extra) -> true);
            big.setOnPreparedListener(mp -> {
                try {
                    mp.setPlaybackParams(
                        mp.getPlaybackParams().setSpeed(speed));
                } catch (Exception ignored) {}
                big.seekTo(pos);
                if (wasPlaying) big.start();
            });
            dialog.setOnDismissListener(d -> {
                fullscreenOpen = false;
                // Resume where fullscreen actually reached, not
                // where inline playback was before it opened.
                int returnPos = Logic.fullscreenReturnPosition(pos,
                    big.getCurrentPosition(), big.getDuration());
                boolean resume = big.isPlaying() || wasPlaying;
                big.stopPlayback();
                video.seekTo(returnPos);
                if (resume) {
                    poster.setVisibility(GONE);
                    video.start();
                }
                update();
            });
            dialog.setContentView(root);
            dialog.show();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            handler.removeCallbacks(ticker);
            handler.post(ticker);
            update();
        }

        @Override protected void onDetachedFromWindow() {
            handler.removeCallbacks(ticker);
            if (!reuseDetach) {
                try { video.stopPlayback(); } catch (Exception ignored) {}
            }
            reuseDetach = false;
            super.onDetachedFromWindow();
        }
    }

    public static PlayerView player(Context c, Palette p, Uri uri,
                                    int heightDp) {
        // Reuse the live player across option-chip rebuilds of the
        // same video. Recreating VideoView on every tap was a black
        // blink and a playback restart.
        if (c instanceof MainActivity) {
            return ((MainActivity) c).obtainPlayer(uri, heightDp);
        }
        return new PlayerView(c, p, uri, heightDp);
    }
}
