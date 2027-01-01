package com.zyro.compress;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.StatFs;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 24 Image screen: one screen, four tabs
 * (Compress / Resize / Convert / Compare), before and
 * after wipe with exact sizes, batch list, photo
 * details choice, and a sticky action bar with the
 * blocked reason visible. Same list reopened keeps
 * selection, settings and scroll; viewer, Manager,
 * Home and share entries seed the file and tab.
 * Jobs run on the shared queue through ImageEngine;
 * 100% only after SaveVerify read-back.
 */
final class ImageScreen {
    private ImageScreen() {}

    static final class Item {
        Uri uri;
        String name = "image";
        long bytes;
        ImageEngine.Info info;   // null while reading
        String status = "";      // per-file job status
    }

    static final class State {
        List<Item> items = new ArrayList<>();
        int focused;
        int tab = Logic.IMAGE_COMPRESS;
        // Compress
        boolean targetMode;
        int preset = 1;
        int quality = 82;
        int maxEdge = 2560;
        int format = Logic.IMAGE_AUTO;
        String targetText = "";
        boolean targetMb;
        // Resize
        int resizeEdge = 1920;
        int resizePercent;
        String customW = "";
        String customH = "";
        boolean lockShape = true;
        int resizeFormat = Logic.IMAGE_JPEG;
        int resizeQuality = 90;
        // Convert
        int convertFormat = Logic.IMAGE_WEBP;
        int convertQuality = 90;
        boolean lossless;
        // Shared
        int exifPolicy = Logic.IMAGE_EXIF_NO_LOCATION;
        int bg;
        // Compare
        Uri compareA;
        Uri compareB;
        // Step 25: retained image-compare view state.
        int compareMode = Logic.COMPARE_MODE_WIPE;
        float compareZoom = 1f;
        float comparePanX;
        float comparePanY;
        float compareWipe = 0.5f;
        int compareToggleSide;
        Map<String, ImageEngine.Info> compareInfo =
            new LinkedHashMap<>();
        // Preview
        Bitmap beforeBitmap;
        Bitmap afterBitmap;
        long previewBytes = -1;
        String previewKey = "";
        int previewGeneration;
        boolean previewUpdating;
        int scrollY;
        int doneCount;
        int skippedCount;
        int failedCount;
        boolean batchRunning;
    }

    private static State retained;

    static void show(MainActivity a, List<Uri> uris, int tab) {
        show(a, uris, tab, null, null);
    }

    static void showCompare(MainActivity a, Uri first,
            Uri second) {
        List<Uri> seeded = new ArrayList<>();
        if (first != null) seeded.add(first);
        if (second != null) seeded.add(second);
        show(a, seeded, Logic.IMAGE_COMPARE, first, second);
    }

    private static void show(MainActivity a, List<Uri> uris,
            int tab, Uri compareA, Uri compareB) {
        State state = retained;
        boolean sameList = state != null
            && uris != null && uris.size() == state.items.size();
        if (sameList) {
            for (int i = 0; i < uris.size(); i++) {
                if (!uris.get(i).equals(
                        state.items.get(i).uri)) {
                    sameList = false;
                    break;
                }
            }
        }
        if (!sameList) {
            State fresh = new State();
            if (state != null) {
                // Settings carry; files and probes reset.
                fresh.targetMode = state.targetMode;
                fresh.preset = state.preset;
                fresh.quality = state.quality;
                fresh.maxEdge = state.maxEdge;
                fresh.format = state.format;
                fresh.resizeEdge = state.resizeEdge;
                fresh.resizeFormat = state.resizeFormat;
                fresh.resizeQuality = state.resizeQuality;
                fresh.convertFormat = state.convertFormat;
                fresh.convertQuality = state.convertQuality;
                fresh.lossless = state.lossless;
                fresh.exifPolicy = state.exifPolicy;
                fresh.bg = state.bg;
                fresh.compareMode = state.compareMode;
                fresh.compareZoom = state.compareZoom;
                fresh.comparePanX = state.comparePanX;
                fresh.comparePanY = state.comparePanY;
                fresh.compareWipe = state.compareWipe;
                fresh.compareToggleSide =
                    state.compareToggleSide;
            }
            if (uris != null) {
                for (Uri uri : uris) {
                    if (uri == null) continue;
                    if (fresh.items.size()
                            >= Logic.CONVERT_MAX_FILES) break;
                    Item item = new Item();
                    item.uri = uri;
                    fresh.items.add(item);
                }
            }
            PresetsScreen.applyDefault(a, "image",
                preset -> applyPreset(a, fresh, preset));
            state = fresh;
            retained = state;
        }
        state.tab = Logic.clampImageMode(tab);
        if (compareA != null) state.compareA = compareA;
        if (compareB != null) state.compareB = compareB;
        if (state.tab == Logic.IMAGE_COMPARE) {
            if (state.compareA == null
                    && !state.items.isEmpty()) {
                state.compareA = state.items.get(0).uri;
            }
            if (state.compareB == null
                    && state.items.size() > 1) {
                state.compareB = state.items.get(1).uri;
            }
        }
        build(a, state);
        probeAll(a, state);
    }

    private static void rebuild(MainActivity a, State state) {
        a.markRefresh();
        build(a, state);
    }

    private static void changed(MainActivity a, State state) {
        state.previewKey = "";
        state.previewGeneration++;
        rebuild(a, state);
        refreshPreview(a, state);
    }

    // ------------------------------------------------ probe

    private static void probeAll(MainActivity a,
            State state) {
        for (Item item : state.items) {
            if (item.info != null) continue;
            a.thumbExecutor.execute(() -> {
                readNameBytes(a, item);
                ImageEngine.Info info = new ImageEngine(a)
                    .probeInfo(item.uri, item.name,
                        item.bytes);
                if (info.bytes > 0) item.bytes = info.bytes;
                item.info = info;
                a.main.post(() -> {
                    rebuild(a, state);
                    refreshPreview(a, state);
                });
            });
        }
        probeCompare(a, state, state.compareA);
        probeCompare(a, state, state.compareB);
    }

    private static void probeCompare(MainActivity a,
            State state, Uri uri) {
        if (uri == null
                || state.compareInfo.containsKey(
                    uri.toString())) {
            return;
        }
        a.thumbExecutor.execute(() -> {
            Item tmp = new Item();
            tmp.uri = uri;
            readNameBytes(a, tmp);
            ImageEngine.Info info = new ImageEngine(a)
                .probeInfo(uri, tmp.name, tmp.bytes);
            info.bytes = tmp.bytes;
            state.compareInfo.put(uri.toString(), info);
            a.main.post(() -> rebuild(a, state));
        });
    }

