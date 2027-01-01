package com.zyro.compress;

import android.graphics.Color;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * Step 23 GIF screen: trim filmstrip with draggable
 * handles, live animated preview with the same timing,
 * colours, loop, speed and caption as the saved file,
 * Small / Balanced / Sharp presets over the preserved
 * fps / width / colours controls, dithering choice,
 * target size exact-gated by GifEngine, and a sticky
 * Create bar with the blocked reason visible. Same file
 * reopened keeps range, settings and scroll; a player
 * seed starts the range at that moment. One name: GIF.
 */
final class GifScreen {
    private GifScreen() {}

    static final class State {
        String uri = "";
        float startSec;
        float endSec = 5f;
        int fps = 12;
        int width = 480;
        int colors = 256;
        int ditherMode = Logic.GIF_DITHER_SMOOTH;
        int targetMb;
        int loop;
        int speedTenths = 10;
        String caption = "";
        String previewPath;
        String previewKey = "";
        boolean previewRunning;
        int previewGeneration;
        int scrollY;
    }

    private static State retained;

    static void show(MainActivity a, Store.VideoInfo info,
            long seedMs) {
        State state;
        String uri = info.uri == null ? ""
            : info.uri.toString();
        if (retained != null && uri.equals(retained.uri)) {
            state = retained;
        } else {
            state = new State();
            state.uri = uri;
            state.endSec = Math.min(5f, Math.max(0.5f,
                info.durationMs / 1000f));
            retained = state;
            PresetsScreen.applyDefault(a, "gif",
                preset -> applyPreset(a, state, preset));
        }
        if (seedMs > 0 && info.durationMs > 0) {
            float seedSec = Math.min(
                Math.max(0f, seedMs / 1000f),
                Math.max(0f, info.durationMs / 1000f - 0.5f));
            state.startSec = seedSec;
            state.endSec = Math.min(info.durationMs / 1000f,
                seedSec + 5f);
            if (state.endSec - state.startSec < 0.5f) {
                state.startSec = Math.max(0f,
                    state.endSec - 0.5f);
            }
            state.previewPath = null;
        }
        build(a, info, state);
    }

    private static void rebuild(MainActivity a,
            Store.VideoInfo info, State state) {
        a.markRefresh();
        build(a, info, state);
    }

    private static GifEngine.Request request(
            Store.VideoInfo info, State state, File output) {
        return new GifEngine.Request(info,
            Math.round(state.startSec * 1000),
            Math.round(state.endSec * 1000),
            state.fps, state.width, state.colors,
            state.ditherMode, state.targetMb * 1_000_000L,
            state.loop, state.speedTenths, state.caption,
            output);
    }

    private static String settingsKey(State state) {
        return state.startSec + "|" + state.endSec + "|"
            + state.fps + "|" + state.width + "|"
            + state.colors + "|" + state.ditherMode + "|"
            + state.targetMb + "|" + state.loop + "|"
            + state.speedTenths + "|" + state.caption;
    }

