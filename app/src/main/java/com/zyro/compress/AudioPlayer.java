package com.zyro.compress;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pro audio player (v1.14.32, Samsung Music level v1.14.36,
 * own identity, not a copy). Full screen, theme aware (dark
 * navy / light white, Samsung blue accents, no pink), big
 * cover art (embedded picture when the file has one, clean
 * music tile otherwise) with its colours softly blurred
 * across the whole screen behind a readable palette scrim,
 * real embedded title/artist when the file carries them and
 * the honest file name otherwise, seek bar with times, big
 * round play with shuffle, previous, next and repeat
 * off/all/one, speed, a heart that saves to the same real
 * Favourites list Files uses, volume with mute, a queue bar
 * that pulls up into the full visible-audio list (tap a
 * track to play it, playing track highlighted, pull down to
 * return), and only audio tools with full names in the top
 * menu. The bottom Share/Open bar stays as the owner
 * approved it. PlaybackGuard registered: leaving the app
 * pauses it and it never resumes by itself; closing
 * releases the player completely.
 *
 * Step 30: playback runs on its own AudioPlayerEngine
 * (Media3 ExoPlayer playlist, gapless track changes, real
 * shuffle order and repeat modes), the seek bar is a real
 * waveform decoded from the file (WaveformExtractor), the
 * queue is a recycling list with drag-to-reorder, there is
 * a sleep timer (minutes or end of track), an Audio info
 * panel with real codec/bitrate/sample rate/channels/size,
 * position tools (Cut from here, Set as ringtone, Fade
 * this part) and an A/B mode that switches original and
 * tool result at the same position.
 */
public final class AudioPlayer {
    private AudioPlayer() {}

    public static final class Track {
        public final Uri uri;
        public final String name;
        public final String meta;
        public final long durationMs;
        public final Object ref;
        public Track(Uri uri, String name, String meta,
                     long durationMs, Object ref) {
            this.uri = uri;
            this.name = name == null ? "" : name;
            this.meta = meta == null ? "" : meta;
            this.durationMs = durationMs;
            this.ref = ref;
        }
    }

    public interface Host {
        List<GalleryViewer.ToolItem> tools(Track track);
        void share(Track track);
        void open(Track track);
        /** Step 30: tools seeded at the playback position
         *  (Cut from here, Set as ringtone, Fade this part).
         *  Empty by default; hosts that can seed override. */
        default List<GalleryViewer.ToolItem> positionTools(
                Track track, long positionMs) {
            return Collections.emptyList();
        }
    }

    // v1.14.38: the open player, so only one full-screen
    // window exists at a time (viewer ghost over player).
    private static Player attached;

    static void closeAttached() {
        Player pl = attached;
        attached = null;
        if (pl != null && pl.dialog != null) {
            try { pl.dialog.dismiss(); } catch (Exception ignored) {}
        }
    }

    public static void show(MainActivity a, List<Track> tracks,
                            int index, Host host) {
        if (a == null || tracks == null || tracks.isEmpty()
                || host == null) return;
        GalleryViewer.closeAttached();
        closeAttached();
        new Player(a, new ArrayList<>(tracks),
            Math.max(0, Math.min(index, tracks.size() - 1)),
            host, false).open();
    }

    /** Step 30 A/B: result first (B), original second (A).
     *  The A/B chip switches side at the same position and
     *  play state, so the ear compares the same moment. */
    public static void showAB(MainActivity a, Track original,
                              Track result, Host host) {
        if (a == null || original == null || result == null
                || host == null) return;
        List<Track> pair = new ArrayList<>();
        pair.add(result);
        pair.add(original);
        GalleryViewer.closeAttached();
        closeAttached();
        new Player(a, pair, 0, host, true).open();
    }

    private static final class Player {
        private final MainActivity a;
        private final Ui.Palette p;
        private final List<Track> tracks;
        private final Host host;
        private final boolean abMode;
        private final Handler main =
            new Handler(Looper.getMainLooper());
        private int index;
        private Dialog dialog;
        private AudioPlayerEngine engine;
        private boolean ready = false;
        private boolean seeking = false;
        private boolean closed = false;
        private boolean backgroundPaused = false;
        private float speed = 1f;
        private int repeatMode = 0;
        private boolean shuffle = false;
        private long sleepEndAtMs = 0;
        private boolean sleepEndOfTrack = false;
        private int sleepChoice = 0;
        private final Map<Integer, Long> knownDurations =
            new HashMap<>();
        private boolean statusIsError = false;
        private String sleepChipShown = "";
        private final Map<Integer, String> displayTitles =
            new HashMap<>();
        private boolean queueOpen = false;
        private float volume = 1f;
        private boolean muted = false;
        private int generation = 0;

