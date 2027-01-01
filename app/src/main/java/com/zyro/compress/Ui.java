package com.zyro.compress;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.PathInterpolator;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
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
import android.os.Build;
import android.os.Handler;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.os.Looper;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.VideoView;

/**
 * Owner palette restored (v1.14.12): the pre-v1.14.11 colours
 * exactly as v1.14.10 — dark navy page gradient #10142B to
 * #0B0E20 with navy cards, light #F6F7FB page with white
 * cards, pink Pro pill and coral accents, gradient fills and
 * backdrop glow as before. The v1.14.11 graphite palette was
 * rejected by the owner and is gone.
 */
public final class Ui {
    private Ui() {}

    /**
     * v1.14.27 music auto-start fix. One registry for EVERY
     * sound source in the app (tool mini player, fullscreen,
     * Gallery viewer, Compare pair, audio preview sheet).
     * Root cause before: MainActivity.onPause paused nothing,
     * so a playing VideoView/MediaPlayer kept its audio going
     * in the background, and VideoView's saved target state
     * restarted it by itself when the surface came back on
     * reopen. Now: background pauses everything registered,
     * nothing resumes by itself (only a user play tap starts
     * sound again), and starting one source pauses the rest,
     * so exactly one sound can play at a time.
     */
    public static final class PlaybackGuard {
        private PlaybackGuard() {}
        private static final java.util.LinkedHashMap<Object, Runnable>
            PAUSERS = new java.util.LinkedHashMap<>();