    private static void changed(MainActivity a,
            Store.VideoInfo info, State state) {
        state.previewPath = null;
        state.previewGeneration++;
        rebuild(a, info, state);
    }

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("fps", String.valueOf(state.fps));
        v.put("width", String.valueOf(state.width));
        v.put("colors", String.valueOf(state.colors));
        v.put("ditherMode", String.valueOf(state.ditherMode));
        v.put("targetMb", String.valueOf(state.targetMb));
        v.put("loop", String.valueOf(state.loop));
        v.put("speedTenths", String.valueOf(state.speedTenths));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.fps = p.getInt("fps", state.fps);
        state.width = p.getInt("width", state.width);
        state.colors = p.getInt("colors", state.colors);
        state.ditherMode = p.getInt("ditherMode", state.ditherMode);
        state.targetMb = p.getInt("targetMb", state.targetMb);
        state.loop = p.getInt("loop", state.loop);
        state.speedTenths = p.getInt("speedTenths", state.speedTenths);
        state.previewKey = "";
    }


    private static void build(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("GIF", () -> a.goBack()));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "gif",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, info, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        col.addView(sourceCard(a, info));
        col.addView(Ui.spacer(a, 14));
        col.addView(sectionLabel(a, "Trim"));
        col.addView(trimCard(a, info, state));
        col.addView(Ui.spacer(a, 14));
        col.addView(sectionLabel(a, "Preview"));
        col.addView(previewCard(a, info, state));
        col.addView(Ui.spacer(a, 14));
        col.addView(sectionLabel(a, "Quality"));
        col.addView(presetCards(a, info, state));
        col.addView(Ui.spacer(a, 10));
        col.addView(controlsCard(a, info, state));
        col.addView(Ui.spacer(a, 14));
        col.addView(sectionLabel(a, "Caption (optional)"));
        col.addView(captionCard(a, info, state));
        col.addView(Ui.spacer(a, 14));
        col.addView(planCard(a, info, state));
        if (a.jobRunning || a.jobError != null) {
            col.addView(Ui.spacer(a, 12));
            col.addView(Screens.jobStrip(a,
                () -> rebuild(a, info, state)));
        }
        col.addView(Ui.spacer(a, 16));

        page.addView(scroll);
        page.addView(bottomBar(a, info, state));
        a.enterSubScreen("GIF",
            () -> rebuild(a, info, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    private static TextView sectionLabel(MainActivity a,
            String text) {
        TextView label = Ui.text(a, text, 14.5f,
            a.palette.text, true);
        label.setPadding(0, 0, 0, Ui.dp(a, 8));
        return label;
    }

    private static View sourceCard(MainActivity a,
            Store.VideoInfo info) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout row = Ui.row(a);
        row.addView(a.thumbView(info.uri, 84, 52));
        row.addView(Ui.hSpacer(a, 12));
        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 14,
            a.palette.text, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        texts.addView(Ui.text(a,
            Logic.formatDuration(info.durationMs) + " · "
                + Logic.formatBytes(info.sizeBytes)
                + (info.width > 0
                    ? " · " + info.width + "x" + info.height
                    : ""),
            12, a.palette.muted, false));
        row.addView(texts);
        card.addView(row);
        return card;
    }

    private static View trimCard(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        TextView label = Ui.text(a, trimLabel(state), 13,
            a.palette.text, true);
        card.addView(label);
        card.addView(Ui.spacer(a, 10));
        card.addView(filmstrip(a, info, state, label));
        card.addView(Ui.spacer(a, 8));
        LinearLayout durRow = Ui.row(a);
        for (int d : new int[]{3, 5, 10}) {
            durRow.addView(Ui.chip(a, a.palette, d + "s",
                Math.abs((state.endSec - state.startSec) - d)
                    < 0.05f,
                v -> {
                    float dur = info.durationMs / 1000f;
                    state.endSec = Logic.snapGifTimeSec(
                        state.startSec + d, dur);
                    if (state.endSec - state.startSec < d
                            && state.endSec >= dur) {
                        state.startSec = Logic.snapGifTimeSec(
                            state.endSec - d, dur);
                    }
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, durRow));
        card.addView(Ui.spacer(a, 4));
        float durSec = Math.max(1f, info.durationMs / 1000f);
        card.addView(Ui.sectionLabel(a, a.palette, "Start"));
        card.addView(Screens.slider(a, state.startSec,
            Math.max(1f, durSec - 0.5f), Ui.ACCENT,
            value -> {
                state.startSec = Logic.snapGifTimeSec(
                    Math.min(value, state.endSec - 0.5f),
                    durSec);
                changed(a, info, state);
            },
            value -> label.setText("Start "
                + Logic.formatDuration(
                    Math.round(value * 1000))
                + " · End " + Logic.formatDuration(
                    Math.round(state.endSec * 1000)))));
        card.addView(Ui.sectionLabel(a, a.palette, "End"));
        card.addView(Screens.slider(a, state.endSec, durSec,
            Ui.ACCENT,
            value -> {
                state.endSec = Logic.snapGifTimeSec(
                    Math.max(value, state.startSec + 0.5f),
                    durSec);
                changed(a, info, state);
            },
            value -> label.setText("Start "
                + Logic.formatDuration(
                    Math.round(state.startSec * 1000))
                + " · End " + Logic.formatDuration(
                    Math.round(value * 1000)))));
        card.addView(Ui.text(a,
            "Drag the handles on the filmstrip, or use the "
                + "sliders. Up to "
                + (Logic.GIF_MAX_RANGE_MS / 1000)
                + " seconds and " + Logic.GIF_MAX_FRAMES
                + " frames in one GIF.",
            12, a.palette.muted, false));
        return card;
    }

    private static String trimLabel(State state) {
        long startMs = Math.round(state.startSec * 1000);
        long endMs = Math.round(state.endSec * 1000);
        return "Start " + Logic.formatDuration(startMs)
            + " · End " + Logic.formatDuration(endMs)
            + " · Clip " + Logic.formatDuration(endMs - startMs);
    }

    /** Real frames across the whole video with draggable
     *  handles (Step 06 overlay, whole-video window). */
    private static View filmstrip(MainActivity a,
            Store.VideoInfo info, State state,
            TextView label) {
        FrameLayout wrap = new FrameLayout(a);
        LinearLayout strip = Ui.row(a);
        strip.setBackground(Ui.glass(a, a.palette, 16));
        strip.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
            Ui.dp(a, 6), Ui.dp(a, 6));
        int frames = 8;
        long[] frameTimes = Logic.filmstripFrameTimes(
            0, Math.max(1, info.durationMs), frames);
        for (int i = 0; i < frames; i++) {
            final long atMs = frameTimes[i];
            ImageView frame = new ImageView(a);
            frame.setBackground(Ui.gradient(a, 10));
            frame.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.setClipToOutline(true);
            LinearLayout.LayoutParams flp =
                new LinearLayout.LayoutParams(0,
                    Ui.dp(a, 72), 1f);
            if (i > 0) flp.setMargins(Ui.dp(a, 4), 0, 0, 0);
            frame.setLayoutParams(flp);
            float atSec = atMs / 1000f;
            boolean inside = atSec >= state.startSec
                && atSec <= state.endSec;
            frame.setAlpha(inside ? 1f : 0.35f);
            a.thumbExecutor.execute(() -> {
                android.graphics.Bitmap bmp =
                    Store.frameAt(a, info.uri, atMs, 220);
                if (bmp != null) {
                    a.main.post(() -> frame.setImageBitmap(bmp));
                }
            });
            strip.addView(frame);
        }
        wrap.addView(strip, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        float durSec = Math.max(0.5f,
            info.durationMs / 1000f);
        Screens.TrimOverlayView overlay =
            new Screens.TrimOverlayView(a,
                Math.max(0f, Math.min(1f,
                    state.startSec / durSec)),
                Math.max(0f, Math.min(1f,
                    state.endSec / durSec)),
                (startPermille, endPermille, released,
                        handle) -> {
                    float start = startPermille / 1000f
                        * durSec;
                    float end = endPermille / 1000f * durSec;
                    if (end - start < 0.5f) {
                        if (handle == 0) {
                            start = Math.max(0f, end - 0.5f);
                        } else {
                            end = Math.min(durSec,
                                start + 0.5f);
                        }
                    }
                    state.startSec = Logic.snapGifTimeSec(
                        start, durSec);
                    state.endSec = Logic.snapGifTimeSec(
                        end, durSec);
                    label.setText(trimLabel(state));
                    if (released) {
                        state.previewPath = null;
                        state.previewGeneration++;
                        rebuild(a, info, state);
                    }
                });
        overlay.setContentDescription(
            "GIF trim handles, " + trimLabel(state));
        wrap.addView(overlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 84)));
        return wrap;
    }

    private static View previewCard(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        GifEngine.Request request = request(info, state, null);
        int[] size = request.outputSize();
        if (state.previewPath != null
                && settingsKey(state).equals(
                    state.previewKey)) {
            ImageView preview = new ImageView(a);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setClipToOutline(true);
            int heightDp = size[0] > 0
                ? Math.max(90, Math.min(280,
                    320 * size[1] / size[0]))
                : 180;
            preview.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, heightDp)));
            preview.setContentDescription(
                "Animated GIF preview");
            try {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.graphics.drawable.Drawable drawable =
                        android.graphics.ImageDecoder
                            .decodeDrawable(android.graphics
                                .ImageDecoder.createSource(
                                    new File(
                                        state.previewPath)));
                    preview.setImageDrawable(drawable);
                    if (drawable instanceof android.graphics
                            .drawable.AnimatedImageDrawable) {
                        ((android.graphics.drawable
                            .AnimatedImageDrawable) drawable)
                            .start();
                    }
                } else {
                    android.graphics.Bitmap frame =
                        android.graphics.BitmapFactory
                            .decodeFile(state.previewPath);
                    if (frame == null) {
                        throw new Exception("no frame");
                    }
                    preview.setImageBitmap(frame);
                }
            } catch (Exception ex) {
                preview.setBackground(Ui.gradient(a, 16));
            }
            card.addView(preview);
            card.addView(Ui.spacer(a, 8));
        }
        String error = request.error();
        TextView button = Ui.tonalButton(a, a.palette,
            state.previewRunning ? "Making preview..."
                : state.previewPath == null
                    ? "Play preview" : "Refresh preview",
            v -> {
                if (state.previewRunning) return;
                if (error != null) {
                    a.toast(error);
                    return;
                }
                state.previewRunning = true;
                final int generation =
                    ++state.previewGeneration;
                final String key = settingsKey(state);
                rebuild(a, info, state);
                a.thumbExecutor.execute(() -> {
                    try {
                        File tmp = new File(a.getCacheDir(),
                            "gif_preview_"
                                + System.currentTimeMillis()
                                + ".gif");
                        new GifEngine(a).preview(
                            request(info, state, tmp), tmp);
                        a.main.post(() -> {
                            state.previewRunning = false;
                            if (retained != state
                                    || generation
                                        != state
                                            .previewGeneration) {
                                tmp.delete();
                                return;
                            }
                            state.previewPath =
                                tmp.getAbsolutePath();
                            state.previewKey = key;
                            rebuild(a, info, state);
                        });
                    } catch (Exception ex) {
                        a.main.post(() -> {
                            state.previewRunning = false;
                            if (retained == state
                                    && generation
                                        == state
                                            .previewGeneration) {
                                a.toast("Preview could not "
                                    + "be made.");
                                rebuild(a, info, state);
                            }
                        });
                    }
                });
            });
        button.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        card.addView(button);
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a,
            "Preview plays the real frames with the same "
                + "timing, colours, loop, speed and caption "
                + "at up to 320px wide, so it stays quick. "
                + "The saved GIF uses the full plan below."
                + (android.os.Build.VERSION.SDK_INT < 28
                    ? " This Android version shows the "
                        + "first frame still in preview; the "
                        + "saved GIF still animates."
                    : ""),
            12, a.palette.muted, false));
        return card;
    }

    private static View presetCards(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout row = Ui.row(a);
        int selected = Logic.gifPresetFor(state.fps,
            state.width, state.colors, state.ditherMode);
        for (int i = 0; i < Logic.GIF_PRESET_NAMES.length;
                i++) {
            final int preset = i;
            int[] plan = Logic.gifPresetPlan(i);
            int[] size = Logic.gifOutputSize(info.width,
                info.height, plan[1]);
            LinearLayout card = Ui.card(a, a.palette);
            card.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i > 0) {
                ((LinearLayout.LayoutParams)
                    card.getLayoutParams()).setMargins(
                        Ui.dp(a, 8), 0, 0, 0);
            }
            card.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            card.addView(Ui.text(a,
                Logic.GIF_PRESET_NAMES[i], 14,
                a.palette.text, true));
            card.addView(Ui.text(a,
                plan[0] + "fps · " + size[0] + "x" + size[1]
                    + "\n" + plan[2] + " colours",
                11.5f, a.palette.muted, false));
            if (selected == i) {
                card.addView(Ui.text(a, "Selected", 11.5f,
                    Ui.accentText(a.palette), true));
            }
            card.setContentDescription(
                Logic.GIF_PRESET_NAMES[i] + " preset"
                    + (selected == i ? ", selected" : ""));
            Ui.ripple(card, a.palette, 16);
            card.setClickable(true);
            card.setOnClickListener(v -> {
                a.hapticTick(v);
                int[] chosen = Logic.gifPresetPlan(preset);
                state.fps = chosen[0];
                state.width = chosen[1];
                state.colors = chosen[2];
                state.ditherMode = chosen[3];
                changed(a, info, state);
            });
            row.addView(card);
        }
        return row;
    }

    private static View controlsCard(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.sectionLabel(a, a.palette,
            "Frame rate"));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : Logic.GIF_FPS) {
            fpsRow.addView(Ui.chip(a, a.palette, f + "fps",
                state.fps == f, v -> {
                    state.fps = f;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, fpsRow));
        card.addView(Ui.sectionLabel(a, a.palette, "Width"));
        LinearLayout widthRow = Ui.row(a);
        for (int w : new int[]{320, 480, 640}) {
            int[] size = Logic.gifOutputSize(info.width,
                info.height, w);
            widthRow.addView(Ui.chip(a, a.palette,
                size[0] + "px", state.width == w, v -> {
                    state.width = w;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, widthRow));
        card.addView(Ui.sectionLabel(a, a.palette,
            "Colours"));
        LinearLayout colorRow = Ui.row(a);
        for (int c : Logic.GIF_COLORS) {
            colorRow.addView(Ui.chip(a, a.palette,
                c + " colours", state.colors == c, v -> {
                    state.colors = c;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, colorRow));
        card.addView(Ui.sectionLabel(a, a.palette,
            "Dithering"));
        LinearLayout ditherRow = Ui.row(a);
        for (int mode = 0; mode <= 2; mode++) {
            final int chosen = mode;
            String label = mode == Logic.GIF_DITHER_SMOOTH
                ? "Smooth, gradients"
                : Logic.gifDitherLabel(mode);
            ditherRow.addView(Ui.chip(a, a.palette, label,
                state.ditherMode == mode, v -> {
                    state.ditherMode = chosen;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, ditherRow));
        card.addView(Ui.sectionLabel(a, a.palette,
            "Target size"));
        LinearLayout targetRow = Ui.row(a);
        for (int mb : new int[]{0, 2, 5, 10, 16}) {
            targetRow.addView(Ui.chip(a, a.palette,
                mb == 0 ? "No target" : mb + " MB",
                state.targetMb == mb, v -> {
                    state.targetMb = mb;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, targetRow));
        card.addView(Ui.sectionLabel(a, a.palette, "Loop"));
        LinearLayout loopRow = Ui.row(a);
        for (int loop : Logic.GIF_LOOP_CHOICES) {
            loopRow.addView(Ui.chip(a, a.palette,
                Logic.gifLoopLabel(loop),
                state.loop == loop, v -> {
                    state.loop = loop;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, loopRow));
        card.addView(Ui.sectionLabel(a, a.palette, "Speed"));
        LinearLayout speedRow = Ui.row(a);
        for (int tenths : Logic.GIF_SPEED_TENTHS) {
            speedRow.addView(Ui.chip(a, a.palette,
                Logic.gifSpeedLabel(tenths),
                state.speedTenths == tenths, v -> {
                    state.speedTenths = tenths;
                    changed(a, info, state);
                }));
        }
        card.addView(Screens.flowOf(a, speedRow));
        return card;
    }

    private static View captionCard(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        EditText field = Screens.smallInput(a, state.caption,
            "Text on the GIF");
        field.setSingleLine(true);
        field.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int start, int count,
                    int after) {}
            @Override public void onTextChanged(
                    CharSequence s, int start, int before,
                    int count) {}
            @Override public void afterTextChanged(
                    Editable s) {
                String clean = Logic.cleanGifCaption(
                    s == null ? "" : s.toString());
                if (!clean.equals(state.caption)) {
                    state.caption = clean;
                    state.previewPath = null;
                    state.previewGeneration++;
                }
            }
        });
        card.addView(field);
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a,
            "Shown at the bottom of every frame, up to "
                + Logic.GIF_CAPTION_MAX
                + " characters. Empty means no caption.",
            12, a.palette.muted, false));
        return card;
    }

    private static View planCard(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout card = Ui.card(a, a.palette);
        GifEngine.Request request = request(info, state, null);
        int[] plan = request.plan();
        int[] size = request.outputSize();
        int frames = request.frameCount();
        int[] delays = Logic.gifDelaySequence(frames, plan[0],
            state.speedTenths);
        double effective = Logic.gifEffectiveFps(delays);
        card.addView(Ui.text(a, "Plan", 14,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 4));
        StringBuilder line = new StringBuilder();
        line.append(size[0]).append("x").append(size[1])
            .append(" · ").append(frames).append(" frames · ")
            .append(plan[0]).append("fps");
        if (Math.abs(effective - plan[0]
                * state.speedTenths / 10.0) > 0.6) {
            line.append(" (plays at about ")
                .append(Math.round(effective))
                .append("fps, GIF timing limit)");
        }
        line.append(" · ").append(plan[2])
            .append(" colours · dithering ")
            .append(Logic.gifDitherLabel(state.ditherMode)
                .toLowerCase(java.util.Locale.US))
            .append(" · ")
            .append(Logic.gifLoopLabel(state.loop)
                .toLowerCase(java.util.Locale.US))
            .append(" · ")
            .append(Logic.gifSpeedLabel(state.speedTenths)
                .toLowerCase(java.util.Locale.US));
        card.addView(Ui.text(a, line.toString(), 12.5f,
            a.palette.muted, false));
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            "About " + Logic.formatBytes(
                request.estimateBytes())
                + " (estimate). Saved in "
                + "Pictures/ZyroCompress. Original untouched."
                + (state.targetMb > 0
                    ? " Target " + state.targetMb
                        + " MB is exact: if the real file is "
                        + "over, it encodes again smaller, "
                        + "and nothing over target is saved."
                    : ""),
            12.5f, a.palette.muted, false));
        if (plan[0] != state.fps || plan[1] != state.width
                || plan[2] != state.colors) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "Target plan starts smaller than the chips "
                    + "above: " + plan[0] + "fps · " + size[0]
                    + "px · " + plan[2] + " colours.",
                12.5f, Ui.accentText(a.palette), true));
        }
        return card;
    }

    private static String blockedReason(MainActivity a,
            Store.VideoInfo info, State state) {
        GifEngine.Request request = request(info, state, null);
        String error = request.error();
        if (error != null) return error;
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            long expected = Math.max(request.estimateBytes(),
                state.targetMb * 1_000_000L);
            if (!Logic.hasFreeSpace(free, expected)) {
                return "Not enough free space for about "
                    + Logic.formatBytes(expected)
                    + " (estimate).";
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static View bottomBar(MainActivity a,
            Store.VideoInfo info, State state) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        GifEngine.Request request = request(info, state, null);
        String reason = blockedReason(a, info, state);
        TextView summary = Ui.text(a,
            request.frameCount() + " frames · About "
                + Logic.formatBytes(request.estimateBytes())
                + (reason != null ? " · " + reason : ""),
            13, reason != null ? Ui.ERROR : a.palette.muted,
            false);
        summary.setSingleLine(true);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summary.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summary);
        bar.addView(Ui.hSpacer(a, 10));
        TextView button = Ui.text(a,
            a.jobRunning ? "Queue GIF" : "Create GIF",
            15.5f, Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Ui.dp(a, 52));
        button.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 22), 0);
        button.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(button, a.palette, 999);
        button.setContentDescription(
            reason == null ? "Create GIF" : reason);
        button.setOnClickListener(v -> {
            if (reason != null) {
                a.toast(reason);
                return;
            }
            a.haptic(v);
            a.executeGifJob(info,
                Math.round(state.startSec * 1000),
                Math.round(state.endSec * 1000),
                state.fps, state.width, state.colors,
                state.ditherMode,
                state.targetMb * 1_000_000L,
                state.loop, state.speedTenths, state.caption,
                new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        Screens.result(a, data);
                    }
                    @Override public void onError(String msg) {
                        rebuild(a, info, state);
                    }
                });
            rebuild(a, info, state);
        });
        bar.addView(button);
        return bar;
    }
}
