package com.zyro.compress;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** All screens, built programmatically on the exact v3 ivory ink coral system. */
final class Screens {
    private Screens() {}

    // ------------------------------------------------------------ helpers

    static LinearLayout padded(MainActivity a, LinearLayout col) {
        col.setPadding(Ui.dp(a, Ui.SPACE_PAGE), 0, Ui.dp(a, Ui.SPACE_PAGE),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
        col.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    /**
     * One line, whole label, never ellipsised: the text auto-sizes
     * down to a tested floor on narrow screens instead of clipping
     * into "0 finished..." the way the old Files header did.
     */
    static void fitSingleLine(TextView t, float minSp, float maxSp) {
        t.setSingleLine(true);
        t.setEllipsize(null);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            t.setAutoSizeTextTypeUniformWithConfiguration(
                Math.round(minSp), Math.round(maxSp), 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        } else {
            // Auto-size text is API 26; older Android gets the
            // tested floor size, still one line, never clipped
            // by a larger size than the row can hold.
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                minSp);
        }
    }


    static View editorialHead(MainActivity a, String eyebrow,
                              String headline, String subtitle) {
        // v1.12.2 clean: plain 20sp title only. No coral caps
        // eyebrow, no huge headline, no faltu subtitle anywhere.
        LinearLayout head = Ui.column(a);
        String t = headline == null ? "" : headline.trim();
        if (t.endsWith(".")) t = t.substring(0, t.length() - 1);
        TextView title = Ui.text(a, t, 20, a.palette.text, true);
        title.setSingleLine(true);
        head.addView(title);
        head.addView(Ui.spacer(a, 12));
        return head;
    }

    /** v1.11.0 clean premium: one-line compact head, straight
     *  left-aligned text, no huge two-line headline eating the
     *  screen (user screenshots Smart Scan / Quick Compress). */
    static View compactHead(MainActivity a, String eyebrow,
                            String headline, String subtitle) {
        LinearLayout head = Ui.column(a);
        TextView title = Ui.text(a, headline, 20, a.palette.text, true);
        title.setSingleLine(true);
        title.setEllipsize(null);
        head.addView(title);
        head.addView(Ui.spacer(a, 12));
        return head;
    }

    /** Straight equal chip grid: every chip same width, rows
     *  aligned under each other, never ragged wrap (v1.11.0
     *  clean priority). Empty cells keep the grid straight. */
    static View chipGrid(MainActivity a, LinearLayout row, int cols) {
        java.util.List<View> kids = new java.util.ArrayList<>();
        while (row.getChildCount() > 0) {
            View child = row.getChildAt(0);
            row.removeViewAt(0);
            kids.add(child);
        }
        // v1.14.17: balanced columns, never one orphan cell
        // alone on the last grid line (9 chips: 3+3+3).
        cols = Logic.balancedGridCols(kids.size(), cols);
        LinearLayout grid = Ui.column(a);
        for (int i = 0; i < kids.size(); i += cols) {
            LinearLayout line = Ui.row(a);
            // v1.14.24: last row chips stretch to fill the full
            // width, no empty cell space on the right.
            int inRow = Math.min(cols, kids.size() - i);
            for (int j = 0; j < inRow; j++) {
                View cell = kids.get(i + j);
                if (cell instanceof TextView) {
                    // Grid cells are narrow: slim side padding
                    // so "Smallest" fits whole, never "Smalles".
                    cell.setPadding(Ui.dp(a, 4), 0,
                        Ui.dp(a, 4), 0);
                    fitSingleLine((TextView) cell, 10,
                        Logic.CHIP_TEXT_SP);
                }
                LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                        0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
                if (j > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
                cell.setLayoutParams(lp);
                line.addView(cell);
            }
            grid.addView(line);
            if (i + cols < kids.size()) {
                grid.addView(Ui.spacer(a, 8));
            }
        }
        return grid;
    }

    static View sectionHead(MainActivity a, String title, String action,
                            Runnable click) {
        LinearLayout row = Ui.row(a);
        TextView t = Ui.text(a, title, 17, a.palette.text, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(t);
        if (action != null) {
            TextView act = Ui.text(a, action, 12.5f, Ui.accentText(a.palette), true);
            act.setGravity(Gravity.CENTER);
            act.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            act.setMinWidth(Ui.dp(a, Ui.TOUCH_MIN));
            act.setPadding(Ui.dp(a, 10), Ui.dp(a, 8),
                Ui.dp(a, 2), Ui.dp(a, 8));
            Ui.pressable(act);
            act.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
            row.addView(act);
        }
        return row;
    }

    static void pickBatch(MainActivity a) {
        // Step 05: an unfinished persisted batch resumes here
        // instead of a fresh picker losing it.
        BatchEngine persisted = loadPersistedBatch(a);
        if (!persisted.isEmpty() && persisted.unfinished()) {
            batch(a, new ArrayList<>());
            return;
        }
        a.pickVideos(uris -> new Thread(() -> {
            List<Store.VideoInfo> infos = new ArrayList<>();
            for (Uri uri : uris) {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                if (info != null && info.durationMs > 0) {
                    infos.add(info);
                }
            }
            a.main.post(() -> {
                if (infos.isEmpty()) {
                    a.toast("No readable videos selected.");
                } else {
                    batch(a, infos);
                }
            });
        }).start());
    }

    /** Paint the circular tick in place, calm ink, no orange. */
    static void paintCheckBox(MainActivity a, View box,
                              boolean checked) {
        TextView mark = (TextView) box.getTag();
        mark.setText(checked ? "\u2713" : "");
        mark.setTextColor(checked ? Color.WHITE : a.palette.muted);
        if (checked) {
            mark.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 999)); // white tick contrast
        } else {
            android.graphics.drawable.GradientDrawable empty =
                new android.graphics.drawable.GradientDrawable();
            empty.setShape(
                android.graphics.drawable.GradientDrawable.OVAL);
            empty.setColor(a.palette.dark ? 0x0DFFFFFF : 0x66FFFFFF);
            empty.setStroke(Math.max(2, Ui.dp(a, 2)),
                a.palette.dark ? 0x66FFFFFF : a.palette.cardBorder);
            mark.setBackground(empty);
        }
        box.setSelected(checked);
        CharSequence desc = box.getContentDescription();
        if (desc != null) {
            String base = desc.toString()
                .replace(", selected", "")
                .replace(", not selected", "");
            box.setContentDescription(base
                + (checked ? ", selected" : ", not selected"));
        }
    }

    /** 48dp checkbox with a drawn check, never colour alone. */
    static View checkBox(MainActivity a, boolean checked,
                         String description, Runnable click) {
        FrameLayout box = new FrameLayout(a);
        box.setLayoutParams(Ui.lp(Ui.dp(a, Ui.TOUCH_MIN),
            Ui.dp(a, Ui.TOUCH_MIN)));
        TextView mark = Ui.text(a, "", 12, Color.WHITE, true);
        mark.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
            Ui.dp(a, Logic.CHECK_CIRCLE_DP),
            Ui.dp(a, Logic.CHECK_CIRCLE_DP));
        mlp.gravity = Gravity.CENTER;
        box.addView(mark, mlp);
        box.setTag(mark);
        box.setContentDescription(description);
        paintCheckBox(a, box, checked);
        Ui.ripple(box, a.palette, 999);
        Ui.pressable(box);
        box.setOnClickListener(v -> {
            a.hapticTick(v);
            click.run();
        });
        return box;
    }

    /**
     * Tools under a player, built from the one ToolRegistry
     * (Step 28): every file tool that accepts this media
     * kind, each opening with this exact file. Multi tools
     * (mergers, Batch, Batch Audio, Compare) open seeded
     * with this file and let the user add more, so nothing
     * is missed and nothing opens empty.
     */
    static List<GalleryViewer.ToolItem> playerTools(
            MainActivity a, String kind, Uri uri, String name,
            long sizeBytes, long durationMs) {
        return playerTools(a, kind, uri, name, sizeBytes,
            durationMs, 0);
    }

    /** Step 29: same registry menu, with the real playback
     *  position handed to Video Cutter and GIF. */
    static List<GalleryViewer.ToolItem> playerTools(
            MainActivity a, String kind, Uri uri, String name,
            long sizeBytes, long durationMs, long positionMs) {
        List<GalleryViewer.ToolItem> out = new ArrayList<>();
        for (String[] row : Logic.playerTools(kind)) {
            String id = row[0];
            String label = row[1];
            ToolRegistry.ToolDef def = ToolRegistry.byId(id);
            String icon = def != null ? def.icon : id;
            out.add(new GalleryViewer.ToolItem(icon, label,
                () -> {
                    openPlayerTool(a, kind, id, uri, name,
                        sizeBytes, durationMs, positionMs);
                    return true;
                }));
        }
        return out;
    }

    /** Step 29: Cut from here / GIF from here, seeded with
     *  the exact moment on screen. Video only. */
    static List<GalleryViewer.ToolItem> positionTools(
            MainActivity a, String kind, Uri uri, String name,
            long sizeBytes, long durationMs, long positionMs) {
        List<GalleryViewer.ToolItem> out = new ArrayList<>();
        if (!"video".equals(kind)) return out;
        String at = Logic.formatDuration(positionMs);
        out.add(new GalleryViewer.ToolItem("videoCutter",
            "Cut from here (" + at + ")", () -> {
                openPlayerTool(a, kind, "videoCutter", uri,
                    name, sizeBytes, durationMs, positionMs);
                return true;
            }));
        out.add(new GalleryViewer.ToolItem("gif",
            "Make GIF (" + at + ")", () -> {
                openPlayerTool(a, kind, "gif", uri, name,
                    sizeBytes, durationMs, positionMs);
                return true;
            }));
        return out;
    }

    /** Step 30: Cut from here / Set as ringtone / Fade
     *  this part, seeded with the exact moment playing. */
    static List<GalleryViewer.ToolItem> audioPositionTools(
            MainActivity a, Uri uri, String name,
            long sizeBytes, long durationMs, long positionMs) {
        List<GalleryViewer.ToolItem> out = new ArrayList<>();
        String at = Logic.formatDuration(positionMs);
        out.add(new GalleryViewer.ToolItem("audioCutter",
            "Cut from here (" + at + ")", () -> {
                openPlayerTool(a, "audio", "audioCutter", uri,
                    name, sizeBytes, durationMs, positionMs);
                return true;
            }));
        out.add(new GalleryViewer.ToolItem("ringtone",
            positionMs > 0
                ? "Set as ringtone from here (" + at + ")"
                : "Set as ringtone", () -> {
                openPlayerTool(a, "audio", "ringtone", uri,
                    name, sizeBytes, durationMs, positionMs);
                return true;
            }));
        out.add(new GalleryViewer.ToolItem("fade",
            "Fade this part (" + at + ")", () -> {
                openPlayerTool(a, "audio", "fade", uri,
                    name, sizeBytes, durationMs, positionMs);
                return true;
            }));
        return out;
    }

    /** Step 31: Manager selection -> tool, registry id.
     *  Multi tools receive EVERY selected file (Batch,
     *  Merger, Batch Audio, Compare pair); single tools
     *  receive the first, exactly like the player menu. */
    static void openSelectionTool(MainActivity a, String kind,
            String id, List<Uri> uris, String name,
            long sizeBytes, long durationMs) {
        if (uris == null || uris.isEmpty()) return;
        if (uris.size() > 1) {
            switch (id) {
                case "batch": {
                    a.toast("Opening Batch...");
                    new Thread(() -> {
                        List<Store.VideoInfo> infos =
                            new ArrayList<>();
                        for (Uri u : uris) {
                            Store.VideoInfo info =
                                Store.videoInfo(a, u);
                            if (info != null
                                    && info.durationMs > 0) {
                                infos.add(info);
                            }
                        }
                        a.main.post(() -> {
                            if (infos.isEmpty()) {
                                a.toast("Could not read those "
                                    + "videos.");
                            } else {
                                batch(a, infos);
                            }
                        });
                    }).start();
                    return;
                }
                case "videoMerger":
                    mergeList(a, false,
                        new ArrayList<>(uris));
                    return;
                case "audioMerger":
                    mergeList(a, true,
                        new ArrayList<>(uris));
                    return;
                case "toM4a":
                    AudioConvertScreen.show(a,
                        new ArrayList<>(uris));
                    return;
                case "audioCompress":
                    AudioCompressScreen.show(a,
                        new ArrayList<>(uris));
                    return;
                case "batchAudio":
                    BatchAudioScreen.showSeeded(a,
                        new ArrayList<>(uris));
                    return;
                case "compare":
                    compare(a, uris.get(0), uris.get(1));
                    return;
                case "imageCompare":
                    ImageScreen.showCompare(a, uris.get(0),
                        uris.get(1));
                    return;
                case "image":
                    ImageScreen.show(a,
                        new ArrayList<>(uris),
                        Logic.IMAGE_COMPRESS);
                    return;
                default:
                    break;
            }
        }
        openPlayerTool(a, kind, id, uris.get(0), name,
            sizeBytes, durationMs);
    }

    /** Open one registry tool with this exact file, by id. */
    static void openPlayerTool(MainActivity a,
            String kind, String id, Uri uri, String name,
            long sizeBytes, long durationMs) {
        openPlayerTool(a, kind, id, uri, name, sizeBytes,
            durationMs, 0);
    }

    static void openPlayerTool(MainActivity a,
            String kind, String id, Uri uri, String name,
            long sizeBytes, long durationMs, long positionMs) {
        if ("video".equals(kind)) {
            // Step 29: Output Folder entries carry no duration
            // or dimensions; probe the real file instead of
            // seeding tools with zeros (Trim end was 1s).
            // Step 09 Critic: seeded Player/Manager entries
            // carried zeros for codec/size/fps/HDR/audio, so
            // tools planned from guesses. Always probe the
            // real file first (Step 29 pattern, all tools).
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo probed = Store.videoInfo(a, uri);
                a.main.post(() -> {
                    if (probed == null
                            || probed.durationMs <= 0) {
                        if (durationMs > 0) {
                            openVideoTool(a, id,
                                new Store.VideoInfo(uri, name,
                                    sizeBytes, durationMs,
                                    0, 0, 0), positionMs);
                        } else {
                            a.toast("Could not read that "
                                + "video file.");
                        }
                        return;
                    }
                    openVideoTool(a, id, probed, positionMs);
                });
            });
            return;
        }
        openNonVideoTool(a, kind, id, uri, name, sizeBytes,
            durationMs, positionMs);
    }

    private static void openVideoTool(MainActivity a, String id,
            Store.VideoInfo info, long positionMs) {
        Uri uri = info.uri;
        switch (id) {
                case "compressVideo":
                    CompressVideoScreen.show(a, info); break;
                case "platform":
                    setup(a, info, "Platform"); break;
                case "custom":
                    setup(a, info, "Custom"); break;
                case "batch": {
                    List<Store.VideoInfo> one = new ArrayList<>();
                    one.add(info);
                    batch(a, one);
                    break;
                }
                case "videoCutter":
                    tool(a, info, "Trim", positionMs); break;
                case "videoMerger":
                    openMergeSeeded(a, false, uri); break;
                case "videoSpeed":
                    tool(a, info, "Speed"); break;
                case "codec":
                    tool(a, info, "Convert"); break;
                case "resize":
                    tool(a, info, "Resize"); break;
                case "videoConverter":
                    tool(a, info, "Extract Audio"); break;
                case "batchAudio":
                    openBatchConvertSeeded(a, uri); break;
                case "gif":
                    tool(a, info, "To GIF", positionMs); break;
                case "compare":
                    compare(a, uri, null); break;
            default:
                a.toast("That tool is not for videos.");
                break;
        }
    }

    private static void openNonVideoTool(MainActivity a,
            String kind, String id, Uri uri, String name,
            long sizeBytes, long durationMs, long positionMs) {
        if ("image".equals(kind)) {
            // Step 24: one Image screen, seeded file and
            // the tab the viewer menu named.
            java.util.List<Uri> seeded = new ArrayList<>();
            seeded.add(uri);
            switch (id) {
                case "image":
                    ImageScreen.show(a, seeded,
                        Logic.IMAGE_COMPRESS);
                    break;
                case "resize":
                    ImageScreen.show(a, seeded,
                        Logic.IMAGE_RESIZE);
                    break;
                case "convert":
                    ImageScreen.show(a, seeded,
                        Logic.IMAGE_CONVERT);
                    break;
                case "imageCompare":
                    ImageScreen.showCompare(a, uri, null);
                    break;
                default:
                    a.toast("That tool is not for images.");
                    break;
            }
            return;
        }
        // Audio: merger/fade/cover/ringtone take the file
        // directly; the rest open the audio tool screen.
        switch (id) {
            case "audioMerger":
                openMergeSeeded(a, true, uri); return;
            case "toM4a": {
                List<Uri> seeded = new ArrayList<>();
                seeded.add(uri);
                AudioConvertScreen.show(a, seeded);
                return;
            }
            case "audioCompress": {
                List<Uri> seeded = new ArrayList<>();
                seeded.add(uri);
                AudioCompressScreen.show(a, seeded,
                    positionMs);
                return;
            }
            case "fade": fadeScreen(a, uri, positionMs); return;
            case "cover": coverWithAudio(a, uri); return;
            case "ringtone": setRingtoneFrom(a, uri, positionMs); return;
            default: break;
        }
        a.thumbExecutor.execute(() -> {
            Store.VideoInfo info = Store.videoInfo(a, uri);
            a.main.post(() -> {
                if (info == null || info.durationMs <= 0) {
                    a.toast("Could not read that audio file.");
                    return;
                }
                String toolName;
                switch (id) {
                    case "audioCutter":
                        toolName = "Trim Audio"; break;
                    case "toM4a":
                        toolName = "Convert Audio"; break;
                    case "audioSpeed":
                        toolName = "Audio Speed"; break;
                    case "audioCompress":
                        toolName = "Compress Audio"; break;
                    case "volume":
                        toolName = "Volume"; break;
                    default:
                        a.toast(
                            "That tool is not for audio.");
                        return;
                }
                audioTool(a, info, toolName,
                    "audioCutter".equals(id)
                        || "audioSpeed".equals(id)
                        || "audioCompress".equals(id)
                        || "volume".equals(id)
                        ? positionMs : 0);
            });
        });
    }

    /** Step 24: image compare lives in the Image
     *  screen Compare tab (wipe, exact sizes). */
    static void imageCompare(MainActivity a, Uri first) {
        ImageScreen.showCompare(a, first, null);
    }

    /**
     * Tool chooser for a file shared or opened into Zyro
     * (video, audio or image, Step 28). Tools come from the
     * one ToolRegistry, only the matching kind. Nothing runs
     * until the user picks a tool.
     */
    static void toolChooser(MainActivity a, String kind,
            Uri uri, String name, long sizeBytes,
            long durationMs) {
        if (a.sheetOpen) return;
        List<String[]> tools = new ArrayList<>();
        for (String[] row : Logic.playerTools(kind)) {
            tools.add(row);
        }
        showToolChooser(a, name + " \u00B7 "
                + Logic.formatBytes(sizeBytes), tools,
            id -> openPlayerTool(a, kind, id, uri, name,
                sizeBytes, durationMs));
    }

    /**
     * Chooser for many shared files of one kind: only the
     * multi tools of that kind (registry shareTools). The
     * caller has already checked the list is not empty.
     */
    static void shareChooser(MainActivity a, int kindFlag,
            List<Uri> uris, List<Store.VideoInfo> infos) {
        if (a.sheetOpen) return;
        List<String[]> tools = new ArrayList<>();
        for (ToolRegistry.ToolDef d
                : ToolRegistry.shareTools(kindFlag,
                    uris.size())) {
            tools.add(new String[]{d.id, d.name});
        }
        if (kindFlag == ToolRegistry.IMAGE
                && uris.size() == 2) {
            tools.add(new String[]{"imageCompare", "Compare"});
        }
        String kind = ToolRegistry.kindWord(kindFlag);
        showToolChooser(a, uris.size() + " " + kind
                + " files", tools, id -> {
            switch (id) {
                case "batch":
                    batch(a, infos); break;
                case "videoMerger":
                    mergeList(a, false,
                        new ArrayList<>(uris)); break;
                case "audioMerger":
                    mergeList(a, true,
                        new ArrayList<>(uris)); break;
                case "toM4a":
                    AudioConvertScreen.show(a,
                        new ArrayList<>(uris)); break;
                case "audioCompress":
                    AudioCompressScreen.show(a,
                        new ArrayList<>(uris)); break;
                case "batchAudio":
                    BatchAudioScreen.showSeeded(a,
                        new ArrayList<>(uris)); break;
                case "compare":
                    compare(a, uris.get(0), uris.get(1));
                    break;
                case "imageCompare":
                    ImageScreen.showCompare(a, uris.get(0),
                        uris.get(1));
                    break;
                case "image":
                    ImageScreen.show(a,
                        new ArrayList<>(uris),
                        Logic.IMAGE_COMPRESS);
                    break;
                default:
                    a.toast("That tool cannot take "
                        + "many files.");
                    break;
            }
        });
    }

    private interface ToolPick { void onPick(String id); }

    private static void showToolChooser(MainActivity a,
            String subtitle, List<String[]> tools,
            ToolPick pick) {
        a.sheetOpen = true;
        Dialog dialog = new Dialog(a);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> a.sheetOpen = false);
        LinearLayout card = Ui.card(a, a.palette);
        card.setBackground(Ui.sheetSurface(a, a.palette));
        card.setElevation(Ui.dp(a, 8));
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 4),
            Ui.dp(a, 20), Ui.dp(a, 18));
        FrameLayout handle = Ui.sheetHandle(a, a.palette);
        card.addView(handle);
        TextView chooserTitle = Ui.text(a,
            "Open with Zyro Compress", 17, a.palette.text, true);
        card.addView(chooserTitle);
        card.addView(Ui.spacer(a, 4));
        TextView name = Ui.text(a, subtitle, 12.5f,
            a.palette.muted, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name);
        card.addView(Ui.spacer(a, 14));
        LinearLayout toolRows = Ui.column(a);
        for (String[] toolRow : tools) {
            LinearLayout row = Ui.row(a);
            row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
                Ui.dp(a, 8), Ui.dp(a, 6));
            ToolRegistry.ToolDef def =
                ToolRegistry.byId(toolRow[0]);
            row.addView(Ui.iconTile2(a, a.palette,
                def != null ? def.icon : toolRow[0], 40));
            row.addView(Ui.hSpacer(a, 12));
            TextView label = Ui.text(a, toolRow[1], 15,
                a.palette.text, true);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            row.addView(Ui.icon(a, "chevron", 16, a.palette.muted));
            row.setContentDescription(toolRow[1]);
            Ui.ripple(row, a.palette, 16);
            final String chosenId = toolRow[0];
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                dialog.dismiss();
                pick.onPick(chosenId);
            });
            toolRows.addView(row);
        }
        card.addView(Ui.cappedScroll(a, toolRows, 420));
        card.addView(Ui.spacer(a, 14));
        card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
            v -> dialog.dismiss()));
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (a.getResources().getDisplayMetrics()
                    .widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams attrs =
                dialog.getWindow().getAttributes();
            attrs.dimAmount = Logic.SHEET_DIM;
            // v1.13.6: no dialog window animation. The default
            // fade/scale made the sheet translucent over the
            // previous screen (menu-sheet ghost in the video).
            attrs.windowAnimations = 0;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        Ui.attachSheetDrag(dialog, card, null, 0, 0,
            handle, chooserTitle);
        dialog.show();
        softSheetIn(a, card);
    }



    /** Material 3 fade-through sheet entrance: scale .96 and
     *  fade over the dim, 300ms emphasized cubic. No window
     *  animation, so no translucent double screen. Reduced
     *  motion shows it instantly at rest. */
    static void softSheetIn(MainActivity a, View card) {
        Ui.fadeThroughIn(card, a.motionEnabled());
    }


    /** Small menu card below the hamburger (owner confirmed
     *  preview): compact rounded card anchored under the
     *  chip row on the same left side, soft slide-in from left,
     *  never full screen and never a full-height sidebar. The
     *  body carries its own internal scroll; outside tap, Back
     *  or a selection closes it; rest of screen stays visible. */
    static Dialog menuCardDialog(MainActivity a, String title,
                                 View body, View anchor) {
        if (a.sheetOpen) return null;
        a.sheetOpen = true;
        Dialog dialog = new Dialog(a);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> a.sheetOpen = false);
        FrameLayout root = new FrameLayout(a);
        root.setTag("outputMenuRoot");
        View scrim = new View(a);
        scrim.setTag("outputMenuScrim");
        scrim.setBackgroundColor(0x33000000);
        scrim.setOnClickListener(v -> dialog.dismiss());
        root.addView(scrim, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout panel = Ui.column(a);
        panel.setTag("outputMenuCard");
        // v1.14.31: same surface as the Manager menu card
        // (navy sheet in dark, white in light), same padding
        // and title treatment, never the old grey card.
        panel.setBackground(Ui.menuSurface(a, a.palette));
        panel.setElevation(Ui.dp(a, 12));
        panel.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
            Ui.dp(a, Logic.MENU_CARD_PAD_DP),
            Ui.dp(a, Logic.MENU_CARD_PAD_DP),
            Ui.dp(a, Logic.MENU_CARD_PAD_DP));
        TextView panelTitle = Ui.text(a, title, 11.5f,
            a.palette.muted, true);
        panelTitle.setPadding(Ui.dp(a, 10), Ui.dp(a, 3),
            Ui.dp(a, 10), Ui.dp(a, 5));
        panel.addView(panelTitle);
        panel.addView(body);
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        // v1.14.23: anchored beside its button like every
        // menu, clamped on screen, never a bottom sheet.
        int screenW = a.getResources().getDisplayMetrics()
            .widthPixels;
        int screenH = a.getResources().getDisplayMetrics()
            .heightPixels;
        // Width capped to the screen like the Manager menu,
        // so a narrow phone never clips the card.
        int menuWidth = Math.min(screenW - Ui.dp(a, 24),
            Ui.dp(a, 216));
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(menuWidth,
                View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,
                View.MeasureSpec.UNSPECIFIED));
        int[] place = Logic.menuPlacement(loc[0], loc[1],
            anchor.getWidth(), anchor.getHeight(),
            menuWidth,
            Math.min(panel.getMeasuredHeight(),
                Ui.menuMaxHeightPx(a)),
            screenW, screenH, Ui.dp(a, 12), Ui.dp(a, 6),
            false);
        FrameLayout.LayoutParams panelLp =
            new FrameLayout.LayoutParams(menuWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.LEFT;
        panelLp.leftMargin = place[0];
        panelLp.topMargin = place[1];
        root.addView(panel, panelLp);
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
            android.view.WindowManager.LayoutParams attrs =
                dialog.getWindow().getAttributes();
            attrs.dimAmount = 0f;
            attrs.windowAnimations = 0;
            dialog.getWindow().setAttributes(attrs);
        }
        dialog.show();
        // v1.14.42: menu panel appears at rest beside its
        // button; sliding it painted menu text twice.
        scrim.setAlpha(1f);
        panel.animate().cancel();
        panel.setAlpha(1f);
        panel.setTranslationX(0f);
        panel.setTranslationY(0f);
        return dialog;
    }

    /** Premium in-app sheet dialog, same glass system as every screen. */
    static Dialog sheetDialog(MainActivity a, String title, View body,
                            String positiveLabel, Runnable onPositive) {
        return sheetDialogValidated(a, title, body, positiveLabel,
            onPositive == null ? null : () -> {
                onPositive.run();
                return true;
            });
    }

    static Dialog sheetDialogValidated(MainActivity a, String title,
            View body, String positiveLabel,
            java.util.function.BooleanSupplier onPositive) {
        // One sheet at a time: a double tap must never stack two
        // dialogs into a double screen.
        if (a.sheetOpen) return null;
        a.sheetOpen = true;
        Dialog dialog = new Dialog(a);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> a.sheetOpen = false);
        LinearLayout card = Ui.card(a, a.palette);
        // Opaque sheet, always. Background chips must never show
        // through and fight the text (user screenshot 2026-12-29).
        card.setBackground(Ui.sheetSurface(a, a.palette));
        card.setElevation(Ui.dp(a, 8));
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 4),
            Ui.dp(a, 20), Ui.dp(a, 18));
        // Same drag class as the picker (owner 2027-01-01):
        // handle + title drag down dismisses every sheet.
        FrameLayout handle = Ui.sheetHandle(a, a.palette);
        card.addView(handle);
        TextView titleView = Ui.text(a, title, 17,
            a.palette.text, true);
        card.addView(titleView);
        card.addView(Ui.spacer(a, 12));
        if (body != null) card.addView(Ui.cappedScroll(a, body, 460));
        card.addView(Ui.spacer(a, 16));
        card.addView(Ui.primaryButton(a, positiveLabel, v -> {
            if (onPositive == null || onPositive.getAsBoolean()) {
                dialog.dismiss();
            }
        }));
        // Cancel only beside a real confirm action. An info sheet
        // whose only button is Close must not grow a second Cancel
        // under it doing the exact same thing (user screenshot
        // 2026-12-29: Changelog and Licenses showed Close + Cancel).
        if (onPositive != null) {
            card.addView(Ui.spacer(a, 10));
            // Same size as the confirming button above, full width.
            // A small Cancel beside a big confirm looked poor.
            card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
                v -> dialog.dismiss()));
        }
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (a.getResources().getDisplayMetrics().widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams attrs =
                dialog.getWindow().getAttributes();
            attrs.dimAmount = Logic.SHEET_DIM;
            // v1.13.6: no dialog window animation. The default
            // fade/scale made the sheet translucent over the
            // previous screen (menu-sheet ghost in the video).
            attrs.windowAnimations = 0;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        Ui.attachSheetDrag(dialog, card, null, 0, 0,
            handle, titleView);
        dialog.show();
        softSheetIn(a, card);
        return dialog;
    }

    /** Destructive actions always ask first, premium style. */
    /** Gallery-grade viewer for Output Folder (v1.14.6):
     *  image / video / GIF outputs open full-screen like
     *  Samsung Gallery with filmstrip neighbours from the
     *  same shown list. Audio and missing files keep the
     *  action sheet. Returns false when not applicable. */
    static boolean openOutputGallery(MainActivity a,
            List<Store.HistoryEntry> shown,
            Store.HistoryEntry tapped, Runnable refresh) {
        String tappedType = Logic.historyType(tapped.title);
        if (tapped.outputUri == null
                || tapped.outputUri.isEmpty()) {
            return false;
        }
        if ("Audio".equals(tappedType)) {
            // v1.14.32: audio outputs open the pro audio
            // player with the shown audio queue.
            List<AudioPlayer.Track> tracks = new ArrayList<>();
            int start = 0;
            for (Store.HistoryEntry e : shown) {
                if (!"Audio".equals(Logic.historyType(e.title))
                        || e.outputUri == null
                        || e.outputUri.isEmpty()) continue;
                if (e.id == tapped.id) start = tracks.size();
                tracks.add(new AudioPlayer.Track(
                    Uri.parse(e.outputUri), e.title,
                    Logic.formatBytes(e.outputBytes), 0, e));
            }
            if (tracks.isEmpty()) return false;
            AudioPlayer.show(a, tracks, start,
                new AudioPlayer.Host() {
                    @Override public List<GalleryViewer.ToolItem>
                            tools(AudioPlayer.Track t) {
                        return playerTools(a, "audio", t.uri,
                            t.name, 0, t.durationMs);
                    }
                    @Override public List<GalleryViewer.ToolItem>
                            positionTools(AudioPlayer.Track t,
                                          long positionMs) {
                        return audioPositionTools(a, t.uri,
                            t.name, 0, t.durationMs,
                            positionMs);
                    }
                    @Override public void share(
                            AudioPlayer.Track t) {
                        try {
                            Intent intent = new Intent(
                                Intent.ACTION_SEND);
                            intent.setType("audio/*");
                            intent.putExtra(Intent.EXTRA_STREAM,
                                t.uri);
                            intent.setClipData(android.content
                                .ClipData.newRawUri("file", t.uri));
                            intent.addFlags(Intent
                                .FLAG_GRANT_READ_URI_PERMISSION);
                            a.startActivity(Intent.createChooser(
                                intent, "Share"));
                        } catch (Exception ex) {
                            a.toast("Could not share that file.");
                        }
                    }
                    @Override public void open(
                            AudioPlayer.Track t) {
                        try {
                            Intent intent = new Intent(
                                Intent.ACTION_VIEW);
                            intent.setDataAndType(t.uri, "audio/*");
                            intent.addFlags(Intent
                                .FLAG_GRANT_READ_URI_PERMISSION);
                            a.startActivity(intent);
                        } catch (Exception ex) {
                            a.toast("No player found.");
                        }
                    }
                });
            return true;
        }
        List<GalleryViewer.Entry> entries = new ArrayList<>();
        int startIndex = 0;
        for (Store.HistoryEntry e : shown) {
            String type = Logic.historyType(e.title);
            if ("Audio".equals(type) || e.outputUri == null
                    || e.outputUri.isEmpty()) continue;
            if (e.id == tapped.id) startIndex = entries.size();
            boolean video = !"Image".equals(type)
                && !"GIF".equals(type);
            String meta = Logic.formatBytes(e.inputBytes)
                + " \u2192 " + Logic.formatBytes(e.outputBytes)
                + " \u00B7 " + new SimpleDateFormat(
                    "d MMM, h:mm a", Locale.US)
                    .format(new Date(e.timeMs))
                + (e.pass != null ? " \u00B7 PASS" : "");
            entries.add(new GalleryViewer.Entry(
                Uri.parse(e.outputUri), e.title, meta, video, 0, e));
        }
        if (entries.isEmpty()) return false;
        GalleryViewer.show(a, entries, startIndex,
            new GalleryViewer.Host() {
                private String mime(Store.HistoryEntry e) {
                    String type = Logic.historyType(e.title);
                    return "GIF".equals(type) ? "image/gif"
                        : "Image".equals(type) ? "image/jpeg"
                        : "video/mp4";
                }
                @Override public android.graphics.Bitmap loadThumb(
                        GalleryViewer.Entry entry) {
                    android.graphics.Bitmap bmp =
                        Store.thumbnail(a, entry.uri);
                    return bmp != null ? bmp
                        : Artwork.forFile(entry.name,
                            entry.video ? "video" : "image", 192);
                }
                @Override public android.graphics.Bitmap loadFull(
                        GalleryViewer.Entry entry) {
                    // v1.14.7 original quality: decode the real
                    // output file full resolution, never a
                    // 1440dp thumbnail.
                    android.graphics.Bitmap original =
                        GalleryViewer.decodeOriginal(a, entry.uri);
                    return original != null ? original
                        : Store.thumbnail(a, entry.uri);
                }
                @Override public void share(
                        GalleryViewer.Entry entry) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    try {
                        Intent intent =
                            new Intent(Intent.ACTION_SEND);
                        intent.setType(mime(e));
                        intent.putExtra(Intent.EXTRA_STREAM,
                            entry.uri);
                        intent.setClipData(android.content
                            .ClipData.newRawUri("file", entry.uri));
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(
                            intent, "Share"));
                    } catch (Exception ex) {
                        a.toast("Could not share that file.");
                    }
                }
                @Override public void open(
                        GalleryViewer.Entry entry) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    try {
                        Intent intent =
                            new Intent(Intent.ACTION_VIEW);
                        intent.setDataAndType(entry.uri, mime(e));
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(intent);
                    } catch (Exception ex) {
                        a.toast("No player found.");
                    }
                }
                @Override public String toolLabel(
                        GalleryViewer.Entry entry) {
                    return "Use in tool";
                }
                @Override public boolean useTool(
                        GalleryViewer.Entry entry) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    String type = Logic.historyType(e.title);
                    if ("Image".equals(type)
                            || "GIF".equals(type)) {
                        a.compressImage(entry.uri,
                            () -> a.showMain("Files"));
                    } else {
                        toolChooser(a, entry.kind, entry.uri,
                            e.title, e.outputBytes, 0);
                    }
                    return true;
                }
                @Override public List<GalleryViewer.ToolItem>
                        tools(GalleryViewer.Entry entry) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    return playerTools(a, entry.kind, entry.uri,
                        e.title, e.outputBytes, 0);
                }
                @Override public List<GalleryViewer.ToolItem>
                        tools(GalleryViewer.Entry entry,
                              long positionMs) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    return playerTools(a, entry.kind, entry.uri,
                        e.title, e.outputBytes, 0, positionMs);
                }
                @Override public List<GalleryViewer.ToolItem>
                        positionTools(GalleryViewer.Entry entry,
                                      long positionMs) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    return Screens.positionTools(a, entry.kind,
                        entry.uri, e.title, e.outputBytes, 0,
                        positionMs);
                }
                @Override public boolean supportsMakeSmaller() {
                    return true;
                }
                @Override public boolean makeSmaller(
                        GalleryViewer.Entry entry,
                        long positionMs) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    openPlayerTool(a, "video", "compressVideo",
                        entry.uri, e.title, e.outputBytes, 0,
                        positionMs);
                    return true;
                }
                @Override public boolean showDelete(
                        GalleryViewer.Entry entry) {
                    return true;
                }
                @Override public void delete(
                        GalleryViewer.Entry entry,
                        Runnable onDeleted) {
                    Store.HistoryEntry e =
                        (Store.HistoryEntry) entry.ref;
                    confirmDialog(a, "Delete this file?",
                        "The finished file will be deleted from "
                            + "your gallery. The original video "
                            + "is not touched.",
                        "Delete file", () ->
                            deleteOutputEntry(a, e, entry.uri,
                                () -> {
                                    if (refresh != null) {
                                        refresh.run();
                                    }
                                    onDeleted.run();
                                }));
                }
            }, null);
        return true;
    }

    /** Step 31: delete one Output file with the Android
     *  11+ consent flow when direct delete is refused.
     *  History entry is removed either way; the toast
     *  says honestly which happened. */
    static void deleteOutputEntry(MainActivity a,
            Store.HistoryEntry e, Uri uri, Runnable after) {
        Runnable finish = () -> {
            List<Store.HistoryEntry> left = new ArrayList<>();
            for (Store.HistoryEntry x : Store.loadHistory(a)) {
                if (x.id != e.id) left.add(x);
            }
            Store.saveHistory(a, left);
            if (after != null) after.run();
        };
        if (uri == null) {
            a.toast("File was already gone. "
                + "Removed from this list.");
            finish.run();
            return;
        }
        new Thread(() -> {
            boolean deleted = MediaRepository.tryDelete(a, uri);
            a.main.post(() -> {
                if (deleted) {
                    a.toast("Deleted.");
                    finish.run();
                    return;
                }
                List<Uri> uris = new ArrayList<>();
                uris.add(uri);
                android.app.PendingIntent pending =
                    MediaRepository.deleteRequest(a, uris);
                if (pending == null) {
                    a.toast("File was already gone. "
                        + "Removed from this list.");
                    finish.run();
                    return;
                }
                a.requestMediaConsent(pending, granted -> {
                    if (!granted) {
                        a.toast("Delete cancelled. "
                            + "File kept.");
                        return;
                    }
                    // createDeleteRequest deletes the item
                    // itself on approval; retrying delete
                    // would return 0 and lie (critic P0).
                    a.toast("Deleted.");
                    finish.run();
                });
            });
        }).start();
    }

    /** Step 31: Output item -> every matching tool. */
    static void showOutputUseInTool(MainActivity a,
            Store.HistoryEntry e) {
        if (e.outputUri == null || e.outputUri.isEmpty()) {
            a.toast("File not found.");
            return;
        }
        boolean gif = Logic.filesMediaMatches(e.title,
            e.tool, "GIF");
        String kind = Logic.filesMediaMatches(
                e.title, e.tool, "Audio") ? "audio"
            : gif || Logic.filesMediaMatches(e.title, e.tool,
                "Image") ? "image" : "video";
        Uri uri = Uri.parse(e.outputUri);
        List<GalleryViewer.ToolItem> tools = playerTools(a,
            kind, uri, e.title, e.outputBytes, 0);
        LinearLayout body = Ui.column(a);
        body.addView(Ui.text(a,
            "Use in another tool", 15, a.palette.text, true));
        body.addView(Ui.spacer(a, 4));
        body.addView(Ui.text(a, e.title, 12.5f,
            a.palette.muted, false));
        if (gif) {
            body.addView(Ui.spacer(a, 4));
            body.addView(Ui.text(a,
                "Image tools use the first frame and save a "
                    + "still image. The GIF itself stays "
                    + "unchanged.",
                12, a.palette.muted, false));
        }
        body.addView(Ui.spacer(a, 10));
        Dialog[] ref = new Dialog[1];
        for (GalleryViewer.ToolItem tool : tools) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
            row.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 48)));
            row.addView(Ui.icon(a, tool.icon, 20,
                Ui.accentText(a.palette)));
            row.addView(Ui.hSpacer(a, 12));
            TextView label = Ui.text(a, tool.label, 14,
                a.palette.text, false);
            label.setSingleLine(true);
            row.addView(label);
            row.setContentDescription(tool.label);
            Ui.ripple(row, a.palette, 14);
            Ui.pressable(row);
            row.setClickable(true);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                if (ref[0] != null) ref[0].dismiss();
                tool.action.getAsBoolean();
            });
            body.addView(row);
        }
        View scroll = Ui.cappedScroll(a, body, 420);
        ref[0] = sheetDialog(a, "Output Folder", scroll,
            "Close", null);
    }

    static void confirmDialog(MainActivity a, String title, String body,
                              String positiveLabel, Runnable onPositive) {
        TextView text = Ui.text(a, body, 13, a.palette.muted, false);
        sheetDialog(a, title, text, positiveLabel, onPositive);
    }

    static View equalRow(MainActivity a, LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
            if (i > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
            child.setLayoutParams(lp);
        }
        row.setLayoutParams(Ui.matchWrap());
        return row;
    }

    /**
     * Move chips into a wrapping flow so no chip ever clips at the
     * right edge. Replaces horizontal chip scrollers everywhere.
     */
    static View flowOf(MainActivity a, LinearLayout row) {
        Ui.FlowLayout flow = Ui.flow(a);
        while (row.getChildCount() > 0) {
            View child = row.getChildAt(0);
            row.removeViewAt(0);
            LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams) child.getLayoutParams();
            if (lp != null) lp.setMargins(0, 0, 0, 0);
            if (child instanceof TextView) {
                // Fit-one-line rows share the width equally, so
                // slim padding + auto-fit text keep every label
                // whole, never cut (480p / 12fps screenshot).
                child.setPadding(Ui.dp(a,
                    Logic.CHIP_FIT_H_PADDING_DP), 0,
                    Ui.dp(a, Logic.CHIP_FIT_H_PADDING_DP), 0);
                fitSingleLine((TextView) child,
                    Logic.CHIP_FIT_MIN_TEXT_SP,
                    Logic.CHIP_TEXT_SP);
            }
            flow.addView(child);
        }
        return flow;
    }

    /** Make every button in an action row share the width equally. */
    static void equalizeChildren(MainActivity a, LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child instanceof android.widget.TextView) {
                LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
                if (i > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
                child.setLayoutParams(lp);
            }
        }
    }


    /**
     * Loading strip inside the action-area card: ONE card only
     * (the old strip added its own glass card inside the sheet
     * card, two nested cards on screen). Status, animated bar,
     * percent, ETA + elapsed, Cancel. Updates in place.
     */
    static View jobStrip(MainActivity a, Runnable onStateSettled) {
        LinearLayout col = Ui.column(a);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView status = Ui.text(a, a.jobStatus, 13,
            a.palette.text, true);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(status);
        TextView pct = Ui.text(a, a.jobProgress + "%", 15,
            a.palette.text, true);
        row.addView(pct);
        row.addView(Ui.hSpacer(a, 10));
        TextView cancel = Ui.tonalButton(a, a.palette,
            Logic.cancelButtonLabel(a.jobQueue.size()),
            v -> a.cancelJob());
        cancel.setTextColor(Ui.accentText(a.palette));
        row.addView(cancel);
        col.addView(row);
        col.addView(Ui.spacer(a, 8));
        FrameLayout track = new FrameLayout(a);
        track.setBackground(Ui.solid(a,
            a.palette.dark ? 0x26FFFFFF : 0x1A14161A, 999));
        track.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 6)));
        track.setClipToOutline(true);
        View fill = new View(a);
        fill.setBackground(Ui.solid(a, Ui.ACCENT, 999));
        fill.setLayoutParams(new FrameLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        // Simple premium shimmer: a soft highlight travels the
        // track while encoding. Translation only, no alpha fade.
        View shimmer = new View(a);
        shimmer.setBackground(Ui.solid(a,
            a.palette.dark ? 0x33FFFFFF : 0x3314161A, 999));
        shimmer.setLayoutParams(new FrameLayout.LayoutParams(
            Ui.dp(a, 56), ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(shimmer);
        col.addView(track);
        col.addView(Ui.spacer(a, 6));
        TextView meta = Ui.text(a,
            Logic.jobTimeLabel(a.jobEtaMs, a.jobElapsedMs()), 12,
            a.palette.muted, false);
        col.addView(meta);
        Runnable paint = () -> {
            status.setText(a.jobStatus);
            pct.setText(a.jobProgress + "%");
            meta.setText(Logic.jobTimeLabel(a.jobEtaMs,
                a.jobElapsedMs())
                + (a.jobQueue.size() > 0
                    ? " \u00b7 " + a.jobQueue.size() + " waiting"
                    : ""));
            cancel.setText(Logic.cancelButtonLabel(
                a.jobQueue.size()));
            track.post(() -> {
                int target = track.getWidth() * a.jobProgress / 100;
                FrameLayout.LayoutParams flp =
                    (FrameLayout.LayoutParams) fill.getLayoutParams();
                if (flp.width != target) {
                    if (!a.motionEnabled()) {
                        flp.width = target;
                        fill.setLayoutParams(flp);
                    } else {
                        Object prev = fill.getTag();
                        if (prev instanceof
                                android.animation.ValueAnimator) {
                            ((android.animation.ValueAnimator) prev)
                                .cancel();
                        }
                        android.animation.ValueAnimator anim =
                            android.animation.ValueAnimator
                                .ofInt(flp.width, target);
                        fill.setTag(anim);
                        anim.setDuration(Logic.MOTION_ENTER_MS);
                        anim.setInterpolator(
                            Ui.emphasizedInterpolator());
                        anim.addUpdateListener(an -> {
                            flp.width =
                                (int) an.getAnimatedValue();
                            fill.setLayoutParams(flp);
                        });
                        anim.start();
                    }
                }
            });
        };
        if (a.motionEnabled()) {
            android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(1400);
            anim.setRepeatCount(
                android.animation.ValueAnimator.INFINITE);
            anim.setInterpolator(
                new android.view.animation.LinearInterpolator());
            anim.addUpdateListener(an -> {
                if (!a.jobRunning || track.getWidth() == 0) return;
                float f = (float) an.getAnimatedValue();
                shimmer.setTranslationX(
                    -Ui.dp(a, 56) + f * (track.getWidth()
                        + Ui.dp(a, 56)));
            });
            col.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(
                            View v) { anim.start(); }
                    @Override public void onViewDetachedFromWindow(
                            View v) { anim.cancel(); }
                });
        } else {
            shimmer.setVisibility(View.GONE);
        }
        paint.run();
        a.pendingJobUiListener = () -> {
            paint.run();
            if (!a.jobRunning && onStateSettled != null) {
                onStateSettled.run();
            }
        };
        return col;
    }

    /** Activity job tap: back to originating progress screen. */
    static void openJobProgress(MainActivity a) {
        MainActivity.QueuedJob q = a.currentJob;
        String route = Logic.jobCardTapRoute(
            q == null ? null : q.route, a.jobRunning);
        if (!a.jobRunning) {
            a.showMain("Files");
            return;
        }
        if (q != null && q.returnRebuild != null) {
            // Rebuild origin screen; its action area re-registers
            // the live progress strip for the running job.
            q.returnRebuild.run();
            return;
        }
        // Restored job without a live origin screen: rebuild the
        // setup for its file/mode so progress is visible there.
        if (q != null && q.info != null) {
            String mode = "Batch".equals(route) ? "Quick"
                : q.toolLabel != null
                    && q.toolLabel.contains("Custom") ? "Custom"
                : q.toolLabel != null
                    && q.toolLabel.contains("Quick") ? "Quick"
                : "Platform";
            setup(a, q.info, mode);
            return;
        }
        a.showMain("Activity", true);
    }

    /** Live job progress card; registers itself for updates. */
    static View jobCard(MainActivity a, Runnable onStateSettled) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout top = Ui.row(a);
        top.addView(Ui.iconTile2(a, a.palette,
            Logic.activityIconForTool(
                ActivityRepository.canonicalTool(
                    a.currentJob == null ? a.jobTitle
                        : a.currentJob.toolLabel,
                    a.jobTitle)), 44));
        top.addView(Ui.hSpacer(a, 12));
        LinearLayout col = Ui.column(a);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = Ui.text(a, a.jobStatus, 14, a.palette.text, true);
        TextView title = Ui.text(a, a.jobTitle, 11.5f, a.palette.muted, false);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(status);
        col.addView(title);
        top.addView(col);
        TextView pct = Ui.gradientText(a, a.palette, a.jobProgress + "%", 18);
        top.addView(pct);
        TextView chevron = Ui.text(a, "\u203a", 22,
            a.palette.muted, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setPadding(Ui.dp(a, 8), 0, 0, 0);
        top.addView(chevron);
        card.addView(top);
        card.addView(Ui.spacer(a, 12));
        FrameLayout track = new FrameLayout(a);
        track.setBackground(Ui.solid(a,
            a.palette.dark ? 0x26FFFFFF : 0x1A14161A, 999));
        track.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 7)));
        View fill = new View(a);
        fill.setBackground(Ui.gradient(a, 999));
        fill.setLayoutParams(new FrameLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        card.addView(track);
        Runnable paintBar = () -> track.post(() -> {
            int target = track.getWidth() * a.jobProgress / 100;
            FrameLayout.LayoutParams flp =
                (FrameLayout.LayoutParams) fill.getLayoutParams();
            if (!a.motionEnabled() || flp.width == target) {
                flp.width = target;
                fill.setLayoutParams(flp);
                return;
            }
            Object previous = fill.getTag();
            if (previous instanceof android.animation.ValueAnimator) {
                ((android.animation.ValueAnimator) previous).cancel();
            }
            android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofInt(flp.width, target);
            fill.setTag(anim);
            anim.setDuration(Logic.MOTION_ENTER_MS);
            anim.setInterpolator(Ui.emphasizedInterpolator());
            anim.addUpdateListener(an -> {
                flp.width = (int) an.getAnimatedValue();
                fill.setLayoutParams(flp);
            });
            anim.start();
        });
        paintBar.run();
        card.addView(Ui.spacer(a, 8));
        TextView eta = Ui.text(a,
            Logic.jobTimeLabel(a.jobEtaMs, a.jobElapsedMs()), 12,
            a.palette.muted, false);
        card.addView(eta);
        card.addView(Ui.spacer(a, 12));
        TextView cancelBtn = Ui.tonalButtonFull(a, a.palette,
            Logic.cancelButtonLabel(a.jobQueue.size()),
            v -> a.cancelJob());
        card.addView(cancelBtn);
        // v1.11.2: whole card tap returns to the originating
        // progress screen. Cancel is a child button, so its tap
        // never triggers this navigation.
        Ui.ripple(card, a.palette, 18);
        Ui.pressable(card);
        card.setContentDescription("Open job progress");
        card.setOnClickListener(v -> {
            a.hapticTick(v);
            openJobProgress(a);
        });
        a.pendingJobUiListener = () -> {
            status.setText(a.jobStatus);
            title.setText(a.jobTitle);
            pct.setText(a.jobProgress + "%");
            int waiting = a.jobQueue.size();
            cancelBtn.setText(Logic.cancelButtonLabel(waiting));
            eta.setText(Logic.jobTimeLabel(a.jobEtaMs,
                    a.jobElapsedMs())
                + (waiting > 0
                    ? " \u00b7 " + waiting
                        + (waiting == 1 ? " job waiting in queue"
                                        : " jobs waiting in queue")
                    : ""));
            paintBar.run();
            if (!a.jobRunning && onStateSettled != null) onStateSettled.run();
        };
        return card;
    }

    // ------------------------------------------------------------ new tools
    static void openPicker(MainActivity a, String title, boolean audio,
                           boolean multi,
                           java.util.function.Consumer<List<Uri>> done) {
        int kind = audio ? FileManager.KIND_AUDIO
            : FileManager.KIND_VIDEO;
        View page = FileManager.createTyped(a, title, kind, multi,
            done::accept);
        a.enterSubScreen("Picker:" + kind + ":" + title,
            () -> openPicker(a, title, audio, multi, done));
        a.setScreen(page);
    }
    /** Ringtone picker: opens on the Folder tab at the
     *  ringtone location (Ringtones / Notifications / Alarms
     *  first); All still lists every audio file. */
    static void openPickerRingtone(MainActivity a,
            java.util.function.Consumer<List<Uri>> done) {
        View page = FileManager.createTyped(a, "Ringtone",
            FileManager.KIND_AUDIO, false, done::accept,
            Logic.ringtoneFolders(), true);
        a.enterSubScreen("Picker:Ringtone",
            () -> openPickerRingtone(a, done));
        a.setScreen(page);
    }
    /** Video-only picker: no audio files, no Audio tab. */
    static void openPickerVideo(MainActivity a, String title,
                           boolean multi,
                           java.util.function.Consumer<List<Uri>> done) {
        View page = FileManager.createTyped(a, title,
            FileManager.KIND_VIDEO, multi, done::accept);
        a.enterSubScreen("Picker:" + FileManager.KIND_VIDEO
            + ":" + title,
            () -> openPickerVideo(a, title, multi, done));
        a.setScreen(page);
    }
    static void runToolJob(MainActivity a, String title, String note,
                           java.util.function.Function<
                               NewTools.Progress, NewTools.TaskHandle> start,
                           java.util.function.Consumer<File> onFile,
                           boolean audioOut) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(title, () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        // v1.14.13: job name once, in the header only.
        TextView stage = Ui.text(a, note, 13.5f, a.palette.muted, false);
        col.addView(stage);
        col.addView(Ui.spacer(a, 24));
        TextView pct = Ui.text(a, "0%", 34, a.palette.text, true);
        col.addView(pct);
        col.addView(Ui.spacer(a, 12));
        android.widget.ProgressBar bar = new android.widget.ProgressBar(
            a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgress(0);
        col.addView(bar);
        col.addView(Ui.spacer(a, 24));
        final NewTools.TaskHandle[] handle = new NewTools.TaskHandle[1];
        TextView cancel = Ui.text(a, "Cancel", 15, a.palette.text, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(Ui.solid(a, a.palette.card, 999));
        cancel.setPadding(0, Ui.dp(a,15), 0, Ui.dp(a,15));
        Ui.ripple(cancel, a.palette, 999);
        cancel.setOnClickListener(v -> {
            if (handle[0] != null) handle[0].cancel();
            stage.setText("Cancelling.");
        });
        col.addView(cancel);
        page.addView(a.scroll(col));
        a.enterSubScreen("ToolJob:" + title, () -> a.goBack());
        a.setScreen(page);
        NewTools.Progress progress = (p, s) -> a.runOnUiThread(() -> {
            int capped = Math.min(99, Math.max(0, p));
            pct.setText(capped + "%");
            bar.setProgress(capped);
            if (s != null && !s.isEmpty()) stage.setText(s);
        });
        // Caller wires callback through onFile wrapper below.
        handle[0] = start.apply(progress);
    }
    static void openMerge(MainActivity a, boolean audio) {
        openMergeSeeded(a, audio, null);
    }

    /** Merger seeded with the player/share file (Step 28).
     *  Step 13: an audio seed opens the Audio Merger screen
     *  directly with the seed first and Add audio there, so
     *  picking one more file can never lose the seed. */
    static void openMergeSeeded(MainActivity a, boolean audio,
                                Uri seed) {
        if (audio && seed != null) {
            List<Uri> seeded = new ArrayList<>();
            seeded.add(seed);
            AudioMergeScreen.show(a, seeded);
            return;
        }
        java.util.function.Consumer<List<Uri>> picked =
            uris -> {
                List<Uri> all = new ArrayList<>();
                if (seed != null) all.add(seed);
                for (Uri u : uris) {
                    if (!all.contains(u)) all.add(u);
                }
                if (all.size() < 2) {
                    a.toast("Pick at least 2 files to merge.");
                    return;
                }
                mergeList(a, audio, all);
            };
        if (audio) openPicker(a, "Audio Merger", true, true, picked);
        else openPickerVideo(a, "Video Merger", true, picked);
    }
    static void mergeList(MainActivity a, boolean audio, List<Uri> uris) {
        // Step 07 Video Merger and Step 13 Audio Merger
        // each have their own timeline screen and engine.
        if (!audio) {
            VideoMergeScreen.show(a, uris);
        } else {
            AudioMergeScreen.show(a, uris);
        }
    }
    static void openFade(MainActivity a) {
        a.pickAudioInfo(info -> audioTool(a, info, "Fade"));
    }

    /** Step 18: Fade has its own screen + FadeEngine;
     *  the generic two-slider screen is retired. The
     *  file is probed first, like every other tool, so
     *  a no-audio file says so plainly up front. Seed
     *  startMs > 0 is Fade this part from the player. */
    static void fadeScreen(MainActivity a, Uri input,
                           long startMs) {
        a.thumbExecutor.execute(() -> {
            Store.VideoInfo info = Store.videoInfo(a, input);
            a.main.post(() -> {
                if (info == null || info.durationMs <= 0) {
                    a.toast("Could not read that audio file.");
                    return;
                }
                FadeScreen.show(a, info, startMs);
            });
        });
    }

    /** Step 20: Ringtone has its own screen +
     *  RingtoneEngine; the blind whole-file set is
     *  retired. Player seed position becomes the
     *  suggested 30-second start, shown on screen
     *  for the owner to adjust before anything is
     *  set. The file is probed first, like every
     *  other tool. */
    static void setRingtoneFrom(MainActivity a, Uri uri,
                                long positionMs) {
        ringtoneScreen(a, uri, positionMs);
    }

    static void ringtoneScreen(MainActivity a, Uri input,
                               long seedPositionMs) {
        a.thumbExecutor.execute(() -> {
            Store.VideoInfo info = Store.videoInfo(a, input);
            a.main.post(() -> {
                if (info == null || info.durationMs <= 0) {
                    a.toast("Could not read that audio file.");
                    return;
                }
                RingtoneScreen.show(a, info, seedPositionMs);
            });
        });
    }

    static void openRingtone(MainActivity a) {
        openPickerRingtone(a, uris -> {
            if (uris.isEmpty()) return;
            ringtoneScreen(a, uris.get(0), 0);
        });
    }
    static void openCover(MainActivity a) {
        a.pickAudioInfo(info -> CoverScreen.show(a, info));
    }

    /** Step 19: Cover has its own screen + CoverTagEngine;
     *  the blind picker-to-job flow is retired. The file
     *  is probed first so format, current cover and tags
     *  show before anything is saved. */
    static void coverWithAudio(MainActivity a, Uri audio) {
        a.thumbExecutor.execute(() -> {
            Store.VideoInfo info = Store.videoInfo(a, audio);
            a.main.post(() -> {
                if (info == null || info.durationMs <= 0) {
                    a.toast("Could not read that audio file.");
                    return;
                }
                CoverScreen.show(a, info);
            });
        });
    }
    /** Step 22: Batch Audio opens its own screen; an
     *  unfinished batch resumes, else the picker feeds
     *  the screen. Nothing runs blind. */
    static void openBatchConvert(MainActivity a) {
        BatchAudioScreen.show(a);
    }

    /** Batch Audio seeded with the player/share video:
     *  screen opens loaded, Add videos stays available. */
    static void openBatchConvertSeeded(MainActivity a,
                                       Uri seed) {
        List<Uri> uris = new ArrayList<>();
        if (seed != null) uris.add(seed);
        BatchAudioScreen.showSeeded(a, uris);
    }

    // ------------------------------------------------------------ v5 screens
    static void openNotifications(MainActivity a) {
        // Step 27: bell opens Activity, the one place for
        // running, waiting, failed, finished and update
        // notices. The old capped Notifications list is
        // retired so two screens never tell two truths.
        a.showMain("Activity");
    }
    static View notifyRow(MainActivity a, String title, String sub, String right) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.cardSurface(a, a.palette, 18));
        Ui.softShadow(row, a.palette, 1, 18);
        row.setPadding(Ui.dp(a,14), Ui.dp(a,12), Ui.dp(a,14), Ui.dp(a,12));
        // Icon in a soft tinted circle, never a bare green tick.
        FrameLayout badge = new FrameLayout(a);
        badge.setLayoutParams(Ui.lp(Ui.dp(a, 38), Ui.dp(a, 38)));
        badge.setBackground(Ui.tintSurface(a, a.palette, 0xFF1B7FD4, 999));
        Ui.IconView tick = Ui.icon(a, "check", 20, 0xFF1B7FD4);
        FrameLayout.LayoutParams tickLp = new FrameLayout.LayoutParams(
            Ui.dp(a, 20), Ui.dp(a, 20));
        tickLp.gravity = Gravity.CENTER;
        badge.addView(tick, tickLp);
        row.addView(badge);
        row.addView(Ui.hSpacer(a, 12));
        LinearLayout text = Ui.column(a);
        text.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView titleView = Ui.text(a, title, 14.5f, a.palette.text, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(titleView);
        TextView s = Ui.text(a, sub, 12.5f, a.palette.muted, false);
        s.setMaxLines(2);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(s);
        // Date on its own line under the file name, never inline
        // wrapping into the name.
        if (right != null && !right.isEmpty()) {
            TextView when = Ui.text(a, right, 11, a.palette.muted, false);
            when.setSingleLine(true);
            when.setPadding(0, Ui.dp(a, 3), 0, 0);
            text.addView(when);
        }
        row.addView(text);
        return row;
    }
    static void openPremium(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Pro", () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        TextView badge = Ui.text(a, "Testing open", 12, 0xFFFFFFFF, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.solid(a, 0xFF1B7FD4, 999));
        badge.setPadding(Ui.dp(a,14), Ui.dp(a,7), Ui.dp(a,14), Ui.dp(a,7));
        LinearLayout badgeRow = Ui.row(a); badgeRow.addView(badge);
        col.addView(badgeRow);
        col.addView(Ui.spacer(a, 14));
        col.addView(Ui.text(a, "Every Pro tool is open while testing.",
            20, a.palette.text, true));
        col.addView(Ui.spacer(a, 6));
        col.addView(Ui.text(a,
            "Use them all. Tell us what works and what does not. "
            + "Redeem codes start later, after owner confirmation.",
            13.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 20));
        // Final audit: exactly the registry Pro set, canonical
        // names, every row really opens its tool (no dead taps).
        String[][] rows = {
            {"custom","Custom","Type the exact size you need"},
            {"videoMerger","Video Merger","Join video files in order"},
            {"audioMerger","Audio Merger","Join audio files in order"},
            {"fade","Fade","No time limit while testing"},
            {"cover","Cover","Cover and details inside your audio file"},
            {"resetTone","Reset Tone","Back to your old tones"},
            {"batchAudio","Batch Audio","Many videos to audio in one go"},
            {"gif","GIF","Make a GIF from a video part"},
            {"presets","Presets","Save your own combinations"},
        };
        for (String[] r : rows) {
            View row = notifyRow(a, r[1], r[2], "Open");
            row.setClickable(true);
            row.setContentDescription("Open " + r[1]);
            Ui.ripple(row, a.palette, 18);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                switch (r[0]) {
                    case "custom":
                        a.pickVideoInfo(info -> setup(a, info, "Custom"));
                        break;
                    case "videoMerger": openMerge(a, false); break;
                    case "audioMerger": openMerge(a, true); break;
                    case "fade": openFade(a); break;
                    case "cover": openCover(a); break;
                    case "resetTone": ResetToneScreen.show(a); break;
                    case "batchAudio": openBatchConvert(a); break;
                    case "gif":
                        a.pickVideoInfo(info -> tool(a, info, "To GIF"));
                        break;
                    case "presets":
                        openPresets(a, () -> openPremium(a));
                        break;
                    default: break;
                }
            });
            col.addView(row);
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(Ui.spacer(a, 6));
        TextView start = Ui.text(a, "Start using Pro", 15, 0xFFFFFFFF, true);
        start.setGravity(Gravity.CENTER);
        start.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 999)); // white text 5.48:1
        start.setPadding(0, Ui.dp(a,16), 0, Ui.dp(a,16));
        Ui.ripple(start, a.palette, 999);
        start.setOnClickListener(v -> { a.hapticTick(v); a.showMain("Home"); });
        col.addView(start);
        page.addView(a.scroll(col));
        a.enterSubScreen("Premium", () -> openPremium(a));
        a.setScreen(page);
    }

    // ------------------------------------------------------------ Home v5
    // v1.12.1: one shared, fully visible tool inventory for Home
    // and Compress. No tool is hidden inside another hub.
    static View homeV5(MainActivity a) {
        LinearLayout col = Ui.column(a);
        View head = a.header("", true);
        head.setPadding(Ui.dp(a,20), Ui.dp(a,16), Ui.dp(a,20), Ui.dp(a,10));
        col.addView(head);
        LinearLayout body = Ui.column(a);
        body.setPadding(Ui.dp(a,20),Ui.dp(a,6),Ui.dp(a,20),Ui.dp(a,16));
        col.addView(body);
        addToolInventory(a, body);
        android.widget.ScrollView sv = a.scroll(col);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        return sv;
    }
    static void addToolInventory(MainActivity a, LinearLayout body) {
        LinearLayout heroRow = Ui.row(a);
        LinearLayout hero = Ui.column(a);
        hero.setGravity(Gravity.CENTER);
        hero.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(a,180), 1.9f));
        // Deep navy to Samsung blue hero gradient.
        android.graphics.drawable.GradientDrawable heroBg =
            new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable
                    .Orientation.TL_BR,
                new int[]{0xFF1D2240, 0xFF2F7CF6});
        heroBg.setCornerRadius(Ui.dp(a, 28));
        hero.setBackground(heroBg);
        hero.addView(Ui.icon(a,"heroConverter",64,0xFFFFFFFF));
        hero.addView(Ui.spacer(a,14));
        TextView ht = Ui.text(a,"Video Converter",16,0xFFFFFFFF,true);
        ht.setGravity(Gravity.CENTER); hero.addView(ht);
        hero.setContentDescription("Video Converter. Convert video to audio.");
        Ui.ripple(hero,a.palette,28);
        Ui.softShadow(hero,a.palette,4,28);
        hero.setOnClickListener(v->{a.hapticTick(v); openVideoConverter(a);});
        heroRow.addView(hero);
        heroRow.addView(Ui.hSpacer(a,12));
        LinearLayout side = Ui.column(a);
        side.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(a,180), 1f));
        side.addView(sideTile(a,"scan","Smart Scan",0xFF2F7CF6,()->scan(a)));
        side.addView(Ui.spacer(a,12));
        side.addView(sideTile(a,"batch","Batch",0xFF1A63D9,()->pickBatch(a)));
        heroRow.addView(side);
        body.addView(heroRow);

        addToolSection(a, body, "VIDEO", new Object[][]{
            {"compressVideo","Compress Video",0xFF1A63D9,false,(Runnable)()->quickPick(a)},
            {"platform","Platform",0xFF1B7FD4,false,(Runnable)()->a.pickVideoInfo(info->setup(a,info,"Platform"))},
            {"custom","Custom",0xFF4D94FF,true,(Runnable)()->a.pickVideoInfo(info->setup(a,info,"Custom"))},
            {"videoCutter","Video Cutter",0xFF2F7CF6,false,(Runnable)()->a.pickVideoInfo(info->tool(a,info,"Trim"))},
            {"videoMerger","Video Merger",0xFF2F7CF6,true,(Runnable)()->openMerge(a,false)},
            {"videoSpeed","Video Speed",0xFF1B7FD4,false,(Runnable)()->a.pickVideoInfo(info->tool(a,info,"Speed"))},
            {"codec","Video Codec",0xFF1A63D9,false,(Runnable)()->a.pickVideoInfo(info->tool(a,info,"Convert"))},
            {"resize","Resize",0xFF1A63D9,false,(Runnable)()->a.pickVideoInfo(info->tool(a,info,"Resize"))},
        });
        addToolSection(a, body, "AUDIO", new Object[][]{
            {"audioCutter","Audio Cutter",0xFF2F7CF6,false,(Runnable)()->a.pickAudioInfo(info->audioTool(a,info,"Trim Audio"))},
            {"audioMerger","Audio Merger",0xFF4D94FF,true,(Runnable)()->openMerge(a,true)},
            {"toM4a","To M4A",0xFF2F7CF6,false,(Runnable)()->openPicker(a,"To M4A",true,true,uris->AudioConvertScreen.show(a,uris))},
            {"audioSpeed","Audio Speed",0xFF2F7CF6,false,(Runnable)()->a.pickAudioInfo(info->audioTool(a,info,"Audio Speed"))},
            {"audioCompress","Compress Audio",0xFF1A63D9,false,(Runnable)()->openPicker(a,"Compress Audio",true,true,uris->AudioCompressScreen.show(a,uris))},
            {"volume","Volume",0xFF4D94FF,false,(Runnable)()->a.pickAudioInfo(info->audioTool(a,info,"Volume"))},
            {"fade","Fade",0xFF2F7CF6,true,(Runnable)()->openFade(a)},
            {"cover","Cover",0xFF4D94FF,true,(Runnable)()->openCover(a)},
            {"ringtone","Ringtone",0xFF2F7CF6,false,(Runnable)()->openRingtone(a)},
            {"resetTone","Reset Tone",0xFF1A63D9,true,(Runnable)()->ResetToneScreen.show(a)},
        });
        addToolSection(a, body, "MORE", new Object[][]{
            {"batchAudio","Batch Audio",0xFF2F7CF6,true,(Runnable)()->openBatchConvert(a)},
            {"gif","GIF",0xFF2F7CF6,true,(Runnable)()->a.pickVideoInfo(info->tool(a,info,"To GIF"))},
            {"image","Image",0xFF2F7CF6,false,(Runnable)()->a.openManagerPicker("Select images",FileManager.KIND_IMAGE,true,uris->ImageScreen.show(a,uris,Logic.IMAGE_COMPRESS))},
            {"compare","Compare",0xFF2F7CF6,false,(Runnable)()->compare(a,null,null)},
            {"presets","Presets",0xFF2F7CF6,true,(Runnable)()->openPresets(a,()->a.showMain("Home"))},
            {"activity","Activity",0xFF2F7CF6,false,(Runnable)()->a.showMain("Activity")},
        });
    }
    /** Home hero: Video Converter. Pick a video in Zyro's own
     *  Files manager, then convert video to audio (honest M4A,
     *  bitrate choices in the Extract Audio tool screen). */
    static void openVideoConverter(MainActivity a) {
        openPickerVideo(a, "Video Converter", false, uris -> {
            if (uris == null || uris.isEmpty()) return;
            Uri uri = uris.get(0);
            String type = null;
            try { type = a.getContentResolver().getType(uri); }
            catch (Exception ignored) {}
            if (type != null && !type.startsWith("video/")) {
                a.toast("Pick a video to convert to audio.");
                return;
            }
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                a.runOnUiThread(() -> {
                    if (info == null || info.durationMs <= 0) {
                        a.toast("Could not read that video. Try another file.");
                    } else {
                        tool(a, info, "Extract Audio");
                    }
                });
            });
        });
    }
    /** Step 21: Reset Tone opens its own screen with
     *  current/previous/history per type; the old blind
     *  one-tap reset is retired. */
    static void openResetTone(MainActivity a) {
        ResetToneScreen.show(a);
    }
    static void addToolSection(MainActivity a, LinearLayout body,
            String title, Object[][] items) {
        body.addView(Ui.spacer(a,24));
        body.addView(sectionTitle(a,title));
        body.addView(Ui.spacer(a,12));
        body.addView(tileGrid(a, items));
    }
    static TextView sectionTitle(MainActivity a,String s){
        return Ui.spacedLabel(a,s,13,a.palette.text,0.08f);
    }
    static View sideTile(MainActivity a,String icon,String label,int color,Runnable click){
        LinearLayout t=Ui.column(a); t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        t.setBackground(Ui.iconTileSurface(a,a.palette,24));
        t.addView(Ui.icon(a,icon,42,color));
        t.addView(Ui.spacer(a,8));
        TextView l=Ui.text(a,label,13.5f,a.palette.text,false); l.setGravity(Gravity.CENTER); t.addView(l);
        t.setContentDescription(label); Ui.ripple(t,a.palette,24);
        Ui.pressable(t);
        t.setOnClickListener(v->{a.hapticTick(v);click.run();});
        return t;
    }
    static View tileGrid(MainActivity a,Object[][] items){
        LinearLayout grid=Ui.column(a);
        for(int i=0;i<items.length;i+=4){
            LinearLayout row=Ui.row(a); row.setGravity(Gravity.TOP);
            for(int j=i;j<i+4;j++){
                if(j>i) row.addView(Ui.hSpacer(a,12));
                if(j<items.length){
                    Object[] it=items[j];
                    row.addView(toolGridTile(a,(String)it[0],(String)it[1],(Integer)it[2],(Boolean)it[3],(Runnable)it[4]));
                } else {
                    View f=new View(a);
                    f.setLayoutParams(new LinearLayout.LayoutParams(0,Ui.dp(a,114),1f));
                    row.addView(f);
                }
            }
            grid.addView(row);
            if(i+4<items.length) grid.addView(Ui.spacer(a,20));
        }
        return grid;
    }
    static View toolGridTile(MainActivity a,String icon,String label,int color,boolean pro,Runnable click){
        LinearLayout t=Ui.column(a);
        // No CENTER_HORIZONTAL on the column: it shrinks the
        // MATCH_PARENT label to wrap width and clips long names
        // (Compress Video) before autoshrink can measure them.
        t.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        FrameLayout box=new FrameLayout(a);
        int cellDp=(a.getResources().getDisplayMetrics().widthPixels/ a.getResources().getDisplayMetrics().density>0? (int)(a.getResources().getDisplayMetrics().widthPixels/a.getResources().getDisplayMetrics().density):360);
        int boxDp=Math.max(52,Math.min(72,(cellDp-76)/4));
        LinearLayout.LayoutParams boxLp=Ui.lp(Ui.dp(a,boxDp),Ui.dp(a,boxDp));
        boxLp.gravity=Gravity.CENTER_HORIZONTAL;
        box.setLayoutParams(boxLp);
        box.setBackground(Ui.iconTileSurface(a,a.palette,20));
        int iconDp=Math.max(36,boxDp*2/3);
        Ui.IconView iv=Ui.icon(a,icon,iconDp,color);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Ui.dp(a,iconDp),Ui.dp(a,iconDp));
        lp.gravity=Gravity.CENTER; box.addView(iv,lp);
        if(pro){
            TextView p=Ui.text(a,"Pro",9,0xFFFFFFFF,true); p.setGravity(Gravity.CENTER);
            p.setBackground(Ui.proPillSurface(a));
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(Ui.dp(a,28),Ui.dp(a,16));
            pp.gravity=Gravity.TOP|Gravity.END; pp.setMargins(0,Ui.dp(a,4),Ui.dp(a,4),0);
            box.addView(p,pp);
        }
        t.addView(box); t.addView(Ui.spacer(a,8));
        TextView l=Ui.text(a,label,12,a.palette.text,false);
        // v1.13.2: two-line centred label, never clipped. One-line
        // autoshrink still cut "Compress Video"/"Compress Audio"
        // at its 9sp floor on the owner's phone; wrapping at the
        // space fits the whole name at a readable 12sp. Two lines
        // are reserved on every tile so rows stay straight.
        l.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.TOP);
        l.setSingleLine(false);
        l.setMaxLines(2);
        l.setMinLines(2);
        l.setEllipsize(null);
        l.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        t.addView(l);
        t.setContentDescription(label+(pro?", Pro, open while testing":""));
        Ui.ripple(t,a.palette,24);
        Ui.pressable(t);
        t.setOnClickListener(v->{a.hapticTick(v);click.run();});
        return t;
    }

    // ------------------------------------------------------------ Home

    static View home(MainActivity a) { return homeV5(a); }
    // ------------------------------------------------------------ Compress hub

    // v1.12.6 duplicate audit: Compress holds ONLY compress
    // shortcuts (intentional) plus saved stats. Every other tool
    // lives in exactly one place on Home; the old VIDEO / AUDIO /
    // MORE repeat of the Home inventory was removed.
    static View compressHub(MainActivity a) {
        LinearLayout col = Ui.column(a);
        // v1.14.10: Compress tab title is "Compress" only;
        // Home keeps "Zyro Compress" (owner direction).
        View head = a.header("Compress", "", true);
        head.setPadding(Ui.dp(a,20), Ui.dp(a,16), Ui.dp(a,20), Ui.dp(a,10));
        col.addView(head);
        LinearLayout body = Ui.column(a);
        body.setPadding(Ui.dp(a,20),Ui.dp(a,6),Ui.dp(a,20),Ui.dp(a,28));
        col.addView(body);
        // v1.14.13: header already says Compress; no duplicate
        // COMPRESS section label, tools start straight away.
        body.addView(tileGrid(a, new Object[][]{
            {"compressVideo","Compress Video",0xFF1A63D9,false,(Runnable)()->quickPick(a)},
            {"platform","Platform",0xFF1B7FD4,false,(Runnable)()->a.pickVideoInfo(info->setup(a,info,"Platform"))},
            {"custom","Custom",0xFF4D94FF,true,(Runnable)()->a.pickVideoInfo(info->setup(a,info,"Custom"))},
            {"scan","Smart Scan",0xFF2F7CF6,false,(Runnable)()->scan(a)},
            {"batch","Batch",0xFF1A63D9,false,(Runnable)()->pickBatch(a)},
            {"audioCompress","Compress Audio",0xFF1A63D9,false,(Runnable)()->openPicker(a,"Compress Audio",true,true,uris->AudioCompressScreen.show(a,uris))},
            {"image","Image",0xFF2F7CF6,false,(Runnable)()->a.openManagerPicker("Select images",FileManager.KIND_IMAGE,true,uris->ImageScreen.show(a,uris,Logic.IMAGE_COMPRESS))},
        }));
        // Real saved stats from finished history, never demo numbers.
        java.util.List<Store.HistoryEntry> history = Store.loadHistory(a);
        // Step 27: signed measured total, same truth as
        // Activity. Bigger outputs count negative, unknown
        // sizes are excluded, never hidden or faked.
        long saved = 0; long savedIn = 0; long savedOut = 0;
        for (Store.HistoryEntry e : history) {
            if (e.inputBytes > 0 && e.outputBytes > 0) {
                saved += e.inputBytes - e.outputBytes;
                savedIn += e.inputBytes;
                savedOut += e.outputBytes;
            }
        }
        int avgPct = savedIn > 0
            ? Logic.savedPercent(savedIn, savedOut) : 0;
        body.addView(Ui.spacer(a,24));
        body.addView(sectionTitle(a,"SAVED"));
        body.addView(Ui.spacer(a,12));
        LinearLayout stats = Ui.row(a);
        stats.setBackground(Ui.cardSurface(a,a.palette,24));
        Ui.softShadow(stats,a.palette,2,24);
        stats.setPadding(Ui.dp(a,18),Ui.dp(a,16),Ui.dp(a,18),Ui.dp(a,16));
        String[][] statData = {
            {savedIn == 0 ? "0 MB"
                : (saved < 0 ? "-" : "")
                    + Logic.formatBytesUnit(
                        Math.abs(saved), "Auto"), "Saved"},
            {String.valueOf(history.size()), "Output"},
            {savedIn == 0 ? "0%"
                : avgPct + "%", "Average saved"}};
        for (int i = 0; i < statData.length; i++) {
            LinearLayout cell = Ui.column(a);
            cell.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cell.addView(Ui.text(a, statData[i][0], 17, a.palette.text, true));
            cell.addView(Ui.text(a, statData[i][1], 11.5f, a.palette.muted, false));
            stats.addView(cell);
        }
        body.addView(stats);
        return a.scroll(col);
    }

    // ------------------------------------------------------------ Activity

    static View activity(MainActivity a) {
        // Step 27: own ActivityScreen on ActivityRepository,
        // the one source of truth for running, waiting,
        // failed and finished jobs from every tool.
        return ActivityScreen.view(a);
    }

    // ------------------------------------------------------------ History

    static String historySort = "Newest";
    static String finishedTool = "All";
    // v1.14.14 dedicated scroll (owner): Output Folder chips
    // and the Output list keep their OWN positions, separate
    // from the Manager positions in FileManager. -1 chip X =
    // never scrolled yet, so first entry still reveals the
    // selected chip fully; after that the row rests exactly
    // where it was left.
    static int outputChipScrollX = -1;
    static int outputListScrollY = 0;

    /** Capture whichever side is outgoing (Manager or Output)
     *  into its own dedicated slot before the holder empties
     *  or the Files page leaves the window. */
    static void captureFilesScroll(View holder) {
        if (!(holder instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) holder;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            FileManager.captureBrowseScroll(child);
            View chip = findTagged(child, "outputChipScroll");
            if (chip != null) {
                outputChipScrollX = chip.getScrollX();
            }
            View list = findTagged(child, "outputListScroll");
            if (list != null) {
                outputListScrollY = list.getScrollY();
            }
        }
    }

    private static View findTagged(View v, String tag) {
        if (v == null) return null;
        if (tag.equals(v.getTag())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View hit = findTagged(g.getChildAt(i), tag);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    static View history(MainActivity a) {
        return files(a, true);
    }

    /** Files tab: Zyro Compress own Files manager.
     *  Name is exactly "Files". Segmented Manager / Finished:
     *  Manager is the Files home (categories, storage, recent)
     *  opening clean lists (breadcrumb, All filter, search,
     *  sort, multi-select, preview, share/open/delete);
     *  Finished shows history outputs. Floating dock clearance
     *  is reserved by mainShell. */
    static View files(MainActivity a) { return files(a, false); }
    static View files(MainActivity a, boolean finishedFirst) {
        LinearLayout page = Ui.column(a);
        LinearLayout head = Ui.column(a);
        // v1.13.9: no side padding on head so the Manager |
        // Output Folder segment runs full width edge-to-edge
        // (owner marked the left/right empty gaps). Title row
        // carries the 8dp sides instead, so title/Pro/gear
        // alignment is unchanged and the header cannot jump.
        head.setPadding(0, Ui.dp(a,10), 0, Ui.dp(a,6));
        // Reference Output Folder feel (v1.13.5): the Output
        // state gets its own title with Pro + gear at the right
        // and no segment row; Manager keeps Files + segment.
        LinearLayout titleRow = Ui.row(a);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        // Fixed 52dp title row in BOTH states (v1.14.18 preview:
        // big Files title once, pink PRO pill): Pro + gear stay
        // visible in Manager too. Hiding them with GONE collapsed
        // the row and made the segment jump up/down (video root).
        titleRow.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 52)));
        titleRow.setPadding(Ui.dp(a,8), 0, Ui.dp(a,8), 0);
        TextView filesTitle = Ui.text(a, "Files", 30,
            a.palette.text, true);
        filesTitle.setSingleLine(true);
        filesTitle.setEllipsize(null);
        // No autosize here: it fought the scroll collapse
        // setTextSize every frame and smeared double title
        // text in the owner video (v1.14.22).
        filesTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(filesTitle);
        TextView outputPro = Ui.text(a, "PRO", 10.5f,
            Color.WHITE, true);
        outputPro.setGravity(Gravity.CENTER);
        outputPro.setBackground(Ui.proPillSurface(a));
        outputPro.setLayoutParams(Ui.lp(Ui.dp(a,52), Ui.dp(a,Ui.TOUCH_MIN))); // 48dp touch, pill look kept by gravity
        outputPro.setContentDescription("Pro");
        Ui.ripple(outputPro, a.palette, 999);
        Ui.pressable(outputPro);
        outputPro.setOnClickListener(v -> {
            a.hapticTick(v); openPremium(a);
        });
        titleRow.addView(outputPro);
        titleRow.addView(Ui.hSpacer(a, 10));
        FrameLayout outputGear = new FrameLayout(a);
        outputGear.setLayoutParams(Ui.lp(Ui.dp(a,Ui.TOUCH_MIN), Ui.dp(a,Ui.TOUCH_MIN)));
        Ui.IconView gearIcon = Ui.icon(a, "settings", 24,
            a.palette.text);
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(
            Ui.dp(a,24), Ui.dp(a,24));
        gearLp.gravity = Gravity.CENTER;
        outputGear.addView(gearIcon, gearLp);
        outputGear.setContentDescription("Settings");
        Ui.ripple(outputGear, a.palette, 999);
        Ui.pressable(outputGear);
        outputGear.setOnClickListener(v -> {
            a.hapticTick(v); openSettings(a);
        });
        titleRow.addView(outputGear);
        head.addView(titleRow);
        // v1.14.29 Samsung: real free space under the big
        // title ("119 GB free"), read live from storage.
        // Space is reserved in both segment states so the
        // header never jumps; Output keeps it invisible.
        TextView freeSpace = Ui.text(a, "", 14,
            a.palette.muted, false);
        freeSpace.setTag("filesFreeSpace");
        freeSpace.setSingleLine(true);
        freeSpace.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 8), 0);
        try {
            StatFs stat = new StatFs(Environment
                .getExternalStorageDirectory().getPath());
            freeSpace.setText(Logic.freeSpaceLabel(
                stat.getAvailableBytes()));
        } catch (Exception e) {
            freeSpace.setText("");
        }
        head.addView(freeSpace);
        head.addView(Ui.spacer(a, 8));
        LinearLayout seg = Ui.row(a);
        seg.setTag("filesSegment");
        seg.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        // Track stays a shade deeper than the white selected
        // pill in both themes (preview), never white on white.
        seg.setBackground(Ui.solid(a, a.palette.dark
            ? a.palette.card : a.palette.chip, 999));
        seg.setPadding(Ui.dp(a,3), Ui.dp(a,3), Ui.dp(a,3), Ui.dp(a,3));
        String[] labels = {"Manager", "Output Folder"};
        TextView[] segBtns = new TextView[2];
        FrameLayout holder = new FrameLayout(a);
        holder.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Runnable[] show = new Runnable[1];
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView b = Ui.text(a, labels[i], 13.5f, a.palette.text, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, 0, 0, 0);
            b.setLayoutParams(new LinearLayout.LayoutParams(0,
                Ui.dp(a, 34), 1f));
            b.setContentDescription(labels[i]);
            Ui.ripple(b, a.palette, 999);
            segBtns[i] = b;
            seg.addView(b);
        }
        final boolean[] finished = {finishedFirst};
        final boolean[] firstShow = {true};
        final int[] showDirection = {0};
        show[0] = () -> {
            for (int i = 0; i < 2; i++) {
                boolean sel = (i == 1) == finished[0];
                segBtns[i].setBackground(sel
                    ? Ui.solid(a, Color.WHITE, 999) : null);
                segBtns[i].setTextColor(sel
                    ? Ui.INK : a.palette.muted);
                if (sel && !firstShow[0]) {
                    Ui.settleIn(segBtns[i], a.motionEnabled());
                }
            }
            filesTitle.setText(finished[0]
                ? "Output Folder" : "Files");
            freeSpace.setVisibility(finished[0]
                ? View.INVISIBLE : View.VISIBLE);
            // Segment always visible; tap switches both ways.
            // Finger swipe on content never switches (v1.14.8).
            head.setVisibility(View.VISIBLE);
            seg.setVisibility(View.VISIBLE);
            outputPro.setVisibility(View.VISIBLE);
            outputGear.setVisibility(View.VISIBLE);
            captureFilesScroll(holder);
            holder.removeAllViews();
            if (finished[0]) {
                // Output keeps the full title; collapse is a
                // Manager scroll behaviour only.
                filesTitle.setTextSize(30);
                titleRow.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, 52)));
            }
            View content = finished[0]
                ? historyFiltered(a)
                : FileManager.createBrowse(a, y -> {
                    // v1.14.42: title size never changes on
                    // scroll. Resizing text every scroll
                    // frame smeared the Files title into a
                    // double/ghost copy (owner video).
                    if (filesTitle.getTextSize()
                            / a.getResources()
                                .getDisplayMetrics().scaledDensity
                            != 30f) {
                        filesTitle.setTextSize(30);
                    }
                }, selecting -> {
                    // v1.14.28 Samsung selection: Files title,
                    // PRO and segment hide, selection header
                    // takes their place, list gets the space.
                    head.setVisibility(selecting
                        ? View.GONE : View.VISIBLE);
                });
            content.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            holder.addView(content);
            // Manager <-> Output Folder: holder emptied above,
            // incoming content one clean translation-only slide
            // at alpha 1 (v1.14.8). Fading the whole manager
            // forced a giant offscreen layer and read as a
            // faded double screen with both chips white.
            Ui.resetTree(content);
            if (!firstShow[0] && showDirection[0] != 0) {
                Ui.listSlideIn(a, content, showDirection[0],
                    a.motionEnabled(), Logic.BROWSE_LIST_SLIDE_DP);
            }
            showDirection[0] = 0;
            firstShow[0] = false;
            // Finished Back -> Manager; Manager folder,
            // selection and search steps come first inside it.
            java.util.function.BooleanSupplier managerBack =
                FileManager.backHandlerFor(content);
            a.setLocalBackHandler(page, () -> {
                if (finished[0]) {
                    finished[0] = false;
                    showDirection[0] = -1;
                    show[0].run();
                    return true;
                }
                return managerBack != null
                    && managerBack.getAsBoolean();
            });
            a.attachDockScroll(content, a.dockView);
            a.showDock();
        };
        // Segment taps toggle: Manager button -> manager, Finished -> finished.
        segBtns[0].setOnClickListener(v -> {
            a.hapticTick(v);
            if (finished[0]) {
                finished[0] = false; showDirection[0] = -1;
                show[0].run();
            }});
        segBtns[1].setOnClickListener(v -> {
            a.hapticTick(v);
            if (!finished[0]) {
                finished[0] = true; showDirection[0] = 1;
                show[0].run();
            }});
        head.addView(seg);
        page.addView(head);
        page.addView(holder);
        page.addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(
                        View v) {}
                @Override public void onViewDetachedFromWindow(
                        View v) {
                    captureFilesScroll(holder);
                }
            });
        show[0].run();
        return page;
    }


    /** Simple menu row: name + count, selected only subtle
     *  highlight and bold. No tickmark (owner direction). */
    static View menuToolRow(MainActivity a, String label,
                            int count, boolean selected,
                            Runnable click) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // v1.14.41: compact Samsung menu row, same as
        // every other popup menu: 42dp, blue selected
        // tint only, no tick.
        row.setPadding(Ui.dp(a,10), 0, Ui.dp(a,10), 0);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Logic.MENU_ROW_DP)));
        if (selected) {
            row.setBackground(Ui.tintSurface(a, a.palette,
                Ui.SELECTION_BLUE, 14));
        }
        TextView name = Ui.text(a, label,
            Logic.MENU_TEXT_SP, a.palette.text, selected);
        name.setSingleLine(true);
        name.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(name);
        if (count >= 0) {
            row.addView(Ui.text(a, String.valueOf(count),
                12.5f, a.palette.muted, false));
        }
        row.setContentDescription(label
            + (count >= 0 ? ", " + count + " files" : "")
            + (selected ? ", selected" : ""));
        Ui.ripple(row, a.palette, 14);
        Ui.pressable(row);
        row.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
        return row;
    }

    /** Output Folder list (always embedded in Files; the
     *  old non-embedded history screen is dead code, removed
     *  v1.14.31). */
    static View historyFiltered(MainActivity a) {
        LinearLayout page = Ui.column(a);
        LinearLayout col = padded(a, Ui.column(a));
        // Gallery grid edge-to-edge; chips keep their inset.
        // Dock clearance inside the content (v1.14.33 scroll
        // fix), same 122dp as Manager.
        col.setPadding(0, 0, 0, Ui.dp(a, 122));
        // Declared before the chips so a chip tap can re-render
        // only the list in place (v1.13.6), never rebuild the
        // whole screen and reset the chip scroll to zero.
        Runnable[] renderListRef = new Runnable[1];
        final int[] listDirection = {0};
        final java.util.function.BiConsumer<String, Integer>[]
            selectToolRef = new java.util.function.BiConsumer[1];
        // Live converting row views, updated in place per
        // percent; a running-state flip re-renders the list so
        // the converting row becomes the converted row.
        final android.widget.ProgressBar[] convertingBar =
            new android.widget.ProgressBar[1];
        final TextView[] convertingStatus = new TextView[1];
        final View[] chipBarRef = new View[1];
        final boolean[] wasRunning = {a.jobRunning
            || a.currentJob != null};
        final boolean[] justConverted = {false};
        {
            // Reference Output Folder (v1.13.5): hamburger/list
            // menu fixed at the left, then All + every tool chip
            // in one perfect side-scrolling row. Canonical tool
            // names always show, even before that tool has an
            // output; stored labels not in the list follow after.
            java.util.LinkedHashSet<String> toolSet =
                new java.util.LinkedHashSet<>();
            // Step 31: canonical filters from Logic, every
            // tool that writes a file incl. Batch and image
            // Resize/Convert (were missing before).
            String[] outputTools = Logic.OUTPUT_TOOL_FILTERS;
            for (String tool : outputTools) toolSet.add(tool);
            for (Store.HistoryEntry e : Store.loadHistory(a)) {
                if (e.tool != null && !e.tool.trim().isEmpty()) {
                    // Recorded internal names map to their
                    // canonical chip; no duplicate chips.
                    toolSet.add(Logic.canonicalOutputChip(
                        e.tool, e.title));
                }
            }
            if (!toolSet.contains(finishedTool)) finishedTool = "All";
            LinearLayout chipBar = Ui.row(a);
            chipBar.setGravity(Gravity.CENTER_VERTICAL);
            chipBar.setPadding(0, Ui.dp(a, 2),
                0, Ui.dp(a, 2));
            FrameLayout menuBtn = new FrameLayout(a);
            menuBtn.setTag("outputMenuSlot");
            // Fixed opaque slot: chips scroll in their own area
            // after this button and can never paint under it.
            menuBtn.setBackground(Ui.solid(a, a.palette.bgTop, 999));
            menuBtn.setLayoutParams(Ui.lp(Ui.dp(a,48), Ui.dp(a,48)));
            Ui.IconView menuIcon = Ui.icon(a, "menu", 24,
                a.palette.text);
            FrameLayout.LayoutParams menuLp =
                new FrameLayout.LayoutParams(Ui.dp(a,24), Ui.dp(a,24));
            menuLp.gravity = Gravity.CENTER;
            // v1.14.33 owner video: the hamburger icon was
            // created but never added, so Output showed an
            // empty slot where the menu button belongs (the
            // tap still worked on invisible space). Add it.
            menuBtn.addView(menuIcon, menuLp);
            Ui.ripple(menuBtn, a.palette, 999);
            Ui.pressable(menuBtn);
            menuBtn.setContentDescription("Choose tool");
            menuBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                LinearLayout body = Ui.column(a);
                Dialog[] menuRef = new Dialog[1];
                // Small menu card (owner confirmed preview):
                // simple name + count rows in its own scroll,
                // selected highlight only, no tickmark. Sort
                // row separated at the bottom.
                java.util.List<Store.HistoryEntry> history =
                    Store.loadHistory(a);
                LinearLayout toolList = Ui.column(a);
                for (String label : toolSet) {
                    final String chosen = label;
                    int count = 0;
                    for (Store.HistoryEntry e : history) {
                        if (Logic.outputLabelMatches(chosen,
                                e.tool, e.title)) {
                            count++;
                        }
                    }
                    toolList.addView(menuToolRow(a, chosen,
                        count, chosen.equals(finishedTool), () -> {
                            if (menuRef[0] != null) menuRef[0].dismiss();
                            if (selectToolRef[0] != null) {
                                java.util.List<String> order =
                                    new ArrayList<>(toolSet);
                                selectToolRef[0].accept(chosen,
                                    Logic.slideDirection(
                                        order.indexOf(finishedTool),
                                        order.indexOf(chosen)));
                            }
                        }));
                }
                View toolScroll = Ui.cappedScroll(a, toolList, 210);
                toolScroll.setVerticalScrollBarEnabled(false);
                body.addView(toolScroll);
                View sortDiv = new View(a);
                sortDiv.setBackgroundColor(a.palette.cardBorder);
                LinearLayout.LayoutParams sdlp =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, Ui.dp(a, 1)));
                sdlp.setMargins(0, Ui.dp(a, 6), 0, Ui.dp(a, 2));
                sortDiv.setLayoutParams(sdlp);
                body.addView(sortDiv);
                // Sort scrolls left/right with < > arrows
                // (owner marked screenshot): no expansion, menu
                // stays open, list re-renders in place behind
                // it, no tickmark.
                LinearLayout sortRow = Ui.row(a);
                sortRow.setTag("outputSortRow");
                sortRow.setGravity(Gravity.CENTER_VERTICAL);
                sortRow.setPadding(Ui.dp(a,10), 0, Ui.dp(a,4), 0);
                sortRow.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 44)));
                sortRow.addView(Ui.text(a, "Sort:",
                    Logic.MENU_TEXT_SP, a.palette.text, false));
                TextView sortValue = Ui.text(a, historySort,
                    Logic.MENU_TEXT_SP,
                    a.palette.text, true);
                sortValue.setTag("outputSortValue");
                sortValue.setGravity(Gravity.CENTER);
                sortValue.setSingleLine(true);
                sortValue.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                java.util.function.IntConsumer cycleSort = dir -> {
                    historySort = Logic.cycleHistorySort(
                        historySort, dir);
                    sortValue.setText(historySort);
                    sortRow.setContentDescription("Sort, "
                        + historySort);
                    sortValue.animate().cancel();
                    sortValue.setTranslationX(0f);
                    sortValue.setAlpha(1f);
                    if (renderListRef[0] != null) {
                        renderListRef[0].run();
                    }
                };
                TextView sortPrev = Ui.text(a, "\u2039", 22,
                    a.palette.muted, false);
                sortPrev.setTag("outputSortPrev");
                sortPrev.setGravity(Gravity.CENTER);
                sortPrev.setContentDescription("Previous sort");
                sortPrev.setLayoutParams(new LinearLayout
                    .LayoutParams(Ui.dp(a, Ui.TOUCH_MIN), Ui.dp(a, Ui.TOUCH_MIN)));
                Ui.ripple(sortPrev, a.palette, 13);
                Ui.pressable(sortPrev);
                sortPrev.setOnClickListener(sv -> {
                    a.hapticTick(sv);
                    cycleSort.accept(-1);
                });
                TextView sortNext = Ui.text(a, "\u203a", 22,
                    a.palette.muted, false);
                sortNext.setTag("outputSortNext");
                sortNext.setGravity(Gravity.CENTER);
                sortNext.setContentDescription("Next sort");
                sortNext.setLayoutParams(new LinearLayout
                    .LayoutParams(Ui.dp(a, Ui.TOUCH_MIN), Ui.dp(a, Ui.TOUCH_MIN)));
                Ui.ripple(sortNext, a.palette, 13);
                Ui.pressable(sortNext);
                sortNext.setOnClickListener(sv -> {
                    a.hapticTick(sv);
                    cycleSort.accept(1);
                });
                sortRow.addView(sortPrev);
                sortRow.addView(sortValue);
                sortRow.addView(sortNext);
                sortRow.setContentDescription("Sort, "
                    + historySort + ". Swipe left or right");
                // Finger swipe is the interaction (owner
                // correction): swipe left = next sort, swipe
                // right = previous. Value follows the finger,
                // then settles; short drags spring back with
                // no change. Horizontal wins on this row so
                // the menu scroll never fights it. The < >
                // hints stay tappable as an extra.
                final float[] sortTouch = new float[3];
                final boolean[] sortSwiping = {false};
                sortRow.setOnTouchListener((sv, e) -> {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            sortTouch[0] = e.getX();
                            sortTouch[1] = e.getY();
                            sortTouch[2] = 0f;
                            sortSwiping[0] = false;
                            sortValue.animate().cancel();
                            return true;
                        case android.view.MotionEvent.ACTION_MOVE: {
                            float dx = e.getX() - sortTouch[0];
                            float dy = e.getY() - sortTouch[1];
                            if (!sortSwiping[0]
                                    && Math.abs(dx) > Ui.dp(a, 10)
                                    && Math.abs(dx) > Math.abs(dy)) {
                                sortSwiping[0] = true;
                                if (sv.getParent() != null) {
                                    sv.getParent()
                                        .requestDisallowInterceptTouchEvent(
                                            true);
                                }
                            }
                            if (sortSwiping[0]) {
                                sortTouch[2] = dx;
                                float max = Ui.dp(a, 56);
                                sortValue.setTranslationX(
                                    Math.max(-max,
                                        Math.min(max, dx * 0.7f)));
                                sortValue.setAlpha(1f);
                            }
                            return true;
                        }
                        case android.view.MotionEvent.ACTION_UP:
                        case android.view.MotionEvent.ACTION_CANCEL: {
                            float dx = sortTouch[2];
                            if (sv.getParent() != null) {
                                sv.getParent()
                                    .requestDisallowInterceptTouchEvent(
                                        false);
                            }
                            if (sortSwiping[0]
                                    && Math.abs(dx) >= Ui.dp(a, 40)
                                    && e.getActionMasked()
                                        == android.view.MotionEvent
                                            .ACTION_UP) {
                                a.hapticTick(sv);
                                cycleSort.accept(dx < 0 ? 1 : -1);
                            } else {
                                sortValue.animate().cancel();
                                sortValue.setTranslationX(0f);
                                sortValue.setAlpha(1f);
                            }
                            sortSwiping[0] = false;
                            return true;
                        }
                        default:
                            return false;
                    }
                });
                body.addView(sortRow);
                menuRef[0] = menuCardDialog(a, "Choose tool",
                    body, menuBtn);
            });
            chipBar.addView(menuBtn);
            // v1.13.6 chip scroll root-cause fix: proper clip
            // (chips can never paint over the menu button or
            // each other), no fading edge eating text, smooth
            // fling, and selection handled IN PLACE below.
            // The old tap rebuilt the whole Files screen, which
            // reset scrollX to 0, jumped the row and overlapped
            // chip text during the rebuild frame.
            // Axis-lock state, declared before the strip so its
            // dispatchTouchEvent can see every touch, including
            // drags starting on a chip (a chip consumes DOWN, so
            // a plain OnTouchListener on the strip never fires).
            final boolean[] chipFingerDown = {false};
            final float[] chipDown = new float[2];
            final int chipSlop = android.view.ViewConfiguration
                .get(a).getScaledTouchSlop();
            final android.os.Handler chipSnapHandler =
                new android.os.Handler(
                    android.os.Looper.getMainLooper());
            final Runnable[] chipSnapRef = new Runnable[1];
            HorizontalScrollView hsv = new HorizontalScrollView(a) {
                @Override public boolean dispatchTouchEvent(
                        android.view.MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            chipDown[0] = e.getX();
                            chipDown[1] = e.getY();
                            chipFingerDown[0] = true;
                            if (chipSnapRef[0] != null) {
                                chipSnapHandler.removeCallbacks(
                                    chipSnapRef[0]);
                            }
                            break;
                        case android.view.MotionEvent.ACTION_MOVE: {
                            int axis = Logic.chipDragAxis(
                                e.getX() - chipDown[0],
                                e.getY() - chipDown[1], chipSlop);
                            if (axis != 0 && getParent() != null) {
                                getParent()
                                    .requestDisallowInterceptTouchEvent(
                                        axis > 0);
                            }
                            break;
                        }
                        case android.view.MotionEvent.ACTION_UP:
                        case android.view.MotionEvent.ACTION_CANCEL:
                            chipFingerDown[0] = false;
                            outputChipScrollX = getScrollX();
                            if (getParent() != null) {
                                getParent()
                                    .requestDisallowInterceptTouchEvent(
                                        false);
                            }
                            if (chipSnapRef[0] != null) {
                                chipSnapHandler.removeCallbacks(
                                    chipSnapRef[0]);
                                chipSnapHandler.postDelayed(
                                    chipSnapRef[0], 140);
                            }
                            break;
                        default:
                            break;
                    }
                    return super.dispatchTouchEvent(e);
                }
            };
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            hsv.setSmoothScrollingEnabled(true);
            hsv.setClipChildren(true);
            hsv.setClipToPadding(true);
            hsv.setFadingEdgeLength(0);
            // v1.14.20 (owner): inside Output Folder the chip
            // strip scrolls ONLY left/right under the finger.
            // No nested scrolling hand-off to the vertical list,
            // and the axis lock below stops the parent list
            // intercepting a sideways drag (and frees a vertical
            // drag to the list, strip untouched).
            hsv.setNestedScrollingEnabled(false);
            hsv.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout chipRow = Ui.row(a);
            chipRow.setClipChildren(true);
            chipRow.setClipToPadding(true);
            chipRow.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 8), 0);
            java.util.LinkedHashMap<String, TextView> chipViews =
                new java.util.LinkedHashMap<>();
            for (String tool : toolSet) {
                TextView chip = Ui.chip(a, a.palette, tool,
                    tool.equals(finishedTool), v -> {
                        if (tool.equals(finishedTool)) return;
                        java.util.List<String> order =
                            new ArrayList<>(toolSet);
                        if (selectToolRef[0] != null) {
                            selectToolRef[0].accept(tool,
                                Logic.slideDirection(
                                    order.indexOf(finishedTool),
                                    order.indexOf(tool)));
                        }
                    });
                chip.setSingleLine(true);
                chip.setEllipsize(null);
                // v1.14.31: real 48dp touch / 40dp drawn chip.
                // The old 40dp height shrank the drawn pill
                // to 32dp inside its slim inset.
                LinearLayout.LayoutParams chipLp =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Ui.dp(a, 48));
                chipLp.setMargins(0, 0, Ui.dp(a, 8), 0);
                chip.setLayoutParams(chipLp);
                chip.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
                chipViews.put(tool, chip);
                chipRow.addView(chip);
            }
            hsv.addView(chipRow);
            hsv.setTag("outputChipScroll");
            chipBar.addView(hsv);
            // Selected chip is ALWAYS fully visible (owner
            // screenshots: "Quick Compress" rested clipped
            // behind the hamburger showing only "Compress").
            // Reveal aligns the chip's left edge just after the
            // fixed menu slot instead of centring, which could
            // rest with the chip half cut at the left edge.
            final int chipInset = Ui.dp(a, 4);
            final boolean[] chipProgrammatic = {false};
            java.util.function.BiConsumer<TextView, Boolean>
                revealChip = (sel, smooth) -> {
                    if (sel == null || hsv.getWidth() <= 0) return;
                    int maxScroll = Math.max(0,
                        chipRow.getWidth() - hsv.getWidth());
                    // Smallest move that rests the chip FULLY
                    // visible; an already visible chip never
                    // makes the row jump.
                    int target = Logic.chipRevealTarget(
                        hsv.getScrollX(), hsv.getWidth(),
                        sel.getLeft(), sel.getRight(),
                        chipInset, maxScroll);
                    if (target == hsv.getScrollX()) return;
                    chipProgrammatic[0] = true;
                    if (smooth) hsv.smoothScrollTo(target, 0);
                    else hsv.scrollTo(target, 0);
                    chipSnapHandler.postDelayed(
                        () -> chipProgrammatic[0] = false,
                        smooth ? 450 : 80);
                };
            // Snap at rest: a manual chip fling never settles
            // with a chip half-clipped at the hamburger edge;
            // the row eases to the nearest chip start. The far
            // end is left alone so the last chips stay reachable.
            Runnable snapChips = () -> {
                if (chipProgrammatic[0] || chipFingerDown[0]) return;
                int maxScroll = Math.max(0,
                    chipRow.getWidth() - hsv.getWidth());
                int x = hsv.getScrollX();
                if (x <= 0 || x >= maxScroll) return;
                int best = x; int bestDiff = Integer.MAX_VALUE;
                for (TextView chip : chipViews.values()) {
                    int t = Math.max(0, Math.min(maxScroll,
                        chip.getLeft() - chipInset));
                    int d = Math.abs(t - x);
                    if (d < bestDiff) { bestDiff = d; best = t; }
                }
                if (bestDiff > 1) {
                    chipProgrammatic[0] = true;
                    hsv.smoothScrollTo(best, 0);
                    chipSnapHandler.postDelayed(
                        () -> chipProgrammatic[0] = false, 450);
                }
            };
            chipSnapRef[0] = snapChips;
            hsv.setOnScrollChangeListener(
                (v, scrollX, scrollY, oldX, oldY) -> {
                    // Dedicated position saved live, so the strip
                    // rests where it was left on EVERY exit path,
                    // not only the Manager/Output switch capture.
                    outputChipScrollX = scrollX;
                    if (chipProgrammatic[0]) return;
                    chipSnapHandler.removeCallbacks(snapChips);
                    chipSnapHandler.postDelayed(snapChips, 140);
                });
            // Entering Output: remembered selection starts fully
            // in view before first draw, then re-checked after
            // layout settles so no clipped chip can rest.
            TextView initialSel = chipViews.get(finishedTool);
            if (outputChipScrollX >= 0) {
                // Dedicated position: rest exactly where the
                // Output chip row was left, never re-revealed
                // to the selected chip and never touched by
                // the Manager row.
                final int x = outputChipScrollX;
                hsv.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver
                            .OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            hsv.getViewTreeObserver()
                                .removeOnPreDrawListener(this);
                            hsv.scrollTo(x, 0);
                            return true;
                        }
                    });
                hsv.post(() -> hsv.scrollTo(x, 0));
            } else if (initialSel != null) {
                hsv.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver
                            .OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            hsv.getViewTreeObserver()
                                .removeOnPreDrawListener(this);
                            revealChip.accept(initialSel, false);
                            return true;
                        }
                    });
                hsv.post(() -> revealChip.accept(initialSel, false));
            }
            // v1.14.33: chips + hamburger are fixed chrome
            // above the list (Samsung way), not inside the
            // scrolling column where they scrolled away and
            // looked ghayab. chipBarRef is added to the page
            // before the scroll view below.
            chipBarRef[0] = chipBar;
            // One selection path for chip tap, Select Label
            // sheet and content swipe: restyle in place, slide
            // the content in the direction of travel, scroll
            // the selected chip into view. Row never rebuilt.
            selectToolRef[0] = (tool, direction) -> {
                if (tool == null || tool.equals(finishedTool)) {
                    return;
                }
                finishedTool = tool;
                for (java.util.Map.Entry<String, TextView> e
                        : chipViews.entrySet()) {
                    Ui.styleChip(e.getValue(), a.palette,
                        e.getKey().equals(finishedTool));
                }
                listDirection[0] = direction;
                if (renderListRef[0] != null) {
                    renderListRef[0].run();
                }
                TextView sel = chipViews.get(tool);
                if (sel != null) {
                    hsv.post(() -> revealChip.accept(sel, true));
                }
            };
        }
        col.addView(Ui.spacer(a, 6));

        LinearLayout listHolder = Ui.column(a);
        // Output label switch (v1.14.8 audit, same class as
        // Manager chips): renderList removes old rows first,
        // incoming list one clean slide at alpha 1, never an
        // alpha fade over the whole grid.
        Runnable slideList = () -> {
            int direction = listDirection[0];
            listDirection[0] = 0;
            if (direction == 0) return;
            Ui.listSlideIn(a, listHolder, direction,
                a.motionEnabled(), Logic.BROWSE_LIST_SLIDE_DP);
        };

        // In-place list render after delete/chip tap.
        Runnable renderList = () -> {
            listHolder.removeAllViews();
            List<Store.HistoryEntry> all = Store.loadHistory(a);
            List<Store.HistoryEntry> shown = new ArrayList<>();
            for (Store.HistoryEntry e : all) {
                String entryTool = e.tool == null ? ""
                    : e.tool.trim();
                boolean match = Logic.outputLabelMatches(
                    finishedTool, entryTool, e.title);
                if (match) shown.add(e);
            }
            shown.sort((x, y) -> Logic.historySortCompare(
                historySort, x.timeMs, x.inputBytes, x.outputBytes,
                y.timeMs, y.inputBytes, y.outputBytes));
            convertingBar[0] = null;
            convertingStatus[0] = null;
            // Background converting row (reference): a running
            // or waiting job stays visible at the top of Output
            // Folder with live progress, even after leaving the
            // tool screen. The foreground notification carries
            // the same progress outside the app.
            boolean converting = a.currentJob != null
                || a.jobRunning || !a.jobQueue.isEmpty();
            if (converting) {
                LinearLayout rows = Ui.column(a);
                rows.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
                    Ui.dp(a, 8), Ui.dp(a, 6));
                if (a.currentJob != null) {
                    LinearLayout card = Ui.card(a, a.palette);
                    card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                        Ui.dp(a, 14), Ui.dp(a, 12));
                    LinearLayout top = Ui.row(a);
                    top.setGravity(Gravity.CENTER_VERTICAL);
                    top.addView(Ui.iconTile2(a, a.palette,
                        "compressVideo", 40));
                    top.addView(Ui.hSpacer(a, 12));
                    LinearLayout textCol = Ui.column(a);
                    textCol.setLayoutParams(
                        new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f));
                    TextView name = Ui.text(a,
                        a.currentJob.info.name, 14,
                        a.palette.text, true);
                    name.setSingleLine(true);
                    name.setEllipsize(
                        android.text.TextUtils.TruncateAt.END);
                    textCol.addView(name);
                    String status = a.jobStatus == null
                            || a.jobStatus.isEmpty()
                        ? Logic.jobStatusFor(
                            a.currentJob.toolLabel)
                        : a.jobStatus;
                    convertingStatus[0] = Ui.text(a,
                        status + " \u00b7 " + a.jobProgress + "%",
                        12, a.palette.muted, false);
                    textCol.addView(convertingStatus[0]);
                    top.addView(textCol);
                    TextView cancel = Ui.tonalButton(a, a.palette,
                        "Cancel", v -> a.cancelJob());
                    top.addView(cancel);
                    card.addView(top);
                    card.addView(Ui.spacer(a, 10));
                    convertingBar[0] =
                        new android.widget.ProgressBar(a, null,
                            android.R.attr
                                .progressBarStyleHorizontal);
                    convertingBar[0].setMax(100);
                    convertingBar[0].setProgress(
                        Math.max(0, Math.min(100, a.jobProgress)));
                    convertingBar[0].setLayoutParams(Ui.lp(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, 6)));
                    card.addView(convertingBar[0]);
                    card.setContentDescription("Converting "
                        + a.currentJob.info.name);
                    rows.addView(card);
                }
                synchronized (a.jobQueue) {
                    for (MainActivity.QueuedJob q : a.jobQueue) {
                        TextView waiting = Ui.text(a,
                            "Waiting \u00b7 " + q.info.name,
                            12.5f, a.palette.muted, false);
                        waiting.setSingleLine(true);
                        waiting.setEllipsize(android.text.TextUtils
                            .TruncateAt.END);
                        waiting.setPadding(Ui.dp(a, 6),
                            Ui.dp(a, 8), Ui.dp(a, 6), 0);
                        rows.addView(waiting);
                    }
                }
                listHolder.addView(rows);
            }
            // Converted row: the file that just finished while
            // Output was open, named plainly above the grid.
            if (justConverted[0] && !shown.isEmpty()) {
                Store.HistoryEntry done = shown.get(0);
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                    Ui.dp(a, 14), Ui.dp(a, 12));
                LinearLayout.LayoutParams cardLp = Ui.matchWrap();
                cardLp.setMargins(Ui.dp(a, 8), Ui.dp(a, 6),
                    Ui.dp(a, 8), Ui.dp(a, 6));
                card.setLayoutParams(cardLp);
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(Ui.iconTile2(a, a.palette, "check",
                    40));
                row.addView(Ui.hSpacer(a, 12));
                LinearLayout textCol = Ui.column(a);
                textCol.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, done.title, 14,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                textCol.addView(name);
                textCol.addView(Ui.text(a, "Converted \u00b7 "
                    + Logic.formatBytes(done.outputBytes),
                    12, a.palette.muted, false));
                row.addView(textCol);
                card.addView(row);
                card.setContentDescription(
                    "Converted " + done.title);
                listHolder.addView(card);
            }
            if (shown.isEmpty() && !converting) {
                // Reference empty state: illustration + one line,
                // centred in the space under the chips. No extra
                // button fighting the calm empty screen.
                LinearLayout empty = Ui.column(a);
                empty.setGravity(Gravity.CENTER);
                int emptyH = Math.max(Ui.dp(a, 420),
                    a.getResources().getDisplayMetrics().heightPixels
                        - Ui.dp(a, 330));
                empty.setMinimumHeight(emptyH);
                empty.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), 0);
                Ui.FilesEmptyArtView art =
                    new Ui.FilesEmptyArtView(a, a.palette);
                LinearLayout.LayoutParams artLp = Ui.lp(
                    Ui.dp(a, 250), Ui.dp(a, 230));
                artLp.gravity = Gravity.CENTER_HORIZONTAL;
                art.setLayoutParams(artLp);
                empty.addView(art);
                TextView none = Ui.text(a, "No finished task.",
                    15, a.palette.muted, false);
                none.setGravity(Gravity.CENTER);
                empty.addView(none);
                listHolder.addView(empty);
                slideList.run();
                return;
            }
            // Gallery grid (v1.12.8): date sections + 4 columns,
            // same as the Manager. Tap opens the action sheet
            // (Share / Open / Delete), PASS badge stays visible.
            boolean groupByDate = "Newest".equals(historySort)
                || "Oldest".equals(historySort);
            long lastDay = Long.MIN_VALUE;
            LinearLayout gridRow = null;
            int gridCount = 0;
            int cellH = Math.max(Ui.dp(a, 72),
                (a.getResources().getDisplayMetrics().widthPixels
                    - Ui.dp(a, 6)) / 4);
            for (Store.HistoryEntry e : shown) {
                if (groupByDate) {
                    long day = Logic.galleryDayKey(e.timeMs,
                        java.util.TimeZone.getDefault()
                            .getOffset(e.timeMs));
                    if (day != lastDay) {
                        // Pad the previous section's last row
                        // BEFORE the new header. Without this a
                        // lone Today file (weight 1, no spacers)
                        // stretched across all 4 columns and its
                        // thumbnail centre-cropped into a tall
                        // cropped strip (owner screenshot).
                        if (gridRow != null && gridCount > 0
                                && gridCount < 4) {
                            for (int i = gridCount; i < 4; i++) {
                                View pad = new View(a);
                                LinearLayout.LayoutParams padLp =
                                    new LinearLayout.LayoutParams(
                                        0, cellH, 1f);
                                padLp.setMargins(0, 0,
                                    Ui.dp(a, i >= 3 ? 0 : 2), 0);
                                pad.setLayoutParams(padLp);
                                gridRow.addView(pad);
                            }
                        }
                        lastDay = day;
                        gridRow = null;
                        gridCount = 0;
                        long today = Logic.galleryDayKey(
                            System.currentTimeMillis(),
                            java.util.TimeZone.getDefault().getOffset(
                                System.currentTimeMillis()));
                        String fmt = new SimpleDateFormat("d MMM",
                            Locale.US).format(new Date(e.timeMs));
                        TextView head = Ui.text(a,
                            Logic.galleryDateLabel(day, today, fmt),
                            17, a.palette.text, true);
                        head.setPadding(Ui.dp(a, 12), Ui.dp(a, 16),
                            Ui.dp(a, 16), Ui.dp(a, 8));
                        listHolder.addView(head);
                    }
                }
                if (gridRow == null || gridCount >= 4) {
                    gridRow = Ui.row(a);
                    gridRow.setPadding(0, 0, 0, Ui.dp(a, 2));
                    listHolder.addView(gridRow);
                    gridCount = 0;
                }
                String entryType = Logic.historyType(e.title);
                String mime = "GIF".equals(entryType) ? "image/gif"
                    : "Audio".equals(entryType) ? "audio/mp4"
                    : "Image".equals(entryType) ? "image/jpeg"
                    : "video/mp4";
                FrameLayout cell = new FrameLayout(a);
                LinearLayout.LayoutParams cellLp =
                    new LinearLayout.LayoutParams(0, cellH, 1f);
                // Gap only between cells; last column touches
                // the right edge (v1.14.30 full-width grid).
                cellLp.setMargins(0, 0,
                    Ui.dp(a, gridCount >= 3 ? 0 : 2), 0);
                cell.setLayoutParams(cellLp);
                cell.setBackground(Ui.solid(a, a.palette.chip, 0));
                cell.setClipChildren(true);
                cell.setClipToPadding(true);
                cell.setClickable(true);
                Ui.foregroundRipple(cell, 0);
                cell.setContentDescription(e.title);
                if (e.outputUri != null && !e.outputUri.isEmpty()) {
                    // Fallback icon behind the thumbnail: visible
                    // only when the real frame truly cannot load,
                    // never a blank dark cell (v1.14.9).
                    Ui.IconView fallback = Ui.icon(a,
                        "Image".equals(entryType)
                            || "GIF".equals(entryType)
                            ? "image" : "video",
                        30, a.palette.muted);
                    FrameLayout.LayoutParams fLp =
                        new FrameLayout.LayoutParams(Ui.dp(a, 30),
                            Ui.dp(a, 30), Gravity.CENTER);
                    fLp.bottomMargin = Ui.dp(a, 20);
                    cell.addView(fallback, fLp);
                    ImageView thumb = a.thumbView(
                        Uri.parse(e.outputUri), 120, 120, e.title,
                        "Audio".equals(entryType) ? "audio"
                            : "Image".equals(entryType)
                                || "GIF".equals(entryType)
                                ? "image" : "video");
                    thumb.setBackground(null);
                    thumb.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                    cell.addView(thumb);
                    // Filename small one line at the bottom on
                    // every Output cell, thumbnail or not.
                    TextView nm = Ui.text(a, e.title, 10,
                        Color.WHITE, false);
                    nm.setTag("cellName");
                    nm.setSingleLine(true);
                    nm.setEllipsize(
                        android.text.TextUtils.TruncateAt.END);
                    nm.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x00000000, 0x99000000}));
                    nm.setPadding(Ui.dp(a, 6), Ui.dp(a, 12),
                        Ui.dp(a, 6), Ui.dp(a, 4));
                    cell.addView(nm, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM));
                } else {
                    Ui.IconView icon = Ui.icon(a,
                        "Audio".equals(entryType) ? "music" : "history",
                        30, a.palette.muted);
                    FrameLayout.LayoutParams iLp =
                        new FrameLayout.LayoutParams(Ui.dp(a, 30),
                            Ui.dp(a, 30), Gravity.CENTER);
                    iLp.bottomMargin = Ui.dp(a, 20);
                    cell.addView(icon, iLp);
                    // Same gallery-clean name as Manager: one
                    // small line on a subtle bottom gradient,
                    // never two bold lines over the cell.
                    TextView nm = Ui.text(a, e.title, 10,
                        Color.WHITE, false);
                    nm.setTag("cellName");
                    nm.setSingleLine(true);
                    nm.setEllipsize(
                        android.text.TextUtils.TruncateAt.END);
                    nm.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x00000000, 0x99000000}));
                    nm.setPadding(Ui.dp(a, 6), Ui.dp(a, 12),
                        Ui.dp(a, 6), Ui.dp(a, 4));
                    cell.addView(nm, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM));
                }
                TextView size = Ui.text(a,
                    Logic.formatBytes(e.outputBytes), 10.5f,
                    Color.WHITE, true);
                size.setBackground(Ui.solid(a, 0x99000000, 6));
                size.setPadding(Ui.dp(a, 5), Ui.dp(a, 1),
                    Ui.dp(a, 5), Ui.dp(a, 1));
                FrameLayout.LayoutParams sLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.START);
                boolean hasThumb = e.outputUri != null
                    && !e.outputUri.isEmpty()
                    && !"Audio".equals(entryType);
                sLp.setMargins(Ui.dp(a, 5), 0, 0,
                    Ui.dp(a, 26));
                cell.addView(size, sLp);
                // Step 31: tool name + saved percent on
                // every Output cell, honest both ways.
                String savedLabel = Logic.outputSavedLabel(
                    e.inputBytes, e.outputBytes);
                String toolName = e.tool == null
                        || e.tool.trim().isEmpty()
                    ? "Finished" : Logic.canonicalOutputChip(
                        e.tool, e.title);
                TextView toolPill = Ui.text(a,
                    savedLabel.isEmpty() ? toolName
                        : toolName + "\n" + savedLabel,
                    9.5f, Color.WHITE, true);
                toolPill.setMaxLines(2);
                toolPill.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                toolPill.setBackground(Ui.solid(a,
                    0x99000000, 6));
                toolPill.setPadding(Ui.dp(a, 5),
                    Ui.dp(a, 1), Ui.dp(a, 5), Ui.dp(a, 1));
                FrameLayout.LayoutParams tLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.START);
                tLp.setMargins(Ui.dp(a, 5), Ui.dp(a, 5),
                    Ui.dp(a, e.pass != null ? 44 : 5), 0);
                cell.addView(toolPill, tLp);
                cell.setContentDescription(e.title + ", "
                    + toolName
                    + (savedLabel.isEmpty() ? ""
                        : ", " + savedLabel)
                    + (e.pass != null
                        ? (e.pass ? ", PASS" : ", OVER") : ""));
                if (e.pass != null) {
                    View badge = Ui.passBadge(a, a.palette, e.pass);
                    FrameLayout.LayoutParams bLp =
                        new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP | Gravity.END);
                    bLp.setMargins(0, Ui.dp(a, 5), Ui.dp(a, 5), 0);
                    cell.addView(badge, bLp);
                }
                cell.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (openOutputGallery(a, shown, e,
                            () -> {
                                if (renderListRef[0] != null) {
                                    renderListRef[0].run();
                                }
                            })) {
                        return;
                    }
                    LinearLayout body = Ui.column(a);
                    body.addView(Ui.text(a, e.title, 14,
                        a.palette.text, true));
                    body.addView(Ui.spacer(a, 4));
                    body.addView(Ui.text(a,
                        Logic.formatBytes(e.inputBytes) + " \u2192 "
                            + Logic.formatBytes(e.outputBytes)
                            + " \u00B7 " + new SimpleDateFormat(
                                "d MMM, h:mm a", Locale.US)
                                .format(new Date(e.timeMs)),
                        12.5f, a.palette.muted, false));
                    body.addView(Ui.spacer(a, 14));
                    Dialog[] sheetRef = new Dialog[1];
                    LinearLayout toolbar = Ui.row(a);
                    toolbar.setGravity(Gravity.CENTER);
                    toolbar.addView(Ui.iconAction(a, a.palette,
                        "share", "Share", Ui.SELECTION_BLUE,
                        sv -> {
                            if (e.outputUri == null
                                    || e.outputUri.isEmpty()) {
                                a.toast("File not found."); return;
                            }
                            try {
                                Intent intent = new Intent(
                                    Intent.ACTION_SEND);
                                intent.setType(mime);
                                intent.putExtra(Intent.EXTRA_STREAM,
                                    Uri.parse(e.outputUri));
                                intent.setClipData(android.content
                                    .ClipData.newRawUri("file",
                                        Uri.parse(e.outputUri)));
                                intent.addFlags(Intent
                                    .FLAG_GRANT_READ_URI_PERMISSION);
                                a.startActivity(Intent.createChooser(
                                    intent, "Share"));
                            } catch (Exception ex) {
                                a.toast("Could not share that file.");
                            }
                        }));
                    toolbar.addView(Ui.hSpacer(a, 18));
                    toolbar.addView(Ui.iconAction(a, a.palette,
                        "open", "Open", Ui.iconColorFor("open"),
                        ov -> {
                            if (e.outputUri == null
                                    || e.outputUri.isEmpty()) {
                                a.toast("File not found."); return;
                            }
                            try {
                                Intent intent = new Intent(
                                    Intent.ACTION_VIEW);
                                intent.setDataAndType(
                                    Uri.parse(e.outputUri), mime);
                                intent.addFlags(Intent
                                    .FLAG_GRANT_READ_URI_PERMISSION);
                                a.startActivity(intent);
                            } catch (Exception ex) {
                                a.toast("No player found.");
                            }
                        }));
                    toolbar.addView(Ui.hSpacer(a, 18));
                    toolbar.addView(Ui.iconAction(a, a.palette,
                        "trash", "Delete", Ui.iconColorFor("trash"),
                        dv -> {
                            if (sheetRef[0] != null) {
                                sheetRef[0].dismiss();
                            }
                            a.main.post(() -> confirmDialog(a,
                            "Delete this file?",
                            "The finished file will be deleted from "
                                + "your gallery. The original video "
                                + "is not touched.",
                            "Delete file", () ->
                                deleteOutputEntry(a, e,
                                    e.outputUri == null
                                        || e.outputUri.isEmpty()
                                        ? null
                                        : Uri.parse(e.outputUri),
                                    () -> renderListRef[0]
                                        .run())));
                        }));
                    body.addView(toolbar);
                    body.addView(Ui.spacer(a, 12));
                    TextView useBtn = Ui.primaryButton(a,
                        "Use in another tool", uv -> {
                            if (sheetRef[0] != null) {
                                sheetRef[0].dismiss();
                            }
                            showOutputUseInTool(a, e);
                        });
                    body.addView(useBtn);
                    sheetRef[0] = sheetDialog(a, "Output Folder", body,
                        "Close", null);
                });
                gridRow.addView(cell);
                gridCount++;
            }
            if (gridRow != null && gridCount > 0 && gridCount < 4) {
                for (int i = gridCount; i < 4; i++) {
                    View empty = new View(a);
                    LinearLayout.LayoutParams emptyLp =
                        new LinearLayout.LayoutParams(0, cellH, 1f);
                    emptyLp.setMargins(0, 0,
                        Ui.dp(a, i >= 3 ? 0 : 2), 0);
                    empty.setLayoutParams(emptyLp);
                    gridRow.addView(empty);
                }
            }
            slideList.run();
        };
        renderListRef[0] = renderList;
        {
            // Live converting row: percent updates in place,
            // running flip re-renders (converting -> converted).
            MainActivity.JobUiListener outputListener = () -> {
                if (!listHolder.isAttachedToWindow()) return;
                boolean running = a.jobRunning
                    || a.currentJob != null;
                if (running != wasRunning[0]) {
                    if (wasRunning[0] && !running) {
                        // Only a real new output earns the
                        // converted row, never a failed job.
                        java.util.List<Store.HistoryEntry> hist =
                            Store.loadHistory(a);
                        justConverted[0] = !hist.isEmpty()
                            && hist.get(0).timeMs
                                >= a.jobStartedMs - 1000;
                    }
                    wasRunning[0] = running;
                    renderList.run();
                    return;
                }
                if (convertingBar[0] != null) {
                    Ui.smoothProgress(convertingBar[0],
                        a.jobProgress, a.motionEnabled());
                }
                if (convertingStatus[0] != null
                        && a.currentJob != null) {
                    String status = a.jobStatus == null
                            || a.jobStatus.isEmpty()
                        ? Logic.jobStatusFor(
                            a.currentJob.toolLabel)
                        : a.jobStatus;
                    convertingStatus[0].setText(status + " \u00b7 "
                        + a.jobProgress + "%");
                }
            };
            a.pendingJobUiListener = outputListener;
            a.jobUiListener = outputListener;
        }

        col.addView(listHolder);
        renderList.run();
        android.widget.ScrollView outputScroll = a.scroll(col);
        outputScroll.setTag("outputListScroll");
        // Short Output lists scroll too (v1.14.33): column at
        // least one viewport + 120dp, dock hide/show works,
        // last row clears the dock. Chips stay fixed above.
        outputScroll.addOnLayoutChangeListener(
            (v, l, t, r, b, ol, ot, orr, ob) -> {
                int h = b - t;
                if (h > 0) {
                    int want = h + Ui.dp(a, 120);
                    if (col.getMinimumHeight() != want) {
                        col.setMinimumHeight(want);
                    }
                }
            });
        if (chipBarRef[0] != null) page.addView(chipBarRef[0]);
        if (outputListScrollY > 0) {
            final int y = outputListScrollY;
            outputScroll.post(
                () -> outputScroll.scrollTo(0, y));
        }
        page.addView(outputScroll);
        return page;
    }

    /** Re-wrap a tab screen with the tab bar (for in-tab filter changes). */
    static View wrapMain(MainActivity a, String tab, View screen) {
        a.currentTab = tab;
        // A Settings sub-page already entered the stack with a
        // unique route; wrapping it in the shell must not
        // collapse that step back to a generic route.
        if (a.currentRoute == null
                || !a.currentRoute.startsWith("SettingsSub:")) {
            a.setBackRoute(tab, () -> a.showMain("Home"));
        }
        return a.mainShell(tab, screen);
    }
    /** Settings sub-page as a real stack step. */
    static void openSettingsSub(MainActivity a, String name,
            java.util.function.Supplier<View> screen) {
        a.enterSubScreen("SettingsSub:" + name,
            () -> openSettingsSub(a, name, screen));
        a.setScreen(wrapMain(a, "Settings", screen.get()));
    }

    // ------------------------------------------------------------ Settings

    /** Settings is a real stack step (v1.13.5): the gear can
     *  be tapped from Home, Compress or Files, and the back
     *  button / system Back returns to that exact screen. */
    static void openSettings(MainActivity a) {
        if ("Settings".equals(a.currentRoute)
                && !a.navigatingBack) return;
        a.enterSubScreen("Settings", () -> openSettings(a));
        a.currentTab = "Settings";
        a.setScreen(wrapMain(a, "Settings", settings(a)));
        a.currentScreenRebuild = () -> openSettings(a);
        a.backAction = a::goBack;
    }

    static View settings(MainActivity a) {
        // v1.14.0 confirmed clean Settings: plain back arrow,
        // Premium card, accent section headings, simple text
        // rows with grey subtitles and dividers. Only real,
        // needed items; no dead toggles or long guides.
        LinearLayout page = Ui.column(a);
        page.addView(plainBackHeader(a, "Settings", () -> a.goBack()));
        LinearLayout col = Ui.column(a);
        col.setPadding(Ui.dp(a, 22), Ui.dp(a, 6), Ui.dp(a, 22),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
        col.setLayoutParams(Ui.matchWrap());

        // Premium card (testing-open behaviour unchanged).
        LinearLayout premium = Ui.column(a);
        premium.setPadding(Ui.dp(a, 18), Ui.dp(a, 18),
            Ui.dp(a, 18), Ui.dp(a, 18));
        premium.setBackground(Ui.cardSurface(a, a.palette, 22));
        LinearLayout premiumTitle = Ui.row(a);
        premiumTitle.setGravity(Gravity.CENTER_VERTICAL);
        premiumTitle.addView(Ui.text(a, "Zyro Compress", 21,
            Ui.accentText(a.palette), true));
        premiumTitle.addView(Ui.hSpacer(a, 8));
        TextView proPill = Ui.text(a, "Pro", 11, 0xFFFFFFFF, true);
        proPill.setGravity(Gravity.CENTER);
        proPill.setPadding(Ui.dp(a, 8), Ui.dp(a, 3),
            Ui.dp(a, 8), Ui.dp(a, 3));
        proPill.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 7));
        premiumTitle.addView(proPill);
        premium.addView(premiumTitle);
        premium.addView(Ui.spacer(a, 8));
        premium.addView(Ui.text(a,
            "\u2022 Unlock all Pro tools\n\u2022 No ads, ever",
            13.5f, a.palette.muted, false));
        premium.addView(Ui.spacer(a, 14));
        TextView getPremium = Ui.text(a, "Get Premium", 16,
            0xFFFFFFFF, true);
        getPremium.setGravity(Gravity.CENTER);
        getPremium.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
        getPremium.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        getPremium.setBackground(premiumGradient(a, 999));
        getPremium.setContentDescription("Get Premium");
        getPremium.setOnClickListener(v -> {
            a.hapticTick(v);
            openPremium(a);
        });
        Ui.pressable(getPremium);
        premium.addView(getPremium);
        col.addView(premium);

        col.addView(settingsHeading(a, "General"));
        col.addView(settingsRow(a, "Auto-save",
            "Save to gallery after compress",
            toggle(a, a.prefs.autoSave(), on -> a.prefs.autoSave(on)),
            null));
        col.addView(settingsRow(a, "Save location",
            Logic.saveFolderPath(a.prefs.saveFolder()), null,
            () -> openSettingsSub(a, "Save location",
                () -> settingsSaveLocation(a))));
        col.addView(settingsRow(a, "Presets",
            "Saved settings for each tool", null,
            () -> openSettingsSub(a, "Presets",
                () -> settingsPresets(a))));

        col.addView(settingsHeading(a, "Video & Audio"));
        Runnable videoAudio = () -> openSettingsSub(a,
            "Video & Audio", () -> settingsVideoAudio(a));
        col.addView(settingsRow(a, "Default codec",
            a.prefs.h265() ? "H.265" : "H.264", null, videoAudio));
        col.addView(settingsRow(a, "Default resolution",
            a.prefs.height() == 0 ? "Original"
                : a.prefs.height() + "p", null, videoAudio));
        col.addView(settingsRow(a, "Default framerate",
            a.prefs.fps() == 0 ? "Original" : a.prefs.fps() + "fps",
            null, videoAudio));
        col.addView(settingsRow(a, "Default audio bitrate",
            a.prefs.audioKbps() + " kbps", null, videoAudio));

        col.addView(settingsHeading(a, "Display"));
        col.addView(settingsRow(a, "Theme",
            Logic.themeDisplayLabel(a.prefs.theme()), null,
            () -> openSettingsSub(a, "Theme",
                () -> settingsTheme(a))));
        col.addView(settingsRow(a, "Haptic feedback", null,
            toggle(a, a.prefs.haptics(), on -> a.prefs.haptics(on)),
            null));
        col.addView(settingsRow(a, "Reduce motion", null,
            toggle(a, a.prefs.reduceMotion(),
                on -> a.prefs.reduceMotion(on)), null));

        col.addView(settingsHeading(a, "More"));
        col.addView(settingsRow(a, "Updates",
            "Version " + Updater.currentVersionName(a)
                + " \u00b7 Auto check "
                + (Updater.autoCheck(a) ? "on" : "off"), null,
            () -> openSettingsSub(a, "Updates",
                () -> settingsUpdates(a))));
        col.addView(settingsRow(a, "Share app",
            "Share Zyro Compress with friends", null, () -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_SEND);
                    intent.setType("text/plain");
                    intent.putExtra(Intent.EXTRA_TEXT,
                        "Zyro Compress: fit videos inside real "
                            + "platform limits, with a measured "
                            + "SIZE PASS check. "
                            + "https://github.com/ZyroPrimeTools/zyro-compress");
                    a.startActivity(Intent.createChooser(intent,
                        "Share app"));
                } catch (Exception ignored) {}
            }));
        col.addView(settingsRow(a, "Privacy Policy", null, null,
            () -> openSettingsSub(a, "Privacy",
                () -> settingsPrivacy(a))));
        col.addView(settingsRow(a, "Open source licenses", null,
            null, () -> {
                LinearLayout body = Ui.column(a);
                for (String line : Logic.LICENSE_LINES) {
                    body.addView(Ui.text(a, line, 12.5f,
                        a.palette.muted, false));
                    body.addView(Ui.spacer(a, 8));
                }
                body.addView(Ui.text(a,
                    "Apache License 2.0 full text: "
                        + "apache.org/licenses/LICENSE-2.0",
                    12.5f, Ui.accentText(a.palette), false));
                sheetDialog(a, "Open source licenses", body,
                    "Close", null);
            }));
        col.addView(settingsRow(a, "Reset settings", null, null,
            () -> confirmDialog(a, "Reset all settings?",
                "Theme, presets and defaults go back to the "
                    + "start. Your videos and history stay.",
                "Reset settings", () -> {
                    a.prefs.reset();
                    a.applyTheme();
                    a.toast("Settings reset.");
                    a.showMain("Settings");
                })));
        col.addView(Ui.spacer(a, 22));
        col.addView(Ui.text(a,
            "Version " + Updater.currentVersionName(a)
                + " \u00b7 Developer Zayed Ali",
            13, a.palette.muted, false));
        page.addView(a.scroll(col));
        return page;
    }

    /** Reference-style plain back arrow, no circle or card. */
    static View plainBackHeader(MainActivity a, String title,
                                Runnable onBack) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(a, 22), Ui.dp(a, 10),
            Ui.dp(a, 22), Ui.dp(a, 8));
        FrameLayout back = new FrameLayout(a);
        back.setContentDescription("Back");
        back.setLayoutParams(Ui.lp(Ui.dp(a, Ui.TOUCH_MIN),
            Ui.dp(a, Ui.TOUCH_MIN)));
        Ui.IconView arrow = Ui.icon(a, "back", 24,
            a.palette.dark ? 0xD9FFFFFF : 0xFF6A7086);
        FrameLayout.LayoutParams arrowLp = new FrameLayout.LayoutParams(
            Ui.dp(a, 24), Ui.dp(a, 24));
        arrowLp.gravity = Gravity.CENTER_VERTICAL;
        back.addView(arrow, arrowLp);
        back.setOnClickListener(v -> {
            a.hapticTick(v);
            onBack.run();
        });
        Ui.pressable(back);
        bar.addView(back);
        bar.addView(Ui.hSpacer(a, 14));
        TextView titleView = Ui.text(a, title, 24, a.palette.text,
            true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(null);
        bar.addView(titleView);
        return bar;
    }

    static android.graphics.drawable.GradientDrawable
            premiumGradient(MainActivity a, float radiusDp) {
        // Deep blue premium gradient (Step 28 one accent).
        android.graphics.drawable.GradientDrawable d =
            new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable
                    .Orientation.TL_BR,
                new int[]{0xFF2F7CF6, 0xFF1557B8});
        d.setCornerRadius(Ui.dp(a, radiusDp));
        return d;
    }

    static View settingsHeading(MainActivity a, String title) {
        TextView heading = Ui.text(a, title, 15,
            Ui.accentText(a.palette), true);
        heading.setPadding(0, Ui.dp(a, 24), 0, Ui.dp(a, 4));
        return heading;
    }

    /** Simple text row: title, grey subtitle, hairline divider. */
    static View settingsRow(MainActivity a, String title,
                            String subtitle, View trailing,
                            Runnable click) {
        LinearLayout wrap = Ui.column(a);
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        row.setPadding(0, Ui.dp(a, 13), 0, Ui.dp(a, 13));
        LinearLayout textCol = Ui.column(a);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView titleView = Ui.text(a, title, 17,
            a.palette.text, false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(null);
        textCol.addView(titleView);
        if (subtitle != null) {
            TextView sub = Ui.text(a, subtitle, 13.5f,
                a.palette.muted, false);
            sub.setPadding(0, Ui.dp(a, 3), 0, 0);
            textCol.addView(sub);
        }
        row.addView(textCol);
        if (trailing != null) {
            row.addView(trailing);
        } else if (click != null) {
            row.addView(Ui.icon(a, "chevron", 18, a.palette.muted));
        }
        if (click != null) {
            row.setContentDescription(title);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                click.run();
            });
            Ui.pressable(row);
        } else if (trailing instanceof Ui.ToggleView) {
            row.setContentDescription(title);
            row.setOnClickListener(v -> trailing.performClick());
        }
        wrap.addView(row);
        View divider = new View(a);
        divider.setBackgroundColor(a.palette.cardBorder);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, Ui.dp(a, 1))));
        wrap.addView(divider);
        return wrap;
    }

    static LinearLayout settingsPage(MainActivity a, String title) {
        LinearLayout page = Ui.column(a);
        // Header back and system Back run the same return action:
        // Setup presets return to that Setup, hub presets to the
        // hub, Settings sub-pages to the Settings list.
        page.addView(plainBackHeader(a, title, () -> a.goBack()));
        return page;
    }

    /** Open Presets with an explicit one-level return route. */
    static void openPresets(MainActivity a, Runnable returnAction) {
        // Push the exact screen Presets was opened from, then
        // Presets itself: Back is one step to that screen.
        String savedTab = a.currentTab;
        String savedRoute = a.currentRoute;
        Runnable savedRebuild = a.currentScreenRebuild;
        if (savedRebuild == null
                && !"SettingsSub:Presets".equals(savedRoute)) {
            a.navStack.push(new Object[]{savedRoute, (Runnable) () -> {
                a.currentTab = savedTab;
                returnAction.run();
            }});
        }
        a.enterSubScreen("SettingsSub:Presets",
            () -> openPresets(a, returnAction));
        a.setScreen(wrapMain(a, "Settings", settingsPresets(a)));
    }

    // ------------------------------------------------------------ General

    static View settingsSaveLocation(MainActivity a) {
        LinearLayout page = settingsPage(a, "Save location");
        LinearLayout col = Ui.column(a);
        col.setPadding(Ui.dp(a, 22), Ui.dp(a, 6), Ui.dp(a, 22),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
        col.setLayoutParams(Ui.matchWrap());
        for (String f : new String[]{"Movies", "DCIM", "Download"}) {
            final String folder = f;
            boolean selected = f.equals(a.prefs.saveFolder());
            col.addView(settingsRow(a, Logic.saveFolderChipLabel(f),
                Logic.saveFolderPath(f),
                selected ? Ui.text(a, "Selected", 13,
                    Ui.accentText(a.palette), true) : null,
                () -> {
                    a.prefs.saveFolder(folder);
                    a.refreshScreen(wrapMain(a, "Settings",
                        settingsSaveLocation(a)));
                }));
        }
        page.addView(a.scroll(col));
        return page;
    }

    static EditText smallInput(MainActivity a, String value, String hint) {
        EditText input = new EditText(a);
        input.setText(value);
        input.setHint(hint);
        input.setTextColor(a.palette.text);
        input.setHintTextColor(a.palette.muted);
        input.setSingleLine(true);
        input.setBackground(Ui.slimSurface(a,
            Ui.glass(a, a.palette, 14), Logic.TONAL_VISUAL_INSET_DP));
        input.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
            Ui.dp(a, 14), Ui.dp(a, 10));
        return input;
    }



    // ------------------------------------------------------------ Presets

    static View settingsPresets(MainActivity a) {
        // Step 26: one per-tool Presets screen, same from
        // Home tile, Settings > Presets and setup Edit links.
        return PresetsScreen.view(a);
    }

    // ------------------------------------------------------------ Video & Audio

    /** v1.14.24 Samsung-style soft card: heading inside one
     *  smooth rounded card, equal pill chips filling its width. */
    static View settingsChipCard(MainActivity a, String title,
                                 View content, String note) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        TextView heading = Ui.text(a, title, 15,
            Ui.accentText(a.palette), true);
        card.addView(heading);
        card.addView(Ui.spacer(a, 10));
        card.addView(content);
        if (note != null) {
            card.addView(Ui.spacer(a, 8));
            card.addView(Ui.text(a, note, 12, a.palette.muted,
                false));
        }
        LinearLayout wrap = Ui.column(a);
        wrap.addView(Ui.spacer(a, 14));
        wrap.addView(card);
        return wrap;
    }

    static View settingsVideoAudio(MainActivity a) {
        LinearLayout page = settingsPage(a, "Video & Audio");
        LinearLayout col = Ui.column(a);
        col.setPadding(Ui.dp(a, 16), Ui.dp(a, 2), Ui.dp(a, 16),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
        col.setLayoutParams(Ui.matchWrap());
        Runnable rebuild = () -> a.refreshScreen(
            wrapMain(a, "Settings", settingsVideoAudio(a)));

        LinearLayout codecs = Ui.row(a);
        if (Engine.hasH265Encoder()) codecs.addView(
            Ui.chip(a, a.palette, "H.265 Efficient",
            a.prefs.h265(), v -> { a.prefs.h265(true); rebuild.run(); }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible",
            !a.prefs.h265(), v -> { a.prefs.h265(false); rebuild.run(); }));
        col.addView(settingsChipCard(a, "Default codec",
            equalRow(a, codecs),
            Logic.H265_TRADEOFF_NOTE
                + (Engine.hasH265Encoder() ? ""
                    : " This phone has no H.265 encoder, so H.265 "
                        + "jobs will finish as H.264 and the result "
                        + "note will say so.")));

        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480}) {
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", a.prefs.height() == h,
                v -> { a.prefs.height(h); rebuild.run(); }));
        }
        col.addView(settingsChipCard(a, "Default resolution",
            flowOf(a, resolutions), null));

        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24, 15, 12}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", a.prefs.fps() == f,
                v -> { a.prefs.fps(f); rebuild.run(); }));
        }
        col.addView(settingsChipCard(a, "Default framerate",
            flowOf(a, fpsRow), null));

        LinearLayout audioRow = Ui.row(a);
        for (int kb : Logic.audioChipsKbps(
                Engine.maxAacBitrate() / 1000)) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                a.prefs.audioKbps() == kb,
                v -> { a.prefs.audioKbps(kb); rebuild.run(); }));
        }
        col.addView(settingsChipCard(a, "Default audio bitrate",
            flowOf(a, audioRow), null));
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsTheme(MainActivity a) {
        LinearLayout page = settingsPage(a, "Theme");
        LinearLayout col = Ui.column(a);
        col.setPadding(Ui.dp(a, 22), Ui.dp(a, 6), Ui.dp(a, 22),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
        col.setLayoutParams(Ui.matchWrap());
        for (String t : new String[]{"Auto", "Light", "Dark"}) {
            final String theme = t;
            boolean selected = t.equals(a.prefs.theme());
            col.addView(settingsRow(a, Logic.themeDisplayLabel(t),
                "Auto".equals(t)
                    ? "Follow your phone light and dark setting"
                    : null,
                selected ? Ui.text(a, "Selected", 13,
                    Ui.accentText(a.palette), true) : null,
                () -> {
                    a.prefs.theme(theme);
                    a.applyTheme();
                    a.refreshScreen(wrapMain(a, "Settings",
                        settingsTheme(a)));
                }));
        }
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsUpdates(MainActivity a) {
        LinearLayout page = settingsPage(a, "Updates");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout updates = Ui.card(a, a.palette);
        LinearLayout updHead = Ui.row(a);
        LinearLayout updCol = Ui.column(a);
        updCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updCol.addView(Ui.text(a, "App updates", 15, a.palette.text, true));
        long lastCheck = Updater.lastCheckMs(a);
        String lastText = lastCheck > 0
            ? "Last checked " + new SimpleDateFormat(
                "d MMM, h:mm a", Locale.US).format(new Date(lastCheck))
            : "Not checked yet";
        updCol.addView(Ui.text(a,
            "Version " + Updater.currentVersionName(a) + "  ·  " + lastText,
            12, a.palette.muted, false));
        UpdateLogic.Release pending = Updater.pendingRelease(a);
        if (pending.usable()
                && pending.versionCode > Updater.currentVersionCode(a)) {
            String size = pending.apkSize > 0
                    ? "  \u2022  " + UpdateLogic.formatBytes(pending.apkSize)
                    : "";
            updCol.addView(Ui.text(a,
                "Available: version " + pending.versionName + size,
                12, a.palette.text, true));
            String whatsNew = UpdateLogic.shortNotes(pending.notes, 4);
            if (!whatsNew.isEmpty()) {
                updCol.addView(Ui.spacer(a, 4));
                updCol.addView(Ui.text(a, "What's new", 12.5f,
                    a.palette.text, true));
                updCol.addView(Ui.text(a, whatsNew, 12,
                    a.palette.muted, false));
            }
        }
        updHead.addView(updCol);
        updates.addView(updHead);
        updates.addView(Ui.spacer(a, 10));
        a.updateActionBtn = Ui.tonalButton(a, a.palette,
            "Check for updates", v -> a.onUpdateActionClicked());
        a.updateActionBtn.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        updates.addView(a.updateActionBtn);
        updates.addView(Ui.spacer(a, 8));
        String updStatus = Updater.stateMessage();
        a.updateStatusView = Ui.text(a,
            updStatus == null || updStatus.isEmpty()
                ? "Updates come direct from GitHub. Tools work offline; "
                    + "internet is used only for updates and "
                    + "crash reports."
                : updStatus,
            12, a.palette.muted, false);
        updates.addView(a.updateStatusView);
        a.updateProgressBar = new ProgressBar(a, null,
            android.R.attr.progressBarStyleHorizontal);
        a.updateProgressBar.setMax(100);
        a.updateProgressBar.setProgress(Math.max(0, Updater.statePercent()));
        a.updateProgressBar.setProgressTintList(
            android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        a.updateProgressBar.setVisibility(
            Updater.state() == Updater.State.DOWNLOADING
                ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams barLp = Ui.matchWrap();
        barLp.setMargins(0, Ui.dp(a, 10), 0, 0);
        a.updateProgressBar.setLayoutParams(barLp);
        updates.addView(a.updateProgressBar);
        updates.addView(settingRow(a, "Auto check",
            "Check in background, ask before downloading",
            toggle(a, Updater.autoCheck(a), on -> {
                Updater.setAutoCheck(a, on);
                a.refreshScreen(wrapMain(a, "Settings",
                    settingsUpdates(a)));
            })));
        updates.addView(Ui.text(a,
            Logic.updateIntervalLine(Updater.autoCheck(a)),
            12, a.palette.muted, false));
        col.addView(updates);
        a.refreshUpdateButton();
        page.addView(a.scroll(col));
        return page;
    }

    /** Full privacy policy, professional and honest, in the app. */
    static View settingsPrivacy(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(plainBackHeader(a, "Privacy Policy",
            () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout head = Ui.card(a, a.palette);
        LinearLayout headRow = Ui.row(a);
        headRow.addView(Ui.iconTile2(a, a.palette, "shield", 46));
        headRow.addView(Ui.hSpacer(a, 13));
        LinearLayout headCol = Ui.column(a);
        headCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headCol.addView(Ui.text(a, "Your videos never leave this phone",
            15, a.palette.text, true));
        headCol.addView(Ui.text(a,
            "Zyro Compress works on-device. This page explains exactly "
                + "what the app does with data.",
            12, a.palette.muted, false));
        headCol.addView(Ui.text(a, Logic.PRIVACY_UPDATED, 12,
            Ui.accentText(a.palette), true));
        headRow.addView(headCol);
        head.addView(headRow);
        head.addView(Ui.spacer(a, 12));
        TextView hosted = Ui.tonalButton(a, a.palette,
            "Read hosted privacy policy", v -> {
                try {
                    a.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(Logic.PRIVACY_URL)));
                } catch (Exception ex) {
                    a.toast("No browser found.");
                }
            });
        hosted.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        head.addView(hosted);
        col.addView(head);
        col.addView(Ui.spacer(a, 14));

        String[][] sections = {
            {"What is processed on your phone",
             "Every video you compress, trim, resize, convert or turn "
                + "into a GIF is processed on this phone with the "
                + "Android hardware encoder. Thumbnails, sizes and "
                + "the PASS measurement are also calculated here."},
            {"What is never uploaded",
             "Your videos, photos, audio, filenames and history are "
                + "never uploaded anywhere. There is no account, no "
                + "login, no analytics, no tracking and no watermark. "
                + "The only thing ever sent is the anonymous crash "
                + "report described below, and you can turn it off."},
            {"Internet use",
             "Internet permission is used for two things only: "
                + "checking and downloading app updates from the "
                + "GitHub repository ZyroPrimeTools/zyro-compress, "
                + "and sending automatic crash reports described "
                + "below. The update check runs when the app opens "
                + "and about every 15 minutes in the background; "
                + "GitHub sees your IP address and the app name, "
                + "nothing about your videos. Every tool works "
                + "fully offline. An update downloads only after "
                + "you tap Download, and its package, size and "
                + "signature are verified before install; the file "
                + "hash is also checked when the update feed "
                + "provides one."},
            {"Crash reports",
             "If the app crashes or a tool fails, a technical "
                + "report is saved on this phone and sent "
                + "automatically the next time the app opens or "
                + "internet is available, so the problem can be "
                + "found and fixed. The report contains only the "
                + "tool and screen in use, the last actions in "
                + "the app, the error type and where in the code "
                + "it happened, the app version, your phone model "
                + "and Android version, and the time. It never "
                + "contains your videos, photos, audio, file "
                + "names. Reports are sent through a Cloudflare "
                + "relay, which sees the report and your IP "
                + "address, to a private developer page on GitHub "
                + "that only the developer can see. You can turn this "
                + "off any time with the Crash reports switch "
                + "below; the app works exactly the same either "
                + "way."},
            {"Permissions, and why",
             "Video, audio and photo access is asked so the Files "
                + "manager, players and tools can list and open your "
                + "media on this phone; Smart Scan uses video access "
                + "to find large videos. Notification permission is "
                + "asked when a job or update download starts, to "
                + "show progress and Cancel. Modify system settings "
                + "is asked only if you set a ringtone, notification "
                + "or alarm tone. On older Android, storage "
                + "permission saves finished files to public folders. "
                + "Install permission is used only to install an "
                + "update you approved."},
            {"Where your data lives",
             "Settings, presets and compression history stay in the "
                + "app storage on this phone. Finished videos are saved "
                + "to the gallery folder you choose in Settings. Your "
                + "original files are never modified."},
            {"Deleting your data",
             "Delete finished files from Files or your gallery, "
                + "reset settings in Settings, or uninstall the app to "
                + "remove its settings and history completely."},
            {"Ads and Premium",
             "This version has no ads and no ads SDK, so no ad "
                + "company receives any data. Premium is not live yet "
                + "and nothing can be purchased. If that ever changes, "
                + "this policy will say so clearly before it happens."},
            {"Children and third parties",
             "The app is a general media tool and does not collect "
                + "personal data from anyone, including children. The "
                + "only third parties the app talks to are GitHub, "
                + "for the update check and private crash reports, "
                + "and the Cloudflare relay that forwards those "
                + "reports, as described above."},
            {"Changes to this policy",
             "If a future version changes any of this, the change "
                + "will be written here and in the release notes before "
                + "you install that version."},
        };
        for (String[] section : sections) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, section[0], 14.5f,
                a.palette.text, true));
            card.addView(Ui.spacer(a, 6));
            card.addView(Ui.text(a, section[1], 12.5f,
                a.palette.muted, false));
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(settingsRow(a, "Crash reports",
            "Send anonymous crash reports automatically",
            toggle(a, a.prefs.crashReports(), on -> {
                a.prefs.crashReports(on);
                CrashReporter.setEnabled(a, on);
            }), null));
        col.addView(Ui.spacer(a, 14));
        TextView foot = Ui.text(a,
            "Developer: Zayed Ali · Zyro Compress "
                + Updater.currentVersionName(a) + " · "
                + Logic.PRIVACY_UPDATED,
            11.5f, a.palette.muted, false);
        foot.setGravity(Gravity.CENTER);
        col.addView(foot);
        page.addView(a.scroll(col));
        return page;
    }

    interface ToggleCallback { void onToggle(boolean on); }

    static View toggle(MainActivity a, boolean initial, ToggleCallback cb) {
        Ui.ToggleView pill = new Ui.ToggleView(a, a.palette, initial);
        Ui.pressable(pill);
        pill.setOnClickListener(v -> {
            boolean on = !pill.isOn();
            pill.setOn(on, a.motionEnabled());
            cb.onToggle(on);
            // Tick after the change, so switching haptics on answers
            // once and switching it off stays silent.
            a.hapticTick(v);
        });
        return pill;
    }

    static View settingRow(MainActivity a, String title, String subtitle,
                           View trailing) {
        LinearLayout row = Ui.row(a);
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        row.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
        LinearLayout col = Ui.column(a);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(a, title, 14.5f, a.palette.text, true));
        if (subtitle != null) {
            col.addView(Ui.spacer(a, 2));
            col.addView(Ui.text(a, subtitle, 12, a.palette.muted, false));
        }
        row.addView(col);
        row.addView(trailing);
        if (trailing instanceof Ui.ToggleView) {
            row.setClickable(true);
            row.setContentDescription(title);
            row.setOnClickListener(v -> trailing.performClick());
        }
        return row;
    }

    // ------------------------------------------------------------ Setup

    static final class EncodeOptions {
        boolean h265;
        boolean av1;      // Step 01, hardware AV1 only
        boolean hdrKeep;  // Step 01 HDR choice
        int height, fps, audioKbps;
        boolean mute;
        int volumePercent;
        int aspect = 0;          // 0 original, 169, 916, 11, 45, 43, 219
        int fitMode = Logic.FIT_CROP; // crop, blur or matte
        float panX = 0f;         // crop pan -1..1, dragged on player
        float panY = 0f;
        float cropScale = 1f; // frame size 0.35..1
        int bitrateKbps = 0;     // 0 = auto from target/quality
        EncodeOptions(MainActivity a) {
            h265 = a.prefs.h265();
            height = a.prefs.height();
            fps = a.prefs.fps();
            audioKbps = Logic.clampAudioBitrate(
                a.prefs.audioKbps() * 1000,
                Engine.maxAacBitrate()) / 1000;
            mute = false;
            volumePercent = 100;
        }
    }


    /** Wide mini player (v1.11.3): out of any card, screen-fit
     *  width with only screen padding, height from the real video
     *  aspect so no black empty bars. Title/meta below, straight,
     *  no logo. Same component on Setup, Tools and Audio Tools. */
    static View playerCard(MainActivity a, Store.VideoInfo info) {
        LinearLayout col = Ui.column(a);
        // Break out of the 20dp page padding down to the 8dp
        // screen padding the wide player is sized for.
        int breakout = 20 - Logic.PLAYER_SIDE_PAD_DP;
        LinearLayout.LayoutParams colLp =
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        colLp.setMargins(-Ui.dp(a, breakout), 0,
            -Ui.dp(a, breakout), 0);
        col.setLayoutParams(colLp);
        int screenWidthDp = Math.round(a.getResources()
            .getDisplayMetrics().widthPixels
            / a.getResources().getDisplayMetrics().density);
        int[] box = Logic.playerBoxDp(screenWidthDp,
            info.width, info.height);
        Ui.PlayerView player = Ui.player(a, a.palette, info.uri,
            box[0], box[1]);
        player.setAspectOverlay(0, Logic.FIT_CROP, 0, 0, 0f, 0f, 1f, null);
        col.addView(player);
        col.addView(Ui.spacer(a, 10));
        LinearLayout metaCol = Ui.column(a);
        metaCol.setPadding(Ui.dp(a, breakout), 0,
            Ui.dp(a, breakout), 0);
        TextView name = Ui.text(a, info.name, 13.5f, a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        metaCol.addView(name);
        String meta = info.width > 0 && info.height > 0
            ? Logic.formatBytesUnit(info.sizeBytes, "Auto")
                + " \u00b7 " + info.width + "x" + info.height
                + " \u00b7 " + info.resolutionLabel()
                + " \u00b7 " + Logic.formatDuration(info.durationMs)
            : Logic.formatBytesUnit(info.sizeBytes, "Auto")
                + " \u00b7 " + Logic.audioCodecLabel(info.audioCodec)
                + (info.bitrate > 0
                    ? " \u00b7 " + (info.bitrate / 1000) + " kbps" : "")
                + " \u00b7 " + Logic.formatDuration(info.durationMs);
        metaCol.addView(Ui.text(a, meta, 11.5f, a.palette.muted, false));
        col.addView(metaCol);
        return col;
    }

    static View platformChip(MainActivity a, String glyph, String name,
                             String size, boolean selected, Runnable click) {
        LinearLayout chip = Ui.column(a);
        chip.setMinimumHeight(Ui.dp(a, 52));
        chip.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chip.setBackground(selected ? Ui.gradient(a, 15)
            : Ui.glass(a, a.palette, 15));
        chip.setPadding(Ui.dp(a, 11), Ui.dp(a, 7),
            Ui.dp(a, 10), Ui.dp(a, 7));
        LinearLayout top = Ui.row(a);
        if ("All presets".equals(name)) {
            top.addView(Ui.icon(a, "sliders", 17,
                selected ? Color.WHITE : Ui.accentText(a.palette)));
        } else if ("Exact MB".equals(name)) {
            top.addView(Ui.platformIcon(a, "target", 17, selected));
        } else {
            top.addView(Ui.platformIcon(a,
                Logic.platformIconKey(name), 17, selected));
        }
        top.addView(Ui.hSpacer(a, 6));
        TextView nameView = Ui.text(a, name, 12.5f,
            selected ? Color.WHITE : a.palette.text, true);
        nameView.setSingleLine(true);
        // Full name always (WhatsApp Doc was WhatsAp...): shrink
        // the text to fit the tile instead of ellipsizing it.
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nameView.setAutoSizeTextTypeUniformWithConfiguration(
                9, 13, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        } else {
            nameView.setTextSize(
                android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        }
        top.addView(nameView);
        chip.addView(top);
        chip.addView(Ui.spacer(a, 2));
        chip.addView(Ui.text(a, size, 11,
            selected ? 0xEBFFFFFF : a.palette.muted, false));
        chip.setContentDescription(name + " " + size
            + (selected ? ", selected" : ""));
        chip.setSelected(selected);
        chip.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
        Ui.ripple(chip, a.palette, 15);
        return chip;
    }

    static String platformGlyph(String name) {
        switch (name) {
            case "WhatsApp": return "share";
            case "Telegram": return "arrow";
            case "Instagram": return "gif";
            case "YT Shorts": return "play";
            case "TikTok": return "audio";
            case "Discord": return "batch";
            case "Email": return "files";
            case "X": return "x";
            default: return "check";
        }
    }

    static View optionsBlock(MainActivity a, EncodeOptions opts,
                             Store.VideoInfo info, Runnable onChange,
                             boolean targetMode, int effectiveKbps,
                             int planAudioBps) {
        LinearLayout col = Ui.column(a);
        col.addView(Ui.sectionLabel(a, a.palette, "Codec"));
        LinearLayout codecs = Ui.row(a);
        codecs.addView(Ui.chip(a, a.palette, "H.265 Efficient",
            opts.h265 && !opts.av1,
            v -> { opts.h265 = true; opts.av1 = false;
                onChange.run(); }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible",
            !opts.h265 && !opts.av1,
            v -> { opts.h265 = false; opts.av1 = false;
                onChange.run(); }));
        // AV1 only with a real hardware encoder (Step 01).
        if (CompressVideoEngine.av1Offered()) {
            codecs.addView(Ui.chip(a, a.palette, "AV1 Smallest",
                opts.av1,
                v -> { opts.av1 = true; opts.h265 = false;
                    onChange.run(); }));
        }
        col.addView(equalRow(a, codecs));
        col.addView(Ui.spacer(a, 6));
        if (info.hdr) {
            col.addView(Ui.sectionLabel(a, a.palette, "HDR"));
            LinearLayout hdrRow = Ui.row(a);
            hdrRow.addView(Ui.chip(a, a.palette, "Keep HDR",
                opts.hdrKeep,
                v -> { opts.hdrKeep = true; onChange.run(); }));
            hdrRow.addView(Ui.chip(a, a.palette, "Tone map SDR",
                !opts.hdrKeep,
                v -> { opts.hdrKeep = false; onChange.run(); }));
            col.addView(equalRow(a, hdrRow));
            col.addView(Ui.text(a, opts.hdrKeep
                ? "HDR colours are kept when this phone can "
                    + "edit HDR, otherwise tone-mapped."
                : "HDR is tone-mapped to SDR for every app.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 6));
        }
        if (info.audioTracks == 0 && info.audioCodec == null) {
            col.addView(Ui.text(a, "No audio in this video.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 6));
        }

        col.addView(Ui.sectionLabel(a, a.palette, "Resolution"));
        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480, 360, 240, 144}) {
            if (h != 0 && h >= Logic.shortSide(info.width, info.height)) {
                continue;
            }
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", opts.height == h,
                v -> { opts.height = h; onChange.run(); }));
        }
        col.addView(chipGrid(a, resolutions, 4));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Frame rate"));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", opts.fps == f,
                v -> { opts.fps = f; onChange.run(); }));
        }
        col.addView(chipGrid(a, fpsRow, 4));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Audio"));
        if (targetMode) {
            // Plan truth, one clean row: no misleading 256k chip
            // selected while the target plan removes/lowers audio.
            LinearLayout planRow = Ui.row(a);
            planRow.setGravity(Gravity.CENTER_VERTICAL);
            planRow.setBackground(Ui.glass(a, a.palette, 16));
            planRow.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                Ui.dp(a, 14), Ui.dp(a, 12));
            TextView planLabel = Ui.text(a, "Auto by target", 13,
                a.palette.text, true);
            planLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            planRow.addView(planLabel);
            planRow.addView(Ui.text(a, planAudioBps <= 0
                ? "No audio" : (planAudioBps / 1000) + "k",
                13, Ui.accentText(a.palette), true));
            col.addView(planRow);
        } else {
        LinearLayout audioRow = Ui.row(a);
        for (int kb : Logic.audioChipsKbps(
                Engine.maxAacBitrate() / 1000)) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                !opts.mute && opts.audioKbps == kb,
                v -> { opts.audioKbps = kb; opts.mute = false; onChange.run(); }));
        }
        audioRow.addView(Ui.chip(a, a.palette, "Mute", opts.mute,
            v -> { opts.mute = !opts.mute; onChange.run(); }));
        col.addView(chipGrid(a, audioRow, 3));
        col.addView(Ui.spacer(a, 8));
        TextView volumeLabel = Ui.text(a,
            "Volume · " + opts.volumePercent + "%",
            12.5f, a.palette.muted, true);
        col.addView(volumeLabel);
        col.addView(slider(a, opts.volumePercent, 200, Ui.ACCENT,
            value -> {
                opts.volumePercent = Math.round(value);
                onChange.run();
            },
            value -> volumeLabel.setText(
                "Volume · " + Math.round(value) + "%")));
        }
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette, "Aspect ratio"));
        LinearLayout aspectRow = Ui.row(a);
        for (int asp : new int[]{0, 169, 916, 11, 45, 43, 219}) {
            aspectRow.addView(Ui.chip(a, a.palette,
                Logic.aspectLabel(asp), opts.aspect == asp,
                v -> {
                    opts.aspect = asp;
                    opts.panX = 0f;
                    opts.panY = 0f;
                    opts.cropScale = 1f;
                    onChange.run();
                }));
        }
        col.addView(chipGrid(a, aspectRow, 4));
        if (opts.aspect != 0) {
            col.addView(Ui.spacer(a, 8));
            LinearLayout fitRow = Ui.row(a);
            for (int fit : new int[]{Logic.FIT_CROP, Logic.FIT_BLUR,
                    Logic.FIT_MATTE}) {
                fitRow.addView(Ui.chip(a, a.palette,
                    Logic.fitLabel(fit), opts.fitMode == fit,
                    v -> { opts.fitMode = fit; onChange.run(); }));
            }
            col.addView(chipGrid(a, fitRow, 3));
            int[] cropped = Logic.aspectSize(info.width, info.height,
                opts.height, opts.aspect);
            String fitNote = opts.fitMode == Logic.FIT_BLUR
                ? "Whole frame sharp over a blurred fill. "
                : opts.fitMode == Logic.FIT_MATTE
                    ? "Whole frame inside matte bars. "
                    : "Drag frame anywhere. Pinch or corners resize. ";
            col.addView(Ui.text(a,
                fitNote + "Output " + cropped[0] + "x" + cropped[1]
                    + ". Nothing is stretched or upscaled.",
                12, a.palette.muted, false));
            if (opts.fitMode == Logic.FIT_CROP) {
                // Frame size: shrink the window so it can be placed
                // up/down as well as left/right, full user control.
                col.addView(Ui.spacer(a, 8));
                TextView sizeLabel = Ui.text(a,
                    "Frame size \u00b7 "
                        + Math.round(opts.cropScale * 100) + "%",
                    12.5f, a.palette.muted, true);
                col.addView(sizeLabel);
                col.addView(sliderRange(a, 35f,
                    opts.cropScale * 100f, 100f, Ui.ACCENT,
                    value -> {
                        opts.cropScale =
                            Logic.clampCropScale(value / 100f);
                        onChange.run();
                    },
                    value -> {
                        opts.cropScale =
                            Logic.clampCropScale(value / 100f);
                        sizeLabel.setText("Frame size \u00b7 "
                            + Math.round(value) + "%");
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.setAspectOverlay(
                                opts.aspect, opts.fitMode,
                                info.width, info.height,
                                opts.panX, opts.panY, opts.cropScale,
                                (panX, panY, cropScale) -> {
                                    opts.panX = panX;
                                    opts.panY = panY;
                                    opts.cropScale = cropScale;
                                });
                        }
                    }));
                LinearLayout frameButtons = Ui.row(a);
                frameButtons.addView(Ui.chip(a, a.palette, "Centre",
                    false, v -> {
                        opts.panX = 0f;
                        opts.panY = 0f;
                        onChange.run();
                    }));
                frameButtons.addView(Ui.chip(a, a.palette, "Reset",
                    false, v -> {
                        opts.panX = 0f;
                        opts.panY = 0f;
                        opts.cropScale = 1f;
                        onChange.run();
                    }));
                col.addView(chipGrid(a, frameButtons, 2));
            }
        }
        // Live preview frame on the player itself, exactly the
        // rectangle the encoder will use.
        if (a.cachedPlayer != null) {
            a.cachedPlayer.setAspectOverlay(opts.aspect, opts.fitMode,
                info.width, info.height, opts.panX, opts.panY,
                opts.cropScale,
                (panX, panY, cropScale) -> {
                    opts.panX = panX;
                    opts.panY = panY;
                    opts.cropScale = cropScale;
                });
        }
        if (!targetMode) {
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.sectionLabel(a, a.palette,
                "Advanced bitrate"));
            LinearLayout bitRow = Ui.row(a);
            for (int kb : new int[]{0, 1000, 2000, 4000, 8000}) {
                bitRow.addView(Ui.chip(a, a.palette,
                    kb == 0 ? "Auto" : (kb / 1000) + " Mbps",
                    opts.bitrateKbps == kb,
                    v -> { opts.bitrateKbps = kb; onChange.run(); }));
            }
            col.addView(chipGrid(a, bitRow, 3));
        }
        return col;
    }

    /**
     * Quality in target mode caps resolution and audio. It never
     * changes the target size itself, so it cannot blow the limit.
     */
    static void applyQuality(SetupState state, String quality,
                             Store.VideoInfo info) {
        int side = Logic.shortSide(info.width, info.height);
        if ("Smallest".equals(quality)) {
            if (side > 720) state.opts.height = 720;
            if (!state.opts.mute && state.opts.audioKbps > 128) {
                state.opts.audioKbps = 128;
            }
        } else if ("Balanced".equals(quality)) {
            if (side > 1080
                    && (state.opts.height == 0 || state.opts.height > 1080)) {
                state.opts.height = 1080;
            }
            if (!state.opts.mute && state.opts.audioKbps > 192) {
                state.opts.audioKbps = 192;
            }
        }
    }

    static void setup(MainActivity a, Store.VideoInfo info, String mode) {
        setupPlatform(a, info, Logic.PLATFORMS[0], mode);
    }

    /** Tool 01 A1: Compress Video opens its own empty
     *  screen; the picker bottom sheet lives inside it. */
    static void quickPick(MainActivity a) {
        CompressVideoScreen.showEmpty(a);
    }

    /** Hero icon tap: that exact platform preselected in setup. */
    static void setupPlatform(MainActivity a, Store.VideoInfo info,
                              Logic.Platform platform) {
        setupPlatform(a, info, platform, "Platform");
    }

    static void setupPlatform(MainActivity a, Store.VideoInfo info,
                              Logic.Platform platform, String mode) {
        SetupState state = new SetupState();
        state.platform = platform;
        state.exactMode = "Custom".equals(mode);
        state.exactMb = "10";
        state.quality = "Balanced";
        state.opts = new EncodeOptions(a);
        PresetsScreen.applyDefault(a, setupToolId(mode),
            p -> applySetupPreset(a, mode, state, p));
        renderSetup(a, info, mode, state);
    }

    // Step 26: setup presets (Compress / Platform / Custom).
    static String setupToolId(String mode) {
        return "Platform".equals(mode) ? "platform"
            : "Custom".equals(mode) ? "custom" : "compressVideo";
    }

    static java.util.Map<String, String> setupPresetValues(
            MainActivity a, String mode, SetupState state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        if ("Platform".equals(mode)) {
            v.put("platform", state.platform == null
                ? "WhatsApp" : state.platform.name);
            v.put("height", String.valueOf(state.opts.height));
            v.put("fps", String.valueOf(state.opts.fps));
            java.util.List<Logic.QualityPreset> presets =
                a.prefs.qualityPresets();
            int percent = state.qualityPreset >= 0
                    && state.qualityPreset < presets.size()
                ? presets.get(state.qualityPreset).sizePercent
                : 40;
            v.put("audioKbps",
                String.valueOf(state.opts.audioKbps));
            v.put("sizePercent", String.valueOf(percent));
        } else if ("Custom".equals(mode)) {
            double mb = state.targetPresetBytes > 0
                ? state.targetPresetBytes / 1_000_000.0
                : Logic.exactSizeToBytes(state.exactMb,
                    state.exactUnitGb) / 1_000_000.0;
            v.put("targetMb", PresetStore.trim(mb));
            v.put("quality", state.quality);
        } else {
            v.put("quality", state.quality);
            v.put("height", String.valueOf(state.opts.height));
            v.put("fps", String.valueOf(state.opts.fps));
            v.put("audioKbps",
                String.valueOf(state.opts.audioKbps));
            v.put("h265", String.valueOf(state.opts.h265));
            v.put("mute", String.valueOf(state.opts.mute));
        }
        return v;
    }

    static void applySetupPreset(MainActivity a, String mode,
            SetupState state, PresetStore.Preset p) {
        if ("Platform".equals(mode)) {
            String name = p.get("platform", "");
            for (Logic.Platform pl : Logic.PLATFORMS) {
                if (pl.name.equalsIgnoreCase(name)) {
                    state.platform = pl;
                    break;
                }
            }
            state.opts.height = p.getInt("height", 0);
            state.opts.fps = p.getInt("fps", 0);
            state.opts.audioKbps = p.getInt("audioKbps", 192);
            state.opts.mute = false;
            state.qualityTab = true;
            java.util.List<Logic.QualityPreset> presets =
                a.prefs.qualityPresets();
            for (int i = 0; i < presets.size(); i++) {
                if (presets.get(i).name.equals(p.name)) {
                    state.qualityPreset = i;
                    break;
                }
            }
        } else if ("Custom".equals(mode)) {
            double mb = p.getDouble("targetMb", 10);
            state.exactUnitGb = false;
            state.exactMb = PresetStore.trim(mb);
            state.targetPresetBytes =
                Math.round(mb * 1_000_000);
            state.targetPresetName = p.name;
            state.quality = p.get("quality", state.quality);
            state.exactMode = true;
        } else {
            state.quality = p.get("quality", state.quality);
            state.opts.height = p.getInt("height", 0);
            state.opts.fps = p.getInt("fps", 0);
            state.opts.audioKbps = p.getInt("audioKbps", 192);
            state.opts.h265 = p.getBool("h265", state.opts.h265);
            state.opts.mute = p.getBool("mute", false);
            state.compressTab = 0;
            state.exactMode = false;
        }
    }

    static final class SetupState {
        Logic.Platform platform;
        boolean exactMode;
        String exactMb;
        String quality;
        EncodeOptions opts;
        boolean qualityTab;
        int compressTab; // Step 01: 0 Quality, 1 Exact, 2 For app
        boolean advancedOpen;
        int qualityPreset = 1;
        long targetPresetBytes = 0;
        String targetPresetName = "";
        boolean autoStart;
        boolean autoStarted;
        boolean exactFocus;
        boolean exactUnitGb; // Step 03 Custom MB/GB
        boolean customForceEncode; // encode already-smaller
        Runnable exactDebounce;
        String sampleNote;
        String samplePath;
        long sampleStartMs;
        String sampleKey;
        boolean sampleRunning;
    }


    /** Step 03 Custom: hero decimal MB/GB number, live slider,
     *  recent sizes, saved size presets, live expected
     *  resolution + Good/OK/Poor. Every target here is an
     *  exact promise, never above, never padded. */
    static View customTargetBlock(MainActivity a,
            Store.VideoInfo info, SetupState state,
            Runnable rebuild) {
        LinearLayout block = Ui.column(a);
        block.addView(Ui.text(a, "Target size", 15,
            a.palette.text, true));
        block.addView(Ui.spacer(a, 4));
        block.addView(Ui.text(a,
            "Decimal size: 1 MB = 1,000,000 bytes, "
                + "1 GB = 1,000,000,000 bytes.",
            12, a.palette.muted, false));
        block.addView(Ui.spacer(a, 12));
        LinearLayout heroRow = Ui.row(a);
        heroRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText input = new EditText(a);
        input.setText(state.exactMb);
        input.setHint(state.exactUnitGb ? "0.5" : "25");
        input.setTextSize(40);
        input.setTextColor(a.palette.text);
        input.setHintTextColor(a.palette.muted);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSingleLine(true);
        input.setGravity(Gravity.CENTER);
        input.setBackground(Ui.glass(a, a.palette, 16));
        input.setPadding(Ui.dp(a, 12), Ui.dp(a, 8),
            Ui.dp(a, 12), Ui.dp(a, 8));
        input.setMinimumHeight(Ui.dp(a, 72));
        input.setContentDescription("Target size number");
        input.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heroRow.addView(input);
        heroRow.addView(Ui.hSpacer(a, 10));
        LinearLayout unitCol = Ui.column(a);
        for (String unit : new String[]{"MB", "GB"}) {
            final boolean gb = "GB".equals(unit);
            TextView unitChip = Ui.chip(a, a.palette, unit,
                state.exactUnitGb == gb, v -> {
                    if (state.exactUnitGb == gb) return;
                    long bytes = Logic.exactSizeToBytes(
                        state.exactMb, state.exactUnitGb);
                    state.exactUnitGb = gb;
                    if (bytes > 0) {
                        state.exactMb = Logic.exactInputText(
                            bytes, gb);
                    }
                    state.targetPresetBytes = 0;
                    state.targetPresetName = "";
                    rebuild.run();
                });
            unitChip.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(a, 72), Ui.dp(a, Ui.TOUCH_MIN)));
            unitChip.setContentDescription(unit + " unit");
            unitCol.addView(unitChip);
            if (!gb) unitCol.addView(Ui.spacer(a, 8));
        }
        heroRow.addView(unitCol);
        block.addView(heroRow);
        long targetBytes = state.targetPresetBytes > 0
            ? state.targetPresetBytes
            : Logic.exactSizeToBytes(state.exactMb,
                state.exactUnitGb);
        TextView byteLine = Ui.text(a, targetBytes > 0
            ? Logic.exactTargetLabel(targetBytes)
            : "Enter a size above zero.", 12.5f,
            targetBytes > 0 ? Ui.accentText(a.palette)
                : Ui.ERROR, true);
        byteLine.setMinimumHeight(Ui.dp(a, 20));
        block.addView(Ui.spacer(a, 6));
        block.addView(byteLine);
        TextView liveLine = Ui.text(a, "", 13,
            a.palette.text, true);
        liveLine.setMinimumHeight(Ui.dp(a, 22));
        Runnable updateLive = () -> {
            long bytes = state.targetPresetBytes > 0
                ? state.targetPresetBytes
                : Logic.exactSizeToBytes(state.exactMb,
                    state.exactUnitGb);
            if (bytes <= 0) {
                liveLine.setText("Expected quality: Poor");
                return;
            }
            boolean hasAudio = info.audioTracks > 0
                || info.audioCodec != null;
            int audioBps = state.opts.mute || !hasAudio ? 0
                : Logic.clampAudioBitrate(
                    state.opts.audioKbps * 1000,
                    Engine.maxAacBitrate());
            ExactSizeEngine engine =
                new ExactSizeEngine(a, a.engine);
            ExactSizeEngine.Assessment assess = engine.assess(
                info, bytes, audioBps, state.opts.mute,
                state.opts.height,
                state.opts.fps > 0 ? state.opts.fps
                    : (info.fps > 0 ? info.fps : 30),
                state.opts.h265 || state.opts.av1);
            if (assess.plan != null
                    && assess.plan.outWidth > 0) {
                liveLine.setText("Expected "
                    + assess.plan.outWidth + "x"
                    + assess.plan.outHeight + " · "
                    + assess.plan.outFps + "fps · Quality "
                    + assess.qualityLevel);
            } else {
                liveLine.setText("Quality "
                    + assess.qualityLevel);
            }
        };
        updateLive.run();
        block.addView(liveLine);
        float sliderMin = state.exactUnitGb ? 0.1f : 1f;
        float sliderMax = state.exactUnitGb ? 8f
            : Logic.EXACT_TARGET_MAX_MB;
        float sliderValue = targetBytes > 0
            ? Math.max(sliderMin, Math.min(sliderMax,
                targetBytes / (float) (state.exactUnitGb
                    ? Logic.DECIMAL_GB : Logic.DECIMAL_MB)))
            : (state.exactUnitGb ? 0.5f : 10f);
        SeekBar slider = sliderRange(a, sliderMin, sliderValue,
            sliderMax, Ui.ACCENT, value -> {
                state.targetPresetBytes = 0;
                state.targetPresetName = "";
                state.exactMb = state.exactUnitGb
                    ? Logic.trimNum(Math.round(value * 10) / 10.0)
                    : String.valueOf(Math.max(1,
                        Math.round(value)));
                rebuild.run();
            }, value -> {
                state.targetPresetBytes = 0;
                state.targetPresetName = "";
                state.exactMb = state.exactUnitGb
                    ? Logic.trimNum(Math.round(value * 10) / 10.0)
                    : String.valueOf(Math.max(1,
                        Math.round(value)));
                input.setText(state.exactMb);
                long bytes = Logic.exactSizeToBytes(
                    state.exactMb, state.exactUnitGb);
                byteLine.setText(bytes > 0
                    ? Logic.exactTargetLabel(bytes)
                    : "Enter a size above zero.");
                updateLive.run();
            });
        slider.setContentDescription("Target size slider");
        block.addView(slider);
        LinearLayout sliderEnds = Ui.row(a);
        TextView minLabel = Ui.text(a,
            state.exactUnitGb ? "0.1 GB" : "1 MB", 11,
            a.palette.muted, false);
        minLabel.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sliderEnds.addView(minLabel);
        sliderEnds.addView(Ui.text(a,
            state.exactUnitGb ? "8 GB" : "500 MB", 11,
            a.palette.muted, false));
        block.addView(sliderEnds);
        block.addView(Ui.spacer(a, 10));
        LinearLayout chips = Ui.row(a);
        for (int mb : Logic.EXACT_TARGET_MB_CHIPS) {
            final int target = mb;
            chips.addView(Ui.chip(a, a.palette, mb + " MB",
                targetBytes == mb * Logic.DECIMAL_MB, v -> {
                    state.exactUnitGb = false;
                    state.exactMb = String.valueOf(target);
                    state.targetPresetBytes = 0;
                    state.targetPresetName = "";
                    rebuild.run();
                }));
        }
        block.addView(chipGrid(a, chips, 3));
        java.util.List<Long> recent = a.prefs.recentCustomSizes();
        if (!recent.isEmpty()) {
            block.addView(Ui.spacer(a, 14));
            block.addView(Ui.text(a, "Recent sizes", 13,
                a.palette.muted, true));
            block.addView(Ui.spacer(a, 8));
            LinearLayout recentRow = Ui.row(a);
            for (Long size : recent) {
                final long bytes = size;
                recentRow.addView(Ui.chip(a, a.palette,
                    Logic.formatBytes(bytes),
                    targetBytes == bytes, v -> {
                        state.exactUnitGb =
                            bytes >= Logic.DECIMAL_GB;
                        state.exactMb = Logic.exactInputText(
                            bytes, state.exactUnitGb);
                        state.targetPresetBytes = 0;
                        state.targetPresetName = "";
                        rebuild.run();
                    }));
            }
            block.addView(chipGrid(a, recentRow, 3));
        }
        block.addView(Ui.spacer(a, 14));
        LinearLayout presetHead = Ui.row(a);
        presetHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView presetTitle = Ui.text(a, "Saved size presets",
            13, a.palette.muted, true);
        presetTitle.setLayoutParams(
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        presetHead.addView(presetTitle);
        TextView editPresets = Ui.text(a, "Edit", 13,
            Ui.accentText(a.palette), true);
        editPresets.setGravity(Gravity.CENTER);
        editPresets.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        editPresets.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        Ui.pressable(editPresets);
        editPresets.setOnClickListener(
            v -> openPresets(a, rebuild));
        presetHead.addView(editPresets);
        block.addView(presetHead);
        block.addView(Ui.spacer(a, 8));
        java.util.List<Logic.TargetPreset> saved =
            a.prefs.targetPresets();
        if (saved.isEmpty()) {
            block.addView(Ui.text(a,
                "No saved size presets yet. Tap Edit to add one.",
                12.5f, a.palette.muted, false));
        } else {
            LinearLayout presetRow = Ui.row(a);
            for (Logic.TargetPreset preset : saved) {
                final Logic.TargetPreset chosen = preset;
                presetRow.addView(Ui.chip(a, a.palette,
                    chosen.name + " " + chosen.sizeLabel(),
                    state.targetPresetBytes == chosen.bytes()
                        && chosen.name.equals(
                            state.targetPresetName), v -> {
                        state.targetPresetBytes = chosen.bytes();
                        state.targetPresetName = chosen.name;
                        state.exactUnitGb =
                            chosen.sizeMb >= 1000;
                        state.exactMb = Logic.exactInputText(
                            chosen.bytes(), state.exactUnitGb);
                        rebuild.run();
                    }));
            }
            block.addView(chipGrid(a, presetRow, 2));
        }
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                CharSequence t, int st, int c, int af) {}
            @Override public void onTextChanged(
                CharSequence t, int st, int b, int c) {
                if (state.exactMb != null
                        && state.exactMb.equals(t.toString())) {
                    return;
                }
                state.exactMb = t.toString();
                state.targetPresetBytes = 0;
                state.targetPresetName = "";
                if (state.exactDebounce != null) {
                    input.removeCallbacks(state.exactDebounce);
                }
                state.exactDebounce = () -> {
                    state.exactFocus = true;
                    rebuild.run();
                };
                input.postDelayed(state.exactDebounce,
                    Logic.EXACT_DEBOUNCE_MS);
            }
            @Override public void afterTextChanged(
                Editable t) {}
        });
        if (state.exactFocus) {
            state.exactFocus = false;
            input.post(() -> {
                input.requestFocus();
                input.setSelection(input.getText().length());
            });
        }
        return block;
    }

    /** v1.11.0 strong exact target: straight chips incl. 5 MB
     *  and 1 MB, a 1-100 MB slider and exact typing, one clean
     *  aligned block shared by Quick, Custom and Platform. */
    static View exactTargetBlock(MainActivity a, SetupState state,
                                 Runnable rebuild, boolean includeOff) {
        LinearLayout block = Ui.column(a);
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(a, "Target size", 15,
            a.palette.text, true);
        label.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        head.addView(Ui.text(a, state.exactMode
            ? state.exactMb + " MB" : "Off", 13,
            Ui.accentText(a.palette), true));
        block.addView(head);
        block.addView(Ui.spacer(a, 10));
        LinearLayout chips = Ui.row(a);
        if (includeOff) {
            chips.addView(Ui.chip(a, a.palette, "Quality",
                !state.exactMode, v -> {
                    state.exactMode = false;
                    rebuild.run();
                }));
        }
        for (int mb : Logic.EXACT_TARGET_MB_CHIPS) {
            final int target = mb;
            chips.addView(Ui.chip(a, a.palette, mb + " MB",
                state.exactMode
                    && Logic.exactMbToBytes(state.exactMb)
                        == mb * 1_000_000L,
                v -> {
                    state.exactMode = true;
                    state.targetPresetBytes = 0;
                    state.exactMb = String.valueOf(target);
                    rebuild.run();
                }));
        }
        block.addView(chipGrid(a, chips, 3));
        if (state.exactMode) {
            long exactBytes = Logic.exactMbToBytes(state.exactMb);
            float sliderMb = exactBytes > 0
                ? Math.max(1f, Math.min(Logic.EXACT_TARGET_MAX_MB,
                    exactBytes / 1_000_000f)) : 10f;
            block.addView(Ui.spacer(a, 6));
            block.addView(sliderRange(a, 1f, sliderMb, Logic.EXACT_TARGET_MAX_MB,
                Ui.ACCENT, value -> {
                    state.exactMb = String.valueOf(
                        Math.max(1, Math.round(value)));
                    rebuild.run();
                }, null));
            EditText input = new EditText(a);
            input.setText(state.exactMb);
            input.setHint("Target size (MB)");
            input.setTextColor(a.palette.text);
            input.setHintTextColor(a.palette.muted);
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setSingleLine(true);
            input.setBackground(Ui.glass(a, a.palette, 14));
            input.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                Ui.dp(a, 16), Ui.dp(a, 13));
            input.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            input.setLayoutParams(Ui.matchWrap());
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(
                    CharSequence t, int st, int c, int af) {}
                @Override public void onTextChanged(
                    CharSequence t, int st, int b, int c) {
                    state.exactMb = t.toString();
                    if (state.exactDebounce != null) {
                        input.removeCallbacks(state.exactDebounce);
                    }
                    state.exactDebounce = () -> {
                        state.exactFocus = true;
                        rebuild.run();
                    };
                    input.postDelayed(state.exactDebounce,
                        Logic.EXACT_DEBOUNCE_MS);
                }
                @Override public void afterTextChanged(Editable t) {}
            });
            block.addView(input);
            if (state.exactFocus) {
                state.exactFocus = false;
                input.post(() -> {
                    input.requestFocus();
                    input.setSelection(input.getText().length());
                });
            }
        }
        return block;
    }

    /** One-tap Quick in one perfect premium frame: icon, title,
     *  one short line, clean toggle. Whole card tap toggles. */
    static View oneTapQuickCard(MainActivity a) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.iconTile2(a, a.palette, "spark", 44));
        row.addView(Ui.hSpacer(a, 12));
        LinearLayout textCol = Ui.column(a);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.addView(Ui.text(a, "One-tap Quick", 15,
            a.palette.text, true));
        textCol.addView(Ui.spacer(a, 2));
        textCol.addView(Ui.text(a,
            "Compress as soon as a video is picked.", 12,
            a.palette.muted, false));
        row.addView(textCol);
        View toggleView = toggle(a, a.prefs.quickAutoStart(),
            on -> a.prefs.quickAutoStart(on));
        row.addView(toggleView);
        card.addView(row);
        card.setContentDescription("One-tap Quick");
        card.setOnClickListener(v -> toggleView.performClick());
        Ui.ripple(card, a.palette, 22);
        return card;
    }

    static void renderSetup(MainActivity a, Store.VideoInfo info,
                            String mode, SetupState state) {
        LinearLayout page = Ui.column(a);
        String title = "Platform".equals(mode) ? "Platform"
            : "Quick".equals(mode) ? "Quick Compress" : "Custom";
        page.addView(a.backHeader(title, () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        // Clean head: only the small label. The big headline and
        // subtitle were crossed out by the user (v1.11.3); the
        // wide player is the hero now.
        col.addView(Ui.spacedLabel(a,
            "Platform".equals(mode) ? "PLATFORM PASS" : "SETUP",
            11, Ui.accentText(a.palette), 0.18f));
        col.addView(Ui.spacer(a, 10));
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 14));

        Runnable rebuild = () -> { a.markRefresh(); renderSetup(a, info, mode, state); };
        col.addView(PresetsScreen.bar(a, setupToolId(mode),
            () -> setupPresetValues(a, mode, state),
            p -> applySetupPreset(a, mode, state, p),
            rebuild));
        col.addView(Ui.spacer(a, 14));

        // Smart detection + one-tap Smart Best, our own lane.
        Logic.SmartBest best = Logic.smartBest(info.width, info.height,
            info.fps, info.sizeBytes, info.durationMs, info.bitrate,
            info.codec, Engine.hasH265Encoder());
        LinearLayout smartCard = Ui.card(a, a.palette);
        LinearLayout smartHead = Ui.row(a);
        smartHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView smartTitle = Ui.text(a,
            info.resolutionLabel() + " video detected", 14.5f,
            a.palette.text, true);
        smartTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        smartHead.addView(smartTitle);
        smartHead.addView(Ui.passBadge(a, a.palette, true, "SMART BEST"));
        smartCard.addView(smartHead);
        smartCard.addView(Ui.spacer(a, 6));
        smartCard.addView(Ui.text(a, best.reason, 12.5f,
            a.palette.muted, false));
        smartCard.addView(Ui.spacer(a, 12));
        LinearLayout smartRow = Ui.row(a);
        smartRow.addView(Ui.tonalButton(a, a.palette, "Apply Smart Best",
            v -> {
                a.haptic(v);
                state.quality = best.quality;
                state.opts.h265 = best.h265;
                state.opts.height = best.capShortSide;
                state.opts.fps = best.fps;
                state.opts.audioKbps = best.audioKbps;
                state.opts.mute = false;
                state.opts.aspect = 0;
                state.opts.bitrateKbps = best.bitrateKbps;
                rebuild.run();
            }));
        smartRow.addView(Ui.hSpacer(a, 10));
        smartRow.addView(Ui.tonalButton(a, a.palette, "Trim first",
            v -> tool(a, info, "Trim")));
        equalizeChildren(a, smartRow);
        smartCard.addView(smartRow);
        if (!"Custom".equals(mode)) {
            col.addView(smartCard);
            col.addView(Ui.spacer(a, 16));
        }

        if ("Quick".equals(mode)) {
            // Step 01 Compress Video tabs: Quality / Exact size
            // / For app (Platform targets in the same screen).
            state.exactMode = state.compressTab == 1;
            LinearLayout tabs = Ui.row(a);
            tabs.setBackground(Ui.glass(a, a.palette, 15));
            tabs.setPadding(Ui.dp(a, 5), Ui.dp(a, 5),
                Ui.dp(a, 5), Ui.dp(a, 5));
            String[] tabNames = {"Quality", "Exact size", "For app"};
            for (int i = 0; i < tabNames.length; i++) {
                final int tabIndex = i;
                boolean selected = state.compressTab == i;
                TextView tab = Ui.text(a, tabNames[i], 13,
                    selected ? Color.WHITE : a.palette.muted, true);
                tab.setGravity(Gravity.CENTER);
                if (selected) {
                    tab.setBackground(Ui.gradient(a, 12));
                }
                tab.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
                Ui.pressable(tab);
                tab.setContentDescription(tabNames[i] + " tab");
                tab.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (state.compressTab == tabIndex) return;
                    state.compressTab = tabIndex;
                    state.exactMode = tabIndex == 1;
                    if (tabIndex != 2) state.targetPresetBytes = 0;
                    rebuild.run();
                });
                tabs.addView(tab);
            }
            col.addView(tabs);
            col.addView(Ui.spacer(a, 16));
        } else if (!"Custom".equals(mode)) {
            LinearLayout tabs = Ui.row(a);
            tabs.setBackground(Ui.glass(a, a.palette, 15));
            tabs.setPadding(Ui.dp(a, 5), Ui.dp(a, 5),
                Ui.dp(a, 5), Ui.dp(a, 5));
            String[] tabNames = {"Target size", "Quality presets"};
            for (int i = 0; i < tabNames.length; i++) {
                final boolean qualitySide = i == 1;
                TextView tab = Ui.text(a, tabNames[i], 13,
                    state.qualityTab == qualitySide
                        ? Color.WHITE : a.palette.muted, true);
                tab.setGravity(Gravity.CENTER);
                if (state.qualityTab == qualitySide) {
                    tab.setBackground(Ui.gradient(a, 12));
                }
                tab.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
                Ui.pressable(tab);
                tab.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (state.qualityTab == qualitySide) return;
                    a.slideNextDirection = qualitySide ? 1 : -1;
                    state.qualityTab = qualitySide;
                    rebuild.run();
                });
                tabs.addView(tab);
            }
            col.addView(tabs);
            col.addView(Ui.spacer(a, 16));
        }

        if (state.qualityTab && "Platform".equals(mode)) {
            col.addView(sectionHead(a, "Quality presets", "Edit",
                () -> openPresets(a, rebuild)));
            col.addView(Ui.spacer(a, 11));
            List<Logic.QualityPreset> presets = a.prefs.qualityPresets();
            if (state.qualityPreset >= presets.size()) {
                state.qualityPreset = 0;
            }
            for (int i = 0; i < presets.size(); i++) {
                Logic.QualityPreset q = presets.get(i);
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                    Ui.dp(a, 16), Ui.dp(a, 13));
                if (state.qualityPreset == i) {
                    Ui.setBackgroundKeepPadding(card,
                        Ui.solid(a, 0xFF1A63D9, 22));
                }
                LinearLayout row = Ui.row(a);
                LinearLayout textCol = Ui.column(a);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                boolean sel = state.qualityPreset == i;
                textCol.addView(Ui.text(a, q.name, 15,
                    sel ? Color.WHITE : a.palette.text, true));
                textCol.addView(Ui.text(a, q.summary(), 12,
                    sel ? Color.WHITE : a.palette.muted, false));
                row.addView(textCol);
                card.addView(row);
                final int index = i;
                Ui.ripple(card, a.palette, 18);
                card.setOnClickListener(v -> {
                    a.hapticTick(v);
                    state.qualityPreset = index;
                    state.opts.height = q.height;
                    state.opts.fps = q.fps;
                    state.opts.audioKbps = q.audioKbps;
                    state.opts.mute = false;
                    rebuild.run();
                });
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
        } else if ("Quick".equals(mode) && state.compressTab == 1) {
            col.addView(exactTargetBlock(a, state, rebuild, false));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.text(a,
                "Exact size is a promise: the saved file is "
                    + "measured and never above this limit.",
                12, a.palette.muted, false));
        } else if ("Quick".equals(mode) && state.compressTab == 2) {
            col.addView(Ui.text(a, "Select platform", 15,
                a.palette.text, true));
            col.addView(Ui.spacer(a, 11));
            for (int i = 0; i < Logic.PLATFORMS.length; i += 3) {
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.TOP);
                for (int j = i;
                        j < Math.min(i + 3, Logic.PLATFORMS.length);
                        j++) {
                    Logic.Platform pl = Logic.PLATFORMS[j];
                    if (j > i) row.addView(Ui.hSpacer(a, 10));
                    row.addView(platformChip(a,
                        platformGlyph(pl.name),
                        Logic.platformShortName(pl.name),
                        (pl.limitMb >= 1000
                            ? Logic.trimNum(pl.limitMb / 1000)
                                + " GB"
                            : (int) pl.limitMb + " MB")
                            + (pl.sizeVerified ? "" : " target"),
                        state.platform == pl,
                        () -> {
                            state.platform = pl;
                            state.exactMode = false;
                            state.targetPresetBytes = 0;
                            rebuild.run();
                        }));
                }
                col.addView(row);
                col.addView(Ui.spacer(a, 10));
            }
            col.addView(Ui.text(a, state.platform.truthLine(),
                12, a.palette.muted, false));
        } else if ("Quick".equals(mode)) {
            col.addView(Ui.text(a, "Quality", 15, a.palette.text, true));
            col.addView(Ui.spacer(a, 10));
            LinearLayout qRow = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qRow.addView(Ui.chip(a, a.palette, q, q.equals(state.quality),
                    v -> {
                        state.quality = q;
                        applyQuality(state, q, info);
                        rebuild.run();
                    }));
            }
            col.addView(equalRow(a, qRow));
            col.addView(Ui.spacer(a, 12));
            col.addView(oneTapQuickCard(a));
        } else if ("Custom".equals(mode)) {
            state.exactMode = true;
            col.addView(customTargetBlock(a, info, state,
                rebuild));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.text(a,
                "Exact size is a promise: the saved file is "
                    + "measured and never above this target. "
                    + "It is never padded to reach it.",
                12, a.palette.muted, false));
        } else {
            col.addView(Ui.text(a, "Select platform", 15,
                a.palette.text, true));
            col.addView(Ui.spacer(a, 11));
            for (int i = 0; i < Logic.PLATFORMS.length; i += 3) {
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.TOP);
                for (int j = i; j < Math.min(i + 3, Logic.PLATFORMS.length); j++) {
                    Logic.Platform pl = Logic.PLATFORMS[j];
                    if (j > i) row.addView(Ui.hSpacer(a, 10));
                    row.addView(platformChip(a, platformGlyph(pl.name),
                        Logic.platformShortName(pl.name),
                        (pl.limitMb >= 1000
                            ? Logic.trimNum(pl.limitMb / 1000) + " GB"
                            : (int) pl.limitMb + " MB")
                            + (pl.sizeVerified ? "" : " target"),
                        !state.exactMode && state.targetPresetBytes == 0
                            && state.platform == pl,
                        () -> {
                            state.platform = pl;
                            state.exactMode = false;
                            state.targetPresetBytes = 0;
                            rebuild.run();
                        }));
                }
                col.addView(row);
                col.addView(Ui.spacer(a, 10));
            }
            LinearLayout exactRow = Ui.row(a);
            exactRow.addView(platformChip(a, "custom", "Exact MB",
                "Your own target", state.exactMode, () -> {
                    state.exactMode = true;
                    state.targetPresetBytes = 0;
                    rebuild.run();
                }));
            exactRow.addView(Ui.hSpacer(a, 10));
            List<Logic.TargetPreset> saved = a.prefs.targetPresets();
            exactRow.addView(platformChip(a, "gauge",
                state.targetPresetBytes > 0
                    ? state.targetPresetName : "Saved presets",
                saved.isEmpty() ? "None saved"
                    : saved.size() + " to choose from",
                state.targetPresetBytes > 0, () -> {
                    if (saved.isEmpty()) {
                        a.toast("No saved presets yet. Add one in Settings.");
                        return;
                    }
                    LinearLayout list = Ui.column(a);
                    final Dialog[] sheetRef = new Dialog[1];
                    for (Logic.TargetPreset preset : saved) {
                        LinearLayout row = Ui.row(a);
                        row.setPadding(Ui.dp(a, 8), Ui.dp(a, 10),
                            Ui.dp(a, 8), Ui.dp(a, 10));
                        row.addView(Ui.platformIcon(a,
                            Logic.platformIconKey(preset.name), 24, false));
                        row.addView(Ui.hSpacer(a, 11));
                        LinearLayout textCol = Ui.column(a);
                        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        textCol.addView(Ui.text(a, preset.name, 14,
                            a.palette.text, true));
                        textCol.addView(Ui.text(a, preset.sizeLabel(), 12,
                            a.palette.muted, false));
                        row.addView(textCol);
                        row.setOnClickListener(v -> {
                            if (sheetRef[0] != null) sheetRef[0].dismiss();
                            state.targetPresetBytes = preset.bytes();
                            state.targetPresetName = preset.name;
                            state.exactMode = false;
                            rebuild.run();
                        });
                        Ui.ripple(row, a.palette, 14);
                        list.addView(row);
                    }
                    sheetRef[0] = sheetDialog(a, "Saved presets", list, "Close", null);
                }));
            exactRow.addView(Ui.hSpacer(a, 10));
            exactRow.addView(platformChip(a, "sliders", "All presets",
                saved.size() + " saved", false,
                () -> openPresets(a, rebuild)));
            col.addView(exactRow);
            if (!state.exactMode && state.targetPresetBytes == 0) {
                col.addView(Ui.spacer(a, 10));
                col.addView(Ui.text(a, state.platform.truthLine(),
                    12, a.palette.muted, false));
            }
            if (state.exactMode) {
                col.addView(Ui.spacer(a, 12));
                col.addView(exactTargetBlock(a, state, rebuild,
                    false));
            }
            col.addView(Ui.spacer(a, 14));
            LinearLayout qualityRow = Ui.row(a);
            TextView qLabel = Ui.text(a, "Quality", 13,
                a.palette.muted, false);
            qLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            qualityRow.addView(qLabel);
            qualityRow.addView(Ui.text(a, state.quality, 13,
                a.palette.text, true));
            col.addView(qualityRow);
            col.addView(Ui.spacer(a, 8));
            LinearLayout qChips = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qChips.addView(Ui.chip(a, a.palette, q,
                    q.equals(state.quality),
                    v -> {
                        state.quality = q;
                        applyQuality(state, q, info);
                        rebuild.run();
                    }));
            }
            col.addView(equalRow(a, qChips));
        }

        // Numbers
        Long targetBytes = null;
        if (state.qualityTab && "Platform".equals(mode)) {
            List<Logic.QualityPreset> presets = a.prefs.qualityPresets();
            int idx = Math.min(state.qualityPreset, presets.size() - 1);
            if (idx >= 0 && info.sizeBytes > 0) {
                targetBytes = info.sizeBytes
                    * presets.get(idx).sizePercent / 100;
            }
        } else if ("Quick".equals(mode) && state.compressTab == 1) {
            long exact = Logic.exactMbToBytes(state.exactMb);
            if (exact > 0) targetBytes = exact;
        } else if ("Quick".equals(mode) && state.compressTab == 2) {
            targetBytes = state.platform.limitBytes();
        } else if (!"Quick".equals(mode)) {
            if (state.targetPresetBytes > 0) {
                targetBytes = state.targetPresetBytes;
            } else if (state.exactMode) {
                long exact = "Custom".equals(mode)
                    ? Logic.exactSizeToBytes(state.exactMb,
                        state.exactUnitGb)
                    : Logic.exactMbToBytes(state.exactMb);
                if (exact > 0) targetBytes = exact;
            } else {
                targetBytes = state.platform.limitBytes();
            }
        }
        boolean sourceHasAudio = info.audioTracks > 0
            || info.audioCodec != null;
        int audioBps = state.opts.mute || !sourceHasAudio ? 0
            : Logic.clampAudioBitrate(state.opts.audioKbps * 1000,
                Engine.maxAacBitrate());
        int cap = "Quick".equals(mode)
            ? Logic.qualityHeightCap(state.quality) : 0;
        int chosenHeight = state.opts.height;
        if (cap > 0 && chosenHeight == 0) chosenHeight = cap;
        int srcSide = Logic.shortSide(info.width, info.height);
        int effHeight = Logic.effectiveHeight(chosenHeight,
            srcSide > 0 ? srcSide : 1080);
        int outFps = state.opts.fps > 0 ? state.opts.fps
            : (info.fps > 0 ? info.fps : 30);
        // Step 01: planner runs through the tool's own engine.
        // Step 02: Platform plans at the aim bytes (98% of
        // limit); PASS is measured against the full limit.
        CompressVideoEngine compressEngine =
            new CompressVideoEngine(a, a.engine);
        boolean platformPlan = ("Platform".equals(mode)
                || ("Quick".equals(mode)
                    && state.compressTab == 2))
            && !state.exactMode && state.targetPresetBytes == 0
            && state.platform != null;
        Logic.TargetPlan plan = targetBytes != null
            ? compressEngine.planTarget(
                platformPlan
                    ? Logic.platformAimBytes(state.platform)
                    : targetBytes, info,
                audioBps, state.opts.mute,
                chosenHeight, outFps,
                state.opts.h265 || state.opts.av1)
            : null;
        int videoBitrate;
        int effectiveAudioBps = audioBps;
        if (plan != null) {
            videoBitrate = plan.videoBitrate;
            effectiveAudioBps = plan.audioBitrate;
            if (plan.outFps > 0) outFps = plan.outFps;
            if (plan.extreme && Engine.hasH265Encoder()
                    && !state.opts.av1) {
                state.opts.h265 = true;
            }
            // Auto step-down: the plan resolution is the truth.
            effHeight = Logic.shortSide(plan.outWidth, plan.outHeight);
        } else if ("Quick".equals(mode) && info.sizeBytes > 0) {
            int byQuality = Logic.suggestedBitrate(effHeight,
                outFps, state.opts.h265, state.quality);
            videoBitrate = Logic.quickVideoBitrate(info.sizeBytes,
                info.durationMs, info.bitrate, audioBps,
                70, byQuality);
        } else {
            videoBitrate = Logic.suggestedBitrate(effHeight,
                outFps, state.opts.h265, state.quality);
        }
        if (state.opts.bitrateKbps > 0 && plan == null) {
            videoBitrate = state.opts.bitrateKbps * 1000;
        }
        // Estimate from the effective clamped bitrate, always.
        int[] plannedSize = Logic.aspectSize(info.width, info.height,
            effHeight, state.opts.aspect);
        videoBitrate = Logic.clampVideoBitrate(videoBitrate,
            plannedSize[0], plannedSize[1], outFps);
        long estimate = Logic.estimateBytes(videoBitrate,
            effectiveAudioBps, info.durationMs);
        // Estimate from the effective clamped encode bitrate,
        // always: the never-bigger cap re-clamps to the encoder
        // floor, so an efficient source honestly shows the floor
        // size instead of a sub-floor promise the encoder cannot
        // make (forensic D-02).
        long[] cappedPlan = Logic.neverBiggerPlan(info.sizeBytes,
            info.durationMs, videoBitrate, effectiveAudioBps,
            plannedSize[0], plannedSize[1], outFps);
        videoBitrate = (int) cappedPlan[0];
        effectiveAudioBps = (int) cappedPlan[1];
        estimate = cappedPlan[2];
        boolean editsRequested = Logic.copyWouldDiscardEdits(
            state.opts.aspect, state.opts.mute, state.opts.height,
            srcSide, state.opts.fps, info.fps,
            state.opts.volumePercent);
        // Step 02 critic: size-fit is not platform-fit when
        // duration is over the platform maximum.
        boolean platformTooLong = platformPlan
            && Logic.platformTooLong(info.durationMs,
                state.platform);
        boolean alreadyUnder = targetBytes != null
            && info.sizeBytes > 0 && info.sizeBytes <= targetBytes
            && !editsRequested && !platformTooLong
            && !("Custom".equals(mode)
                && state.customForceEncode);
        if (alreadyUnder) estimate = info.sizeBytes;
        // Feasible from the final shown estimate, so badge,
        // estimate and encode share one number.
        boolean feasible = alreadyUnder
            || targetBytes == null || estimate <= targetBytes;
        boolean lowBitrateWarn = feasible && targetBytes != null
            && Logic.bitsPerPixel(videoBitrate, plannedSize[0],
                plannedSize[1], outFps)
                < Logic.minBitsPerPixel(state.opts.h265);

        col.addView(Ui.spacer(a, 14));
        LinearLayout estimateCard = Ui.card(a, a.palette);
        LinearLayout estHead = Ui.row(a);
        TextView estTitle = Ui.text(a, "Estimated result", 14,
            a.palette.text, true);
        estTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        estHead.addView(estTitle);
        if (targetBytes != null) {
            // PASS is a measured verdict after encoding, never an
            // estimate badge (forensic D-01).
            estHead.addView(Ui.passBadge(a, a.palette, feasible,
                Logic.preEncodeBadgeLabel(feasible, alreadyUnder)));
        }
        estimateCard.addView(estHead);
        estimateCard.addView(Ui.spacer(a, 8));
        LinearLayout estRow = Ui.row(a);
        estRow.setGravity(Gravity.BOTTOM);
        estRow.addView(Ui.text(a, Logic.formatBytesUnit(info.sizeBytes, "Auto"), 15,
            a.palette.muted, false));
        estRow.addView(Ui.text(a, "  →  ", 15, a.palette.muted, false));
        estRow.addView(Ui.gradientText(a, a.palette, Logic.formatBytesUnit(estimate, "Auto"), 26));
        estimateCard.addView(estRow);
        estimateCard.addView(Ui.spacer(a, 4));
        int codecCode = state.opts.av1 ? 2
            : state.opts.h265 ? 1 : 0;
        long encodeSeconds = Logic.estimateEncodeSeconds(
            info.durationMs, plannedSize[0], plannedSize[1],
            outFps, codecCode);
        if (targetBytes != null && plan != null) {
            estimateCard.addView(Ui.text(a,
                "Expected " + plannedSize[0] + "x"
                    + plannedSize[1] + " · " + outFps
                    + "fps · Quality "
                    + Logic.exactQualityLevel(plan,
                        state.opts.h265 || state.opts.av1),
                12.5f, a.palette.text, true));
            estimateCard.addView(Ui.spacer(a, 4));
        }
        estimateCard.addView(Ui.text(a,
            effHeight + "p · " + outFps + "fps · "
                + (state.opts.av1 ? "AV1"
                    : state.opts.h265 ? "H.265" : "H.264")
                + (targetBytes == null ? " · VBR" : " · CBR")
                + (encodeSeconds > 0
                    ? " · " + Logic.encodeTimeLabel(encodeSeconds)
                    : "")
                + (info.hdr
                    ? (state.opts.hdrKeep ? " · HDR kept"
                        : " · HDR to SDR") : ""),
            12, a.palette.muted, false));
        estimateCard.addView(Ui.spacer(a, 8));
        // Thermal + free-space warnings before starting.
        String thermalWarn = Logic.thermalWarning(
            CompressVideoEngine.thermalStatus(a));
        if (thermalWarn != null) {
            estimateCard.addView(Ui.text(a, thermalWarn, 12.5f,
                Ui.accentText(a.palette), true));
            estimateCard.addView(Ui.spacer(a, 6));
        }
        if (!CompressVideoEngine.hasFreeSpace(a,
                Math.max(estimate, info.sizeBytes))) {
            estimateCard.addView(Ui.text(a,
                "Low free space. Free up space before "
                    + "compressing.", 12.5f,
                Ui.accentText(a.palette), true));
            estimateCard.addView(Ui.spacer(a, 6));
        }
        if (lowBitrateWarn && !(plan != null && plan.extreme)) {
            estimateCard.addView(Ui.text(a,
                "Quality will drop at this size. A bigger "
                    + "target keeps more detail.", 12.5f,
                Ui.accentText(a.palette), true));
            estimateCard.addView(Ui.spacer(a, 6));
        }
        if (!feasible && plan != null
                && (("Quick".equals(mode)
                    && state.compressTab == 1)
                    || "Custom".equals(mode))) {
            long sensibleMb = Logic.smallestSensibleMb(
                plan.minEstimateBytes);
            TextView sensible = Ui.tonalButton(a, a.palette,
                "Use smallest sensible · " + sensibleMb + " MB",
                v -> {
                    state.exactUnitGb = sensibleMb >= 1000;
                    state.exactMb = Logic.exactInputText(
                        sensibleMb * Logic.DECIMAL_MB,
                        state.exactUnitGb);
                    state.targetPresetBytes = 0;
                    state.targetPresetName = "";
                    rebuild.run();
                });
            sensible.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, Ui.TOUCH_MIN)));
            estimateCard.addView(sensible);
            estimateCard.addView(Ui.spacer(a, 8));
        }
        String note;
        if (alreadyUnder) {
            note = "Already inside the limit.";
        } else if (plan != null && plan.extreme) {
            note = "Extreme target - quality will drop a lot.";
        } else if (!feasible) {
            note = "Smallest possible is about "
                + Logic.formatBytes(estimate) + ".";
        } else if (plan != null && plan.audioLowered) {
            note = plan.audioBitrate == 0
                ? "Audio removed to fit."
                : "Audio lowered to " + (plan.audioBitrate / 1000)
                    + "k to fit.";
        } else {
            note = null;
        }
        Logic.Guard guard = Logic.qualityGuard(info.sizeBytes, estimate,
            srcSide, effHeight, videoBitrate, plannedSize[0],
            plannedSize[1], outFps, state.opts.h265, chosenHeight);
        if (guard.warning != null && !alreadyUnder
                && !(plan != null && plan.extreme)) {
            estimateCard.addView(Ui.text(a, guard.warning, 12.5f,
                Ui.accentText(a.palette), true));
            estimateCard.addView(Ui.spacer(a, 6));
            if (guard.fixLabel != null) {
                TextView fixButton = Ui.tonalButton(a, a.palette,
                    guard.fixLabel, v -> {
                        if (guard.upscale) {
                            state.opts.height = 0;
                        } else if (guard.biggerThanInput) {
                            state.quality = "Smallest";
                            applyQuality(state, "Smallest", info);
                            state.opts.bitrateKbps = 0;
                        } else if (guard.fixCapShortSide > 0) {
                            state.opts.height = guard.fixCapShortSide;
                        }
                        rebuild.run();
                    });
                fixButton.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
                estimateCard.addView(fixButton);
                estimateCard.addView(Ui.spacer(a, 8));
            }
        }
        if (note != null) {
            estimateCard.addView(Ui.text(a, note, 12,
                Ui.accentText(a.palette), true));
            estimateCard.addView(Ui.spacer(a, 10));
        }
        final int sampleVideoBitrate = videoBitrate;
        final int sampleAudioBps = effectiveAudioBps;
        final int sampleEffHeight = effHeight;
        final int sampleFps = outFps;
        final long sampleEstimate = estimate;
        final Long finalSampleTarget = targetBytes;
        // Stale sample guard: settings change clears old sample.
        String sampleKeyNow = mode + "|" + state.compressTab
            + "|" + state.quality + "|" + targetBytes + "|"
            + state.opts.h265 + state.opts.av1
            + state.opts.hdrKeep + "|" + state.opts.height
            + "|" + state.opts.fps + "|" + state.opts.audioKbps
            + "|" + state.opts.mute + "|" + state.opts.aspect
            + "|" + state.opts.bitrateKbps;
        if (state.samplePath != null && state.sampleKey != null
                && !state.sampleKey.equals(sampleKeyNow)) {
            state.samplePath = null;
            state.sampleNote = null;
        }
        final String finalSampleKey = sampleKeyNow;
        LinearLayout sampleRow = Ui.row(a);
        TextView sampleButton = Ui.tonalButton(a, a.palette,
            state.sampleRunning ? "Making sample..."
                : "Try sample first", v -> {
                if (state.sampleRunning || a.jobRunning) {
                    a.toast("A job is already running.");
                    return;
                }
                state.sampleRunning = true;
                state.sampleKey = finalSampleKey;
                state.sampleNote = "Making sample...";
                rebuild.run();
                Engine.JobSpec sampleSpec = new Engine.JobSpec();
                sampleSpec.input = info.uri;
                sampleSpec.videoBitrate = sampleVideoBitrate;
                sampleSpec.audioBitrate = sampleAudioBps > 0
                    ? sampleAudioBps : 128_000;
                sampleSpec.h265 = state.opts.h265;
                sampleSpec.av1 = state.opts.av1;
                sampleSpec.hdrKeep = state.opts.hdrKeep;
                sampleSpec.vbr = Logic.compressUsesVbr(
                    finalSampleTarget != null);
                sampleSpec.capShortSide = sampleEffHeight < srcSide
                    ? sampleEffHeight : 0;
                sampleSpec.sourceWidth = info.width;
                sampleSpec.sourceHeight = info.height;
                sampleSpec.targetWidth = sampleSpec.capShortSide > 0
                    ? plannedSize[0] : 0;
                sampleSpec.targetHeight = sampleSpec.capShortSide > 0
                    ? plannedSize[1] : 0;
                sampleSpec.cropToFit = state.opts.aspect != 0;
                sampleSpec.aspect = state.opts.aspect;
                sampleSpec.fitMode = state.opts.fitMode;
                sampleSpec.panX = state.opts.panX;
                sampleSpec.panY = state.opts.panY;
                sampleSpec.cropScale = state.opts.cropScale;
                if (sampleSpec.cropToFit) {
                    sampleSpec.capShortSide = Math.max(
                        sampleSpec.capShortSide,
                        Math.min(plannedSize[0], plannedSize[1]));
                    sampleSpec.targetWidth = plannedSize[0];
                    sampleSpec.targetHeight = plannedSize[1];
                }
                sampleSpec.frameRate = sampleFps;
                sampleSpec.mute = state.opts.mute
                    || sampleAudioBps == 0;
                sampleSpec.volumePercent = state.opts.volumePercent;
                a.runSamplePreview(sampleSpec, info,
                    (file, sampleBytes, sampleMs, error, fallbackNote) -> {
                        state.sampleRunning = false;
                        if (error != null || file == null) {
                            state.sampleNote = "Sample failed: " + error;
                        } else {
                            state.samplePath = file.getAbsolutePath();
                            state.sampleStartMs =
                                Logic.sampleWindow(
                                    info.durationMs)[0];
                            long full = Logic.sampleEstimateBytes(
                                sampleBytes, sampleMs, info.durationMs);
                            state.sampleNote = Logic
                                .sampleProjectionConsistent(
                                    sampleBytes, sampleMs,
                                    info.durationMs, sampleEstimate)
                                ? "Sample " + Logic.formatBytes(sampleBytes)
                                    + " - full about "
                                    + Logic.formatBytes(full) + "."
                                : "Sample ready.";
                        }
                        rebuild.run();
                    });
            });
        sampleButton.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        sampleRow.addView(sampleButton);
        if (state.samplePath != null) {
            sampleRow.addView(Ui.hSpacer(a, 10));
            TextView playSample = Ui.tonalButton(a, a.palette,
                "Play sample", v -> {
                    LinearLayout body = Ui.column(a);
                    int sampleScreenDp = Math.round(a.getResources()
                        .getDisplayMetrics().widthPixels
                        / a.getResources().getDisplayMetrics().density);
                    int[] sampleBox = Logic.playerBoxDp(
                        sampleScreenDp - 32, info.width, info.height);
                    Ui.PlayerView samplePlayer = new Ui.PlayerView(
                        a, a.palette,
                        Uri.fromFile(new java.io.File(state.samplePath)),
                        sampleBox[1]);
                    samplePlayer.setPlayerSize(sampleBox[0], sampleBox[1]);
                    body.addView(samplePlayer);
                    sheetDialog(a, "Sample preview", body, "Close", null);
                });
            playSample.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            sampleRow.addView(playSample);
        }
        estimateCard.addView(sampleRow);
        if (state.sampleNote != null) {
            estimateCard.addView(Ui.spacer(a, 8));
            estimateCard.addView(Ui.text(a, state.sampleNote, 12,
                a.palette.muted, false));
        }
        if (state.samplePath != null) {
            // Step 01 before/after sample wipe: same moment in
            // the original and in the real sample encode.
            estimateCard.addView(Ui.spacer(a, 10));
            estimateCard.addView(Ui.text(a,
                "Before / after sample", 13, a.palette.text, true));
            estimateCard.addView(Ui.spacer(a, 8));
            WipeView sampleWipe = new WipeView(a);
            sampleWipe.setContentDescription(
                "Before and after sample. Drag to move the divider.");
            int wipeScreenDp = Math.round(a.getResources()
                .getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
            int[] wipeBox = Logic.compareBoxDp(
                wipeScreenDp - Ui.SPACE_PAGE * 2 - 32,
                info.width, info.height);
            LinearLayout.LayoutParams wipeLp =
                new LinearLayout.LayoutParams(
                    Ui.dp(a, wipeBox[0]), Ui.dp(a, wipeBox[1]));
            wipeLp.gravity = Gravity.CENTER_HORIZONTAL;
            sampleWipe.setLayoutParams(wipeLp);
            sampleWipe.setLabels(
                Logic.wipeLabel("Before", info.sizeBytes,
                    info.width, info.height),
                Logic.wipeLabel("After sample", estimate,
                    plannedSize[0], plannedSize[1]));
            estimateCard.addView(sampleWipe);
            estimateCard.addView(Ui.spacer(a, 6));
            estimateCard.addView(Ui.text(a,
                "Drag the divider. Same moment, sample encode.",
                12, a.palette.muted, false));
            final String wipePath = state.samplePath;
            final long wipeStart = state.sampleStartMs;
            a.thumbExecutor.execute(() -> {
                android.graphics.Bitmap beforeBmp = Store.frameAt(
                    a, info.uri, wipeStart + 500, 720);
                android.graphics.Bitmap afterBmp = Store.frameAt(
                    a, Uri.fromFile(new java.io.File(wipePath)),
                    500, 720);
                a.main.post(() ->
                    sampleWipe.setFrames(beforeBmp, afterBmp));
            });
        }
        col.addView(estimateCard);
        // Step 02 PlatformFitEngine assessment: size AND
        // duration gate, trim/split offer, share unchanged.
        boolean platformMode = "Platform".equals(mode)
            || ("Quick".equals(mode) && state.compressTab == 2);
        if (platformMode && state.platform != null
                && !state.exactMode && !state.qualityTab
                && state.targetPresetBytes == 0) {
            PlatformFitEngine fitEngine =
                new PlatformFitEngine(a, a.engine);
            PlatformFitEngine.Assessment assess = fitEngine.assess(
                info, state.platform, effectiveAudioBps,
                state.opts.mute, chosenHeight, outFps,
                state.opts.h265 || state.opts.av1);
            col.addView(Ui.spacer(a, 14));
            LinearLayout fitCard = Ui.card(a, a.palette);
            LinearLayout fitHead = Ui.row(a);
            TextView fitTitle = Ui.text(a,
                "Fit for " + state.platform.name, 14,
                a.palette.text, true);
            fitTitle.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            fitHead.addView(fitTitle);
            fitHead.addView(Ui.passBadge(a, a.palette,
                assess.state == Logic.PLATFORM_FITS_ALREADY
                    || assess.state == Logic.PLATFORM_FIT_ENCODE,
                assess.state == Logic.PLATFORM_FITS_ALREADY
                    ? "ALREADY FITS"
                    : assess.state == Logic.PLATFORM_TOO_LONG
                        ? "TOO LONG"
                        : assess.state == Logic.PLATFORM_IMPOSSIBLE
                            ? "CANNOT FIT" : "CAN FIT"));
            fitCard.addView(fitHead);
            fitCard.addView(Ui.spacer(a, 6));
            fitCard.addView(Ui.text(a, assess.line, 12.5f,
                a.palette.muted, false));
            if (!state.platform.aspectAdvice.isEmpty()) {
                fitCard.addView(Ui.spacer(a, 4));
                fitCard.addView(Ui.text(a,
                    state.platform.aspectAdvice, 12,
                    a.palette.muted, false));
            }
            if (!state.platform.sourceUrl.isEmpty()) {
                fitCard.addView(Ui.spacer(a, 4));
                fitCard.addView(Ui.text(a,
                    "Limit checked " + state.platform.lastChecked
                        + " · " + state.platform.sourceUrl, 11,
                    a.palette.muted, false));
            }
            if (state.opts.h265 || state.opts.av1) {
                fitCard.addView(Ui.spacer(a, 4));
                fitCard.addView(Ui.text(a,
                    "H.264 is safest for upload. "
                        + (state.opts.av1 ? "AV1" : "H.265")
                        + " may not play everywhere.", 12,
                    Ui.accentText(a.palette), true));
            }
            if (assess.state == Logic.PLATFORM_TOO_LONG) {
                fitCard.addView(Ui.spacer(a, 10));
                LinearLayout gateRow = Ui.row(a);
                TextView trimBtn = Ui.tonalButton(a, a.palette,
                    "Trim to " + Logic.formatDuration(
                        state.platform.maxDurationMs),
                    v -> toolRange(a, info, 0,
                        state.platform.maxDurationMs));
                trimBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                gateRow.addView(trimBtn);
                gateRow.addView(Ui.hSpacer(a, 10));
                final long[][] ranges = assess.splitRanges;
                final int splitAudioBps = effectiveAudioBps;
                final int splitCap = chosenHeight;
                final int splitFps = outFps;
                TextView splitBtn = Ui.tonalButton(a, a.palette,
                    "Split into " + ranges.length + " parts",
                    v -> {
                        a.haptic(v);
                        for (int i = 0; i < ranges.length; i++) {
                            long partMs = ranges[i][1]
                                - ranges[i][0];
                            Logic.TargetPlan partPlan =
                                Logic.planEncode(
                                    Logic.platformAimBytes(
                                        state.platform),
                                    partMs, splitAudioBps,
                                    state.opts.mute,
                                    info.width, info.height,
                                    splitCap, splitFps,
                                    state.opts.h265
                                        || state.opts.av1);
                            Engine.JobSpec part =
                                new Engine.JobSpec();
                            part.input = info.uri;
                            part.videoBitrate =
                                partPlan.videoBitrate;
                            part.audioBitrate =
                                partPlan.audioBitrate > 0
                                    ? partPlan.audioBitrate
                                    : 128_000;
                            part.mute = state.opts.mute
                                || partPlan.audioBitrate == 0;
                            part.h265 = state.opts.h265;
                            part.av1 = state.opts.av1;
                            part.hdrKeep = state.opts.hdrKeep;
                            part.sourceWidth = info.width;
                            part.sourceHeight = info.height;
                            part.capShortSide = Logic.shortSide(
                                partPlan.outWidth,
                                partPlan.outHeight) < srcSide
                                ? Logic.shortSide(
                                    partPlan.outWidth,
                                    partPlan.outHeight) : 0;
                            part.targetWidth = partPlan.outWidth;
                            part.targetHeight = partPlan.outHeight;
                            part.frameRate = partPlan.outFps > 0
                                ? partPlan.outFps : splitFps;
                            part.trimStartMs = ranges[i][0];
                            part.trimEndMs = ranges[i][1];
                            part.platformName = state.platform.name;
                            part.vbr = false;
                            String partName = a.buildOutputName(
                                info, state.platform.name
                                    + " part " + (i + 1) + " of "
                                    + ranges.length,
                                "mp4", part.videoBitrate / 1000,
                                part.audioBitrate / 1000,
                                part.mute, part.h265,
                                partPlan.outHeight,
                                part.frameRate);
                            final boolean last =
                                i == ranges.length - 1;
                            a.executeJob(part, info, "Platform",
                                partName,
                                state.platform.limitBytes(),
                                false,
                                new MainActivity.JobCallback() {
                                    @Override public void onDone(
                                            MainActivity.ResultData
                                                data) {
                                        if (last) {
                                            result(a, data);
                                        }
                                    }
                                    @Override public void onError(
                                            String msg) {
                                        rebuild.run();
                                    }
                                });
                        }
                        rebuild.run();
                    });
                splitBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                gateRow.addView(splitBtn);
                fitCard.addView(gateRow);
            }
            if (assess.state == Logic.PLATFORM_FITS_ALREADY) {
                fitCard.addView(Ui.spacer(a, 10));
                TextView shareBtn = Ui.tonalButton(a, a.palette,
                    "Share unchanged", v -> {
                        Intent intent = new Intent(
                            Intent.ACTION_SEND);
                        intent.setType("video/*");
                        intent.putExtra(Intent.EXTRA_STREAM,
                            info.uri);
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            a.startActivity(Intent.createChooser(
                                intent, "Share"));
                        } catch (Exception e) {
                            a.toast("No app found to share with.");
                        }
                    });
                shareBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                fitCard.addView(shareBtn);
            }
            col.addView(fitCard);
        }
        if ("Custom".equals(mode) && targetBytes != null) {
            ExactSizeEngine exactEngine =
                new ExactSizeEngine(a, a.engine);
            ExactSizeEngine.Assessment assess =
                exactEngine.assess(info, targetBytes,
                    effectiveAudioBps, state.opts.mute,
                    chosenHeight, outFps,
                    state.opts.h265 || state.opts.av1);
            col.addView(Ui.spacer(a, 14));
            LinearLayout exactCard = Ui.card(a, a.palette);
            LinearLayout exactHead = Ui.row(a);
            TextView exactTitle = Ui.text(a, "Custom size",
                14, a.palette.text, true);
            exactTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            exactHead.addView(exactTitle);
            exactHead.addView(Ui.passBadge(a, a.palette,
                assess.state == Logic.CUSTOM_CAN_FIT
                    || assess.state
                        == Logic.CUSTOM_ALREADY_SMALLER,
                assess.state == Logic.CUSTOM_ALREADY_SMALLER
                    ? "ALREADY SMALLER"
                    : assess.state == Logic.CUSTOM_TOO_SMALL
                        ? "TOO SMALL" : "CAN FIT"));
            exactCard.addView(exactHead);
            exactCard.addView(Ui.spacer(a, 6));
            exactCard.addView(Ui.text(a, assess.line, 12.5f,
                a.palette.muted, false));
            if (assess.state
                    == Logic.CUSTOM_ALREADY_SMALLER
                    && editsRequested) {
                exactCard.addView(Ui.spacer(a, 8));
                exactCard.addView(Ui.text(a,
                    "Your edits will be encoded and measured "
                        + "under the target. Share unchanged "
                        + "would drop those edits.",
                    12, Ui.accentText(a.palette), true));
            }
            if (assess.state
                    == Logic.CUSTOM_ALREADY_SMALLER
                    && !editsRequested) {
                exactCard.addView(Ui.spacer(a, 10));
                LinearLayout alreadyRow = Ui.row(a);
                TextView shareBtn = Ui.tonalButton(a, a.palette,
                    "Share unchanged", v -> {
                        Intent intent = new Intent(
                            Intent.ACTION_SEND);
                        intent.setType("video/*");
                        intent.putExtra(Intent.EXTRA_STREAM,
                            info.uri);
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            a.startActivity(Intent.createChooser(
                                intent, "Share"));
                        } catch (Exception e) {
                            a.toast("No app found to share with.");
                        }
                    });
                shareBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                alreadyRow.addView(shareBtn);
                alreadyRow.addView(Ui.hSpacer(a, 10));
                TextView encodeBtn = Ui.tonalButton(a, a.palette,
                    state.customForceEncode
                        ? "Use unchanged copy"
                        : "Encode anyway", v -> {
                        state.customForceEncode =
                            !state.customForceEncode;
                        rebuild.run();
                    });
                encodeBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                alreadyRow.addView(encodeBtn);
                exactCard.addView(alreadyRow);
                exactCard.addView(Ui.spacer(a, 8));
                exactCard.addView(Ui.text(a,
                    state.customForceEncode
                        ? "Encoding again adds no quality. "
                            + "The result is measured, never "
                            + "above the target and never padded."
                        : "Save copy below keeps the exact "
                            + "original file, measured.",
                    12, Ui.accentText(a.palette), true));
            }
            col.addView(exactCard);
        }
        col.addView(Ui.spacer(a, 18));
        // Step 01: advanced options collapsed by default.
        LinearLayout advHead = Ui.row(a);
        advHead.setGravity(Gravity.CENTER_VERTICAL);
        advHead.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        TextView advTitle = Ui.text(a, "Advanced options", 15,
            a.palette.text, true);
        advTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        advHead.addView(advTitle);
        advHead.addView(Ui.text(a,
            state.advancedOpen ? "Hide" : "Show", 13,
            Ui.accentText(a.palette), true));
        advHead.setContentDescription(state.advancedOpen
            ? "Hide advanced options" : "Show advanced options");
        Ui.pressable(advHead);
        advHead.setOnClickListener(v -> {
            a.hapticTick(v);
            state.advancedOpen = !state.advancedOpen;
            rebuild.run();
        });
        col.addView(advHead);
        if (!state.advancedOpen && a.cachedPlayer != null) {
            a.cachedPlayer.setAspectOverlay(state.opts.aspect,
                state.opts.fitMode, info.width, info.height,
                state.opts.panX, state.opts.panY,
                state.opts.cropScale,
                (panX, panY, cropScale) -> {
                    state.opts.panX = panX;
                    state.opts.panY = panY;
                    state.opts.cropScale = cropScale;
                });
        }
        if (state.advancedOpen) {
            col.addView(Ui.spacer(a, 10));
            col.addView(optionsBlock(a, state.opts, info, rebuild,
                targetBytes != null, videoBitrate / 1000,
                effectiveAudioBps));
        }
        col.addView(Ui.spacer(a, 22));

        LinearLayout actionArea = Ui.column(a);
        actionArea.setBackground(Ui.sheetSurface(a, a.palette));
        actionArea.setPadding(Ui.dp(a, 12), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 14));
        final Long finalTarget = targetBytes;
        final int finalVideoBitrate = videoBitrate;
        final int effAudio = effectiveAudioBps;
        final int effH = effHeight;
        final int finalFps = outFps;
        final long finalEstimate = estimate;
        final long finalEncodeSeconds = encodeSeconds;
        final int[] encodeSize = Logic.aspectSize(
            info.width, info.height, effHeight, state.opts.aspect);
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13, Ui.ERROR, true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                // Clean progress only: no Queue button, no footer.
                actionArea.addView(jobStrip(a, rebuild));
                return;
            }
            // Step 01 sticky estimate above the big button.
            TextView stickyEst = Ui.text(a,
                Logic.formatBytes(info.sizeBytes) + " \u2192 "
                    + Logic.formatBytes(finalEstimate) + " \u00b7 "
                    + effH + "p " + finalFps + "fps "
                    + (state.opts.av1 ? "AV1"
                        : state.opts.h265 ? "H.265" : "H.264")
                    + (finalEncodeSeconds > 0
                        ? " \u00b7 " + Logic.encodeTimeLabel(
                            finalEncodeSeconds)
                        : ""),
                12.5f, a.palette.muted, true);
            stickyEst.setGravity(Gravity.CENTER);
            actionArea.addView(stickyEst);
            actionArea.addView(Ui.spacer(a, 8));
            {
                if (!feasible && !a.jobRunning) {
                    TextView trimBtn = Ui.tonalButton(a, a.palette,
                        "Trim this video first",
                        v -> tool(a, info, "Trim"));
                    trimBtn.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
                    actionArea.addView(trimBtn);
                    actionArea.addView(Ui.spacer(a, 10));
                }
                String label = platformTooLong
                    ? "Too long · trim or split above"
                    : alreadyUnder && "Custom".equals(mode)
                        ? "Save copy · already smaller"
                    : alreadyUnder ? "Save copy · already fits"
                    : "Custom".equals(mode)
                            && finalTarget != null
                        ? "Compress to "
                            + Logic.formatBytes(finalTarget)
                            + "  \u2192"
                    : !feasible ? "Compress to smallest possible"
                    : ("Platform".equals(mode)
                            || ("Quick".equals(mode)
                                && state.compressTab == 2))
                        && state.platform != null
                        && !state.exactMode
                        && state.targetPresetBytes == 0
                        ? "Fit for " + state.platform.name
                            + "  \u2192"
                        : "Compress Video  \u2192";
                TextView button = Ui.primaryButton(a, label, v -> {
                    a.haptic(v);
                    if (platformTooLong) {
                        a.toast("Too long for "
                            + state.platform.name
                            + ". Trim it or split it into "
                            + "parts above.");
                        return;
                    }
                    java.util.List<Logic.QualityPreset> qps =
                        a.prefs.qualityPresets();
                    String presetName = state.qualityTab
                            && "Platform".equals(mode)
                            && !qps.isEmpty()
                        ? qps.get(Math.max(0, Math.min(
                            state.qualityPreset,
                            qps.size() - 1))).name
                        : state.targetPresetBytes > 0
                            ? state.targetPresetName
                            : "Quick".equals(mode)
                                    && state.compressTab == 0
                                ? state.quality
                                : "Custom".equals(mode)
                                    ? (state.targetPresetBytes > 0
                                        ? state.targetPresetName
                                        : "Custom "
                                            + Logic.formatBytes(
                                                finalTarget == null
                                                    ? 0 : finalTarget))
                                : state.exactMode ? "Exact"
                                : state.platform.name;
                    String outName = a.buildOutputName(info, presetName,
                        "mp4", finalVideoBitrate / 1000,
                        effAudio / 1000,
                        effAudio == 0,
                        state.opts.h265, encodeSize[1], finalFps);
                    if (alreadyUnder && finalTarget != null
                            && (a.jobRunning || !a.jobQueue.isEmpty())) {
                        // Busy: queue a lossless whole-file copy
                        // instead of jumping the line.
                        Engine.JobSpec copySpec = new Engine.JobSpec();
                        copySpec.input = info.uri;
                        copySpec.videoBitrate = finalVideoBitrate;
                        copySpec.audioBitrate = effAudio > 0
                            ? effAudio : 128_000;
                        copySpec.h265 = state.opts.h265;
                        copySpec.sourceWidth = info.width;
                        copySpec.sourceHeight = info.height;
                        copySpec.trimStartMs = 0;
                        copySpec.trimEndMs = info.durationMs;
                        copySpec.losslessTrim = true;
                        copySpec.platformName = presetName;
                        copySpec.exactLimit =
                            "Custom".equals(mode)
                            || ("Quick".equals(mode)
                                && state.compressTab == 1);
                        String copyToolLabel =
                            "Platform".equals(mode)
                                || ("Quick".equals(mode)
                                    && state.compressTab == 2)
                            ? "Platform"
                            : "Quick".equals(mode)
                                ? "Quick Compress" : "Custom";
                        a.executeJob(copySpec, info, copyToolLabel,
                            outName, finalTarget, false,
                            new MainActivity.JobCallback() {
                                @Override public void onDone(
                                        MainActivity.ResultData data) {
                                    if ("Custom".equals(mode)) {
                                        a.prefs.addRecentCustomSize(
                                            finalTarget);
                                    }
                                    result(a, data);
                                }
                                @Override public void onError(String msg) {
                                    rebuild.run();
                                }
                            });
                        rebuild.run();
                    } else if (alreadyUnder && finalTarget != null) {
                        a.jobRunning = true;
                        a.jobTitle = info.name;
                        a.jobStatus = "Saving copy";
                        a.jobProgress = 0;
                        a.notifyJobUi();
                        a.executor.execute(() -> {
                            // Step 03 critic: verified copy
                            // only, free space first, measured
                            // bytes or honest failure. No
                            // unmeasured PASS fallback.
                            if (!CompressVideoEngine.hasFreeSpace(
                                    a, info.sizeBytes)) {
                                a.jobRunning = false;
                                a.jobError = "Low free space. "
                                    + "Free up space before "
                                    + "saving the copy.";
                                a.notifyJobUi();
                                return;
                            }
                            SaveVerify.Saved verifiedCopy =
                                SaveVerify.copyOriginalVerified(
                                    a, info.uri, outName,
                                    a.prefs.saveFolder());
                            Uri uri = verifiedCopy.verified
                                ? verifiedCopy.uri : null;
                            a.jobRunning = false;
                            if (uri == null) {
                                a.jobError = "Could not save "
                                    + "the copy.";
                                a.notifyJobUi();
                                return;
                            }
                            long savedBytes = verifiedCopy.bytes;
                            String copyTool = "Platform".equals(mode)
                                    || ("Quick".equals(mode)
                                        && state.compressTab == 2)
                                ? "Platform"
                                : "Quick".equals(mode)
                                    ? "Quick Compress" : "Custom";
                            Store.HistoryEntry entry =
                                new Store.HistoryEntry();
                            entry.id = System.currentTimeMillis();
                            entry.timeMs = System.currentTimeMillis();
                            entry.title = outName;
                            entry.tool = copyTool;
                            entry.inputBytes = info.sizeBytes;
                            entry.outputBytes = savedBytes;
                            entry.outputUri = uri.toString();
                            entry.pass = Logic.isPass(savedBytes,
                                finalTarget);
                            entry.note = presetName
                                + ". Already inside the limit, "
                                + "saved unchanged, measured.";
                            HistoryStore.add(a, entry);
                            if ("Custom".equals(mode)) {
                                a.prefs.addRecentCustomSize(
                                    finalTarget);
                            }
                            MainActivity.ResultData data =
                                new MainActivity.ResultData();
                            data.title = outName;
                            data.tool = copyTool;
                            data.inputBytes = info.sizeBytes;
                            data.outputBytes = savedBytes;
                            data.outputUri = uri;
                            data.pass = entry.pass;
                            data.note = entry.note;
                            data.inputUri = info.uri;
                            data.platformName = presetName;
                            data.limitBytes = finalTarget;
                            data.specLine = info.width + "x"
                                + info.height + " · "
                                + Logic.codecLabel(info.codec)
                                + (info.fps > 0
                                    ? " · " + info.fps + "fps" : "")
                                + (info.bitrate > 0
                                    ? " · " + (info.bitrate / 1000)
                                        + " kbps" : "")
                                + (info.audioCodec != null
                                    ? " · audio kept" : " · no audio");
                            a.main.post(() -> result(a, data));
                        });
                        rebuild.run();
                    } else {
                        Engine.JobSpec spec = new Engine.JobSpec();
                        spec.input = info.uri;
                        spec.videoBitrate = finalVideoBitrate;
                        spec.audioBitrate = effAudio > 0
                            ? effAudio : 128_000;
                        spec.h265 = state.opts.h265;
                        spec.capShortSide = effH < srcSide ? effH : 0;
                        spec.cropToFit = state.opts.aspect != 0;
                        spec.aspect = state.opts.aspect;
                        spec.fitMode = state.opts.fitMode;
                        spec.panX = state.opts.panX;
                        spec.panY = state.opts.panY;
                        spec.cropScale = state.opts.cropScale;
                        if (spec.cropToFit) {
                            spec.capShortSide = Math.max(spec.capShortSide,
                                Math.min(encodeSize[0], encodeSize[1]));
                        }
                        spec.sourceWidth = info.width;
                        spec.sourceHeight = info.height;
                        spec.targetWidth = (spec.capShortSide > 0
                            || spec.cropToFit) ? encodeSize[0] : 0;
                        spec.targetHeight = (spec.capShortSide > 0
                            || spec.cropToFit) ? encodeSize[1] : 0;
                        spec.frameRate = finalFps;
                        spec.mute = state.opts.mute
                            || effAudio == 0;
                        spec.volumePercent = state.opts.volumePercent;
                        spec.platformName = finalTarget != null
                            ? presetName : null;
                        spec.neverBigger = true;
                        spec.av1 = state.opts.av1;
                        spec.hdrKeep = state.opts.hdrKeep;
                        spec.exactLimit = "Quick".equals(mode)
                            ? state.compressTab == 1
                            : "Custom".equals(mode)
                                || (state.exactMode
                                    && !"Platform".equals(mode));
                        spec.vbr = Logic.compressUsesVbr(
                            finalTarget != null);
                        String toolLabel = "Platform".equals(mode)
                                || ("Quick".equals(mode)
                                    && state.compressTab == 2)
                            ? "Platform"
                            : "Quick".equals(mode) ? "Quick Compress"
                            : "Custom";
                        a.executeJob(spec, info, toolLabel, outName,
                            finalTarget, false,
                            new MainActivity.JobCallback() {
                                @Override public void onDone(
                                        MainActivity.ResultData data) {
                                    if ("Custom".equals(mode)
                                            && finalTarget != null) {
                                        a.prefs.addRecentCustomSize(
                                            finalTarget);
                                    }
                                    result(a, data);
                                }
                                @Override public void onError(String msg) {
                                    rebuild.run();
                                }
                            });
                        rebuild.run();
                    }
                });
                if (finalTarget == null && !"Quick".equals(mode)) {
                    // Disabled reads disabled, solid muted, no alpha.
                    button.setBackground(Ui.glass(a, a.palette, 17));
                    button.setTextColor(a.palette.muted);
                    button.setContentDescription(
                        "Compress, off until a target size is entered");
                    button.setOnClickListener(v ->
                        a.toast("Enter a target size in MB first."));
                }
                actionArea.addView(button);
                actionArea.addView(Ui.spacer(a, 10));
                TextView foot = Ui.text(a,
                    "Original file will not be changed.",
                    11.5f, a.palette.muted, false);
                foot.setGravity(Gravity.CENTER);
                actionArea.addView(foot);
            }
        };
        renderAction.run();
        if (state.autoStart && !state.autoStarted && !a.jobRunning) {
            state.autoStarted = true;
            actionArea.post(() -> {
                for (int i = 0; i < actionArea.getChildCount(); i++) {
                    View child = actionArea.getChildAt(i);
                    if (child instanceof TextView
                            && ((TextView) child).getText() != null
                            && ((TextView) child).getText().toString()
                                .startsWith("Compress Video")) {
                        child.performClick();
                        break;
                    }
                }
            });
        }

        android.widget.ScrollView setupScroll = a.scroll(col);
        setupScroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        page.addView(setupScroll);
        page.addView(actionArea);
        a.enterSubScreen("Setup:" + mode + ":" + info.uri, rebuild);
        a.setScreen(page);
    }

    // ------------------------------------------------------------ Tools

    static final class ToolState {
        float trimStartSec = 0f;
        float trimEndSec = -1f;
        int resizeHeight = 720;
        int resizeWidth = 0;
        int resizeExactHeight = 0;
        int resizePercent = 0;
        // Step 10 Resize state: one selection model.
        int resizeKind = 0; // 0 preset 1 percent 2 custom
        int resizeMode = Logic.RESIZE_FIT;
        boolean resizeLock = true;
        int resizeCustomW = 0;
        int resizeCustomH = 0;
        String resizeNote = "";
        float speed = 1.5f;
        boolean convertH265;
        // Step 09 Video Codec state.
        int convertCodec = 0; // 0 H.264 1 H.265 2 AV1
        boolean convertHdrKeep = true;
        CodecConvertEngine.SourceProbe codecProbe;
        boolean codecProbeStarted;
        String convertQuality = "Original";
        int convertBitrateKbps = 0; // 0 = auto from quality
        int convertHeight = 0; // 0 = original size
        int audioKbps = 192;
        float audioTrimStartSec = 0f;
        float audioTrimEndSec = -1f;
        boolean audioCopy = true;
        // Step 11 Video Converter state.
        int extractFormat = Logic.EXTRACT_M4A;
        int extractTrack = 0;
        String extractName = null;   // null = not edited yet
        String extractTitle = null;
        String extractArtist = null;
        java.util.List<AudioExtractEngine.Track> extractTracks;
        boolean extractProbeStarted;
        float[] extractPeaks;
        String extractPeaksKey = "";
        boolean extractPeaksLoading;
        boolean losslessTrim = true;
        // Step 06 Video Cutter state.
        final java.util.List<long[]> cutRanges =
            new java.util.ArrayList<>();
        int cutZoomLevel = 0;
        boolean cutFocusEnd = false;
        String cutKeyframeLine = "";
        long cutKeyframeForStart = -1;
        boolean cutKeyframeProbing = false;
        // Step 08 Video Speed state.
        boolean speedRamp = false;
        float speedPartStartSec = 0f;
        float speedPartEndSec = -1f;
        boolean speedMute = false;
    }

    // Step 08: same-file reopen keeps speed settings.
    static String retainedSpeedUri;
    static float retainedSpeed = 1f;
    static boolean retainedSpeedRamp;
    static float retainedSpeedPartStartSec;
    static float retainedSpeedPartEndSec = -1f;
    static boolean retainedSpeedMute;
    // Step 09: same-file reopen keeps codec settings+scroll.
    static String retainedCodecUri;
    static int retainedCodec = 0;
    static String retainedCodecQuality = "Original";
    static int retainedCodecBitrateKbps;
    static int retainedCodecHeight;
    static boolean retainedCodecHdrKeep = true;
    static int retainedCodecScrollY;
    // Step 10: same-file reopen keeps resize selection+scroll.
    static String retainedResizeUri;
    static int retainedResizeKind;
    static int retainedResizeHeight = 720;
    static int retainedResizePercent;
    static int retainedResizeMode = Logic.RESIZE_FIT;
    static boolean retainedResizeLock = true;
    static int retainedResizeCustomW;
    static int retainedResizeCustomH;
    static int retainedResizeScrollY;
    // Step 11: same-file reopen keeps converter settings.
    static String retainedExtractUri;
    static int retainedExtractFormat = Logic.EXTRACT_M4A;
    static int retainedExtractTrack;
    static int retainedExtractKbps = 192;
    static boolean retainedExtractCopy = true;
    static float retainedExtractStartSec;
    static float retainedExtractEndSec = -1f;
    static String retainedExtractName;
    static String retainedExtractTitle;
    static String retainedExtractArtist;
    static int retainedExtractScrollY;
    static String resizeThumbUri;
    static android.graphics.Bitmap resizeThumb;
    static boolean resizeThumbLoading;

    static VideoResizeEngine.Request resizeRequest(
            MainActivity a, Store.VideoInfo info,
            ToolState state) {
        return new VideoResizeEngine.Request(info,
            state.resizeWidth, state.resizeExactHeight,
            state.resizeMode, a.prefs.audioKbps(), null);
    }

    static long resizeEstimate(MainActivity a,
            Store.VideoInfo info, int w, int h, int mode) {
        return new VideoResizeEngine.Request(info, w, h, mode,
            a.prefs.audioKbps(), null).estimateBytes();
    }

    /** Visual size card: proportional frame glyph, exact
     *  pixels, estimated size. No tick, Selected word. */
    static LinearLayout resizeSizeCard(MainActivity a,
            Store.VideoInfo info, String title, int w, int h,
            boolean selected, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setMinimumHeight(Ui.dp(a, 104));
        LinearLayout.LayoutParams lp =
            new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.setLayoutParams(lp);
        if (selected) card.setBackground(Ui.gradient(a, 22));
        // Proportional frame glyph inside a fixed stage.
        FrameLayout stage = new FrameLayout(a);
        stage.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 40)));
        double scale = info.width > 0 && info.height > 0
            ? Math.sqrt(((double) w * h)
                / ((double) info.width * info.height)) : 0.5;
        int gw = Math.max(18, (int) Math.round(64 * scale
            * Math.min(1.6, (double) w / Math.max(1, h))));
        int gh = Math.max(12, (int) Math.round(36 * scale
            * Math.min(1.6, (double) h / Math.max(1, w))));
        gw = Math.min(84, gw); gh = Math.min(38, gh);
        View glyph = new View(a);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(selected ? Color.WHITE : Ui.ACCENT);
        gd.setCornerRadius(Ui.dp(a, 4));
        glyph.setBackground(gd);
        FrameLayout.LayoutParams glp =
            new FrameLayout.LayoutParams(Ui.dp(a, gw),
                Ui.dp(a, gh));
        glp.gravity = Gravity.CENTER;
        glyph.setLayoutParams(glp);
        stage.addView(glyph);
        card.addView(stage);
        long est = resizeEstimate(a, info, w, h,
            Logic.RESIZE_FIT);
        card.addView(Ui.text(a, title
            + (selected ? "  ·  Selected" : ""), 15,
            selected ? Color.WHITE : a.palette.text, true));
        card.addView(Ui.text(a,
            Logic.resizeExactLabel(w, h) + " exact", 13,
            selected ? Color.WHITE : a.palette.text, false));
        card.addView(Ui.text(a, est > 0
            ? "about " + Logic.formatBytes(est) + " · estimate"
            : "size estimate unknown", 12,
            selected ? Color.WHITE : a.palette.muted, false));
        card.setContentDescription(title + ", " + w + " by "
            + h + " pixels exact"
            + (est > 0 ? ", about " + Logic.formatBytes(est)
                : "")
            + (selected ? ", selected" : ""));
        card.setSelected(selected);
        card.setClickable(true);
        Ui.ripple(card, a.palette, 22);
        card.setOnClickListener(v -> {
            a.hapticTick(v); click.run();
        });
        return card;
    }

    /** Step 09: request from the chosen controls. */
    static CodecConvertEngine.Request codecRequest(
            MainActivity a, Store.VideoInfo info,
            ToolState state) {
        return new CodecConvertEngine.Request(info,
            state.convertCodec, state.convertQuality,
            state.convertBitrateKbps, state.convertHeight,
            state.convertHdrKeep, a.prefs.audioKbps(),
            Engine.hasH265Encoder(),
            CompressVideoEngine.av1Offered(),
            state.codecProbe, null);
    }

    /** Convert spec from the chosen controls, reused for batch. */
    static Engine.JobSpec convertSpec(MainActivity a,
                                      Store.VideoInfo info,
                                      ToolState state) {
        return CodecConvertEngine.specFor(
            codecRequest(a, info, state));
    }

    static void tool(MainActivity a, Store.VideoInfo info, String toolName) {
        tool(a, info, toolName, 0);
    }

    /** Step 29: tool seeded at the player position. Cutter
     *  starts there, GIF range starts there; every other
     *  tool ignores the seed exactly as before. */
    static void tool(MainActivity a, Store.VideoInfo info,
                     String toolName, long seedStartMs) {
        // Step 23: GIF has its own screen and engine; the
        // generic renderTool case is retired.
        if ("To GIF".equals(toolName)
                || "GIF".equals(toolName)) {
            GifScreen.show(a, info, seedStartMs);
            return;
        }
        ToolState state = new ToolState();
        state.trimEndSec = Math.max(1f, info.durationMs / 1000f);
        // Step 10 default: largest preset below source
        // (2160..360), else 50 percent so small videos
        // still open with a real smaller plan.
        state.resizeKind = 1;
        state.resizePercent = 50;
        int[] resizeSize = Logic.resizePercentPlanSize(
            info.width, info.height, 50);
        for (int h : Logic.resizePresetHeights()) {
            int[] ps = Logic.resizePresetSize(info.width,
                info.height, h);
            if (ps[0] > 0) {
                state.resizeKind = 0;
                state.resizePercent = 0;
                state.resizeHeight = h;
                resizeSize = ps;
                break;
            }
        }
        state.resizeWidth = resizeSize[0];
        state.resizeExactHeight = resizeSize[1];
        state.resizeCustomW = state.resizeWidth;
        state.resizeCustomH = state.resizeExactHeight;
        if ("Resize".equals(toolName) && info.uri != null
                && info.uri.toString()
                    .equals(retainedResizeUri)) {
            state.resizeKind = retainedResizeKind;
            state.resizeHeight = retainedResizeHeight;
            state.resizePercent = retainedResizePercent;
            state.resizeMode = retainedResizeMode;
            state.resizeLock = retainedResizeLock;
            state.resizeCustomW = retainedResizeCustomW;
            state.resizeCustomH = retainedResizeCustomH;
            int[] kept = state.resizeKind == 0
                ? Logic.resizePresetSize(info.width,
                    info.height, state.resizeHeight)
                : state.resizeKind == 1
                ? Logic.resizePercentPlanSize(info.width,
                    info.height, state.resizePercent)
                : Logic.resizeCustomPlanSize(info.width,
                    info.height, state.resizeCustomW,
                    state.resizeCustomH, state.resizeMode);
            if (kept[0] > 0 && kept[1] > 0
                    && Logic.resizePlanError(info.width,
                        info.height, kept[0], kept[1],
                        info.durationMs) == null) {
                state.resizeWidth = kept[0];
                state.resizeExactHeight = kept[1];
            }
        }
        // Step 09 default: same-codec copy when possible,
        // else Smaller/Compatible by encoder truth. Never
        // the old inverted-settings surprise.
        state.convertCodec = "video/av01".equals(info.codec)
                && CompressVideoEngine.av1Offered() ? 2
            : "video/hevc".equals(info.codec)
                && Engine.hasH265Encoder() ? 1
            : "video/avc".equals(info.codec) ? 0
            : Engine.hasH265Encoder() ? 1 : 0;
        state.convertH265 = state.convertCodec == 1;
        state.convertHdrKeep = true;
        if ("Convert".equals(toolName) && info.uri != null
                && info.uri.toString().equals(retainedCodecUri)) {
            state.convertCodec = retainedCodec;
            state.convertQuality = retainedCodecQuality;
            state.convertBitrateKbps = retainedCodecBitrateKbps;
            state.convertHeight = retainedCodecHeight;
            state.convertHdrKeep = retainedCodecHdrKeep;
            state.convertH265 = state.convertCodec == 1;
        }
        int aacCapKbps = Engine.maxAacBitrate() / 1000;
        state.audioKbps = aacCapKbps > 0
            ? Math.min(Logic.DEFAULT_AUDIO_KBPS, aacCapKbps)
            : Logic.DEFAULT_AUDIO_KBPS;
        state.audioTrimEndSec = Math.max(1f, info.durationMs / 1000f);
        state.audioCopy = Logic.audioCopyPossible(info.audioCodec);
        if ("Extract Audio".equals(toolName) && info.uri != null
                && info.uri.toString()
                    .equals(retainedExtractUri)) {
            state.extractFormat = retainedExtractFormat;
            state.extractTrack = retainedExtractTrack;
            state.audioKbps = retainedExtractKbps;
            state.audioCopy = retainedExtractCopy;
            state.audioTrimStartSec =
                retainedExtractStartSec;
            if (retainedExtractEndSec > 0) {
                state.audioTrimEndSec =
                    retainedExtractEndSec;
            }
            state.extractName = retainedExtractName;
            state.extractTitle = retainedExtractTitle;
            state.extractArtist = retainedExtractArtist;
        }
        if ("Speed".equals(toolName)) {
            // Neutral 1x default, never a surprise 1.5x;
            // same file reopen restores the last settings.
            state.speed = 1f;
            state.speedPartEndSec = Math.max(0.2f,
                info.durationMs / 1000f);
            if (info.uri != null && info.uri.toString()
                    .equals(retainedSpeedUri)) {
                state.speed = retainedSpeed;
                state.speedRamp = retainedSpeedRamp;
                state.speedPartStartSec =
                    retainedSpeedPartStartSec;
                state.speedPartEndSec =
                    retainedSpeedPartEndSec > 0
                        ? retainedSpeedPartEndSec
                        : state.speedPartEndSec;
                state.speedMute = retainedSpeedMute;
            }
        }
        if (seedStartMs > 0 && info.durationMs > 0) {
            float seedSec = Math.min(
                Math.max(0f, seedStartMs / 1000f),
                Math.max(0f, info.durationMs / 1000f - 0.5f));
            if ("Trim".equals(toolName)) {
                state.trimStartSec = seedSec;
            } else if ("Speed".equals(toolName)) {
                // Player menu seed: ramp part starts here.
                state.speedPartStartSec = seedSec;
                state.speedPartEndSec = Math.min(
                    info.durationMs / 1000f, seedSec + 5f);
                if (state.speedPartEndSec
                        - state.speedPartStartSec < 0.2f) {
                    state.speedPartStartSec = Math.max(0f,
                        state.speedPartEndSec - 0.2f);
                }
            }
        }
        String presetToolId = toolPresetId(toolName);
        if (presetToolId != null) {
            PresetsScreen.applyDefault(a, presetToolId,
                preset -> applyToolPreset(info, toolName,
                    state, preset));
        }
        renderTool(a, info, toolName, state);
    }

    /** Step 02: Trim seeded to an exact range (platform
     *  duration gate: trim to the platform maximum). */
    static void toolRange(MainActivity a, Store.VideoInfo info,
                          long startMs, long endMs) {
        ToolState state = new ToolState();
        long[] clamped = Logic.clampTrim(startMs, endMs,
            info.durationMs);
        state.trimStartSec = clamped[0] / 1000f;
        state.trimEndSec = clamped[1] / 1000f;
        state.audioTrimEndSec = Math.max(1f,
            info.durationMs / 1000f);
        renderTool(a, info, "Trim", state);
    }

    // ------------------------------------------------ Step 11
    // Video Converter: preview is playerCard above; this
    // section is source sound, track choice, waveform trim,
    // format cards, bitrate, name/title/artist.

    static boolean extractFormatAvailable(int format) {
        if (format == Logic.EXTRACT_OPUS) {
            return AudioExtractEngine.hasOpusEncoder();
        }
        if (format == Logic.EXTRACT_MP3) {
            return LameMp3.available();
        }
        return true;
    }

    static String extractUnavailableReason(int format) {
        if (format == Logic.EXTRACT_OPUS) {
            return "No Opus encoder on this phone";
        }
        if (format == Logic.EXTRACT_MP3) {
            return "MP3 encoder not available on this phone";
        }
        return "";
    }

    static AudioExtractEngine.Track extractChosenTrack(
            ToolState state) {
        if (state.extractTracks == null
                || state.extractTracks.isEmpty()) {
            return null;
        }
        int idx = Logic.extractDefaultTrack(
            state.extractTracks.size(), state.extractTrack);
        return idx < 0 ? null
            : state.extractTracks.get(idx);
    }

    static long extractEstimate(Store.VideoInfo info,
            ToolState state) {
        AudioExtractEngine.Track track =
            extractChosenTrack(state);
        long clipMs = Math.max(0, (long) (
            (state.audioTrimEndSec
                - state.audioTrimStartSec) * 1000));
        return Logic.extractEstimateBytes(state.extractFormat,
            state.audioCopy
                && Logic.extractCopyPossible(
                    state.extractFormat,
                    track == null ? info.audioCodec
                        : track.mime),
            state.audioKbps, clipMs,
            track == null ? 0 : track.sampleRate,
            track == null ? 0 : track.channels,
            track == null ? 0 : track.bitrate / 1000);
    }

    static void extractSection(MainActivity a,
            Store.VideoInfo info, ToolState state,
            LinearLayout col, Runnable rebuild) {
        float durSec = Math.max(0.1f,
            info.durationMs / 1000f);
        // Probe audio tracks once, in background.
        if (!state.extractProbeStarted) {
            state.extractProbeStarted = true;
            a.thumbExecutor.execute(() -> {
                java.util.List<AudioExtractEngine.Track>
                    tracks = AudioExtractEngine.probeTracks(
                        a, info.uri);
                a.main.post(() -> {
                    state.extractTracks = tracks;
                    if (!tracks.isEmpty()) {
                        state.extractTrack =
                            Logic.extractDefaultTrack(
                                tracks.size(),
                                state.extractTrack);
                    }
                    rebuild.run();
                });
            });
        }
        boolean probing = state.extractTracks == null;
        boolean noAudio = !probing
            && state.extractTracks.isEmpty();
        AudioExtractEngine.Track track =
            extractChosenTrack(state);

        // Source sound card: real facts only.
        LinearLayout srcCard = Ui.card(a, a.palette);
        srcCard.addView(Ui.sectionLabel(a, a.palette,
            "Source sound"));
        if (probing) {
            srcCard.addView(Ui.text(a,
                "Reading audio tracks...", 13,
                a.palette.text, true));
        } else if (noAudio) {
            srcCard.addView(Ui.text(a,
                Logic.extractNoAudioMessage(), 13,
                a.palette.text, true));
        } else {
            srcCard.addView(Ui.text(a, track.label(), 13,
                a.palette.text, true));
            if (state.extractTracks.size() > 1) {
                srcCard.addView(Ui.text(a,
                    "This video has "
                        + state.extractTracks.size()
                        + " audio tracks. Choose one below.",
                    12, a.palette.muted, false));
            }
        }
        String longNote = Logic.extractLongNote(
            info.durationMs);
        if (!longNote.isEmpty()) {
            srcCard.addView(Ui.spacer(a, 4));
            srcCard.addView(Ui.text(a, longNote, 12,
                a.palette.muted, false));
        }
        col.addView(srcCard);
        if (noAudio) return;
        col.addView(Ui.spacer(a, 14));

        // Track choice, only when there is a real choice.
        if (!probing && state.extractTracks.size() > 1) {
            col.addView(Ui.sectionLabel(a, a.palette,
                "Audio track"));
            LinearLayout trackRow = Ui.row(a);
            for (AudioExtractEngine.Track t
                    : state.extractTracks) {
                trackRow.addView(Ui.chip(a, a.palette,
                    "Track " + (t.ordinal + 1) + " "
                        + Logic.audioCodecLabel(t.mime),
                    state.extractTrack == t.ordinal, v -> {
                        state.extractTrack = t.ordinal;
                        state.extractPeaks = null;
                        state.extractPeaksKey = "";
                        if (!Logic.extractCopyPossible(
                                state.extractFormat,
                                t.mime)) {
                            state.audioCopy = false;
                        }
                        rebuild.run();
                    }));
            }
            col.addView(flowOf(a, trackRow));
            col.addView(Ui.spacer(a, 12));
        }

        // Waveform of the chosen soundtrack + trim handles.
        col.addView(Ui.sectionLabel(a, a.palette,
            "Soundtrack"));
        String peaksKey = info.uri + "|"
            + state.extractTrack;
        float[] cached = WaveformExtractor.cached(info.uri,
            WaveformExtractor.DEFAULT_BUCKETS,
            state.extractTrack);
        if (cached != null) {
            state.extractPeaks = cached;
            state.extractPeaksKey = peaksKey;
        } else if (!probing
                && !peaksKey.equals(state.extractPeaksKey)
                && !state.extractPeaksLoading) {
            state.extractPeaksLoading = true;
            final int ordinal = state.extractTrack;
            final String key = peaksKey;
            a.thumbExecutor.execute(() -> {
                float[] peaks = WaveformExtractor.extract(a,
                    info.uri,
                    WaveformExtractor.DEFAULT_BUCKETS,
                    ordinal, () -> false);
                a.main.post(() -> {
                    state.extractPeaksLoading = false;
                    if (key.equals(info.uri + "|"
                            + state.extractTrack)) {
                        state.extractPeaks = peaks;
                        state.extractPeaksKey = key;
                        rebuild.run();
                    }
                });
            });
        }
        TextView trimLabel = Ui.text(a, "", 12.5f,
            a.palette.muted, false);
        Runnable updateTrimLabel = () -> trimLabel.setText(
            "Start " + Logic.formatDuration((long) (
                state.audioTrimStartSec * 1000))
                + " · End " + Logic.formatDuration((long) (
                    state.audioTrimEndSec * 1000))
                + " · Clip " + Logic.formatDuration((long) (
                    (state.audioTrimEndSec
                        - state.audioTrimStartSec) * 1000)));
        updateTrimLabel.run();
        ExtractWaveView wave = new ExtractWaveView(a,
            state.extractPeaks,
            durSec > 0 ? state.audioTrimStartSec / durSec
                : 0f,
            durSec > 0 ? state.audioTrimEndSec / durSec
                : 1f);
        wave.setContentDescription(
            "Soundtrack waveform with trim handles. "
                + "Use the trim sliders below for exact "
                + "times.");
        wave.onTrim = (startFrac, endFrac, done) -> {
            float start = startFrac * durSec;
            float end = endFrac * durSec;
            if (end - start < 0.5f) {
                end = Math.min(durSec, start + 0.5f);
                start = Math.max(0f, end - 0.5f);
            }
            state.audioTrimStartSec = start;
            state.audioTrimEndSec = end;
            updateTrimLabel.run();
            if (done) rebuild.run();
        };
        col.addView(wave);
        col.addView(Ui.spacer(a, 6));
        if (state.extractPeaksLoading
                || (state.extractPeaks == null && probing)) {
            col.addView(Ui.text(a,
                "Reading soundtrack waveform...", 12,
                a.palette.muted, false));
        } else if (state.extractPeaks != null
                && state.extractPeaks.length == 0) {
            col.addView(Ui.text(a,
                "Waveform could not be read for this "
                    + "track. Trim sliders still work.",
                12, a.palette.muted, false));
        }
        col.addView(trimLabel);
        col.addView(Ui.spacer(a, 8));

        // Exact trim sliders (accessible precise path).
        TextView startLabel = Ui.sectionLabel(a, a.palette,
            "Trim start " + Logic.formatDuration(
                (long) (state.audioTrimStartSec * 1000)));
        col.addView(startLabel);
        col.addView(slider(a, state.audioTrimStartSec,
            Math.max(0.1f, durSec - 0.5f), Ui.ACCENT,
            value -> {
                state.audioTrimStartSec = Math.min(value,
                    state.audioTrimEndSec - 0.5f);
                rebuild.run();
            },
            value -> startLabel.setText("TRIM START "
                + Logic.formatDuration(
                    (long) (value * 1000)))));
        TextView endLabel = Ui.sectionLabel(a, a.palette,
            "Trim end " + Logic.formatDuration(
                (long) (state.audioTrimEndSec * 1000)));
        col.addView(endLabel);
        col.addView(slider(a, state.audioTrimEndSec,
            Math.max(0.1f, durSec), Ui.ACCENT,
            value -> {
                state.audioTrimEndSec = Math.max(value,
                    state.audioTrimStartSec + 0.5f);
                rebuild.run();
            },
            value -> endLabel.setText("TRIM END "
                + Logic.formatDuration(
                    (long) (value * 1000)))));

        // Format cards with estimated size, 2x2.
        col.addView(Ui.spacer(a, 6));
        col.addView(Ui.sectionLabel(a, a.palette,
            "Save as"));
        int aacCap = Engine.maxAacBitrate() / 1000;
        for (int rowStart = 0; rowStart < 4; rowStart += 2) {
            LinearLayout row = Ui.row(a);
            for (int i = 0; i < 2; i++) {
                final int format = rowStart + i;
                boolean available =
                    extractFormatAvailable(format);
                boolean selected =
                    state.extractFormat == format;
                long est = Logic.extractEstimateBytes(
                    format,
                    format == Logic.EXTRACT_M4A
                        && state.audioCopy
                        && Logic.extractCopyPossible(format,
                            track == null
                                ? info.audioCodec
                                : track.mime),
                    Logic.extractSnapKbps(format,
                        state.audioKbps, aacCap),
                    Math.max(0, (long) (
                        (state.audioTrimEndSec
                            - state.audioTrimStartSec)
                            * 1000)),
                    track == null ? 0 : track.sampleRate,
                    track == null ? 0 : track.channels,
                    track == null ? 0
                        : track.bitrate / 1000);
                LinearLayout card = Ui.card(a, a.palette);
                card.setMinimumHeight(Ui.dp(a, 96));
                card.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                if (selected && available) {
                    card.setBackground(Ui.gradient(a, 22));
                }
                int titleColor = selected && available
                    ? android.graphics.Color.WHITE
                    : a.palette.text;
                int subColor = selected && available
                    ? android.graphics.Color.WHITE
                    : a.palette.muted;
                card.addView(Ui.text(a,
                    Logic.extractFormatName(format)
                        + "  ." + Logic.extractExtension(
                            format)
                        + (selected ? "  ·  Selected" : ""),
                    15, titleColor, true));
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, available
                    ? Logic.extractFormatSub(format)
                    : extractUnavailableReason(format),
                    12.5f, subColor, false));
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a, !available
                    ? "Not available"
                    : est > 0
                        ? "About " + Logic.formatBytes(est)
                            + " · estimate"
                        : "Size known after copying",
                    12.5f, subColor, false));
                card.setContentDescription(
                    Logic.extractFormatName(format)
                    + (selected ? ", selected" : "")
                    + (available ? "" : ", not available"));
                card.setClickable(true);
                card.setOnClickListener(v -> {
                    if (!available) {
                        a.toast(extractUnavailableReason(
                            format)
                            + ". Choose another format.");
                        return;
                    }
                    state.extractFormat = format;
                    if (!Logic.extractCopyPossible(format,
                            track == null
                                ? info.audioCodec
                                : track.mime)) {
                        state.audioCopy = false;
                    }
                    state.audioKbps = Logic.extractSnapKbps(
                        format, state.audioKbps, aacCap);
                    if (state.audioKbps <= 0) {
                        state.audioKbps = 192;
                    }
                    rebuild.run();
                });
                row.addView(card);
                if (i == 0) {
                    View gap = new View(a);
                    gap.setLayoutParams(
                        new LinearLayout.LayoutParams(
                            Ui.dp(a, 10), 1));
                    row.addView(gap);
                }
            }
            col.addView(row);
            col.addView(Ui.spacer(a, 10));
        }

        // Mode + bitrate. Copy only AAC into M4A; WAV has
        // no bitrate chips because PCM size is fixed.
        boolean copyPossible = Logic.extractCopyPossible(
            state.extractFormat,
            track == null ? info.audioCodec : track.mime);
        if (copyPossible) {
            col.addView(Ui.sectionLabel(a, a.palette,
                "Mode"));
            LinearLayout modeRow = Ui.row(a);
            modeRow.addView(Ui.chip(a, a.palette,
                "Fast copy (AAC)", state.audioCopy,
                v -> {
                    state.audioCopy = true;
                    rebuild.run();
                }));
            modeRow.addView(Ui.chip(a, a.palette,
                "Re-encode exact", !state.audioCopy,
                v -> {
                    state.audioCopy = false;
                    rebuild.run();
                }));
            col.addView(flowOf(a, modeRow));
            col.addView(Ui.text(a, state.audioCopy
                ? "Audio is copied without re-encoding, "
                    + "so quality is unchanged. Trim start "
                    + "snaps to the nearest audio frame."
                : "Re-encodes at the exact trim times "
                    + "and chosen bitrate.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }
        if (state.extractFormat != Logic.EXTRACT_WAV
                && !(copyPossible && state.audioCopy)) {
            col.addView(Ui.sectionLabel(a, a.palette,
                "Audio quality"));
            LinearLayout row = Ui.row(a);
            for (int kb : Logic.extractChipsKbps(
                    state.extractFormat, aacCap)) {
                row.addView(Ui.chip(a, a.palette, kb + "k",
                    state.audioKbps == kb, v -> {
                        state.audioKbps = kb;
                        state.audioCopy = false;
                        rebuild.run();
                    }));
            }
            col.addView(flowOf(a, row));
            if (state.extractFormat == Logic.EXTRACT_M4A
                    && aacCap > 0) {
                col.addView(Ui.text(a,
                    "This phone AAC encoder tops out at "
                        + aacCap + "k, so every chip above "
                        + "is real.",
                    12, a.palette.muted, false));
            }
            col.addView(Ui.spacer(a, 12));
        } else if (state.extractFormat
                == Logic.EXTRACT_WAV) {
            col.addView(Ui.text(a,
                "WAV is uncompressed, so there is no "
                    + "bitrate to choose. Size comes from "
                    + "the sample rate and channels.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        }

        // Name / title / artist. Text is saved on change
        // without rebuilding, so focus and cursor stay.
        String baseName = Logic.extractCleanName(null,
            info.name);
        if (state.extractName == null) {
            state.extractName = baseName;
        }
        if (state.extractTitle == null) {
            state.extractTitle = baseName;
        }
        if (state.extractArtist == null) {
            state.extractArtist = "";
        }
        col.addView(Ui.sectionLabel(a, a.palette,
            "File name"));
        EditText nameField = smallInput(a, state.extractName,
            "File name");
        nameField.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        nameField.addTextChangedListener(
            new android.text.TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence s, int st, int c,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence s, int st, int b,
                        int c) {
                    state.extractName = s.toString();
                }
                @Override public void afterTextChanged(
                        android.text.Editable s) {}
            });
        col.addView(nameField);
        TextView savedAs = Ui.text(a, "", 12,
            a.palette.muted, false);
        Runnable updateSavedAs = () -> savedAs.setText(
            "Saved as " + Logic.extractCleanName(
                state.extractName, info.name)
                + "." + Logic.extractExtension(
                    state.extractFormat)
                + " in Music/ZyroCompress. Original is "
                + "never overwritten.");
        updateSavedAs.run();
        nameField.addTextChangedListener(
            new android.text.TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence s, int st, int c,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence s, int st, int b,
                        int c) {
                    updateSavedAs.run();
                }
                @Override public void afterTextChanged(
                        android.text.Editable s) {}
            });
        col.addView(savedAs);
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette, "Title"));
        EditText titleField = smallInput(a,
            state.extractTitle, "Title");
        titleField.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        titleField.addTextChangedListener(
            new android.text.TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence s, int st, int c,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence s, int st, int b,
                        int c) {
                    state.extractTitle = s.toString();
                }
                @Override public void afterTextChanged(
                        android.text.Editable s) {}
            });
        col.addView(titleField);
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette,
            "Artist"));
        EditText artistField = smallInput(a,
            state.extractArtist, "Artist (optional)");
        artistField.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        artistField.addTextChangedListener(
            new android.text.TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence s, int st, int c,
                        int after) {}
                @Override public void onTextChanged(
                        CharSequence s, int st, int b,
                        int c) {
                    state.extractArtist = s.toString();
                }
                @Override public void afterTextChanged(
                        android.text.Editable s) {}
            });
        col.addView(artistField);
        col.addView(Ui.spacer(a, 8));
        long est = extractEstimate(info, state);
        col.addView(Ui.text(a,
            Logic.extractTagsNote(state.extractFormat)
                + (est > 0
                    ? " Estimated size about "
                        + Logic.formatBytes(est) + "."
                    : " Size is known after copying."),
            12.5f, a.palette.muted, false));
    }

    /** Waveform with two trim handles. Touch area is at
     *  least 48dp per handle; sliders give exact times. */
    static final class ExtractWaveView extends View {
        interface OnTrim {
            void onTrim(float startFrac, float endFrac,
                boolean done);
        }

        OnTrim onTrim;
        private final float[] peaks;
        private float startFrac;
        private float endFrac;
        private int dragging; // 1 start, 2 end
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);

        ExtractWaveView(MainActivity a, float[] peaks,
                float startFrac, float endFrac) {
            super(a);
            this.peaks = peaks;
            this.startFrac = Math.max(0f,
                Math.min(1f, startFrac));
            this.endFrac = Math.max(this.startFrac,
                Math.min(1f, endFrac));
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 72)));
            setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            int bars = peaks != null && peaks.length > 0
                ? peaks.length : 48;
            float step = (float) w / bars;
            for (int i = 0; i < bars; i++) {
                float frac = (i + 0.5f) / bars;
                boolean inside = frac >= startFrac
                    && frac <= endFrac;
                float level = peaks != null
                        && peaks.length > 0
                    ? Math.max(0.04f, peaks[i]) : 0.04f;
                paint.setColor(inside ? Ui.ACCENT
                    : 0xFF9AA3B8);
                paint.setStrokeWidth(Math.max(2f,
                    step * 0.55f));
                paint.setStrokeCap(
                    android.graphics.Paint.Cap.ROUND);
                float x = (i + 0.5f) * step;
                float half = level * (h / 2f - 6);
                canvas.drawLine(x, mid - half, x,
                    mid + half, paint);
            }
            // Handles: visible grip bars.
            paint.setColor(Ui.ACCENT_DEEP);
            paint.setStrokeWidth(Ui.dp(getContext(), 4));
            float sx = startFrac * w;
            float ex = endFrac * w;
            canvas.drawLine(sx, 4, sx, h - 4, paint);
            canvas.drawLine(ex, 4, ex, h - 4, paint);
            paint.setStyle(
                android.graphics.Paint.Style.FILL);
            canvas.drawCircle(sx, mid,
                Ui.dp(getContext(), 7), paint);
            canvas.drawCircle(ex, mid,
                Ui.dp(getContext(), 7), paint);
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent event) {
            float x = event.getX();
            int w = getWidth();
            if (w <= 0) return false;
            float frac = Math.max(0f,
                Math.min(1f, x / w));
            int touch = Ui.dp(getContext(), 24);
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    float sx = startFrac * w;
                    float ex = endFrac * w;
                    if (Math.abs(x - sx) <= touch
                            && Math.abs(x - sx)
                                <= Math.abs(x - ex)) {
                        dragging = 1;
                    } else if (Math.abs(x - ex) <= touch) {
                        dragging = 2;
                    } else {
                        dragging = Math.abs(x - sx)
                            <= Math.abs(x - ex) ? 1 : 2;
                    }
                    getParent().requestDisallowInterceptTouchEvent(
                        true);
                    applyDrag(frac, false);
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE:
                    if (dragging != 0) {
                        applyDrag(frac, false);
                        return true;
                    }
                    return false;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (dragging != 0) {
                        applyDrag(frac, true);
                        dragging = 0;
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                        performClick();
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        private void applyDrag(float frac, boolean done) {
            if (dragging == 1) {
                startFrac = Math.min(frac,
                    endFrac - 0.01f);
            } else if (dragging == 2) {
                endFrac = Math.max(frac,
                    startFrac + 0.01f);
            }
            startFrac = Math.max(0f,
                Math.min(1f, startFrac));
            endFrac = Math.max(0f, Math.min(1f, endFrac));
            invalidate();
            if (onTrim != null) {
                onTrim.onTrim(startFrac, endFrac, done);
            }
        }

        @Override public boolean performClick() {
            return super.performClick();
        }
    }

    // ------------------------------------------------ Step 12
    // Audio Cutter: own screen + AudioCutEngine. Large
    // zoomable real waveform, draggable handles, playhead,
    // loop preview, Start/End/Length boxes, Fast copy with
    // real frame start, Exact PCM cut with edge fade,
    // several cuts in one pass, retained state + scroll.

    static final class AudioCutState {
        long startMs;
        long endMs;
        int mode = AudioCutEngine.MODE_EXACT;
        int fadeMs;
        int kbps = 192;
        int zoomLevel;
        boolean focusEnd;
        final List<long[]> cuts = new ArrayList<>();
        float[] peaks;
        boolean peaksLoading;
        boolean peaksDone;
        AudioCutEngine.Source source;
        boolean sourceProbing;
        long realStartFor = -1;
        long realStartMs = -1;
        boolean realStartProbing;
        int waveToken;
    }

    // Step 12: same-file reopen keeps selection/settings.
    static String retainedAudioCutUri;
    static long retainedAudioCutStartMs;
    static long retainedAudioCutEndMs = -1;
    static int retainedAudioCutMode = AudioCutEngine.MODE_EXACT;
    static int retainedAudioCutFadeMs;
    static int retainedAudioCutKbps = 192;
    static int retainedAudioCutZoom;
    static List<long[]> retainedAudioCuts = new ArrayList<>();
    static int retainedAudioCutScrollY;

    static void openAudioCutter(MainActivity a,
            Store.VideoInfo info, long seedStartMs) {
        AudioCutState state = new AudioCutState();
        int capKbps = Engine.maxAacBitrate() / 1000;
        int sourceKbps = info.bitrate > 0
            ? info.bitrate / 1000 : 0;
        state.kbps = Logic.snapAudioKbps(
            sourceKbps > 0 ? sourceKbps : 192, capKbps);
        boolean copyPossible =
            Logic.audioCutCopyPossible(info.audioCodec);
        state.mode = copyPossible
            ? AudioCutEngine.MODE_FAST
            : AudioCutEngine.MODE_EXACT;
        state.fadeMs = copyPossible ? 0 : 25;
        state.startMs = 0;
        state.endMs = Math.max(0, info.durationMs);
        boolean retainedCut = info.uri != null
            && info.uri.toString().equals(retainedAudioCutUri);
        if (retainedCut) {
            state.startMs = retainedAudioCutStartMs;
            if (retainedAudioCutEndMs > 0) {
                state.endMs = retainedAudioCutEndMs;
            }
            state.mode = retainedAudioCutMode;
            state.fadeMs = retainedAudioCutFadeMs;
            state.kbps = retainedAudioCutKbps;
            state.zoomLevel = retainedAudioCutZoom;
            state.cuts.clear();
            for (long[] c : retainedAudioCuts) {
                state.cuts.add(c.clone());
            }
            if (!copyPossible) {
                state.mode = AudioCutEngine.MODE_EXACT;
            }
            if (state.fadeMs > 0) {
                state.mode = AudioCutEngine.MODE_EXACT;
            }
        }
        if (seedStartMs > 0 && info.durationMs > 0) {
            // Cut from here: seed overrides Start only;
            // retained cuts/settings are not wiped.
            state.startMs = Math.min(seedStartMs,
                Math.max(0, info.durationMs
                    - Logic.AUDIO_CUT_MIN_MS));
            if (state.endMs <= state.startMs
                    + Logic.AUDIO_CUT_MIN_MS) {
                state.endMs = info.durationMs;
            }
        }
        if (!retainedCut) {
            PresetsScreen.applyDefault(a, "audioCutter",
                preset -> {
                    state.mode = preset.getInt("mode",
                        state.mode);
                    state.fadeMs = preset.getInt("fadeMs",
                        state.fadeMs);
                    state.kbps = preset.getInt("kbps",
                        state.kbps);
                    if (!copyPossible || state.fadeMs > 0) {
                        state.mode = AudioCutEngine.MODE_EXACT;
                    }
                });
        }
        long[] clamped = Logic.audioCutClamp(state.startMs,
            state.endMs, info.durationMs);
        state.startMs = clamped[0];
        state.endMs = clamped[1];
        renderAudioCutter(a, info, state);
    }

    static boolean audioCutterOnScreen(MainActivity a,
            Store.VideoInfo info) {
        return a.currentRoute != null
            && a.currentRoute.equals(
                "AudioCutter:" + info.uri);
    }

    static void renderAudioCutter(MainActivity a,
            Store.VideoInfo info, AudioCutState state) {
        // Retain on every render, like Step 11.
        retainedAudioCutUri = info.uri == null ? null
            : info.uri.toString();
        retainedAudioCutStartMs = state.startMs;
        retainedAudioCutEndMs = state.endMs;
        retainedAudioCutMode = state.mode;
        retainedAudioCutFadeMs = state.fadeMs;
        retainedAudioCutKbps = state.kbps;
        retainedAudioCutZoom = state.zoomLevel;
        retainedAudioCuts = new ArrayList<>();
        for (long[] c : state.cuts) {
            retainedAudioCuts.add(c.clone());
        }

        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Audio Cutter",
            () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 20));
        Runnable rebuild = () -> {
            a.markRefresh();
            renderAudioCutter(a, info, state);
        };
        col.addView(PresetsScreen.bar(a, "audioCutter",
            () -> {
                java.util.Map<String, String> v =
                    new java.util.LinkedHashMap<>();
                v.put("mode", String.valueOf(state.mode));
                v.put("fadeMs", String.valueOf(state.fadeMs));
                v.put("kbps", String.valueOf(state.kbps));
                return v;
            },
            preset -> {
                state.mode = preset.getInt("mode", state.mode);
                state.fadeMs = preset.getInt("fadeMs",
                    state.fadeMs);
                state.kbps = preset.getInt("kbps", state.kbps);
                if (!Logic.audioCutCopyPossible(
                        info.audioCodec)) {
                    state.mode = AudioCutEngine.MODE_EXACT;
                }
                if (state.fadeMs > 0) {
                    state.mode = AudioCutEngine.MODE_EXACT;
                }
            },
            rebuild));
        col.addView(Ui.spacer(a, 14));
        int capKbps = Engine.maxAacBitrate() / 1000;
        int sourceKbps = info.bitrate > 0
            ? info.bitrate / 1000 : 0;
        boolean copyPossible =
            Logic.audioCutCopyPossible(info.audioCodec);

        // Probe source facts + waveform once, background.
        if (state.source == null && !state.sourceProbing) {
            state.sourceProbing = true;
            a.thumbExecutor.execute(() -> {
                AudioCutEngine.Source src =
                    AudioCutEngine.probeSource(a, info.uri);
                a.main.post(() -> {
                    state.sourceProbing = false;
                    state.source = src;
                    if (audioCutterOnScreen(a, info)) {
                        rebuild.run();
                    }
                });
            });
        }
        int buckets = Logic.audioCutBuckets(info.durationMs);
        float[] cachedPeaks = WaveformExtractor.cached(
            info.uri, buckets);
        if (cachedPeaks != null) {
            state.peaks = cachedPeaks;
            state.peaksDone = true;
        } else if (!state.peaksLoading && !state.peaksDone) {
            state.peaksLoading = true;
            a.thumbExecutor.execute(() -> {
                float[] peaks = WaveformExtractor.extract(a,
                    info.uri, buckets, () -> false);
                a.main.post(() -> {
                    state.peaksLoading = false;
                    state.peaksDone = true;
                    state.peaks = peaks;
                    if (audioCutterOnScreen(a, info)) {
                        rebuild.run();
                    }
                });
            });
        }

        StringBuilder sourceLine = new StringBuilder("Source: ");
        sourceLine.append(
            Logic.audioCodecLabel(info.audioCodec));
        if (state.source != null
                && state.source.sampleRate > 0) {
            sourceLine.append(" · ")
                .append(state.source.sampleRate / 1000)
                .append(" kHz");
            if (state.source.channels > 0) {
                sourceLine.append(state.source.channels == 1
                    ? " mono" : state.source.channels == 2
                    ? " stereo"
                    : " " + state.source.channels
                        + " channels");
            }
        }
        if (sourceKbps > 0) {
            sourceLine.append(" · about ")
                .append(sourceKbps).append(" kbps");
        }
        sourceLine.append(" · ")
            .append(Logic.formatBytes(info.sizeBytes))
            .append(" · ")
            .append(Logic.formatDuration(info.durationMs));
        col.addView(Ui.text(a, sourceLine.toString(), 12.5f,
            a.palette.muted, false));
        String longNote =
            Logic.audioCutLongNote(info.durationMs);
        if (!longNote.isEmpty()) {
            col.addView(Ui.spacer(a, 4));
            col.addView(Ui.text(a, longNote, 12,
                a.palette.muted, false));
        }
        col.addView(Ui.spacer(a, 14));

        if (info.durationMs <= 0
                || info.audioCodec == null) {
            col.addView(Ui.text(a,
                info.audioCodec == null
                    ? "This file has no readable audio track."
                    : "This audio has no readable duration.",
                13, a.palette.text, true));
            page.addView(a.scroll(col));
            a.enterSubScreen("AudioCutter:" + info.uri,
                rebuild);
            a.setScreen(page);
            return;
        }

        // Large zoomable waveform with handles + playhead.
        col.addView(Ui.sectionLabel(a, a.palette, "Waveform"));
        long centreMs = (state.startMs + state.endMs) / 2;
        long[] window = Logic.cutZoomWindow(info.durationMs,
            centreMs, state.zoomLevel);
        TextView trimLabel = Ui.text(a, "", 12.5f,
            a.palette.muted, false);
        Runnable updateTrimLabel = () -> trimLabel.setText(
            "Start " + Logic.formatDuration(state.startMs)
                + " · End " + Logic.formatDuration(state.endMs)
                + " · Clip " + Logic.formatDuration(
                    state.endMs - state.startMs)
                + (window[1] - window[0] < info.durationMs
                    ? " · showing "
                        + Logic.formatDuration(window[0])
                        + "–" + Logic.formatDuration(window[1])
                    : ""));
        updateTrimLabel.run();
        AudioWaveView wave = new AudioWaveView(a, state.peaks,
            info.durationMs, window[0], window[1],
            state.startMs, state.endMs, a.palette.dark);
        wave.setContentDescription(
            "Audio waveform with cut handles. "
                + "Use the time boxes below for exact times.");
        wave.onTrim = (startMs, endMs, done, handle) -> {
            long[] c = Logic.audioCutClamp(startMs, endMs,
                info.durationMs);
            state.startMs = c[0];
            state.endMs = c[1];
            updateTrimLabel.run();
            if (done) {
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setRangeMs(state.startMs,
                        state.endMs);
                    a.cachedPlayer.seekToMs(handle == 1
                        ? state.endMs : state.startMs);
                }
                rebuild.run();
            }
        };
        col.addView(wave);
        // Playhead ticker, stops when this render is gone.
        final int token = ++state.waveToken;
        Runnable[] ticker = new Runnable[1];
        ticker[0] = () -> {
            if (token != state.waveToken
                    || !audioCutterOnScreen(a, info)) {
                return;
            }
            if (a.cachedPlayer != null
                    && a.cachedPlayer.isPlayingNow()) {
                wave.setPlayheadMs(
                    a.cachedPlayer.positionMs());
            }
            a.main.postDelayed(ticker[0], 200);
        };
        a.main.postDelayed(ticker[0], 200);
        col.addView(Ui.spacer(a, 6));
        if (state.peaksLoading) {
            col.addView(Ui.text(a,
                "Reading waveform...", 12,
                a.palette.muted, false));
        } else if (state.peaksDone
                && (state.peaks == null
                    || state.peaks.length == 0)) {
            col.addView(Ui.text(a,
                "Waveform could not be read for this file. "
                    + "Handles and time boxes still work; "
                    + "no fake bars are shown.",
                12, a.palette.muted, false));
        }
        col.addView(trimLabel);

        int maxZoom = Logic.maxCutZoomLevel(info.durationMs);
        if (maxZoom > 0) {
            col.addView(Ui.spacer(a, 10));
            LinearLayout zoomRow = Ui.row(a);
            String[] zoomLabels = {"Fit", "10 min", "5 min",
                "2 min", "1 min", "30 sec", "10 sec"};
            long[] zoomSpans = {info.durationMs, 600_000,
                300_000, 120_000, 60_000, 30_000, 10_000};
            for (int lv = 0; lv <= maxZoom; lv++) {
                if (lv > 0 && zoomSpans[lv]
                        >= info.durationMs) continue;
                final int level = lv;
                zoomRow.addView(Ui.chip(a, a.palette,
                    zoomLabels[lv], state.zoomLevel == lv,
                    v -> {
                        state.zoomLevel = level;
                        rebuild.run();
                    }));
            }
            col.addView(flowOf(a, zoomRow));
        }
        col.addView(Ui.spacer(a, 12));

        // Focus + fine step, 48dp targets.
        LinearLayout focusRow = Ui.row(a);
        focusRow.addView(Ui.chip(a, a.palette, "Start",
            !state.focusEnd,
            v -> { state.focusEnd = false; rebuild.run(); }));
        focusRow.addView(Ui.chip(a, a.palette, "End",
            state.focusEnd,
            v -> { state.focusEnd = true; rebuild.run(); }));
        col.addView(flowOf(a, focusRow));
        col.addView(Ui.spacer(a, 8));
        LinearLayout stepRow = Ui.row(a);
        String[][] steps = {{"-1 sec", "-1000"},
            {"-100 ms", "-100"}, {"+100 ms", "100"},
            {"+1 sec", "1000"}};
        for (String[] step : steps) {
            final long delta = Long.parseLong(step[1]);
            TextView btn = Ui.tonalButton(a, a.palette,
                step[0], v -> {
                    long cur = state.focusEnd
                        ? state.endMs : state.startMs;
                    long next = Logic.stepCutTimeMs(cur, delta,
                        info.durationMs);
                    long[] c = Logic.audioCutClamp(
                        state.focusEnd ? state.startMs : next,
                        state.focusEnd ? next : state.endMs,
                        info.durationMs);
                    state.startMs = c[0];
                    state.endMs = c[1];
                    if (a.cachedPlayer != null) {
                        a.cachedPlayer.setRangeMs(
                            state.startMs, state.endMs);
                        a.cachedPlayer.seekToMs(
                            state.focusEnd
                                ? state.endMs : state.startMs);
                    }
                    rebuild.run();
                });
            btn.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 48), 1f));
            stepRow.addView(btn);
            stepRow.addView(Ui.hSpacer(a, 6));
        }
        col.addView(stepRow);
        col.addView(Ui.spacer(a, 14));

        // Start / End / Length boxes, typed exact.
        LinearLayout timeRow = Ui.row(a);
        EditText startField = timeField(a, "Start",
            Logic.timeInputText(state.startMs));
        EditText endField = timeField(a, "End",
            Logic.timeInputText(state.endMs));
        EditText lengthField = timeField(a, "Length",
            Logic.timeInputText(state.endMs - state.startMs));
        for (EditText f : new EditText[]{startField, endField,
                lengthField}) {
            f.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            timeRow.addView(f);
            timeRow.addView(Ui.hSpacer(a, 8));
        }
        col.addView(timeRow);
        col.addView(Ui.spacer(a, 12));
        LinearLayout trimActions = Ui.row(a);
        boolean looping = a.cachedPlayer != null
            && a.cachedPlayer.rangeActive()
            && a.cachedPlayer.isPlayingNow();
        TextView playSel = Ui.primaryButton(a,
            looping ? "Pause selection" : "Play selection",
            v -> {
                if (a.cachedPlayer == null) return;
                if (a.cachedPlayer.rangeActive()
                        && a.cachedPlayer.isPlayingNow()) {
                    a.cachedPlayer.pauseNow();
                } else {
                    a.cachedPlayer.playRange(state.startMs,
                        state.endMs);
                }
                rebuild.run();
            });
        playSel.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
        trimActions.addView(playSel);
        trimActions.addView(Ui.hSpacer(a, 12));
        TextView setTimes = Ui.tonalButton(a, a.palette,
            "Set times", v -> {
                long startMs = Logic.parseTimeInput(
                    startField.getText().toString());
                long endMs = Logic.parseTimeInput(
                    endField.getText().toString());
                long lenMs = Logic.parseTimeInput(
                    lengthField.getText().toString());
                if (startMs < 0 || endMs < 0 || lenMs < 0) {
                    a.toast("Type times like 0:12 and 1:05.");
                    return;
                }
                if (Math.abs(lenMs - (endMs - startMs)) > 500) {
                    endMs = Logic.cutEndFromLength(startMs,
                        lenMs, info.durationMs);
                }
                String err = Logic.audioCutError(startMs,
                    endMs, info.durationMs);
                if (err != null) {
                    a.toast(err);
                    return;
                }
                state.startMs = startMs;
                state.endMs = endMs;
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setRangeMs(startMs, endMs);
                    a.cachedPlayer.seekToMs(startMs);
                }
                rebuild.run();
            });
        setTimes.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
        trimActions.addView(setTimes);
        col.addView(trimActions);
        col.addView(Ui.spacer(a, 14));

        // Mode: Fast copy only truly for AAC; fade forces
        // Exact. Unavailable copy says why, never fake.
        col.addView(Ui.sectionLabel(a, a.palette, "Cut mode"));
        LinearLayout modeRow = Ui.row(a);
        modeRow.addView(Ui.chip(a, a.palette, "Fast copy",
            state.mode == AudioCutEngine.MODE_FAST, v -> {
                if (!copyPossible) {
                    a.toast("Fast copy is only for AAC "
                        + "audio into M4A. This "
                        + Logic.audioCodecLabel(info.audioCodec)
                        + " file uses Exact cut.");
                    return;
                }
                if (state.fadeMs > 0) {
                    a.toast("Edge fade needs Exact cut. "
                        + "Turn fade off for Fast copy.");
                    return;
                }
                state.mode = AudioCutEngine.MODE_FAST;
                rebuild.run();
            }));
        modeRow.addView(Ui.chip(a, a.palette, "Exact cut",
            state.mode == AudioCutEngine.MODE_EXACT, v -> {
                state.mode = AudioCutEngine.MODE_EXACT;
                rebuild.run();
            }));
        col.addView(flowOf(a, modeRow));
        if (state.mode == AudioCutEngine.MODE_FAST
                && copyPossible) {
            if (state.realStartFor != state.startMs
                    && !state.realStartProbing) {
                state.realStartProbing = true;
                final long probeStart = state.startMs;
                a.thumbExecutor.execute(() -> {
                    long real = AudioCutEngine
                        .probeRealStartMs(a, info.uri,
                            probeStart);
                    a.main.post(() -> {
                        state.realStartProbing = false;
                        state.realStartFor = probeStart;
                        state.realStartMs = real;
                        if (audioCutterOnScreen(a, info)
                                && state.startMs == probeStart) {
                            rebuild.run();
                        }
                    });
                });
            }
            col.addView(Ui.text(a,
                state.realStartFor == state.startMs
                    ? Logic.audioCutCopyNote(state.startMs,
                        state.realStartMs)
                    : "Checking the real frame start...",
                12, a.palette.muted, false));
        } else {
            col.addView(Ui.text(a,
                Logic.audioCutExactNote(info.audioCodec,
                    state.fadeMs),
                12, a.palette.muted, false));
        }
        col.addView(Ui.spacer(a, 12));

        // Edge fade, encode only.
        col.addView(Ui.sectionLabel(a, a.palette,
            "Edge fade (no clicks)"));
        LinearLayout fadeRow = Ui.row(a);
        for (int fade : Logic.AUDIO_EDGE_FADE_MS) {
            fadeRow.addView(Ui.chip(a, a.palette,
                fade == 0 ? "Off" : fade + " ms",
                state.fadeMs == fade, v -> {
                    state.fadeMs = fade;
                    if (fade > 0) {
                        state.mode =
                            AudioCutEngine.MODE_EXACT;
                    }
                    rebuild.run();
                }));
        }
        col.addView(flowOf(a, fadeRow));
        col.addView(Ui.text(a,
            "A short fade at both edges removes clicks. "
                + "It needs Exact cut, so choosing a fade "
                + "turns Fast copy off.",
            12, a.palette.muted, false));

        if (state.mode == AudioCutEngine.MODE_EXACT) {
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.sectionLabel(a, a.palette,
                "Audio bitrate"));
            LinearLayout row = Ui.row(a);
            for (int kb : Logic.audioCompressChipsKbps(
                    capKbps)) {
                row.addView(Ui.chip(a, a.palette, kb + "k",
                    state.kbps == kb,
                    v -> { state.kbps = kb; rebuild.run(); }));
            }
            col.addView(flowOf(a, row));
        }
        col.addView(Ui.spacer(a, 14));

        // Several cuts in one pass.
        LinearLayout cutActions = Ui.row(a);
        TextView addCut = Ui.tonalButton(a, a.palette,
            "Add cut", v -> {
                String err = Logic.audioCutError(
                    state.startMs, state.endMs,
                    info.durationMs);
                if (err != null) { a.toast(err); return; }
                if (state.cuts.size()
                        >= Logic.MAX_AUDIO_CUTS) {
                    a.toast("Save at most "
                        + Logic.MAX_AUDIO_CUTS
                        + " cuts in one pass.");
                    return;
                }
                for (long[] existing : state.cuts) {
                    if (existing[0] == state.startMs
                            && existing[1] == state.endMs) {
                        a.toast("That exact cut is already "
                            + "in the list.");
                        return;
                    }
                }
                state.cuts.add(new long[]{state.startMs,
                    state.endMs});
                rebuild.run();
            });
        addCut.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 48), 1f));
        cutActions.addView(addCut);
        cutActions.addView(Ui.hSpacer(a, 8));
        TextView splitBtn = Ui.tonalButton(a, a.palette,
            "Split in two", v -> {
                long at = state.startMs
                    + (state.endMs - state.startMs) / 2;
                if (a.cachedPlayer != null) {
                    long pos = a.cachedPlayer.positionMs();
                    if (pos > state.startMs
                            + Logic.AUDIO_CUT_MIN_MS
                            && pos < state.endMs
                                - Logic.AUDIO_CUT_MIN_MS) {
                        at = pos;
                    }
                }
                if (at - state.startMs
                        < Logic.AUDIO_CUT_MIN_MS
                        || state.endMs - at
                            < Logic.AUDIO_CUT_MIN_MS) {
                    a.toast("Selection is too short to "
                        + "split. Each part needs at least "
                        + "0.2 seconds.");
                    return;
                }
                state.cuts.clear();
                state.cuts.add(new long[]{state.startMs, at});
                state.cuts.add(new long[]{at, state.endMs});
                rebuild.run();
            });
        splitBtn.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 48), 1f));
        cutActions.addView(splitBtn);
        col.addView(cutActions);
        if (!state.cuts.isEmpty()) {
            col.addView(Ui.spacer(a, 10));
            for (int i = 0; i < state.cuts.size(); i++) {
                final int index = i;
                long[] c = state.cuts.get(i);
                LinearLayout row = Ui.row(a);
                TextView label = Ui.text(a,
                    "Cut " + (i + 1) + " · "
                        + Logic.formatDuration(c[0])
                        + "–" + Logic.formatDuration(c[1])
                        + " · " + Logic.formatDuration(
                            c[1] - c[0]),
                    13, a.palette.text, false);
                label.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, 48), 1f));
                label.setGravity(Gravity.CENTER_VERTICAL);
                label.setContentDescription("Cut " + (i + 1)
                    + ", tap to load");
                label.setOnClickListener(v -> {
                    state.startMs = c[0];
                    state.endMs = c[1];
                    rebuild.run();
                });
                row.addView(label);
                TextView remove = Ui.tonalButton(a, a.palette,
                    "Remove", v -> {
                        state.cuts.remove(index);
                        rebuild.run();
                    });
                remove.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        Ui.dp(a, 96), Ui.dp(a, 48)));
                row.addView(remove);
                col.addView(row);
            }
            TextView clear = Ui.tonalButton(a, a.palette,
                "Clear cuts", v -> {
                    state.cuts.clear();
                    rebuild.run();
                });
            col.addView(clear);
        }

        long[][] saveCuts = state.cuts.isEmpty()
            ? new long[][]{{state.startMs, state.endMs}}
            : state.cuts.toArray(new long[0][]);
        long totalMs = Logic.audioCutsTotalMs(saveCuts);
        AudioCutEngine.Request estimateReq =
            new AudioCutEngine.Request(info, state.startMs,
                state.endMs, state.mode, state.kbps,
                state.fadeMs, null);
        long estPerMs = totalMs > 0
            ? estimateReq.estimateBytes() : 0;
        long estTotal = state.cuts.isEmpty() ? estPerMs
            : (state.endMs > state.startMs
                ? estPerMs * totalMs
                    / (state.endMs - state.startMs) : 0);
        col.addView(Ui.spacer(a, 8));
        col.addView(Ui.text(a,
            (state.cuts.isEmpty()
                ? "Clip length " + Logic.formatDuration(
                    state.endMs - state.startMs)
                : state.cuts.size() + " cuts, total "
                    + Logic.formatDuration(totalMs))
                + " of " + Logic.formatDuration(info.durationMs)
                + (estTotal > 0
                    ? " · about " + Logic.formatBytes(estTotal)
                        + " (estimate)"
                    : "")
                + " · saves to Music/ZyroCompress as M4A. "
                + "Original is never overwritten.",
            12.5f, a.palette.muted, false));

        col.addView(Ui.spacer(a, 24));
        LinearLayout actionArea = Ui.column(a);
        col.addView(actionArea);
        if (a.jobError != null && !a.jobRunning) {
            actionArea.addView(Ui.text(a, a.jobError, 13,
                Ui.accentText(a.palette), true));
            actionArea.addView(Ui.spacer(a, 12));
        }
        if (a.jobRunning) {
            actionArea.addView(jobStrip(a, rebuild));
            actionArea.addView(Ui.spacer(a, 12));
        }
        String saveLabel = state.cuts.size() > 1
            ? "Save " + state.cuts.size() + " cuts"
            : "Save cut";
        actionArea.addView(Ui.primaryButton(a,
            a.jobRunning ? "Queue: " + saveLabel : saveLabel,
            v -> saveAudioCuts(a, info, state, rebuild)));
        actionArea.addView(Ui.spacer(a, 10));
        TextView foot = Ui.text(a,
            "Original file will not be changed.",
            11.5f, a.palette.muted, false);
        foot.setGravity(Gravity.CENTER);
        actionArea.addView(foot);

        android.widget.ScrollView scroll = a.scroll(col);
        page.addView(scroll);
        if (retainedAudioCutScrollY > 0) {
            scroll.post(() -> scroll.scrollTo(0,
                retainedAudioCutScrollY));
        }
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> retainedAudioCutScrollY = y);
        a.enterSubScreen("AudioCutter:" + info.uri, rebuild);
        a.setScreen(page);
    }

    static void saveAudioCuts(MainActivity a,
            Store.VideoInfo info, AudioCutState state,
            Runnable rebuild) {
        long[][] cuts = state.cuts.isEmpty()
            ? new long[][]{{state.startMs, state.endMs}}
            : state.cuts.toArray(new long[0][]);
        String err = Logic.audioCutsError(cuts,
            info.durationMs);
        if (err != null) {
            a.toast(err);
            return;
        }
        // Multi-cut free-space gate on the total estimate,
        // not only per job at enqueue time.
        try {
            long totalEstimate = 0;
            for (long[] c : cuts) {
                totalEstimate += new AudioCutEngine.Request(
                    info, c[0], c[1], state.mode, state.kbps,
                    state.fadeMs, null).estimateBytes();
            }
            long free = new StatFs(
                a.getCacheDir().getAbsolutePath())
                .getAvailableBytes();
            if (totalEstimate > 0
                    && !Logic.hasFreeSpace(free,
                        totalEstimate)) {
                a.toast("Not enough free space for "
                    + cuts.length + " cuts (about "
                    + Logic.formatBytes(totalEstimate)
                    + "). Free up space and try again.");
                return;
            }
        } catch (Exception ignored) {}
        AudioCutEngine engine = new AudioCutEngine(a);
        final int total = cuts.length;
        final int[] settled = {0};
        final int[] saved = {0};
        final MainActivity.ResultData[] last = {null};
        for (int i = 0; i < total; i++) {
            final int index = i;
            AudioCutEngine.Request req =
                new AudioCutEngine.Request(info, cuts[i][0],
                    cuts[i][1], state.mode, state.kbps,
                    state.fadeMs, null);
            String reqErr = req.error();
            if (reqErr != null) {
                a.toast(reqErr);
                return;
            }
            Engine.JobSpec spec = engine.specFor(req);
            String outName = a.buildOutputName(info,
                total > 1 ? "Audio_Cutter_part" + (index + 1)
                    : "Audio_Cutter",
                "m4a", 0, state.kbps, false, false, 0, 0);
            outName = outName.replace("_compressed.m4a",
                total > 1 ? "_cut_part" + (index + 1) + ".m4a"
                    : "_cut.m4a");
            a.executeJob(spec, info, "Trim Audio", outName,
                null, true, new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        settled[0]++;
                        saved[0]++;
                        last[0] = data;
                        if (settled[0] >= total) {
                            if (total > 1 && last[0] != null) {
                                last[0].note = saved[0]
                                    + " of " + total
                                    + " cuts saved and "
                                    + "verified. Showing "
                                    + "the last cut. "
                                    + (last[0].note == null
                                        ? "" : last[0].note);
                            }
                            result(a, last[0]);
                        } else {
                            rebuild.run();
                        }
                    }
                    @Override public void onError(String msg) {
                        settled[0]++;
                        if (settled[0] >= total) {
                            if (last[0] != null) {
                                last[0].note = saved[0]
                                    + " of " + total
                                    + " cuts saved and "
                                    + "verified. One cut "
                                    + "failed: " + msg + " "
                                    + (last[0].note == null
                                        ? "" : last[0].note);
                                result(a, last[0]);
                            } else {
                                rebuild.run();
                            }
                        } else {
                            rebuild.run();
                        }
                    }
                });
        }
        rebuild.run();
    }

    /** Large waveform: real peaks sliced to the zoom
     *  window, selection in accent, handles with 48dp
     *  grab, playhead line. No peaks = plain line, no
     *  fake bars. */
    static final class AudioWaveView extends View {
        interface OnTrim {
            void onTrim(long startMs, long endMs,
                boolean done, int handle);
        }

        OnTrim onTrim;
        private final float[] peaks;
        private final long durationMs;
        private final long windowStartMs;
        private final long windowEndMs;
        private long startMs;
        private long endMs;
        private long playheadMs = -1;
        private final boolean dark;
        private int dragging; // 1 start, 2 end
        private final android.graphics.Paint paint =
            new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);

        AudioWaveView(MainActivity a, float[] peaks,
                long durationMs, long windowStartMs,
                long windowEndMs, long startMs, long endMs,
                boolean dark) {
            super(a);
            this.dark = dark;
            this.peaks = peaks;
            this.durationMs = Math.max(1, durationMs);
            this.windowStartMs = windowStartMs;
            this.windowEndMs = Math.max(windowStartMs + 1,
                windowEndMs);
            this.startMs = startMs;
            this.endMs = endMs;
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, 120)));
            setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        }

        void setPlayheadMs(long ms) {
            if (ms != playheadMs) {
                playheadMs = ms;
                invalidate();
            }
        }

        private float xFor(long ms, int w) {
            float frac = (float) (ms - windowStartMs)
                / (windowEndMs - windowStartMs);
            return Math.max(0f, Math.min(1f, frac)) * w;
        }

        private long msFor(float x, int w) {
            float frac = w <= 0 ? 0
                : Math.max(0f, Math.min(1f, x / w));
            return windowStartMs + Math.round(frac
                * (windowEndMs - windowStartMs));
        }

        @Override protected void onDraw(
                android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float mid = h / 2f;
            if (peaks != null && peaks.length > 0) {
                int bars = Math.min(180,
                    Math.max(24, w / Ui.dp(getContext(), 3)));
                float step = (float) w / bars;
                for (int i = 0; i < bars; i++) {
                    long barMs = windowStartMs
                        + (long) ((windowEndMs - windowStartMs)
                            * (i + 0.5f) / bars);
                    int idx = (int) Math.min(peaks.length - 1,
                        Math.max(0, barMs * peaks.length
                            / durationMs));
                    boolean inside = barMs >= startMs
                        && barMs <= endMs;
                    float level = Math.max(0.04f, peaks[idx]);
                    paint.setColor(inside ? Ui.ACCENT
                        : 0xFF9AA3B8);
                    paint.setStrokeWidth(Math.max(2f,
                        step * 0.55f));
                    paint.setStrokeCap(
                        android.graphics.Paint.Cap.ROUND);
                    float x = (i + 0.5f) * step;
                    float half = level * (h / 2f - 8);
                    canvas.drawLine(x, mid - half, x,
                        mid + half, paint);
                }
            } else {
                paint.setColor(0xFF9AA3B8);
                paint.setStrokeWidth(Ui.dp(getContext(), 2));
                canvas.drawLine(0, mid, w, mid, paint);
            }
            // Selection handles.
            paint.setColor(dark ? Ui.ACCENT : Ui.ACCENT_DEEP);
            paint.setStrokeWidth(Ui.dp(getContext(), 4));
            float sx = xFor(startMs, w);
            float ex = xFor(endMs, w);
            canvas.drawLine(sx, 4, sx, h - 4, paint);
            canvas.drawLine(ex, 4, ex, h - 4, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            canvas.drawCircle(sx, mid,
                Ui.dp(getContext(), 9), paint);
            canvas.drawCircle(ex, mid,
                Ui.dp(getContext(), 9), paint);
            // Playhead.
            if (playheadMs >= windowStartMs
                    && playheadMs <= windowEndMs) {
                paint.setColor(dark ? Color.WHITE
                    : 0xFF14161D);
                paint.setStrokeWidth(Ui.dp(getContext(), 2));
                float px = xFor(playheadMs, w);
                canvas.drawLine(px, 0, px, h, paint);
            }
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent event) {
            int w = getWidth();
            if (w <= 0) return false;
            float x = event.getX();
            int touch = Ui.dp(getContext(), 24);
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    float sx = xFor(startMs, w);
                    float ex = xFor(endMs, w);
                    if (Math.abs(x - sx) <= touch
                            && Math.abs(x - sx)
                                <= Math.abs(x - ex)) {
                        dragging = 1;
                    } else if (Math.abs(x - ex) <= touch) {
                        dragging = 2;
                    } else {
                        dragging = Math.abs(x - sx)
                            <= Math.abs(x - ex) ? 1 : 2;
                    }
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                true);
                    }
                    applyDrag(x, w, false);
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE:
                    if (dragging != 0) {
                        applyDrag(x, w, false);
                        return true;
                    }
                    return false;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (dragging != 0) {
                        applyDrag(x, w, true);
                        dragging = 0;
                        if (getParent() != null) {
                            getParent()
                                .requestDisallowInterceptTouchEvent(
                                    false);
                        }
                        performClick();
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        private void applyDrag(float x, int w, boolean done) {
            long ms = msFor(x, w);
            if (dragging == 1) {
                startMs = Math.min(ms,
                    endMs - Logic.AUDIO_CUT_MIN_MS);
            } else if (dragging == 2) {
                endMs = Math.max(ms,
                    startMs + Logic.AUDIO_CUT_MIN_MS);
            }
            startMs = Math.max(0,
                Math.min(startMs, durationMs));
            endMs = Math.max(0, Math.min(endMs, durationMs));
            invalidate();
            if (onTrim != null) {
                onTrim.onTrim(startMs, endMs, done,
                    dragging == 2 ? 1 : 0);
            }
        }

        @Override public boolean performClick() {
            return super.performClick();
        }
    }

    // Step 26 video tool presets.
    static String toolPresetId(String toolName) {
        switch (toolName) {
            case "Trim": return "videoCutter";
            case "Speed": return "videoSpeed";
            case "Convert": return "codec";
            case "Resize": return "resize";
            case "Extract Audio": return "videoConverter";
            default: return null;
        }
    }

    static java.util.Map<String, String> toolPresetValues(
            String toolName, ToolState state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        switch (toolName) {
            case "Trim":
                v.put("losslessTrim",
                    String.valueOf(state.losslessTrim));
                break;
            case "Speed":
                v.put("speed", PresetStore.trim(state.speed));
                v.put("ramp", String.valueOf(state.speedRamp));
                v.put("mute", String.valueOf(state.speedMute));
                break;
            case "Convert":
                v.put("codec",
                    String.valueOf(state.convertCodec));
                v.put("quality", state.convertQuality);
                v.put("bitrateKbps",
                    String.valueOf(state.convertBitrateKbps));
                v.put("height",
                    String.valueOf(state.convertHeight));
                v.put("hdrKeep",
                    String.valueOf(state.convertHdrKeep));
                break;
            case "Resize":
                v.put("kind", String.valueOf(state.resizeKind));
                v.put("height",
                    String.valueOf(state.resizeHeight));
                v.put("percent",
                    String.valueOf(state.resizePercent));
                v.put("mode", String.valueOf(state.resizeMode));
                v.put("lock", String.valueOf(state.resizeLock));
                v.put("customW",
                    String.valueOf(state.resizeCustomW));
                v.put("customH",
                    String.valueOf(state.resizeCustomH));
                break;
            case "Extract Audio":
                v.put("format",
                    String.valueOf(state.extractFormat));
                v.put("kbps", String.valueOf(state.audioKbps));
                v.put("copy", String.valueOf(state.audioCopy));
                break;
            default:
                break;
        }
        return v;
    }

    static void applyToolPreset(Store.VideoInfo info,
            String toolName, ToolState state,
            PresetStore.Preset p) {
        switch (toolName) {
            case "Trim":
                state.losslessTrim = p.getBool("losslessTrim",
                    state.losslessTrim);
                break;
            case "Speed":
                state.speed = (float) p.getDouble("speed",
                    state.speed);
                state.speedRamp = p.getBool("ramp",
                    state.speedRamp);
                state.speedMute = p.getBool("mute",
                    state.speedMute);
                break;
            case "Convert":
                state.convertCodec = p.getInt("codec",
                    state.convertCodec);
                state.convertH265 = state.convertCodec == 1;
                state.convertQuality = p.get("quality",
                    state.convertQuality);
                state.convertBitrateKbps = p.getInt(
                    "bitrateKbps", state.convertBitrateKbps);
                state.convertHeight = p.getInt("height",
                    state.convertHeight);
                state.convertHdrKeep = p.getBool("hdrKeep",
                    state.convertHdrKeep);
                break;
            case "Resize": {
                state.resizeKind = p.getInt("kind",
                    state.resizeKind);
                state.resizeHeight = p.getInt("height",
                    state.resizeHeight);
                state.resizePercent = p.getInt("percent",
                    state.resizePercent);
                state.resizeMode = p.getInt("mode",
                    state.resizeMode);
                state.resizeLock = p.getBool("lock",
                    state.resizeLock);
                state.resizeCustomW = p.getInt("customW",
                    state.resizeCustomW);
                state.resizeCustomH = p.getInt("customH",
                    state.resizeCustomH);
                int[] size = state.resizeKind == 0
                    ? Logic.resizePresetSize(info.width,
                        info.height, state.resizeHeight)
                    : state.resizeKind == 1
                    ? Logic.resizePercentPlanSize(info.width,
                        info.height, Math.max(1,
                            state.resizePercent))
                    : Logic.resizeCustomPlanSize(info.width,
                        info.height, state.resizeCustomW,
                        state.resizeCustomH, state.resizeMode);
                if (size[0] > 0 && size[1] > 0) {
                    state.resizeWidth = size[0];
                    state.resizeExactHeight = size[1];
                }
                break;
            }
            case "Extract Audio":
                state.extractFormat = p.getInt("format",
                    state.extractFormat);
                state.audioKbps = p.getInt("kbps",
                    state.audioKbps);
                state.audioCopy = p.getBool("copy",
                    state.audioCopy);
                break;
            default:
                break;
        }
    }

    static void renderTool(MainActivity a, Store.VideoInfo info,
                           String toolName, ToolState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Trim".equals(toolName)
            ? "Video Cutter"
            : "Speed".equals(toolName) ? "Video Speed"
            : "Convert".equals(toolName) ? "Video Codec"
            : "Extract Audio".equals(toolName)
                ? "Video Converter"
            : toolName, () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        // v1.14.13: tool name once, in the header only.
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 20));
        Runnable rebuild = () -> { a.markRefresh(); renderTool(a, info, toolName, state); };
        String presetToolId = toolPresetId(toolName);
        if (presetToolId != null) {
            col.addView(PresetsScreen.bar(a, presetToolId,
                () -> toolPresetValues(toolName, state),
                preset -> applyToolPreset(info, toolName,
                    state, preset),
                rebuild));
            col.addView(Ui.spacer(a, 14));
        }
        float durSec = Math.max(1f, info.durationMs / 1000f);

        switch (toolName) {
            case "Trim": {
                long cutStartMs = (long) (state.trimStartSec * 1000);
                long cutEndMs = (long) (state.trimEndSec * 1000);
                // Probe truth line: HDR / rotation / audio / fps.
                StringBuilder meta = new StringBuilder();
                if (info.width > 0 && info.height > 0) {
                    meta.append(info.width).append('x')
                        .append(info.height);
                }
                if (info.fps > 0) {
                    if (meta.length() > 0) meta.append(" · ");
                    meta.append(info.fps).append(" fps");
                }
                if (info.hdr) meta.append(" · HDR");
                if (info.rotation != 0) {
                    meta.append(" · Rotated ")
                        .append(info.rotation).append('°');
                }
                meta.append(info.audioCodec != null
                    ? " · audio kept" : " · no audio");
                col.addView(Ui.text(a, meta.toString(), 12.5f,
                    a.palette.muted, false));
                col.addView(Ui.spacer(a, 10));
                TextView trimLabel = Ui.text(a,
                    "Start " + Logic.formatDuration(cutStartMs)
                        + " · End " + Logic.formatDuration(cutEndMs)
                        + " · Clip "
                        + Logic.formatDuration(cutEndMs - cutStartMs),
                    12.5f, a.palette.muted, false);
                col.addView(trimStrip(a, info, state, trimLabel,
                    rebuild));
                col.addView(Ui.spacer(a, 8));
                col.addView(trimLabel);
                // Zoom for long videos: window around selection.
                int maxZoom = Logic.maxCutZoomLevel(info.durationMs);
                if (maxZoom > 0) {
                    col.addView(Ui.spacer(a, 10));
                    LinearLayout zoomRow = Ui.row(a);
                    String[] zoomLabels = {"Fit", "10 min", "5 min",
                        "2 min", "1 min", "30 sec", "10 sec"};
                    long[] zoomSpans = {info.durationMs, 600_000,
                        300_000, 120_000, 60_000, 30_000, 10_000};
                    for (int lv = 0; lv <= maxZoom; lv++) {
                        // Skip windows wider than the video:
                        // they would duplicate Fit.
                        if (lv > 0 && zoomSpans[lv]
                                >= info.durationMs) continue;
                        final int level = lv;
                        zoomRow.addView(Ui.chip(a, a.palette,
                            zoomLabels[lv],
                            state.cutZoomLevel == lv,
                            v -> {
                                state.cutZoomLevel = level;
                                rebuild.run();
                            }));
                    }
                    col.addView(flowOf(a, zoomRow));
                }
                col.addView(Ui.spacer(a, 12));
                // Focus + frame/second step, 48dp targets.
                LinearLayout focusRow = Ui.row(a);
                focusRow.addView(Ui.chip(a, a.palette, "Start",
                    !state.cutFocusEnd,
                    v -> { state.cutFocusEnd = false; rebuild.run(); }));
                focusRow.addView(Ui.chip(a, a.palette, "End",
                    state.cutFocusEnd,
                    v -> { state.cutFocusEnd = true; rebuild.run(); }));
                col.addView(flowOf(a, focusRow));
                col.addView(Ui.spacer(a, 8));
                LinearLayout stepRow = Ui.row(a);
                long frameMs = Logic.frameStepMs(info.fps);
                String[][] steps = {
                    {"-1 sec", "-1000"},
                    {"-1 frame", String.valueOf(-frameMs)},
                    {"+1 frame", String.valueOf(frameMs)},
                    {"+1 sec", "1000"}};
                for (String[] step : steps) {
                    final long delta = Long.parseLong(step[1]);
                    TextView btn = Ui.tonalButton(a, a.palette,
                        step[0], v -> {
                            long cur = state.cutFocusEnd
                                ? (long) (state.trimEndSec * 1000)
                                : (long) (state.trimStartSec * 1000);
                            long next = Logic.stepCutTimeMs(cur,
                                delta, info.durationMs);
                            long sMs = state.cutFocusEnd
                                ? (long) (state.trimStartSec * 1000)
                                : next;
                            long eMs = state.cutFocusEnd
                                ? next
                                : (long) (state.trimEndSec * 1000);
                            long[] clamped = Logic.clampTrim(sMs,
                                eMs, info.durationMs);
                            state.trimStartSec = clamped[0] / 1000f;
                            state.trimEndSec = clamped[1] / 1000f;
                            if (a.cachedPlayer != null) {
                                a.cachedPlayer.seekToMs(
                                    state.cutFocusEnd
                                        ? clamped[1] : clamped[0]);
                            }
                            rebuild.run();
                        });
                    btn.setLayoutParams(new LinearLayout.LayoutParams(
                        0, Ui.dp(a, 48), 1f));
                    stepRow.addView(btn);
                    stepRow.addView(Ui.hSpacer(a, 6));
                }
                col.addView(stepRow);
                col.addView(Ui.spacer(a, 14));
                // Start / End / Length boxes, m:ss applied exact.
                LinearLayout timeRow = Ui.row(a);
                EditText startField = timeField(a, "Start",
                    Logic.timeInputText(cutStartMs));
                EditText endField = timeField(a, "End",
                    Logic.timeInputText(cutEndMs));
                EditText lengthField = timeField(a, "Length",
                    Logic.timeInputText(cutEndMs - cutStartMs));
                for (EditText f : new EditText[]{startField,
                        endField, lengthField}) {
                    f.setLayoutParams(new LinearLayout.LayoutParams(
                        0, Ui.dp(a, 54), 1f));
                    timeRow.addView(f);
                    timeRow.addView(Ui.hSpacer(a, 8));
                }
                col.addView(timeRow);
                col.addView(Ui.spacer(a, 12));
                LinearLayout trimActions = Ui.row(a);
                boolean looping = a.cachedPlayer != null
                    && a.cachedPlayer.rangeActive()
                    && a.cachedPlayer.isPlayingNow();
                TextView playSel = Ui.primaryButton(a,
                    looping ? "Pause selection" : "Play selection",
                    v -> {
                        if (a.cachedPlayer == null) return;
                        if (a.cachedPlayer.rangeActive()
                                && a.cachedPlayer.isPlayingNow()) {
                            a.cachedPlayer.pauseNow();
                        } else {
                            a.cachedPlayer.playRange(
                                (long) (state.trimStartSec * 1000),
                                (long) (state.trimEndSec * 1000));
                        }
                        rebuild.run();
                    });
                playSel.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(playSel);
                trimActions.addView(Ui.hSpacer(a, 12));
                TextView setTimes = Ui.tonalButton(a, a.palette,
                    "Set times", v -> {
                        long startMs = Logic.parseTimeInput(
                            startField.getText().toString());
                        long endMs = Logic.parseTimeInput(
                            endField.getText().toString());
                        long lenMs = Logic.parseTimeInput(
                            lengthField.getText().toString());
                        if (startMs < 0 || endMs < 0 || lenMs < 0) {
                            a.toast("Type times like 0:12 and 1:05.");
                            return;
                        }
                        // Length edited away from End-Start wins.
                        if (Math.abs(lenMs - (endMs - startMs)) > 500) {
                            endMs = Logic.cutEndFromLength(startMs,
                                lenMs, info.durationMs);
                        }
                        String err = Logic.cutRangeError(startMs,
                            endMs, info.durationMs);
                        if (err != null) {
                            a.toast(err);
                            return;
                        }
                        state.trimStartSec = startMs / 1000f;
                        state.trimEndSec = endMs / 1000f;
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.seekToMs(startMs);
                        }
                        rebuild.run();
                    });
                setTimes.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(setTimes);
                col.addView(trimActions);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.sectionLabel(a, a.palette, "Cut mode"));
                LinearLayout modeRow = Ui.row(a);
                modeRow.addView(Ui.chip(a, a.palette,
                    "Fast copy", state.losslessTrim,
                    v -> { state.losslessTrim = true; rebuild.run(); }));
                modeRow.addView(Ui.chip(a, a.palette,
                    "Exact cut", !state.losslessTrim,
                    v -> { state.losslessTrim = false; rebuild.run(); }));
                col.addView(flowOf(a, modeRow));
                if (state.losslessTrim) {
                    // Real keyframe start, probed off main thread.
                    if (state.cutKeyframeForStart != cutStartMs
                            && !state.cutKeyframeProbing) {
                        state.cutKeyframeProbing = true;
                        final long probeStart = cutStartMs;
                        a.thumbExecutor.execute(() -> {
                            VideoCutEngine.KeyframeProbe kp =
                                new VideoCutEngine(a)
                                    .probeKeyframes(info.uri,
                                        probeStart);
                            a.main.post(() -> {
                                state.cutKeyframeProbing = false;
                                state.cutKeyframeForStart = probeStart;
                                state.cutKeyframeLine = kp.line();
                                if ((long) (state.trimStartSec
                                        * 1000) == probeStart) {
                                    rebuild.run();
                                }
                            });
                        });
                    }
                    col.addView(Ui.text(a,
                        state.cutKeyframeForStart == cutStartMs
                                && !state.cutKeyframeLine.isEmpty()
                            ? state.cutKeyframeLine
                            : "Checking the real keyframe start…",
                        12, a.palette.muted, false));
                } else {
                    col.addView(Ui.text(a,
                        "Starts exactly at "
                            + Logic.formatDuration(cutStartMs)
                            + ". Only the cut edge is re-encoded "
                            + "when possible and the rest is "
                            + "copied; if that is not possible "
                            + "this phone re-encodes fully and "
                            + "the result says so. Original size, "
                            + "frame rate and quality are kept"
                            + (info.hdr ? ", HDR is kept when "
                                + "this phone can edit HDR." : "."),
                        12, a.palette.muted, false));
                }
                // Split / several ranges in one pass.
                col.addView(Ui.spacer(a, 14));
                LinearLayout rangeActions = Ui.row(a);
                TextView addRange = Ui.tonalButton(a, a.palette,
                    "Add range", v -> {
                        long sMs = (long) (state.trimStartSec * 1000);
                        long eMs = (long) (state.trimEndSec * 1000);
                        String err = Logic.cutRangeError(sMs, eMs,
                            info.durationMs);
                        if (err != null) { a.toast(err); return; }
                        if (state.cutRanges.size()
                                >= Logic.MAX_CUT_RANGES) {
                            a.toast("Save at most "
                                + Logic.MAX_CUT_RANGES
                                + " ranges in one pass.");
                            return;
                        }
                        state.cutRanges.add(new long[]{sMs, eMs});
                        rebuild.run();
                    });
                addRange.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 48), 1f));
                rangeActions.addView(addRange);
                rangeActions.addView(Ui.hSpacer(a, 8));
                TextView splitBtn = Ui.tonalButton(a, a.palette,
                    "Split in two", v -> {
                        long sMs = (long) (state.trimStartSec * 1000);
                        long eMs = (long) (state.trimEndSec * 1000);
                        long at = sMs + (eMs - sMs) / 2;
                        if (a.cachedPlayer != null) {
                            long pos = a.cachedPlayer.positionMs();
                            if (pos > sMs + 1000 && pos < eMs - 1000) {
                                at = pos;
                            }
                        }
                        long[][] parts = Logic.splitCutRange(sMs,
                            eMs, at, info.durationMs);
                        if (parts == null) {
                            a.toast("Selection is too short to "
                                + "split. Each part needs at "
                                + "least 1 second.");
                            return;
                        }
                        state.cutRanges.clear();
                        state.cutRanges.add(parts[0]);
                        state.cutRanges.add(parts[1]);
                        rebuild.run();
                    });
                splitBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 48), 1f));
                rangeActions.addView(splitBtn);
                col.addView(rangeActions);
                if (!state.cutRanges.isEmpty()) {
                    col.addView(Ui.spacer(a, 10));
                    for (int i = 0; i < state.cutRanges.size(); i++) {
                        final int index = i;
                        long[] r = state.cutRanges.get(i);
                        LinearLayout row = Ui.row(a);
                        TextView label = Ui.text(a,
                            "Part " + (i + 1) + " · "
                                + Logic.formatDuration(r[0])
                                + "–" + Logic.formatDuration(r[1])
                                + " · "
                                + Logic.formatDuration(r[1] - r[0]),
                            13, a.palette.text, false);
                        label.setLayoutParams(
                            new LinearLayout.LayoutParams(0,
                                Ui.dp(a, 48), 1f));
                        label.setGravity(Gravity.CENTER_VERTICAL);
                        label.setOnClickListener(v -> {
                            state.trimStartSec = r[0] / 1000f;
                            state.trimEndSec = r[1] / 1000f;
                            rebuild.run();
                        });
                        row.addView(label);
                        TextView remove = Ui.tonalButton(a,
                            a.palette, "Remove", v -> {
                                state.cutRanges.remove(index);
                                rebuild.run();
                            });
                        remove.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                Ui.dp(a, 96), Ui.dp(a, 48)));
                        row.addView(remove);
                        col.addView(row);
                    }
                    TextView clear = Ui.tonalButton(a, a.palette,
                        "Clear ranges", v -> {
                            state.cutRanges.clear();
                            rebuild.run();
                        });
                    col.addView(clear);
                }
                long[][] saveRanges = state.cutRanges.isEmpty()
                    ? new long[][]{{cutStartMs, cutEndMs}}
                    : state.cutRanges.toArray(new long[0][]);
                long estBytes = Logic.cutEstimateBytes(
                    info.sizeBytes, info.durationMs,
                    Logic.cutRangesTotalMs(saveRanges));
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    (state.cutRanges.isEmpty()
                        ? "Clip length "
                            + Logic.formatDuration(
                                cutEndMs - cutStartMs)
                        : state.cutRanges.size() + " clips, total "
                            + Logic.formatDuration(
                                Logic.cutRangesTotalMs(saveRanges)))
                        + " of " + Logic.formatDuration(info.durationMs)
                        + (estBytes > 0
                            ? " · about " + Logic.formatBytes(estBytes)
                                + " (estimate)"
                            : "")
                        + " · saves to Movies/ZyroCompress as MP4. "
                        + "Original is never overwritten.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Resize": {
                // Step 10: own VideoResizeEngine plan drives
                // cards, preview, estimate and export.
                retainedResizeUri = info.uri == null ? null
                    : info.uri.toString();
                retainedResizeKind = state.resizeKind;
                retainedResizeHeight = state.resizeHeight;
                retainedResizePercent = state.resizePercent;
                retainedResizeMode = state.resizeMode;
                retainedResizeLock = state.resizeLock;
                retainedResizeCustomW = state.resizeCustomW;
                retainedResizeCustomH = state.resizeCustomH;
                VideoResizeEngine.Request resizeReq =
                    resizeRequest(a, info, state);
                String resizeErr = resizeReq.error();
                // Source card: display truth, rotation named.
                LinearLayout srcCard = Ui.card(a, a.palette);
                srcCard.addView(Ui.sectionLabel(a, a.palette,
                    "Source"));
                StringBuilder srcLine = new StringBuilder();
                srcLine.append(info.width).append('x')
                    .append(info.height).append(" display");
                if (info.rotation != 0) {
                    srcLine.append(" · Rotated ")
                        .append(info.rotation).append('°');
                }
                if (info.fps > 0) {
                    srcLine.append(" · ").append(info.fps)
                        .append(" fps");
                }
                srcLine.append(" · ")
                    .append(Logic.formatBytes(info.sizeBytes))
                    .append(" · ")
                    .append(Logic.formatDuration(
                        info.durationMs));
                if (info.hdr) srcLine.append(" · HDR");
                srcLine.append(info.audioCodec != null
                    ? " · audio kept" : " · no audio");
                srcCard.addView(Ui.text(a, srcLine.toString(),
                    13, a.palette.text, true));
                srcCard.addView(Ui.text(a,
                    "Exact output pixels below are measured "
                        + "on the saved file. No upscale, "
                        + "no stretch. Image resize is in "
                        + "the Image tool.",
                    12, a.palette.muted, false));
                col.addView(srcCard);
                col.addView(Ui.spacer(a, 14));
                // Live frame preview of crop/pad geometry.
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Preview"));
                LinearLayout previewCard = Ui.card(a, a.palette);
                int screenDp = Math.round(a.getResources()
                    .getDisplayMetrics().widthPixels
                    / a.getResources()
                        .getDisplayMetrics().density);
                int stageW = Math.max(200, screenDp - 72);
                int stageH = state.resizeWidth > 0
                    ? Math.round(stageW
                        * (float) state.resizeExactHeight
                        / state.resizeWidth) : 180;
                stageH = Math.max(90, Math.min(220, stageH));
                if (stageH == 220 && state.resizeWidth > 0) {
                    stageW = Math.round(220f
                        * state.resizeWidth
                        / Math.max(1, state.resizeExactHeight));
                    stageW = Math.max(90, Math.min(
                        Math.max(200, screenDp - 72), stageW));
                }
                FrameLayout stage = new FrameLayout(a);
                LinearLayout.LayoutParams stageLp =
                    new LinearLayout.LayoutParams(
                        Ui.dp(a, stageW), Ui.dp(a, stageH));
                stageLp.gravity = Gravity.CENTER_HORIZONTAL;
                stage.setLayoutParams(stageLp);
                GradientDrawable stageBg = new GradientDrawable();
                stageBg.setColor(Color.BLACK);
                stageBg.setCornerRadius(Ui.dp(a, 12));
                stageBg.setStroke(Math.max(1, Ui.dp(a, 1)),
                    a.palette.cardBorder);
                stage.setBackground(stageBg);
                stage.setClipToOutline(true);
                ImageView frame = new ImageView(a);
                frame.setLayoutParams(
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                frame.setScaleType(state.resizeMode
                        == Logic.RESIZE_CROP
                    ? ImageView.ScaleType.CENTER_CROP
                    : ImageView.ScaleType.FIT_CENTER);
                frame.setContentDescription(
                    "Frame preview, output "
                        + state.resizeWidth + " by "
                        + state.resizeExactHeight + ", "
                        + Logic.resizeModeName(state.resizeMode));
                String thumbKey = info.uri == null ? ""
                    : info.uri.toString();
                if (resizeThumb != null
                        && thumbKey.equals(resizeThumbUri)) {
                    frame.setImageBitmap(resizeThumb);
                } else if (!resizeThumbLoading
                        && info.uri != null) {
                    resizeThumbLoading = true;
                    final String key = thumbKey;
                    a.thumbExecutor.execute(() -> {
                        android.graphics.Bitmap bmp =
                            Store.thumbnail(a, info.uri);
                        a.main.post(() -> {
                            resizeThumbLoading = false;
                            if (bmp != null) {
                                resizeThumb = bmp;
                                resizeThumbUri = key;
                                rebuild.run();
                            }
                        });
                    });
                }
                stage.addView(frame);
                previewCard.addView(stage);
                previewCard.addView(Ui.spacer(a, 8));
                previewCard.addView(Ui.text(a,
                    "Output " + Logic.resizeExactLabel(
                        state.resizeWidth,
                        state.resizeExactHeight)
                        + " exact · "
                        + Logic.resizeModeLine(state.resizeMode,
                            info.width, info.height,
                            state.resizeWidth,
                            state.resizeExactHeight)
                        + (resizeThumb == null
                            ? " Reading frame..." : ""),
                    12.5f, a.palette.muted, false));
                col.addView(previewCard);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Output size"));
                col.addView(Ui.gradientText(a, a.palette,
                    Logic.resizeExactLabel(state.resizeWidth,
                        state.resizeExactHeight), 26));
                long resizeEst = resizeReq.estimateBytes();
                col.addView(Ui.text(a,
                    (resizeEst > 0
                        ? "About " + Logic.formatBytes(resizeEst)
                            + " · estimate · "
                        : "")
                        + "bitrate scaled to the new pixel "
                        + "count · saves to Movies/ZyroCompress "
                        + "as MP4. Original is never overwritten.",
                    12.5f, a.palette.muted, false));
                if (resizeEst > 0 && info.sizeBytes > 0
                        && resizeEst >= info.sizeBytes) {
                    col.addView(Ui.text(a,
                        "May not get smaller than the "
                            + "original at this quality.",
                        12.5f, Ui.ERROR, true));
                }
                if (resizeErr != null) {
                    col.addView(Ui.text(a, resizeErr, 12.5f,
                        Ui.ERROR, true));
                }
                if (!state.resizeNote.isEmpty()) {
                    col.addView(Ui.text(a, state.resizeNote,
                        12.5f, a.palette.muted, false));
                }
                col.addView(Ui.spacer(a, 12));
                // Visual preset cards, two per row.
                java.util.List<int[]> presets =
                    new java.util.ArrayList<>();
                for (int h : Logic.resizePresetHeights()) {
                    int[] size = Logic.resizePresetSize(
                        info.width, info.height, h);
                    if (size[0] > 0) {
                        presets.add(new int[]{h, size[0],
                            size[1]});
                    }
                }
                if (presets.isEmpty()) {
                    col.addView(Ui.text(a,
                        "This video is already at the "
                            + "smallest preset size. Percentage "
                            + "or custom below can still make "
                            + "it smaller.",
                        12.5f, a.palette.muted, false));
                }
                for (int i = 0; i < presets.size(); i += 2) {
                    LinearLayout row = Ui.row(a);
                    for (int j = i; j < Math.min(i + 2,
                            presets.size()); j++) {
                        int[] pr = presets.get(j);
                        final int presetH = pr[0];
                        final int pw = pr[1];
                        final int ph = pr[2];
                        row.addView(resizeSizeCard(a, info,
                            presetH + "p", pw, ph,
                            state.resizeKind == 0
                                && state.resizeHeight == presetH,
                            () -> {
                                state.resizeKind = 0;
                                state.resizeHeight = presetH;
                                state.resizePercent = 0;
                                state.resizeWidth = pw;
                                state.resizeExactHeight = ph;
                                state.resizeCustomW = pw;
                                state.resizeCustomH = ph;
                                state.resizeNote = "";
                                rebuild.run();
                            }));
                        if (j == i && presets.size() > i + 1) {
                            row.addView(Ui.hSpacer(a, 10));
                        }
                    }
                    col.addView(row);
                    col.addView(Ui.spacer(a, 10));
                }
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Percentage"));
                LinearLayout pctRow = Ui.row(a);
                for (int pct : new int[]{75, 50, 25}) {
                    int[] size = Logic.resizePercentPlanSize(
                        info.width, info.height, pct);
                    final int p = pct;
                    final int pw = size[0];
                    final int ph = size[1];
                    pctRow.addView(resizeSizeCard(a, info,
                        pct + "%", pw, ph,
                        state.resizeKind == 1
                            && state.resizePercent == pct,
                        () -> {
                            state.resizeKind = 1;
                            state.resizePercent = p;
                            state.resizeWidth = pw;
                            state.resizeExactHeight = ph;
                            state.resizeCustomW = pw;
                            state.resizeCustomH = ph;
                            state.resizeNote = "";
                            rebuild.run();
                        }));
                    if (pct != 25) {
                        pctRow.addView(Ui.hSpacer(a, 10));
                    }
                }
                col.addView(pctRow);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Custom width x height"));
                LinearLayout customRow = Ui.row(a);
                customRow.setGravity(Gravity.CENTER_VERTICAL);
                EditText widthField = smallInput(a,
                    String.valueOf(state.resizeCustomW > 0
                        ? state.resizeCustomW
                        : state.resizeWidth), "Width");
                widthField.setInputType(
                    InputType.TYPE_CLASS_NUMBER);
                widthField.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                widthField.setContentDescription(
                    "Custom width in pixels");
                TextView lockBtn = Ui.tonalButton(a, a.palette,
                    state.resizeLock ? "Lock on" : "Lock off",
                    v -> {
                        state.resizeLock = !state.resizeLock;
                        rebuild.run();
                    });
                lockBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(Ui.dp(a, 92),
                        Ui.dp(a, Ui.TOUCH_MIN)));
                lockBtn.setContentDescription(state.resizeLock
                    ? "Aspect locked, tap to unlock"
                    : "Aspect unlocked, tap to lock");
                EditText heightField = smallInput(a,
                    String.valueOf(state.resizeCustomH > 0
                        ? state.resizeCustomH
                        : state.resizeExactHeight), "Height");
                heightField.setInputType(
                    InputType.TYPE_CLASS_NUMBER);
                heightField.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                heightField.setContentDescription(
                    "Custom height in pixels");
                customRow.addView(widthField);
                customRow.addView(Ui.hSpacer(a, 8));
                customRow.addView(lockBtn);
                customRow.addView(Ui.hSpacer(a, 8));
                customRow.addView(heightField);
                col.addView(customRow);
                TextView customNote = Ui.text(a, "", 12.5f,
                    a.palette.muted, false);
                col.addView(Ui.spacer(a, 8));
                col.addView(customNote);
                final boolean[] syncing = {false};
                Runnable updateCustomNote = () -> {
                    try {
                        int wantW = Integer.parseInt(
                            widthField.getText().toString()
                                .trim());
                        int wantH = Integer.parseInt(
                            heightField.getText().toString()
                                .trim());
                        int[] size = Logic
                            .resizeCustomPlanSize(info.width,
                                info.height, wantW, wantH,
                                state.resizeMode);
                        String note = Logic.resizeCustomNote(
                            info.width, info.height, wantW,
                            wantH, size[0], size[1]);
                        String err = Logic.resizePlanError(
                            info.width, info.height, size[0],
                            size[1], info.durationMs);
                        customNote.setText("Will save as "
                            + Logic.resizeExactLabel(size[0],
                                size[1]) + " exact."
                            + (note.isEmpty() ? ""
                                : " " + note)
                            + (err == null ? "" : " " + err));
                        customNote.setTextColor(err == null
                            ? a.palette.muted : Ui.ERROR);
                    } catch (Exception ex) {
                        customNote.setText(
                            "Type width and height numbers "
                                + "first.");
                        customNote.setTextColor(Ui.ERROR);
                    }
                };
                widthField.addTextChangedListener(
                    new TextWatcher() {
                        public void beforeTextChanged(
                                CharSequence s, int st, int c,
                                int after) {}
                        public void onTextChanged(CharSequence s,
                                int st, int b, int c) {}
                        public void afterTextChanged(
                                Editable e) {
                            if (syncing[0]) return;
                            if (state.resizeLock) {
                                try {
                                    int wantW = Integer
                                        .parseInt(e.toString()
                                            .trim());
                                    int partner = Logic
                                        .resizeLockedSide(
                                            info.width,
                                            info.height, wantW,
                                            true);
                                    if (partner > 0) {
                                        syncing[0] = true;
                                        heightField.setText(
                                            String.valueOf(
                                                partner));
                                        syncing[0] = false;
                                    }
                                } catch (Exception ignored) {}
                            }
                            updateCustomNote.run();
                        }
                    });
                heightField.addTextChangedListener(
                    new TextWatcher() {
                        public void beforeTextChanged(
                                CharSequence s, int st, int c,
                                int after) {}
                        public void onTextChanged(CharSequence s,
                                int st, int b, int c) {}
                        public void afterTextChanged(
                                Editable e) {
                            if (syncing[0]) return;
                            if (state.resizeLock) {
                                try {
                                    int wantH = Integer
                                        .parseInt(e.toString()
                                            .trim());
                                    int partner = Logic
                                        .resizeLockedSide(
                                            info.width,
                                            info.height, wantH,
                                            false);
                                    if (partner > 0) {
                                        syncing[0] = true;
                                        widthField.setText(
                                            String.valueOf(
                                                partner));
                                        syncing[0] = false;
                                    }
                                } catch (Exception ignored) {}
                            }
                            updateCustomNote.run();
                        }
                    });
                updateCustomNote.run();
                col.addView(Ui.spacer(a, 10));
                TextView applyCustom = Ui.primaryButton(a,
                    "Apply custom size", v -> {
                        try {
                            int wantW = Integer.parseInt(
                                widthField.getText().toString()
                                    .trim());
                            int wantH = Integer.parseInt(
                                heightField.getText().toString()
                                    .trim());
                            int[] size = Logic
                                .resizeCustomPlanSize(info.width,
                                    info.height, wantW, wantH,
                                    state.resizeMode);
                            String err = Logic.resizePlanError(
                                info.width, info.height,
                                size[0], size[1],
                                info.durationMs);
                            if (err != null) {
                                a.toast(err);
                                return;
                            }
                            state.resizeKind = 2;
                            state.resizePercent = 0;
                            state.resizeCustomW = wantW;
                            state.resizeCustomH = wantH;
                            state.resizeWidth = size[0];
                            state.resizeExactHeight = size[1];
                            state.resizeNote = Logic
                                .resizeCustomNote(info.width,
                                    info.height, wantW, wantH,
                                    size[0], size[1]);
                            rebuild.run();
                        } catch (Exception ex) {
                            a.toast("Type width and height "
                                + "numbers first.");
                        }
                    });
                applyCustom.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP)));
                col.addView(applyCustom);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "When shape changes"));
                LinearLayout modeRow = Ui.row(a);
                for (int m : new int[]{Logic.RESIZE_FIT,
                        Logic.RESIZE_CROP, Logic.RESIZE_PAD}) {
                    final int mode = m;
                    modeRow.addView(Ui.chip(a, a.palette,
                        Logic.resizeModeName(m),
                        state.resizeMode == m, v -> {
                            state.resizeMode = mode;
                            if (state.resizeKind == 2) {
                                int[] size = Logic
                                    .resizeCustomPlanSize(
                                        info.width, info.height,
                                        state.resizeCustomW,
                                        state.resizeCustomH,
                                        mode);
                                if (size[0] > 0) {
                                    state.resizeWidth = size[0];
                                    state.resizeExactHeight =
                                        size[1];
                                }
                            }
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, modeRow));
                col.addView(Ui.text(a,
                    Logic.resizeModeLine(state.resizeMode,
                        info.width, info.height,
                        state.resizeWidth,
                        state.resizeExactHeight)
                        + " Fit keeps the whole frame with "
                        + "no bars, Crop fills the exact "
                        + "canvas, Pad adds black bars.",
                    12, a.palette.muted, false));
                break;
            }
            case "Speed": {
                // Step 08: own VideoSpeedEngine plan drives
                // preview, duration, fps honesty and export.
                retainedSpeedUri = info.uri == null ? null
                    : info.uri.toString();
                retainedSpeed = state.speed;
                retainedSpeedRamp = state.speedRamp;
                retainedSpeedPartStartSec =
                    state.speedPartStartSec;
                retainedSpeedPartEndSec = state.speedPartEndSec;
                retainedSpeedMute = state.speedMute;
                boolean hasAudio = info.audioCodec != null;
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setPreviewSpeed(state.speed);
                    a.cachedPlayer.setPreviewMuted(
                        state.speedMute && hasAudio);
                }
                // Big value, once.
                TextView bigSpeed = Ui.text(a,
                    Logic.speedLabel(state.speed), 34,
                    a.palette.text, true);
                bigSpeed.setGravity(Gravity.CENTER);
                bigSpeed.setContentDescription("Video speed, "
                    + Logic.speedLabel(state.speed));
                col.addView(bigSpeed);
                TextView speedCaption = Ui.text(a,
                    state.speed < 1f ? "Slower"
                        : state.speed > 1f ? "Faster"
                        : "Normal speed",
                    12.5f, a.palette.muted, false);
                speedCaption.setGravity(Gravity.CENTER);
                col.addView(speedCaption);
                col.addView(Ui.spacer(a, 10));
                LinearLayout presetRow = Ui.row(a);
                for (float sp : Logic.videoSpeedPresets()) {
                    presetRow.addView(Ui.chip(a, a.palette,
                        Logic.speedLabel(sp),
                        state.speed == sp,
                        v -> { state.speed = sp;
                            rebuild.run(); }));
                }
                col.addView(flowOf(a, presetRow));
                // Fine control: - / slider / + (48dp steppers)
                LinearLayout fineRow = Ui.row(a);
                fineRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView minus = Ui.tonalButton(a, a.palette,
                    "- 0.05x", v -> {
                        state.speed = Logic.clampSpeed(
                            state.speed - 0.05f);
                        rebuild.run();
                    });
                minus.setContentDescription("Slower by 0.05x");
                minus.setLayoutParams(new LinearLayout
                    .LayoutParams(Ui.dp(a, 84),
                        Ui.dp(a, Ui.TOUCH_MIN)));
                fineRow.addView(minus);
                SeekBar speedBar = sliderRange(a, Logic.SPEED_MIN,
                    state.speed, Logic.SPEED_MAX, Ui.ACCENT,
                    value -> {
                        state.speed = Logic.clampSpeed(value);
                        rebuild.run();
                    },
                    value -> {
                        float chosen = Logic.clampSpeed(value);
                        bigSpeed.setText(
                            Logic.speedLabel(chosen));
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer
                                .setPreviewSpeed(chosen);
                        }
                    });
                speedBar.setContentDescription("Video speed, "
                    + Logic.speedLabel(state.speed));
                speedBar.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP),
                        1f));
                fineRow.addView(speedBar);
                TextView plus = Ui.tonalButton(a, a.palette,
                    "+ 0.05x", v -> {
                        state.speed = Logic.clampSpeed(
                            state.speed + 0.05f);
                        rebuild.run();
                    });
                plus.setContentDescription("Faster by 0.05x");
                plus.setLayoutParams(new LinearLayout
                    .LayoutParams(Ui.dp(a, 84),
                        Ui.dp(a, Ui.TOUCH_MIN)));
                fineRow.addView(plus);
                col.addView(fineRow);
                LinearLayout tickRow = Ui.row(a);
                TextView tickLo = Ui.text(a, "0.1x", 11,
                    a.palette.muted, false);
                tickLo.setLayoutParams(new LinearLayout
                    .LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
                tickRow.addView(tickLo);
                TextView tickHi = Ui.text(a, "4x", 11,
                    a.palette.muted, false);
                tickHi.setGravity(Gravity.END);
                tickRow.addView(tickHi);
                col.addView(tickRow);
                col.addView(Ui.spacer(a, 12));
                // Whole video | Selected part (ramp)
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Apply to"));
                LinearLayout modeRow = Ui.row(a);
                modeRow.addView(Ui.chip(a, a.palette,
                    "Whole video", !state.speedRamp,
                    v -> { state.speedRamp = false;
                        rebuild.run(); }));
                modeRow.addView(Ui.chip(a, a.palette,
                    "Selected part", state.speedRamp,
                    v -> { state.speedRamp = true;
                        rebuild.run(); }));
                col.addView(flowOf(a, modeRow));
                long partStartMs = (long)
                    (state.speedPartStartSec * 1000);
                long partEndMs = (long)
                    (state.speedPartEndSec * 1000);
                if (state.speedRamp) {
                    col.addView(Ui.text(a,
                        "Only this part changes speed. "
                            + "The rest stays 1x.",
                        12.5f, a.palette.muted, false));
                    col.addView(Ui.spacer(a, 8));
                    TextView startLabel = Ui.sectionLabel(a,
                        a.palette, "Part start "
                            + Logic.formatDuration(partStartMs));
                    col.addView(startLabel);
                    SeekBar startBar = slider(a,
                        state.speedPartStartSec,
                        Math.max(0.1f, durSec - 0.2f),
                        Ui.ACCENT,
                        value -> {
                            state.speedPartStartSec = Math.min(
                                value,
                                state.speedPartEndSec - 0.2f);
                            if (a.cachedPlayer != null) {
                                a.cachedPlayer.seekToMs((long)
                                    (state.speedPartStartSec
                                        * 1000));
                            }
                            rebuild.run();
                        },
                        value -> startLabel.setText(
                            "PART START "
                                + Logic.formatDuration(
                                    (long) (value * 1000))));
                    startBar.setContentDescription(
                        "Selected part start");
                    col.addView(startBar);
                    TextView endLabel = Ui.sectionLabel(a,
                        a.palette, "Part end "
                            + Logic.formatDuration(partEndMs));
                    col.addView(endLabel);
                    SeekBar endBar = slider(a,
                        state.speedPartEndSec,
                        Math.max(0.2f, durSec), Ui.ACCENT,
                        value -> {
                            state.speedPartEndSec = Math.max(
                                value,
                                state.speedPartStartSec
                                    + 0.2f);
                            rebuild.run();
                        },
                        value -> endLabel.setText("PART END "
                            + Logic.formatDuration(
                                (long) (value * 1000))));
                    endBar.setContentDescription(
                        "Selected part end");
                    col.addView(endBar);
                    boolean partPlaying = a.cachedPlayer != null
                        && a.cachedPlayer.rangeActive()
                        && a.cachedPlayer.isPlayingNow();
                    TextView playPart = Ui.tonalButton(a,
                        a.palette,
                        partPlaying
                            ? "Pause selected part"
                            : "Play selected part at "
                                + Logic.speedLabel(state.speed),
                        v -> {
                            if (a.cachedPlayer == null) return;
                            if (a.cachedPlayer.rangeActive()
                                    && a.cachedPlayer
                                        .isPlayingNow()) {
                                a.cachedPlayer.pauseNow();
                            } else {
                                a.cachedPlayer.setPreviewSpeed(
                                    state.speed);
                                a.cachedPlayer.playRange(
                                    partStartMs, partEndMs);
                            }
                            rebuild.run();
                        });
                    playPart.setLayoutParams(new LinearLayout
                        .LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Ui.dp(a, Ui.TOUCH_MIN)));
                    col.addView(playPart);
                    col.addView(Ui.spacer(a, 8));
                }
                // Mute toggle, honest when no audio.
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Sound"));
                if (!hasAudio) {
                    col.addView(Ui.text(a,
                        "This video has no audio.",
                        12.5f, a.palette.muted, false));
                } else {
                    LinearLayout muteRow = Ui.row(a);
                    muteRow.addView(Ui.chip(a, a.palette,
                        "Sound on", !state.speedMute,
                        v -> { state.speedMute = false;
                            rebuild.run(); }));
                    muteRow.addView(Ui.chip(a, a.palette,
                        "Muted", state.speedMute,
                        v -> { state.speedMute = true;
                            rebuild.run(); }));
                    col.addView(flowOf(a, muteRow));
                }
                col.addView(Ui.spacer(a, 12));
                VideoSpeedEngine.Request speedReq =
                    new VideoSpeedEngine.Request(info,
                        state.speed, state.speedRamp,
                        partStartMs, partEndMs,
                        state.speedMute, null);
                long newMs = speedReq.outputDurationMs();
                Engine.JobSpec estSpec =
                    VideoSpeedEngine.specFor(speedReq,
                        Engine.hasH265Encoder());
                long estBytes = estSpec.expectedOutputBytes;
                String planErr = speedReq.error();
                col.addView(Ui.text(a,
                    "Length " + Logic.speedDurationText(
                        info.durationMs)
                        + " to " + Logic.speedDurationText(newMs)
                        + (estBytes > 0
                            ? ". About "
                                + Logic.formatBytes(estBytes)
                                + " estimated."
                            : ".")
                        + " Preview plays at "
                        + Logic.speedLabel(state.speed)
                        + (state.speedRamp
                            ? " in the selected part." : ".")
                        + (hasAudio && !state.speedMute
                            ? " Audio pitch stays natural"
                                + (state.speed <= 0.25f
                                    || state.speed >= 4f
                                    ? ", voice may sound "
                                        + "stretched at this "
                                        + "speed." : ".")
                            : ""),
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 6));
                col.addView(Ui.text(a,
                    Logic.speedFpsLine(info.fps, state.speed,
                        state.speedRamp),
                    12.5f, a.palette.muted, false));
                if (planErr != null) {
                    col.addView(Ui.spacer(a, 6));
                    col.addView(Ui.text(a, planErr, 12.5f,
                        Ui.ERROR, true));
                }
                break;
            }
            case "Extract Audio": {
                // Step 11: own Video Converter section.
                extractSection(a, info, state, col, rebuild);
                break;
            }
            case "Convert": {
                // Step 09: probe profile/10-bit/audio truth
                // once in background, then rebuild with it.
                if (!state.codecProbeStarted) {
                    state.codecProbeStarted = true;
                    a.thumbExecutor.execute(() -> {
                        CodecConvertEngine.SourceProbe probed =
                            CodecConvertEngine.probeSource(a, info);
                        a.main.post(() -> {
                            state.codecProbe = probed;
                            rebuild.run();
                        });
                    });
                }
                boolean phoneH265 = Engine.hasH265Encoder();
                boolean phoneAv1 =
                    CompressVideoEngine.av1Offered();
                // Unavailable retained choice falls back
                // honestly to an available one.
                boolean copyChoice = Logic.codecTargetMime(
                        state.convertCodec).equals(info.codec);
                if (!copyChoice && !Logic.codecChoiceAvailable(
                        state.convertCodec, phoneH265, phoneAv1)) {
                    state.convertCodec = phoneH265 ? 1 : 0;
                    state.convertH265 = state.convertCodec == 1;
                }
                CodecConvertEngine.Request codecReq =
                    codecRequest(a, info, state);
                boolean remuxReady = codecReq.remux();
                // Source info card: real facts only.
                LinearLayout srcCard = Ui.card(a, a.palette);
                srcCard.addView(Ui.sectionLabel(a, a.palette,
                    "Source"));
                srcCard.addView(Ui.text(a,
                    CodecConvertEngine.sourceInfoLine(info,
                        state.codecProbe),
                    13, a.palette.text, true));
                if (state.codecProbe == null) {
                    srcCard.addView(Ui.text(a,
                        "Reading colour and sound details...",
                        12, a.palette.muted, false));
                }
                col.addView(srcCard);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.text(a, Logic.CONVERT_FORMATS_NOTE,
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Convert to"));
                // Three large plain choices, honest unavailable.
                for (int code = 0; code <= 2; code++) {
                    final int choice = code;
                    boolean available = Logic
                        .codecChoiceAvailable(code, phoneH265,
                            phoneAv1)
                        // Same-codec copy needs no encoder.
                        || Logic.codecTargetMime(code)
                            .equals(info.codec);
                    boolean selected =
                        state.convertCodec == code;
                    LinearLayout choiceCard =
                        Ui.card(a, a.palette);
                    choiceCard.setMinimumHeight(
                        Ui.dp(a, Ui.TOUCH_MIN));
                    if (selected) {
                        choiceCard.setBackground(
                            Ui.gradient(a, 22));
                    }
                    choiceCard.addView(Ui.text(a,
                        Logic.codecChoiceTitle(code)
                            + (selected ? "  ·  Selected" : ""),
                        15, selected
                            ? android.graphics.Color.WHITE
                            : a.palette.text, true));
                    choiceCard.addView(Ui.spacer(a, 4));
                    choiceCard.addView(Ui.text(a,
                        Logic.codecChoiceSub(code, available),
                        12.5f, selected
                            ? android.graphics.Color.WHITE
                            : a.palette.muted, false));
                    choiceCard.setContentDescription(
                        Logic.codecChoiceTitle(code)
                        + (selected ? ", selected" : "")
                        + (available ? "" : ", not available"));
                    choiceCard.setClickable(true);
                    choiceCard.setOnClickListener(v -> {
                        if (!available) {
                            a.toast(Logic.codecChoiceSub(
                                choice, false));
                            return;
                        }
                        state.convertCodec = choice;
                        state.convertH265 = choice == 1;
                        rebuild.run();
                    });
                    col.addView(choiceCard);
                    col.addView(Ui.spacer(a, 10));
                }
                if (info.hdr) {
                    col.addView(Ui.sectionLabel(a, a.palette,
                        "HDR colour"));
                    LinearLayout hdrRow = Ui.row(a);
                    hdrRow.addView(Ui.chip(a, a.palette,
                        "Keep HDR", state.convertHdrKeep,
                        v -> {
                            state.convertHdrKeep = true;
                            rebuild.run();
                        }));
                    hdrRow.addView(Ui.chip(a, a.palette,
                        "Standard colour",
                        !state.convertHdrKeep,
                        v -> {
                            state.convertHdrKeep = false;
                            rebuild.run();
                        }));
                    col.addView(flowOf(a, hdrRow));
                    col.addView(Ui.spacer(a, 8));
                }
                col.addView(Ui.sectionLabel(a, a.palette, "Quality"));
                LinearLayout qualityRow = Ui.row(a);
                for (String q : new String[]{"Original", "High",
                        "Balanced", "Smallest"}) {
                    qualityRow.addView(Ui.chip(a, a.palette, q,
                        q.equals(state.convertQuality)
                            && state.convertBitrateKbps == 0,
                        v -> {
                            state.convertQuality = q;
                            state.convertBitrateKbps = 0;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, qualityRow));
                int autoKbps = convertSpec(a, info, state)
                    .videoBitrate / 1000;
                TextView bitrateLabel = Ui.sectionLabel(a, a.palette,
                    state.convertBitrateKbps > 0
                        ? "Bitrate " + state.convertBitrateKbps
                            + " kbps"
                        : "Bitrate auto · about " + autoKbps
                            + " kbps");
                col.addView(bitrateLabel);
                int bitrateCeiling = Math.max(20000,
                    Math.min(60000, autoKbps * 2));
                col.addView(sliderRange(a, 500,
                    state.convertBitrateKbps > 0
                        ? state.convertBitrateKbps
                        : Math.max(500,
                            Math.min(bitrateCeiling, autoKbps)),
                    bitrateCeiling, Ui.ACCENT,
                    value -> {
                        state.convertBitrateKbps =
                            Math.round(value / 100f) * 100;
                        rebuild.run();
                    },
                    value -> bitrateLabel.setText("BITRATE "
                        + (Math.round(value / 100f) * 100)
                        + " KBPS")));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Resolution"));
                LinearLayout resRow = Ui.row(a);
                resRow.addView(Ui.chip(a, a.palette,
                    "Original " + Logic.resizeExactLabel(info.width,
                        info.height),
                    state.convertHeight == 0,
                    v -> { state.convertHeight = 0; rebuild.run(); }));
                for (int h : new int[]{2160, 1440, 1080, 720, 480, 360}) {
                    if (h >= Logic.shortSide(info.width,
                            info.height)) {
                        continue;
                    }
                    int[] size = Logic.encodeSize(info.width,
                        info.height, h);
                    resRow.addView(Ui.chip(a, a.palette,
                        h + "p " + Logic.resizeExactLabel(size[0],
                            size[1]),
                        state.convertHeight == h,
                        v -> {
                            state.convertHeight = h;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, resRow));
                col.addView(Ui.spacer(a, 12));
                // Estimate + plain warning, before starting.
                Engine.JobSpec planSpec =
                    convertSpec(a, info, state);
                long estimate = planSpec.expectedOutputBytes;
                col.addView(Ui.text(a, remuxReady
                    ? "Copy, no quality loss: same codec, "
                        + "original size and quality, sound "
                        + "copied too. About "
                        + Logic.formatBytes(estimate)
                        + ", estimate only, and fast."
                    : "This will re-encode to "
                        + Logic.codecTargetName(
                            state.convertCodec)
                        + ". About "
                        + Logic.formatBytes(estimate)
                        + " and "
                        + Logic.encodeTimeLabel(Logic
                            .estimateEncodeSeconds(
                                info.durationMs, info.width,
                                info.height, info.fps,
                                state.convertCodec))
                        + ", estimate only. Copy needs the "
                        + "same codec, original size, Original "
                        + "quality and AAC sound.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    Logic.codecPlanWarning(state.convertCodec,
                        remuxReady, info.hdr,
                        state.convertHdrKeep, codecReq.tenBit(),
                        info.audioCodec, info.audioTracks,
                        info.subtitleTracks),
                    12.5f, a.palette.muted, false));
                if (!remuxReady && estimate > info.sizeBytes
                        && info.sizeBytes > 0) {
                    col.addView(Ui.spacer(a, 8));
                    col.addView(Ui.text(a,
                        "This may be bigger than the original. "
                            + "Smaller quality or resolution "
                            + "keeps it smaller.",
                        12.5f, a.palette.muted, false));
                }
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    "Saves to " + a.prefs.saveFolder()
                        + "/ZyroCompress · MP4. Original file "
                        + "will not be changed.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                TextView convertMore = Ui.tonalButton(a, a.palette,
                    "Convert more videos (batch queue)", v -> {
                        a.pickVideos(uris -> {
                            int queued = 0;
                            for (Uri uri : uris) {
                                Store.VideoInfo other =
                                    Store.videoInfo(a, uri);
                                if (other == null
                                        || other.durationMs <= 0) {
                                    continue;
                                }
                                String name = a.buildOutputName(
                                    other, "Convert", "mp4", 0,
                                    a.prefs.audioKbps(), false,
                                    state.convertCodec == 1,
                                    other.height, 0);
                                if (state.convertCodec == 2) {
                                    name = name.replace(
                                        "H264", "AV1");
                                }
                                a.executeJob(
                                    convertSpec(a, other, state),
                                    other, "Convert", name, null,
                                    false,
                                    new MainActivity.JobCallback() {
                                        @Override public void onDone(
                                                MainActivity.ResultData
                                                    data) {
                                            a.toast("Converted "
                                                + data.title);
                                        }
                                        @Override public void onError(
                                                String msg) {
                                            a.toast(msg);
                                        }
                                    });
                                queued++;
                            }
                            a.toast(queued == 0
                                ? "No readable videos selected."
                                : queued + " videos added to the "
                                    + "convert queue.");
                            rebuild.run();
                        });
                    });
                convertMore.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                col.addView(convertMore);
                break;
            }
            default: break;
        }

        col.addView(Ui.spacer(a, 24));
        LinearLayout actionArea = Ui.column(a);
        col.addView(actionArea);
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13, Ui.ERROR, true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                actionArea.addView(jobStrip(a, rebuild));
                actionArea.addView(Ui.spacer(a, 12));
            }
            {
                String label;
                switch (toolName) {
                    case "Trim": label = state.cutRanges.size() > 1
                        ? "Save " + state.cutRanges.size() + " clips"
                        : "Save clip"; break;
                    case "Resize": label = "Resize to " + Logic.resizeExactLabel(state.resizeWidth, state.resizeExactHeight); break;
                    case "Speed": label = state.speedRamp
                        ? "Save part at "
                            + Logic.speedLabel(state.speed)
                        : "Save at "
                            + Logic.speedLabel(state.speed)
                            + " speed"; break;
                    case "Extract Audio": label = "Extract audio"; break;
                    case "Convert": label =
                        codecRequest(a, info, state).remux()
                            ? "Copy · no quality loss"
                            : "Convert to " + Logic
                                .codecTargetName(
                                    state.convertCodec);
                        break;
                    default: label = "Convert video";
                }
                actionArea.addView(Ui.primaryButton(a,
                    a.jobRunning ? "Queue: " + label : label, v -> {
                    if ("Resize".equals(toolName)) {
                        String resizeErr = resizeRequest(a, info,
                            state).error();
                        if (resizeErr != null) {
                            a.toast(resizeErr);
                            return;
                        }
                    }
                    if ("Speed".equals(toolName)) {
                        String speedErr =
                            new VideoSpeedEngine.Request(info,
                                state.speed, state.speedRamp,
                                (long) (state.speedPartStartSec
                                    * 1000),
                                (long) (state.speedPartEndSec
                                    * 1000),
                                state.speedMute, null).error();
                        if (speedErr != null) {
                            a.toast(speedErr);
                            return;
                        }
                    }
                    if ("Trim".equals(toolName)) {
                        // Step 06: one pass, each range its own
                        // queued job, verified output + history.
                        long[][] ranges = state.cutRanges.isEmpty()
                            ? new long[][]{{
                                (long) (state.trimStartSec * 1000),
                                (long) (state.trimEndSec * 1000)}}
                            : state.cutRanges.toArray(
                                new long[0][]);
                        String rangeErr = Logic.cutRangesError(
                            ranges, info.durationMs);
                        if (rangeErr != null) {
                            a.toast(rangeErr);
                            return;
                        }
                        VideoCutEngine cutEngine =
                            new VideoCutEngine(a, a.engine);
                        int mode = state.losslessTrim
                            ? VideoCutEngine.MODE_FAST
                            : VideoCutEngine.MODE_EXACT;
                        final int total = ranges.length;
                        final int[] settled = {0};
                        final int[] saved = {0};
                        final MainActivity.ResultData[] last =
                            {null};
                        for (int i = 0; i < total; i++) {
                            final int index = i;
                            Engine.JobSpec cutSpec =
                                cutEngine.specFor(info,
                                    ranges[i][0], ranges[i][1],
                                    mode);
                            String cutName = a.buildOutputName(
                                info,
                                total > 1
                                    ? "Video_Cutter_part"
                                        + (index + 1)
                                    : "Video_Cutter",
                                "mp4", 0, state.audioKbps, false,
                                cutSpec.h265, info.height, 0);
                            // buildOutputName ignores preset, so
                            // label cuts honestly and keep every
                            // part name unique for the queue guard.
                            cutName = cutName.replace(
                                "_compressed.mp4",
                                total > 1
                                    ? "_cut_part" + (index + 1)
                                        + ".mp4"
                                    : "_cut.mp4");
                            a.executeJob(cutSpec, info, toolName,
                                cutName, null, false,
                                new MainActivity.JobCallback() {
                                    @Override public void onDone(
                                            MainActivity.ResultData
                                                data) {
                                        settled[0]++;
                                        saved[0]++;
                                        last[0] = data;
                                        if (settled[0] >= total) {
                                            if (total > 1
                                                    && last[0] != null) {
                                                last[0].note =
                                                    saved[0] + " of "
                                                    + total
                                                    + " clips saved "
                                                    + "and verified. "
                                                    + (last[0].note
                                                        == null ? ""
                                                        : last[0]
                                                            .note);
                                            }
                                            result(a, last[0]);
                                        } else {
                                            rebuild.run();
                                        }
                                    }
                                    @Override public void onError(
                                            String msg) {
                                        settled[0]++;
                                        if (settled[0] >= total) {
                                            if (last[0] != null) {
                                                last[0].note =
                                                    saved[0] + " of "
                                                    + total
                                                    + " clips saved "
                                                    + "and verified. "
                                                    + "One clip "
                                                    + "failed: "
                                                    + msg + " "
                                                    + (last[0].note
                                                        == null ? ""
                                                        : last[0]
                                                            .note);
                                                result(a, last[0]);
                                            } else {
                                                rebuild.run();
                                            }
                                        } else {
                                            rebuild.run();
                                        }
                                    }
                                });
                        }
                        rebuild.run();
                        return;
                    }
                    if ("Convert".equals(toolName)) {
                        String codecErr = codecRequest(
                            a, info, state).error();
                        if (codecErr != null) {
                            a.toast(codecErr);
                            return;
                        }
                    }
                    if ("Extract Audio".equals(toolName)) {
                        if (state.extractTracks != null
                                && state.extractTracks
                                    .isEmpty()) {
                            a.toast(Logic
                                .extractNoAudioMessage());
                            return;
                        }
                        if (!extractFormatAvailable(
                                state.extractFormat)) {
                            a.toast(extractUnavailableReason(
                                state.extractFormat)
                                + ". Choose another "
                                + "format.");
                            return;
                        }
                    }
                    boolean audio = "Extract Audio".equals(toolName);
                    String outName = audio
                        ? Logic.extractCleanName(
                            state.extractName, info.name)
                            + "." + Logic.extractExtension(
                                state.extractFormat)
                        : a.buildOutputName(info,
                        toolName.replace(' ', '_'),
                        "mp4", 0,
                        state.audioKbps, false,
                        "Convert".equals(toolName)
                            ? state.convertCodec == 1
                            : a.prefs.h265(),
                        info.height, 0);
                    if ("Convert".equals(toolName)
                            && state.convertCodec == 2) {
                        outName = outName.replace("H264", "AV1");
                    }
                    if ("Resize".equals(toolName)) {
                        outName = outName.replace(
                            "_compressed.mp4",
                            "_" + state.resizeWidth + "x"
                                + state.resizeExactHeight
                                + ".mp4");
                    }
                    if ("Speed".equals(toolName)) {
                        // Speed in the name: 0.5x and 2x of
                        // the same file are different jobs.
                        outName = outName.replace(
                            "_compressed.mp4",
                            Logic.speedOutputSuffix(state.speed,
                                state.speedRamp));
                    }
                    int baseBitrate = Logic.suggestedBitrate(
                        Logic.shortSide(info.width, info.height) > 0
                            ? Logic.shortSide(info.width, info.height)
                            : 1080, 30,
                        a.prefs.h265(), "Balanced");
                    Engine.JobSpec spec = new Engine.JobSpec();
                    spec.input = info.uri;
                    spec.audioBitrate = a.prefs.audioKbps() * 1000;
                    spec.h265 = a.prefs.h265();
                    spec.volumePercent = 100;
                    spec.mute = false && !audio;
                    spec.sourceWidth = info.width;
                    spec.sourceHeight = info.height;
                    switch (toolName) {
                        case "Trim":
                            spec.videoBitrate = baseBitrate;
                            spec.trimStartMs =
                                (long) (state.trimStartSec * 1000);
                            spec.trimEndMs =
                                (long) (state.trimEndSec * 1000);
                            spec.losslessTrim = state.losslessTrim;
                            break;
                        case "Resize":
                            spec = VideoResizeEngine.specFor(
                                resizeRequest(a, info, state));
                            break;
                        case "Speed": {
                            // Step 08 own engine spec: segments,
                            // mute, source quality, estimate
                            // for the free-space gate, note.
                            VideoSpeedEngine.Request req =
                                new VideoSpeedEngine.Request(
                                    info, state.speed,
                                    state.speedRamp,
                                    (long) (state
                                        .speedPartStartSec
                                        * 1000),
                                    (long) (state
                                        .speedPartEndSec
                                        * 1000),
                                    state.speedMute, null);
                            spec = VideoSpeedEngine.specFor(req,
                                Engine.hasH265Encoder());
                            spec.resultNote =
                                VideoSpeedEngine.resultNote(req);
                            break;
                        }
                        case "Extract Audio": {
                            // Step 11: own AudioExtractEngine
                            // spec, estimate feeds the
                            // free-space gate.
                            AudioExtractEngine.Track chosen =
                                extractChosenTrack(state);
                            spec.removeVideo = true;
                            spec.audioBitrate =
                                state.audioKbps * 1000;
                            long[] trim =
                                Logic.extractClampTrim(
                                    (long) (state
                                        .audioTrimStartSec
                                        * 1000),
                                    (long) (state
                                        .audioTrimEndSec
                                        * 1000),
                                    info.durationMs);
                            spec.trimStartMs = trim[0];
                            spec.trimEndMs = trim[1];
                            spec.audioCopy = state.audioCopy
                                && Logic.extractCopyPossible(
                                    state.extractFormat,
                                    chosen == null
                                        ? info.audioCodec
                                        : chosen.mime);
                            spec.extractFormat =
                                state.extractFormat;
                            spec.extractTrack =
                                state.extractTrack;
                            spec.extractTitle =
                                state.extractTitle;
                            spec.extractArtist =
                                state.extractArtist;
                            spec.expectedOutputBytes =
                                extractEstimate(info, state);
                            spec.mute = false;
                            spec.volumePercent = 100;
                            spec.speed = 1f;
                            break;
                        }
                        case "Convert":
                            spec = convertSpec(a, info, state);
                            break;
                        default: break;
                    }
                    a.executeJob(spec, info, toolName, outName, null, audio,
                        new MainActivity.JobCallback() {
                            @Override public void onDone(
                                    MainActivity.ResultData data) {
                                result(a, data);
                            }
                            @Override public void onError(String msg) {
                                rebuild.run();
                            }
                        });
                    rebuild.run();
                }));
            }
        };
        renderAction.run();

        android.widget.ScrollView toolScroll = a.scroll(col);
        page.addView(toolScroll);
        if ("Resize".equals(toolName)) {
            if (retainedResizeScrollY > 0) {
                toolScroll.post(() -> toolScroll.scrollTo(
                    0, retainedResizeScrollY));
            }
            toolScroll.setOnScrollChangeListener(
                (v, x, y, ox, oy) ->
                    retainedResizeScrollY = y);
        }
        if ("Extract Audio".equals(toolName)) {
            retainedExtractUri = info.uri == null ? null
                : info.uri.toString();
            retainedExtractFormat = state.extractFormat;
            retainedExtractTrack = state.extractTrack;
            retainedExtractKbps = state.audioKbps;
            retainedExtractCopy = state.audioCopy;
            retainedExtractStartSec =
                state.audioTrimStartSec;
            retainedExtractEndSec = state.audioTrimEndSec;
            retainedExtractName = state.extractName;
            retainedExtractTitle = state.extractTitle;
            retainedExtractArtist = state.extractArtist;
            if (retainedExtractScrollY > 0) {
                toolScroll.post(() -> toolScroll.scrollTo(
                    0, retainedExtractScrollY));
            }
            toolScroll.setOnScrollChangeListener(
                (v, x, y, ox, oy) ->
                    retainedExtractScrollY = y);
        }
        if ("Convert".equals(toolName)) {
            retainedCodecUri = info.uri == null ? null
                : info.uri.toString();
            retainedCodec = state.convertCodec;
            retainedCodecQuality = state.convertQuality;
            retainedCodecBitrateKbps =
                state.convertBitrateKbps;
            retainedCodecHeight = state.convertHeight;
            retainedCodecHdrKeep = state.convertHdrKeep;
            if (retainedCodecScrollY > 0) {
                toolScroll.post(() -> toolScroll.scrollTo(
                    0, retainedCodecScrollY));
            }
            toolScroll.setOnScrollChangeListener(
                (v, x, y, ox, oy) ->
                    retainedCodecScrollY = y);
        }
        a.enterSubScreen("Tool:" + toolName + ":" + info.uri, rebuild);
        a.setScreen(page);
    }

    // ------------------------------------------------------------ Audio Tools

    /**
     * Dedicated Audio Tools hub: only audio tools live here.
     * Extract Audio keeps its existing video-input flow; every
     * other tile picks an audio file and opens its audio setup.
     */
    static final class AudioToolState {
        int kbps = 96;
        float trimStartSec = 0f;
        float trimEndSec = -1f;
        int volume = 150;
        boolean copy = false;
    }

    static void audioTool(MainActivity a, Store.VideoInfo info,
                          String toolName) {
        audioTool(a, info, toolName, 0);
    }

    /** Step 30: Trim Audio seeded at the player position
     *  (Cut from here); other tools ignore the seed. */
    static void audioTool(MainActivity a, Store.VideoInfo info,
                          String toolName, long seedStartMs) {
        // v1.12.3 checker P0: Home/Compress pass "Compress Audio",
        // the screen logic keys on "Compress". Normalise once so
        // chips, estimate and button label are the compress ones.
        if ("Compress Audio".equals(toolName)
                || "Compress".equals(toolName)) {
            // Step 16: Compress Audio has its own screen
            // + engine; the generic bitrate chips retire
            // into its More control section.
            List<Uri> seeded = new ArrayList<>();
            seeded.add(info.uri);
            AudioCompressScreen.show(a, seeded,
                seedStartMs);
            return;
        }
        if ("Trim Audio".equals(toolName)) {
            // Step 12: Audio Cutter has its own screen +
            // engine; the shared slider trim is retired.
            openAudioCutter(a, info, seedStartMs);
            return;
        }
        if ("Convert Audio".equals(toolName)) {
            // Step 14: To M4A has its own screen + engine;
            // the generic M4A-only convert is retired.
            List<Uri> seeded = new ArrayList<>();
            seeded.add(info.uri);
            AudioConvertScreen.show(a, seeded);
            return;
        }
        if ("Audio Speed".equals(toolName)) {
            // Step 15: Audio Speed has its own screen +
            // engine; the generic slider speed is retired.
            AudioSpeedScreen.show(a, info, seedStartMs);
            return;
        }
        if ("Fade".equals(toolName)
                || "Fade in/out".equals(toolName)) {
            // Step 18: Fade has its own screen +
            // FadeEngine; generic sliders retired.
            FadeScreen.show(a, info, seedStartMs);
            return;
        }
        if ("Volume".equals(toolName)) {
            // Step 17: Volume has its own screen +
            // LoudnessEngine; the generic slider volume
            // with hard clipping is retired.
            VolumeScreen.show(a, info, seedStartMs);
            return;
        }
        AudioToolState state = new AudioToolState();
        int capKbps = Engine.maxAacBitrate() / 1000;
        int sourceKbps = info.bitrate > 0 ? info.bitrate / 1000 : 0;
        int sourceish = Logic.snapAudioKbps(sourceKbps > 0
            ? sourceKbps : 192, capKbps);
        state.trimEndSec = info.durationMs / 1000f;
        if (seedStartMs > 0 && info.durationMs > 0
                && "Trim Audio".equals(toolName)) {
            state.trimStartSec = Math.min(
                seedStartMs / 1000f,
                Math.max(0f,
                    info.durationMs / 1000f - 0.5f));
        }
        switch (toolName) {
            case "Compress":
                state.kbps = Logic.defaultAudioCompressKbps(
                    sourceKbps, capKbps);
                break;
            case "Convert Audio":
                state.kbps = sourceKbps > 0
                    ? sourceish
                    : Logic.snapAudioKbps(192, capKbps);
                state.copy = Logic.audioCopyPossible(info.audioCodec);
                break;
            case "Trim Audio":
                state.kbps = sourceish;
                state.copy = Logic.audioCopyPossible(info.audioCodec);
                break;
            default:
                state.kbps = sourceish;
                break;
        }
        renderAudioTool(a, info, toolName, state);
    }

    static void renderAudioTool(MainActivity a, Store.VideoInfo info,
                                String toolName,
                                AudioToolState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(toolName, () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        // v1.14.13: tool name once, in the header only.
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 20));
        Runnable rebuild = () -> {
            a.markRefresh();
            renderAudioTool(a, info, toolName, state);
        };
        float durSec = Math.max(1f, info.durationMs / 1000f);
        int capKbps = Engine.maxAacBitrate() / 1000;
        int sourceKbps = info.bitrate > 0 ? info.bitrate / 1000 : 0;
        String sourceLine = Logic.audioCodecLabel(info.audioCodec)
            + (sourceKbps > 0
                ? " · about " + sourceKbps + " kbps" : "")
            + " · " + Logic.formatBytes(info.sizeBytes)
            + " · " + Logic.formatDuration(info.durationMs);
        col.addView(Ui.text(a, "Source: " + sourceLine,
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 14));

        switch (toolName) {
            case "Compress": {
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Audio bitrate"));
                LinearLayout row = Ui.row(a);
                for (int kb : Logic.audioCompressChipsKbps(capKbps)) {
                    row.addView(Ui.chip(a, a.palette, kb + "k",
                        state.kbps == kb,
                        v -> { state.kbps = kb; rebuild.run(); }));
                }
                col.addView(flowOf(a, row));
                long estimate = Logic.audioEstimateBytes(
                    state.kbps, info.durationMs, 1f);
                boolean alreadySmall = Logic.audioAlreadySmall(
                    sourceKbps, state.kbps);
                col.addView(Ui.text(a, alreadySmall
                    ? "This file is already at or below "
                        + state.kbps + "k, so it cannot honestly "
                        + "shrink at this quality. Choose a lower "
                        + "bitrate to make it smaller."
                    : "About " + Logic.formatBytes(estimate)
                        + " at " + state.kbps + "k, measured after "
                        + "encoding. If the real file is not "
                        + "smaller, it retries lower on its own. "
                        + "Lower bitrate means smaller file and "
                        + "softer sound.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Trim Audio": {
                TextView startLabel = Ui.sectionLabel(a, a.palette,
                    "Trim start " + Logic.formatDuration(
                        (long) (state.trimStartSec * 1000)));
                col.addView(startLabel);
                SeekBar trimStartBar = slider(a, state.trimStartSec,
                    Math.max(0.1f, durSec - 0.1f), Ui.ACCENT,
                    value -> {
                        state.trimStartSec = Math.min(value,
                            state.trimEndSec - 0.1f);
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.seekToMs(
                                (long) (state.trimStartSec * 1000));
                        }
                        rebuild.run();
                    },
                    value -> startLabel.setText("TRIM START "
                        + Logic.formatDuration(
                            (long) (value * 1000))));
                trimStartBar.setContentDescription("Trim start");
                col.addView(trimStartBar);
                TextView endLabel = Ui.sectionLabel(a, a.palette,
                    "Trim end " + Logic.formatDuration(
                        (long) (state.trimEndSec * 1000)));
                col.addView(endLabel);
                SeekBar trimEndBar = slider(a, state.trimEndSec,
                    Math.max(0.1f, durSec), Ui.ACCENT,
                    value -> {
                        state.trimEndSec = Math.max(value,
                            state.trimStartSec + 0.1f);
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.seekToMs(
                                (long) (state.trimEndSec * 1000));
                        }
                        rebuild.run();
                    },
                    value -> endLabel.setText("TRIM END "
                        + Logic.formatDuration(
                            (long) (value * 1000))));
                trimEndBar.setContentDescription("Trim end");
                col.addView(trimEndBar);
                LinearLayout timeRow = Ui.row(a);
                EditText startField = timeField(a, "Start",
                    Logic.timeInputText(
                        (long) (state.trimStartSec * 1000)));
                EditText endField = timeField(a, "End",
                    Logic.timeInputText(
                        (long) (state.trimEndSec * 1000)));
                startField.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        0, Ui.dp(a, 54), 1f));
                endField.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        0, Ui.dp(a, 54), 1f));
                timeRow.addView(startField);
                timeRow.addView(Ui.hSpacer(a, 12));
                timeRow.addView(endField);
                col.addView(timeRow);
                col.addView(Ui.spacer(a, 12));
                LinearLayout trimActions = Ui.row(a);
                boolean looping = a.cachedPlayer != null
                    && a.cachedPlayer.rangeActive()
                    && a.cachedPlayer.isPlayingNow();
                TextView playSel = Ui.primaryButton(a,
                    looping ? "Pause selection" : "Play selection",
                    v -> {
                        if (a.cachedPlayer == null) return;
                        if (a.cachedPlayer.rangeActive()
                                && a.cachedPlayer.isPlayingNow()) {
                            a.cachedPlayer.pauseNow();
                        } else {
                            a.cachedPlayer.playRange(
                                (long) (state.trimStartSec * 1000),
                                (long) (state.trimEndSec * 1000));
                        }
                        rebuild.run();
                    });
                playSel.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(playSel);
                trimActions.addView(Ui.hSpacer(a, 12));
                TextView setTimes = Ui.tonalButton(a, a.palette,
                    "Set times", v -> {
                        long startMs = Logic.parseTimeInput(
                            startField.getText().toString());
                        long endMs = Logic.parseTimeInput(
                            endField.getText().toString());
                        if (startMs < 0 || endMs < 0) {
                            a.toast("Type times like 0:12 and 1:05.");
                            return;
                        }
                        long[] clamped = Logic.clampTrim(startMs,
                            endMs, info.durationMs);
                        state.trimStartSec = clamped[0] / 1000f;
                        state.trimEndSec = clamped[1] / 1000f;
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.seekToMs(clamped[0]);
                        }
                        rebuild.run();
                    });
                setTimes.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(setTimes);
                col.addView(trimActions);
                col.addView(Ui.spacer(a, 14));
                addAudioModeChips(a, col, info, state, rebuild,
                    capKbps);
                long clipMs = (long) ((state.trimEndSec
                    - state.trimStartSec) * 1000);
                col.addView(Ui.text(a,
                    "Clip length " + Logic.formatDuration(clipMs)
                        + " of " + Logic.formatDuration(
                            info.durationMs)
                        + (state.copy ? "."
                            : ". About " + Logic.formatBytes(
                                Logic.audioEstimateBytes(
                                    state.kbps, clipMs, 1f))
                                + " at " + state.kbps + "k."),
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Convert Audio": {
                col.addView(Ui.text(a, Logic.CONVERT_AUDIO_NOTE,
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Convert to"));
                col.addView(Ui.text(a,
                    Logic.audioCodecLabel(info.audioCodec)
                        + " to M4A AAC",
                    15, a.palette.text, true));
                col.addView(Ui.spacer(a, 12));
                addAudioModeChips(a, col, info, state, rebuild,
                    capKbps);
                if (!state.copy) {
                    col.addView(Ui.text(a,
                        "About " + Logic.formatBytes(
                            Logic.audioEstimateBytes(state.kbps,
                                info.durationMs, 1f))
                            + " at " + state.kbps
                            + "k, measured after encoding.",
                        12.5f, a.palette.muted, false));
                }
                break;
            }
            case "Volume": {
                TextView volumeLabel = Ui.sectionLabel(a, a.palette,
                    Logic.volumeLabel(state.volume));
                col.addView(volumeLabel);
                SeekBar volumeBar = sliderRange(a, 10,
                    state.volume, 200, Ui.ACCENT,
                    value -> {
                        state.volume = Logic.clampVolumePercent(
                            Math.round(value));
                        rebuild.run();
                    },
                    value -> volumeLabel.setText(
                        Logic.volumeLabel(
                            Math.round(value)).toUpperCase(
                                java.util.Locale.US)));
                volumeBar.setContentDescription("Volume percent");
                col.addView(volumeBar);
                LinearLayout row = Ui.row(a);
                for (int vol : new int[]{50, 100, 150, 200}) {
                    row.addView(Ui.chip(a, a.palette, vol + "%",
                        state.volume == vol,
                        v -> { state.volume = vol; rebuild.run(); }));
                }
                col.addView(flowOf(a, row));
                col.addView(Ui.text(a,
                    state.volume > 100
                        ? "Louder than the original. Very loud "
                            + "parts can clip and sound harsh, "
                            + "especially at 200%."
                        : "The saved file plays at "
                            + state.volume + "% of the original "
                            + "volume. The original file is not "
                            + "changed.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                addAudioBitrateChips(a, col, state, rebuild,
                    capKbps);
                col.addView(Ui.text(a,
                    "About " + Logic.formatBytes(
                        Logic.audioEstimateBytes(state.kbps,
                            info.durationMs, 1f))
                        + " at " + state.kbps + "k.",
                    12.5f, a.palette.muted, false));
                break;
            }
            default: break;
        }

        col.addView(Ui.spacer(a, 24));
        LinearLayout actionArea = Ui.column(a);
        col.addView(actionArea);
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13,
                    Ui.accentText(a.palette), true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                actionArea.addView(jobStrip(a, rebuild));
                actionArea.addView(Ui.spacer(a, 12));
            }
            String label;
            switch (toolName) {
                case "Compress":
                    label = "Compress audio"; break;
                case "Trim Audio":
                    label = "Save trimmed audio"; break;
                case "Convert Audio":
                    label = "Convert to M4A"; break;
                default:
                    label = "Save at " + state.volume + "% volume";
                    break;
            }
            actionArea.addView(Ui.primaryButton(a,
                a.jobRunning ? "Queue: " + label : label, v -> {
                Engine.JobSpec spec = new Engine.JobSpec();
                spec.input = info.uri;
                spec.removeVideo = true;
                spec.mute = false;
                spec.videoBitrate = 0;
                spec.audioBitrate = state.kbps * 1000;
                spec.volumePercent = 100;
                spec.speed = 1f;
                switch (toolName) {
                    case "Compress":
                        spec.neverBigger = true;
                        break;
                    case "Trim Audio":
                        spec.trimStartMs =
                            (long) (state.trimStartSec * 1000);
                        spec.trimEndMs =
                            (long) (state.trimEndSec * 1000);
                        spec.audioCopy = state.copy
                            && Logic.audioCopyPossible(
                                info.audioCodec);
                        break;
                    case "Convert Audio":
                        spec.audioCopy = state.copy
                            && Logic.audioCopyPossible(
                                info.audioCodec);
                        break;
                    case "Volume":
                        spec.volumePercent =
                            Logic.clampVolumePercent(state.volume);
                        break;
                    default: break;
                }
                String outName = a.buildOutputName(info,
                    toolName.replace(' ', '_'), "m4a", 0,
                    state.copy ? sourceKbps : state.kbps,
                    false, false, 0, 0);
                a.executeJob(spec, info, toolName, outName, null,
                    true, new MainActivity.JobCallback() {
                        @Override public void onDone(
                                MainActivity.ResultData data) {
                            result(a, data);
                        }
                        @Override public void onError(String msg) {
                            rebuild.run();
                        }
                    });
                rebuild.run();
            }));
            actionArea.addView(Ui.spacer(a, 10));
            TextView foot = Ui.text(a,
                "Original file will not be changed.",
                11.5f, a.palette.muted, false);
            foot.setGravity(Gravity.CENTER);
            actionArea.addView(foot);
        };
        renderAction.run();
        page.addView(a.scroll(col));
        a.enterSubScreen("AudioTool:" + toolName + ":" + info.uri, rebuild);
        a.setScreen(page);
    }

    /** Fast-copy versus exact re-encode choice for Trim and
     *  Convert. Copy is offered only for AAC sources, and the
     *  bitrate chips appear only when they truly apply. */
    static void addAudioModeChips(MainActivity a, LinearLayout col,
                                  Store.VideoInfo info,
                                  AudioToolState state,
                                  Runnable rebuild, int capKbps) {
        if (Logic.audioCopyPossible(info.audioCodec)) {
            col.addView(Ui.sectionLabel(a, a.palette, "Mode"));
            LinearLayout modeRow = Ui.row(a);
            modeRow.addView(Ui.chip(a, a.palette,
                "Fast copy (AAC)", state.copy,
                v -> { state.copy = true; rebuild.run(); }));
            modeRow.addView(Ui.chip(a, a.palette,
                "Re-encode exact", !state.copy,
                v -> { state.copy = false; rebuild.run(); }));
            col.addView(flowOf(a, modeRow));
            col.addView(Ui.text(a, state.copy
                ? "Audio is copied without re-encoding, so quality "
                    + "and bitrate stay exactly as the source. "
                    + "Trim start snaps to the nearest audio frame."
                : "Re-encodes at the exact times and chosen "
                    + "bitrate.",
                12, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
        } else {
            state.copy = false;
        }
        if (!state.copy) {
            col.addView(Ui.sectionLabel(a, a.palette,
                "Audio bitrate"));
            LinearLayout row = Ui.row(a);
            for (int kb : Logic.audioCompressChipsKbps(capKbps)) {
                row.addView(Ui.chip(a, a.palette, kb + "k",
                    state.kbps == kb,
                    v -> { state.kbps = kb; rebuild.run(); }));
            }
            col.addView(flowOf(a, row));
        }
    }

    /** Bitrate choice shown wherever re-encoding happens, so
     *  Speed and Volume never change quality silently. */
    static void addAudioBitrateChips(MainActivity a,
                                     LinearLayout col,
                                     AudioToolState state,
                                     Runnable rebuild,
                                     int capKbps) {
        col.addView(Ui.sectionLabel(a, a.palette, "Audio bitrate"));
        LinearLayout row = Ui.row(a);
        for (int kb : Logic.audioCompressChipsKbps(capKbps)) {
            row.addView(Ui.chip(a, a.palette, kb + "k",
                state.kbps == kb,
                v -> { state.kbps = kb; rebuild.run(); }));
        }
        col.addView(flowOf(a, row));
    }

    /** Manual m:ss time field, glass style, digits and colon. */
    static EditText timeField(MainActivity a, String label,
                              String value) {
        EditText field = new EditText(a);
        field.setText(value);
        field.setHint(label + " m:ss");
        field.setContentDescription(label + " time");
        field.setSingleLine(true);
        field.setGravity(Gravity.CENTER);
        field.setTextColor(a.palette.text);
        field.setHintTextColor(a.palette.muted);
        field.setTextSize(15);
        field.setBackground(Ui.glass(a, a.palette, 16));
        field.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setKeyListener(android.text.method.DigitsKeyListener
            .getInstance("0123456789:."));
        return field;
    }

    interface TrimDragListener {
        void onDrag(long startMs, long endMs, boolean released,
                    int handle);
    }

    /** Draggable start and end handles over the filmstrip. */
    static final class TrimOverlayView extends View {
        private final MainActivity activity;
        private float startFraction;
        private float endFraction;
        private TrimDragListener listener;
        private int activeHandle = -1;
        private final android.graphics.Paint scrim =
            new android.graphics.Paint();
        private final android.graphics.Paint border =
            new android.graphics.Paint();
        private final android.graphics.Paint handle =
            new android.graphics.Paint();
        private final android.graphics.Paint grip =
            new android.graphics.Paint();

        TrimOverlayView(MainActivity a, float startFraction,
                        float endFraction, TrimDragListener listener) {
            super(a);
            this.activity = a;
            this.startFraction = startFraction;
            this.endFraction = endFraction;
            this.listener = listener;
            scrim.setColor(0x8C14161A);
            border.setColor(Ui.ACCENT);
            border.setStyle(android.graphics.Paint.Style.STROKE);
            border.setStrokeWidth(Ui.dp(a, 2));
            border.setAntiAlias(true);
            handle.setAntiAlias(true);
            grip.setColor(Color.WHITE);
            grip.setStrokeWidth(Ui.dp(a, 2));
            grip.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            grip.setAntiAlias(true);
            setContentDescription("Trim handles");
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0) return;
            float left = startFraction * w;
            float right = endFraction * w;
            canvas.drawRect(0, 0, left, h, scrim);
            canvas.drawRect(right, 0, w, h, scrim);
            canvas.drawRect(left, Ui.dp(activity, 1), right,
                h - Ui.dp(activity, 1), border);
            drawHandle(canvas, left, h, Ui.ACCENT);
            drawHandle(canvas, right, h, Ui.ACCENT);
        }

        private void drawHandle(android.graphics.Canvas canvas,
                                float x, float h, int color) {
            float hw = Ui.dp(activity, 28);
            float hx = Math.max(0, Math.min(getWidth() - hw, x - hw / 2f));
            handle.setColor(color);
            canvas.drawRoundRect(hx, 0, hx + hw, h,
                Ui.dp(activity, 8), Ui.dp(activity, 8), handle);
            float cx = hx + hw / 2f;
            float cy = h / 2f;
            float gl = Ui.dp(activity, 7);
            canvas.drawLine(cx - Ui.dp(activity, 3), cy - gl,
                cx - Ui.dp(activity, 3), cy + gl, grip);
            canvas.drawLine(cx + Ui.dp(activity, 3), cy - gl,
                cx + Ui.dp(activity, 3), cy + gl, grip);
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent e) {
            float fraction = getWidth() <= 0 ? 0
                : Math.max(0f, Math.min(1f, e.getX() / getWidth()));
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    activeHandle = Logic.trimHandleAt(fraction,
                        startFraction, endFraction);
                    if (activeHandle < 0) return false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (activeHandle < 0) return false;
                    float minGap = 0.002f; // real 1s clamp in listener
                    if (activeHandle == 0) {
                        startFraction = Math.min(fraction,
                            endFraction - minGap);
                    } else {
                        endFraction = Math.max(fraction,
                            startFraction + minGap);
                    }
                    invalidate();
                    if (listener != null) {
                        listener.onDrag(
                            Math.round(startFraction * 1000),
                            Math.round(endFraction * 1000), false,
                            activeHandle);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (activeHandle >= 0 && listener != null) {
                        listener.onDrag(
                            Math.round(startFraction * 1000),
                            Math.round(endFraction * 1000), true,
                            activeHandle);
                    }
                    activeHandle = -1;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
    }

    /**
     * Film strip of real frames with draggable trim handles.
     * Dragging seeks the player to that handle; release rebuilds
     * so times, fields and clip length agree.
     */
    static View trimStrip(MainActivity a, Store.VideoInfo info,
                          ToolState state, TextView label,
                          Runnable rebuild) {
        FrameLayout wrap = new FrameLayout(a);
        LinearLayout strip = Ui.row(a);
        strip.setBackground(Ui.glass(a, a.palette, 16));
        strip.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
            Ui.dp(a, 6), Ui.dp(a, 6));
        // Step 06 zoom: frames only for the visible window, so
        // a 2-hour video costs the same as a 10-second one.
        long centreMs = (long) ((state.trimStartSec
            + state.trimEndSec) * 500);
        final long[] window = Logic.cutZoomWindow(info.durationMs,
            centreMs, state.cutZoomLevel);
        int frames = 8;
        long[] frameTimes = Logic.filmstripFrameTimes(
            window[0], window[1], frames);
        for (int i = 0; i < frames; i++) {
            final long atMs = frameTimes[i];
            ImageView frame = new ImageView(a);
            frame.setBackground(Ui.gradient(a, 10));
            frame.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.setClipToOutline(true);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                0, Ui.dp(a, 72), 1f);
            if (i > 0) flp.setMargins(Ui.dp(a, 4), 0, 0, 0);
            frame.setLayoutParams(flp);
            float atSec = atMs / 1000f;
            boolean inside = atSec >= state.trimStartSec
                && atSec <= state.trimEndSec;
            frame.setAlpha(inside ? 1f : 0.35f);
            a.thumbExecutor.execute(() -> {
                android.graphics.Bitmap bmp =
                    Store.frameAt(a, info.uri, atMs, 220);
                if (bmp != null) a.main.post(() -> frame.setImageBitmap(bmp));
            });
            strip.addView(frame);
        }
        wrap.addView(strip, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        long windowSpan = Math.max(1, window[1] - window[0]);
        float startFrac = (state.trimStartSec * 1000f - window[0])
            / windowSpan;
        float endFrac = (state.trimEndSec * 1000f - window[0])
            / windowSpan;
        final long[] lastSeekAt = {0};
        TrimOverlayView overlay = new TrimOverlayView(a,
            Math.max(0f, Math.min(1f, startFrac)),
            Math.max(0f, Math.min(1f, endFrac)),
            (startPermille, endPermille, released, handle) -> {
                // Dragging a handle outside the zoom window
                // keeps the other handle exactly where it was.
                long startMs = startFrac < 0 || startFrac > 1
                    ? (long) (state.trimStartSec * 1000)
                    : window[0] + startPermille * windowSpan / 1000;
                long endMs = endFrac < 0 || endFrac > 1
                    ? (long) (state.trimEndSec * 1000)
                    : window[0] + endPermille * windowSpan / 1000;
                long[] clamped = Logic.clampTrim(startMs, endMs,
                    info.durationMs);
                state.trimStartSec = clamped[0] / 1000f;
                state.trimEndSec = clamped[1] / 1000f;
                label.setText("Start "
                    + Logic.formatDuration(clamped[0]) + " \u00b7 End "
                    + Logic.formatDuration(clamped[1]) + " \u00b7 Clip "
                    + Logic.formatDuration(clamped[1] - clamped[0]));
                long nowMs = android.os.SystemClock.elapsedRealtime();
                if (a.cachedPlayer != null
                        && (released || nowMs - lastSeekAt[0] > 120)) {
                    // Player follows the handle being dragged,
                    // throttled so seeks never queue up.
                    lastSeekAt[0] = nowMs;
                    a.cachedPlayer.seekToMs(
                        handle == 0 ? clamped[0] : clamped[1]);
                }
                if (released) rebuild.run();
            });
        wrap.addView(overlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 84)));
        return wrap;
    }

    interface SliderCallback { void onValue(float value); }

    static SeekBar slider(MainActivity a, float value, float max,
                          int color, SliderCallback cb) {
        return slider(a, value, max, color, cb, null);
    }

    static SeekBar slider(MainActivity a, float value, float max,
                          int color, SliderCallback cb,
                          SliderCallback live) {
        return sliderRange(a, 0f, value, max, color, cb, live);
    }

    /**
     * 48dp slider with a light tick at each detent step, so a
     * value can be felt as well as seen. Tick dedupe in
     * MainActivity keeps it from buzzing continuously.
     */
    static SeekBar sliderRange(MainActivity a, float min, float value,
                               float max, int color,
                               SliderCallback cb,
                               SliderCallback live) {
        SeekBar bar = new SeekBar(a);
        Ui.styleSeekBar(bar, a.palette);
        bar.setMax(1000);
        float span = Math.max(0.001f, max - min);
        bar.setProgress(Math.max(0, Math.min(1000,
            Math.round((value - min) / span * 1000))));
        // v1.14.40: every slider Samsung blue from
        // Ui.styleSeekBar; the old coral colour filter
        // painted the whole track red/orange. The colour
        // parameter stays for call-site compatibility.
        bar.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP)));
        bar.setMinimumHeight(Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP));
        final float[] lastTick = {value};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(
                    SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float current = min + progress / 1000f * span;
                if (Logic.sliderTickDue(lastTick[0], current,
                        span / 40f)) {
                    lastTick[0] = current;
                    a.hapticTick(seekBar);
                }
                if (live != null) live.onValue(current);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                cb.onValue(min + seekBar.getProgress() / 1000f * span);
            }
        });
        return bar;
    }

    // ------------------------------------------------------------ Smart Scan
    // Step 04: LibraryScanEngine (paged, no cap), filters +
    // preserved sorts, summary with labelled saving estimate,
    // sticky Compress selected bar, tap plays in the Video
    // Player and returns to the same scroll/selection.

    static final class ScanState {
        List<LibraryScanEngine.Item> items = new ArrayList<>();
        List<LibraryScanEngine.Item> shownItems =
            new ArrayList<>();
        final java.util.Set<String> selected =
            new java.util.HashSet<>();
        String filter = "All";
        String sort = "Biggest";
        long totalBytes = 0;
        long totalSavingBytes = 0;
        boolean complete = true;
        boolean cancelled = false;
        int unreadable = 0;
        int shownLimit = Logic.SCAN_PAGE_SIZE;
        int scrollY = 0;
        int generation = 0;
        boolean scanning = false;
        LibraryScanEngine engine;
    }

    /** Retained so closing/reopening keeps selection, filter,
     *  sort and scroll; a refresh scan still runs behind it. */
    static ScanState retainedScan;

    static void scan(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Smart Scan", () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        android.widget.ScrollView scrollView = a.scroll(col);
        page.addView(scrollView);
        LinearLayout sticky = Ui.column(a);
        page.addView(sticky);
        a.enterSubScreen("Scan", () -> scan(a));
        a.setScreen(page);

        if (!a.hasScanPermission()) {
            LinearLayout empty = Ui.column(a);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Ui.dp(a, 70), 0, 0);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile2(a, a.palette, "scan", 64));
            empty.addView(iconRow);
            empty.addView(Ui.spacer(a, 18));
            TextView t = Ui.text(a, "Find your largest videos", 18,
                a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            empty.addView(Ui.spacer(a, 8));
            TextView s = Ui.text(a,
                "Zyro Compress needs permission to list videos on this "
                    + "phone so it can show the biggest ones first. "
                    + "Nothing is uploaded.",
                13, a.palette.muted, false);
            s.setGravity(Gravity.CENTER);
            empty.addView(s);
            empty.addView(Ui.spacer(a, 20));
            empty.addView(Ui.primaryButton(a, "Allow video access",
                v -> a.requestScanPermission(() -> {
                    if (a.hasScanPermission()) scan(a);
                    else a.toast("Video access is needed for Smart Scan.");
                })));
            col.addView(empty);
            return;
        }

        ScanState state = retainedScan != null
            ? retainedScan : new ScanState();
        retainedScan = state;
        scrollView.setOnScrollChangeListener(
            (v, x, y, oldX, oldY) -> state.scrollY = y);
        state.scanning = true;
        if (!state.items.isEmpty()) {
            renderScan(a, col, sticky, scrollView, state);
        }
        startScan(a, col, sticky, scrollView, state);
    }

    static void startScan(MainActivity a, LinearLayout col,
            LinearLayout sticky,
            android.widget.ScrollView scrollView,
            ScanState state) {
        boolean firstLoad = state.items.isEmpty();
        final int generation = ++state.generation;
        LibraryScanEngine engine = new LibraryScanEngine(a);
        state.engine = engine;
        TextView progressText = null;
        if (firstLoad) {
            col.removeAllViews();
            ProgressBar spinner = new ProgressBar(a);
            spinner.getIndeterminateDrawable().setColorFilter(
                Ui.ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
            LinearLayout spinRow = Ui.row(a);
            spinRow.setGravity(Gravity.CENTER);
            spinRow.setPadding(0, Ui.dp(a, 70), 0, 0);
            spinRow.addView(spinner);
            col.addView(spinRow);
            progressText = Ui.text(a, "Scanning videos...",
                13, a.palette.muted, false);
            progressText.setGravity(Gravity.CENTER);
            col.addView(Ui.spacer(a, 14));
            col.addView(progressText);
            LinearLayout cancelRow = Ui.row(a);
            cancelRow.setGravity(Gravity.CENTER);
            cancelRow.addView(Ui.tonalButton(a, a.palette,
                "Cancel scan", v -> engine.cancel()));
            col.addView(Ui.spacer(a, 16));
            col.addView(cancelRow);
        }
        final TextView progressRef = progressText;
        engine.setListener(new LibraryScanEngine.Listener() {
            @Override public void onFound(int found) {
                if (progressRef == null) return;
                a.main.post(() -> {
                    if (generation == state.generation) {
                        progressRef.setText("Scanning... "
                            + found + " videos found");
                    }
                });
            }
            @Override public void onStage(String stage) {
                if (progressRef == null) return;
                a.main.post(() -> {
                    if (generation == state.generation) {
                        progressRef.setText(stage + "...");
                    }
                });
            }
        });
        a.scanExecutor.execute(() -> {
            LibraryScanEngine.Result result = engine.run(
                new LibraryScanEngine.Request(a.prefs.h265()),
                null);
            a.main.post(() -> {
                if (generation != state.generation) return;
                state.items = result.items;
                state.totalBytes = result.totalBytes;
                state.totalSavingBytes =
                    result.totalSavingBytes;
                state.complete = result.complete;
                state.cancelled = result.cancelled;
                state.unreadable = result.unreadable;
                state.scanning = false;
                // Selection survives refresh; deleted files
                // are pruned, never resurrected.
                java.util.Set<String> alive =
                    new java.util.HashSet<>();
                for (LibraryScanEngine.Item item
                        : result.items) {
                    alive.add(item.key());
                }
                state.selected.retainAll(alive);
                if (result.cancelled) {
                    a.toast("Scan cancelled. Showing videos "
                        + "found so far.");
                }
                if (col.isAttachedToWindow()) {
                    renderScan(a, col, sticky, scrollView,
                        state);
                }
            });
        });
    }

    static List<LibraryScanEngine.Item> scanShown(
            ScanState state) {
        long now = System.currentTimeMillis();
        List<LibraryScanEngine.Item> shown = new ArrayList<>();
        for (LibraryScanEngine.Item item : state.items) {
            if (Logic.scanFilterMatches(state.filter,
                    item.info.sizeBytes, item.info.durationMs,
                    item.dateMs, now, item.info.width,
                    item.info.height,
                    item.duplicateGroup != null)) {
                shown.add(item);
            }
        }
        shown.sort((x, y) -> {
            int c = Logic.scanSortCompare(state.sort,
                x.info.sizeBytes, x.info.durationMs,
                x.info.name, y.info.sizeBytes,
                y.info.durationMs, y.info.name);
            if (c != 0) return c;
            c = Long.compare(y.info.sizeBytes,
                x.info.sizeBytes);
            return c != 0 ? c : x.key().compareTo(y.key());
        });
        return shown;
    }

    static void renderScan(MainActivity a, LinearLayout col,
            LinearLayout sticky,
            android.widget.ScrollView scrollView,
            ScanState state) {
        col.removeAllViews();
        sticky.removeAllViews();
        a.enterSubScreen("Scan", () -> scan(a));
        if (state.items.isEmpty()) {
            TextView t = Ui.text(a, state.cancelled
                ? "Scan cancelled"
                : state.complete
                ? "No videos found on this phone"
                : "Some storage could not be read",
                16, a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(a, 70), 0, 0);
            col.addView(t);
            TextView s = Ui.text(a,
                "Record or download a video, then scan again.",
                13, a.palette.muted, false);
            s.setGravity(Gravity.CENTER);
            col.addView(s);
            return;
        }

        // Summary card: total space + possible saving.
        LinearLayout summary = Ui.card(a, a.palette);
        summary.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
            Ui.dp(a, 16), Ui.dp(a, 14));
        LinearLayout sumRow = Ui.row(a);
        LinearLayout left = Ui.column(a);
        left.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(Ui.text(a, "Total video space", 12,
            a.palette.muted, false));
        left.addView(Ui.text(a,
            Logic.formatBytes(state.totalBytes), 20,
            a.palette.text, true));
        left.addView(Ui.text(a, state.items.size()
            + (state.items.size() == 1 ? " video" : " videos"),
            12, a.palette.muted, false));
        sumRow.addView(left);
        LinearLayout right = Ui.column(a);
        right.setGravity(Gravity.END);
        right.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView saveLabel = Ui.text(a, "Possible saving",
            12, a.palette.muted, false);
        saveLabel.setGravity(Gravity.END);
        right.addView(saveLabel);
        TextView saveValue = Ui.text(a,
            state.totalSavingBytes > 0
                ? "~" + Logic.formatBytes(
                    state.totalSavingBytes)
                : "Already efficient",
            20, Ui.accentText(a.palette), true);
        saveValue.setGravity(Gravity.END);
        right.addView(saveValue);
        TextView saveNote = Ui.text(a, "Estimate",
            12, a.palette.muted, false);
        saveNote.setGravity(Gravity.END);
        right.addView(saveNote);
        sumRow.addView(right);
        summary.addView(sumRow);
        summary.addView(Ui.spacer(a, 8));
        summary.addView(Ui.text(a,
            "Estimate at Balanced quality. "
                + "Actual size can differ.",
            12, a.palette.muted, false));
        if (!state.complete) {
            summary.addView(Ui.spacer(a, 4));
            summary.addView(Ui.text(a,
                "Scan incomplete, some storage could "
                    + "not be read.",
                12, a.palette.muted, false));
        }
        if (state.unreadable > 0) {
            summary.addView(Ui.spacer(a, 4));
            summary.addView(Ui.text(a, state.unreadable
                + (state.unreadable == 1 ? " file" : " files")
                + " could not be read and "
                + (state.unreadable == 1 ? "was" : "were")
                + " skipped. It may have been deleted.",
                12, a.palette.muted, false));
        }
        if (state.scanning) {
            summary.addView(Ui.spacer(a, 8));
            LinearLayout scanRow = Ui.row(a);
            scanRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView scanning = Ui.text(a, "Scanning...",
                12.5f, a.palette.muted, false);
            scanning.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            scanRow.addView(scanning);
            scanRow.addView(Ui.tonalButton(a, a.palette,
                "Cancel scan", v -> {
                    if (state.engine != null) {
                        state.engine.cancel();
                    }
                }));
            summary.addView(scanRow);
        }
        col.addView(summary);
        col.addView(Ui.spacer(a, 12));

        if (a.isPartialScanAccess()) {
            LinearLayout banner = Ui.card(a, a.palette);
            banner.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
                Ui.dp(a, 14), Ui.dp(a, 10));
            LinearLayout brow = Ui.row(a);
            brow.setGravity(Gravity.CENTER_VERTICAL);
            TextView btext = Ui.text(a,
                "Limited access: only selected videos "
                    + "are shown.",
                12.5f, a.palette.text, false);
            btext.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            brow.addView(btext);
            brow.addView(Ui.tonalButton(a, a.palette,
                "Allow all", v -> a.requestScanPermission(
                    () -> scan(a))));
            banner.addView(brow);
            col.addView(banner);
            col.addView(Ui.spacer(a, 12));
        }

        TextView scanHint = Ui.text(a,
            "Tap to play. Tick to compress together.",
            12.5f, a.palette.muted, false);
        scanHint.setSingleLine(true);
        col.addView(scanHint);
        col.addView(Ui.spacer(a, 10));

        // Sticky selection bar, outside the scroll.
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(a, 14), Ui.dp(a, 8),
            Ui.dp(a, 14), Ui.dp(a, 12));
        bar.setBackground(Ui.floatingBarSurface(a, a.palette));
        LinearLayout barTexts = Ui.column(a);
        barTexts.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView barCount = Ui.text(a, "", 13,
            a.palette.text, true);
        barCount.setSingleLine(true);
        TextView barEst = Ui.text(a, "", 11.5f,
            a.palette.muted, false);
        barEst.setSingleLine(true);
        barEst.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        barTexts.addView(barCount);
        barTexts.addView(barEst);
        bar.addView(barTexts);
        TextView clearSelected = Ui.tonalButton(a, a.palette,
            "Clear", v -> {
                state.selected.clear();
                renderScan(a, col, sticky, scrollView, state);
            });
        clearSelected.setLayoutParams(
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(a, 48)));
        bar.addView(clearSelected);
        bar.addView(Ui.hSpacer(a, 8));
        TextView compressSelected = Ui.tonalButton(a,
            a.palette, "Compress selected (0)", v -> {
                List<LibraryScanEngine.Item> chosen =
                    new ArrayList<>();
                for (LibraryScanEngine.Item item
                        : state.items) {
                    if (state.selected.contains(item.key())) {
                        chosen.add(item);
                    }
                }
                if (chosen.isEmpty()) return;
                // Re-probe before Batch: a file deleted
                // after the scan is pruned with a message,
                // never seeded stale into Batch.
                a.scanExecutor.execute(() -> {
                    List<Store.VideoInfo> picked =
                        new ArrayList<>();
                    int unreadable = 0;
                    for (LibraryScanEngine.Item item : chosen) {
                        Store.VideoInfo fresh =
                            Store.videoInfo(a, item.info.uri);
                        if (fresh != null
                                && fresh.durationMs > 0) {
                            picked.add(fresh);
                        } else {
                            unreadable++;
                            state.selected.remove(item.key());
                        }
                    }
                    final int gone = unreadable;
                    a.main.post(() -> {
                        if (gone > 0) {
                            a.toast(gone + (gone == 1
                                ? " video is no longer"
                                : " videos are no longer")
                                + " on this phone.");
                        }
                        if (!picked.isEmpty()) {
                            batch(a, picked);
                        } else if (col.isAttachedToWindow()) {
                            renderScan(a, col, sticky,
                                scrollView, state);
                        }
                    });
                });
            });
        compressSelected.setBackground(Ui.solid(a,
            Ui.ACCENT_DEEP, 999));
        compressSelected.setTextColor(Color.WHITE);
        compressSelected.setLayoutParams(
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(a, 48)));
        fitSingleLine(compressSelected, 11, 13.5f);
        bar.addView(compressSelected);
        sticky.addView(bar);

        java.util.Map<String, View> rowByUri =
            new java.util.HashMap<>();
        java.util.Map<String, View> boxByUri =
            new java.util.HashMap<>();
        java.util.Map<String, TextView> metaByUri =
            new java.util.HashMap<>();
        Runnable updateBar = () -> {
            int n = state.selected.size();
            bar.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
            compressSelected.setText(
                "Compress selected (" + n + ")");
            barCount.setText(n + " selected");
            long total = 0;
            long est = 0;
            for (LibraryScanEngine.Item item : state.items) {
                if (state.selected.contains(item.key())) {
                    total += item.info.sizeBytes;
                    est += item.estimatedBytes > 0
                        ? item.estimatedBytes
                        : item.info.sizeBytes;
                }
            }
            barEst.setText(Logic.formatBytes(total)
                + " \u2192 ~" + Logic.formatBytes(est)
                + " est.");
        };
        a.setLocalBackHandler(col, () -> {
            if (!state.selected.isEmpty()) {
                state.selected.clear();
                for (View box : boxByUri.values()) {
                    paintCheckBox(a, box, false);
                }
                updateBar.run();
                return true;
            }
            return false;
        });

        LinearLayout listBox = Ui.column(a);
        LinearLayout filterRow = Ui.row(a);
        java.util.Map<String, TextView> chipByFilter =
            new java.util.HashMap<>();
        for (String filter : Logic.SCAN_FILTERS) {
            TextView chip = Ui.chip(a, a.palette, filter,
                filter.equals(state.filter), v -> {
                    if (filter.equals(state.filter)) return;
                    state.filter = filter;
                    state.shownLimit = Logic.SCAN_PAGE_SIZE;
                    state.scrollY = 0;
                    for (java.util.Map.Entry<String, TextView> e
                            : chipByFilter.entrySet()) {
                        Ui.paintChip(a, a.palette, e.getValue(),
                            e.getKey().equals(state.filter));
                    }
                    renderScanOrder(a, col, sticky, scrollView,
                        state, listBox, rowByUri, boxByUri,
                        metaByUri, updateBar);
                });
            chipByFilter.put(filter, chip);
            filterRow.addView(chip);
        }
        col.addView(Ui.sectionLabel(a, a.palette, "Filter"));
        col.addView(Ui.spacer(a, 6));
        col.addView(chipGrid(a, filterRow, 3));
        col.addView(Ui.spacer(a, 8));

        LinearLayout sortRow = Ui.row(a);
        java.util.Map<String, TextView> chipBySort =
            new java.util.HashMap<>();
        for (String sort : Logic.SCAN_SORTS) {
            TextView chip = Ui.chip(a, a.palette, sort,
                sort.equals(state.sort), v -> {
                    if (sort.equals(state.sort)) return;
                    state.sort = sort;
                    state.shownLimit = Logic.SCAN_PAGE_SIZE;
                    for (java.util.Map.Entry<String, TextView> e
                            : chipBySort.entrySet()) {
                        Ui.paintChip(a, a.palette, e.getValue(),
                            e.getKey().equals(state.sort));
                    }
                    renderScanOrder(a, col, sticky, scrollView,
                        state, listBox, rowByUri, boxByUri,
                        metaByUri, updateBar);
                });
            chipBySort.put(sort, chip);
            sortRow.addView(chip);
        }
        col.addView(Ui.sectionLabel(a, a.palette, "Sort"));
        col.addView(Ui.spacer(a, 6));
        col.addView(chipGrid(a, sortRow, 4));
        col.addView(Ui.spacer(a, Logic.SCAN_CHIPS_LIST_GAP_DP));
        col.addView(listBox);
        updateBar.run();
        renderScanOrder(a, col, sticky, scrollView, state,
            listBox, rowByUri, boxByUri, metaByUri, updateBar);
        scrollView.post(() ->
            scrollView.scrollTo(0, state.scrollY));
    }

    /** Order existing rows; create only missing rows. */
    static void renderScanOrder(MainActivity a,
            LinearLayout col, LinearLayout sticky,
            android.widget.ScrollView scrollView,
            ScanState state, LinearLayout listBox,
            java.util.Map<String, View> rowByUri,
            java.util.Map<String, View> boxByUri,
            java.util.Map<String, TextView> metaByUri,
            Runnable updateBar) {
        List<LibraryScanEngine.Item> shown = scanShown(state);
        state.shownItems = shown;
        listBox.removeAllViews();
        if (shown.isEmpty()) {
            String message;
            if ("Duplicates".equals(state.filter)) {
                message = "No possible duplicates found.";
            } else if ("High bitrate".equals(state.filter)) {
                message = "No videos look wasteful "
                    + "for their quality.";
            } else if ("Old".equals(state.filter)) {
                message = "No old videos found.";
            } else if ("Long".equals(state.filter)) {
                message = "No long videos found.";
            } else if ("Biggest".equals(state.filter)) {
                message = "No videos over 100 MB found.";
            } else {
                message = "No videos found.";
            }
            TextView empty = Ui.text(a, message, 14,
                a.palette.muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(a, 40), 0, 0);
            listBox.addView(empty);
            LinearLayout showAllRow = Ui.row(a);
            showAllRow.setGravity(Gravity.CENTER);
            showAllRow.addView(Ui.tonalButton(a, a.palette,
                "Show all", v -> {
                    state.filter = "All";
                    renderScan(a, col, sticky, scrollView,
                        state);
                }));
            listBox.addView(Ui.spacer(a, 12));
            listBox.addView(showAllRow);
            return;
        }
        int renderCount = Math.min(shown.size(),
            state.shownLimit);
        for (int i = 0; i < renderCount; i++) {
            LibraryScanEngine.Item item = shown.get(i);
            View row = rowByUri.get(item.key());
            if (row == null) {
                row = scanRow(a, state, item, boxByUri,
                    metaByUri, updateBar);
                rowByUri.put(item.key(), row);
            } else {
                paintCheckBox(a, boxByUri.get(item.key()),
                    state.selected.contains(item.key()));
            }
            listBox.addView(row);
        }
        if (shown.size() > renderCount) {
            LinearLayout moreRow = Ui.row(a);
            moreRow.setGravity(Gravity.CENTER);
            TextView more = Ui.tonalButton(a, a.palette,
                "Show more (" + (shown.size() - renderCount)
                    + " more)", v -> {
                    state.shownLimit += Logic.SCAN_PAGE_SIZE;
                    renderScanOrder(a, col, sticky, scrollView,
                        state, listBox, rowByUri, boxByUri,
                        metaByUri, updateBar);
                });
            moreRow.addView(more);
            listBox.addView(moreRow);
            listBox.addView(Ui.spacer(a, 12));
        }
        lazyScanCodecs(a, state, shown, renderCount, metaByUri);
    }

    /** Codec read lazily for rendered rows only. */
    static void lazyScanCodecs(MainActivity a, ScanState state,
            List<LibraryScanEngine.Item> shown, int count,
            java.util.Map<String, TextView> metaByUri) {
        LibraryScanEngine engine = state.engine;
        if (engine == null) return;
        List<LibraryScanEngine.Item> todo = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (!shown.get(i).codecProbed) {
                todo.add(shown.get(i));
            }
        }
        if (todo.isEmpty()) return;
        a.scanExecutor.execute(() -> {
            for (LibraryScanEngine.Item item : todo) {
                String codec = engine.probeCodec(item);
                if (codec == null) continue;
                a.main.post(() -> {
                    TextView meta = metaByUri.get(item.key());
                    if (meta != null
                            && item.key().equals(meta.getTag())) {
                        meta.setText(scanMetaLine(item));
                    }
                });
            }
        });
    }

    static String scanMetaLine(LibraryScanEngine.Item item) {
        StringBuilder sb = new StringBuilder(
            Logic.scanRowMeta(item.info.resolutionLabel(),
                item.info.durationMs));
        String codec = LibraryScanEngine.codecLabel(item.codec);
        if (!codec.isEmpty()) sb.append(" \u00B7 ").append(codec);
        if (item.dateMs > 0) {
            sb.append(" \u00B7 ").append(
                new SimpleDateFormat("d MMM yyyy", Locale.US)
                    .format(new Date(item.dateMs)));
        }
        if (item.folder != null && !item.folder.isEmpty()) {
            sb.append(" \u00B7 ").append(item.folder);
        }
        return sb.toString();
    }

    static View scanRow(MainActivity a, ScanState state,
            LibraryScanEngine.Item item,
            java.util.Map<String, View> boxByUri,
            java.util.Map<String, TextView> metaByUri,
            Runnable updateBar) {
        Store.VideoInfo info = item.info;
        LinearLayout wrap = Ui.column(a);
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
            Ui.dp(a, 10), Ui.dp(a, 10));
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        String key = item.key();
        View[] boxRef = new View[1];
        View box = checkBox(a, state.selected.contains(key),
            "Select " + info.name, () -> {
                boolean now;
                if (state.selected.contains(key)) {
                    state.selected.remove(key);
                    now = false;
                } else {
                    state.selected.add(key);
                    now = true;
                }
                paintCheckBox(a, boxRef[0], now);
                updateBar.run();
            });
        boxRef[0] = box;
        boxByUri.put(key, box);
        row.addView(box);
        row.addView(a.thumbView(info.uri, 86, 52));
        row.addView(Ui.hSpacer(a, 12));
        LinearLayout infoCol = Ui.column(a);
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 13,
            a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoCol.addView(name);
        TextView scanMeta = Ui.text(a, scanMetaLine(item),
            11.5f, a.palette.muted, false);
        scanMeta.setSingleLine(true);
        scanMeta.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        scanMeta.setTag(key);
        metaByUri.put(key, scanMeta);
        infoCol.addView(scanMeta);
        TextView saving = Ui.text(a,
            item.savingBytes > 0
                ? "~Save " + Logic.formatBytes(
                    item.savingBytes) + " (estimate)"
                : item.estimatedBytes < 0
                    ? "Estimate unknown"
                    : "Already efficient",
            11.5f, item.savingBytes > 0
                ? Ui.accentText(a.palette) : a.palette.muted,
            item.savingBytes > 0);
        saving.setSingleLine(true);
        saving.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        infoCol.addView(saving);
        if (item.duplicateGroup != null) {
            TextView dup = Ui.text(a,
                "Possible duplicate \u00B7 "
                    + item.duplicateCopies + " copies",
                11.5f, a.palette.muted, false);
            dup.setSingleLine(true);
            infoCol.addView(dup);
        }
        row.addView(infoCol);
        TextView sizeText = Ui.text(a,
            Logic.formatBytes(info.sizeBytes), 15,
            a.palette.text, true);
        sizeText.setSingleLine(true);
        sizeText.setGravity(Gravity.END
            | Gravity.CENTER_VERTICAL);
        sizeText.setMinWidth(Ui.dp(a, 76));
        row.addView(sizeText);
        card.addView(row);
        Ui.ripple(card, a.palette, 18);
        card.setContentDescription("Play " + info.name);
        card.setOnClickListener(v -> {
            a.hapticTick(v);
            playScanItem(a, state, item);
        });
        card.setOnLongClickListener(v -> {
            a.hapticTick(v);
            setup(a, info, "Platform");
            return true;
        });
        wrap.addView(card);
        wrap.addView(Ui.spacer(a, Logic.SCAN_ROW_GAP_DP));
        return wrap;
    }

    /** Tap plays in the Video Player; the scan screen stays
     *  underneath, so closing returns to the same scroll and
     *  selection. Nothing is changed or deleted here. */
    static void playScanItem(MainActivity a, ScanState state,
            LibraryScanEngine.Item tapped) {
        List<GalleryViewer.Entry> entries = new ArrayList<>();
        int start = 0;
        for (LibraryScanEngine.Item item : state.shownItems) {
            if (item.key().equals(tapped.key())) {
                start = entries.size();
            }
            String meta = Logic.formatBytes(item.info.sizeBytes)
                + " \u00B7 " + Logic.formatDuration(
                    item.info.durationMs)
                + (item.savingBytes > 0
                    ? " \u00B7 ~Save " + Logic.formatBytes(
                        item.savingBytes) + " (estimate)"
                    : "");
            entries.add(new GalleryViewer.Entry(item.info.uri,
                item.info.name, meta, true,
                item.info.durationMs, item));
        }
        if (entries.isEmpty()) return;
        GalleryViewer.show(a, entries, start,
            new GalleryViewer.Host() {
                @Override public android.graphics.Bitmap
                        loadThumb(GalleryViewer.Entry entry) {
                    android.graphics.Bitmap bmp =
                        Store.thumbnail(a, entry.uri);
                    return bmp != null ? bmp
                        : Artwork.forFile(entry.name,
                            "video", 192);
                }
                @Override public android.graphics.Bitmap
                        loadFull(GalleryViewer.Entry entry) {
                    return Store.thumbnail(a, entry.uri);
                }
                @Override public void share(
                        GalleryViewer.Entry entry) {
                    try {
                        Intent intent = new Intent(
                            Intent.ACTION_SEND);
                        intent.setType("video/*");
                        intent.putExtra(Intent.EXTRA_STREAM,
                            entry.uri);
                        intent.setClipData(android.content
                            .ClipData.newRawUri("file",
                                entry.uri));
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(
                            intent, "Share"));
                    } catch (Exception ex) {
                        a.toast("Could not share that file.");
                    }
                }
                @Override public void open(
                        GalleryViewer.Entry entry) {
                    try {
                        Intent intent = new Intent(
                            Intent.ACTION_VIEW);
                        intent.setDataAndType(entry.uri,
                            "video/*");
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(intent);
                    } catch (Exception ex) {
                        a.toast("No player found.");
                    }
                }
                @Override public String toolLabel(
                        GalleryViewer.Entry entry) {
                    return "Use in tool";
                }
                @Override public boolean useTool(
                        GalleryViewer.Entry entry) {
                    LibraryScanEngine.Item item =
                        (LibraryScanEngine.Item) entry.ref;
                    toolChooser(a, entry.kind, entry.uri,
                        entry.name, item.info.sizeBytes,
                        item.info.durationMs);
                    return true;
                }
                @Override public List<GalleryViewer.ToolItem>
                        tools(GalleryViewer.Entry entry) {
                    LibraryScanEngine.Item item =
                        (LibraryScanEngine.Item) entry.ref;
                    return playerTools(a, "video", entry.uri,
                        entry.name, item.info.sizeBytes,
                        item.info.durationMs);
                }
                @Override public List<GalleryViewer.ToolItem>
                        tools(GalleryViewer.Entry entry,
                              long positionMs) {
                    LibraryScanEngine.Item item =
                        (LibraryScanEngine.Item) entry.ref;
                    return playerTools(a, "video", entry.uri,
                        entry.name, item.info.sizeBytes,
                        item.info.durationMs, positionMs);
                }
                @Override public List<GalleryViewer.ToolItem>
                        positionTools(
                            GalleryViewer.Entry entry,
                            long positionMs) {
                    LibraryScanEngine.Item item =
                        (LibraryScanEngine.Item) entry.ref;
                    return Screens.positionTools(a, "video",
                        entry.uri, entry.name,
                        item.info.sizeBytes,
                        item.info.durationMs, positionMs);
                }
                @Override public boolean supportsMakeSmaller() {
                    return true;
                }
                @Override public boolean makeSmaller(
                        GalleryViewer.Entry entry,
                        long positionMs) {
                    LibraryScanEngine.Item item =
                        (LibraryScanEngine.Item) entry.ref;
                    openPlayerTool(a, "video", "compressVideo",
                        entry.uri, entry.name,
                        item.info.sizeBytes,
                        item.info.durationMs, positionMs);
                    return true;
                }
                @Override public boolean showDelete(
                        GalleryViewer.Entry entry) {
                    return false;
                }
                @Override public void delete(
                        GalleryViewer.Entry entry,
                        Runnable onDeleted) {
                }
            }, null);
    }

    // ------------------------------------------------------------ Batch
    // Step 05: BatchEngine owns persisted per-item state; this
    // screen is a view over it. Every mutation persists, so
    // kill/restart resumes the batch itself. Canonical route
    // "Batch" (the old "Batch:N" route wedged Cancel-all).

    static final class BatchState {
        BatchEngine engine = new BatchEngine();
        List<Store.VideoInfo> infos = new ArrayList<>();
        boolean started = false;
        int scrollY = 0;
    }

    static BatchState retainedBatch;

    static BatchEngine loadPersistedBatch(MainActivity a) {
        try {
            String text = a.getSharedPreferences("zyro_batch",
                android.content.Context.MODE_PRIVATE)
                .getString("state", "");
            BatchEngine engine = BatchEngine.deserialize(text);
            engine.resumeAfterRestart();
            return engine;
        } catch (Exception e) {
            return new BatchEngine();
        }
    }

    static void persistBatch(MainActivity a, BatchState state) {
        try {
            state.engine.paused = a.queuePaused;
            state.engine.pauseReason = a.queuePauseReason;
            a.getSharedPreferences("zyro_batch",
                android.content.Context.MODE_PRIVATE).edit()
                .putString("state", state.engine.serialize())
                .putBoolean("pauseLowBattery",
                    state.engine.pauseOnLowBattery)
                .apply();
        } catch (Exception ignored) {}
    }

    static Store.VideoInfo batchInfoOf(BatchEngine.Item item) {
        return new Store.VideoInfo(Uri.parse(item.uri), item.name,
            item.sizeBytes, item.durationMs, item.width, item.height,
            0, item.fps, null, null, 0);
    }

    static BatchEngine.Item batchItemOf(Store.VideoInfo info) {
        BatchEngine.Item item = new BatchEngine.Item();
        item.uri = info.uri.toString();
        item.name = info.name;
        item.sizeBytes = info.sizeBytes;
        item.durationMs = info.durationMs;
        item.width = info.width;
        item.height = info.height;
        item.fps = info.fps;
        return item;
    }

    static void batch(MainActivity a, List<Store.VideoInfo> infos) {
        BatchState state = new BatchState();
        BatchEngine persisted = loadPersistedBatch(a);
        // Dedupe the seed first: same file twice is one row.
        List<Store.VideoInfo> seed = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int duplicates = 0;
        if (infos != null) {
            for (Store.VideoInfo info : infos) {
                if (info == null || info.uri == null) continue;
                if (seen.add(info.uri.toString())) seed.add(info);
                else duplicates++;
            }
        }
        boolean seedIsPersisted = !seed.isEmpty()
            && persisted.size() >= seed.size();
        if (seedIsPersisted) {
            java.util.Set<String> persistedUris =
                new java.util.HashSet<>();
            for (BatchEngine.Item item : persisted.items()) {
                persistedUris.add(item.uri);
            }
            for (Store.VideoInfo info : seed) {
                if (!persistedUris.contains(info.uri.toString())) {
                    seedIsPersisted = false;
                    break;
                }
            }
        }
        if (seed.isEmpty() || (seedIsPersisted
                && persisted.unfinished())) {
            // Resume the persisted batch exactly as it was.
            state.engine = persisted;
            state.started = persisted.startedAtMs > 0
                || persisted.count(BatchEngine.State.DONE) > 0
                || persisted.hasFailed();
            if (persisted.unfinished()
                    && persisted.size() > 0) {
                a.toast("Batch restored. Done videos stay done, "
                    + "the rest can resume.");
            }
        } else {
            state.engine = new BatchEngine();
            state.engine.platformName = Logic.PLATFORMS[0].name;
            state.engine.limitBytes =
                Logic.PLATFORMS[0].limitBytes();
            for (Store.VideoInfo info : seed) {
                state.engine.add(batchItemOf(info));
            }
            PresetsScreen.applyDefault(a, "batch",
                preset -> applyBatchPreset(a, state, preset));
        }
        if (duplicates > 0) {
            a.toast(duplicates + " duplicate video(s) skipped.");
        }
        syncBatchInfos(state);
        retainedBatch = state;
        persistBatch(a, state);
        renderBatch(a, state);
    }

    static void syncBatchInfos(BatchState state) {
        state.infos = new ArrayList<>();
        for (BatchEngine.Item item : state.engine.items()) {
            state.infos.add(batchInfoOf(item));
        }
    }

    static Logic.Platform batchPlatform(BatchState state) {
        for (Logic.Platform pl : Logic.PLATFORMS) {
            if (pl.name.equals(state.engine.platformName)) return pl;
        }
        return Logic.PLATFORMS[0];
    }

    static long batchEstimate(MainActivity a, BatchState state,
                              BatchEngine.Item item) {
        long est = Logic.batchItemEstimateBytes(item.sizeBytes,
            item.durationMs, item.width, item.height, item.fps,
            state.engine.usePlatform,
            state.engine.usePlatform
                ? batchPlatform(state).limitBytes() : 0,
            item.effectiveQuality(state.engine.quality),
            a.prefs.h265(), a.prefs.audioKbps(), false);
        item.estimateBytes = est;
        return est;
    }

    // Step 26 Batch presets.
    static java.util.Map<String, String> batchPresetValues(
            BatchState state) {
        java.util.Map<String, String> v =
            new java.util.LinkedHashMap<>();
        v.put("usePlatform",
            String.valueOf(state.engine.usePlatform));
        v.put("platformName", state.engine.platformName);
        v.put("quality", state.engine.quality);
        v.put("pauseOnLowBattery",
            String.valueOf(state.engine.pauseOnLowBattery));
        return v;
    }

    static void applyBatchPreset(MainActivity a,
            BatchState state, PresetStore.Preset p) {
        if (state.started) {
            a.toast("Settings are locked while the batch runs.");
            return;
        }
        state.engine.usePlatform = p.getBool("usePlatform",
            state.engine.usePlatform);
        String name = p.get("platformName", "");
        for (Logic.Platform pl : Logic.PLATFORMS) {
            if (pl.name.equalsIgnoreCase(name)) {
                state.engine.platformName = pl.name;
                state.engine.limitBytes = pl.limitBytes();
                break;
            }
        }
        state.engine.quality = p.get("quality",
            state.engine.quality);
        state.engine.pauseOnLowBattery =
            p.getBool("pauseOnLowBattery",
                state.engine.pauseOnLowBattery);
        persistBatch(a, state);
    }

    static void renderBatch(MainActivity a, BatchState state) {
        BatchEngine engine = state.engine;
        // Running truth from the queue: mark the item the queue
        // is actually encoding, persist the transition once.
        if (a.currentJob != null
                && "Batch".equals(a.currentJob.toolLabel)) {
            for (BatchEngine.Item item : engine.items()) {
                if (item.uri.equals(
                        a.currentJob.info.uri.toString())
                        && item.state
                            == BatchEngine.State.WAITING) {
                    engine.markRunning(item);
                    persistBatch(a, state);
                }
                if (item.state == BatchEngine.State.RUNNING
                        && item.uri.equals(
                            a.currentJob.info.uri.toString())) {
                    item.progress = a.jobProgress;
                }
            }
        }
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(
            "Batch \u00b7 " + engine.size() + " videos",
            () -> a.goBack()));
        LinearLayout col = padded(a, Ui.column(a));
        Runnable rebuild = () -> {
            a.markRefresh();
            renderBatch(a, state);
        };
        col.addView(PresetsScreen.bar(a, "batch",
            () -> batchPresetValues(state),
            preset -> applyBatchPreset(a, state, preset),
            rebuild));
        col.addView(Ui.spacer(a, 14));

        if (a.isPartialScanAccess()) {
            col.addView(Ui.text(a,
                "Limited access: only selected videos are "
                    + "visible. Allow all in Settings to see "
                    + "everything.",
                12.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 10));
        }

        if (engine.isEmpty()) {
            LinearLayout empty = Ui.card(a, a.palette);
            empty.addView(Ui.text(a, "No videos in this batch",
                16, a.palette.text, true));
            empty.addView(Ui.text(a,
                "Add videos and they compress one by one. "
                    + "Originals stay unchanged.",
                12.5f, a.palette.muted, false));
            col.addView(empty);
            col.addView(Ui.spacer(a, 12));
        } else {
            long totalBytes = engine.totalInputBytes();
            long estTotal = 0;
            for (BatchEngine.Item item : engine.items()) {
                estTotal += Math.max(0,
                    batchEstimate(a, state, item));
            }
            int totalPct = engine.totalProgress();
            long saved = engine.savedBytesMeasured();
            long eta = engine.etaMs(System.currentTimeMillis());
            LinearLayout summary = Ui.card(a, a.palette);
            LinearLayout sumRow = Ui.row(a);
            sumRow.setGravity(Gravity.CENTER);
            sumRow.addView(sizeColumn(a,
                engine.count(BatchEngine.State.DONE) + "/"
                    + engine.size(), "done", false));
            sumRow.addView(Ui.hSpacer(a, 18));
            sumRow.addView(sizeColumn(a,
                Logic.formatBytes(totalBytes), "total size",
                false));
            sumRow.addView(Ui.hSpacer(a, 18));
            sumRow.addView(sizeColumn(a,
                "~" + Logic.formatBytes(estTotal),
                "est. output (estimate)", true));
            summary.addView(sumRow);
            summary.addView(Ui.spacer(a, 10));
            android.widget.ProgressBar bar =
                new android.widget.ProgressBar(a, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(totalPct);
            bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 8)));
            summary.addView(bar);
            summary.addView(Ui.spacer(a, 8));
            StringBuilder line = new StringBuilder();
            line.append(totalPct).append("%");
            if (eta > 0 && !engine.allSettled()) {
                line.append(" \u00b7 about ")
                    .append(Logic.formatDuration(eta))
                    .append(" left (estimate)");
            }
            if (saved > 0) {
                line.append(" \u00b7 saved ")
                    .append(Logic.formatBytes(saved))
                    .append(" so far");
            }
            line.append(" \u00b7 Originals stay unchanged.");
            TextView note = Ui.text(a, line.toString(), 12,
                a.palette.muted, false);
            note.setGravity(Gravity.CENTER);
            summary.addView(note);
            col.addView(summary);
            col.addView(Ui.spacer(a, 14));

            if (a.queuePaused) {
                LinearLayout pausedCard = Ui.card(a, a.palette);
                pausedCard.addView(Ui.text(a,
                    a.queuePauseReason.isEmpty()
                        ? "Paused. The current video finishes, "
                            + "the next one waits."
                        : a.queuePauseReason,
                    13, a.palette.text, true));
                col.addView(pausedCard);
                col.addView(Ui.spacer(a, 12));
            }

            boolean settingsLocked = state.started
                && !engine.allSettled();
            col.addView(Ui.sectionLabel(a, a.palette,
                "Same setting for all"));
            LinearLayout pRow = Ui.row(a);
            for (Logic.Platform pl : Logic.PLATFORMS) {
                pRow.addView(Ui.chip(a, a.palette, pl.label(),
                    engine.usePlatform
                        && pl.name.equals(engine.platformName),
                    v -> {
                        if (settingsLocked) {
                            a.toast("Setting is locked while "
                                + "the batch runs. Pause and "
                                + "finish or cancel first.");
                            return;
                        }
                        engine.platformName = pl.name;
                        engine.limitBytes = pl.limitBytes();
                        engine.usePlatform = true;
                        persistBatch(a, state);
                        rebuild.run();
                    }));
            }
            pRow.addView(Ui.chip(a, a.palette, "Quality only",
                !engine.usePlatform, v -> {
                    if (settingsLocked) {
                        a.toast("Setting is locked while the "
                            + "batch runs.");
                        return;
                    }
                    engine.usePlatform = false;
                    persistBatch(a, state);
                    rebuild.run();
                }));
            col.addView(flowOf(a, pRow));
            if (!engine.usePlatform) {
                LinearLayout qRow = Ui.row(a);
                for (String q : new String[]{
                        "High", "Balanced", "Smallest"}) {
                    qRow.addView(Ui.chip(a, a.palette, q,
                        q.equals(engine.quality), v -> {
                            if (settingsLocked) return;
                            engine.quality = q;
                            persistBatch(a, state);
                            rebuild.run();
                        }));
                }
                col.addView(equalRow(a, qRow));
            }
            col.addView(Ui.spacer(a, 8));
            LinearLayout batteryRow = Ui.row(a);
            batteryRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView batteryLabel = Ui.text(a,
                "Pause on low battery", 13, a.palette.text,
                false);
            batteryLabel.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            batteryRow.addView(batteryLabel);
            batteryRow.addView(toggle(a, engine.pauseOnLowBattery,
                on -> {
                    engine.pauseOnLowBattery = on;
                    persistBatch(a, state);
                }));
            batteryRow.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            col.addView(batteryRow);
            col.addView(Ui.spacer(a, 10));

            for (int i = 0; i < engine.size(); i++) {
                final int idx = i;
                BatchEngine.Item item = engine.items().get(i);
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                    Ui.dp(a, 10), Ui.dp(a, 10));
                LinearLayout row = Ui.row(a);
                row.addView(a.thumbView(Uri.parse(item.uri),
                    72, 44));
                row.addView(Ui.hSpacer(a, 11));
                LinearLayout infoCol = Ui.column(a);
                infoCol.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, item.name, 12.5f,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                infoCol.addView(name);
                String stateLine;
                switch (item.state) {
                    case DONE:
                        stateLine = "Done \u00b7 "
                            + Logic.formatBytes(item.outputBytes)
                            + (item.pass.isEmpty() ? ""
                                : " \u00b7 " + item.pass);
                        break;
                    case RUNNING:
                        stateLine = "Running \u00b7 "
                            + item.progress + "%";
                        break;
                    case FAILED:
                        stateLine = "Failed"
                            + (item.error.isEmpty() ? ""
                                : " \u00b7 " + item.error);
                        break;
                    case CANCELLED:
                        stateLine = "Cancelled";
                        break;
                    default:
                        stateLine = "Waiting \u00b7 position "
                            + (idx + 1);
                }
                TextView meta = Ui.text(a,
                    Logic.formatBytes(item.sizeBytes)
                        + " \u2192 ~" + Logic.formatBytes(
                            Math.max(0, item.estimateBytes))
                        + " (estimate)",
                    11.5f, a.palette.muted, false);
                meta.setSingleLine(true);
                meta.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                infoCol.addView(meta);
                TextView stateText = Ui.text(a, stateLine, 11.5f,
                    item.state == BatchEngine.State.FAILED
                        ? Ui.ERROR : a.palette.muted, false);
                infoCol.addView(stateText);
                row.addView(infoCol);
                if ("PASS".equals(item.pass)) {
                    row.addView(Ui.passBadge(a, a.palette, true));
                }
                card.addView(row);
                if (item.state == BatchEngine.State.RUNNING) {
                    card.addView(Ui.spacer(a, 8));
                    android.widget.ProgressBar itemBar =
                        new android.widget.ProgressBar(a, null,
                            android.R.attr
                                .progressBarStyleHorizontal);
                    itemBar.setMax(100);
                    itemBar.setProgress(item.progress);
                    itemBar.setLayoutParams(
                        new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Ui.dp(a, 6)));
                    card.addView(itemBar);
                }
                // Per-item override + row actions.
                LinearLayout controls = Ui.row(a);
                String overrideLabel = item.overrideQuality
                        .isEmpty()
                    ? "Same for all"
                    : item.overrideQuality + " only";
                controls.addView(Ui.tonalButton(a, a.palette,
                    overrideLabel, v -> {
                        if (state.started && item.state
                                == BatchEngine.State.WAITING) {
                            a.toast("Already queued with the "
                                + "current setting. Override "
                                + "applies before starting.");
                            return;
                        }
                        if (item.state
                                == BatchEngine.State.RUNNING
                                || item.state
                                    == BatchEngine.State.DONE) {
                            a.toast("This video is already "
                                + item.state.label()
                                    .toLowerCase() + ".");
                            return;
                        }
                        String[] cycle = {"", "High",
                            "Balanced", "Smallest"};
                        int at = 0;
                        for (int k = 0; k < cycle.length; k++) {
                            if (cycle[k].equals(
                                    item.overrideQuality)) at = k;
                        }
                        item.overrideQuality =
                            cycle[(at + 1) % cycle.length];
                        persistBatch(a, state);
                        rebuild.run();
                    }));
                if (item.state == BatchEngine.State.DONE
                        && !item.outputUri.isEmpty()) {
                    controls.addView(Ui.tonalButton(a, a.palette,
                        "Use in another tool", v -> {
                            Store.HistoryEntry entry =
                                new Store.HistoryEntry();
                            entry.title = item.name;
                            entry.tool = "Batch";
                            entry.outputBytes = item.outputBytes;
                            entry.outputUri = item.outputUri;
                            showOutputUseInTool(a, entry);
                        }));
                }
                if (!state.started
                        && item.state
                            == BatchEngine.State.WAITING) {
                    controls.addView(Ui.tonalButton(a, a.palette,
                        "Move up", v -> {
                            engine.move(idx, -1);
                            syncBatchInfos(state);
                            persistBatch(a, state);
                            rebuild.run();
                        }));
                    controls.addView(Ui.tonalButton(a, a.palette,
                        "Move down", v -> {
                            engine.move(idx, 1);
                            syncBatchInfos(state);
                            persistBatch(a, state);
                            rebuild.run();
                        }));
                    TextView remove = Ui.tonalButton(a, a.palette,
                        "Remove", v -> {
                            engine.remove(idx);
                            syncBatchInfos(state);
                            persistBatch(a, state);
                            rebuild.run();
                        });
                    remove.setTextColor(Ui.ERROR);
                    controls.addView(remove);
                }
                equalizeChildren(a, controls);
                card.addView(Ui.spacer(a, 10));
                card.addView(controls);
                col.addView(card);
                col.addView(Ui.spacer(a, 9));
            }
        }

        Runnable addMore = () -> a.pickVideos(uris -> {
            // Probe off the main thread: 50+ files must not jank.
            new Thread(() -> {
                List<BatchEngine.Item> incoming =
                    new ArrayList<>();
                int unreadable = 0;
                for (Uri uri : uris) {
                    Store.VideoInfo info =
                        Store.videoInfo(a, uri);
                    if (info != null && info.durationMs > 0) {
                        incoming.add(batchItemOf(info));
                    } else {
                        unreadable++;
                    }
                }
                final int unreadableCount = unreadable;
                a.main.post(() -> {
                    int[] added = engine.addAll(incoming);
                    syncBatchInfos(state);
                    persistBatch(a, state);
                    StringBuilder msg = new StringBuilder();
                    msg.append(added[0])
                        .append(" videos added to Batch.");
                    if (added[1] > 0) {
                        msg.append(" ").append(added[1])
                            .append(" duplicate(s) skipped.");
                    }
                    if (unreadableCount > 0) {
                        msg.append(" ").append(unreadableCount)
                            .append(" unreadable skipped.");
                    }
                    a.toast(msg.toString());
                    if (state.started && engine.hasWaiting()
                            && !a.queuePaused) {
                        runBatch(a, state, rebuild);
                    }
                    rebuild.run();
                });
            }).start();
        });
        Runnable retryFailed = () -> {
            int n = engine.retryFailed();
            if (n == 0) {
                a.toast("Nothing failed to retry.");
                return;
            }
            state.started = true;
            if (engine.startedAtMs <= 0) {
                engine.startedAtMs = System.currentTimeMillis();
            }
            a.setQueuePaused(false, "");
            persistBatch(a, state);
            runBatch(a, state, rebuild);
            rebuild.run();
        };

        boolean running = state.started && !engine.allSettled();
        if (running) {
            if (a.jobRunning) {
                col.addView(jobCard(a, rebuild));
                col.addView(Ui.spacer(a, 12));
            }
            col.addView(Ui.tonalButtonFull(a, a.palette,
                a.queuePaused ? "Resume" : "Pause after this video",
                v -> {
                    a.setQueuePaused(!a.queuePaused,
                        a.queuePaused ? ""
                            : "Paused. The current video "
                                + "finishes, the next one waits.");
                    persistBatch(a, state);
                    rebuild.run();
                }));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Add more videos", v -> addMore.run()));
            if (engine.hasFailed()) {
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.tonalButtonFull(a, a.palette,
                    "Retry failed and cancelled",
                    v -> retryFailed.run()));
            }
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Cancel all", v -> {
                    a.cancelBatchJobs();
                    engine.cancelAll();
                    // Running item settles through its callback;
                    // waiting items are cancelled here exactly
                    // once because cancelBatchJobs already
                    // removed them from the queue.
                    persistBatch(a, state);
                    rebuild.run();
                }));
        } else if (!engine.isEmpty() && !engine.allSettled()) {
            int waiting = engine.count(BatchEngine.State.WAITING);
            if (waiting > 0) {
                col.addView(Ui.primaryButton(a,
                    (state.started ? "Resume " : "Compress ")
                        + waiting + " videos", v -> {
                        a.haptic(v);
                        state.started = true;
                        engine.clearCancel();
                        if (engine.startedAtMs <= 0) {
                            engine.startedAtMs =
                                System.currentTimeMillis();
                        }
                        a.setQueuePaused(false, "");
                        persistBatch(a, state);
                        runBatch(a, state, rebuild);
                        rebuild.run();
                    }));
                col.addView(Ui.spacer(a, 12));
            }
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Add more videos", v -> addMore.run()));
            if (engine.hasFailed()) {
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.tonalButtonFull(a, a.palette,
                    "Retry failed and cancelled",
                    v -> retryFailed.run()));
            }
        } else if (!engine.isEmpty()) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, "Batch finished", 16,
                a.palette.text, true));
            long saved = engine.savedBytesMeasured();
            card.addView(Ui.text(a,
                engine.count(BatchEngine.State.DONE)
                    + " done"
                    + (saved > 0 ? " \u00b7 saved "
                        + Logic.formatBytes(saved) : "")
                    + ". Results are in Files, Output Folder "
                    + "and your gallery folder.",
                12.5f, a.palette.muted, false));
            if (engine.hasFailed()) {
                card.addView(Ui.spacer(a, 12));
                card.addView(Ui.primaryButton(a,
                    "Retry failed and cancelled",
                    v -> retryFailed.run()));
            }
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Add more videos", v -> addMore.run()));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Clear batch", v -> {
                    retainedBatch = null;
                    a.getSharedPreferences("zyro_batch",
                        android.content.Context.MODE_PRIVATE)
                        .edit().remove("state").apply();
                    a.showMain("Home");
                }));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Back to Home", v -> a.showMain("Home")));
            col.addView(card);
        } else {
            col.addView(Ui.primaryButton(a, "Add videos",
                v -> addMore.run()));
        }

        android.widget.ScrollView scrollView = a.scroll(col);
        scrollView.setOnScrollChangeListener(
            (v, x, y, oldX, oldY) -> state.scrollY = y);
        page.addView(scrollView);
        a.enterSubScreen("Batch", rebuild);
        a.setScreen(page);
        scrollView.post(() ->
            scrollView.scrollTo(0, state.scrollY));
    }

    /**
     * Every waiting batch item joins the one-at-a-time job queue
     * in order. One bad file fails alone. State persists after
     * every settle; gates pause in MainActivity before an item
     * starts, never fail it.
     */
    static void runBatch(MainActivity a, BatchState state,
                         Runnable rebuild) {
        // Probe/plan off the main thread (50+ files), enqueue
        // back on main in the same order.
        new Thread(() -> runBatchPrepare(a, state, rebuild))
            .start();
    }

    static void runBatchPrepare(MainActivity a, BatchState state,
                                Runnable rebuild) {
        BatchEngine engine = state.engine;
        syncBatchInfos(state);
        List<Runnable> enqueues = new ArrayList<>();
        for (int i = 0; i < engine.size(); i++) {
            BatchEngine.Item item = engine.items().get(i);
            if (item.state != BatchEngine.State.WAITING) continue;
            final int index = i;
            Store.VideoInfo info = state.infos.get(i);
            // Permission lost / file deleted: fail this item
            // alone with a clear message, keep the queue going.
            Store.VideoInfo fresh =
                Store.videoInfo(a, Uri.parse(item.uri));
            if (fresh == null || fresh.durationMs <= 0) {
                engine.markFailed(item,
                    "File is no longer available. It may have "
                        + "been deleted or access was removed.");
                persistBatch(a, state);
                continue;
            }
            info = fresh;
            state.infos.set(i, fresh);
            item.sizeBytes = fresh.sizeBytes;
            item.durationMs = fresh.durationMs;
            item.width = fresh.width;
            item.height = fresh.height;
            item.fps = fresh.fps;
            String quality =
                item.effectiveQuality(engine.quality);
            int audioBps = a.prefs.audioKbps() * 1000;
            Long limit = engine.usePlatform
                ? batchPlatform(state).limitBytes() : null;
            int batchSide = Logic.shortSide(info.width, info.height);
            int effH = Logic.effectiveHeight(
                Logic.qualityHeightCap(quality),
                batchSide > 0 ? batchSide : 1080);
            Logic.TargetPlan batchPlan = limit != null
                ? Logic.planEncode(limit, info.durationMs, audioBps,
                    false, info.width, info.height, effH,
                    info.fps > 0 ? info.fps : 30, a.prefs.h265())
                : null;
            if (batchPlan != null) {
                effH = Logic.shortSide(batchPlan.outWidth,
                    batchPlan.outHeight);
            }
            int bitrate = batchPlan != null
                ? batchPlan.videoBitrate
                : Logic.suggestedBitrate(effH, 30, a.prefs.h265(),
                    quality);
            int batchAudioBps = batchPlan != null
                ? batchPlan.audioBitrate : audioBps;
            String outName = a.buildOutputName(info,
                engine.usePlatform
                    ? batchPlatform(state).name : "Batch", "mp4",
                bitrate / 1000, batchAudioBps / 1000,
                batchAudioBps == 0, a.prefs.h265(), effH,
                a.prefs.fps());
            Engine.JobSpec spec = new Engine.JobSpec();
            spec.input = info.uri;
            spec.videoBitrate = bitrate;
            spec.audioBitrate = batchAudioBps > 0
                ? batchAudioBps : 128_000;
            spec.h265 = a.prefs.h265();
            spec.capShortSide = effH < batchSide ? effH : 0;
            spec.sourceWidth = info.width;
            spec.sourceHeight = info.height;
            int[] batchSize = Logic.encodeSize(info.width,
                info.height, effH);
            spec.targetWidth = spec.capShortSide > 0
                ? batchSize[0] : 0;
            spec.targetHeight = spec.capShortSide > 0
                ? batchSize[1] : 0;
            spec.volumePercent = 100;
            spec.mute = batchAudioBps == 0;
            spec.frameRate = batchPlan != null
                    && batchPlan.outFps > 0
                ? batchPlan.outFps : a.prefs.fps();
            spec.platformName = engine.usePlatform
                ? batchPlatform(state).name : null;
            batchEstimate(a, state, item);
            persistBatch(a, state);
            final Store.VideoInfo jobInfo = info;
            final Engine.JobSpec jobSpec = spec;
            final String jobOutName = outName;
            final Long jobLimit = limit;
            enqueues.add(() -> a.executeJob(jobSpec, jobInfo,
                "Batch", jobOutName, jobLimit,
                false, new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        BatchEngine.Item it =
                            engine.items().get(index);
                        if (it.state
                                == BatchEngine.State.WAITING) {
                            engine.markRunning(it);
                        }
                        engine.markDone(it, data.outputBytes,
                            data.outputUri == null ? ""
                                : data.outputUri.toString(),
                            Boolean.TRUE.equals(data.pass) ? "PASS"
                                : Boolean.FALSE.equals(data.pass)
                                    ? "Over limit" : "");
                        persistBatch(a, state);
                        if ("Batch".equals(a.currentRoute)) {
                            rebuild.run();
                        }
                    }
                    @Override public void onError(String msg) {
                        BatchEngine.Item it =
                            engine.items().get(index);
                        if (it.state
                                == BatchEngine.State.WAITING) {
                            engine.markRunning(it);
                        }
                        if (msg != null
                                && msg.startsWith("Cancelled")) {
                            engine.markCancelled(it);
                        } else {
                            engine.markFailed(it,
                                msg == null ? "Failed." : msg);
                        }
                        persistBatch(a, state);
                        if ("Batch".equals(a.currentRoute)) {
                            rebuild.run();
                        }
                    }
                }));
        }
        persistBatch(a, state);
        a.main.post(() -> {
            for (Runnable enqueue : enqueues) enqueue.run();
            if ("Batch".equals(a.currentRoute)) rebuild.run();
        });
    }

    /**
     * Real before/after wipe: two same-timestamp frames, the after
     * frame clipped at a draggable divider. No alpha blend.
     */
    static final class WipeView extends View {
        private final MainActivity activity;
        private android.graphics.Bitmap before;
        private android.graphics.Bitmap after;
        private String beforeLabel = "Before";
        private String afterLabel = "After";
        private float fraction = 0.5f;
        // Step 25: image compare modes + synced zoom/pan.
        private int compareMode = Logic.COMPARE_MODE_WIPE;
        private float zoom = 1f;
        private float panX;
        private float panY;
        private int toggleSide;
        Runnable onZoomChanged;
        Runnable onToggleSide;
        private final android.view.ScaleGestureDetector pinch;
        private float lastTouchX;
        private float lastTouchY;
        private float downTouchX;
        private float downTouchY;
        private boolean draggingDivider;
        private boolean panning;
        private long lastTapMs;
        private final android.graphics.Paint paint =
            new android.graphics.Paint();
        private final android.graphics.Paint labelPaint =
            new android.graphics.Paint();
        private final android.graphics.Paint chipPaint =
            new android.graphics.Paint();

        WipeView(MainActivity a) {
            super(a);
            this.activity = a;
            setBackground(Ui.solid(a, 0xFF14161A, 16));
            setClipToOutline(true);
            paint.setAntiAlias(true);
            paint.setFilterBitmap(true);
            labelPaint.setColor(Color.WHITE);
            labelPaint.setTextSize(Ui.dp(a, 11.5f));
            labelPaint.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
            labelPaint.setAntiAlias(true);
            chipPaint.setColor(0xCC14161A);
            chipPaint.setAntiAlias(true);
            setContentDescription(
                "Before after wipe, drag to compare");
            pinch = new android.view.ScaleGestureDetector(a,
                new android.view.ScaleGestureDetector
                    .SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(
                            android.view.ScaleGestureDetector d) {
                        setZoomPan(zoom * d.getScaleFactor(),
                            panX, panY);
                        if (onZoomChanged != null) {
                            onZoomChanged.run();
                        }
                        return true;
                    }
                });
        }

        void setCompareMode(int mode, float wipeFraction,
                            int side) {
            compareMode = Logic.clampCompareMode(mode);
            fraction = Math.max(0.02f,
                Math.min(0.98f, wipeFraction));
            toggleSide = side == 1 ? 1 : 0;
            setContentDescription(compareMode
                == Logic.COMPARE_MODE_TOGGLE
                ? "Image compare, showing "
                    + (toggleSide == 0 ? "A" : "B")
                    + ". Tap to switch."
                : compareMode == Logic.COMPARE_MODE_SIDE
                    ? "Image compare, A and B side by side. "
                        + "Pinch to zoom both."
                    : "Before after wipe, drag to compare");
            invalidate();
        }

        void setZoomPan(float newZoom, float newPanX,
                        float newPanY) {
            zoom = Logic.clampCompareZoom(newZoom);
            panX = Logic.clampComparePan(newPanX, zoom);
            panY = Logic.clampComparePan(newPanY, zoom);
            invalidate();
        }

        float zoom() { return zoom; }
        float panX() { return panX; }
        float panY() { return panY; }
        float wipeFraction() { return fraction; }
        int toggleSide() { return toggleSide; }

        void setFrames(android.graphics.Bitmap before,
                       android.graphics.Bitmap after) {
            this.before = before;
            this.after = after;
            invalidate();
        }

        private boolean fitMode;

        /** Step 24: images fit inside the stage so a
         *  resize or a different-shape compare never
         *  cover-crops the truth away. */
        void setFitMode(boolean fit) {
            this.fitMode = fit;
            invalidate();
        }

        void setLabels(String beforeLabel, String afterLabel) {
            this.beforeLabel = beforeLabel;
            this.afterLabel = afterLabel;
            invalidate();
        }

        private void drawCover(android.graphics.Canvas canvas,
                               android.graphics.Bitmap bmp) {
            drawIn(canvas, bmp, 0, 0, getWidth(), getHeight());
        }

        /** Fit (or cover) one bitmap inside a rect with the
         *  shared zoom/pan transform applied identically to
         *  both sides, clipped to the rect. */
        private void drawIn(android.graphics.Canvas canvas,
                android.graphics.Bitmap bmp,
                float rectL, float rectT,
                float rectR, float rectB) {
            if (bmp == null) return;
            float rectW = rectR - rectL;
            float rectH = rectB - rectT;
            if (rectW <= 0 || rectH <= 0) return;
            float scale = fitMode
                ? Math.min(rectW / (float) bmp.getWidth(),
                    rectH / (float) bmp.getHeight())
                : Math.max(rectW / (float) bmp.getWidth(),
                    rectH / (float) bmp.getHeight());
            float w = bmp.getWidth() * scale * zoom;
            float h = bmp.getHeight() * scale * zoom;
            float left = rectL + (rectW - w) / 2f
                + panX * rectW;
            float top = rectT + (rectH - h) / 2f
                + panY * rectH;
            canvas.save();
            canvas.clipRect(rectL, rectT, rectR, rectB);
            canvas.drawBitmap(bmp, null,
                new android.graphics.RectF(left, top, left + w,
                    top + h), paint);
            canvas.restore();
        }

        private void drawLabel(android.graphics.Canvas canvas,
                               String label, boolean leftSide) {
            float pad = Ui.dp(activity, 8);
            float maxTw = getWidth() / 2f - Ui.dp(activity, 16);
            String text = label;
            while (text.length() > 4
                    && labelPaint.measureText(text) + pad * 2 > maxTw) {
                text = text.substring(0, text.length() - 2);
            }
            if (!text.equals(label)) text = text + "\u2026";
            label = text;
            float tw = labelPaint.measureText(label) + pad * 2;
            float x = leftSide ? Ui.dp(activity, 10)
                : getWidth() - tw - Ui.dp(activity, 10);
            float y = Ui.dp(activity, 10);
            canvas.drawRoundRect(x, y, x + tw,
                y + Ui.dp(activity, 24), Ui.dp(activity, 12),
                Ui.dp(activity, 12), chipPaint);
            canvas.drawText(label, x + pad,
                y + Ui.dp(activity, 16), labelPaint);
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (getWidth() <= 0) return;
            if (compareMode == Logic.COMPARE_MODE_SIDE) {
                float half = getWidth() / 2f;
                drawIn(canvas, before, 0, 0, half, getHeight());
                drawIn(canvas, after, half, 0, getWidth(),
                    getHeight());
                android.graphics.Paint sideLine =
                    new android.graphics.Paint();
                sideLine.setColor(Color.WHITE);
                sideLine.setStrokeWidth(Ui.dp(activity, 2.5f));
                canvas.drawLine(half, 0, half, getHeight(),
                    sideLine);
                drawLabel(canvas, beforeLabel, true);
                drawLabel(canvas, afterLabel, false);
                return;
            }
            if (compareMode == Logic.COMPARE_MODE_TOGGLE) {
                drawCover(canvas,
                    toggleSide == 0 ? before : after);
                drawLabel(canvas,
                    toggleSide == 0 ? beforeLabel : afterLabel,
                    true);
                return;
            }
            drawCover(canvas, before);
            float dividerX = fraction * getWidth();
            canvas.save();
            canvas.clipRect(dividerX, 0, getWidth(), getHeight());
            drawCover(canvas, after);
            canvas.restore();
            // Divider line and handle.
            android.graphics.Paint line = new android.graphics.Paint();
            line.setColor(Color.WHITE);
            line.setStrokeWidth(Ui.dp(activity, 2.5f));
            line.setAntiAlias(true);
            canvas.drawLine(dividerX, 0, dividerX, getHeight(), line);
            float cy = getHeight() / 2f;
            float r = Ui.dp(activity, 19);
            android.graphics.Paint handlePaint =
                new android.graphics.Paint();
            handlePaint.setAntiAlias(true);
            handlePaint.setShader(new android.graphics.LinearGradient(
                dividerX - r, cy - r, dividerX + r, cy + r,
                new int[]{Ui.ACCENT_DEEP, Ui.ACCENT_DEEP}, null,
                android.graphics.Shader.TileMode.CLAMP));
            canvas.drawCircle(dividerX, cy, r, handlePaint);
            android.graphics.Paint arrow =
                new android.graphics.Paint();
            arrow.setColor(Color.WHITE);
            arrow.setStrokeWidth(Ui.dp(activity, 2.5f));
            arrow.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            arrow.setAntiAlias(true);
            float ah = Ui.dp(activity, 6);
            canvas.drawLine(dividerX - Ui.dp(activity, 4), cy - ah,
                dividerX - Ui.dp(activity, 10), cy, arrow);
            canvas.drawLine(dividerX - Ui.dp(activity, 10), cy,
                dividerX - Ui.dp(activity, 4), cy + ah, arrow);
            canvas.drawLine(dividerX + Ui.dp(activity, 4), cy - ah,
                dividerX + Ui.dp(activity, 10), cy, arrow);
            canvas.drawLine(dividerX + Ui.dp(activity, 10), cy,
                dividerX + Ui.dp(activity, 4), cy + ah, arrow);
            drawLabel(canvas, beforeLabel, true);
            drawLabel(canvas, afterLabel, false);
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent e) {
            pinch.onTouchEvent(e);
            if (getParent() != null) {
                getParent()
                    .requestDisallowInterceptTouchEvent(true);
            }
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    downTouchX = lastTouchX = e.getX();
                    downTouchY = lastTouchY = e.getY();
                    draggingDivider = compareMode
                        == Logic.COMPARE_MODE_WIPE
                        && Math.abs(e.getX()
                            - fraction * getWidth())
                            <= Ui.dp(activity, 24);
                    panning = false;
                    long now = System.currentTimeMillis();
                    if (now - lastTapMs < 300) {
                        setZoomPan(1f, 0f, 0f);
                        if (onZoomChanged != null) {
                            onZoomChanged.run();
                        }
                        lastTapMs = 0;
                    } else {
                        lastTapMs = now;
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE: {
                    if (pinch.isInProgress()) return true;
                    if (draggingDivider) {
                        fraction = Logic.wipeFraction(
                            e.getX(), getWidth());
                        invalidate();
                        return true;
                    }
                    if (zoom > 1f) {
                        if (Math.abs(e.getX() - downTouchX)
                                > Ui.dp(activity, 6)
                            || Math.abs(e.getY() - downTouchY)
                                > Ui.dp(activity, 6)) {
                            panning = true;
                        }
                        if (panning && getWidth() > 0
                                && getHeight() > 0) {
                            setZoomPan(zoom,
                                panX + (e.getX() - lastTouchX)
                                    / getWidth(),
                                panY + (e.getY() - lastTouchY)
                                    / getHeight());
                        }
                    }
                    lastTouchX = e.getX();
                    lastTouchY = e.getY();
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP: {
                    boolean tap = Math.abs(e.getX() - downTouchX)
                            <= Ui.dp(activity, 10)
                        && Math.abs(e.getY() - downTouchY)
                            <= Ui.dp(activity, 10);
                    if (tap && !draggingDivider && !panning
                            && compareMode
                                == Logic.COMPARE_MODE_TOGGLE
                            && zoom <= 1f) {
                        toggleSide = Logic.compareToggleSide(
                            toggleSide);
                        setCompareMode(compareMode, fraction,
                            toggleSide);
                        if (onToggleSide != null) {
                            onToggleSide.run();
                        }
                    }
                    draggingDivider = false;
                    panning = false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_CANCEL:
                    draggingDivider = false;
                    panning = false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(
                                false);
                    }
                    return true;
                default:
                    return true;
            }
        }
    }

    // ------------------------------------------------------------ Result

    /** Host for playing one finished result in the Video
     *  Player (Step 29): registry tools, position tools and
     *  Make smaller all work on the result file. */
    static GalleryViewer.Host resultPlayerHost(
            MainActivity a, MainActivity.ResultData data) {
        return new GalleryViewer.Host() {
            @Override public android.graphics.Bitmap loadThumb(
                    GalleryViewer.Entry entry) {
                android.graphics.Bitmap bmp =
                    Store.thumbnail(a, entry.uri);
                return bmp != null ? bmp
                    : Artwork.forFile(entry.name, "video", 192);
            }
            @Override public android.graphics.Bitmap loadFull(
                    GalleryViewer.Entry entry) {
                return Store.thumbnail(a, entry.uri);
            }
            @Override public void share(
                    GalleryViewer.Entry entry) {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("video/mp4");
                intent.putExtra(Intent.EXTRA_STREAM, entry.uri);
                intent.addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    a.startActivity(
                        Intent.createChooser(intent, "Share"));
                } catch (Exception e) {
                    a.toast("No app found to share with.");
                }
            }
            @Override public void open(
                    GalleryViewer.Entry entry) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(entry.uri, "video/mp4");
                    intent.addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(intent);
                } catch (Exception e) {
                    a.toast("No player found.");
                }
            }
            @Override public String toolLabel(
                    GalleryViewer.Entry entry) {
                return "Use in tool";
            }
            @Override public boolean useTool(
                    GalleryViewer.Entry entry) {
                toolChooser(a, "video", entry.uri, entry.name,
                    data.outputBytes, 0);
                return true;
            }
            @Override public boolean showDelete(
                    GalleryViewer.Entry entry) {
                return false;
            }
            @Override public void delete(
                    GalleryViewer.Entry entry,
                    Runnable onDeleted) {}
            @Override public List<GalleryViewer.ToolItem> tools(
                    GalleryViewer.Entry entry, long positionMs) {
                return playerTools(a, "video", entry.uri,
                    entry.name, data.outputBytes, 0, positionMs);
            }
            @Override public List<GalleryViewer.ToolItem>
                    positionTools(GalleryViewer.Entry entry,
                                  long positionMs) {
                return Screens.positionTools(a, "video",
                    entry.uri, entry.name, data.outputBytes, 0,
                    positionMs);
            }
            @Override public boolean supportsMakeSmaller() {
                return true;
            }
            @Override public boolean makeSmaller(
                    GalleryViewer.Entry entry, long positionMs) {
                openPlayerTool(a, "video", "compressVideo",
                    entry.uri, entry.name, data.outputBytes, 0,
                    positionMs);
                return true;
            }
        };
    }

    static void result(MainActivity a, MainActivity.ResultData data) {
        LinearLayout page = Ui.column(a);
        LinearLayout col = padded(a, Ui.column(a));
        
        col.addView(Ui.spacer(a, 26));
        if (!data.celebrated) {
            data.celebrated = true;
            if (Boolean.TRUE.equals(data.pass)) a.haptic(col);
        }
        int resultPct = Logic.savedPercent(data.inputBytes,
            data.outputBytes);
        col.addView(Ui.spacedLabel(a,
            data.gif ? "GIF COMPLETE"
                : data.audio ? "AUDIO COMPLETE"
                : data.image ? "IMAGE COMPLETE"
                : "COMPRESS COMPLETE", 11,
            Ui.accentText(a.palette), 0.18f));
        col.addView(Ui.spacer(a, 7));
        TextView headline = Ui.text(a,
            Boolean.FALSE.equals(data.pass)
                ? "Done.\nOver limit."
                : resultPct > 0
                    ? "Done.\n" + resultPct + "% smaller."
                    : data.gif ? "Done.\nSaved as GIF."
                        : data.image ? "Done.\nSaved as "
                        + Logic.imageFormatName(
                            data.imageFormat) + "."
                        : data.audio ? "Done.\nSaved as "
                        + Logic.extractFormatName(Math.max(0,
                            Logic.extractFormatForName(
                                data.title))) + "."
                        : "Done.\nSaved.",
            36, a.palette.text, true);
        headline.setLineSpacing(0f, 0.98f);
        col.addView(headline);
        col.addView(Ui.spacer(a, 6));
        TextView title = Ui.text(a, data.title, 13, a.palette.muted, false);
        
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(title);
        col.addView(Ui.spacer(a, 20));

        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout head = Ui.row(a);
        TextView tool = Ui.text(a, data.tool, 12, a.palette.muted, true);
        tool.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(tool);
        if (data.pass != null) head.addView(Ui.passBadge(a, a.palette, data.pass));
        card.addView(head);
        card.addView(Ui.spacer(a, 12));
        LinearLayout sizes = Ui.row(a);
        sizes.setGravity(Gravity.CENTER);
        sizes.addView(sizeColumn(a, Logic.formatBytesUnit(data.inputBytes, "Auto"),
            "Before", false));
        TextView arrow = Ui.text(a, "  →  ", 20, a.palette.muted, false);
        sizes.addView(arrow);
        sizes.addView(sizeColumn(a, Logic.formatBytesUnit(data.outputBytes, "Auto"),
            "After, measured", true));
        sizes.addView(Ui.hSpacer(a, 18));
        int pct = Logic.savedPercent(data.inputBytes, data.outputBytes);
        sizes.addView(sizeColumn(a,
            pct >= 0 ? pct + "%" : "+" + (-pct) + "%",
            pct >= 0 ? "saved" : "bigger", false));
        card.addView(sizes);
        if (data.note != null && !data.note.isEmpty()) {
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.text(a, data.note, 12.5f, a.palette.muted, false));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 14));

        // Send Ready report: measured truth, not an estimate.
        LinearLayout sendCard = Ui.card(a, a.palette);
        LinearLayout sendHead = Ui.row(a);
        TextView sendTitle = Ui.text(a,
            data.image ? "Saved image" : "Send Ready report",
            14.5f,
            a.palette.text, true);
        sendTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sendHead.addView(sendTitle);
        sendCard.addView(sendHead);
        sendCard.addView(Ui.spacer(a, 8));
        int sendPct = Logic.smallerPercent(data.inputBytes,
            data.outputBytes);
        sendCard.addView(Ui.text(a,
            data.image
                ? Logic.imageExactSizeLine(data.inputBytes,
                        data.outputBytes)
                    + ". Saved in Pictures/ZyroCompress. "
                    + "Original untouched."
                : Logic.sendReadyLine(data.platformName,
                        data.limitBytes, data.outputBytes,
                        data.pass)
                    + " Original untouched.",
            12.5f, a.palette.muted, false));
        if (data.specLine != null && !data.specLine.isEmpty()) {
            sendCard.addView(Ui.spacer(a, 6));
            sendCard.addView(Ui.text(a, data.specLine, 12,
                a.palette.text, true));
        }
        col.addView(sendCard);

        if (data.gif && data.outputUri != null) {
            // Step 23: the result plays animated here, the
            // same file that was saved and measured.
            col.addView(Ui.spacer(a, 14));
            LinearLayout gifCard = Ui.card(a, a.palette);
            gifCard.addView(Ui.text(a, "Your GIF", 14.5f,
                a.palette.text, true));
            gifCard.addView(Ui.spacer(a, 8));
            ImageView gifView = new ImageView(a);
            gifView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            gifView.setClipToOutline(true);
            gifView.setLayoutParams(
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 220)));
            gifView.setContentDescription(
                "Animated GIF result");
            try {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.graphics.drawable.Drawable drawable =
                        android.graphics.ImageDecoder
                            .decodeDrawable(android.graphics
                                .ImageDecoder.createSource(
                                    a.getContentResolver(),
                                    data.outputUri));
                    gifView.setImageDrawable(drawable);
                    if (drawable instanceof android.graphics
                            .drawable.AnimatedImageDrawable) {
                        ((android.graphics.drawable
                            .AnimatedImageDrawable) drawable)
                            .start();
                    }
                } else {
                    java.io.InputStream in =
                        a.getContentResolver().openInputStream(
                            data.outputUri);
                    android.graphics.Bitmap frame = in == null
                        ? null
                        : android.graphics.BitmapFactory
                            .decodeStream(in);
                    if (in != null) in.close();
                    if (frame == null) {
                        throw new Exception("no frame");
                    }
                    gifView.setImageBitmap(frame);
                }
            } catch (Exception ex) {
                gifView.setBackground(Ui.gradient(a, 16));
            }
            gifCard.addView(gifView);
            if (android.os.Build.VERSION.SDK_INT < 28) {
                gifCard.addView(Ui.spacer(a, 6));
                gifCard.addView(Ui.text(a,
                    "This Android version shows the first "
                        + "frame still here; the saved GIF "
                        + "still animates.",
                    12, a.palette.muted, false));
            }
            col.addView(gifCard);
        }

        if (data.inputUri != null && data.outputUri != null
                && !data.audio && !data.gif) {
            // Step 24: image results wipe real image
            // frames (fit, upright), video results keep
            // same-timestamp frames.
            col.addView(Ui.spacer(a, 14));
            LinearLayout cmpCard = Ui.column(a);
            cmpCard.addView(Ui.text(a, "Before / after wipe", 14.5f,
                a.palette.text, true));
            cmpCard.addView(Ui.spacer(a, 10));
            WipeView wipe = new WipeView(a);
            if (data.image) wipe.setFitMode(true);
            wipe.setContentDescription(
                "Before and after compare. Drag to move the divider.");
            int wipeScreenDp = Math.round(a.getResources()
                .getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
            // Real-aspect stage (v1.14.7): portrait frames get a
            // tall bounded box, landscape fills the width. The
            // old fixed 16:9 box cover-cropped portrait frames.
            int wipeAvailDp = wipeScreenDp - Ui.SPACE_PAGE * 2;
            int[] wipeBox = Logic.compareBoxDp(wipeAvailDp, 0, 0);
            LinearLayout.LayoutParams wipeLp =
                new LinearLayout.LayoutParams(
                    Ui.dp(a, wipeBox[0]), Ui.dp(a, wipeBox[1]));
            wipeLp.gravity = Gravity.CENTER_HORIZONTAL;
            wipe.setLayoutParams(wipeLp);
            wipe.setLabels(
                Logic.wipeLabel("Before", data.inputBytes, 0, 0),
                Logic.wipeLabel("After", data.outputBytes, 0, 0));
            cmpCard.addView(wipe);
            cmpCard.addView(Ui.spacer(a, 8));
            TextView cmpLabel = Ui.text(a,
                "Drag the divider. Both frames are the same moment.",
                12, a.palette.muted, false);
            cmpCard.addView(cmpLabel);
            col.addView(cmpCard);
            // Same-timestamp frames from both files, loaded off the
            // main thread. Labels gain real resolution once read.
            a.thumbExecutor.execute(() -> {
                if (data.image) {
                    ImageEngine engine = new ImageEngine(a);
                    ImageEngine.Info inInfo = engine
                        .probeInfo(data.inputUri, "image",
                            data.inputBytes);
                    ImageEngine.Info outInfo = engine
                        .probeInfo(data.outputUri, "image",
                            data.outputBytes);
                    android.graphics.Bitmap beforeBmp = null;
                    android.graphics.Bitmap afterBmp = null;
                    try {
                        beforeBmp = engine.decodeUpright(
                            data.inputUri, 720, inInfo);
                    } catch (Exception ignored) {}
                    try {
                        afterBmp = engine.decodeUpright(
                            data.outputUri, 720, outInfo);
                    } catch (Exception ignored) {}
                    final android.graphics.Bitmap fb =
                        beforeBmp;
                    final android.graphics.Bitmap fa =
                        afterBmp;
                    a.main.post(() -> {
                        if (inInfo.width > 0
                                && inInfo.height > 0) {
                            int[] realBox = Logic
                                .compareBoxDp(wipeAvailDp,
                                    inInfo.width,
                                    inInfo.height);
                            LinearLayout.LayoutParams realLp =
                                new LinearLayout
                                    .LayoutParams(
                                        Ui.dp(a, realBox[0]),
                                        Ui.dp(a, realBox[1]));
                            realLp.gravity = Gravity
                                .CENTER_HORIZONTAL;
                            wipe.setLayoutParams(realLp);
                        }
                        wipe.setFrames(fb, fa);
                        wipe.setLabels(
                            Logic.wipeLabel("Before",
                                data.inputBytes, inInfo.width,
                                inInfo.height),
                            Logic.wipeLabel("After",
                                data.outputBytes,
                                outInfo.width,
                                outInfo.height));
                        cmpLabel.setText(
                            "Drag the divider. Before and "
                                + "after, exact sizes above.");
                    });
                    return;
                }
                Store.VideoInfo inInfo =
                    Store.videoInfo(a, data.inputUri);
                Store.VideoInfo outInfo =
                    Store.videoInfo(a, data.outputUri);
                long atMs = Logic.wipeFrameMs(
                    inInfo != null ? inInfo.durationMs : 0,
                    outInfo != null ? outInfo.durationMs : 0);
                android.graphics.Bitmap beforeBmp =
                    Store.frameAt(a, data.inputUri, atMs, 720);
                android.graphics.Bitmap afterBmp =
                    Store.frameAt(a, data.outputUri, atMs, 720);
                a.main.post(() -> {
                    int frameW = inInfo != null && inInfo.width > 0
                        ? inInfo.width
                        : beforeBmp != null ? beforeBmp.getWidth() : 0;
                    int frameH = inInfo != null && inInfo.height > 0
                        ? inInfo.height
                        : beforeBmp != null ? beforeBmp.getHeight() : 0;
                    if (frameW > 0 && frameH > 0) {
                        int[] realBox = Logic.compareBoxDp(
                            wipeAvailDp, frameW, frameH);
                        LinearLayout.LayoutParams realLp =
                            new LinearLayout.LayoutParams(
                                Ui.dp(a, realBox[0]),
                                Ui.dp(a, realBox[1]));
                        realLp.gravity = Gravity.CENTER_HORIZONTAL;
                        wipe.setLayoutParams(realLp);
                    }
                    wipe.setFrames(beforeBmp, afterBmp);
                    wipe.setLabels(
                        Logic.wipeLabel("Before", data.inputBytes,
                            inInfo != null ? inInfo.width : 0,
                            inInfo != null ? inInfo.height : 0),
                        Logic.wipeLabel("After", data.outputBytes,
                            outInfo != null ? outInfo.width : 0,
                            outInfo != null ? outInfo.height : 0));
                    cmpLabel.setText(
                        "Drag the divider. Same frame at "
                            + Logic.playerTime(atMs)
                            + " in both files.");
                });
            });
        }
        col.addView(Ui.spacer(a, 20));

        if (!data.saved) {
            col.addView(Ui.primaryButton(a, "Save to gallery", v -> {
                a.executor.execute(() -> {
                    Uri uri = a.saveResultNow(data);
                    a.main.post(() -> {
                        if (uri != null) {
                            a.toast("Saved to gallery.");
                            result(a, data);
                        } else {
                            a.toast("Could not save. Try again.");
                        }
                    });
                });
            }));
            col.addView(Ui.spacer(a, 10));
            TextView unsaved = Ui.text(a,
                "Auto-save is off, so this file is not in your gallery yet.",
                12, a.palette.muted, false);
            unsaved.setGravity(Gravity.CENTER);
            col.addView(unsaved);
            col.addView(Ui.spacer(a, 14));
        }
        int resultAudioFormat = data.audio
            ? Logic.extractFormatForName(data.title) : -1;
        String resultMime = data.gif ? "image/gif"
            : data.image ? Logic.imageFormatMime(
                data.imageFormat)
            : data.audio ? (resultAudioFormat >= 0
                ? Logic.extractMime(resultAudioFormat)
                : "audio/mp4") : "video/mp4";
        View.OnClickListener shareClick = v -> {
                if (data.outputUri == null) {
                    a.toast("File not found.");
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(resultMime);
                intent.putExtra(Intent.EXTRA_STREAM, data.outputUri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    a.startActivity(Intent.createChooser(intent, "Share"));
                } catch (Exception e) {
                    a.toast("No app found to share with.");
                }
            };
        String shareLabel = data.gif ? "Share GIF"
            : data.image ? "Share image"
            : data.audio ? "Share audio" : "Share video";
        // Step 02: Platform result gets a direct Share button
        // under the measured PASS/OVER verdict.
        if (data.platformName != null
                && !data.platformName.isEmpty()
                && data.outputUri != null) {
            col.addView(Ui.primaryButton(a,
                "Share to " + data.platformName, shareClick));
            col.addView(Ui.spacer(a, 14));
        }
        // Icon-only compact toolbar, no big Share/Open buttons.
        LinearLayout actions = Ui.row(a);
        actions.setGravity(Gravity.CENTER);
        if (data.audio && data.outputUri != null
                && data.inputUri != null) {
            // Step 30: one tap plays the audio result in
            // the real Audio Player, A/B against the
            // original at the same position.
            actions.addView(Ui.iconAction(a, a.palette, "play",
                "Play result", Ui.iconColorFor("play"), v -> {
                    boolean mergerResult =
                        "Audio Merger".equals(data.tool);
                    AudioPlayer.Track original =
                        new AudioPlayer.Track(data.inputUri,
                            mergerResult ? "First track"
                                : "Original",
                            mergerResult ? ""
                                : Logic.formatBytes(
                                    data.inputBytes),
                            0, data);
                    AudioPlayer.Track result =
                        new AudioPlayer.Track(data.outputUri,
                            (data.tool == null ? "Result"
                                : data.tool + " result"),
                            Logic.formatBytes(data.outputBytes),
                            0, data);
                    AudioPlayer.showAB(a, original, result,
                        new AudioPlayer.Host() {
                            @Override public List<
                                    GalleryViewer.ToolItem>
                                    tools(AudioPlayer.Track t) {
                                return playerTools(a, "audio",
                                    t.uri, t.name, 0,
                                    t.durationMs);
                            }
                            @Override public List<
                                    GalleryViewer.ToolItem>
                                    positionTools(
                                        AudioPlayer.Track t,
                                        long positionMs) {
                                return audioPositionTools(a,
                                    t.uri, t.name, 0,
                                    t.durationMs, positionMs);
                            }
                            @Override public void share(
                                    AudioPlayer.Track t) {
                                Intent intent = new Intent(
                                    Intent.ACTION_SEND);
                                intent.setType("audio/*");
                                intent.putExtra(
                                    Intent.EXTRA_STREAM, t.uri);
                                intent.addFlags(Intent
                                    .FLAG_GRANT_READ_URI_PERMISSION);
                                try {
                                    a.startActivity(Intent
                                        .createChooser(intent,
                                            "Share"));
                                } catch (Exception ex) {
                                    a.toast("Could not share "
                                        + "that file.");
                                }
                            }
                            @Override public void open(
                                    AudioPlayer.Track t) {
                                Intent intent = new Intent(
                                    Intent.ACTION_VIEW);
                                intent.setDataAndType(t.uri,
                                    "audio/*");
                                intent.addFlags(Intent
                                    .FLAG_GRANT_READ_URI_PERMISSION);
                                try {
                                    a.startActivity(intent);
                                } catch (Exception ex) {
                                    a.toast("No player found.");
                                }
                            }
                        });
                }));
            actions.addView(Ui.hSpacer(a, 18));
        }
        if (!data.audio && data.outputUri != null) {
            // Step 29/23: one tap plays the result in the
            // real player; a GIF result plays animated in
            // the same viewer (one call site, scope kept).
            actions.addView(Ui.iconAction(a, a.palette, "play",
                data.gif ? "Play GIF"
                    : data.image ? "View image"
                    : "Play result",
                Ui.iconColorFor("play"), v -> {
                    List<GalleryViewer.Entry> one =
                        new ArrayList<>();
                    one.add(new GalleryViewer.Entry(
                        data.outputUri,
                        data.gif
                            ? (data.title == null
                                ? "GIF result" : data.title)
                            : (data.tool == null
                                ? "Result"
                                : data.tool + " result"),
                        Logic.formatBytes(data.outputBytes),
                        !data.gif, 0, data));
                    GalleryViewer.show(a, one, 0,
                        resultPlayerHost(a, data), null);
                }));
            actions.addView(Ui.hSpacer(a, 18));
        }
        actions.addView(Ui.iconAction(a, a.palette, "share",
            shareLabel, Ui.iconColorFor("share"), shareClick));
        actions.addView(Ui.hSpacer(a, 18));
        actions.addView(Ui.iconAction(a, a.palette, "open", "Open",
            Ui.iconColorFor("open"), v -> {
                if (data.outputUri == null) {
                    a.toast("File not found."); return;
                }
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(data.outputUri, resultMime);
                    intent.addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(intent);
                } catch (Exception e) {
                    a.toast("No player found for this file.");
                }
            }));
        if (!data.audio && !data.gif) {
            actions.addView(Ui.hSpacer(a, 18));
            actions.addView(Ui.iconAction(a, a.palette, "compare",
                "Compare", Ui.iconColorFor("compare"),
                v -> {
                    if (data.image) {
                        ImageScreen.showCompare(a,
                            data.inputUri, data.outputUri);
                    } else {
                        CompareScreen.show(a,
                            data.inputUri, data.outputUri,
                            "Original", "Result");
                    }
                }));
        }
        actions.addView(Ui.hSpacer(a, 18));
        actions.addView(Ui.iconAction(a, a.palette, "home", "Home",
            Ui.iconColorFor("home"), v -> a.showMain("Home")));
        col.addView(actions);
        if (data.outputUri != null) {
            col.addView(Ui.spacer(a, 14));
            TextView useTool = Ui.tonalButton(a, a.palette,
                "Use in another tool", v -> {
                    Store.HistoryEntry entry =
                        new Store.HistoryEntry();
                    entry.title = data.title;
                    entry.tool = data.tool;
                    entry.outputBytes = data.outputBytes;
                    entry.outputUri = data.outputUri.toString();
                    showOutputUseInTool(a, entry);
                });
            useTool.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(a, Ui.TOUCH_MIN)));
            col.addView(useTool);
        }
        // Step 12: a finished cut offers Ringtone and Fade
        // on the saved file, one tap each.
        if (data.audio && data.outputUri != null
                && ("Trim Audio".equals(data.tool)
                    || "Audio Cutter".equals(data.tool)
                    || "Ringtone".equals(data.tool))) {
            col.addView(Ui.spacer(a, 10));
            LinearLayout cutNext = Ui.row(a);
            TextView ringtoneBtn = Ui.tonalButton(a, a.palette,
                "Set as ringtone",
                v -> ringtoneScreen(a, data.outputUri, 0));
            ringtoneBtn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    Ui.dp(a, Ui.TOUCH_MIN), 1f));
            cutNext.addView(ringtoneBtn);
            cutNext.addView(Ui.hSpacer(a, 10));
            TextView fadeBtn = Ui.tonalButton(a, a.palette,
                "Ringtone".equals(data.tool)
                    ? "Fade this tone" : "Fade this cut",
                v -> fadeScreen(a, data.outputUri, 0));
            fadeBtn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    Ui.dp(a, Ui.TOUCH_MIN), 1f));
            cutNext.addView(fadeBtn);
            col.addView(cutNext);
            if ("Ringtone".equals(data.tool)) {
                col.addView(Ui.spacer(a, 10));
                TextView resetBtn = Ui.tonalButton(a,
                    a.palette, "Open Reset Tone",
                    v -> ResetToneScreen.show(a));
                resetBtn.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                col.addView(resetBtn);
            }
        }
        col.addView(Ui.spacer(a, 8));
        TextView actionHint = Ui.text(a,
            (data.image ? "View  \u00B7  " : "Play  \u00B7  ")
            + "Share  \u00B7  Open" + (!data.audio && !data.gif
                ? "  ·  Compare" : "") + "  ·  Home",
            11.5f, a.palette.muted, false);
        actionHint.setGravity(Gravity.CENTER);
        col.addView(actionHint);

        page.addView(a.scroll(col));
        // Result is a real stack entry (v1.13.0): Back returns
        // one step to the setup/tool that made it, and Compare
        // opened from here returns here. Files/Home stay as
        // explicit buttons, never a forced Back jump.
        // A finished ToolJob progress screen is not a step
        // worth returning to; drop it so Result Back lands on
        // the setup/tool that started the job.
        if (a.currentRoute != null
                && a.currentRoute.startsWith("ToolJob:")) {
            a.currentRoute = "ResultPending";
        }
        a.enterSubScreen("Result:" + data.outputUri,
            () -> result(a, data));
        a.setScreen(page);
    }

    static View sizeColumn(MainActivity a, String value, String label,
                           boolean gradient) {
        LinearLayout col = Ui.column(a);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView v = gradient ? Ui.gradientText(a, a.palette, value, 24)
            : Ui.text(a, value, 20, a.palette.text, true);
        v.setGravity(Gravity.CENTER);
        col.addView(v);
        TextView l = Ui.text(a, label, 11, a.palette.muted, false);
        l.setGravity(Gravity.CENTER);
        col.addView(l);
        return col;
    }

    // ------------------------------------------------------------ Compare

    /** Step 25: Compare lives in its own screen and
     *  controller (two Media3 ExoPlayers, one shared
     *  clock, Side by side / Wipe / Toggle). The old
     *  two-VideoView screen is retired. */
    static void compare(MainActivity a, Uri original,
                        Uri compressed) {
        CompareScreen.show(a, original, compressed);
    }

}