        private ImageView backdropView;
        private ImageView artView;
        private FrameLayout artTile;
        private TextView nameText;
        private TextView metaText;
        private TextView countText;
        private TextView statusText;
        private WaveformView waveform;
        private TextView sleepBtn;
        private TextView abBtn;
        private TextView posText;
        private TextView durText;
        private Ui.IconView playIcon;
        private TextView speedBtn;
        private FrameLayout shuffleBtn;
        private FrameLayout repeatBtn;
        private TextView repeatOneBadge;
        private FrameLayout favouriteBtn;
        private TextView queuePeekText;
        private LinearLayout queuePanel;
        private android.widget.ListView queueList;
        private QueueAdapter queueAdapter;
        private int dragPos = -1;
        private Ui.IconView volumeIcon;
        private SeekBar volumeBar;

        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (closed) return;
                paintProgress();
                main.postDelayed(this, 100);
            }
        };

        Player(MainActivity a, List<Track> tracks, int index,
               Host host, boolean abMode) {
            this.a = a;
            this.p = a.palette;
            this.tracks = tracks;
            this.index = index;
            this.host = host;
            this.abMode = abMode;
        }

        private Track current() { return tracks.get(index); }

        void open() {
            dialog = new Dialog(a,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            dialog.setCancelable(true);
            // Blurred cover backdrop (v1.14.36): palette
            // gradient at the very back, the cover colours
            // soft-blurred over it, then a palette scrim so
            // every label stays readable dark and light. The
            // player column sits on top, alpha always 1.
            FrameLayout root = new FrameLayout(a);
            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{p.bgTop, p.bgBottom});
            root.setBackground(bg);
            backdropView = new ImageView(a);
            backdropView.setScaleType(
                ImageView.ScaleType.CENTER_CROP);
            backdropView.setImageAlpha(
                Logic.audioBackdropAlpha(p.dark));
            backdropView.setVisibility(View.GONE);
            backdropView.setContentDescription(null);
            root.addView(backdropView,
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            View scrim = new View(a);
            int scrimAlpha = Logic.audioScrimAlpha(p.dark);
            scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                    (scrimAlpha << 24) | (p.bgTop & 0x00FFFFFF),
                    (Math.min(255, scrimAlpha + 40) << 24)
                        | (p.bgBottom & 0x00FFFFFF)}));
            root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout rootCol = Ui.column(a);
            rootCol.setPadding(Ui.dp(a, 20), Ui.dp(a, 14),
                Ui.dp(a, 20), Ui.dp(a, 18));
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                    rootCol.setPadding(Ui.dp(a, 20) + bars.left,
                        Ui.dp(a, 14) + bars.top,
                        Ui.dp(a, 20) + bars.right,
                        Ui.dp(a, 18) + bars.bottom);
                    if (queuePanel != null) {
                        queuePanel.setPadding(
                            Ui.dp(a, 20) + bars.left,
                            Ui.dp(a, 10) + bars.top,
                            Ui.dp(a, 20) + bars.right,
                            Ui.dp(a, 18) + bars.bottom);
                    }
                }
                return WindowInsets.CONSUMED;
            });
            root.addView(rootCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            rootCol.addView(buildTopBar());
            // v1.14.38 fit: middle (cover..speed row) scrolls
            // only on very short screens; queue + Share/Open
            // stay pinned fully above the gesture bar, never
            // cut off at the screen edge.
            android.widget.ScrollView middleScroll =
                new android.widget.ScrollView(a);
            middleScroll.setVerticalScrollBarEnabled(false);
            middleScroll.setFillViewport(true);
            LinearLayout middle = Ui.column(a);
            middleScroll.addView(middle);
            rootCol.addView(middleScroll,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            middle.addView(Ui.spacer(a, 18));
            middle.addView(buildArtwork());
            middle.addView(Ui.spacer(a, 22));
            nameText = Ui.text(a, "", 19, p.text, true);
            nameText.setGravity(Gravity.CENTER);
            nameText.setMinLines(2);
            nameText.setMaxLines(2);
            nameText.setEllipsize(TextUtils.TruncateAt.END);
            middle.addView(nameText);
            metaText = Ui.text(a, "", 13, p.muted, false);
            metaText.setGravity(Gravity.CENTER);
            metaText.setSingleLine(true);
            metaText.setEllipsize(TextUtils.TruncateAt.END);
            metaText.setPadding(0, Ui.dp(a, 5), 0, 0);
            middle.addView(metaText);
            countText = Ui.text(a, "", 12,
                Ui.SELECTION_BLUE, true);
            countText.setGravity(Gravity.CENTER);
            countText.setPadding(0, Ui.dp(a, 6), 0, 0);
            middle.addView(countText);
            statusText = Ui.text(a, "", 12.5f, p.muted, false);
            statusText.setGravity(Gravity.CENTER);
            statusText.setPadding(Ui.dp(a, 12), Ui.dp(a, 4),
                Ui.dp(a, 12), 0);
            statusText.setVisibility(View.GONE);
            statusText.setContentDescription("Player status");
            statusText.setOnClickListener(v -> retryCurrent());
            middle.addView(statusText);
            middle.addView(Ui.spacer(a, 20));
            middle.addView(buildSeek());
            middle.addView(Ui.spacer(a, 14));
            middle.addView(buildControls());
            middle.addView(Ui.spacer(a, 16));
            middle.addView(buildSecondRow());
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            middle.addView(spacer);
            rootCol.addView(Ui.spacer(a, 10));
            rootCol.addView(buildQueuePeek());
            rootCol.addView(Ui.spacer(a, 10));
            rootCol.addView(buildActionBar());
            root.addView(buildQueuePanel(),
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            dialog.setContentView(root);
            dialog.setOnKeyListener((d, keyCode, event) -> {
                if (keyCode == android.view.KeyEvent.KEYCODE_BACK
                        && event.getAction()
                            == android.view.KeyEvent.ACTION_UP
                        && queueOpen) {
                    setQueueOpen(false);
                    return true;
                }
                return false;
            });
            // v1.14.38: opaque, alpha-free, animation-free
            // from frame one (no viewer ghost/double text),
            // edge-to-edge so no black strip at the bottom;
            // insets padding keeps bars clear of the gesture
            // bar. Design itself is unchanged.
            Ui.fullScreenDialogWindow(dialog.getWindow(),
                p.bgBottom, p.dark);
            Ui.PlaybackGuard.register(this,
                this::pauseForBackground);
            dialog.setOnDismissListener(d -> cleanup());
            attached = this;
            dialog.show();
            // Re-assert after attach, OEM skins restore bars.
            root.post(() -> Ui.fullScreenDialogWindow(
                dialog.getWindow(), p.bgBottom, p.dark));
            startEngine();
            main.postDelayed(ticker, 300);
        }

        // -------------------------------------------------- chrome

        private FrameLayout circleBtn(String icon, String desc,
                                      int sizeDp, int iconDp,
                                      View.OnClickListener click) {
            FrameLayout btn = new FrameLayout(a);
            // v1.14.40: white card + real border in light
            // (was washed chip with no edge), card in dark.
            btn.setBackground(Ui.cardSurface(a, p, 999));
            btn.setContentDescription(desc);
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                click.onClick(v);
            });
            Ui.IconView iv = Ui.icon(a, icon, iconDp, p.text);
            btn.addView(iv, new FrameLayout.LayoutParams(
                Ui.dp(a, iconDp), Ui.dp(a, iconDp),
                Gravity.CENTER));
            btn.setTag(iv);
            btn.setLayoutParams(Ui.lp(Ui.dp(a, sizeDp),
                Ui.dp(a, sizeDp)));
            return btn;
        }

        /** Round toggle whose icon colour carries the state:
         *  Samsung blue when on, plain text colour when off.
         *  IconView colour is fixed, so the icon child is
         *  rebuilt on paint; the button itself never moves. */
        private FrameLayout toggleBtn(String icon, String desc,
                                      int sizeDp, int iconDp,
                                      View.OnClickListener click) {
            FrameLayout btn = circleBtn(icon, desc, sizeDp,
                iconDp, click);
            btn.setTag(new Object[]{icon, iconDp});
            return btn;
        }

        private void paintToggle(FrameLayout btn, boolean on,
                                 String icon) {
            if (btn == null) return;
            Object[] tag = (Object[]) btn.getTag();
            int iconDp = (Integer) tag[1];
            btn.removeAllViews();
            Ui.IconView iv = Ui.icon(a, icon, iconDp,
                on ? Ui.SELECTION_BLUE : p.text);
            btn.addView(iv, new FrameLayout.LayoutParams(
                Ui.dp(a, iconDp), Ui.dp(a, iconDp),
                Gravity.CENTER));
            btn.setBackground(on
                ? Ui.tintSurface(a, p, Ui.SELECTION_BLUE, 999)
                : Ui.cardSurface(a, p, 999));
        }

        private LinearLayout buildTopBar() {
            LinearLayout bar = Ui.row(a);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.addView(circleBtn("back", "Back", 48, 22,
                v -> dialog.dismiss()));
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            bar.addView(spacer);
            if (abMode) {
                abBtn = chipBtn(Logic.abLabel(true),
                    "Switch original and result",
                    this::toggleAB);
                abBtn.setPadding(Ui.dp(a, 10), 0,
                    Ui.dp(a, 10), 0);
                bar.addView(abBtn);
                bar.addView(Ui.hSpacer(a, 8));
            }
            sleepBtn = chipBtn("Sleep", "Sleep timer",
                () -> showSleepMenu());
            sleepBtn.setPadding(Ui.dp(a, 10), 0,
                Ui.dp(a, 10), 0);
            bar.addView(sleepBtn);
            bar.addView(Ui.hSpacer(a, 8));
            LinearLayout pill = Ui.row(a);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            // Same 48dp circle as back, no extra pill
            // padding making the menu side bigger/offset.
            pill.setBackground(Ui.cardSurface(a, p, 999));
            pill.setPadding(0, 0, 0, 0);
            pill.addView(pillBtn("more", "More actions",
                v -> showMoreMenu(v)));
            bar.addView(pill);
            return bar;
        }

        private FrameLayout pillBtn(String icon, String desc,
                                    View.OnClickListener click) {
            FrameLayout btn = new FrameLayout(a);
            btn.setLayoutParams(Ui.lp(Ui.dp(a, 48), Ui.dp(a, 48)));
            btn.setContentDescription(desc);
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                click.onClick(v);
            });
            if ("more".equals(icon)) {
                TextView dots = Ui.text(a, "\u22EE", 22,
                    p.text, true);
                dots.setGravity(Gravity.CENTER);
                btn.addView(dots, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            } else {
                Ui.IconView iv = Ui.icon(a, icon, 22, p.text);
                btn.addView(iv, new FrameLayout.LayoutParams(
                    Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
            }
            return btn;
        }

        private FrameLayout buildArtwork() {
            FrameLayout wrap = new FrameLayout(a);
            android.util.DisplayMetrics dm =
                a.getResources().getDisplayMetrics();
            int size = Ui.dp(a, Logic.playerArtworkDp(
                Math.round(dm.widthPixels / dm.density),
                Math.round(dm.heightPixels / dm.density),
                a.getResources().getConfiguration().fontScale));
            LinearLayout.LayoutParams wrapLp =
                new LinearLayout.LayoutParams(size, size);
            wrapLp.gravity = Gravity.CENTER_HORIZONTAL;
            wrap.setLayoutParams(wrapLp);
            artTile = Ui.iconTile2(a, p, "audio", 120);
            wrap.addView(artTile, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            artView = new ImageView(a);
            artView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            artView.setClipToOutline(true);
            artView.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 28));
                }
            });
            artView.setVisibility(View.GONE);
            artView.setContentDescription("Cover art");
            wrap.addView(artView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            return wrap;
        }

        /** Step 30: real waveform seek bar. Bars are the
         *  file's own decoded peaks; until they load (or if
         *  this phone cannot decode the file) a plain real
         *  progress line shows, never fake bars. Tap or
         *  drag to seek, times follow the finger. */
        private LinearLayout buildSeek() {
            LinearLayout col = Ui.column(a);
            waveform = new WaveformView(a, p);
            waveform.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 56)));
            waveform.setContentDescription("Seek waveform");
            waveform.onScrub = fraction -> {
                seeking = fraction >= 0f;
                if (fraction >= 0f && engine != null) {
                    long dur = Math.max(1,
                        engine.durationMs());
                    posText.setText(Logic.formatDuration(
                        (long) (fraction * dur)));
                }
            };
            waveform.onSeek = fraction -> {
                seeking = false;
                if (engine == null) return;
                long dur = engine.durationMs();
                if (dur > 0) {
                    engine.seekTo((long) (fraction * dur));
                }
                paintProgress();
            };
            col.addView(waveform);
            LinearLayout times = Ui.row(a);
            posText = Ui.text(a, "0:00", 12.5f, p.muted, true);
            times.addView(posText);
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            times.addView(spacer);
            durText = Ui.text(a, "0:00", 12.5f, p.muted, true);
            times.addView(durText);
            col.addView(times);
            return col;
        }

        /** Waveform bars + progress, drawn from real peaks. */
        private static final class WaveformView extends View {
            interface Scrub { void at(float fraction); }
            Scrub onScrub;
            Scrub onSeek;
            private final Ui.Palette p;
            private final Paint paint = new Paint(
                Paint.ANTI_ALIAS_FLAG);
            private float[] peaks;
            private float progress = 0f;
            private float scrub = -1f;

            WaveformView(android.content.Context context,
                         Ui.Palette palette) {
                super(context);
                this.p = palette;
                setFocusable(true);
            }

            void setPeaks(float[] value) {
                peaks = value;
                invalidate();
            }

            void setProgress(float value) {
                float v = Math.max(0f, Math.min(1f, value));
                if (Math.abs(v - progress) > 0.001f) {
                    progress = v;
                    invalidate();
                }
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth();
                float h = getHeight();
                if (w <= 0 || h <= 0) return;
                float shown = scrub >= 0f ? scrub : progress;
                float mid = h / 2f;
                if (peaks == null || peaks.length == 0) {
                    // Honest plain line until real peaks load.
                    paint.setColor(p.muted);
                    canvas.drawRoundRect(new RectF(0, mid - 2,
                        w, mid + 2), 2, 2, paint);
                    paint.setColor(Ui.SELECTION_BLUE);
                    canvas.drawRoundRect(new RectF(0, mid - 2,
                        w * shown, mid + 2), 2, 2, paint);
                    return;
                }
                float slot = w / peaks.length;
                float barW = Math.max(2f, slot * 0.55f);
                for (int i = 0; i < peaks.length; i++) {
                    float x = i * slot + (slot - barW) / 2f;
                    float barH = Math.max(4f,
                        peaks[i] * (h - 8f));
                    paint.setColor((i + 0.5f) / peaks.length
                            <= shown
                        ? Ui.SELECTION_BLUE : p.muted);
                    canvas.drawRoundRect(new RectF(x,
                        mid - barH / 2f, x + barW,
                        mid + barH / 2f),
                        barW / 2f, barW / 2f, paint);
                }
            }

            @Override public boolean onTouchEvent(
                    MotionEvent e) {
                float fraction = getWidth() <= 0 ? 0f
                    : Math.max(0f, Math.min(1f,
                        e.getX() / getWidth()));
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        getParent().requestDisallowInterceptTouchEvent(true);
                        scrub = fraction;
                        if (onScrub != null) onScrub.at(fraction);
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        scrub = fraction;
                        if (onScrub != null) onScrub.at(fraction);
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_UP:
                        scrub = -1f;
                        if (onSeek != null) onSeek.at(fraction);
                        performClick();
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        scrub = -1f;
                        if (onScrub != null) onScrub.at(-1f);
                        invalidate();
                        return true;
                    default:
                        return super.onTouchEvent(e);
                }
            }

            @Override public boolean performClick() {
                return super.performClick();
            }
        }

        private LinearLayout buildControls() {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER);
            shuffleBtn = toggleBtn("shuffle", "Shuffle", 48, 22,
                v -> {
                    shuffle = !shuffle;
                    if (engine != null) {
                        engine.setShuffle(shuffle);
                    }
                    paintToggle(shuffleBtn, shuffle, "shuffle");
                    paintQueuePeek();
                    a.toast(shuffle ? "Shuffle on"
                        : "Shuffle off");
                });
            row.addView(shuffleBtn);
            row.addView(Ui.hSpacer(a, 6));
            row.addView(circleBtn("rewind", "Previous", 52, 24,
                v -> previous()));
            row.addView(Ui.hSpacer(a, 10));
            FrameLayout play = new FrameLayout(a);
            play.setBackground(Ui.solid(a, Ui.SELECTION_BLUE,
                999));
            play.setContentDescription("Play or pause");
            play.setClickable(true);
            Ui.pressable(play);
            play.setLayoutParams(Ui.lp(Ui.dp(a, 72),
                Ui.dp(a, 72)));
            playIcon = Ui.icon(a, "pause", 36, Color.WHITE);
            play.addView(playIcon, new FrameLayout.LayoutParams(
                Ui.dp(a, 36), Ui.dp(a, 36), Gravity.CENTER));
            play.setOnClickListener(v -> {
                a.hapticTick(v);
                togglePlay();
            });
            row.addView(play);
            row.addView(Ui.hSpacer(a, 10));
            row.addView(circleBtn("forward", "Next", 52, 24,
                v -> next(true)));
            row.addView(Ui.hSpacer(a, 6));
            repeatBtn = toggleBtn("repeat", "Repeat", 48, 22,
                v -> {
                    repeatMode = Logic.nextRepeatMode(repeatMode);
                    if (engine != null) {
                        engine.setRepeatMode(repeatMode);
                    }
                    paintRepeat();
                    paintQueuePeek();
                    a.toast(Logic.repeatLabel(repeatMode));
                });
            repeatOneBadge = Ui.text(a, "1", 10,
                Ui.SELECTION_BLUE, true);
            repeatOneBadge.setGravity(Gravity.CENTER);
            repeatOneBadge.setVisibility(View.GONE);
            repeatBtn.addView(repeatOneBadge,
                new FrameLayout.LayoutParams(Ui.dp(a, 16),
                    Ui.dp(a, 16), Gravity.TOP | Gravity.RIGHT));
            row.addView(repeatBtn);
            return row;
        }

        private LinearLayout buildSecondRow() {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            speedBtn = chipBtn("1x", "Playback speed", () -> {
                speed = Logic.nextPlayerSpeed(speed);
                speedBtn.setText(Logic.playerSpeedLabel(speed));
                applySpeed();
            });
            row.addView(speedBtn);
            row.addView(Ui.hSpacer(a, 10));
            favouriteBtn = toggleBtn("heart", "Favourite",
                48, 21, v -> toggleFavourite());
            row.addView(favouriteBtn);
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            row.addView(spacer);
            FrameLayout volBtn = circleBtn("volume",
                "Mute or unmute", 48, 21, v -> {
                    muted = !muted;
                    applyVolume();
                    volumeIcon.setIconName(
                        muted ? "x" : "volume");
                });
            volumeIcon = (Ui.IconView) volBtn.getTag();
            row.addView(volBtn);
            volumeBar = new SeekBar(a);
            volumeBar.setMax(100);
            volumeBar.setProgress(100);
            volumeBar.setContentDescription("Volume");
            Ui.styleSeekBar(volumeBar, p);
            volumeBar.setLayoutParams(Ui.lp(Ui.dp(a, 96),
                Ui.dp(a, 48)));
            volumeBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar bar, int progress,
                            boolean fromUser) {
                        if (!fromUser) return;
                        volume = progress / 100f;
                        muted = volume <= 0f;
                        volumeIcon.setIconName(
                            muted ? "x" : "volume");
                        applyVolume();
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar bar) {}
                    @Override public void onStopTrackingTouch(
                            SeekBar bar) {}
                });
            row.addView(volumeBar);
            return row;
        }

        private TextView chipBtn(String label, String desc,
                                 Runnable action) {
            TextView btn = Ui.text(a, label, 13, p.text, true);
            btn.setGravity(Gravity.CENTER);
            btn.setBackground(Ui.cardSurface(a, p, 999));
            btn.setPadding(Ui.dp(a, 16), 0,
                Ui.dp(a, 16), 0);
            // Same 48dp height as heart/volume circles.
            btn.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(a, 48)));
            btn.setContentDescription(desc);
            btn.setClickable(true);
            Ui.pressable(btn);
            btn.setOnClickListener(v -> {
                a.hapticTick(v);
                action.run();
            });
            return btn;
        }

        private void paintRepeat() {
            paintToggle(repeatBtn, repeatMode != 0, "repeat");
            if (repeatOneBadge != null) {
                // paintToggle rebuilt the icon child; the badge
                // rides on top again for repeat-one.
                if (repeatOneBadge.getParent() != repeatBtn) {
                    repeatBtn.addView(repeatOneBadge,
                        new FrameLayout.LayoutParams(Ui.dp(a, 16),
                            Ui.dp(a, 16),
                            Gravity.TOP | Gravity.RIGHT));
                }
                repeatOneBadge.setVisibility(repeatMode == 2
                    ? View.VISIBLE : View.GONE);
            }
        }

        private boolean isFavourite() {
            try {
                return a.prefs.isFavourite(
                    current().uri.toString());
            } catch (Exception e) {
                return false;
            }
        }

        private void paintFavourite() {
            boolean fav = isFavourite();
            paintToggle(favouriteBtn, fav,
                fav ? "heartFill" : "heart");
        }

        /** Heart: real save into the same Favourites list
         *  Files uses (media URI keys), never a fake state. */
        private void toggleFavourite() {
            String key = current().uri.toString();
            java.util.List<String> keys =
                Logic.toggleFavouriteKey(
                    a.prefs.favouriteKeys(), key);
            a.prefs.favouriteKeys(keys);
            paintFavourite();
            a.toast(keys.contains(key)
                ? "Added to Favourites"
                : "Removed from Favourites");
        }

        // ------------------------------------------------ queue

        /** Queue peek bar above Share/Open: shows what plays
         *  next; tap or pull up opens the full queue list. */
        private LinearLayout buildQueuePeek() {
            LinearLayout bar = Ui.row(a);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackground(Ui.cardSurface(a, p, 999));
            bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 11),
                Ui.dp(a, 16), Ui.dp(a, 11));
            bar.setContentDescription("Open queue");
            bar.setClickable(true);
            Ui.pressable(bar);
            bar.addView(Ui.icon(a, "queue", 20,
                Ui.SELECTION_BLUE));
            bar.addView(Ui.hSpacer(a, 10));
            queuePeekText = Ui.text(a, "", 13, p.text, true);
            queuePeekText.setSingleLine(true);
            queuePeekText.setEllipsize(TextUtils.TruncateAt.END);
            queuePeekText.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bar.addView(queuePeekText);
            Ui.IconView up = Ui.icon(a, "chevron", 18, p.muted);
            up.setRotation(-90f);
            bar.addView(up);
            bar.setOnClickListener(v -> {
                a.hapticTick(v);
                setQueueOpen(true);
            });
            // Pull up on the peek bar opens the queue too.
            bar.setOnTouchListener(new View.OnTouchListener() {
                private float downY;
                @Override public boolean onTouch(View v,
                        MotionEvent e) {
                    if (e.getAction()
                            == MotionEvent.ACTION_DOWN) {
                        downY = e.getRawY();
                    } else if (e.getAction()
                            == MotionEvent.ACTION_MOVE
                            && downY - e.getRawY()
                                > Ui.dp(a, 28)) {
                        setQueueOpen(true);
                        return true;
                    }
                    return false;
                }
            });
            paintQueuePeek();
            return bar;
        }

        private String displayName(int i) {
            String t = displayTitles.get(i);
            return Logic.cleanDisplayText(
                t != null && !t.isEmpty()
                    ? t : tracks.get(i).name);
        }

        private void paintQueuePeek() {
            if (queuePeekText == null) return;
            String text;
            if (tracks.size() <= 1) {
                text = "Queue \u00B7 1 track";
            } else if (shuffle) {
                text = "Queue \u00B7 " + tracks.size()
                    + " tracks \u00B7 Shuffle on";
            } else if (repeatMode == 2) {
                text = "Up next: " + displayName(index);
            } else if (index + 1 < tracks.size()) {
                text = "Up next: " + displayName(index + 1);
            } else if (repeatMode == 1) {
                text = "Up next: " + displayName(0);
            } else {
                text = "Queue \u00B7 " + tracks.size()
                    + " tracks \u00B7 Last track";
            }
            queuePeekText.setText(text);
        }

        /** Full queue sheet over the player: handle, header,
         *  scrollable visible-audio list. Pull down on the
         *  header, tap close, or press back to return. */
        private LinearLayout buildQueuePanel() {
            queuePanel = Ui.column(a);
            queuePanel.setBackground(Ui.solid(a,
                p.dark ? 0xFF1D2240 : 0xFFFFFFFF, 0));
            queuePanel.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
                Ui.dp(a, 20), Ui.dp(a, 18));
            queuePanel.setVisibility(View.GONE);
            queuePanel.setClickable(true);
            View handle = new View(a);
            handle.setBackground(Ui.solid(a, p.muted, 999));
            LinearLayout.LayoutParams handleLp =
                Ui.lp(Ui.dp(a, 44), Ui.dp(a, 5));
            handleLp.gravity = Gravity.CENTER_HORIZONTAL;
            handle.setLayoutParams(handleLp);
            queuePanel.addView(handle);
            LinearLayout header = Ui.row(a);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 8));
            TextView title = Ui.text(a, "Queue", 19,
                p.text, true);
            header.addView(title);
            header.addView(Ui.hSpacer(a, 10));
            TextView count = Ui.text(a, tracks.size()
                + (tracks.size() == 1 ? " track" : " tracks"),
                13, p.muted, false);
            header.addView(count);
            View spacer = new View(a);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            header.addView(spacer);
            header.addView(circleBtn("x", "Close queue", 48, 18,
                v -> setQueueOpen(false)));
            queuePanel.addView(header);
            // Step 30: recycling list, so a 500-track queue
            // scrolls smooth and only visible rows decode
            // artwork. Drag the handle to reorder the live
            // playlist without interrupting playback.
            queueList = new android.widget.ListView(a);
            queueList.setVerticalScrollBarEnabled(false);
            queueList.setDivider(null);
            queueList.setDividerHeight(0);
            queueList.setSelector(new ColorDrawable(
                Color.TRANSPARENT));
            queueList.setCacheColorHint(Color.TRANSPARENT);
            queueAdapter = new QueueAdapter();
            queueList.setAdapter(queueAdapter);
            queuePanel.addView(queueList,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            // Pull down on the header/handle closes the queue;
            // the list itself keeps its own scroll.
            View.OnTouchListener pullDown =
                new View.OnTouchListener() {
                    private float downY;
                    @Override public boolean onTouch(View v,
                            MotionEvent e) {
                        if (e.getAction()
                                == MotionEvent.ACTION_DOWN) {
                            downY = e.getRawY();
                        } else if (e.getAction()
                                == MotionEvent.ACTION_MOVE) {
                            float dy = e.getRawY() - downY;
                            if (dy > 0) {
                                queuePanel.setTranslationY(dy);
                            }
                            return dy > Ui.dp(a, 6);
                        } else if (e.getAction()
                                == MotionEvent.ACTION_UP
                                || e.getAction()
                                    == MotionEvent.ACTION_CANCEL) {
                            if (e.getRawY() - downY
                                    > Ui.dp(a, 90)) {
                                setQueueOpen(false);
                            } else {
                                queuePanel.animate().cancel();
                                queuePanel.setTranslationY(0);
                            }
                        }
                        return false;
                    }
                };
            handle.setOnTouchListener(pullDown);
            header.setOnTouchListener(pullDown);
            return queuePanel;
        }

        private void setQueueOpen(boolean open) {
            if (queuePanel == null) return;
            queuePanel.animate().cancel();
            queueOpen = open;
            // v1.14.42: queue appears/disappears at rest.
            // Sliding it over the player painted queue and
            // player text together (owner video overlap).
            queuePanel.setAlpha(1f);
            queuePanel.setTranslationY(0);
            if (open) {
                paintQueueRows();
                queuePanel.setVisibility(View.VISIBLE);
                // Bring the playing track into view.
                queueList.post(() -> queueList.setSelection(
                    Math.max(0, index - 2)));
            } else {
                queuePanel.setVisibility(View.GONE);
                queuePanel.setTranslationY(0);
            }
        }

        private void paintQueueRows() {
            if (queueAdapter != null) {
                queueAdapter.notifyDataSetChanged();
            }
        }

        /** Recycling queue rows: only visible rows exist,
         *  artwork loads per bound row with a URI guard, and
         *  the drag handle reorders tracks + live playlist. */
        private final class QueueAdapter
                extends android.widget.BaseAdapter {
            @Override public int getCount() {
                return tracks.size();
            }
            @Override public Object getItem(int pos) {
                return tracks.get(pos);
            }
            @Override public long getItemId(int pos) {
                return pos;
            }
            @Override public View getView(int pos,
                    View convert, ViewGroup parent) {
                Track track = tracks.get(pos);
                boolean current = pos == index;
                LinearLayout row;
                ImageView qImg;
                TextView name;
                TextView meta;
                TextView dur;
                FrameLayout qArt;
                if (convert instanceof LinearLayout) {
                    row = (LinearLayout) convert;
                    Object[] tags = (Object[]) row.getTag();
                    qArt = (FrameLayout) tags[0];
                    qImg = (ImageView) tags[1];
                    name = (TextView) tags[2];
                    meta = (TextView) tags[3];
                    dur = (TextView) tags[4];
                } else {
                    row = Ui.row(a);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(a, 12), Ui.dp(a, 11),
                        Ui.dp(a, 12), Ui.dp(a, 11));
                    qArt = new FrameLayout(a);
                    qArt.setLayoutParams(Ui.lp(Ui.dp(a, 46),
                        Ui.dp(a, 46)));
                    qArt.setClipToOutline(true);
                    qArt.setOutlineProvider(
                        new ViewOutlineProvider() {
                            @Override public void getOutline(
                                    View view, Outline outline) {
                                outline.setRoundRect(0, 0,
                                    view.getWidth(),
                                    view.getHeight(),
                                    Ui.dp(a, 12));
                            }
                        });
                    qImg = new ImageView(a);
                    qImg.setScaleType(
                        ImageView.ScaleType.CENTER_CROP);
                    qArt.addView(qImg,
                        new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                    row.addView(qArt);
                    row.addView(Ui.hSpacer(a, 12));
                    LinearLayout texts = Ui.column(a);
                    texts.setLayoutParams(
                        new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f));
                    name = Ui.text(a, "", 14.5f, p.text, false);
                    name.setSingleLine(true);
                    name.setEllipsize(TextUtils.TruncateAt.END);
                    texts.addView(name);
                    meta = Ui.text(a, "", 12, p.muted, false);
                    meta.setSingleLine(true);
                    meta.setEllipsize(TextUtils.TruncateAt.END);
                    meta.setPadding(0, Ui.dp(a, 2), 0, 0);
                    texts.addView(meta);
                    row.addView(texts);
                    row.addView(Ui.hSpacer(a, 10));
                    dur = Ui.text(a, "", 12.5f, p.muted, false);
                    row.addView(dur);
                    if (!abMode) {
                        FrameLayout handle = new FrameLayout(a);
                        handle.setLayoutParams(Ui.lp(
                            Ui.dp(a, 48), Ui.dp(a, 48)));
                        handle.setContentDescription(
                            "Drag to reorder");
                        Ui.IconView grip = Ui.icon(a, "menu",
                            20, p.muted);
                        handle.addView(grip,
                            new FrameLayout.LayoutParams(
                                Ui.dp(a, 20), Ui.dp(a, 20),
                                Gravity.CENTER));
                        handle.setOnTouchListener(
                            (v, e) -> dragQueueRow(v, e));
                        row.addView(handle);
                    }
                    row.setTag(new Object[]{qArt, qImg, name,
                        meta, dur});
                }
                row.setBackground(current
                    ? Ui.tintSurface(a, p,
                        Ui.SELECTION_BLUE, 16)
                    : null);
                row.setContentDescription(displayName(pos));
                row.setClickable(true);
                Ui.pressable(row);
                final int at = pos;
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (at != index) {
                        backgroundPaused = false;
                        loadTrack(at, true);
                    }
                    paintQueueRows();
                });
                // v1.14.37: queue rows wear the same artwork
                // (real cover when the file has one). Only
                // bound (visible) rows ask for it now.
                qImg.setImageBitmap(Artwork.forFile(
                    track.name, "audio", Ui.dp(a, 92)));
                qImg.setTag(track.uri.toString());
                final ImageView imgRef = qImg;
                try {
                    a.thumbExecutor.execute(() -> {
                        android.graphics.Bitmap real =
                            Store.thumbnail(a, track.uri);
                        if (real == null) return;
                        main.post(() -> {
                            if (track.uri.toString().equals(
                                    imgRef.getTag())
                                    && imgRef
                                        .isAttachedToWindow()) {
                                imgRef.setImageBitmap(real);
                            }
                        });
                    });
                } catch (Exception ignored) {}
                // Playing badge rides the artwork.
                while (qArt.getChildCount() > 1) {
                    qArt.removeViewAt(1);
                }
                if (current) {
                    Ui.IconView qPlay = Ui.icon(a, "play", 18,
                        android.graphics.Color.WHITE);
                    qPlay.setBackground(Ui.solid(a,
                        0x66000000, 999));
                    qPlay.setPadding(Ui.dp(a, 5), Ui.dp(a, 5),
                        Ui.dp(a, 5), Ui.dp(a, 5));
                    qArt.addView(qPlay,
                        new FrameLayout.LayoutParams(
                            Ui.dp(a, 28), Ui.dp(a, 28),
                            android.view.Gravity.CENTER));
                }
                name.setText(displayName(pos));
                name.setTextColor(current
                    ? Ui.SELECTION_BLUE : p.text);
                String metaText = Logic.cleanTrackMeta(
                    track.meta);
                meta.setText(metaText);
                meta.setVisibility(metaText.isEmpty()
                    ? View.GONE : View.VISIBLE);
                dur.setText(track.durationMs > 0
                    ? Logic.formatDuration(track.durationMs)
                    : "");
                return row;
            }
        }

        /** Drag one queue row to a new place: tracks, the
         *  live playlist, current index and cached titles
         *  all move together; playback never interrupts. */
        private boolean dragQueueRow(View handle,
                                     MotionEvent e) {
            if (queueList == null) return false;
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN: {
                    View row = (View) handle.getParent();
                    dragPos = queueList.getPositionForView(row);
                    queueList.requestDisallowInterceptTouchEvent(
                        true);
                    return dragPos >= 0;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (dragPos < 0) return false;
                    int[] loc = new int[2];
                    queueList.getLocationOnScreen(loc);
                    int target = queueList.pointToPosition(
                        queueList.getWidth() / 2,
                        (int) e.getRawY() - loc[1]);
                    if (target < 0 || target == dragPos
                            || target >= tracks.size()) {
                        return true;
                    }
                    Track moved = tracks.remove(dragPos);
                    tracks.add(target, moved);
                    if (engine != null) {
                        engine.moveItem(dragPos, target);
                    }
                    index = Logic.reorderedIndex(index,
                        dragPos, target);
                    Map<Integer, String> titles =
                        new HashMap<>();
                    for (Map.Entry<Integer, String> en
                            : displayTitles.entrySet()) {
                        titles.put(Logic.reorderedIndex(
                            en.getKey(), dragPos, target),
                            en.getValue());
                    }
                    displayTitles.clear();
                    displayTitles.putAll(titles);
                    dragPos = target;
                    a.hapticTick(handle);
                    paintQueueRows();
                    paintQueuePeek();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragPos = -1;
                    return true;
                default:
                    return false;
            }
        }

        private LinearLayout buildActionBar() {
            LinearLayout bar = Ui.row(a);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackground(Ui.floatingBarSurface(a, p));
            bar.setPadding(Ui.dp(a, 10), Ui.dp(a, 6),
                Ui.dp(a, 10), Ui.dp(a, 6));
            bar.addView(actionItem("share", "Share",
                v -> host.share(current())));
            bar.addView(actionItem("open", "Open",
                v -> host.open(current())));
            return bar;
        }

        private LinearLayout actionItem(String icon,
                String label, View.OnClickListener click) {
            LinearLayout item = Ui.column(a);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            item.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
            item.setContentDescription(label);
            item.setClickable(true);
            Ui.pressable(item);
            item.setOnClickListener(v -> {
                a.hapticTick(v);
                click.onClick(v);
            });
            Ui.IconView iv = Ui.icon(a, icon, 23, p.text);
            LinearLayout.LayoutParams ivLp =
                Ui.lp(Ui.dp(a, 23), Ui.dp(a, 23));
            ivLp.gravity = Gravity.CENTER_HORIZONTAL;
            iv.setLayoutParams(ivLp);
            item.addView(iv);
            TextView text = Ui.text(a, label, 11.5f, p.text,
                false);
            text.setGravity(Gravity.CENTER);
            text.setPadding(0, Ui.dp(a, 3), 0, 0);
            item.addView(text);
            return item;
        }


        /** Top menu, same approved way as the video/image
         *  viewer: Details, Share, Open, then only audio tools
         *  with full names. Opens beside its button. */
        private void showMoreMenu(View anchor) {
            Track track = current();
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, p.card,
                Logic.MENU_RADIUS_DP));
            card.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP));
            card.addView(menuRow("info", "Audio info", p.text,
                () -> {
                    sheet.dismiss();
                    showDetails(track);
                }));
            card.addView(menuRow("share", "Share", p.text,
                () -> {
                    sheet.dismiss();
                    host.share(track);
                }));
            card.addView(menuRow("open", "Open", p.text,
                () -> {
                    sheet.dismiss();
                    host.open(track);
                }));
            // Step 30: position tools first, seeded with
            // the exact moment on screen, then every audio
            // tool from the one registry (host.tools).
            long atMs = engine == null ? 0
                : engine.positionMs();
            List<GalleryViewer.ToolItem> tools =
                new ArrayList<>();
            List<GalleryViewer.ToolItem> seeded =
                host.positionTools(track, atMs);
            if (seeded != null) tools.addAll(seeded);
            List<GalleryViewer.ToolItem> registry =
                host.tools(track);
            if (registry != null) tools.addAll(registry);
            if (!tools.isEmpty()) {
                for (GalleryViewer.ToolItem tool : tools) {
                    card.addView(menuRow(tool.icon, tool.label,
                        Ui.iconColorFor(tool.icon), () -> {
                            sheet.dismiss();
                            if (tool.action != null
                                    && tool.action
                                        .getAsBoolean()) {
                                dialog.dismiss();
                            }
                        }));
                }
            }
            android.widget.ScrollView menuScroll =
                new android.widget.ScrollView(a);
            menuScroll.setVerticalScrollBarEnabled(false);
            menuScroll.addView(card);
            sheet.setContentView(menuScroll);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int screenW = a.getResources()
                    .getDisplayMetrics().widthPixels;
                int screenH = a.getResources()
                    .getDisplayMetrics().heightPixels;
                java.util.List<String> menuLabels =
                    new java.util.ArrayList<>();
                menuLabels.add("Audio info");
                menuLabels.add("Share");
                menuLabels.add("Open");
                if (tools != null) {
                    for (GalleryViewer.ToolItem tool : tools) {
                        menuLabels.add(tool.label);
                    }
                }
                int widthPx = Ui.menuWidthPx(a,
                    menuLabels.toArray(new String[0]),
                    true, false);
                card.measure(
                    View.MeasureSpec.makeMeasureSpec(widthPx,
                        View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,
                        View.MeasureSpec.UNSPECIFIED));
                int[] loc = new int[2];
                if (anchor != null) {
                    anchor.getLocationOnScreen(loc);
                }
                int menuH = Math.min(
                    card.getMeasuredHeight(),
                    Ui.menuMaxHeightPx(a));
                int[] place = Logic.menuPlacement(loc[0],
                    loc[1],
                    anchor == null ? 0 : anchor.getWidth(),
                    anchor == null ? 0 : anchor.getHeight(),
                    widthPx, menuH,
                    screenW, screenH, Ui.dp(a, 12),
                    Ui.dp(a, 6), true);
                window.setLayout(widthPx, menuH);
                window.setGravity(Gravity.TOP | Gravity.LEFT);
                WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.x = place[0];
                attrs.y = place[1];
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        private LinearLayout menuRow(String icon, String label,
                int iconColor, Runnable action) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 10), 0,
                Ui.dp(a, 10), 0);
            row.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, Logic.MENU_ROW_DP)));
            row.setContentDescription(label);
            row.setClickable(true);
            Ui.pressable(row);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                action.run();
            });
            row.addView(Ui.icon(a, icon,
                Logic.MENU_ICON_DP, iconColor));
            row.addView(Ui.hSpacer(a, 14));
            TextView text = Ui.text(a, label,
                Logic.MENU_TEXT_SP, p.text, false);
            text.setSingleLine(true);
            row.addView(text);
            return row;
        }

        private void showDetails(Track track) {
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, p.card, 22));
            card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
                Ui.dp(a, 20), Ui.dp(a, 18));
            TextView title = Ui.text(a, "Audio info", 17,
                p.text, true);
            card.addView(title);
            TextView name = Ui.text(a,
                Logic.cleanDisplayText(track.name), 14,
                p.text, false);
            name.setPadding(0, Ui.dp(a, 12), 0, 0);
            card.addView(name);
            String meta = Logic.cleanTrackMeta(track.meta);
            if (track.durationMs > 0) {
                meta = meta.isEmpty()
                    ? Logic.formatDuration(track.durationMs)
                    : meta + " \u00B7 "
                        + Logic.formatDuration(
                            track.durationMs);
            }
            if (!meta.isEmpty()) {
                TextView metaText = Ui.text(a, meta, 13,
                    p.muted, false);
                metaText.setPadding(0, Ui.dp(a, 6), 0, 0);
                card.addView(metaText);
            }
            // Step 30: real codec, bitrate, sample rate,
            // channels and size, probed from the file.
            // Unknown stays "Unknown", never invented.
            TextView infoText = Ui.text(a, "Reading file...",
                13, p.muted, false);
            infoText.setPadding(0, Ui.dp(a, 10), 0, 0);
            card.addView(infoText);
            final Track infoTrack = track;
            a.thumbExecutor.execute(() -> {
                AudioPlayerEngine.Info info =
                    AudioPlayerEngine.probeInfo(a,
                        infoTrack.uri, 0);
                StringBuilder sb = new StringBuilder();
                sb.append("Codec: ").append(info.codec
                    .isEmpty() ? "Unknown" : info.codec);
                String br = Logic.bitrateLabel(info.bitrate);
                sb.append("\nBitrate: ").append(br.isEmpty()
                    ? "Unknown" : br);
                String sr = Logic.sampleRateLabel(
                    info.sampleRate);
                sb.append("\nSample rate: ").append(sr
                    .isEmpty() ? "Unknown" : sr);
                String ch = Logic.channelsLabel(info.channels);
                sb.append("\nChannels: ").append(ch.isEmpty()
                    ? "Unknown" : ch);
                sb.append("\nSize: ").append(info.sizeBytes > 0
                    ? Logic.formatBytes(info.sizeBytes)
                    : "Unknown");
                long dur = info.durationMs > 0
                    ? info.durationMs : infoTrack.durationMs;
                if (dur > 0) {
                    sb.append("\nDuration: ").append(
                        Logic.formatDuration(dur));
                }
                String text = sb.toString();
                main.post(() -> {
                    if (!closed) infoText.setText(text);
                });
            });
            TextView close = chipBtn("Close", "Close",
                () -> sheet.dismiss());
            LinearLayout.LayoutParams closeLp = Ui.matchWrap();
            closeLp.setMargins(0, Ui.dp(a, 16), 0, 0);
            close.setLayoutParams(closeLp);
            card.addView(close);
            sheet.setContentView(card);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int screenW = a.getResources()
                    .getDisplayMetrics().widthPixels;
                window.setLayout(Math.min(
                    screenW - Ui.dp(a, 48), Ui.dp(a, 340)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        // -------------------------------------------------- play

        /** Step 30: one engine, whole queue as a gapless
         *  playlist. Opening a track is explicit user
         *  intent, so it plays; background, call and
         *  unplug pause through PlaybackGuard and never
         *  resume by themselves. */
        private void startEngine() {
            engine = new AudioPlayerEngine(a);
            engine.setListener(new AudioPlayerEngine.Listener() {
                @Override public void onBuffering(
                        boolean buffering) {
                    if (closed) return;
                    ready = !buffering;
                    if (buffering && engine.playWhenReady()) {
                        showStatus("Buffering...", false);
                    } else if (!buffering && !statusIsError) {
                        showStatus("", false);
                    }
                    paintProgress();
                }
                @Override public void onPlayingChanged(
                        boolean playing) {
                    if (closed) return;
                    if (playing) {
                        Ui.PlaybackGuard.claim(
                            AudioPlayer.Player.this);
                    }
                    paintProgress();
                }
                @Override public void onTrackChanged(
                        int newIndex, boolean auto) {
                    if (closed) return;
                    boolean changed = newIndex != index;
                    index = Math.max(0, Math.min(newIndex,
                        tracks.size() - 1));
                    if (changed) paintTrack();
                    if (auto && sleepEndOfTrack) {
                        sleepChoice = 0;
                        // Sleep at end of track: the playlist
                        // already moved gaplessly; pause at
                        // the new track's start and say so.
                        sleepEndOfTrack = false;
                        engine.pause();
                        engine.seekTo(0);
                        paintSleepChip();
                        a.toast("Sleep timer: playback "
                            + "paused.");
                    }
                    paintProgress();
                }
                @Override public void onEnded() {
                    if (closed) return;
                    sleepEndOfTrack = false;
                    sleepChoice = 0;
                    paintSleepChip();
                    playIcon.setIconName("play");
                    paintProgress();
                }
                @Override public void onError(
                        String plainText) {
                    if (closed) return;
                    playIcon.setIconName("play");
                    showStatus(plainText + " Tap to try again.",
                        true);
                    a.toast(plainText);
                }
            });
            List<Uri> uris = new ArrayList<>(tracks.size());
            for (Track t : tracks) uris.add(t.uri);
            engine.setRepeatMode(repeatMode);
            engine.setShuffle(shuffle);
            engine.setSpeed(speed);
            applyVolume();
            paintTrack();
            Ui.PlaybackGuard.claim(this);
            engine.setQueue(uris, index, true);
            playIcon.setIconName("pause");
        }

        private void showStatus(String text, boolean error) {
            statusIsError = error && text != null
                && !text.isEmpty();
            if (statusText == null) return;
            if (text == null || text.isEmpty()) {
                statusText.setVisibility(View.GONE);
                return;
            }
            statusText.setText(text);
            statusText.setTextColor(error
                ? 0xFFD92D20 : p.muted);
            statusText.setVisibility(View.VISIBLE);
        }

        /** Error retry: reload the playlist at this track. */
        private void retryCurrent() {
            if (engine == null || closed) return;
            if (!statusIsError) return;
            showStatus("", false);
            backgroundPaused = false;
            Ui.PlaybackGuard.claim(this);
            List<Uri> uris = new ArrayList<>(tracks.size());
            for (Track t : tracks) uris.add(t.uri);
            engine.setQueue(uris, index, true);
            playIcon.setIconName("pause");
        }

        /** Queue tap / next / previous jump inside the live
         *  playlist; the gapless next stays prepared. */
        private void loadTrack(int pos, boolean autoplay) {
            int target = Math.max(0,
                Math.min(pos, tracks.size() - 1));
            index = target;
            paintTrack();
            if (engine != null) {
                if (autoplay && !backgroundPaused) {
                    Ui.PlaybackGuard.claim(this);
                }
                engine.seekToItem(target, 0,
                    autoplay && !backgroundPaused);
            }
            playIcon.setIconName(autoplay ? "pause" : "play");
        }

        /** Paint one track: name, meta, cover, waveform,
         *  favourite, queue peek. Playback state is the
         *  engine's; this only follows it. */
        private void paintTrack() {
            generation++;
            int gen = generation;
            Track track = current();
            nameText.setText(displayName(index));
            metaText.setText(Logic.cleanTrackMeta(track.meta));
            paintFavourite();
            paintQueuePeek();
            if (queueOpen) paintQueueRows();
            countText.setText(abMode
                ? Logic.abLabel(index == 0)
                : tracks.size() > 1
                    ? (index + 1) + " of " + tracks.size()
                    : "");
            if (abBtn != null) {
                abBtn.setText(Logic.abLabel(index == 0));
            }
            posText.setText("0:00");
            durText.setText(Logic.formatDuration(
                track.durationMs));
            if (waveform != null) {
                waveform.setProgress(0f);
                waveform.setPeaks(WaveformExtractor.cached(
                    track.uri,
                    WaveformExtractor.DEFAULT_BUCKETS));
                loadWaveform(track, gen);
            }
            showStatus("", false);
            // v1.14.37: own premium artwork at once, real
            // embedded cover replaces it when the file has one.
            artView.setImageBitmap(Artwork.forFile(
                track.name, "audio", Ui.dp(a, 320)));
            artView.setVisibility(View.VISIBLE);
            artTile.setVisibility(View.GONE);
            backdropView.setImageBitmap(Artwork.forFile(
                track.name, "audio", Ui.dp(a, 320)));
            backdropView.setVisibility(View.VISIBLE);
            loadArtwork(track, gen);
        }

        /** Real waveform, decoded off-thread and cached.
         *  No peaks (undecodable here) keeps the plain
         *  progress line; fake bars are never drawn. */
        private void loadWaveform(Track track, int gen) {
            if (WaveformExtractor.cached(track.uri,
                    WaveformExtractor.DEFAULT_BUCKETS)
                    != null) {
                return;
            }
            try {
                a.scanExecutor.execute(() -> {
                    float[] peaks = WaveformExtractor.extract(
                        a, track.uri,
                        WaveformExtractor.DEFAULT_BUCKETS,
                        () -> closed || gen != generation);
                    if (peaks.length == 0) return;
                    main.post(() -> {
                        if (closed || gen != generation
                                || waveform == null) {
                            return;
                        }
                        waveform.setPeaks(peaks);
                    });
                });
            } catch (Exception ignored) {}
        }

        /** Cover art, blurred backdrop colours and the real
         *  embedded title/artist, all read off the UI thread
         *  from the file itself. No art/title in the file
         *  means the clean tile and honest file name stay. */
        private void loadArtwork(Track track, int gen) {
            final int pos = index;
            try {
                a.thumbExecutor.execute(() -> {
                    Bitmap bmp = null;
                    Bitmap blurred = null;
                    String title = null;
                    String artist = null;
                    MediaMetadataRetriever r =
                        new MediaMetadataRetriever();
                    try {
                        r.setDataSource(a, track.uri);
                        title = r.extractMetadata(
                            MediaMetadataRetriever
                                .METADATA_KEY_TITLE);
                        artist = r.extractMetadata(
                            MediaMetadataRetriever
                                .METADATA_KEY_ARTIST);
                        byte[] art = r.getEmbeddedPicture();
                        if (art != null && art.length > 0) {
                            android.graphics.BitmapFactory.Options bo =
                                new android.graphics.BitmapFactory.Options();
                            bo.inJustDecodeBounds = true;
                            android.graphics.BitmapFactory
                                .decodeByteArray(art, 0, art.length, bo);
                            int sample = 1;
                            while (Math.max(bo.outWidth, bo.outHeight)
                                    / (sample * 2) >= 1024) sample *= 2;
                            bo.inJustDecodeBounds = false;
                            bo.inSampleSize = sample;
                            bmp = android.graphics.BitmapFactory
                                .decodeByteArray(art, 0, art.length, bo);
                        }
                    } catch (Exception ignored) {
                    } finally {
                        try { r.release(); }
                        catch (Exception ignored) {}
                    }
                    if (bmp == null) {
                        bmp = Artwork.forFile(track.name,
                            "audio", Ui.dp(a, 320));
                    }
                    if (bmp != null) {
                        try {
                            int longest = Logic.blurSampleSize(
                                bmp.getWidth(), bmp.getHeight());
                            float scale = (float) longest
                                / Math.max(bmp.getWidth(),
                                    bmp.getHeight());
                            blurred = Bitmap.createScaledBitmap(
                                bmp,
                                Math.max(1, Math.round(
                                    bmp.getWidth() * scale)),
                                Math.max(1, Math.round(
                                    bmp.getHeight() * scale)),
                                true);
                        } catch (Exception ignored) {}
                    }
                    Bitmap shown = bmp;
                    Bitmap backdrop = blurred;
                    String shownTitle = Logic.trackDisplayTitle(
                        title, track.name);
                    String shownMeta = Logic.trackDisplayMeta(
                        artist, track.meta);
                    main.post(() -> {
                        if (closed || gen != generation) return;
                        displayTitles.put(pos, shownTitle);
                        nameText.setText(shownTitle);
                        metaText.setText(shownMeta);
                        paintQueuePeek();
                        if (queueOpen) paintQueueRows();
                        if (shown != null) {
                            artView.setImageBitmap(shown);
                            artView.setVisibility(View.VISIBLE);
                            artTile.setVisibility(View.GONE);
                        }
                        if (backdrop != null) {
                            backdropView.setImageBitmap(backdrop);
                            backdropView.setVisibility(
                                View.VISIBLE);
                        }
                    });
                });
            } catch (Exception ignored) {}
        }

        private void togglePlay() {
            if (engine == null) return;
            if (statusIsError) {
                retryCurrent();
                return;
            }
            if (engine.isPlaying()
                    || (engine.isBuffering()
                        && engine.playWhenReady())) {
                engine.pause();
                playIcon.setIconName("play");
            } else {
                backgroundPaused = false;
                Ui.PlaybackGuard.claim(this);
                engine.play();
                playIcon.setIconName("pause");
            }
            paintProgress();
        }

        /** A/B: switch side at the same position and play
         *  state, so the same moment can be compared. */
        private void toggleAB() {
            if (!abMode || engine == null
                    || tracks.size() < 2) {
                return;
            }
            long pos = Logic.abClampPositionMs(
                engine.positionMs(),
                knownDurations.containsKey(index == 0 ? 1 : 0)
                    ? knownDurations.get(index == 0 ? 1 : 0)
                    : tracks.get(index == 0 ? 1 : 0)
                        .durationMs);
            boolean wasPlaying = engine.playWhenReady()
                && !backgroundPaused;
            int other = index == 0 ? 1 : 0;
            index = other;
            paintTrack();
            if (wasPlaying) Ui.PlaybackGuard.claim(this);
            engine.seekToItem(other, pos, wasPlaying);
            playIcon.setIconName(wasPlaying
                ? "pause" : "play");
            a.toast(Logic.abLabel(other == 0));
        }

        // ------------------------------------------------ sleep

        private void showSleepMenu() {
            Dialog sheet = new Dialog(a);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.solid(a, p.card,
                Logic.MENU_RADIUS_DP));
            card.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP));
            card.addView(Ui.text(a, "Sleep timer", 15,
                p.text, true));
            for (int minutes : Logic.SLEEP_MINUTES) {
                boolean selected = minutes == sleepChoice;
                TextView row = Ui.text(a,
                    Logic.sleepLabel(minutes), 14.5f,
                    selected ? Ui.SELECTION_BLUE : p.text,
                    selected);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(a, 12), 0,
                    Ui.dp(a, 12), 0);
                row.setLayoutParams(Ui.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 48)));
                row.setContentDescription("Sleep "
                    + Logic.sleepLabel(minutes));
                row.setClickable(true);
                Ui.pressable(row);
                final int choice = minutes;
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    sheet.dismiss();
                    setSleep(choice);
                });
                card.addView(row);
            }
            sheet.setContentView(card);
            Window window = sheet.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int screenW = a.getResources()
                    .getDisplayMetrics().widthPixels;
                window.setLayout(Math.min(
                    screenW - Ui.dp(a, 48), Ui.dp(a, 320)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            sheet.show();
            Ui.fadeThroughIn(card, a.motionEnabled());
        }

        private void setSleep(int minutes) {
            sleepChoice = minutes;
            if (minutes < 0) {
                sleepEndOfTrack = true;
                sleepEndAtMs = 0;
                a.toast("Sleep timer: end of track.");
            } else if (minutes == 0) {
                sleepEndOfTrack = false;
                sleepEndAtMs = 0;
                a.toast("Sleep timer off.");
            } else {
                sleepEndOfTrack = false;
                sleepEndAtMs = System.currentTimeMillis()
                    + minutes * 60_000L;
                a.toast("Sleep timer: " + minutes
                    + " minutes.");
            }
            paintSleepChip();
        }

        private void paintSleepChip() {
            if (sleepBtn == null) return;
            long remaining = sleepEndAtMs > 0
                ? sleepEndAtMs - System.currentTimeMillis()
                : 0;
            String label = Logic.sleepChipLabel(remaining,
                sleepEndOfTrack);
            if (!label.equals(sleepChipShown)) {
                sleepChipShown = label;
                sleepBtn.setText(label);
            }
        }

        private void previous() {
            long pos = engine == null ? 0
                : engine.positionMs();
            if (Logic.restartOnPrevious(pos)
                    || engine == null
                    || !engine.hasPrevious()) {
                if (engine != null) {
                    engine.seekTo(0);
                    paintProgress();
                }
                return;
            }
            backgroundPaused = false;
            Ui.PlaybackGuard.claim(this);
            engine.previous();
        }

        private void next(boolean manual) {
            if (engine == null) return;
            backgroundPaused = false;
            Ui.PlaybackGuard.claim(this);
            if (!engine.next()) {
                a.toast("Last track.");
            }
        }

        private void applySpeed() {
            if (engine != null) engine.setSpeed(speed);
        }

        private void applyVolume() {
            if (engine != null) {
                engine.setVolume(muted ? 0f : volume);
            }
        }

        private void paintProgress() {
            if (closed || engine == null) return;
            // Sleep timer expiry pauses and stays paused.
            if (sleepEndAtMs > 0
                    && System.currentTimeMillis()
                        >= sleepEndAtMs) {
                sleepEndAtMs = 0;
                sleepChoice = 0;
                engine.pause();
                playIcon.setIconName("play");
                a.toast("Sleep timer: playback paused.");
            }
            paintSleepChip();
            long dur = engine.durationMs();
            long pos = engine.positionMs();
            if (!seeking) {
                if (waveform != null) {
                    waveform.setProgress(dur > 0
                        ? pos / (float) dur : 0f);
                }
                posText.setText(Logic.formatDuration(pos));
            }
            if (dur > 0) {
                durText.setText(Logic.formatDuration(dur));
                knownDurations.put(index, dur);
            }
            playIcon.setIconName(engine.isPlaying()
                    || (engine.isBuffering()
                        && engine.playWhenReady())
                ? "pause" : "play");
        }

        /** Background: pause and stay paused on return. */
        private void pauseForBackground() {
            backgroundPaused = true;
            if (engine != null) engine.pause();
            if (playIcon != null) playIcon.setIconName("play");
        }

        private void cleanup() {
            if (closed) return;
            closed = true;
            if (attached == this) attached = null;
            generation++;
            Ui.PlaybackGuard.unregister(this);
            main.removeCallbacks(ticker);
            if (engine != null) {
                engine.release();
                engine = null;
            }
        }
    }
}