    private static void readNameBytes(MainActivity a,
            Item item) {
        try (android.database.Cursor cursor = a
                .getContentResolver().query(item.uri,
                    new String[]{
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE},
                    null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameAt = cursor.getColumnIndex(
                    OpenableColumns.DISPLAY_NAME);
                int sizeAt = cursor.getColumnIndex(
                    OpenableColumns.SIZE);
                if (nameAt >= 0 && !cursor.isNull(nameAt)) {
                    item.name = cursor.getString(nameAt);
                }
                if (sizeAt >= 0 && !cursor.isNull(sizeAt)) {
                    item.bytes = cursor.getLong(sizeAt);
                }
            }
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------ plan

    private static Item focusedItem(State state) {
        if (state.items.isEmpty()) return null;
        int at = Math.max(0, Math.min(state.focused,
            state.items.size() - 1));
        return state.items.get(at);
    }

    private static long targetBytes(State state) {
        if (!state.targetMode) return 0;
        try {
            double value = Double.parseDouble(
                state.targetText.trim());
            if (value <= 0) return 0;
            return Math.round(value
                * (state.targetMb ? 1_000_000 : 1_000));
        } catch (Exception e) {
            return 0;
        }
    }

    private static int tabFormat(State state, Item item) {
        switch (state.tab) {
            case Logic.IMAGE_RESIZE:
                return state.resizeFormat;
            case Logic.IMAGE_CONVERT:
                return state.convertFormat;
            default:
                if (state.format != Logic.IMAGE_AUTO) {
                    return state.format;
                }
                if (item != null && item.info != null) {
                    return Logic.imageAutoFormat(
                        item.info.hasAlpha, item.info.mime,
                        item.bytes, item.info.width,
                        item.info.height);
                }
                return Logic.IMAGE_JPEG;
        }
    }

    private static int tabQuality(State state) {
        switch (state.tab) {
            case Logic.IMAGE_RESIZE:
                return state.resizeQuality;
            case Logic.IMAGE_CONVERT:
                return state.convertQuality;
            default:
                return state.quality;
        }
    }

    private static int[] planSize(State state, Item item) {
        if (item == null || item.info == null) {
            return new int[]{0, 0};
        }
        int w = item.info.width;
        int h = item.info.height;
        switch (state.tab) {
            case Logic.IMAGE_RESIZE:
                if (!state.customW.isEmpty()
                        || !state.customH.isEmpty()) {
                    return Logic.imageCustomSize(w, h,
                        parseInt(state.customW),
                        parseInt(state.customH),
                        state.lockShape);
                }
                if (state.resizePercent > 0) {
                    return Logic.imagePercentSize(w, h,
                        state.resizePercent);
                }
                return Logic.imageLongEdgeSize(w, h,
                    state.resizeEdge);
            case Logic.IMAGE_COMPRESS:
                return Logic.imageLongEdgeSize(w, h,
                    state.maxEdge);
            default:
                return new int[]{w, h};
        }
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static long estimateFor(State state, Item item) {
        int[] size = planSize(state, item);
        if (size[0] <= 0) return -1;
        if (state.tab == Logic.IMAGE_COMPRESS
                && targetBytes(state) > 0) {
            return targetBytes(state);
        }
        return Logic.imageEstimateBytes(size[0], size[1],
            tabFormat(state, item), tabQuality(state),
            state.tab == Logic.IMAGE_CONVERT
                && state.lossless);
    }

    private static ImageEngine.Request requestFor(
            State state, Item item) {
        int[] size = planSize(state, item);
        return new ImageEngine.Request(item.uri, item.name,
            item.bytes, state.tab,
            state.tab == Logic.IMAGE_COMPRESS
                ? state.format : tabFormat(state, item),
            state.tab == Logic.IMAGE_CONVERT
                && state.lossless,
            tabQuality(state),
            state.tab == Logic.IMAGE_COMPRESS
                ? targetBytes(state) : 0,
            state.tab == Logic.IMAGE_COMPRESS
                ? state.maxEdge : 0,
            state.tab == Logic.IMAGE_RESIZE ? size[0] : 0,
            state.tab == Logic.IMAGE_RESIZE ? size[1] : 0,
            state.exifPolicy, state.bg, null);
    }

    private static String settingsKey(State state) {
        Item item = focusedItem(state);
        return state.tab + "|" + state.focused + "|"
            + (item == null ? "" : item.uri) + "|"
            + state.targetMode + "|" + state.quality + "|"
            + state.maxEdge + "|" + state.format + "|"
            + targetBytes(state) + "|" + state.resizeEdge
            + "|" + state.resizePercent + "|"
            + state.customW + "x" + state.customH + "|"
            + state.lockShape + "|" + state.resizeFormat
            + "|" + state.resizeQuality + "|"
            + state.convertFormat + "|"
            + state.convertQuality + "|" + state.lossless
            + "|" + state.bg;
    }

    /** Real preview encode for the focused image. */
    private static void refreshPreview(MainActivity a,
            State state) {
        Item item = focusedItem(state);
        if (item == null || item.info == null
                || !item.info.readable
                || state.tab == Logic.IMAGE_COMPARE) {
            return;
        }
        String key = settingsKey(state);
        if (key.equals(state.previewKey)
                && state.afterBitmap != null) {
            return;
        }
        int generation = ++state.previewGeneration;
        state.previewUpdating = true;
        a.thumbExecutor.execute(() -> {
            try {
                ImageEngine engine = new ImageEngine(a);
                Bitmap before = engine.decodeUpright(
                    item.uri, 720, item.info);
                ImageEngine.Preview preview = engine.preview(
                    requestFor(state, item), item.info, 720);
                a.main.post(() -> {
                    if (generation
                            != state.previewGeneration) {
                        return;
                    }
                    state.beforeBitmap = before;
                    state.afterBitmap = preview.bitmap;
                    state.previewBytes = preview.bytes;
                    state.previewKey = key;
                    state.previewUpdating = false;
                    rebuild(a, state);
                });
            } catch (Exception e) {
                a.main.post(() -> {
                    if (generation
                            == state.previewGeneration) {
                        state.previewUpdating = false;
                        rebuild(a, state);
                    }
                });
            }
        });
    }

    // ------------------------------------------------ build

    // Step 26 presets: real settings for this tool.
    private static java.util.Map<String, String> presetValues(
            State state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("tab", String.valueOf(state.tab));
        v.put("targetMode", String.valueOf(state.targetMode));
        v.put("preset", String.valueOf(state.preset));
        v.put("quality", String.valueOf(state.quality));
        v.put("maxEdge", String.valueOf(state.maxEdge));
        v.put("format", String.valueOf(state.format));
        v.put("resizeEdge", String.valueOf(state.resizeEdge));
        v.put("convertFormat", String.valueOf(state.convertFormat));
        v.put("convertQuality", String.valueOf(state.convertQuality));
        v.put("lossless", String.valueOf(state.lossless));
        v.put("exifPolicy", String.valueOf(state.exifPolicy));

        return v;
    }

    private static void applyPreset(MainActivity a,
            State state, PresetStore.Preset p) {
        state.tab = p.getInt("tab", state.tab);
        state.targetMode = p.getBool("targetMode", state.targetMode);
        state.preset = p.getInt("preset", state.preset);
        state.quality = p.getInt("quality", state.quality);
        state.maxEdge = p.getInt("maxEdge", state.maxEdge);
        state.format = p.getInt("format", state.format);
        state.resizeEdge = p.getInt("resizeEdge", state.resizeEdge);
        state.convertFormat = p.getInt("convertFormat", state.convertFormat);
        state.convertQuality = p.getInt("convertQuality", state.convertQuality);
        state.lossless = p.getBool("lossless", state.lossless);
        state.exifPolicy = p.getInt("exifPolicy", state.exifPolicy);
        state.previewKey = "";
    }


    private static void build(MainActivity a, State state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Image", () -> a.goBack()));
        page.addView(tabBar(a, state));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        col.addView(PresetsScreen.bar(a, "image",
            () -> presetValues(state),
            preset -> applyPreset(a, state, preset),
            () -> rebuild(a, state)));
        col.addView(Ui.spacer(a, 14));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        if (state.items.isEmpty()
                && state.tab != Logic.IMAGE_COMPARE) {
            col.addView(emptyCard(a, state));
        } else if (state.tab == Logic.IMAGE_COMPARE) {
            compareTab(a, state, col);
        } else {
            col.addView(previewCard(a, state));
            col.addView(Ui.spacer(a, 14));
            col.addView(filesCard(a, state));
            col.addView(Ui.spacer(a, 14));
            switch (state.tab) {
                case Logic.IMAGE_RESIZE:
                    col.addView(resizeCard(a, state));
                    break;
                case Logic.IMAGE_CONVERT:
                    col.addView(convertCard(a, state));
                    break;
                default:
                    col.addView(compressCard(a, state));
                    break;
            }
            if (needsBackgroundCard(state)) {
                col.addView(Ui.spacer(a, 14));
                col.addView(backgroundCard(a, state));
            }
            col.addView(Ui.spacer(a, 14));
            col.addView(exifCard(a, state));
            col.addView(Ui.spacer(a, 14));
            col.addView(planCard(a, state));
        }
        if (a.jobRunning || a.jobError != null) {
            col.addView(Ui.spacer(a, 12));
            col.addView(Screens.jobStrip(a,
                () -> rebuild(a, state)));
        }
        col.addView(Ui.spacer(a, 16));
        page.addView(scroll);
        page.addView(bottomBar(a, state));
        a.enterSubScreen("Image",
            () -> rebuild(a, state));
        a.setScreen(page);
        scroll.post(() -> scroll.scrollTo(0, state.scrollY));
    }

    private static View tabBar(MainActivity a, State state) {
        LinearLayout bar = Ui.row(a);
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 4),
            Ui.dp(a, 16), Ui.dp(a, 10));
        for (int tab = 0; tab < 4; tab++) {
            final int chosen = tab;
            boolean selected = state.tab == tab;
            TextView segment = Ui.text(a,
                Logic.IMAGE_TAB_NAMES[tab], 14,
                selected ? Color.WHITE : a.palette.text,
                true);
            segment.setGravity(Gravity.CENTER);
            segment.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            segment.setBackground(Ui.solid(a,
                selected ? Ui.ACCENT_DEEP : a.palette.chip,
                999));
            segment.setContentDescription(
                Logic.IMAGE_TAB_NAMES[tab]
                    + (selected ? ", selected" : ""));
            Ui.ripple(segment, a.palette, 999);
            Ui.pressable(segment);
            segment.setOnClickListener(v -> {
                a.hapticTick(v);
                state.tab = chosen;
                if (chosen == Logic.IMAGE_COMPARE) {
                    if (state.compareA == null
                            && !state.items.isEmpty()) {
                        state.compareA =
                            state.items.get(0).uri;
                    }
                    probeCompare(a, state, state.compareA);
                    probeCompare(a, state, state.compareB);
                }
                changed(a, state);
            });
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (tab > 0) lp.leftMargin = Ui.dp(a, 6);
            segment.setLayoutParams(lp);
            bar.addView(segment);
        }
        return bar;
    }

    private static View emptyCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "No images yet", 16,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            "Add images to compress, resize or convert "
                + "them.",
            13, a.palette.muted, false));
        card.addView(Ui.spacer(a, 12));
        card.addView(addButton(a, state));
        return card;
    }

    private static View addButton(MainActivity a,
            State state) {
        TextView button = Ui.tonalButtonFull(a, a.palette,
            "Add images", v -> {
                a.openManagerPicker("Select images",
                    FileManager.KIND_IMAGE, true, uris -> {
                    int added = 0;
                    int dupes = 0;
                    for (Uri uri : uris) {
                        boolean exists = false;
                        for (Item item : state.items) {
                            if (item.uri.equals(uri)) {
                                exists = true;
                                break;
                            }
                        }
                        if (exists) {
                            dupes++;
                            continue;
                        }
                        if (state.items.size()
                                >= Logic.CONVERT_MAX_FILES) {
                            a.toast("Keep "
                                + Logic.CONVERT_MAX_FILES
                                + " images or fewer.");
                            break;
                        }
                        Item item = new Item();
                        item.uri = uri;
                        state.items.add(item);
                        added++;
                    }
                    if (dupes > 0) {
                        a.toast(dupes
                            + " image(s) already in the list.");
                    }
                    if (added > 0) {
                        rebuild(a, state);
                        probeAll(a, state);
                    } else {
                        rebuild(a, state);
                    }
                });
            });
        button.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        return button;
    }

    // ------------------------------------------------ preview

    private static View previewCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        Item item = focusedItem(state);
        if (item == null) return card;
        TextView name = Ui.text(a, item.name, 14,
            a.palette.text, true);
        name.setMaxLines(2);
        name.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        card.addView(name);
        card.addView(Ui.spacer(a, 2));
        card.addView(Ui.text(a, itemMeta(item), 12,
            a.palette.muted, false));
        if (item.info != null && item.info.animated) {
            card.addView(Ui.spacer(a, 6));
            card.addView(Ui.text(a,
                Logic.imageAnimatedNote(item.info.frames),
                12.5f, Ui.accentText(a.palette), true));
        }
        card.addView(Ui.spacer(a, 10));
        Screens.WipeView wipe = new Screens.WipeView(a);
        wipe.setFitMode(true);
        int screenDp = Math.round(a.getResources()
            .getDisplayMetrics().widthPixels
            / a.getResources().getDisplayMetrics().density);
        int avail = screenDp - Ui.SPACE_PAGE * 2 - 28;
        int w = item.info != null ? item.info.width : 0;
        int h = item.info != null ? item.info.height : 0;
        int[] box = Logic.compareBoxDp(avail, w, h);
        LinearLayout.LayoutParams lp =
            new LinearLayout.LayoutParams(Ui.dp(a, box[0]),
                Ui.dp(a, box[1]));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        wipe.setLayoutParams(lp);
        wipe.setFrames(state.beforeBitmap,
            state.afterBitmap);
        long after = state.previewBytes > 0
            ? state.previewBytes : estimateFor(state, item);
        wipe.setLabels(
            "Before · " + Logic.formatBytes(item.bytes),
            (state.previewBytes > 0 ? "After · About "
                : "After · About ")
                + (after > 0 ? Logic.formatBytes(after)
                    : "…"));
        card.addView(wipe);
        card.addView(Ui.spacer(a, 8));
        String caption = state.previewUpdating
            ? "Updating preview…"
            : "Preview: " + item.name
                + (state.items.size() > 1
                    ? ". Sizes below are for all "
                        + state.items.size() + " images."
                    : ". Drag the divider to compare.");
        card.addView(Ui.text(a, caption, 12,
            a.palette.muted, false));
        if (item.info != null && item.info.hasAlpha) {
            card.addView(Ui.spacer(a, 4));
            int format = tabFormat(state, item);
            card.addView(Ui.text(a,
                format == Logic.IMAGE_JPEG
                        || format == Logic.IMAGE_AVIF
                    ? "Transparent areas will be saved on "
                        + Logic.IMAGE_BG_NAMES[state.bg]
                            .toLowerCase(
                                java.util.Locale.US) + "."
                    : "Transparency is kept.",
                12, a.palette.muted, false));
        }
        return card;
    }

    private static String itemMeta(Item item) {
        if (item.info == null) return "Reading…";
        if (!item.info.readable) {
            return "Could not read this image.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Logic.formatBytes(item.bytes));
        sb.append(" · ").append(item.info.width)
            .append("x").append(item.info.height);
        if (!item.info.mime.isEmpty()) {
            sb.append(" · ").append(item.info.mime
                .replace("image/", "")
                .toUpperCase(java.util.Locale.US));
        }
        if (item.info.animated) {
            sb.append(" · Animated · first frame only");
        }
        return sb.toString();
    }

    // ------------------------------------------------ files

    private static View filesCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a,
            "Files (" + state.items.size() + ")", 14.5f,
            a.palette.text, true));
        for (int i = 0; i < state.items.size(); i++) {
            final int index = i;
            Item item = state.items.get(i);
            card.addView(Ui.spacer(a, 10));
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 8),
                Ui.dp(a, 8), Ui.dp(a, 8));
            if (index == state.focused) {
                row.setBackground(Ui.tintSurface(a,
                    a.palette, Ui.ACCENT, 16));
            }
            row.addView(a.thumbView(item.uri, 56, 56,
                "", "image"));
            row.addView(Ui.hSpacer(a, 12));
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            TextView name = Ui.text(a,
                (index + 1) + ". " + item.name, 13.5f,
                a.palette.text, true);
            name.setMaxLines(2);
            name.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
            texts.addView(name);
            boolean unreadable = item.info != null
                && !item.info.readable;
            texts.addView(Ui.text(a, itemMeta(item), 12,
                unreadable ? Ui.ERROR : a.palette.muted,
                false));
            String plan = itemPlanLine(state, item);
            if (!plan.isEmpty()) {
                texts.addView(Ui.text(a, plan, 12,
                    Ui.accentText(a.palette), false));
            }
            if (!item.status.isEmpty()) {
                texts.addView(Ui.text(a, item.status, 12,
                    a.palette.text, true));
            }
            row.addView(texts);
            TextView remove = Ui.text(a, "×", 20,
                a.palette.muted, true);
            remove.setGravity(Gravity.CENTER);
            remove.setMinWidth(Ui.dp(a, Ui.TOUCH_MIN));
            remove.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            remove.setContentDescription(
                "Remove " + item.name);
            Ui.ripple(remove, a.palette, 999);
            Ui.pressable(remove);
            remove.setOnClickListener(v -> {
                a.hapticTick(v);
                state.items.remove(index);
                if (state.focused >= state.items.size()) {
                    state.focused = Math.max(0,
                        state.items.size() - 1);
                }
                changed(a, state);
            });
            row.addView(remove);
            row.setContentDescription(
                (index == state.focused ? "Previewing, "
                    : "Preview ") + item.name);
            Ui.pressable(row);
            row.setOnClickListener(v -> {
                state.focused = index;
                changed(a, state);
            });
            card.addView(row);
        }
        card.addView(Ui.spacer(a, 12));
        card.addView(addButton(a, state));
        return card;
    }

    private static String itemPlanLine(State state,
            Item item) {
        if (item.info == null || !item.info.readable) {
            return "";
        }
        int[] size = planSize(state, item);
        long estimate = estimateFor(state, item);
        if (state.tab == Logic.IMAGE_COMPRESS
                && estimate > 0 && item.bytes > 0
                && estimate >= item.bytes
                && targetBytes(state) <= 0) {
            return "May already be small — Compress "
                + "never saves a bigger file.";
        }
        return Logic.imagePlanLine(state.tab,
            tabFormat(state, item), size[0], size[1],
            estimate, item.bytes);
    }

    // ------------------------------------------------ tabs

    private static View segmentRow(MainActivity a,
            String[] labels, int selected,
            java.util.function.IntConsumer pick) {
        LinearLayout row = Ui.row(a);
        for (int i = 0; i < labels.length; i++) {
            final int chosen = i;
            boolean on = selected == i;
            TextView segment = Ui.text(a, labels[i], 13.5f,
                on ? Color.WHITE : a.palette.text, true);
            segment.setGravity(Gravity.CENTER);
            segment.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            segment.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
                Ui.dp(a, 8), Ui.dp(a, 6));
            segment.setBackground(Ui.solid(a,
                on ? Ui.ACCENT_DEEP : a.palette.chip, 999));
            segment.setContentDescription(labels[i]
                + (on ? ", selected" : ""));
            Ui.ripple(segment, a.palette, 999);
            Ui.pressable(segment);
            segment.setOnClickListener(v -> {
                a.hapticTick(v);
                pick.accept(chosen);
            });
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(a, 6);
            segment.setLayoutParams(lp);
            row.addView(segment);
        }
        return row;
    }

    private static View qualitySlider(MainActivity a,
            State state, int quality,
            java.util.function.IntConsumer set) {
        LinearLayout box = Ui.column(a);
        TextView label = Ui.text(a, "Quality " + quality,
            13, a.palette.text, true);
        box.addView(label);
        SeekBar bar = new SeekBar(a);
        Ui.styleSeekBar(bar, a.palette);
        bar.setMax(60);
        bar.setProgress(Math.max(0,
            Math.min(60, quality - 40)));
        bar.setContentDescription("Quality");
        bar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        bar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(
                        SeekBar s, int progress,
                        boolean fromUser) {
                    if (fromUser) {
                        label.setText(
                            "Quality " + (40 + progress));
                    }
                }
                @Override public void onStartTrackingTouch(
                        SeekBar s) {}
                @Override public void onStopTrackingTouch(
                        SeekBar s) {
                    set.accept(40 + s.getProgress());
                }
            });
        box.addView(bar);
        return box;
    }

    private static View formatChips(MainActivity a,
            State state, boolean includeAuto, int selected,
            java.util.function.IntConsumer pick) {
        LinearLayout row = Ui.row(a);
        int[] formats = includeAuto
            ? new int[]{Logic.IMAGE_AUTO, Logic.IMAGE_JPEG,
                Logic.IMAGE_WEBP, Logic.IMAGE_PNG,
                Logic.IMAGE_AVIF}
            : new int[]{Logic.IMAGE_JPEG, Logic.IMAGE_WEBP,
                Logic.IMAGE_PNG, Logic.IMAGE_AVIF};
        for (int format : formats) {
            boolean avifOff = format == Logic.IMAGE_AVIF
                && !ImageEngine.avifAvailable();
            row.addView(Ui.chip(a, a.palette,
                Logic.imageFormatName(format),
                selected == format, v -> {
                    if (avifOff) {
                        a.toast(Logic
                            .imageAvifUnavailableNote(
                                android.os.Build.VERSION
                                    .SDK_INT));
                        return;
                    }
                    pick.accept(format);
                }));
        }
        return Screens.flowOf(a, row);
    }

    private static View compressCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(segmentRow(a,
            new String[]{"Quality", "Target size"},
            state.targetMode ? 1 : 0, chosen -> {
                state.targetMode = chosen == 1;
                changed(a, state);
            }));
        card.addView(Ui.spacer(a, 12));
        if (!state.targetMode) {
            for (int i = 0; i < 3; i++) {
                final int preset = i;
                int[] plan = Logic.imagePresetPlan(i);
                boolean on = state.preset == i;
                LinearLayout row = Ui.column(a);
                row.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                    Ui.dp(a, 14), Ui.dp(a, 12));
                row.setBackground(on
                    ? Ui.gradient(a, 16)
                    : Ui.solid(a, a.palette.chip, 16));
                row.addView(Ui.text(a,
                    Logic.IMAGE_PRESET_NAMES[i], 14.5f,
                    on ? Color.WHITE : a.palette.text,
                    true));
                row.addView(Ui.text(a,
                    "Quality " + plan[0] + " · "
                        + (plan[1] > 0
                            ? "Up to " + plan[1] + " px"
                            : "Original size"),
                    12.5f,
                    on ? Color.WHITE : a.palette.muted,
                    false));
                row.setContentDescription(
                    Logic.IMAGE_PRESET_NAMES[i]
                        + (on ? ", selected" : ""));
                Ui.ripple(row, a.palette, 16);
                Ui.pressable(row);
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    state.preset = preset;
                    state.quality = plan[0];
                    state.maxEdge = plan[1];
                    changed(a, state);
                });
                card.addView(row);
                card.addView(Ui.spacer(a, 8));
            }
            card.addView(Ui.sectionLabel(a, a.palette,
                "Format"));
            card.addView(formatChips(a, state, true,
                state.format, format -> {
                    state.format = format;
                    changed(a, state);
                }));
            card.addView(qualitySlider(a, state,
                state.quality, quality -> {
                    state.quality = quality;
                    state.preset = Logic.imagePresetFor(
                        quality, state.maxEdge);
                    changed(a, state);
                }));
            card.addView(Ui.sectionLabel(a, a.palette,
                "Max size"));
            LinearLayout edgeRow = Ui.row(a);
            for (int edge : new int[]{0, 2560, 1920, 1280}) {
                edgeRow.addView(Ui.chip(a, a.palette,
                    edge == 0 ? "Original" : edge + " px",
                    state.maxEdge == edge, v -> {
                        state.maxEdge = edge;
                        state.preset = Logic.imagePresetFor(
                            state.quality, edge);
                        changed(a, state);
                    }));
            }
            card.addView(Screens.flowOf(a, edgeRow));
        } else {
            card.addView(Ui.text(a,
                state.items.size() > 1
                    ? "Target size (each file). Never "
                        + "above the target."
                    : "Target size. Never above the "
                        + "target.",
                13, a.palette.muted, false));
            card.addView(Ui.spacer(a, 10));
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            EditText input = Screens.smallInput(a,
                state.targetText, "Size");
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                    1f));
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence s, int start, int count,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence s, int start, int before,
                        int count) {}
                @Override public void afterTextChanged(
                        Editable s) {
                    state.targetText =
                        s == null ? "" : s.toString();
                }
            });
            row.addView(input);
            row.addView(Ui.hSpacer(a, 10));
            LinearLayout unit = Ui.row(a);
            unit.setLayoutParams(new LinearLayout
                .LayoutParams(Ui.dp(a, 150),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            unit.addView(segmentRow(a,
                new String[]{"KB", "MB"},
                state.targetMb ? 1 : 0, chosen -> {
                    state.targetMb = chosen == 1;
                    changed(a, state);
                }));
            row.addView(unit);
            card.addView(row);
            card.addView(Ui.spacer(a, 10));
            card.addView(Ui.sectionLabel(a, a.palette,
                "Format"));
            card.addView(formatChips(a, state, true,
                state.format, format -> {
                    state.format = format;
                    changed(a, state);
                }));
            card.addView(Ui.spacer(a, 6));
            card.addView(Ui.text(a,
                "The real file is measured. If even the "
                    + "smallest plan is over, nothing is "
                    + "saved and the smallest size is "
                    + "stated.",
                12.5f, a.palette.muted, false));
        }
        Item item = focusedItem(state);
        if (item != null && item.info != null
                && state.items.size() == 1
                && estimateFor(state, item) >= item.bytes
                && item.bytes > 0
                && targetBytes(state) <= 0) {
            card.addView(Ui.spacer(a, 10));
            card.addView(Ui.text(a,
                "This image is already "
                    + Logic.formatBytes(item.bytes)
                    + ". Compressing may not make it "
                    + "smaller; a bigger file is never "
                    + "saved.",
                12.5f, Ui.accentText(a.palette), true));
            card.addView(Ui.spacer(a, 8));
            LinearLayout row = Ui.row(a);
            TextView share = Ui.tonalButton(a, a.palette,
                "Share unchanged", v -> shareUri(a, item.uri,
                    item.info.mime));
            share.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                    1f));
            row.addView(share);
            row.addView(Ui.hSpacer(a, 10));
            TextView copy = Ui.tonalButton(a, a.palette,
                "Save a copy", v -> saveCopy(a, item));
            copy.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                    1f));
            row.addView(copy);
            card.addView(row);
        }
        return card;
    }

    private static void shareUri(MainActivity a, Uri uri,
            String mime) {
        try {
            android.content.Intent intent =
                new android.content.Intent(
                    android.content.Intent.ACTION_SEND);
            intent.setType(mime == null || mime.isEmpty()
                ? "image/*" : mime);
            intent.putExtra(
                android.content.Intent.EXTRA_STREAM, uri);
            intent.addFlags(android.content.Intent
                .FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(android.content.Intent
                .createChooser(intent, "Share"));
        } catch (Exception e) {
            a.toast("No app found to share with.");
        }
    }

    private static void saveCopy(MainActivity a, Item item) {
        a.executor.execute(() -> {
            try {
                java.io.File tmp = new java.io.File(
                    a.getCacheDir(),
                    "copy_" + System.nanoTime());
                try (java.io.InputStream in = a
                        .getContentResolver()
                        .openInputStream(item.uri);
                     java.io.OutputStream out =
                        new java.io.FileOutputStream(tmp)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while (in != null
                            && (n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                String mime = item.info != null
                        && !item.info.mime.isEmpty()
                    ? item.info.mime : "image/jpeg";
                SaveVerify.Saved saved = SaveVerify
                    .saveImageVariant(a, tmp, item.name,
                        mime);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                a.main.post(() -> a.toast(saved.verified
                    ? "Copy saved to Pictures/ZyroCompress."
                    : "Could not save a copy."));
            } catch (Exception e) {
                a.main.post(() ->
                    a.toast("Could not save a copy."));
            }
        });
    }

    private static View resizeCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        Item item = focusedItem(state);
        card.addView(Ui.sectionLabel(a, a.palette,
            "Longest side"));
        LinearLayout edgeRow = Ui.row(a);
        for (int edge : new int[]{2560, 1920, 1280, 720}) {
            boolean on = state.resizePercent == 0
                && state.customW.isEmpty()
                && state.customH.isEmpty()
                && state.resizeEdge == edge;
            String label = edge + " px";
            if (item != null && item.info != null
                    && item.info.readable) {
                int[] size = Logic.imageLongEdgeSize(
                    item.info.width, item.info.height, edge);
                label += " · " + size[0] + "x" + size[1];
            }
            edgeRow.addView(Ui.chip(a, a.palette, label, on,
                v -> {
                    state.resizeEdge = edge;
                    state.resizePercent = 0;
                    state.customW = "";
                    state.customH = "";
                    changed(a, state);
                }));
        }
        card.addView(Screens.flowOf(a, edgeRow));
        card.addView(Ui.sectionLabel(a, a.palette,
            "Percent"));
        LinearLayout pctRow = Ui.row(a);
        for (int pct : new int[]{75, 50, 25}) {
            pctRow.addView(Ui.chip(a, a.palette, pct + "%",
                state.resizePercent == pct
                    && state.customW.isEmpty()
                    && state.customH.isEmpty(),
                v -> {
                    state.resizePercent = pct;
                    state.customW = "";
                    state.customH = "";
                    changed(a, state);
                }));
        }
        card.addView(Screens.flowOf(a, pctRow));
        if (state.items.size() > 1) {
            card.addView(Ui.text(a,
                "The same size rule applies to each file; "
                    + "each row shows its own result size.",
                12.5f, a.palette.muted, false));
            card.addView(Ui.spacer(a, 8));
        }
        card.addView(Ui.sectionLabel(a, a.palette,
            "Custom size"));
        LinearLayout customRow = Ui.row(a);
        customRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText widthInput = Screens.smallInput(a,
            state.customW, "Width");
        widthInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        widthInput.setLayoutParams(new LinearLayout
            .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        EditText heightInput = Screens.smallInput(a,
            state.customH, "Height");
        heightInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        heightInput.setLayoutParams(new LinearLayout
            .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        widthInput.addTextChangedListener(
            simpleWatcher(text -> state.customW = text));
        heightInput.addTextChangedListener(
            simpleWatcher(text -> state.customH = text));
        customRow.addView(widthInput);
        customRow.addView(Ui.text(a, "  x  ", 14,
            a.palette.muted, true));
        customRow.addView(heightInput);
        card.addView(customRow);
        card.addView(Ui.spacer(a, 8));
        card.addView(segmentRow(a,
            new String[]{"Lock shape: On",
                "Lock shape: Off"},
            state.lockShape ? 0 : 1, chosen -> {
                state.lockShape = chosen == 0;
                changed(a, state);
            }));
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a,
            "Resize never upscales: a bigger size would "
                + "not add detail.",
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        card.addView(Ui.sectionLabel(a, a.palette,
            "Format"));
        card.addView(formatChips(a, state, false,
            state.resizeFormat, format -> {
                state.resizeFormat = format;
                changed(a, state);
            }));
        if (state.resizeFormat != Logic.IMAGE_PNG) {
            card.addView(qualitySlider(a, state,
                state.resizeQuality, quality -> {
                    state.resizeQuality = quality;
                    changed(a, state);
                }));
        } else {
            card.addView(Ui.text(a,
                "PNG is lossless — no quality setting.",
                12.5f, a.palette.muted, false));
        }
        return card;
    }

    private static TextWatcher simpleWatcher(
            java.util.function.Consumer<String> set) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence s, int start, int count,
                    int after) {}
            @Override public void onTextChanged(
                    CharSequence s, int start, int before,
                    int count) {}
            @Override public void afterTextChanged(
                    Editable s) {
                set.accept(s == null ? "" : s.toString());
            }
        };
    }

    private static View convertCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        int[] formats = {Logic.IMAGE_JPEG, Logic.IMAGE_PNG,
            Logic.IMAGE_WEBP, Logic.IMAGE_AVIF};
        for (int format : formats) {
            boolean on = state.convertFormat == format;
            boolean avifOff = format == Logic.IMAGE_AVIF
                && !ImageEngine.avifAvailable();
            LinearLayout row = Ui.column(a);
            row.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                Ui.dp(a, 14), Ui.dp(a, 12));
            row.setBackground(on && !avifOff
                ? Ui.gradient(a, 16)
                : Ui.solid(a, a.palette.chip, 16));
            row.addView(Ui.text(a,
                Logic.imageFormatName(format)
                    + (avifOff
                        ? " — Not available on this phone"
                        : ""),
                14.5f,
                on && !avifOff ? Color.WHITE
                    : avifOff ? a.palette.muted
                    : a.palette.text,
                true));
            row.addView(Ui.text(a,
                avifOff ? Logic.imageAvifUnavailableNote(
                        android.os.Build.VERSION.SDK_INT)
                    : Logic.imageFormatSub(format),
                12.5f,
                on && !avifOff ? Color.WHITE
                    : a.palette.muted,
                false));
            row.setContentDescription(
                Logic.imageFormatName(format)
                    + (on ? ", selected" : "")
                    + (avifOff ? ", not available" : ""));
            if (!avifOff) {
                Ui.ripple(row, a.palette, 16);
                Ui.pressable(row);
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    state.convertFormat = format;
                    changed(a, state);
                });
            }
            card.addView(row);
            card.addView(Ui.spacer(a, 8));
        }
        if (state.convertFormat == Logic.IMAGE_WEBP) {
            card.addView(segmentRow(a,
                new String[]{"Lossy", "Lossless"},
                state.lossless ? 1 : 0, chosen -> {
                    state.lossless = chosen == 1;
                    changed(a, state);
                }));
            card.addView(Ui.spacer(a, 8));
        }
        if (state.convertFormat == Logic.IMAGE_PNG
                || (state.convertFormat == Logic.IMAGE_WEBP
                    && state.lossless)) {
            card.addView(Ui.text(a,
                Logic.imageFormatName(state.convertFormat)
                    + " is lossless — no quality setting.",
                12.5f, a.palette.muted, false));
        } else {
            card.addView(qualitySlider(a, state,
                state.convertQuality, quality -> {
                    state.convertQuality = quality;
                    changed(a, state);
                }));
        }
        return card;
    }

    // ------------------------------------------------ shared cards

    private static boolean needsBackgroundCard(State state) {
        boolean anyAlpha = false;
        for (Item item : state.items) {
            if (item.info != null && item.info.hasAlpha) {
                anyAlpha = true;
                break;
            }
        }
        if (!anyAlpha) return false;
        int format = tabFormat(state, focusedItem(state));
        return format == Logic.IMAGE_JPEG
            || format == Logic.IMAGE_AVIF;
    }

    private static View backgroundCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Transparent areas", 14.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 4));
        int alphaCount = 0;
        for (Item item : state.items) {
            if (item.info != null && item.info.hasAlpha) {
                alphaCount++;
            }
        }
        card.addView(Ui.text(a,
            Logic.imageFormatName(
                tabFormat(state, focusedItem(state)))
                + " cannot keep transparency. Choose the "
                + "colour behind the image."
                + (state.items.size() > 1
                    ? " " + alphaCount + " of "
                        + state.items.size()
                        + " images have transparent areas."
                    : ""),
            12.5f, a.palette.muted, false));
        card.addView(Ui.spacer(a, 10));
        LinearLayout row = Ui.row(a);
        for (int i = 0; i < Logic.IMAGE_BG_NAMES.length;
                i++) {
            final int bg = i;
            TextView swatch = Ui.text(a,
                Logic.IMAGE_BG_NAMES[i], 12,
                i == 0 || i == 3 ? Color.BLACK : Color.WHITE,
                true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            android.graphics.drawable.GradientDrawable bgd =
                Ui.solid(a, Logic.IMAGE_BG_COLORS[i], 14);
            if (state.bg == i) {
                bgd.setStroke(Ui.dp(a, 3), Ui.ACCENT);
            }
            swatch.setBackground(bgd);
            swatch.setContentDescription("Background "
                + Logic.IMAGE_BG_NAMES[i]
                + (state.bg == i ? ", selected" : ""));
            Ui.ripple(swatch, a.palette, 14);
            Ui.pressable(swatch);
            swatch.setOnClickListener(v -> {
                a.hapticTick(v);
                state.bg = bg;
                changed(a, state);
            });
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(a, 8);
            swatch.setLayoutParams(lp);
            row.addView(swatch);
        }
        card.addView(row);
        card.addView(Ui.spacer(a, 6));
        card.addView(Ui.text(a,
            "Background: " + Logic.IMAGE_BG_NAMES[state.bg],
            12.5f, a.palette.text, true));
        return card;
    }

    private static View exifCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Photo details", 14.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 10));
        card.addView(segmentRow(a,
            new String[]{"Keep details", "Remove location",
                "Remove all details"},
            state.exifPolicy, chosen -> {
                state.exifPolicy = chosen;
                changed(a, state);
            }));
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a,
            Logic.imageExifPolicyNote(state.exifPolicy),
            12.5f, a.palette.muted, false));
        int located = 0;
        int read = 0;
        for (Item item : state.items) {
            if (item.info != null) {
                read++;
                if (item.info.hasLocation) located++;
            }
        }
        if (read > 0) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                located > 0
                    ? "Location found in " + located
                        + " of " + state.items.size()
                        + " images."
                    : "No location found in these images.",
                12.5f, Ui.accentText(a.palette), true));
        }
        int format = tabFormat(state, focusedItem(state));
        if (format == Logic.IMAGE_AVIF
                && state.exifPolicy
                    == Logic.IMAGE_EXIF_KEEP) {
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "AVIF is saved without photo details; "
                    + "location is not in the new file.",
                12.5f, a.palette.muted, false));
        }
        return card;
    }

    private static View planCard(MainActivity a,
            State state) {
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Plan", 14.5f,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 4));
        long inputTotal = 0;
        long estimateTotal = 0;
        int ready = 0;
        int unreadable = 0;
        for (Item item : state.items) {
            if (item.info == null) continue;
            if (!item.info.readable) {
                unreadable++;
                continue;
            }
            ready++;
            inputTotal += item.bytes;
            long estimate = estimateFor(state, item);
            if (estimate > 0) estimateTotal += estimate;
        }
        Item focused = focusedItem(state);
        if (state.items.size() == 1 && focused != null
                && state.previewBytes > 0) {
            card.addView(Ui.text(a,
                Logic.imageExactSizeLine(focused.bytes,
                    state.previewBytes)
                    + " (preview measured, saved file is "
                    + "measured again)",
                12.5f, a.palette.muted, false));
        } else if (ready > 0) {
            StringBuilder line = new StringBuilder();
            line.append("About ")
                .append(Logic.formatBytes(estimateTotal))
                .append(" total estimated");
            if (inputTotal > estimateTotal) {
                line.append(" · Saves about ")
                    .append(Logic.formatBytes(
                        inputTotal - estimateTotal))
                    .append(" (")
                    .append(Logic.savedPercent(inputTotal,
                        estimateTotal)).append("%)");
            } else if (estimateTotal > inputTotal) {
                line.append(" · About ")
                    .append(Logic.formatBytes(
                        estimateTotal - inputTotal))
                    .append(" bigger than the originals");
            }
            if (unreadable > 0) {
                line.append(" · ").append(unreadable)
                    .append(" unreadable, skipped");
            }
            card.addView(Ui.text(a, line.toString(), 12.5f,
                a.palette.muted, false));
        } else {
            card.addView(Ui.text(a,
                "Sizes appear after reading the images.",
                12.5f, a.palette.muted, false));
        }
        card.addView(Ui.spacer(a, 4));
        card.addView(Ui.text(a,
            "Saved upright in Pictures/ZyroCompress. "
                + "Original untouched.",
            12.5f, a.palette.muted, false));
        return card;
    }

    // ------------------------------------------------ compare

    private static void compareTab(MainActivity a,
            State state, LinearLayout col) {
        col.addView(compareSlot(a, state, true));
        col.addView(Ui.spacer(a, 12));
        col.addView(compareSlot(a, state, false));
        col.addView(Ui.spacer(a, 14));
        ImageEngine.Info infoA = state.compareA == null
            ? null : state.compareInfo.get(
                state.compareA.toString());
        ImageEngine.Info infoB = state.compareB == null
            ? null : state.compareInfo.get(
                state.compareB.toString());
        if (state.compareA != null
                && state.compareB != null) {
            LinearLayout card = Ui.card(a, a.palette);
            Screens.WipeView wipe = new Screens.WipeView(a);
            wipe.setFitMode(true);
            int screenDp = Math.round(a.getResources()
                .getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics()
                    .density);
            int avail = screenDp - Ui.SPACE_PAGE * 2 - 28;
            int w = infoA != null ? infoA.width : 0;
            int h = infoA != null ? infoA.height : 0;
            int[] box = Logic.compareBoxDp(avail, w, h);
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                    Ui.dp(a, box[0]), Ui.dp(a, box[1]));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            wipe.setLayoutParams(lp);
            wipe.setLabels(
                "A · " + (infoA != null
                    ? Logic.formatBytes(infoA.bytes) : "…"),
                "B · " + (infoB != null
                    ? Logic.formatBytes(infoB.bytes) : "…"));
            wipe.setCompareMode(state.compareMode,
                state.compareWipe, state.compareToggleSide);
            wipe.setZoomPan(state.compareZoom,
                state.comparePanX, state.comparePanY);
            card.addView(wipe);
            // Step 25: modes + synced zoom controls. Mode,
            // zoom, pan, wipe and toggle side are retained
            // in state; switching never reloads the images.
            LinearLayout modeRow = new LinearLayout(a);
            modeRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int m = 0; m < Logic.COMPARE_MODE_NAMES.length;
                    m++) {
                final int mode = m;
                TextView chip = Ui.chip(a, a.palette,
                    Logic.COMPARE_MODE_NAMES[m],
                    state.compareMode == m, v -> {
                        state.compareMode = mode;
                        state.compareWipe = wipe.wipeFraction();
                        state.compareToggleSide =
                            wipe.toggleSide();
                        state.compareZoom = wipe.zoom();
                        state.comparePanX = wipe.panX();
                        state.comparePanY = wipe.panY();
                        rebuild(a, state);
                    });
                chip.setMinHeight(Ui.dp(a, 48));
                LinearLayout.LayoutParams cp =
                    new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f);
                if (m > 0) cp.leftMargin = Ui.dp(a, 8);
                chip.setLayoutParams(cp);
                modeRow.addView(chip);
            }
            card.addView(Ui.spacer(a, 10));
            card.addView(modeRow);
            if (state.compareMode == Logic.COMPARE_MODE_WIPE) {
                LinearLayout wipeRow = new LinearLayout(a);
                wipeRow.setOrientation(
                    LinearLayout.HORIZONTAL);
                wipeRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView wipeLabel = Ui.text(a, "Wipe", 13,
                    a.palette.text, true);
                wipeLabel.setMinWidth(Ui.dp(a, 48));
                wipeRow.addView(wipeLabel);
                android.widget.SeekBar wipeBar =
                    new android.widget.SeekBar(a);
                wipeBar.setMax(100);
                wipeBar.setProgress(Math.round(
                    state.compareWipe * 100f));
                wipeBar.setMinHeight(Ui.dp(a, 48));
                wipeBar.setContentDescription(
                    "Wipe position percent");
                wipeBar.setOnSeekBarChangeListener(
                    new android.widget.SeekBar
                        .OnSeekBarChangeListener() {
                        @Override public void onProgressChanged(
                                android.widget.SeekBar bar,
                                int progress, boolean fromUser) {
                            if (!fromUser) return;
                            state.compareWipe = progress / 100f;
                            wipe.setCompareMode(
                                state.compareMode,
                                state.compareWipe,
                                state.compareToggleSide);
                        }
                        @Override public void onStartTrackingTouch(
                                android.widget.SeekBar bar) { }
                        @Override public void onStopTrackingTouch(
                                android.widget.SeekBar bar) { }
                    });
                wipeRow.addView(wipeBar,
                    new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f));
                card.addView(wipeRow);
            }
            if (state.compareMode
                    == Logic.COMPARE_MODE_TOGGLE) {
                TextView toggleBtn = Ui.chip(a, a.palette,
                    "Showing "
                        + (state.compareToggleSide == 0
                            ? "A" : "B") + " · Show "
                        + (state.compareToggleSide == 0
                            ? "B" : "A"),
                    false, v -> {
                        state.compareToggleSide =
                            Logic.compareToggleSide(
                                state.compareToggleSide);
                        rebuild(a, state);
                    });
                toggleBtn.setMinHeight(Ui.dp(a, 48));
                card.addView(Ui.spacer(a, 8));
                card.addView(toggleBtn);
            }
            LinearLayout zoomRow = new LinearLayout(a);
            zoomRow.setOrientation(LinearLayout.HORIZONTAL);
            zoomRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView zoomOut = Ui.chip(a, a.palette, "Zoom −",
                false, v -> {
                    state.compareZoom = Logic.clampCompareZoom(
                        wipe.zoom() / 1.25f);
                    wipe.setZoomPan(state.compareZoom,
                        wipe.panX(), wipe.panY());
                    state.comparePanX = wipe.panX();
                    state.comparePanY = wipe.panY();
                    rebuild(a, state);
                });
            zoomOut.setMinHeight(Ui.dp(a, 48));
            TextView zoomLabel = Ui.text(a,
                Logic.compareZoomLabel(state.compareZoom), 13,
                a.palette.text, true);
            zoomLabel.setGravity(Gravity.CENTER);
            zoomLabel.setMinWidth(Ui.dp(a, 64));
            TextView zoomIn = Ui.chip(a, a.palette, "Zoom +",
                false, v -> {
                    state.compareZoom = Logic.clampCompareZoom(
                        wipe.zoom() * 1.25f);
                    wipe.setZoomPan(state.compareZoom,
                        wipe.panX(), wipe.panY());
                    state.comparePanX = wipe.panX();
                    state.comparePanY = wipe.panY();
                    rebuild(a, state);
                });
            zoomIn.setMinHeight(Ui.dp(a, 48));
            TextView zoomReset = Ui.chip(a, a.palette, "Reset",
                false, v -> {
                    state.compareZoom = 1f;
                    state.comparePanX = 0f;
                    state.comparePanY = 0f;
                    rebuild(a, state);
                });
            zoomReset.setMinHeight(Ui.dp(a, 48));
            zoomRow.addView(zoomOut);
            zoomRow.addView(zoomLabel);
            zoomRow.addView(zoomIn);
            zoomRow.addView(Ui.spacer(a, 8));
            zoomRow.addView(zoomReset);
            card.addView(Ui.spacer(a, 8));
            card.addView(zoomRow);
            card.addView(Ui.spacer(a, 4));
            card.addView(Ui.text(a,
                "Pinch zooms both images together. Drag to "
                    + "move. Double tap resets.",
                12.5f, a.palette.muted, false));
            wipe.onZoomChanged = () -> {
                state.compareZoom = wipe.zoom();
                state.comparePanX = wipe.panX();
                state.comparePanY = wipe.panY();
                zoomLabel.setText(
                    Logic.compareZoomLabel(state.compareZoom));
            };
            wipe.onToggleSide = () -> {
                state.compareToggleSide = wipe.toggleSide();
                rebuild(a, state);
            };
            a.thumbExecutor.execute(() -> {
                Bitmap bmpA = decodeCompare(a, state.compareA,
                    infoA);
                Bitmap bmpB = decodeCompare(a, state.compareB,
                    infoB);
                a.main.post(() -> wipe.setFrames(bmpA, bmpB));
            });
            card.addView(Ui.spacer(a, 8));
            card.addView(Ui.text(a,
                compareDiffLine(infoA, infoB), 13,
                a.palette.text, true));
            if ((infoA != null && infoA.animated)
                    || (infoB != null && infoB.animated)) {
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    "Animated image shown as its first "
                        + "frame.",
                    12.5f, a.palette.muted, false));
            }
            col.addView(card);
        } else {
            col.addView(Ui.text(a,
                "Pick two images to compare them side by "
                    + "side, with the wipe, or by toggling.",
                13, a.palette.muted, false));
        }
    }

    private static Bitmap decodeCompare(MainActivity a,
            Uri uri, ImageEngine.Info info) {
        try {
            ImageEngine engine = new ImageEngine(a);
            ImageEngine.Info real = info != null ? info
                : engine.probeInfo(uri, "image", 0);
            return engine.decodeUpright(uri, 1440, real);
        } catch (Exception e) {
            return null;
        }
    }

    private static String compareDiffLine(
            ImageEngine.Info infoA, ImageEngine.Info infoB) {
        if (infoA == null || infoB == null
                || infoA.bytes <= 0 || infoB.bytes <= 0) {
            return "Reading sizes…";
        }
        if (infoA.bytes == infoB.bytes) {
            return "A and B are the same size ("
                + Logic.formatBytes(infoA.bytes) + ").";
        }
        boolean bSmaller = infoB.bytes < infoA.bytes;
        long diff = Math.abs(infoA.bytes - infoB.bytes);
        int pct = Logic.savedPercent(
            Math.max(infoA.bytes, infoB.bytes),
            Math.min(infoA.bytes, infoB.bytes));
        return (bSmaller ? "B" : "A") + " is "
            + Logic.formatBytes(diff) + " smaller ("
            + pct + "%).";
    }

    private static View compareSlot(MainActivity a,
            State state, boolean first) {
        LinearLayout card = Ui.card(a, a.palette);
        Uri uri = first ? state.compareA : state.compareB;
        ImageEngine.Info info = uri == null ? null
            : state.compareInfo.get(uri.toString());
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (uri != null) {
            row.addView(a.thumbView(uri, 64, 64, "",
                "image"));
            row.addView(Ui.hSpacer(a, 12));
        }
        LinearLayout texts = Ui.column(a);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(Ui.text(a, first ? "Image A"
            : "Image B", 14.5f, a.palette.text, true));
        texts.addView(Ui.text(a,
            uri == null ? "No image picked yet."
                : info == null ? "Reading…"
                : Logic.formatBytes(info.bytes) + " · "
                    + info.width + "x" + info.height
                    + (info.mime.isEmpty() ? ""
                        : " · " + info.mime
                            .replace("image/", "")
                            .toUpperCase(
                                java.util.Locale.US)),
            12.5f, a.palette.muted, false));
        row.addView(texts);
        card.addView(row);
        card.addView(Ui.spacer(a, 10));
        LinearLayout buttons = Ui.row(a);
        TextView pick = Ui.tonalButton(a, a.palette,
            uri == null
                ? (first ? "Pick first image"
                    : "Pick second image")
                : "Change",
            v -> a.pickImage(picked -> {
                if (first) state.compareA = picked;
                else state.compareB = picked;
                probeCompare(a, state, picked);
                rebuild(a, state);
            }));
        pick.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        buttons.addView(pick);
        if (uri != null) {
            buttons.addView(Ui.hSpacer(a, 10));
            TextView remove = Ui.tonalButton(a, a.palette,
                "Remove", v -> {
                    if (first) state.compareA = null;
                    else state.compareB = null;
                    rebuild(a, state);
                });
            remove.setLayoutParams(new LinearLayout
                .LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN),
                    1f));
            buttons.addView(remove);
        }
        card.addView(buttons);
        return card;
    }

    // ------------------------------------------------ action

    private static String blockedReason(MainActivity a,
            State state) {
        if (state.tab == Logic.IMAGE_COMPARE) return null;
        if (state.items.isEmpty()) return "Add images first";
        boolean anyReading = false;
        int ready = 0;
        for (Item item : state.items) {
            if (item.info == null) anyReading = true;
            else if (item.info.readable) ready++;
        }
        if (anyReading) return "Reading images…";
        if (ready == 0) {
            return "Remove the unreadable image first";
        }
        if (state.tab == Logic.IMAGE_COMPRESS
                && state.targetMode
                && targetBytes(state) <= 0) {
            return "Type a target size first";
        }
        int format = tabFormat(state, focusedItem(state));
        if (format == Logic.IMAGE_AVIF
                && !ImageEngine.avifAvailable()) {
            return Logic.imageAvifUnavailableNote(
                android.os.Build.VERSION.SDK_INT);
        }
        try {
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            long expected = 0;
            for (Item item : state.items) {
                long estimate = estimateFor(state, item);
                if (estimate > 0) expected += estimate;
            }
            if (expected > 0
                    && !Logic.hasFreeSpace(free, expected)) {
                return "Not enough free space. Free up "
                    + "about " + Logic.formatBytes(expected)
                    + " and try again.";
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static View bottomBar(MainActivity a,
            State state) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(
            Ui.floatingBarSurface(a, a.palette));
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
            Ui.dp(a, 16), Ui.dp(a, 10));
        String reason = blockedReason(a, state);
        String summary;
        if (state.tab == Logic.IMAGE_COMPARE) {
            ImageEngine.Info infoA = state.compareA == null
                ? null : state.compareInfo.get(
                    state.compareA.toString());
            ImageEngine.Info infoB = state.compareB == null
                ? null : state.compareInfo.get(
                    state.compareB.toString());
            summary = infoA != null && infoB != null
                ? "A " + Logic.formatBytes(infoA.bytes)
                    + " · B "
                    + Logic.formatBytes(infoB.bytes)
                    + " · " + compareDiffLine(infoA, infoB)
                : "Compare two images";
        } else {
            long estimateTotal = 0;
            for (Item item : state.items) {
                long estimate = estimateFor(state, item);
                if (estimate > 0) estimateTotal += estimate;
            }
            summary = Logic.IMAGE_TAB_NAMES[state.tab]
                + " · " + state.items.size()
                + (state.items.size() == 1
                    ? " image" : " images")
                + (estimateTotal > 0
                    ? " · About "
                        + Logic.formatBytes(estimateTotal)
                    : "")
                + (reason != null ? " · " + reason : "");
        }
        TextView summaryView = Ui.text(a, summary, 13,
            reason != null ? Ui.ERROR : a.palette.muted,
            false);
        summaryView.setMaxLines(2);
        summaryView.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        summaryView.setLayoutParams(new LinearLayout
            .LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(summaryView);
        if (state.tab == Logic.IMAGE_COMPARE) {
            return bar;
        }
        bar.addView(Ui.hSpacer(a, 10));
        String label = ctaLabel(a, state);
        TextView button = Ui.text(a, label, 15.5f,
            Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Ui.dp(a, 52));
        button.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);
        button.setBackground(Ui.solid(a,
            reason == null ? Ui.ACCENT_DEEP : a.palette.muted,
            999));
        Ui.ripple(button, a.palette, 999);
        button.setContentDescription(
            reason == null ? label : reason);
        button.setOnClickListener(v -> {
            if (reason != null) {
                a.toast(reason);
                return;
            }
            a.haptic(v);
            runBatch(a, state);
        });
        bar.addView(button);
        return bar;
    }

    private static String ctaLabel(MainActivity a,
            State state) {
        int count = state.items.size();
        String verb;
        switch (state.tab) {
            case Logic.IMAGE_RESIZE:
                verb = "Resize";
                break;
            case Logic.IMAGE_CONVERT:
                verb = "Convert to " + Logic.imageFormatName(
                    state.convertFormat);
                break;
            default:
                verb = "Compress";
                break;
        }
        if (a.jobRunning || state.batchRunning) {
            return "Queue: " + verb;
        }
        return count > 1 ? verb + " " + count + " images"
            : verb;
    }

    /** One queue job per image, same settings; per-file
     *  status on the rows, summary at the end. A single
     *  image goes straight to the result screen. */
    private static void runBatch(MainActivity a,
            State state) {
        List<Item> ready = new ArrayList<>();
        for (Item item : state.items) {
            if (item.info != null && item.info.readable) {
                item.status = "Queued";
                ready.add(item);
            } else if (item.info != null) {
                item.status = "Skipped — could not read";
            }
        }
        if (ready.isEmpty()) return;
        state.doneCount = 0;
        state.skippedCount = state.items.size()
            - ready.size();
        state.failedCount = 0;
        state.batchRunning = true;
        final int total = ready.size();
        for (Item item : ready) {
            int[] size = planSize(state, item);
            a.executeImageJob(item.uri, item.name,
                item.bytes, state.tab,
                state.tab == Logic.IMAGE_COMPRESS
                    ? state.format
                    : tabFormat(state, item),
                state.tab == Logic.IMAGE_CONVERT
                    && state.lossless,
                tabQuality(state),
                state.tab == Logic.IMAGE_COMPRESS
                    ? targetBytes(state) : 0,
                state.tab == Logic.IMAGE_COMPRESS
                    ? state.maxEdge : 0,
                state.tab == Logic.IMAGE_RESIZE
                    ? size[0] : 0,
                state.tab == Logic.IMAGE_RESIZE
                    ? size[1] : 0,
                state.exifPolicy, state.bg,
                Math.max(0, estimateFor(state, item)),
                new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        item.status = "Saved "
                            + Logic.formatBytes(
                                data.outputBytes)
                            + " · verified";
                        state.doneCount++;
                        settle(a, state, total, data);
                    }
                    @Override public void onError(
                            String message) {
                        item.status = message;
                        if (message != null
                                && message.contains(
                                    "already")) {
                            state.skippedCount++;
                        } else {
                            state.failedCount++;
                        }
                        settle(a, state, total, null);
                    }
                });
        }
        rebuild(a, state);
    }

    private static void settle(MainActivity a, State state,
            int total, MainActivity.ResultData lastData) {
        int settled = state.doneCount + state.failedCount
            + (state.skippedCount
                - (state.items.size() - total));
        if (settled < total) {
            rebuild(a, state);
            return;
        }
        state.batchRunning = false;
        if (total == 1 && lastData != null
                && state.doneCount == 1) {
            Screens.result(a, lastData);
            return;
        }
        StringBuilder msg = new StringBuilder();
        msg.append(state.doneCount).append(" of ")
            .append(total).append(" images ")
            .append(state.tab == Logic.IMAGE_RESIZE
                ? "resized"
                : state.tab == Logic.IMAGE_CONVERT
                    ? "converted" : "compressed")
            .append(" and verified");
        if (state.skippedCount > 0) {
            msg.append(". ").append(state.skippedCount)
                .append(" skipped");
        }
        if (state.failedCount > 0) {
            msg.append(". ").append(state.failedCount)
                .append(" failed — see the rows");
        }
        msg.append(".");
        a.toast(msg.toString());
        rebuild(a, state);
    }
}