        // Step 28 audio focus + headphone-unplug pause, the
        // official Android method (developer.android.com
        // audio-focus guide): request focus right before
        // playing, pause on any focus loss (call, other app,
        // duck), abandon when playback stops, and pause on
        // ACTION_AUDIO_BECOMING_NOISY (headphones unplugged).
        // It lives in this one guard so every current player
        // gets it, and the Media3 players of steps 29/30
        // inherit the same behaviour through claim/pauseAll.
        private static Context appContext;
        private static android.media.AudioManager audioManager;
        // Object, not AudioFocusRequest: that class is API 26
        // and PlaybackGuard.init runs at startup on API 24.
        private static Object focusRequest;
        private static boolean noisyRegistered;
        private static final android.media.AudioManager
            .OnAudioFocusChangeListener FOCUS_LISTENER =
            change -> {
                if (change == android.media.AudioManager
                        .AUDIOFOCUS_LOSS
                    || change == android.media.AudioManager
                        .AUDIOFOCUS_LOSS_TRANSIENT
                    || change == android.media.AudioManager
                        .AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                    // Never auto-resume (owner rule): the next
                    // play is the user's own tap.
                    pauseAll();
                }
            };
        private static final android.content.BroadcastReceiver
            NOISY_RECEIVER =
            new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context c,
                        android.content.Intent intent) {
                    if (android.media.AudioManager
                            .ACTION_AUDIO_BECOMING_NOISY
                            .equals(intent.getAction())) {
                        pauseAll();
                    }
                }
            };

        /** Call once from MainActivity.onCreate. */
        public static void init(Context context) {
            if (context == null) return;
            appContext = context.getApplicationContext();
            audioManager = (android.media.AudioManager)
                appContext.getSystemService(
                    Context.AUDIO_SERVICE);
        }

        private static void requestFocusAndNoisy() {
            if (appContext == null || audioManager == null) {
                return;
            }
            try {
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    if (focusRequest == null) {
                        android.media.AudioAttributes attrs =
                            new android.media.AudioAttributes
                                .Builder()
                                .setUsage(android.media
                                    .AudioAttributes.USAGE_MEDIA)
                                .setContentType(android.media
                                    .AudioAttributes
                                    .CONTENT_TYPE_MUSIC)
                                .build();
                        focusRequest =
                            new android.media.AudioFocusRequest
                                .Builder(android.media.AudioManager
                                    .AUDIOFOCUS_GAIN)
                                .setAudioAttributes(attrs)
                                .setWillPauseWhenDucked(true)
                                .setOnAudioFocusChangeListener(
                                    FOCUS_LISTENER)
                                .build();
                    }
                    audioManager.requestAudioFocus(
                        (android.media.AudioFocusRequest)
                            focusRequest);
                } else {
                    // Android 7/7.1 legacy form (minSdk 24).
                    audioManager.requestAudioFocus(
                        FOCUS_LISTENER,
                        android.media.AudioManager.STREAM_MUSIC,
                        android.media.AudioManager
                            .AUDIOFOCUS_GAIN);
                }
            } catch (Exception ignored) {}
            if (!noisyRegistered) {
                try {
                    appContext.registerReceiver(NOISY_RECEIVER,
                        new android.content.IntentFilter(
                            android.media.AudioManager
                                .ACTION_AUDIO_BECOMING_NOISY));
                    noisyRegistered = true;
                } catch (Exception ignored) {}
            }
        }

        private static void abandonFocusAndNoisy() {
            if (audioManager != null) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 26
                            && focusRequest != null) {
                        audioManager.abandonAudioFocusRequest(
                            (android.media.AudioFocusRequest)
                                focusRequest);
                    } else if (android.os.Build.VERSION
                            .SDK_INT < 26) {
                        audioManager.abandonAudioFocus(
                            FOCUS_LISTENER);
                    }
                } catch (Exception ignored) {}
            }
            if (noisyRegistered && appContext != null) {
                try {
                    appContext.unregisterReceiver(NOISY_RECEIVER);
                } catch (Exception ignored) {}
                noisyRegistered = false;
            }
        }

        public static void register(Object owner, Runnable pause) {
            if (owner == null || pause == null) return;
            PAUSERS.put(owner, pause);
        }

        public static void unregister(Object owner) {
            if (owner != null) PAUSERS.remove(owner);
        }

        /** Pause every registered source (app background,
         *  focus loss, headphones unplugged) and release
         *  audio focus: nothing is playing any more. */
        public static void pauseAll() {
            for (Runnable pause
                    : new java.util.ArrayList<>(PAUSERS.values())) {
                try { pause.run(); } catch (Exception ignored) {}
            }
            abandonFocusAndNoisy();
        }

        /** One sound at a time: starting owner pauses the
         *  rest, and the app holds audio focus while it
         *  plays so calls/other apps pause it cleanly. */
        public static void claim(Object owner) {
            for (java.util.Map.Entry<Object, Runnable> e
                    : new java.util.ArrayList<>(PAUSERS.entrySet())) {
                if (e.getKey() != owner) {
                    try { e.getValue().run(); }
                    catch (Exception ignored) {}
                }
            }
            requestFocusAndNoisy();
        }
    }

    // Step 28 one accent system: Samsung blue only;
    // coral and pink are gone from the UI (brand
    // marks of other platforms keep their own colours).
    public static final int SELECTION_BLUE = 0xFF2F7CF6;
    /** Deep blue behind small white text (contrast 4.5:1+). */
    public static final int ACCENT_DEEP = 0xFF1A63D9;
    /** Light blue accent text on the dark navy page. */
    public static final int ACCENT_TEXT_DARK = 0xFF7FB0FF;
    public static final int IVORY = 0xFFF6F7FB;
    public static final int INK = 0xFF14161A;
    public static final int ACCENT = SELECTION_BLUE;
    /** Semantic error red only; never an accent. */
    public static final int ERROR = 0xFFD92D20;
    public static int accentText(Palette p) {
        return p != null && p.dark
            ? ACCENT_TEXT_DARK : ACCENT_DEEP;
    }

    // Design tokens, one source for every screen and sheet
    // (Step 28 design system: colour above, type/spacing/
    // shape here; Palette holds page/card/border/text).
    public static final int RADIUS_SHEET = 26;
    public static final int RADIUS_CARD = 22;
    public static final int RADIUS_TILE = 20;
    public static final int RADIUS_PILL = 999;
    public static final int SPACE_PAGE = 8;
    public static final int SPACE_XS = 4;
    public static final int SPACE_S = 8;
    public static final int SPACE_M = 12;
    public static final int SPACE_L = 16;
    public static final int SPACE_XL = 20;
    public static final int SPACE_XXL = 24;
    public static final float TYPE_TITLE = 20f;
    public static final float TYPE_HEADING = 17f;
    public static final float TYPE_BODY = 15f;
    public static final float TYPE_LABEL = 13.5f;
    public static final float TYPE_CAPTION = 12f;
    public static final float TYPE_MIN = 11f;
    public static final int TOUCH_MIN = 48; // Material minimum touch target

    /**
     * Dialog body scroll area with a hard height cap. Short content
     * wraps naturally; tall content scrolls inside the sheet instead
     * of pushing the buttons off a small or landscape screen.
     */
    public static final class CappedScrollView extends ScrollView {
        private final int maxHeightPx;
        public CappedScrollView(Context c, int maxHeightDp) {
            super(c);
            maxHeightPx = dp(c, maxHeightDp);
            setFillViewport(false);
            setClipToPadding(false);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(View.OVER_SCROLL_NEVER);
            setSmoothScrollingEnabled(true);
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int capped = MeasureSpec.makeMeasureSpec(
                maxHeightPx, MeasureSpec.AT_MOST);
            super.onMeasure(widthSpec, capped);
        }
    }

    public static CappedScrollView cappedScroll(Context c, View body,
            int maxHeightDp) {
        CappedScrollView sv = new CappedScrollView(c, maxHeightDp);
        body.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(body);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    /** Opaque sheet surface. Background never shows through a sheet. */
    public static GradientDrawable sheetSurface(Context c, Palette p) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            p.dark ? new int[]{0xFF232842, 0xFF1D2240}
                   : new int[]{0xFFFFFFFF, 0xFFFFFFFF});
        d.setCornerRadius(dp(c, RADIUS_SHEET));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        return d;
    }

    /** Drag handle pill for sheets, in a full-width 32dp grab
     *  zone so the finger never has to hit the 4dp pill itself.
     *  Owner 2027-01-01: the marked picker handle did nothing. */
    public static FrameLayout sheetHandle(Context c, Palette p) {
        FrameLayout zone = new FrameLayout(c);
        zone.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 32)));
        zone.setContentDescription("Drag down to close");
        View pill = new View(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.cardBorder);
        bg.setCornerRadius(dp(c, 999));
        pill.setBackground(bg);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(c, 40), dp(c, 4));
        lp.gravity = Gravity.CENTER;
        zone.addView(pill, lp);
        return zone;
    }

    /**
     * Real sheet drag for every sheet (owner 2027-01-01):
     * handle/header drag down follows the finger and dismisses
     * past Logic's threshold or on a downward fling, otherwise
     * settles back smooth. When expandScroll is given, drag up
     * expands its height collapsed->expanded and drag down
     * shrinks it first, then moves the sheet (Samsung picker
     * behaviour). The inner scroll keeps its own scrolling: a
     * downward pull only takes over from the grid when the grid
     * is already at its top. Outside tap and Back still close
     * via the dialog itself.
     */
    public static void attachSheetDrag(final Dialog dialog,
            final View sheet, final ScrollView expandScroll,
            final int collapsedPx, final int expandedPx,
            View... dragRegions) {
        if (dialog == null || sheet == null) return;
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        final float density = sheet.getResources()
            .getDisplayMetrics().density;
        View.OnTouchListener drag = new View.OnTouchListener() {
            private float downY;
            private float lastY;
            private long lastTime;
            private float velocityDpPerSec;
            private float startHeightDp;
            private boolean active;

            @Override public boolean onTouch(View v,
                    MotionEvent e) {
                float y = e.getRawY();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = y;
                        lastY = y;
                        lastTime = e.getEventTime();
                        velocityDpPerSec = 0f;
                        active = true;
                        startHeightDp = expandScroll == null ? 0f
                            : expandScroll.getLayoutParams().height
                                / density;
                        if (v.getParent() != null) {
                            v.getParent()
                                .requestDisallowInterceptTouchEvent(
                                    true);
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        if (!active) return false;
                        long now = e.getEventTime();
                        if (now > lastTime) {
                            float inst = (y - lastY) / density
                                * 1000f / (now - lastTime);
                            velocityDpPerSec =
                                velocityDpPerSec * 0.6f
                                    + inst * 0.4f;
                            lastY = y;
                            lastTime = now;
                        }
                        float dyDp = (y - downY) / density;
                        if (expandScroll != null) {
                            float collapsedDp =
                                collapsedPx / density;
                            float expandedDp = expandedPx / density;
                            float h = Logic.sheetDragHeightDp(
                                startHeightDp, dyDp, collapsedDp,
                                expandedDp);
                            ViewGroup.LayoutParams lp =
                                expandScroll.getLayoutParams();
                            int newH = Math.round(h * density);
                            if (lp.height != newH) {
                                lp.height = newH;
                                expandScroll.setLayoutParams(lp);
                            }
                            sheet.setTranslationY(
                                Logic.sheetDragTranslationDp(
                                    startHeightDp, dyDp,
                                    collapsedDp) * density);
                        } else {
                            // Plain sheet: down follows the
                            // finger, up meets soft resistance.
                            float t = dyDp >= 0 ? dyDp
                                : Math.max(-24f, dyDp / 4f);
                            sheet.setTranslationY(t * density);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (!active) return false;
                        active = false;
                        float translationDp =
                            sheet.getTranslationY() / density;
                        int outcome = e.getActionMasked()
                                == MotionEvent.ACTION_CANCEL
                            ? Logic.SHEET_SETTLE
                            : Logic.sheetDragOutcome(translationDp,
                                velocityDpPerSec);
                        // No travelling animation (owner ghost
                        // rule): the sheet follows the finger,
                        // then dismisses or settles at rest
                        // instantly, never sliding on its own.
                        if (outcome == Logic.SHEET_DISMISS) {
                            dialog.dismiss();
                        } else {
                            sheet.setTranslationY(0f);
                            if (expandScroll != null) {
                                float collapsedDp =
                                    collapsedPx / density;
                                float expandedDp =
                                    expandedPx / density;
                                float curDp = expandScroll
                                    .getLayoutParams().height
                                    / density;
                                ViewGroup.LayoutParams lp =
                                    expandScroll.getLayoutParams();
                                lp.height = Math.round(
                                    Logic.sheetSnapHeightDp(curDp,
                                        velocityDpPerSec,
                                        collapsedDp, expandedDp)
                                        * density);
                                expandScroll.setLayoutParams(lp);
                            }
                        }
                        return true;
                    }
                    default:
                        return false;
                }
            }
        };
        if (dragRegions != null) {
            for (View region : dragRegions) {
                if (region != null) {
                    region.setOnTouchListener(drag);
                }
            }
        }
        if (expandScroll != null) {
            // Grid scroll conflict, Samsung-style: the grid
            // scrolls normally; only a downward pull while the
            // grid is at its very top hands over to the sheet.
            expandScroll.setOnTouchListener(
                new View.OnTouchListener() {
                    private float downY;
                    private float downX;
                    private boolean sheetDrag;

                    @Override public boolean onTouch(View v,
                            MotionEvent e) {
                        switch (e.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                downY = e.getRawY();
                                downX = e.getRawX();
                                sheetDrag = false;
                                return false;
                            case MotionEvent.ACTION_MOVE: {
                                if (sheetDrag) {
                                    return drag.onTouch(v, e);
                                }
                                float dy = e.getRawY() - downY;
                                float dx = e.getRawX() - downX;
                                if (expandScroll.getScrollY() <= 0
                                        && dy > dp(v.getContext(), 10)
                                        && dy > Math.abs(dx)) {
                                    sheetDrag = true;
                                    // Rebase the drag at the
                                    // takeover point.
                                    MotionEvent rebased =
                                        MotionEvent.obtain(e);
                                    rebased.setAction(
                                        MotionEvent.ACTION_DOWN);
                                    drag.onTouch(v, rebased);
                                    rebased.recycle();
                                    return drag.onTouch(v, e);
                                }
                                return false;
                            }
                            case MotionEvent.ACTION_UP:
                            case MotionEvent.ACTION_CANCEL:
                                if (sheetDrag) {
                                    sheetDrag = false;
                                    return drag.onTouch(v, e);
                                }
                                return false;
                            default:
                                return false;
                        }
                    }
                });
        }
    }

    /** Compact popup-menu surface: same colours as the
     *  sheet, gentler corner for the small card. */
    public static GradientDrawable menuSurface(Context c,
            Palette p) {
        GradientDrawable d = sheetSurface(c, p);
        d.setCornerRadius(dp(c, Logic.MENU_RADIUS_DP));
        return d;
    }

    public static final class Palette {
        public final boolean dark;
        public final int bgTop, bgBottom, text, muted, card, cardBorder, chip;
        public final int secondary, elevated;
        Palette(boolean dark, int bgTop, int bgBottom, int text, int muted,
                int card, int cardBorder, int chip,
                int secondary, int elevated) {
            this.dark = dark; this.bgTop = bgTop; this.bgBottom = bgBottom;
            this.text = text; this.muted = muted; this.card = card;
            this.cardBorder = cardBorder; this.chip = chip;
            this.secondary = secondary; this.elevated = elevated;
        }
    }

    // Pre-v1.14.11 dark navy, exact v1.14.10: page gradient
    // #10142B to #0B0E20, white text, muted #B9BED6, card
    // #232842, border #343A5E, chip #2A3050.
    public static final Palette DARK = new Palette(true,
        0xFF0F1329, 0xFF090C1A, 0xFFF4F5FA, 0xFFBFC5DC,
        0xFF212747, 0xFF3D4470, 0xFF2E3558,
        0xFF1D2240, 0xFF232842);
    // v1.12.7 crisp modern light: cool #F6F7FB page, pure white
    // cards, ink text, slate muted/borders (pre-v1.14.11).
    // v1.14.39 owner: light mode looked washed out. Page a
    // step deeper so white cards separate, muted text darker,
    // borders/dividers/chips clearly visible. Dark unchanged.
    public static final Palette LIGHT = new Palette(false,
        0xFFF2F4F7, 0xFFF2F4F7, 0xFF14161D, 0xFF4E5566,
        0xFFFFFFFF, 0xFFD8DEE9, 0xFFE8ECF3,
        0xFFE9EDF4, 0xFFFFFFFF);

    /** Edge-to-edge window with no black strip (v1.14.35):
     *  transparent status/navigation bars, no contrast scrim,
     *  decor does not fit system windows, so the caller's own
     *  background (white in light, dark in dark) runs to the
     *  very bottom of the screen. Bar icons follow the theme.
     *  Full-screen dialogs built on the black fullscreen theme
     *  (audio player, tool fullscreen) otherwise stop above a
     *  black navigation strip. MainActivity and GalleryViewer
     *  already do the same for their windows. */
    public static void edgeToEdgeWindow(Window window,
                                        boolean dark) {
        if (window == null) return;
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        WindowManager.LayoutParams attrs =
            window.getAttributes();
        if (Build.VERSION.SDK_INT >= 28) {
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        window.setAttributes(attrs);
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        flags |= View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            decor.post(() -> {
                WindowInsetsController controller =
                    window.getInsetsController();
                if (controller != null) {
                    int mask = WindowInsetsController
                            .APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController
                            .APPEARANCE_LIGHT_NAVIGATION_BARS;
                    controller.setSystemBarsAppearance(
                        dark ? 0 : mask, mask);
                }
            });
        }
    }

    /** v1.14.38: one opaque, alpha-free full-screen dialog
     *  window. The black fullscreen theme alone left the
     *  dialog dim flag and theme window animation in play, so
     *  the previous screen (viewer filmstrip and name) could
     *  ghost over the player for a frame and read as double
     *  text. Format OPAQUE, no dim, no window animation and
     *  an opaque background are set before show(), then
     *  edge-to-edge so no black strip sits at the bottom. */
    public static void fullScreenDialogWindow(Window window,
                                              int bgColor,
                                              boolean dark) {
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(bgColor));
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT);
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.windowAnimations = 0;
        attrs.dimAmount = 0f;
        attrs.format = android.graphics.PixelFormat.OPAQUE;
        attrs.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        attrs.flags |= WindowManager.LayoutParams
            .FLAG_LAYOUT_IN_SCREEN;
        // v1.14.40 owner pics: the black strip was still
        // there under the audio player. A dialog window
        // does not always extend into the gesture-bar area
        // on OEM skins, and whatever it does not cover
        // shows the black fullscreen theme. Layout with
        // no limits plus an opaque decor and a navigation
        // bar painted the exact background colour means
        // the bottom is the app background in both
        // themes, never black, covered or not.
        attrs.flags |= WindowManager.LayoutParams
            .FLAG_LAYOUT_NO_LIMITS;
        window.setAttributes(attrs);
        window.clearFlags(
            WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.getDecorView().setBackgroundColor(bgColor);
        edgeToEdgeWindow(window, dark);
        window.setNavigationBarColor(bgColor);
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** v1.14.41 compact Samsung menu width: measured from
     *  the longest label at menu text size, so the card
     *  hugs its names with no empty right side, clamped
     *  to the compact range and the screen. */
    public static int menuWidthPx(Context c, String[] labels,
            boolean hasIcon, boolean hasCount) {
        Paint paint = new Paint();
        paint.setTextSize(Logic.MENU_TEXT_SP
            * c.getResources().getDisplayMetrics().scaledDensity);
        float widest = 0f;
        if (labels != null) {
            for (String label : labels) {
                if (label != null) {
                    widest = Math.max(widest,
                        paint.measureText(label));
                }
            }
        }
        float density = c.getResources()
            .getDisplayMetrics().density;
        int textDp = (int) Math.ceil(widest / density);
        int widthDp = Logic.menuWidthDp(textDp, hasIcon,
            hasCount);
        int screenW = c.getResources()
            .getDisplayMetrics().widthPixels;
        return Math.min(screenW - dp(c, 24), dp(c, widthDp));
    }

    /** Tallest popup menu height in px (scrolls inside). */
    public static int menuMaxHeightPx(Context c) {
        float density = c.getResources()
            .getDisplayMetrics().density;
        int screenHdp = Math.round(c.getResources()
            .getDisplayMetrics().heightPixels / density);
        return dp(c, Logic.menuMaxHeightDp(screenHdp));
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** Primary surface: deep blue, white text stays readable. */
    public static GradientDrawable gradient(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{ACCENT_DEEP, 0xFF1557B8});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable glass(Context c, Palette p, float radiusDp) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            p.dark ? new int[]{0xFF232842, 0xFF1D2240}
                   : new int[]{0xFFFFFFFF, 0xFFFFFFFF});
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

    /** Soft tint of the icon colour: tile stays clearly visible on
     *  the #F6F7FB page and on white, premium duotone feel. */
    public static GradientDrawable tintSurface(Context c, Palette p,
            int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        int alpha = p.dark ? 0x33 : 0x1F;
        d.setColor((alpha << 24) | (color & 0x00FFFFFF));
        d.setCornerRadius(dp(c, radiusDp));
        int borderAlpha = p.dark ? 0x55 : 0x38;
        d.setStroke(Math.max(1, dp(c, 1)),
            (borderAlpha << 24) | (color & 0x00FFFFFF));
        return d;
    }

    /** Uniform icon-card surface (v1.14.0 two-tone artwork):
     *  slate #25273B dark / #ECEEF6 light, as before. */
    public static GradientDrawable iconTileSurface(Context c, Palette p,
            float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.dark ? 0xFF252B4A : 0xFFFFFFFF);
        d.setCornerRadius(dp(c, radiusDp));
        d.setStroke(Math.max(1, dp(c, 1)),
            p.dark ? 0xFF3D4470 : 0xFFDCE1EC);
        return d;
    }

    /** Exact main-dock surface, shared by every floating bar:
     *  navy #1D2240 dark / white light (v1.14.10 slim dock). */
    public static GradientDrawable floatingBarSurface(Context c,
            Palette p) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(Math.max(1, dp(c, 1)),
            p.dark ? 0xFF343A5E : 0xFFD9DEEA);
        return d;
    }

    /** One Pro pill colour everywhere: Samsung blue
     *  (v1.14.28 owner, pink did not look good), same on
     *  Home, Compress and Files, both themes. */
    public static GradientDrawable proPillSurface(Context c) {
        return solid(c, ACCENT_DEEP, 999);
    }

    /** Card surface with hairline border, both themes. */
    public static GradientDrawable cardSurface(Context c, Palette p,
            float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.card);
        d.setCornerRadius(dp(c, radiusDp));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        return d;
    }

    /** Soft premium shadow that follows the rounded outline, so it
     *  can never paint a grey rectangle/strip behind a surface. */
    public static void softShadow(View v, Palette p, int elevationDp,
            float radiusDp) {
        v.setElevation(dp(v.getContext(), elevationDp));
        v.setClipToOutline(true);
        final float r = dp(v.getContext(), radiusDp);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view,
                    android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(),
                    view.getHeight(), Math.min(r, view.getHeight() / 2f));
            }
        });
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            int shadow = p.dark ? 0xFF000000 : 0xFFB9BED6;
            v.setOutlineAmbientShadowColor(shadow);
            v.setOutlineSpotShadowColor(shadow);
        }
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

    /** Accent value text, readable in both themes. The old ink
     *  shader made percent and estimate values invisible on dark. */
    public static TextView gradientText(Context c, Palette p, String s,
                                        float sizeSp) {
        return text(c, s, sizeSp, p.text, true);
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
        l.setElevation(dp(c, 1)); // border defines the card; a bigger shadow replays over scroll every frame
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            l.setOutlineAmbientShadowColor(p.dark ? 0xFF000000 : 0xFFB9BED6);
            l.setOutlineSpotShadowColor(p.dark ? 0xFF000000 : 0xFFB9BED6);
        }
        pressable(l);
        return l;
    }

    public static TextView primaryButton(Context c, String label,
                                         View.OnClickListener click) {
        TextView b = text(c, label, 15.5f, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(gradient(c, 999));
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54)));
        ripple(b, null, 999);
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
        d.setColor(p.secondary);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        b.setBackground(d);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54)));
        b.setEnabled(false);
        b.setClickable(false);
        return b;
    }

    /**
     * Approved Files premium button, exact no-line preview shape:
     * blue gradient pill (Step 28), short label in
     * the middle, ink arrow circle on
     * the right. No logo inside the button (v1.11.3: logo only
     * on Home). Same in both themes.
     */
    public static FrameLayout premiumCompressButton(Context c, String label,
            View.OnClickListener click) {
        FrameLayout button = new FrameLayout(c);
        GradientDrawable surface = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xFF2F7CF6, ACCENT_DEEP, 0xFF1557B8});
        surface.setCornerRadius(dp(c, 999));
        surface.setStroke(Math.max(1, dp(c, 1)), 0x59FFFFFF);
        button.setBackground(surface);
        button.setElevation(dp(c, 3));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            button.setOutlineAmbientShadowColor(0x732F7CF6);
            button.setOutlineSpotShadowColor(0x732F7CF6);
        }
        button.setClipToOutline(true);
        button.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view,
                    android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(),
                    view.getHeight(), view.getHeight() / 2f);
            }
        });
        button.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT,
            dp(c, 58)));
        button.setContentDescription(label);

        LinearLayout row = row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 7), 0, dp(c, 7), 0);

        // Balanced empty slot where the logo mark used to sit, so
        // the label stays centred against the arrow circle.
        View slot = new View(c);
        slot.setLayoutParams(lp(dp(c, 42), dp(c, 42)));
        row.addView(slot);

        TextView text = text(c, label, 15.5f, Color.WHITE, true);
        text.setLetterSpacing(0.01f);
        text.setGravity(Gravity.CENTER);
        text.setSingleLine(true);
        text.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text);

        TextView arrow = text(c, "\u2192", 19, Color.WHITE, true);
        arrow.setGravity(Gravity.CENTER);
        GradientDrawable arrowSurface = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xFF272C37, INK});
        arrowSurface.setCornerRadius(dp(c, 999));
        arrowSurface.setStroke(Math.max(1, dp(c, 1)), 0x33FFFFFF);
        arrow.setBackground(arrowSurface);
        arrow.setElevation(dp(c, 2));
        arrow.setLayoutParams(lp(dp(c, 42), dp(c, 42)));
        row.addView(arrow);

        button.addView(row, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        foregroundRipple(button, 999);
        pressable(button);
        button.setOnClickListener(v -> {
            if (c instanceof MainActivity) ((MainActivity) c).haptic(v);
            click.onClick(v);
        });
        button.setClickable(true);
        return button;
    }

    /**
     * Finished empty illustration (v1.12.9): own folder + music
     * artwork, dashed halo and sparkles, clean in both themes.
     */
    public static final class FilesEmptyArtView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public FilesEmptyArtView(Context c, Palette p) {
            super(c); palette = p;
            setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f;
            float u=Math.min(w,h)/240f;
            canvas.save(); canvas.translate(cx-120*u,cy-120*u);
            canvas.scale(u,u);
            // dashed halo
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setPathEffect(new android.graphics.DashPathEffect(
                new float[]{7f,7f},0f));
            paint.setColor(palette.dark?0x66FFFFFF:0x336A7086);
            canvas.drawCircle(150,104,62,paint);
            paint.setPathEffect(null);
            // sparkles + dots
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFB800);
            Path sp=new Path();
            sp.moveTo(62,58);sp.lineTo(67,72);sp.lineTo(81,77);
            sp.lineTo(67,82);sp.lineTo(62,96);sp.lineTo(57,82);
            sp.lineTo(43,77);sp.lineTo(57,72);sp.close();
            canvas.drawPath(sp,paint);
            paint.setColor(0xFFFF4B4B);canvas.drawCircle(178,48,4,paint);
            paint.setColor(0xFF6C5CE7);canvas.drawCircle(92,42,3.5f,paint);
            paint.setColor(0xFF2F7BFF);canvas.drawCircle(196,150,3.5f,paint);
            // folder back tab (Samsung blue family, v1.14.31:
            // Output empty art carries no pink accent)
            paint.setShader(new LinearGradient(40,80,200,190,
                new int[]{0xFF6FA8FF,0xFF2F7CF6},null,Shader.TileMode.CLAMP));
            Path back=new Path();
            back.moveTo(42,96);back.lineTo(42,84);
            back.quadTo(42,74,52,74);back.lineTo(96,74);
            back.lineTo(112,90);back.lineTo(188,90);
            back.quadTo(198,90,198,100);back.lineTo(198,178);
            back.quadTo(198,190,186,190);back.lineTo(54,190);
            back.quadTo(42,190,42,178);back.close();
            paint.setShadowLayer(14,0,7,palette.dark?0x66000000:0x2E6A7086);
            canvas.drawPath(back,paint);paint.clearShadowLayer();
            // folder front (navy/blue)
            paint.setShader(new LinearGradient(40,104,200,196,
                palette.dark?new int[]{0xFF2B3A8F,0xFF1D2240}
                            :new int[]{0xFF3D5AFE,0xFF27348B},
                null,Shader.TileMode.CLAMP));
            Path front=new Path();
            front.moveTo(36,112);front.lineTo(204,112);
            front.lineTo(192,184);front.quadTo(190,196,178,196);
            front.lineTo(54,196);front.quadTo(42,196,40,184);
            front.close();canvas.drawPath(front,paint);
            paint.setShader(null);
            // gloss sweep
            paint.setColor(0x22FFFFFF);
            Path gloss=new Path();
            gloss.moveTo(70,112);gloss.lineTo(118,112);
            gloss.lineTo(92,196);gloss.lineTo(58,196);gloss.close();
            canvas.save();canvas.clipPath(front);
            canvas.drawPath(gloss,paint);canvas.restore();
            // music note badge
            paint.setColor(0xFFFFC53D);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(126,158,126,116,paint);
            canvas.drawLine(126,116,156,108,paint);
            canvas.drawLine(156,108,156,150,paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawOval(new RectF(108,150,130,168),paint);
            canvas.drawOval(new RectF(138,142,160,160),paint);
            Path beam=new Path();
            beam.moveTo(126,116);beam.lineTo(156,108);
            beam.lineTo(156,122);beam.lineTo(126,130);beam.close();
            canvas.drawPath(beam,paint);
            canvas.restore();
        }
    }

    public static TextView tonalButton(Context c, Palette p, String label,
                                       View.OnClickListener click) {
        TextView b = text(c, label, 13.5f, p.text, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(p.chip);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
        b.setBackground(slimSurface(c, d, Logic.TONAL_VISUAL_INSET_DP));
        b.setSingleLine(true);
        b.setLayoutParams(lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, TOUCH_MIN)));
        slimRipple(b, p, 999, Logic.TONAL_VISUAL_INSET_DP);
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
        d.setColor(p.secondary);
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
        private final boolean darkTheme;
        private float fraction;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator animator;
        public ToggleView(Context c, Palette p, boolean initial) {
            super(c);
            darkTheme = p == null || p.dark;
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
            animator.setDuration(Logic.MOTION_SMALL_MS);
            animator.setInterpolator(emphasizedInterpolator());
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
                // Violet toggle track, as before v1.14.11.
                paint.setShader(null);
                paint.setColor(SELECTION_BLUE);
            } else {
                paint.setShader(null);
                paint.setColor(Logic.toggleTrackColor(false, darkTheme));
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
            canvas.restore();
        }
    }

    /** Samsung-blue seek bar (v1.14.40 owner pics): the
     *  volume slider was a red/orange line because this
     *  helper painted coral, and the seek track was the
     *  thin system default with a washed thumb. Every
     *  slider in the app now gets the same thick rounded
     *  track, clear Samsung-blue filled part and a solid
     *  blue thumb with a white ring, dark and light. */
    public static void styleSeekBar(SeekBar bar, Palette p) {
        Context c = bar.getContext();
        int trackH = dp(c, 6);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(p.dark ? 0xFF3A4066 : 0xFFCBD3E6);
        trackBg.setCornerRadius(trackH / 2f);
        trackBg.setSize(0, trackH);
        GradientDrawable trackFill = new GradientDrawable();
        trackFill.setColor(SELECTION_BLUE);
        trackFill.setCornerRadius(trackH / 2f);
        trackFill.setSize(0, trackH);
        ClipDrawable progress = new ClipDrawable(trackFill,
            Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(
            new android.graphics.drawable.Drawable[]{
                trackBg, progress});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(SELECTION_BLUE);
        thumb.setStroke(Math.max(1, dp(c, 2)), Color.WHITE);
        thumb.setSize(dp(c, 20), dp(c, 20));
        bar.setThumb(thumb);
        bar.setProgressTintList(
            ColorStateList.valueOf(SELECTION_BLUE));
        bar.setProgressBackgroundTintList(ColorStateList
            .valueOf(p.dark ? 0xFF3A4066 : 0xFFCBD3E6));
        bar.setSplitTrack(false);
        bar.setPadding(dp(c, 14), dp(c, 10),
            dp(c, 14), dp(c, 10));
    }

    /** Repaint a chip selected/unselected in place, no rebuild. */
    public static void paintChip(Context c, Palette p, TextView b,
                                 boolean selected) {
        // Instant clear state: a press scale/ripple left on the
        // tapped chip beside the white selected chip read as
        // two white/faded chips (owner video v1.14.8).
        resetView(b);
        b.setPressed(false);
        b.setTextColor(selected ? (p.dark ? INK : Color.WHITE) : p.text);
        android.graphics.drawable.Drawable surface;
        if (selected) {
            surface = solid(c, p.dark ? Color.WHITE : INK,
                Logic.CHIP_RADIUS_DP);
        } else {
            GradientDrawable d = new GradientDrawable();
            d.setColor(p.chip);
            d.setCornerRadius(dp(c, Logic.CHIP_RADIUS_DP));
            d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
            surface = d;
        }
        b.setBackground(slimSurface(c, surface,
            Logic.CHIP_VISUAL_INSET_DP));
        b.setSelected(selected);
        CharSequence label = b.getText();
        b.setContentDescription(label
            + (selected ? ", selected" : ""));
        slimRipple(b, p, Logic.CHIP_RADIUS_DP,
            Logic.CHIP_VISUAL_INSET_DP);
        b.setPadding(dp(c, Logic.CHIP_H_PADDING_DP), 0,
            dp(c, Logic.CHIP_H_PADDING_DP), 0);
    }

    /** Restyle a chip in place (Output Folder selection):
     *  same surface/text rules as chip(), no screen rebuild,
     *  so the side-scroll position never jumps. */
    public static void styleChip(TextView b, Palette p,
                                 boolean selected) {
        Context c = b.getContext();
        b.setTextColor(selected ? (p.dark ? INK : Color.WHITE) : p.text);
        android.graphics.drawable.Drawable surface;
        if (selected) {
            surface = solid(c, p.dark ? Color.WHITE : INK,
                Logic.CHIP_RADIUS_DP);
        } else {
            GradientDrawable d = new GradientDrawable();
            d.setColor(p.chip);
            d.setCornerRadius(dp(c, Logic.CHIP_RADIUS_DP));
            d.setStroke(Math.max(1, dp(c, 1)), p.cardBorder);
            surface = d;
        }
        // Fresh ripple over the new surface; padding preserved
        // by setBackgroundKeepPadding inside ripple().
        setBackgroundKeepPadding(b, slimSurface(c, surface,
            Logic.CHIP_VISUAL_INSET_DP));
        slimRipple(b, p, Logic.CHIP_RADIUS_DP,
            Logic.CHIP_VISUAL_INSET_DP);
        b.setSelected(selected);
        String label = b.getText() == null ? ""
            : b.getText().toString();
        b.setContentDescription(label
            + (selected ? ", selected" : ""));
        resetView(b);
    }

    public static TextView chip(Context c, Palette p, String label,
                                boolean selected, View.OnClickListener click) {
        TextView b = text(c, label, Logic.CHIP_TEXT_SP,
            selected ? (p.dark ? INK : Color.WHITE) : p.text, true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        android.graphics.drawable.Drawable surface;
        if (selected) {
            surface = solid(c, p.dark ? Color.WHITE : INK, Logic.CHIP_RADIUS_DP);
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
        TextView b = text(c, label, 9, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        boolean dark = p == null || p.dark;
        GradientDrawable badge = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            pass ? new int[]{0x14FF5A3C, 0x14FF5A3C}
                 : new int[]{0x1414161A, 0x1414161A});
        badge.setCornerRadius(dp(c, 7));
        badge.setStroke(Math.max(1, dp(c, 1)),
            pass ? accentText(p) : (dark ? 0xFFA8A29E : INK));
        b.setBackground(badge);
        b.setTextColor(pass ? accentText(p)
            : (dark ? 0xFFA8A29E : INK));
        b.setPadding(dp(c, 7), dp(c, 3), dp(c, 7), dp(c, 3));
        b.setLayoutParams(lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }


    /**
     * Backdrop: navy/light page gradient with soft glow, as
     * before v1.14.11. Standalone hardware-layer
     * view behind the content, never the content parent, so
     * scrolling never replays a full-screen fill.
     */
    public static final class Backdrop extends View {
        private Palette from;
        private Palette to;
        private float blend = 1f;
        private ValueAnimator animator;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private LinearGradient cachedBg;
        private RadialGradient cachedGlowA, cachedGlowB;
        private int cachedGlowKey;
        private int cachedW, cachedH, cachedTop, cachedBottom;
        public Backdrop(Context c, Palette p) {
            super(c);
            from = p;
            to = p;
            setWillNotDraw(false);
            setLayerType(View.LAYER_TYPE_NONE, null);
            setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        /** Theme switch is instant: a 220ms full-screen crossfade
         *  redrew three gradient fills every frame and read as lag
         *  plus a half-dark half-light ghost. Same final design. */
        public void setPalette(Palette p, boolean animate) {
            if (animator != null) animator.cancel();
            animator = null;
            from = p;
            to = p;
            blend = 1f;
            invalidate();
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
            // Shaders are cached: allocating fresh gradients on every
            // backdrop draw made scrolling frames pay for it.
            if (cachedBg == null || cachedW != w || cachedH != h
                    || cachedTop != top || cachedBottom != bottom) {
                cachedBg = new LinearGradient(0, 0, 0, h,
                    top, bottom, Shader.TileMode.CLAMP);
                cachedW = w; cachedH = h;
                cachedTop = top; cachedBottom = bottom;
            }
            paint.setShader(cachedBg);
            canvas.drawRect(0, 0, w, h, paint);
            // Soft ambient glow, exact pre-v1.14.11 strength:
            // no glow strip behind the floating dock.
            float darkMix = (from.dark ? 1f - blend : 0f)
                + (to.dark ? blend : 0f);
            float alpha = 0.035f + darkMix * 0.025f;
            int key = Math.round(alpha * 1000f);
            if (cachedGlowA == null || cachedGlowKey != key) {
                cachedGlowKey = key;
                cachedGlowA = glowShader(w * 0.05f, h * 0.02f,
                    w * 0.85f, 0xFFEEF0F6, alpha);
                cachedGlowB = glowShader(w * 1.0f, h * 0.32f,
                    w * 0.8f, ACCENT, alpha * 0.35f);
            }
            paint.setShader(cachedGlowA);
            canvas.drawCircle(w * 0.05f, h * 0.02f, w * 0.85f, paint);
            paint.setShader(cachedGlowB);
            canvas.drawCircle(w * 1.0f, h * 0.32f, w * 0.8f, paint);
            paint.setShader(null);
        }
        private RadialGradient glowShader(float x, float y,
                float radius, int color, float alpha) {
            int a = Math.round(alpha * 255f);
            int start = Color.argb(a, Color.red(color),
                Color.green(color), Color.blue(color));
            return new RadialGradient(x, y, radius, start,
                Color.TRANSPARENT, Shader.TileMode.CLAMP);
        }
    }

    /**
     * Exact approved logo: white type in light theme, dark type in
     * dark theme. Blue squeeze bars in both; play is ink on white
     * and ivory on dark. Same identity and geometry in both modes.
     */
    public static final class LogoView extends View {
        private final boolean dark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF bar = new RectF();
        private final Path play = new Path();
        private final Path gloss = new Path();
        private LinearGradient bodyShader;
        private LinearGradient glossShader;
        private int cachedW, cachedH;
        public LogoView(Context c) { this(c, false); }
        public LogoView(Context c, boolean dark) {
            super(c);
            this.dark = dark;
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = w * 0.27f;
            if (cachedW != (int) w || cachedH != (int) h) {
                cachedW = (int) w; cachedH = (int) h;
                bodyShader = new LinearGradient(0, 0, 0, h,
                    dark ? new int[]{0xFF232842, 0xFF1D2240}
                         : new int[]{0xFFFFFFFF, 0xFFEEF0F6},
                    null, Shader.TileMode.CLAMP);
                glossShader = new LinearGradient(0, 0, 0, h * 0.45f,
                    dark ? 0x14FFFFFF : 0x66FFFFFF,
                    Color.TRANSPARENT, Shader.TileMode.CLAMP);
                play.reset();
                play.moveTo(w * 0.415f, h * 0.375f);
                play.lineTo(w * 0.665f, h * 0.5f);
                play.lineTo(w * 0.415f, h * 0.625f);
                play.quadTo(w * 0.385f, h * 0.64f, w * 0.385f, h * 0.60f);
                play.lineTo(w * 0.385f, h * 0.40f);
                play.quadTo(w * 0.385f, h * 0.36f, w * 0.415f, h * 0.375f);
                play.close();
                // Top gloss as its own rounded-top path: no clipPath,
                // which forces an offscreen pass in the GPU pipeline.
                gloss.reset();
                gloss.moveTo(0, h * 0.45f);
                gloss.lineTo(0, r);
                gloss.quadTo(0, 0, r, 0);
                gloss.lineTo(w - r, 0);
                gloss.quadTo(w, 0, w, r);
                gloss.lineTo(w, h * 0.45f);
                gloss.close();
            }
            rect.set(0, 0, w, h);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(bodyShader);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setShader(glossShader);
            canvas.drawPath(gloss, paint);
            paint.setShader(null);
            paint.setColor(ACCENT);
            float barW = w * 0.52f, barH = h * 0.085f, cx = w / 2f;
            float topY = h * 0.215f;
            float botY = h * 0.70f;
            bar.set(cx - barW / 2, topY, cx + barW / 2, topY + barH);
            canvas.drawRoundRect(bar, barH / 2, barH / 2, paint);
            bar.set(cx - barW / 2, botY, cx + barW / 2, botY + barH);
            canvas.drawRoundRect(bar, barH / 2, barH / 2, paint);
            paint.setColor(dark ? IVORY : INK);
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.008f));
            paint.setColor(dark ? 0xFF343A5E : 0xFFDDE1EE);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    public static LogoView logo(Context c, Palette p, int sizeDp) {
        LogoView v = new LogoView(c, p != null && p.dark);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    public static LogoView logo(Context c, int sizeDp) {
        return logo(c, LIGHT, sizeDp);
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
        ValueAnimator motion = MOTION_ANIMATORS.remove(v);
        if (motion != null) motion.cancel();
        // Only touch properties that actually differ. The transform
        // setters invalidate the view even when set to the value it
        // already has, and pressable() calls this on scroll moves:
        // unconditional resets redrew the row under the finger on
        // every move event, fighting the scroll itself.
        // v1.14.26: cancel the view animator even at rest. The
        // early return left a running animator alive across
        // background/reopen; it resumed mid-flight over the
        // settled screen as a double/ghost copy.
        v.animate().cancel();
        if (v.getAlpha() == Logic.REST_ALPHA
                && v.getScaleX() == Logic.REST_SCALE
                && v.getScaleY() == Logic.REST_SCALE
                && v.getTranslationX() == Logic.REST_TRANSLATION
                && v.getTranslationY() == Logic.REST_TRANSLATION) {
            v.animate().setListener(null);
            return;
        }
        v.animate().setListener(null);
        if (v.getAlpha() != Logic.REST_ALPHA) {
            v.setAlpha(Logic.REST_ALPHA);
        }
        if (v.getScaleX() != Logic.REST_SCALE) {
            v.setScaleX(Logic.REST_SCALE);
        }
        if (v.getScaleY() != Logic.REST_SCALE) {
            v.setScaleY(Logic.REST_SCALE);
        }
        if (v.getTranslationX() != Logic.REST_TRANSLATION) {
            v.setTranslationX(Logic.REST_TRANSLATION);
        }
        if (v.getTranslationY() != Logic.REST_TRANSLATION) {
            v.setTranslationY(Logic.REST_TRANSLATION);
        }
    }

    // Cached once: motion lambdas call this every frame, and
    // allocating a fresh PathInterpolator per frame was pure
    // GC churn during tab/segment animations (v1.14.6 lag fix).
    private static final PathInterpolator EMPHASIZED =
        new PathInterpolator(Logic.EMPHASIZED_X1,
            Logic.EMPHASIZED_Y1, Logic.EMPHASIZED_X2,
            Logic.EMPHASIZED_Y2);

    /** Material 3 emphasized easing: cubic-bezier(0.2, 0, 0, 1). */
    public static PathInterpolator emphasizedInterpolator() {
        return EMPHASIZED;
    }

    // One tracked motion animator per view. resetView cancels it,
    // so rapid tab taps can never leave partial alpha/scale behind.
    private static final java.util.WeakHashMap<View, ValueAnimator>
        MOTION_ANIMATORS = new java.util.WeakHashMap<>();

    private static void restoreMotion(View v) {
        v.setAlpha(Logic.REST_ALPHA);
        v.setScaleX(Logic.REST_SCALE);
        v.setScaleY(Logic.REST_SCALE);
        v.setTranslationX(Logic.REST_TRANSLATION);
        v.setTranslationY(Logic.REST_TRANSLATION);
    }

    /**
     * Material 3 shared-axis X for tabs/segments. Callers remove
     * the outgoing content before calling this, so the incoming
     * fade is sequential over the opaque theme background and
     * the two contents never overlap. Dock/chrome stays still.
     */
    public static void sharedAxisIn(Context c, View v, int direction,
                                    boolean motionEnabled) {
        // v1.14.39: instant swap, no travel/scale ghost.
        if (v != null) { resetView(v); restoreMotion(v); }
    }

    /**
     * Clean list slide for picker All <-> Folder (v1.14.7):
     * translation only, alpha stays 1 the whole time. The old
     * shared-axis fade set alpha 0 on the entire multi-screen
     * list column, which forces a huge offscreen layer and
     * showed as a blank/faded ghost with double rows while
     * chunks landed mid-fade. Callers remove the old rows in
     * the same frame and delay chunks until this ends.
     * Tracked animator: a rapid re-switch cancels cleanly.
     */
    public static void listSlideIn(Context c, View v, int direction,
                                   boolean motionEnabled) {
        listSlideIn(c, v, direction, motionEnabled,
            Logic.LIST_SLIDE_DP);
    }

    public static void listSlideIn(Context c, View v, int direction,
                                   boolean motionEnabled, int slideDp) {
        // v1.14.39: folder/list navigation swaps instantly;
        // a travelling list read as double rows/names.
        if (v != null) { resetView(v); restoreMotion(v); }
    }

    /** Shared-axis Y settle for ordinary forward/back navigation. */
    public static void sharedAxisYIn(Context c, View v, int travelDp,
                                     boolean motionEnabled) {
        // v1.14.39: instant swap, no travel/scale ghost.
        if (v != null) { resetView(v); restoreMotion(v); }
    }

    /** Material 3 fade-through for sheets: scale .96 + fade. */
    public static void fadeThroughIn(View v, boolean motionEnabled) {
        // v1.14.39: instant swap, no travel/scale ghost.
        if (v != null) { resetView(v); restoreMotion(v); }
    }

    /** v1.14.42 ghost root fix: entrance/exit/settle are
     *  instant at rest. Any travelling copy of text or a
     *  bar over the screen read as double/ghost in the
     *  owner video, so no view ever moves or scales to
     *  appear, disappear or settle. Alpha stays 1. */
    public static void riseIn(Context c, View v, boolean motion) {
        if (v != null) { resetView(v); restoreMotion(v); }
    }

    public static void fadeOutThen(Context c, View v,
            boolean motion, Runnable done) {
        if (v != null) { resetView(v); restoreMotion(v); }
        if (done != null) done.run();
    }

    public static void settleIn(View v, boolean motion) {
        if (v != null) { resetView(v); restoreMotion(v); }
    }


    /** Soft show/hide for small chrome (player controls, clear
     *  search): fade only, layout slot never moves, no ghost.
     *  Reduce motion or no change = instant. */
    public static void fadeVisibility(View v, boolean show,
            boolean motion) {
        if (v == null) return;
        // v1.14.22: no alpha fade on chrome either; a fading
        // control over moving content reads as ghost text.
        // Show/hide is instant, alpha stays 1, layout slot
        // never moves.
        v.animate().cancel();
        v.setAlpha(Logic.REST_ALPHA);
        v.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
    }

    /** Progress that glides instead of jumping (API 24+). */
    public static void smoothProgress(
            android.widget.ProgressBar bar, int value,
            boolean motion) {
        if (bar == null) return;
        int v = Math.max(0, Math.min(bar.getMax(), value));
        if (motion && !bar.isIndeterminate()) {
            bar.setProgress(v, true);
        } else {
            bar.setProgress(v);
        }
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
            ColorStateList.valueOf(dark ? 0x2EFFFFFF : 0x1F14161A),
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
            ColorStateList.valueOf(dark ? 0x2EFFFFFF : 0x1F14161A),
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

    /** v1.14.42: press answer is the clipped ripple only.
     *  The old press scale shrank rows/buttons under the
     *  finger and, mid-scroll, painted a second offset
     *  copy of the text (owner video double/ghost).
     *  pressable now only guarantees rest transform on
     *  attach/detach, so nothing can stay scaled. */
    public static void pressable(View v) {
        if (v == null) return;
        resetView(v);
        v.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    resetView(view);
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    resetView(view);
                }
            });
    }


    /** Soft press feedback for stationary cards/chips only
     *  (never scroll rows, where scale painted ghost text
     *  in the owner video). Scale 0.98 while pressed via
     *  ValueAnimator (no view travel), always resets on
     *  up/cancel/detach, reduced motion = no scale. Does
     *  not consume the touch, ripple/click keep working. */
    public static void pressScaleFeedback(View v) {
        if (v == null) return;
        final android.animation.ValueAnimator[] anim =
            {null};
        v.setOnTouchListener((view, ev) -> {
            boolean reduce = view.getContext()
                instanceof MainActivity
                && !((MainActivity) view.getContext())
                    .motionEnabled();
            float target;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    target = Logic.pressScale(true, reduce);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    target = 1f;
                    break;
                default:
                    return false;
            }
            if (anim[0] != null) anim[0].cancel();
            if (reduce) {
                view.setScaleX(1f);
                view.setScaleY(1f);
                return false;
            }
            anim[0] = android.animation.ValueAnimator
                .ofFloat(view.getScaleX(), target);
            anim[0].setDuration(Logic.PRESS_MOTION_MS);
            anim[0].setInterpolator(
                new android.view.animation
                    .DecelerateInterpolator(1.6f));
            anim[0].addUpdateListener(an -> {
                float f = (Float) an.getAnimatedValue();
                view.setScaleX(f);
                view.setScaleY(f);
            });
            anim[0].start();
            return false;
        });
        v.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(
                        View view) { resetView(view); }
                @Override public void onViewDetachedFromWindow(
                        View view) {
                    if (anim[0] != null) anim[0].cancel();
                    resetView(view);
                }
            });
    }

    /** Border stroke animation for a newly selected card:
     *  stroke colour eases in over 240ms on one drawable.
     *  RippleDrawable content is preserved, animator is
     *  cancelled on detach. Caller only invokes on the
     *  selection-change render, never every repaint. */
    public static void animateBorderIn(View v, int fill,
            int stroke, float radiusDp, int strokeDp) {
        if (v == null) return;
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(v.getContext(), radiusDp));
        int width = Math.max(1, dp(v.getContext(), strokeDp));
        boolean reduce = v.getContext()
            instanceof MainActivity
            && !((MainActivity) v.getContext()).motionEnabled();
        // Preserve an existing ripple as foreground layer by
        // keeping background swap padding-safe; ripple()
        // wraps background, so re-wrap after setting ours.
        if (reduce) {
            d.setStroke(width, stroke);
            setBackgroundKeepPadding(v, d);
            return;
        }
        int from = Color.argb(0, Color.red(stroke),
            Color.green(stroke), Color.blue(stroke));
        d.setStroke(width, from);
        setBackgroundKeepPadding(v, d);
        android.animation.ValueAnimator anim =
            android.animation.ValueAnimator.ofArgb(from, stroke);
        anim.setDuration(Logic.BORDER_MOTION_MS);
        anim.setInterpolator(new android.view.animation
            .DecelerateInterpolator(1.6f));
        anim.addUpdateListener(an -> {
            d.setStroke(width,
                (Integer) an.getAnimatedValue());
            v.invalidate();
        });
        v.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(
                        View view) {}
                @Override public void onViewDetachedFromWindow(
                        View view) { anim.cancel(); }
            });
        anim.start();
    }

    /** One blue accent family for every tool/action icon
     *  (Step 28): shades of the Samsung blue only, so Home,
     *  menus and players read as one system in both themes. */
    public static int iconColorFor(String name) {
        if (name == null) return ACCENT;
        switch (name) {
            case "scan": case "search": case "info":
            case "videoMerger": case "batchAudio":
            case "platform": return SELECTION_BLUE;
            case "custom": case "compare": case "codec":
            case "batch": case "gif": case "resetTone":
            case "settings": case "sliders":
                return ACCENT_DEEP;
            case "volume": case "ringtone": case "presets":
            case "audioSpeed": case "videoSpeed":
                return 0xFF93C5FD;
            case "image": case "resize": case "activity":
                return 0xFF2F7CF6;
            case "history": case "clock":
                return 0xFF1B7FD4;
            default: return SELECTION_BLUE;
        }
    }

    /** Compact icon-only action: 40dp drawn circle inside a
     *  48dp touch box, label only as accessibility text. The old
     *  full 48dp grey/tint circle read huge in picker headers. */
    public static FrameLayout iconAction(Context c, Palette p,
            String icon, String label, int color,
            View.OnClickListener click) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(lp(dp(c, TOUCH_MIN), dp(c, TOUCH_MIN)));
        f.setBackground(new InsetDrawable(
            tintSurface(c, p, color, 999),
            dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4)));
        f.setContentDescription(label);
        IconView iv = icon(c, icon, 20, color);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(c, 20), dp(c, 20), Gravity.CENTER);
        f.addView(iv, lp);
        ripple(f, p, 999);
        pressable(f);
        f.setClickable(true);
        f.setOnClickListener(v -> {
            if (c instanceof MainActivity) {
                ((MainActivity) c).hapticTick(v);
            }
            click.onClick(v);
        });
        return f;
    }

    /** Faded back action (v1.14.7 owner: mazeed fade): same
     *  40dp drawn circle inside a 48dp touch box as iconAction,
     *  so it sits on the same centre line and height family as
     *  the 40dp Device pill, but the surface, hairline and
     *  chevron are all softer/faded in both themes. */
    public static FrameLayout fadedBackAction(Context c, Palette p,
            View.OnClickListener click) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(lp(dp(c, TOUCH_MIN), dp(c, TOUCH_MIN)));
        GradientDrawable surface = new GradientDrawable();
        int fillAlpha = p.dark ? 0x1A : 0x12;
        surface.setColor((fillAlpha << 24)
            | (p.text & 0x00FFFFFF));
        surface.setCornerRadius(dp(c, 999));
        int borderAlpha = p.dark ? 0x2E : 0x24;
        surface.setStroke(Math.max(1, dp(c, 1)),
            (borderAlpha << 24) | (p.text & 0x00FFFFFF));
        f.setBackground(new InsetDrawable(surface,
            dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4)));
        f.setContentDescription("Back");
        int chevron = ((p.dark ? 0xB8 : 0xA6) << 24)
            | (p.text & 0x00FFFFFF);
        IconView iv = icon(c, "back", 20, chevron);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(c, 20), dp(c, 20), Gravity.CENTER);
        f.addView(iv, lp);
        ripple(f, p, 999);
        pressable(f);
        f.setClickable(true);
        f.setOnClickListener(v -> {
            if (c instanceof MainActivity) {
                ((MainActivity) c).hapticTick(v);
            }
            click.onClick(v);
        });
        return f;
    }


    /** Samsung-style selection circle: the blue disc fills
     *  with a soft scale and the tick draws itself along its
     *  path; clearing reverses just as softly. Alpha stays 1,
     *  so it can never ghost or double. */
    public static final class CheckCircleView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int ringColor;
        private float progress = 0f;
        private boolean checked = false;
        private ValueAnimator animator;
        public CheckCircleView(Context c, Palette p) {
            super(c);
            ringColor = p.muted;
            setImportantForAccessibility(
                IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        public boolean isChecked() { return checked; }
        public void setChecked(boolean value, boolean animate) {
            if (value == checked && progress == (value ? 1f : 0f)) return;
            checked = value;
            if (animator != null) animator.cancel();
            float target = value ? 1f : 0f;
            if (!animate) { progress = target; invalidate(); return; }
            animator = ValueAnimator.ofFloat(progress, target);
            animator.setDuration(240);
            animator.setInterpolator(emphasizedInterpolator());
            animator.addUpdateListener(an -> {
                progress = (Float) an.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(getContext(), 1);
            if (progress < 1f) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(getContext(), 2));
                paint.setColor(ringColor);
                canvas.drawCircle(cx, cy, r, paint);
            }
            if (progress > 0f) {
                float eased = Math.min(1f, progress * 1.6f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(SELECTION_BLUE);
                canvas.drawCircle(cx, cy, r * (0.55f + 0.45f * eased), paint);
                float tick = Math.max(0f, (progress - 0.35f) / 0.65f);
                if (tick > 0f) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(getContext(), 2.4f));
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setStrokeJoin(Paint.Join.ROUND);
                    paint.setColor(Color.WHITE);
                    float x1 = cx - r * 0.42f, y1 = cy + r * 0.02f;
                    float x2 = cx - r * 0.13f, y2 = cy + r * 0.34f;
                    float x3 = cx + r * 0.46f, y3 = cy - r * 0.34f;
                    Path path = new Path();
                    path.moveTo(x1, y1);
                    if (tick < 0.45f) {
                        float t = tick / 0.45f;
                        path.lineTo(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t);
                    } else {
                        float t = (tick - 0.45f) / 0.55f;
                        path.lineTo(x2, y2);
                        path.lineTo(x2 + (x3 - x2) * t, y2 + (y3 - y2) * t);
                    }
                    canvas.drawPath(path, paint);
                }
            }
        }
    }

    /** Slim dock-style bar action: icon over small label, no
     *  giant coloured circle. 56x54dp, touch target over 48dp. */
    public static LinearLayout slimBarAction(Context c, Palette p,
            String icon, String label, int color,
            View.OnClickListener click) {
        return slimBarAction(c, p, icon, label, color, p.text,
            click);
    }

    /** Slim bar action with its own label colour, for the dark
     *  Files selection pill that stays dark in light theme. */
    public static LinearLayout slimBarAction(Context c, Palette p,
            String icon, String label, int color, int labelColor,
            View.OnClickListener click) {
        LinearLayout f = column(c);
        f.setGravity(Gravity.CENTER);
        f.setLayoutParams(lp(dp(c, 56), dp(c, 54)));
        f.setContentDescription(label);
        f.addView(icon(c, icon, 20, color));
        TextView t = text(c, label, 10.5f, labelColor, false);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        f.addView(t);
        ripple(f, p, 999);
        pressable(f);
        f.setClickable(true);
        f.setOnClickListener(v -> {
            if (c instanceof MainActivity) {
                ((MainActivity) c).hapticTick(v);
            }
            click.onClick(v);
        });
        return f;
    }

    /**
     * Premium filled-duotone icon set drawn on canvas, replacing
     * dated system glyphs. Names: compress, trim, convert, history,
     * home, files, settings, bell, play, scan, batch, custom, resize,
     * audio, gif, speed, compare, search, chevron, share, trash, check,
     * plus, spark, clock, folder, sliders, star, info, x, arrow.
     */
    public static final class IconView extends View {
        private String name;
        public void setIconName(String n) {
            if (!n.equals(name)) { name = n; invalidate(); }
        }
        private final int color; // 0 = accent coral
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint duo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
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
            paint.setStrokeWidth(2.3f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            // Solid colour, no shader on any icon draw.
            paint.setShader(null);
            int main = color == 0 ? ACCENT : color;
            paint.setColor(main);
            duo.setStyle(Paint.Style.FILL);
            duo.setShader(null);
            duo.setColor((0x38 << 24) | (main & 0x00FFFFFF));
            Path p = path;
            p.reset();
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
                    fillDuoCircle(canvas, 12, 12, 8.5f);
                    circle(canvas, 12, 12, 8.5f);
                    line(canvas, 12, 7.5f, 12, 12); line(canvas, 12, 12, 15.5f, 14);
                    break;
                case "home":
                    p.moveTo(4, 11); p.lineTo(12, 4); p.lineTo(20, 11);
                    p.moveTo(6.5f, 9.5f); p.lineTo(6.5f, 20); p.lineTo(17.5f, 20);
                    p.lineTo(17.5f, 9.5f); p.close();
                    fillDuo(canvas, p); canvas.drawPath(p, paint); break;
                case "files":
                case "folder":
                    p.moveTo(3.5f, 7); p.lineTo(9, 7); p.lineTo(11, 9.5f);
                    p.lineTo(20.5f, 9.5f); p.lineTo(20.5f, 18.5f);
                    p.lineTo(3.5f, 18.5f); p.close();
                    fillDuo(canvas, p); canvas.drawPath(p, paint);
                    line(canvas, 3.5f, 12, 20.5f, 12); break;
                case "settings": { // real gear: 8 filled teeth + hub hole
                    Path gear = new Path();
                    gear.setFillType(Path.FillType.EVEN_ODD);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * i / 4.0;
                        double step = Math.PI / 4.0;
                        float[][] pts = {
                            {7.1f, (float) (a - step * 0.30)},
                            {9.6f, (float) (a - step * 0.16)},
                            {9.6f, (float) (a + step * 0.16)},
                            {7.1f, (float) (a + step * 0.30)}};
                        for (float[] pt : pts) {
                            float x = 12 + (float) Math.cos(pt[1]) * pt[0];
                            float y = 12 + (float) Math.sin(pt[1]) * pt[0];
                            if (i == 0 && pt == pts[0]) gear.moveTo(x, y);
                            else gear.lineTo(x, y);
                        }
                    }
                    gear.close();
                    gear.addCircle(12, 12, 3.1f, Path.Direction.CW);
                    fillPath(canvas, gear); break; }
                case "videoToAudio": // clean film frame + music note
                    // Film frame, bold outline, sprocket ticks, play.
                    rect(canvas, 2.8f, 5.2f, 14.6f, 18.8f, 2.4f);
                    line(canvas, 5.6f, 7.2f, 5.6f, 8.6f);
                    line(canvas, 5.6f, 11.3f, 5.6f, 12.7f);
                    line(canvas, 5.6f, 15.4f, 5.6f, 16.8f);
                    p.moveTo(8.6f, 9.2f); p.lineTo(12.4f, 12);
                    p.lineTo(8.6f, 14.8f); p.close();
                    fillPath(canvas, p); p.reset();
                    // Music note: filled heads, stem and beam.
                    p.moveTo(17.6f, 15.6f); p.lineTo(17.6f, 6.4f);
                    p.lineTo(21.6f, 5.2f); p.lineTo(21.6f, 14.2f);
                    canvas.drawPath(p, paint); p.reset();
                    p.moveTo(17.6f, 6.4f); p.lineTo(21.6f, 5.2f);
                    p.lineTo(21.6f, 8.2f); p.lineTo(17.6f, 9.4f);
                    p.close(); fillPath(canvas, p); p.reset();
                    Paint.Style oldNote = paint.getStyle();
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawOval(new RectF(14.2f, 14.6f, 18.0f, 17.8f), paint);
                    canvas.drawOval(new RectF(18.2f, 13.2f, 22.0f, 16.4f), paint);
                    paint.setStyle(oldNote); break;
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
                    p.close(); fillDuo(canvas, p);
                    canvas.drawPath(p, paint);
                    line(canvas, 10, 21, 14, 21);
                    fillDuoCircle(canvas, 12, 21, 1.2f); break;
                case "play":
                    p.moveTo(8, 5.5f); p.lineTo(19, 12); p.lineTo(8, 18.5f);
                    p.close(); fillPath(canvas, p); break;
                case "stop": {
                    Paint.Style oldStop = paint.getStyle();
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(new RectF(6.5f, 6.5f, 17.5f, 17.5f),
                        2f, 2f, paint);
                    paint.setStyle(oldStop);
                    break;
                }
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
                    fc(canvas,10.5f,10.5f,7f,0xFF2F7CF6);
                    fc(canvas,10.5f,10.5f,4.6f,0xFF93C5FD);
                    sline(canvas,6.8f,10.5f,14.2f,10.5f,0XFFFFFFFF,2f);
                    sline(canvas,15.8f,15.8f,20.8f,20.8f,0xFF93C5FD,3.4f);
                    fpoly(canvas,0xFFDBEAFE,18.6f,2.8f,19.4f,5.2f,21.8f,6,19.4f,6.8f,18.6f,9.2f,17.8f,6.8f,15.4f,6,17.8f,5.2f); break;
                case "batch":
                    frr(canvas,8.5f,3,21,15.5f,3.6f,0xFF2F7CF6);
                    frr(canvas,3,8.5f,15.5f,21,3.6f,0xFF93C5FD);
                    fpoly(canvas,0XFFFFFFFF,7.8f,11.6f,12.4f,14.7f,7.8f,17.8f);
                    plusBadge(canvas,18.8f,18.8f); break;
                case "custom":
                    fc(canvas,12,12,8.6f,0xFF93C5FD);
                    fc(canvas,12,12,5.4f,0XFFFFF7E6);
                    sline(canvas,12,12,15.8f,8.2f,0xFF2F7CF6,2.2f);
                    fc(canvas,12,12,1.9f,0xFF2F7CF6);
                    sline(canvas,12,1.8f,12,4.2f,0xFF2F7CF6,2.2f);
                    sline(canvas,12,19.8f,12,22.2f,0xFF2F7CF6,2.2f);
                    sline(canvas,1.8f,12,4.2f,12,0xFF2F7CF6,2.2f);
                    sline(canvas,19.8f,12,22.2f,12,0xFF2F7CF6,2.2f); break;
                case "resize":
                    frr(canvas,3.5f,3.5f,15.5f,15.5f,3.4f,0xFF2F7CF6);
                    fc(canvas,8,8,2f,0xFFDBEAFE);
                    fpoly(canvas,0xFF93C5FD,5,14,9.5f,9.5f,12,12,14,10,14.5f,14.5f,5,14.5f);
                    sline(canvas,20.5f,20.5f,13.5f,20.5f,0xFF93C5FD,2.3f);
                    sline(canvas,20.5f,20.5f,20.5f,13.5f,0xFF93C5FD,2.3f);
                    sline(canvas,20.5f,20.5f,14.8f,14.8f,0xFF93C5FD,2.3f); break;
                case "audio":
                    p.moveTo(4, 10); p.lineTo(8, 10); p.lineTo(14, 5);
                    p.lineTo(14, 19); p.lineTo(8, 14); p.lineTo(4, 14);
                    p.close(); fillDuo(canvas, p);
                    canvas.drawPath(p, paint);
                    p.reset();
                    p.moveTo(17, 9); p.quadTo(19.5f, 12, 17, 15);
                    canvas.drawPath(p, paint); break;
                case "gif": {
                    frr(canvas,2.8f,5,21.2f,19,4.2f,0xFF2F7CF6);
                    fill.setStyle(Paint.Style.FILL); fill.setColor(0XFFFFFFFF);
                    fill.setTextSize(7.2f); fill.setFakeBoldText(true);
                    fill.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText("GIF",12,14.6f,fill);
                    fill.setFakeBoldText(false); break; }
                case "speed":
                    p.moveTo(4, 18); p.arcTo(new RectF(4, 5, 20, 21), 180, 180);
                    canvas.drawPath(p, paint);
                    line(canvas, 12, 13, 16, 8.5f);
                    circle(canvas, 12, 13, 1.4f); break;
                case "compare":
                    frr(canvas,3,4.5f,11.2f,19.5f,2.6f,0xFF93C5FD);
                    frr(canvas,12.8f,4.5f,21,19.5f,2.6f,0xFF93C5FD);
                    sline(canvas,12,3.2f,12,20.8f,0XFFFFFFFF,2f);
                    fpoly(canvas,0XFFFFFFFF,8.6f,10.2f,5.6f,12,8.6f,13.8f);
                    fpoly(canvas,0XFFFFFFFF,15.4f,10.2f,18.4f,12,15.4f,13.8f); break;
                case "search":
                    fillDuoCircle(canvas, 11, 11, 6.5f);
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
                case "spark":
                    fpoly(canvas,0xFF4D94FF,12,2.8f,14.2f,9.8f,21.2f,12,14.2f,14.2f,12,21.2f,9.8f,14.2f,2.8f,12,9.8f,9.8f);
                    fc(canvas,12,12,2.2f,0xFFFFFFFF); break;
                case "star":
                    p.moveTo(12, 4); p.lineTo(14.6f, 9.6f); p.lineTo(20.5f, 10.2f);
                    p.lineTo(16, 14); p.lineTo(17.4f, 20); p.lineTo(12, 16.8f);
                    p.lineTo(6.6f, 20); p.lineTo(8, 14); p.lineTo(3.5f, 10.2f);
                    p.lineTo(9.4f, 9.6f); p.close();
                    fillDuo(canvas, p); canvas.drawPath(p, paint); break;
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
                case "shield": {
                    Path sh=new Path(); sh.moveTo(12,3.2f); sh.lineTo(19.2f,5.8f);
                    sh.lineTo(19.2f,12); sh.cubicTo(19.2f,16.6f,16.2f,19.8f,12,21.2f);
                    sh.cubicTo(7.8f,19.8f,4.8f,16.6f,4.8f,12);
                    sh.lineTo(4.8f,5.8f); sh.close();
                    fill.setStyle(Paint.Style.FILL); fill.setColor(0xFF00A37E);
                    canvas.drawPath(sh,fill);
                    spath(canvas,polyPath(8.6f,12.2f,11.2f,14.8f,15.8f,9.4f),0xFFFFFFFF,2.2f);
                    break; }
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

                case "music":
                    note(canvas,7.5f,10.5f,0xFFA855F7,0xFF38BDF8);
                    note(canvas,13.5f,13f,0xFF38BDF8,0xFF38BDF8); break;
                case "shuffle":
                    p.moveTo(3.5f, 6.5f); p.cubicTo(9, 6.5f, 15, 17.5f, 20.5f, 17.5f);
                    canvas.drawPath(p, paint); p.reset();
                    p.moveTo(3.5f, 17.5f); p.cubicTo(9, 17.5f, 15, 6.5f, 20.5f, 6.5f);
                    canvas.drawPath(p, paint); p.reset();
                    p.moveTo(17.6f, 3.8f); p.lineTo(20.7f, 6.5f); p.lineTo(17.6f, 9.2f);
                    canvas.drawPath(p, paint); p.reset();
                    p.moveTo(17.6f, 14.8f); p.lineTo(20.7f, 17.5f); p.lineTo(17.6f, 20.2f);
                    canvas.drawPath(p, paint); break;
                case "repeat":
                    p.moveTo(6.5f, 9.5f); p.cubicTo(6.5f, 6, 9, 4.5f, 12, 4.5f);
                    p.lineTo(18.5f, 4.5f); canvas.drawPath(p, paint); p.reset();
                    p.moveTo(15.8f, 2.2f); p.lineTo(18.7f, 4.5f); p.lineTo(15.8f, 6.8f);
                    canvas.drawPath(p, paint); p.reset();
                    p.moveTo(17.5f, 14.5f); p.cubicTo(17.5f, 18, 15, 19.5f, 12, 19.5f);
                    p.lineTo(5.5f, 19.5f); canvas.drawPath(p, paint); p.reset();
                    p.moveTo(8.2f, 17.2f); p.lineTo(5.3f, 19.5f); p.lineTo(8.2f, 21.8f);
                    canvas.drawPath(p, paint); break;
                case "heart":
                case "heartFill":
                    p.moveTo(12, 20.2f);
                    p.cubicTo(5.5f, 15.8f, 3.2f, 12.4f, 3.2f, 9.2f);
                    p.cubicTo(3.2f, 6.2f, 5.4f, 4.2f, 8.1f, 4.2f);
                    p.cubicTo(9.9f, 4.2f, 11.3f, 5.2f, 12, 6.6f);
                    p.cubicTo(12.7f, 5.2f, 14.1f, 4.2f, 15.9f, 4.2f);
                    p.cubicTo(18.6f, 4.2f, 20.8f, 6.2f, 20.8f, 9.2f);
                    p.cubicTo(20.8f, 12.4f, 18.5f, 15.8f, 12, 20.2f);
                    p.close();
                    if ("heartFill".equals(name)) fillPath(canvas, p);
                    else canvas.drawPath(p, paint);
                    break;
                case "queue":
                    line(canvas, 8.5f, 6, 20.5f, 6);
                    line(canvas, 8.5f, 12, 20.5f, 12);
                    line(canvas, 8.5f, 18, 20.5f, 18);
                    p.moveTo(3.8f, 4.2f); p.lineTo(6.4f, 6); p.lineTo(3.8f, 7.8f);
                    p.close(); fillPath(canvas, p); p.reset();
                    circle(canvas, 5.1f, 12, 0.7f);
                    circle(canvas, 5.1f, 18, 0.7f); break;
                case "image":
                    frr(canvas,3,4.5f,21,19.5f,4.2f,0xFF2F7CF6);
                    fc(canvas,16.8f,9.2f,2.6f,0xFFDBEAFE);
                    fpoly(canvas,0xFF93C5FD,4.2f,18.3f,9.8f,11.8f,13.4f,15.2f,15.8f,13,19.8f,18.3f); break;
                case "open":
                    p.moveTo(10, 5); p.lineTo(5, 5); p.lineTo(5, 19);
                    p.lineTo(19, 19); p.lineTo(19, 14);
                    canvas.drawPath(p, paint); p.reset();
                    line(canvas, 13, 5, 19, 5); line(canvas, 19, 5, 19, 11);
                    line(canvas, 19, 5, 11, 13); break;
                case "select":
                    fillDuoRect(canvas, 4, 4, 20, 20, 5);
                    rect(canvas, 4, 4, 20, 20, 5);
                    p.moveTo(8, 12.5f); p.lineTo(11, 15.5f);
                    p.lineTo(16.5f, 8.5f); canvas.drawPath(p, paint); break;
                case "sort":
                    line(canvas, 7, 5, 7, 17);
                    p.moveTo(4, 14); p.lineTo(7, 19); p.lineTo(10, 14);
                    canvas.drawPath(p, paint); p.reset();
                    line(canvas, 17, 19, 17, 7);
                    p.moveTo(14, 10); p.lineTo(17, 5); p.lineTo(20, 10);
                    canvas.drawPath(p, paint); break;
                case "menu":
                    line(canvas, 4, 7, 20, 7);
                    line(canvas, 4, 12, 20, 12);
                    line(canvas, 4, 17, 20, 17); break;
                case "video":
                    fillDuoRect(canvas, 3, 6, 16, 18, 3);
                    rect(canvas, 3, 6, 16, 18, 3);
                    p.moveTo(16, 10.5f); p.lineTo(21, 7.5f);
                    p.lineTo(21, 16.5f); p.lineTo(16, 13.5f); p.close();
                    fillDuo(canvas, p); canvas.drawPath(p, paint); break;

                // ---- v1.14.0 detailed two-tone tool icons ----
                case "compressVideo":
                    spath(canvas,polyPath(7.5f,3.5f,3.5f,3.5f,3.5f,20.5f,7.5f,20.5f),0xFF93C5FD,2.4f);
                    spath(canvas,polyPath(16.5f,3.5f,20.5f,3.5f,20.5f,20.5f,16.5f,20.5f),0xFF93C5FD,2.4f);
                    sline(canvas,12,4.5f,12,9.5f,0xFF2F7CF6,2.2f);
                    fpoly(canvas,0xFF2F7CF6,9.4f,8.2f,14.6f,8.2f,12,11.4f);
                    sline(canvas,12,19.5f,12,14.5f,0xFF2F7CF6,2.2f);
                    fpoly(canvas,0xFF2F7CF6,9.4f,15.8f,14.6f,15.8f,12,12.6f); break;
                case "audioCompress": {
                    sline(canvas,7,3.8f,10,6.8f,0xFF2F7CF6,2.1f);
                    sline(canvas,17,3.8f,14,6.8f,0xFF2F7CF6,2.1f);
                    sline(canvas,7,20.2f,10,17.2f,0xFF2F7CF6,2.1f);
                    sline(canvas,17,20.2f,14,17.2f,0xFF2F7CF6,2.1f);
                    int[] bc={0xFF93C5FD,0xFF2F7CF6,0xFF93C5FD,0xFF93C5FD};
                    float[] bh={5,9,7,4};
                    for(int i=0;i<4;i++) frr(canvas,5.4f+i*3.7f,12-bh[i]/2,8f+i*3.7f,12+bh[i]/2,1.3f,bc[i]);
                    break; }
                case "platform":
                    frr(canvas,3,5,21,19,4.5f,0xFF2F7CF6);
                    fpoly(canvas,0XFFFFFFFF,9.6f,8.8f,15.6f,12,9.6f,15.2f);
                    fc(canvas,18.6f,18.6f,4.3f,0xFF2F7CF6);
                    spath(canvas,polyPath(16.7f,18.7f,18.1f,20.1f,20.7f,17.1f),0XFFFFFFFF,1.7f); break;
                case "videoCutter":
                    frr(canvas,2.8f,4.5f,16.5f,19.5f,2.6f,0xFF2F7CF6);
                    for(int i=0;i<3;i++){ frr(canvas,4.6f,6.4f+i*4.6f,6.4f,9f+i*4.6f,0.8f,0XFFE0E7FF);
                        frr(canvas,12.7f,6.4f+i*4.6f,14.5f,9f+i*4.6f,0.8f,0XFFE0E7FF); }
                    fpoly(canvas,0xFF93C5FD,8.2f,9.4f,11.8f,12,8.2f,14.6f);
                    scissors(canvas,14.6f,13.8f); break;
                case "audioCutter":
                    note(canvas,7.5f,9.5f,0xFF2F7CF6,0xFF93C5FD);
                    scissors(canvas,3.4f,14.6f); break;
                case "videoMerger":
                    frr(canvas,8.5f,3,21,15.5f,3.6f,0xFF2F7CF6);
                    frr(canvas,3,8.5f,15.5f,21,3.6f,0xFF93C5FD);
                    fpoly(canvas,0XFFFFFFFF,7.8f,11.6f,12.4f,14.7f,7.8f,17.8f);
                    plusBadge(canvas,18.8f,18.8f); break;
                case "audioMerger":
                    frr(canvas,8.5f,3,21,15.5f,3.6f,0xFF2F7CF6);
                    frr(canvas,3,8.5f,15.5f,21,3.6f,0xFF93C5FD);
                    note(canvas,5.6f,12.6f,0XFFFFFFFF,0XFFDBEAFE);
                    plusBadge(canvas,18.8f,18.8f); break;
                case "batchAudio":
                    frr(canvas,8.5f,3,21,15.5f,3.6f,0xFF2F7CF6);
                    frr(canvas,3,8.5f,15.5f,21,3.6f,0xFF93C5FD);
                    note(canvas,5.6f,12.6f,0XFFFFFFFF,0XFFDBEAFE);
                    plusBadge(canvas,18.8f,18.8f); break;
                case "codec":
                    fpoly(canvas,0xFF93C5FD,4.5f,9.5f,7,4,20.5f,4,19.5f,9.5f);
                    sline(canvas,9.5f,4.6f,11.6f,9f,0XFFFFFFFF,1.9f);
                    sline(canvas,15f,4.6f,17.1f,9f,0XFFFFFFFF,1.9f);
                    frr(canvas,3.5f,9.5f,20.5f,20.5f,3f,0xFF2F7CF6);
                    spath(canvas,arcPath(8.4f,11.4f,15.6f,18.6f,-40,190),0XFFFFFFFF,1.9f);
                    fpoly(canvas,0XFFFFFFFF,15.9f,10.6f,16.4f,14.2f,13.2f,12.6f);
                    fpoly(canvas,0xFFDBEAFE,8.1f,19.4f,7.6f,15.8f,10.8f,17.4f); break;
                case "heroConverter": // clean white clapperboard | music square, side by side
                    // Left: clapperboard, cut-out play triangle.
                    fpoly(canvas,0XFFFFFFFF,2f,8f,3.2f,4.6f,11.4f,4.6f,10.6f,8f);
                    sline(canvas,5.4f,5f,4.6f,7.6f,0xFF2F7CF6,1.5f);
                    sline(canvas,8.6f,5f,7.8f,7.6f,0xFF2F7CF6,1.5f);
                    frr(canvas,1.6f,8.6f,11f,19.4f,1.8f,0XFFFFFFFF);
                    fpoly(canvas,0xFF2F7CF6,5f,11.2f,8.7f,14f,5f,16.8f);
                    // Right: rounded square, cut-out music note. Clear gap, no overlap.
                    frr(canvas,13f,4.6f,22.4f,19.4f,2.6f,0XFFFFFFFF);
                    sline(canvas,18.6f,15.6f,18.6f,8.2f,0xFF2F7CF6,2f);
                    fpoly(canvas,0xFF2F7CF6,18.6f,8.2f,21f,7.2f,21f,10.4f,18.6f,11.2f);
                    foval(canvas,15.2f,13.8f,19.2f,17f,0xFF2F7CF6); break;
                case "videoSpeed":
                    frr(canvas,2.8f,5.5f,21.2f,18.5f,4.2f,0xFF93C5FD);
                    fpoly(canvas,0XFFFFFFFF,7.2f,9,11.4f,12,7.2f,15);
                    fpoly(canvas,0xFFDBEAFE,12.6f,9,16.8f,12,12.6f,15); break;
                case "audioSpeed": {
                    Path g=new Path(); g.moveTo(3.5f,18.5f);
                    g.arcTo(new RectF(3.5f,5.5f,20.5f,22.5f),180,180); g.close();
                    fill.setStyle(Paint.Style.FILL); fill.setColor(0xFF93C5FD);
                    canvas.drawPath(g,fill);
                    sline(canvas,12,16.5f,16.8f,9.5f,0XFFFFFFFF,2.2f);
                    fc(canvas,12,16.8f,2.2f,0XFFFFFFFF);
                    sline(canvas,6,14.5f,7.8f,15.6f,0XFFFFE4E6,1.8f);
                    sline(canvas,18,14.5f,16.2f,15.6f,0XFFFFE4E6,1.8f); break; }
                case "toM4a":
                    spath(canvas,arcPath(3.8f,3.8f,20.2f,20.2f,55,285),0xFF2F7CF6,2.4f);
                    fpoly(canvas,0xFF2F7CF6,3.4f,13.5f,3.2f,18.6f,8.2f,16.2f);
                    frr(canvas,8.2f,9.8f,10.2f,14.6f,1f,0xFF93C5FD);
                    frr(canvas,11.2f,7.6f,13.2f,16.8f,1f,0xFF2F7CF6);
                    frr(canvas,14.2f,10.4f,16.2f,14f,1f,0xFF93C5FD); break;
                case "volume":
                    // v1.14.40: clean Samsung-blue family,
                    // no pink/purple arcs.
                    fpoly(canvas,0xFF2F7CF6,3.5f,9.8f,7.5f,9.8f,13,5.5f,13,18.5f,7.5f,14.2f,3.5f,14.2f);
                    spath(canvas,arcPath(13.5f,8.5f,20.5f,15.5f,-55,110),0xFF2F7CF6,2.1f);
                    spath(canvas,arcPath(11.5f,5.8f,23f,18.2f,-55,110),0xFF93C5FD,2.1f); break;
                case "fade": {
                    int[] fc2={0xFF2F7CF6,0xFF2F7CF6,0xFF93C5FD,0xFF2F7CF6};
                    float[] fh={6,10,14,18};
                    for(int i=0;i<4;i++) frr(canvas,4.4f+i*4.4f,20-fh[i],7.2f+i*4.4f,20,1.4f,fc2[i]);
                    break; }
                case "cover":
                    frr(canvas,3.5f,3.5f,20.5f,20.5f,4.5f,0xFF2F7CF6);
                    fc(canvas,12,12,6.4f,0xFF2F7CF6);
                    fc(canvas,12,12,2.4f,0xFF93C5FD);
                    fc(canvas,9.8f,9.8f,1.1f,0XFFFFFFFF); break;
                case "ringtone": case "resetTone": {
                    Path b=new Path(); b.moveTo(6.5f,16.5f); b.lineTo(6.5f,11);
                    b.cubicTo(6.5f,7.2f,8.8f,5f,12,5f);
                    b.cubicTo(15.2f,5f,17.5f,7.2f,17.5f,11);
                    b.lineTo(17.5f,16.5f); b.lineTo(19.5f,18.8f);
                    b.lineTo(4.5f,18.8f); b.close();
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor("ringtone".equals(name)?0xFF93C5FD:ACCENT_DEEP);
                    canvas.drawPath(b,fill);
                    fc(canvas,12,20.6f,2f,"ringtone".equals(name)?0xFFDBEAFE:SELECTION_BLUE);
                    if("ringtone".equals(name)){
                        spath(canvas,arcPath(1.5f,6,9,17.5f,120,120),0xFF93C5FD,2f);
                        spath(canvas,arcPath(15,6,22.5f,17.5f,-60,120),0xFF93C5FD,2f);
                    } else {
                        spath(canvas,arcPath(14.5f,2.8f,21.8f,10.1f,-30,240),SELECTION_BLUE,2.1f);
                        fpoly(canvas,SELECTION_BLUE,21.9f,8.8f,21.7f,12.4f,18.4f,10.2f);
                    }
                    break; }
                case "presets":
                    sline(canvas,4,7,20,7,0xFF2F7CF6,2.4f);
                    sline(canvas,4,12,20,12,0xFF2F7CF6,2.4f);
                    sline(canvas,4,17,20,17,0xFF2F7CF6,2.4f);
                    fc(canvas,9,7,3f,0xFF93C5FD); fc(canvas,9,7,1.3f,0XFFFFFFFF);
                    fc(canvas,15.5f,12,3f,0xFF2F7CF6); fc(canvas,15.5f,12,1.3f,0XFFFFFFFF);
                    fc(canvas,7.5f,17,3f,0xFF2F7CF6); fc(canvas,7.5f,17,1.3f,0XFFFFFFFF); break;
                case "activity":
                    spath(canvas,polyPath(3,12,8,12,10.5f,5.5f,14,18.5f,16.2f,12,21,12),0xFF2F7CF6,2.4f);
                    fc(canvas,21,12,1.7f,0xFF93C5FD); break;
                case "download":
                    line(canvas, 12, 4, 12, 15);
                    p.moveTo(6.5f, 10.5f); p.lineTo(12, 16);
                    p.lineTo(17.5f, 10.5f);
                    canvas.drawPath(p, paint); p.reset();
                    line(canvas, 5, 20, 19, 20); break;
                case "more":
                    fc(canvas, 12, 5.5f, 1.9f, main);
                    fc(canvas, 12, 12, 1.9f, main);
                    fc(canvas, 12, 18.5f, 1.9f, main); break;
                case "phone":
                    rect(canvas, 7, 3, 17, 21, 2.6f);
                    line(canvas, 10.5f, 18.2f, 13.5f, 18.2f); break;
                case "imageLine":
                    rect(canvas, 3.5f, 5, 20.5f, 19, 3);
                    circle(canvas, 16.4f, 9.4f, 1.7f);
                    p.moveTo(4.5f, 18); p.lineTo(10, 12);
                    p.lineTo(13.4f, 15.4f); p.lineTo(15.8f, 13.2f);
                    p.lineTo(19.5f, 18);
                    canvas.drawPath(p, paint); break;
                case "videoLine":
                    rect(canvas, 3.5f, 6, 20.5f, 18, 3.4f);
                    p.moveTo(10.2f, 9.4f); p.lineTo(15.6f, 12);
                    p.lineTo(10.2f, 14.6f); p.close();
                    fillPath(canvas, p); break;
                case "folderYellow":
                    // Preview folder: warm yellow body, lighter
                    // front face, no outline clutter.
                    fpoly(canvas, 0xFFF2B705,
                        3,7, 9.4f,7, 11.6f,9.6f, 21,9.6f,
                        21,18.6f, 3,18.6f);
                    frr(canvas, 3, 11.2f, 21, 18.8f, 2.2f,
                        0xFFFFC61A);
                    sline(canvas, 5.4f, 14.6f, 18.6f, 14.6f,
                        0xFFE8A90C, 1.7f); break;
                case "move":
                    rect(canvas, 3.5f, 6, 20.5f, 18, 3);
                    line(canvas, 12, 9, 12, 15);
                    p.moveTo(9, 12.5f); p.lineTo(12, 15.5f); p.lineTo(15, 12.5f);
                    canvas.drawPath(p, paint); break;
                case "copy":
                    rect(canvas, 8, 8, 20, 20, 2.6f);
                    p.moveTo(16, 8); p.lineTo(16, 6.6f);
                    p.quadTo(16, 4, 13.4f, 4); p.lineTo(6.6f, 4);
                    p.quadTo(4, 4, 4, 6.6f); p.lineTo(4, 13.4f);
                    p.quadTo(4, 16, 6.6f, 16); p.lineTo(8, 16);
                    canvas.drawPath(p, paint); break;
                case "rename":
                    p.moveTo(4, 20); p.lineTo(5.2f, 15.8f); p.lineTo(16.8f, 4.2f);
                    p.lineTo(19.8f, 7.2f); p.lineTo(8.2f, 18.8f); p.close();
                    canvas.drawPath(p, paint);
                    line(canvas, 14.8f, 6.2f, 17.8f, 9.2f); break;
                case "grid":
                    rect(canvas, 4, 4, 10.5f, 10.5f, 2);
                    rect(canvas, 13.5f, 4, 20, 10.5f, 2);
                    rect(canvas, 4, 13.5f, 10.5f, 20, 2);
                    rect(canvas, 13.5f, 13.5f, 20, 20, 2); break;
                default:
                    fillDuoCircle(canvas, 12, 12, 7);
                    circle(canvas, 12, 12, 7);
            }
        }

        // ---- v1.14.0 two-tone tool artwork helpers ----
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private void frr(Canvas c,float l,float t,float r,float b,float rad,int col){
            fill.setStyle(Paint.Style.FILL); fill.setColor(col);
            c.drawRoundRect(new RectF(l,t,r,b),rad,rad,fill); }
        private void fc(Canvas c,float x,float y,float rad,int col){
            fill.setStyle(Paint.Style.FILL); fill.setColor(col);
            c.drawCircle(x,y,rad,fill); }
        private void foval(Canvas c,float l,float t,float r,float b,int col){
            fill.setStyle(Paint.Style.FILL); fill.setColor(col);
            c.drawOval(new RectF(l,t,r,b),fill); }
        private void fpoly(Canvas c,int col,float... pts){
            Path q=new Path(); q.moveTo(pts[0],pts[1]);
            for(int i=2;i<pts.length;i+=2) q.lineTo(pts[i],pts[i+1]);
            q.close(); fill.setStyle(Paint.Style.FILL); fill.setColor(col);
            c.drawPath(q,fill); }
        private void sline(Canvas c,float x1,float y1,float x2,float y2,int col,float w){
            fill.setStyle(Paint.Style.STROKE); fill.setColor(col);
            fill.setStrokeWidth(w); fill.setStrokeCap(Paint.Cap.ROUND);
            fill.setStrokeJoin(Paint.Join.ROUND); c.drawLine(x1,y1,x2,y2,fill); }
        private void spath(Canvas c,Path q,int col,float w){
            fill.setStyle(Paint.Style.STROKE); fill.setColor(col);
            fill.setStrokeWidth(w); fill.setStrokeCap(Paint.Cap.ROUND);
            fill.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q,fill); }
        private void scissors(Canvas c,float ox,float oy){
            sline(c,ox,oy,ox+6.5f,oy+6.5f,0xFF1A63D9,1.9f);
            sline(c,ox+6.5f,oy,ox,oy+6.5f,0xFF1A63D9,1.9f);
            fc(c,ox-0.6f,oy-0.6f,1.9f,0xFF1A63D9);
            fc(c,ox+7.1f,oy-0.6f,1.9f,0xFF1A63D9);
            fc(c,ox-0.6f,oy-0.6f,0.85f,0xFFFFFFFF);
            fc(c,ox+7.1f,oy-0.6f,0.85f,0xFFFFFFFF); }
        private void plusBadge(Canvas c,float x,float y){
            fc(c,x,y,4.1f,0xFF1B7FD4);
            sline(c,x-2f,y,x+2f,y,0xFFFFFFFF,1.7f);
            sline(c,x,y-2f,x,y+2f,0xFFFFFFFF,1.7f); }
        private void note(Canvas c,float x,float y,int col,int accent){
            sline(c,x+4.6f,y+5.6f,x+4.6f,y-5.4f,col,2f);
            fpoly(c,accent,x+4.6f,y-5.4f,x+9f,y-7f,x+9f,y-3.4f,x+4.6f,y-1.8f);
            foval(c,x-1.2f,y+3.4f,x+5.2f,y+8f,col); }
        private Path polyPath(float... pts){
            Path q=new Path(); q.moveTo(pts[0],pts[1]);
            for(int i=2;i<pts.length;i+=2) q.lineTo(pts[i],pts[i+1]);
            return q; }
        private Path arcPath(float l,float t,float r,float b,float st,float sw){
            Path q=new Path(); q.arcTo(new RectF(l,t,r,b),st,sw); return q; }
        private void fillDuo(Canvas c, Path p) { c.drawPath(p, duo); }
        private void fillDuoCircle(Canvas c, float x, float y, float r) {
            c.drawCircle(x, y, r, duo);
        }
        private void fillDuoRect(Canvas c, float l, float t, float r,
                                 float b, float rad) {
            c.drawRoundRect(new RectF(l, t, r, b), rad, rad, duo);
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

    /** Colourful filled-duotone icon tile, same everywhere. */
    public static FrameLayout iconTile2(Context c, Palette p, String name,
                                        int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        int color = iconColorFor(name);
        f.setBackground(iconTileSurface(c, p, sizeDp * 0.28f));
        f.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        IconView iv = icon(c, name, Math.round(sizeDp * 0.70f), color);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(c, Math.round(sizeDp * 0.70f)),
            dp(c, Math.round(sizeDp * 0.70f)));
        lp.gravity = Gravity.CENTER;
        f.addView(iv, lp);
        return f;
    }

    /**
     * Platform Pass hero background: dark gradient body,
     * translucent play ribbon sweeping from the right, gloss
     * and hairline border, as before v1.14.11.
     */
    public static final class HeroView extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean flip;
        private final RectF rect = new RectF();
        private final Path clip = new Path();
        private final Path ribbon = new Path();
        private final Path play = new Path();
        private LinearGradient bodyShader, ribbonShader, glossShader;
        private int cachedW, cachedH;
        public HeroView(Context c) { this(c, false); }
        public HeroView(Context c, boolean flip) {
            super(c);
            this.flip = flip;
            setWillNotDraw(false);
            // Soft premium shadow kept, at a quarter of the old
            // elevation: a 10dp shadow over scrolling content is
            // re-composited every frame for almost no visual gain.
            setElevation(dp(c, 4));
            pressable(this);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = dp(getContext(), 26);
            if (cachedW != (int) w || cachedH != (int) h) {
                cachedW = (int) w; cachedH = (int) h;
                bodyShader = new LinearGradient(
                    flip ? w : 0, 0, flip ? 0 : w, h,
                    new int[]{0xFF24272F, 0xFF14161A},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP);
                ribbonShader = new LinearGradient(w * 0.55f, h, w, 0,
                    new int[]{0x00FFFFFF, 0x59FFFFFF, 0x26FFFFFF},
                    null, Shader.TileMode.CLAMP);
                glossShader = new LinearGradient(0, 0, 0, h * 0.5f,
                    0x33FFFFFF, Color.TRANSPARENT,
                    Shader.TileMode.CLAMP);
                clip.reset();
                rect.set(0, 0, w, h);
                clip.addRoundRect(rect, r, r, Path.Direction.CW);
                ribbon.reset();
                ribbon.moveTo(w * 0.58f, h * 1.05f);
                ribbon.cubicTo(w * 0.72f, h * 0.55f, w * 0.80f,
                    h * 0.42f, w * 1.02f, h * 0.30f);
                ribbon.lineTo(w * 1.02f, h * 0.72f);
                ribbon.cubicTo(w * 0.86f, h * 0.82f, w * 0.76f,
                    h * 0.95f, w * 0.72f, h * 1.05f);
                ribbon.close();
                play.reset();
                play.moveTo(w * 0.79f, h * 0.27f);
                play.lineTo(w * 0.93f, h * 0.50f);
                play.lineTo(w * 0.79f, h * 0.73f);
                play.close();
            }
            rect.set(0, 0, w, h);
            canvas.save();
            canvas.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(bodyShader);
            canvas.drawRect(rect, paint);
            paint.setShader(ribbonShader);
            canvas.drawPath(ribbon, paint);
            paint.setShader(null);
            paint.setColor(0x1FFFFFFF);
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.004f));
            paint.setColor(0x2EFFFFFF);
            canvas.drawPath(play, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(glossShader);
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



    /**
     * Wrapping chip container. Chips never clip at the right edge:
     * when a chip does not fit, it moves to the next row. This replaces
     * horizontal chip scrollers, which cut chips in half on device.
     */
    public static final class FlowLayout extends ViewGroup {
        private final int hGap;
        private final int fitGap;
        private final int vGap;
        private int[] lastPlan;
        public FlowLayout(Context c) {
            super(c);
            hGap = dp(c, 8);
            fitGap = dp(c, Logic.CHIP_FIT_GAP_DP);
            // Chip touch boxes already carry the slim visual inset;
            // another row gap made stacked chips look oversized.
            vGap = dp(c, Logic.FLOW_ROW_GAP_DP);
        }

        /** Visible children in order. */
        private java.util.List<View> kids() {
            java.util.List<View> out = new java.util.ArrayList<>();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() != GONE) out.add(child);
            }
            return out;
        }

        /** v1.14.17: chips per line from Logic.chipRowPlan, so a
         *  short row fits one equal line and a long row wraps
         *  balanced, never one orphan chip underneath. */
        private int[] plan(java.util.List<View> kids, int maxW) {
            float density = getResources().getDisplayMetrics().density;
            int totalDp = 0, longest = 0;
            int unspecified = MeasureSpec.makeMeasureSpec(
                0, MeasureSpec.UNSPECIFIED);
            for (View child : kids) {
                child.measure(unspecified, unspecified);
                totalDp += Math.round(
                    child.getMeasuredWidth() / density);
                if (child instanceof TextView) {
                    CharSequence t = ((TextView) child).getText();
                    if (t != null) {
                        longest = Math.max(longest, t.length());
                    }
                }
            }
            totalDp += Math.round(hGap / density)
                * Math.max(0, kids.size() - 1);
            return Logic.chipRowPlan(kids.size(), totalDp,
                Math.round(maxW / density), longest);
        }


        @Override protected void onMeasure(int widthSpec,
                                           int heightSpec) {
            int maxW = MeasureSpec.getSize(widthSpec)
                - getPaddingLeft() - getPaddingRight();
            java.util.List<View> kids = kids();
            if (kids.isEmpty()) {
                setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                    resolveSize(getPaddingTop() + getPaddingBottom(),
                        heightSpec));
                return;
            }
            int[] plan = plan(kids, maxW);
            lastPlan = plan;
            int y = 0, index = 0;
            for (int perRow : plan) {
                int rowH = 0;
                // v1.14.24: every row fills the full width with
                // equal pills. Natural widths left small round
                // chips hugging the left with empty space right
                // (owner Video & Audio screenshot).
                int cellW = (maxW - fitGap * (perRow - 1)) / perRow;
                for (int j = 0; j < perRow && index < kids.size();
                        j++, index++) {
                    View child = kids.get(index);
                    child.measure(
                        MeasureSpec.makeMeasureSpec(
                            cellW, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(
                            dp(getContext(),
                                Logic.CHIP_HEIGHT_DP),
                            MeasureSpec.EXACTLY));
                    rowH = Math.max(rowH,
                        child.getMeasuredHeight());
                }
                y += rowH + vGap;
            }
            int height = y - vGap + getPaddingTop()
                + getPaddingBottom();
            setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                resolveSize(height, heightSpec));
        }

        @Override protected void onLayout(boolean changed, int l,
                                          int t, int r, int b) {
            int maxW = r - l - getPaddingLeft() - getPaddingRight();
            java.util.List<View> kids = kids();
            if (kids.isEmpty()) return;
            int[] plan = lastPlan != null ? lastPlan
                : plan(kids, maxW);
            int y = getPaddingTop(), index = 0;
            for (int perRow : plan) {
                int x = getPaddingLeft(), rowH = 0;
                int cellW = (maxW - fitGap * (perRow - 1)) / perRow;
                for (int j = 0; j < perRow && index < kids.size();
                        j++, index++) {
                    View child = kids.get(index);
                    int ch = child.getMeasuredHeight();
                    child.layout(x, y, x + cellW, y + ch);
                    x += cellW + fitGap;
                    rowH = Math.max(rowH, ch);
                }
                y += rowH + vGap;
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
     * Premium in-app back button: solid layered circle, faded
     * coral hairline ring, clean chevron. Same on every screen.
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
                p.dark ? 0xD9FFFFFF : 0xCC14161A);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(c, 22), dp(c, 22));
            lp.gravity = Gravity.CENTER;
            addView(chevron, lp);
        }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w, h) / 2f - 1f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(palette.elevated);
            canvas.drawCircle(w / 2f, h / 2f, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(getContext(), 1)));
            paint.setShader(null);
            paint.setColor(0x592F7CF6);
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
                case "instagram": return 0xFFE1306C; // Instagram brand
                case "tiktok": return 0xFFFE2C55;
                case "discord": return 0xFF5865F2;
                case "youtube": return 0xFFFF4E45;
                case "whatsapp": return 0xFF25D366;
                case "github": return 0xFF9D8CFF;
                case "x": return 0xFFB9B9D9;
                case "linkedin": return 0xFF0A66C2;
                default: return ACCENT;
            }
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            canvas.translate((w - 24 * u) / 2f, (h - 24 * u) / 2f);
            canvas.scale(u, u);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.3f);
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
                case "linkedin": {
                    rect(canvas, 4, 4, 20, 20, 3.5f);
                    dot(canvas, 8.2f, 8.4f);
                    canvas.drawLine(8.2f, 11.5f, 8.2f, 17, paint);
                    p.moveTo(11.5f, 17); p.lineTo(11.5f, 11.5f);
                    p.cubicTo(13.5f, 10.2f, 16.5f, 11.2f,
                        16.5f, 14); p.lineTo(16.5f, 17);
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
        private IconView editStop;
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
        private float pitch = 1f; // Step 15 preview pitch
        private boolean toolSpeedLocked = false;
        private boolean toolMuted = false;
        private TextView speedChip;
        private LinearLayout controlBar;
        private android.widget.ProgressBar bufferingView;
        private boolean buffering = false;
        private long lastControlTouchMs =
            android.os.SystemClock.elapsedRealtime();
        private AspectOverlay aspectOverlay;
        private boolean aspectEdit = false;
        private long rangeStartMs = -1;
        private long rangeEndMs = -1;
        // v1.11.4: pending seek target. The decoder reports a
        // stale/0 position while a large-file seek is in flight;
        // the UI and skip buttons must use the target, never fall
        // back to start. Cleared on seek complete.
        private long pendingSeekMs = -1;
        private long lastPreviewSeekMs = 0;
        private boolean errorRetried = false;
        // v1.14.27: fullscreen stage, so background can pause it
        // too and its dismiss never resumes inline by itself.
        private VideoView fullscreenVideo;
        private boolean fullscreenUserPaused = false;

        interface PanListener {
            void onPan(float panX, float panY, float cropScale);
        }
        /** True while the activity moves this player into a rebuilt
         *  screen, so detach must not kill playback or flash black. */
        boolean reuseDetach = false;

        Uri playerUri() { return uri; }

        void setPlayerHeight(int heightDp) {
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(getContext(), heightDp)));
        }

        /** Exact aspect-fit box, centred in its column. Width is
         *  real dp (not MATCH_PARENT) so portrait video narrows
         *  with its height cap instead of showing black side bars. */
        void setPlayerSize(int widthDp, int heightDp) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(getContext(), widthDp), dp(getContext(), heightDp));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            setLayoutParams(lp);
        }

        /** Stop: pause and return to the start, poster back on. */
        public void stopNow() {
            video.pause();
            stopRange();
            seekInternal(0);
            poster.setVisibility(VISIBLE);
            showControls();
            update();
        }

        /** Seek the preview, used by trim handles and manual time. */
        public void seekToMs(long ms) {
            poster.setVisibility(GONE);
            seekInternal(ms);
            showControls();
            update();
        }

        /** One seek path: closest-sync (keyframe) on API 26+, the
         *  MediaPlayer equivalent of Media3 CLOSEST_SYNC, with the
         *  target preserved until the decoder lands there. */
        private void seekInternal(long ms) {
            long dur = video.getDuration();
            long target = Math.max(0, dur > 0 ? Math.min(ms, dur) : ms);
            pendingSeekMs = target;
            if (bufferingView != null) {
                bufferingView.setVisibility(VISIBLE);
            }
            try {
                if (mediaPlayer != null
                        && android.os.Build.VERSION.SDK_INT >= 26) {
                    mediaPlayer.seekTo(target,
                        android.media.MediaPlayer.SEEK_CLOSEST_SYNC);
                } else {
                    video.seekTo((int) target);
                }
            } catch (Exception ignored) {
                try { video.seekTo((int) target); }
                catch (Exception ignored2) {}
            }
            update();
        }

        public int positionMs() {
            return (int) Logic.displayPositionMs(pendingSeekMs,
                video.getCurrentPosition());
        }

        public boolean isPlayingNow() { return video.isPlaying(); }

        /** Preview at the chosen Speed tool value, live.
         *  Locks the player chip to the tool value so preview
         *  and export can never diverge (Step 08 critic). */
        public void setPreviewSpeed(float value) {
            // Pitch explicitly back to natural, so an
            // Audio Speed pitch never leaks into another
            // tool's preview (Step 15 critic).
            setPreviewSpeedPitch(value, 0);
        }

        /** Step 15: preview at the exact chosen speed and
         *  pitch semitones, chip locked to the tool value
         *  so preview and export can never diverge. */
        public boolean setPreviewSpeedPitch(float value,
                int semitones) {
            toolSpeedLocked = true;
            speed = Logic.clampSpeed(value);
            pitch = Logic.pitchFactor(semitones);
            if (speedChip != null) {
                speedChip.setText(Logic.playerSpeedLabel(speed));
            }
            return applySpeed();
        }


        /** Step 15: leaving Audio Speed resets pitch to
         *  natural so it never leaks into another tool. */
        public void resetPreviewPitch() {
            pitch = 1f;
            applySpeed();
        }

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
            seekInternal(startMs);
            PlaybackGuard.claim(this);
            video.start();
            showControls();
            update();
        }

        public void stopRange() {
            rangeStartMs = -1;
            rangeEndMs = -1;
        }

        /** Step 12: selection moved while looping; update
         *  the loop bounds without restarting playback. */
        public void setRangeMs(long startMs, long endMs) {
            if (rangeActive()) {
                rangeStartMs = startMs;
                rangeEndMs = endMs;
            }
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
                                     float cropScale,
                                     PanListener listener) {
            if (aspect == 0 || srcW <= 0 || srcH <= 0) {
                aspectEdit = false;
                if (aspectOverlay != null) {
                    aspectOverlay.setVisibility(GONE);
                }
                if (editStop != null) editStop.setVisibility(GONE);
                if (controlBar != null) {
                    controlBar.setVisibility(VISIBLE);
                }
                update();
                return;
            }
            // Crop editor: seek bar hidden so drag/pinch never
            // fights it, but direct play/pause + stop stay visible
            // on the player (user: screen se direct play/stop nahi
            // tha). Buttons are separate touch targets above the
            // overlay, frame drag still works everywhere else.
            aspectEdit = true;
            if (controlBar != null) controlBar.setVisibility(GONE);
            if (aspectOverlay == null) {
                aspectOverlay = new AspectOverlay(getContext());
                FrameLayout.LayoutParams olp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
                olp.setMargins(0, 0, 0, 0);
                addView(aspectOverlay, olp);
            }
            aspectOverlay.setVisibility(VISIBLE);
            aspectOverlay.configure(aspect, fitMode, srcW, srcH,
                panX, panY, cropScale, listener);
            if (centerPlay != null) bringChildToFront(centerPlay);
            if (editStop != null) {
                editStop.setVisibility(VISIBLE);
                bringChildToFront(editStop);
            }
            update();
        }

        /** Crop and fit frame drawn over the live video. */
        final class AspectOverlay extends View {
            private int aspect, fitMode, srcW, srcH;
            private float panX, panY, cropScale = 1f;
            private PanListener listener;
            private float downX, downY, startPanX, startPanY;
            private float startScale = 1f, pinchStartSpan = 0f;
            private int dragMode = 0; // 0 pan, 1 corner, 2 pinch
            private int cornerSignX = 1, cornerSignY = 1;
            private boolean dragged;
            private final Paint scrim = new Paint();
            private final Paint border = new Paint();
            private final Paint labelPaint = new Paint();

            AspectOverlay(Context c) {
                super(c);
                scrim.setColor(0x8C14161A);
                border.setColor(ACCENT);
                border.setStyle(Paint.Style.STROKE);
                border.setStrokeWidth(dp(c, 2));
                border.setAntiAlias(true);
                labelPaint.setColor(Color.WHITE);
                labelPaint.setTextSize(dp(c, 12));
                labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
                labelPaint.setAntiAlias(true);
                setContentDescription("Crop frame, drag to move, pinch or corner to resize");
            }

            void configure(int aspect, int fitMode, int srcW, int srcH,
                           float panX, float panY, float cropScale,
                           PanListener listener) {
                this.aspect = aspect;
                this.fitMode = fitMode;
                this.srcW = srcW;
                this.srcH = srcH;
                this.panX = panX;
                this.panY = panY;
                this.cropScale = Logic.clampCropScale(cropScale);
                this.listener = listener;
                // Blur preview keeps the fill visible under a
                // lighter scrim; crop and matte mask solidly.
                scrim.setColor(fitMode == Logic.FIT_BLUR
                    ? 0x5914161A : 0x8C14161A);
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
                        panX, panY, cropScale);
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

            private RectF targetRect(RectF video) {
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
                return new RectF(tl, tt, tl + tw, tt + th);
            }

            private void dimOutside(Canvas canvas, RectF outer,
                                    RectF inner, Paint paint) {
                canvas.drawRect(outer.left, outer.top,
                    outer.right, inner.top, paint);
                canvas.drawRect(outer.left, inner.bottom,
                    outer.right, outer.bottom, paint);
                canvas.drawRect(outer.left, inner.top,
                    inner.left, inner.bottom, paint);
                canvas.drawRect(inner.right, inner.top,
                    outer.right, inner.bottom, paint);
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (srcW <= 0 || getWidth() <= 0) return;
                RectF video = videoRect();
                RectF frame = frameRect(video);
                if (fitMode == Logic.FIT_CROP) {
                    // Dim everything the encoder will cut away.
                    dimOutside(canvas, video, frame, scrim);
                } else {
                    // Accurate fit preview: target canvas, sharp
                    // whole frame inside; Matte bars solid, Blur
                    // fill stays visible under a light scrim.
                    RectF target = targetRect(video);
                    dimOutside(canvas, video, target, scrim);
                    Paint fill = new Paint();
                    fill.setColor(fitMode == Logic.FIT_MATTE
                        ? 0xFF14161A : 0x4014161A);
                    dimOutside(canvas, target, frame, fill);
                    canvas.drawRect(target, border);
                }
                canvas.drawRect(frame, border);
                if (fitMode == Logic.FIT_CROP) {
                    // Corner resize handles, aspect locked.
                    Paint handle = new Paint();
                    handle.setColor(Color.WHITE);
                    handle.setAntiAlias(true);
                    float r = dp(getContext(), 7);
                    canvas.drawCircle(frame.left, frame.top, r, handle);
                    canvas.drawCircle(frame.right, frame.top, r, handle);
                    canvas.drawCircle(frame.left, frame.bottom, r, handle);
                    canvas.drawCircle(frame.right, frame.bottom, r, handle);
                    Paint dot = new Paint();
                    dot.setColor(ACCENT);
                    dot.setAntiAlias(true);
                    float dr = dp(getContext(), 4);
                    canvas.drawCircle(frame.left, frame.top, dr, dot);
                    canvas.drawCircle(frame.right, frame.top, dr, dot);
                    canvas.drawCircle(frame.left, frame.bottom, dr, dot);
                    canvas.drawCircle(frame.right, frame.bottom, dr, dot);
                }
                String label = Logic.aspectLabel(aspect) + " "
                    + Logic.fitLabel(fitMode)
                    + (fitMode == Logic.FIT_CROP ? " \u00b7 drag" : "");
                float tw = labelPaint.measureText(label)
                    + dp(getContext(), 16);
                float lx = Math.max(video.left + dp(getContext(), 8),
                    Math.min(frame.left + dp(getContext(), 8),
                        video.right - tw - dp(getContext(), 8)));
                float ly = Math.max(video.top + dp(getContext(), 8),
                    frame.top + dp(getContext(), 8));
                Paint chipBg = new Paint();
                chipBg.setColor(0xCC14161A);
                chipBg.setAntiAlias(true);
                canvas.drawRoundRect(lx, ly, lx + tw,
                    ly + dp(getContext(), 24), dp(getContext(), 12),
                    dp(getContext(), 12), chipBg);
                canvas.drawText(label, lx + dp(getContext(), 8),
                    ly + dp(getContext(), 16), labelPaint);
            }

            private void disallowIntercept(boolean disallow) {
                android.view.ViewParent parent = getParent();
                while (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(disallow);
                    parent = parent.getParent();
                }
            }

            private void notifyPan() {
                invalidate();
                if (listener != null) {
                    listener.onPan(panX, panY, cropScale);
                }
            }

            @Override public boolean onTouchEvent(MotionEvent e) {
                if (fitMode != Logic.FIT_CROP) {
                    if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        toggle();
                    }
                    return true;
                }
                RectF video = videoRect();
                RectF frame = frameRect(video);
                int[] r = Logic.cropRect(srcW, srcH, aspect,
                    panX, panY, cropScale);
                float travelX = (srcW - r[2]) * video.width() / srcW;
                float travelY = (srcH - r[3]) * video.height() / srcH;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        downX = e.getX();
                        downY = e.getY();
                        startPanX = panX;
                        startPanY = panY;
                        startScale = cropScale;
                        dragged = false;
                        dragMode = 0;
                        float hit = dp(getContext(), 28);
                        float[][] corners = {
                            {frame.left, frame.top, -1, -1},
                            {frame.right, frame.top, 1, -1},
                            {frame.left, frame.bottom, -1, 1},
                            {frame.right, frame.bottom, 1, 1}};
                        for (float[] c : corners) {
                            if (Math.abs(e.getX() - c[0]) <= hit
                                    && Math.abs(e.getY() - c[1]) <= hit) {
                                dragMode = 1;
                                cornerSignX = (int) c[2];
                                cornerSignY = (int) c[3];
                                break;
                            }
                        }
                        disallowIntercept(true);
                        return true;
                    }
                    case MotionEvent.ACTION_POINTER_DOWN: {
                        if (e.getPointerCount() >= 2) {
                            dragMode = 2;
                            dragged = true;
                            startScale = cropScale;
                            pinchStartSpan = Math.max(1f,
                                (float) Math.hypot(
                                    e.getX(0) - e.getX(1),
                                    e.getY(0) - e.getY(1)));
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_MOVE: {
                        if (dragMode == 2
                                && e.getPointerCount() >= 2) {
                            float span = Math.max(1f,
                                (float) Math.hypot(
                                    e.getX(0) - e.getX(1),
                                    e.getY(0) - e.getY(1)));
                            cropScale = Logic.cropScaleAfterPinch(
                                startScale, span / pinchStartSpan);
                            notifyPan();
                            return true;
                        }
                        if (Math.abs(e.getX() - downX)
                                    > dp(getContext(), 3)
                                || Math.abs(e.getY() - downY)
                                    > dp(getContext(), 3)) {
                            dragged = true;
                        }
                        if (dragged && dragMode == 1) {
                            cropScale =
                                Logic.cropScaleAfterCornerDrag(
                                    startScale, e.getX() - downX,
                                    e.getY() - downY,
                                    frame.width(), frame.height(),
                                    cornerSignX, cornerSignY);
                            notifyPan();
                        } else if (dragged) {
                            // Both axes, bounds-clamped by pan maths;
                            // zoomed window has travel on each axis.
                            panX = Logic.panAfterDrag(startPanX,
                                e.getX() - downX, travelX);
                            panY = Logic.panAfterDrag(startPanY,
                                e.getY() - downY, travelY);
                            notifyPan();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_POINTER_UP:
                        // Re-anchor so lifting one pinch finger does
                        // not jump the frame.
                        downX = e.getX(0);
                        downY = e.getY(0);
                        startPanX = panX;
                        startPanY = panY;
                        startScale = cropScale;
                        dragMode = 0;
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        disallowIntercept(false);
                        if (!dragged) toggle();
                        dragMode = 0;
                        return true;
                    default:
                        return super.onTouchEvent(e);
                }
            }
        }

        public PlayerView(Context c, Palette p, Uri uri, int heightDp) {
            super(c);
            this.uri = uri;
            setBackground(solid(c, INK, Logic.PLAYER_RADIUS_DP));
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
            poster.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            poster.setBackground(gradient(c, Logic.PLAYER_RADIUS_DP));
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
                new int[]{0x0014161A, 0xB314161A, 0xE614161A});
            bar.setBackground(scrim);
            bar.setPadding(dp(c, 10), dp(c, 14), dp(c, 10), dp(c, 8));
            seek = new SeekBar(c);
            styleSeekBar(seek, p);
            seek.setMax(Logic.SEEK_BAR_MAX);
            seek.setContentDescription("Seek");
            seek.setLayoutParams(lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(c, Logic.SLIDER_TOUCH_HEIGHT_DP)));
            bar.addView(seek);
            LinearLayout controls = row(c);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            View back = iconCtrl(c, "rewind", "Back 10 seconds");
            playBtn = new IconView(c, "play", Color.WHITE);
            playBtn.setLayoutParams(lp(dp(c, 44), dp(c, TOUCH_MIN)));
            playBtn.setPadding(dp(c, 11), dp(c, 9), dp(c, 11), dp(c, 9));
            playBtn.setContentDescription("Play or pause");
            playBtn.setClickable(true);
            pressable(playBtn);
            View fwd = iconCtrl(c, "forward", "Forward 10 seconds");
            View stop = iconCtrl(c, "stop", "Stop");
            time = text(c, "0:00 / 0:00", 11, Color.WHITE, true);
            time.setSingleLine(true);
            // Full h:mm:ss always (was 0:09 / 3:5...): no ellipsize,
            // slimmer controls give the label its width.
            time.setPadding(dp(c, 4), 0, dp(c, 4), 0);
            // Full "0:00 / 9:11" always: never ellipsize, and
            // reserve real width so controls cannot squeeze it.
            time.setEllipsize(null);
            time.setMinWidth(dp(c, 96));
            speedChip = text(c, Logic.playerSpeedLabel(speed), 12.5f,
                Color.WHITE, true);
            speedChip.setGravity(Gravity.CENTER);
            speedChip.setMinHeight(dp(c, TOUCH_MIN));
            speedChip.setMinWidth(dp(c, 40));
            speedChip.setBackground(solid(c, 0x33FFFFFF, 999));
            speedChip.setPadding(dp(c, 6), 0, dp(c, 6), 0);
            speedChip.setContentDescription("Playback speed");
            pressable(speedChip);
            speedChip.setOnClickListener(v -> {
                if (toolSpeedLocked) {
                    showControls();
                    return;
                }
                speed = Logic.nextPlayerSpeed(speed);
                speedChip.setText(Logic.playerSpeedLabel(speed));
                applySpeed();
                showControls();
            });
            View full = iconCtrl(c, "fullscreen", "Fullscreen");
            controls.addView(back);
            controls.addView(playBtn);
            controls.addView(fwd);
            controls.addView(stop);
            // Time on its own row above the controls: full
            // "0:00 / 9:11" (and h:mm:ss) can never be squeezed
            // or overlapped by the speed chip in a narrow sheet.
            time.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            time.setLayoutParams(tlp);
            bar.addView(time);
            controls.addView(speedChip);
            controls.addView(full);
            controls.setGravity(Gravity.CENTER);
            bar.addView(controls);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            addView(bar, blp);
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));

            centerPlay = new IconView(c, "play", Color.WHITE);
            centerPlay.setBackground(solid(c, 0xB314161A, 999));
            centerPlay.setPadding(dp(c, 20), dp(c, 20), dp(c, 20), dp(c, 20));
            centerPlay.setContentDescription("Play");
            centerPlay.setClickable(true);
            pressable(centerPlay);
            centerPlay.setOnClickListener(v -> toggle());
            FrameLayout.LayoutParams cpLp = new FrameLayout.LayoutParams(
                dp(c, 68), dp(c, 68), Gravity.CENTER);
            addView(centerPlay, cpLp);
            editStop = new IconView(c, "stop", Color.WHITE);
            editStop.setBackground(solid(c, 0xB314161A, 999));
            editStop.setPadding(dp(c, 12), dp(c, 12),
                dp(c, 12), dp(c, 12));
            editStop.setContentDescription("Stop");
            editStop.setClickable(true);
            pressable(editStop);
            editStop.setOnClickListener(v -> stopNow());
            editStop.setVisibility(GONE);
            FrameLayout.LayoutParams esLp = new FrameLayout.LayoutParams(
                dp(c, 44), dp(c, 44), Gravity.CENTER);
            esLp.setMargins(dp(c, 104), 0, 0, 0);
            addView(editStop, esLp);
            bufferingView = new android.widget.ProgressBar(c);
            bufferingView.getIndeterminateDrawable().setColorFilter(
                ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
            bufferingView.setVisibility(GONE);
            bufferingView.setContentDescription("Buffering");
            FrameLayout.LayoutParams bufLp = new FrameLayout.LayoutParams(
                dp(c, 44), dp(c, 44), Gravity.CENTER);
            addView(bufferingView, bufLp);
            bringChildToFront(centerPlay);
            bringChildToFront(controlBar);

            stop.setOnClickListener(v -> { showControls(); stopNow(); });
            back.setOnClickListener(v -> { showControls(); skip(-Logic.SEEK_SKIP_MS); });
            fwd.setOnClickListener(v -> { showControls(); skip(Logic.SEEK_SKIP_MS); });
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
                applyPreviewVolume();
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
                mp.setOnSeekCompleteListener(player -> {
                    pendingSeekMs = -1;
                    buffering = false;
                    if (bufferingView != null) {
                        bufferingView.setVisibility(GONE);
                    }
                    update();
                });
                if (pendingSeekMs > 0) {
                    // Rebuild/recovery: land where the user was,
                    // never back at the start.
                    seekInternal(pendingSeekMs);
                } else if (video.getCurrentPosition() == 0) {
                    video.seekTo(1);
                }
                update();
            });
            video.setOnErrorListener((mp, what, extra) -> {
                long keepMs = Logic.displayPositionMs(pendingSeekMs,
                    video.getCurrentPosition());
                if (!errorRetried && keepMs > 0) {
                    // One recovery attempt at the same position.
                    errorRetried = true;
                    pendingSeekMs = keepMs;
                    mediaPlayer = null;
                    video.setVideoURI(uri);
                    return true;
                }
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
                            long targetMs = Logic.seekProgressMs(
                                progress, video.getDuration());
                            time.setText(Logic.playerTime(targetMs)
                                + " / " + Logic.playerTime(
                                    video.getDuration()));
                            // Throttled preview seek while scrubbing;
                            // a seek per tick resets the decoder and
                            // large files stick or jump to start.
                            long now = android.os.SystemClock
                                .elapsedRealtime();
                            if (Logic.seekPreviewDue(
                                    lastPreviewSeekMs, now)) {
                                lastPreviewSeekMs = now;
                                seekInternal(targetMs);
                            }
                        }
                    }
                    @Override public void onStartTrackingTouch(SeekBar s) {
                        scrubbing = true;
                        showControls();
                    }
                    @Override public void onStopTrackingTouch(SeekBar s) {
                        scrubbing = false;
                        if (video.getDuration() > 0) {
                            seekInternal(Logic.seekProgressMs(
                                s.getProgress(), video.getDuration()));
                        }
                        update();
                    }
                });
            handler.post(ticker);
            PlaybackGuard.register(this, this::pauseForBackground);
        }

        /**
         * v1.14.27: app background / another source claimed the
         * sound. Pause inline and fullscreen, clear the trim
         * loop, and leave the target state paused so the
         * surface coming back on reopen cannot restart music
         * by itself. Only a user play tap starts it again.
         */
        public void pauseForBackground() {
            try { video.pause(); } catch (Exception ignored) {}
            stopRange();
            if (fullscreenVideo != null) {
                try { fullscreenVideo.pause(); }
                catch (Exception ignored) {}
                fullscreenUserPaused = true;
            }
            showControls();
            update();
        }

        /** Release for good: unregister, stop, drop the player. */
        public void releasePlayer() {
            PlaybackGuard.unregister(this);
            handler.removeCallbacks(ticker);
            if (fullscreenVideo != null) {
                try { fullscreenVideo.stopPlayback(); }
                catch (Exception ignored) {}
                fullscreenVideo = null;
            }
            try { video.stopPlayback(); } catch (Exception ignored) {}
            mediaPlayer = null;
        }

        private View iconCtrl(Context c, String name, String desc) {
            IconView t = new IconView(c, name, Color.WHITE);
            t.setLayoutParams(lp(dp(c, 40), dp(c, TOUCH_MIN)));
            t.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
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
                    seekInternal(rangeStartMs);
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

        private boolean playerMotion() {
            return !(getContext() instanceof MainActivity)
                || ((MainActivity) getContext()).motionEnabled();
        }

        private void showControls() {
            lastControlTouchMs =
                android.os.SystemClock.elapsedRealtime();
            if (controlBar != null && !aspectEdit) {
                fadeVisibility(controlBar, true, playerMotion());
            }
        }

        private void hideControls() {
            if (controlBar != null && video.isPlaying()) {
                fadeVisibility(controlBar, false, playerMotion());
            }
        }

        /** Step 08: preview mute mirrors the export mute. */
        public void setPreviewMuted(boolean muted) {
            toolMuted = muted;
            applyPreviewVolume();
        }

        private void applyPreviewVolume() {
            if (mediaPlayer == null) return;
            try {
                float v = toolMuted ? 0f : 1f;
                mediaPlayer.setVolume(v, v);
            } catch (Exception ignored) {}
        }

        private boolean applySpeed() {
            if (mediaPlayer == null) return true;
            try {
                // Pitch is explicit: 1.0 unless Audio Speed
                // chose semitones, never a stale value
                // (Step 08/15 honesty). Failure is reported,
                // never silently claimed as previewing.
                mediaPlayer.setPlaybackParams(
                    mediaPlayer.getPlaybackParams()
                        .setSpeed(speed).setPitch(pitch));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        private void update() {
            int dur = Math.max(0, video.getDuration());
            long pos = Logic.displayPositionMs(pendingSeekMs,
                video.getCurrentPosition());
            if (!scrubbing && dur > 0) {
                seek.setProgress(Logic.seekBarProgress(pos, dur));
            }
            time.setText(Logic.playerTime(pos) + " / "
                + Logic.playerTime(dur));
            playBtn.setIconName(video.isPlaying() ? "pause" : "play");
            if (centerPlay != null) {
                centerPlay.setVisibility(previewFailed ? GONE
                    : aspectEdit || !video.isPlaying()
                        ? VISIBLE : GONE);
                centerPlay.setIconName(video.isPlaying()
                    ? "pause" : "play");
                centerPlay.setContentDescription(video.isPlaying()
                    ? "Pause" : "Play");
            }
            if (editStop != null) {
                editStop.setVisibility(aspectEdit && !previewFailed
                    ? VISIBLE : GONE);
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
                PlaybackGuard.claim(this);
                video.start();
            }
            showControls();
            update();
        }

        private void skip(int deltaMs) {
            // Base on the pending target while a seek is in
            // flight, so repeated +-10s taps keep moving instead
            // of re-seeking from a stale position.
            long base = Logic.displayPositionMs(pendingSeekMs,
                video.getCurrentPosition());
            seekInternal(Logic.seekClamp((int) base, deltaMs,
                video.getDuration()));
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
        dialog.setCancelable(true);
            FrameLayout root = new FrameLayout(c);
            root.setBackgroundColor(Color.BLACK);
            VideoView big = new VideoView(c);
            fullscreenVideo = big;
            fullscreenUserPaused = false;
            big.setVideoURI(uri);
            root.addView(big, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            TextView close = ctrl(c, "Close", "Close fullscreen");
            close.setBackground(solid(c, 0xB314161A, 999));
            close.setPadding(dp(c, 18), 0, dp(c, 18), 0);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
            clp.setMargins(0, dp(c, 18), dp(c, 18), 0);
            root.addView(close, clp);
            close.setOnClickListener(v -> dialog.dismiss());
            big.setOnClickListener(v -> {
                if (big.isPlaying()) {
                    big.pause();
                    fullscreenUserPaused = true;
                } else {
                    PlaybackGuard.claim(this);
                    fullscreenUserPaused = false;
                    big.start();
                }
            });
            big.setOnErrorListener((mp, what, extra) -> true);
            big.setOnPreparedListener(mp -> {
                try {
                    mp.setPlaybackParams(
                        mp.getPlaybackParams().setSpeed(speed)
                            .setPitch(pitch));
                } catch (Exception ignored) {}
                big.seekTo(pos);
                if (wasPlaying && !fullscreenUserPaused) {
                    PlaybackGuard.claim(this);
                    big.start();
                }
            });
            dialog.setOnDismissListener(d -> {
                fullscreenOpen = false;
                // Resume where fullscreen actually reached, not
                // where inline playback was before it opened.
                int returnPos = Logic.fullscreenReturnPosition(pos,
                    big.getCurrentPosition(), big.getDuration());
                // v1.14.27: resume inline only if fullscreen was
                // actually playing at close. The old
                // "|| wasPlaying" restarted music the user had
                // just paused in fullscreen (and after a
                // background pause) all by itself.
                boolean resume = big.isPlaying()
                    && !fullscreenUserPaused;
                big.stopPlayback();
                fullscreenVideo = null;
                seekInternal(returnPos);
                if (resume) {
                    PlaybackGuard.claim(this);
                    poster.setVisibility(GONE);
                    video.start();
                }
                update();
            });
            dialog.setContentView(root);
            Ui.fullScreenDialogWindow(dialog.getWindow(),
                Color.BLACK, true);
            dialog.show();
            // Re-assert after attach, OEM skins restore bars.
            root.post(() -> Ui.fullScreenDialogWindow(
                dialog.getWindow(), Color.BLACK, true));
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
                // Viewer/tool closed: player released, sound can
                // never outlive the screen that owned it.
                releasePlayer();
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

    /** Wide aspect-fit player (v1.11.3), same reuse path. */
    public static PlayerView player(Context c, Palette p, Uri uri,
                                    int widthDp, int heightDp) {
        if (c instanceof MainActivity) {
            return ((MainActivity) c).obtainPlayer(uri, widthDp, heightDp);
        }
        PlayerView v = new PlayerView(c, p, uri, heightDp);
        v.setPlayerSize(widthDp, heightDp);
        return v;
    }
}
