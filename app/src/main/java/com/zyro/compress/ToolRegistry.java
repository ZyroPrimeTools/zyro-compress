package com.zyro.compress;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Step 28 shared base: the ONE tool registry every screen
 * reads from (Home inventory check, player tool menus, share /
 * open-with chooser). Before this, Home, Logic.playerTools and
 * the share chooser each kept their own list and they drifted:
 * player menus missed Custom, Video Merger, Batch Audio,
 * Compare, Audio Merger and To M4A, and share accepted video
 * only. A tool is added or renamed here once; menus follow.
 *
 * Pure Java (no Android imports) so run-tests.sh can verify
 * completeness on the JVM. Steps 01-27 each give their tool a
 * real engine class on this base; the registry entry stays.
 */
public final class ToolRegistry {
    private ToolRegistry() {}

    // Accepted media kinds (bit flags; a tool may take two,
    // e.g. Resize takes video and image).
    public static final int VIDEO = 1;
    public static final int AUDIO = 2;
    public static final int IMAGE = 4;
    public static final int NONE = 0;

    public static final class ToolDef {
        public final int step;        // 01-27 program step
        public final String id;       // stable id, never renamed
        public final String name;     // English UI name
        public final String icon;     // Ui icon family name
        public final int kinds;       // VIDEO|AUDIO|IMAGE flags
        public final boolean multi;   // takes many files at once
        public final boolean pro;     // Pro pill (testing-open)
        /** Opens from a player / share chooser with the file
         *  already in hand. Library-wide tools (Smart Scan
         *  finds largest videos, Reset Tone, Presets,
         *  Activity) are false: they do not act on one file. */
        public final boolean fileTool;

        ToolDef(int step, String id, String name, String icon,
                int kinds, boolean multi, boolean pro,
                boolean fileTool) {
            this.step = step; this.id = id; this.name = name;
            this.icon = icon; this.kinds = kinds;
            this.multi = multi; this.pro = pro;
            this.fileTool = fileTool;
        }

        public boolean accepts(int kind) {
            return kind != NONE && (kinds & kind) != 0;
        }
    }

    private static ToolDef t(int step, String id, String name,
            String icon, int kinds, boolean multi, boolean pro,
            boolean fileTool) {
        return new ToolDef(step, id, name, icon, kinds, multi,
            pro, fileTool);
    }

    /** All 27 tools, in owner program order 01-27. */
    public static final List<ToolDef> TOOLS;
    static {
        List<ToolDef> list = new ArrayList<>();
        list.add(t(1, "compressVideo", "Compress Video",
            "compressVideo", VIDEO, false, false, true));
        list.add(t(2, "platform", "Platform",
            "platform", VIDEO, false, false, true));
        list.add(t(3, "custom", "Custom",
            "custom", VIDEO, false, true, true));
        list.add(t(4, "scan", "Smart Scan",
            "scan", VIDEO, true, false, false));
        list.add(t(5, "batch", "Batch",
            "batch", VIDEO, true, false, true));
        list.add(t(6, "videoCutter", "Video Cutter",
            "videoCutter", VIDEO, false, false, true));
        list.add(t(7, "videoMerger", "Video Merger",
            "videoMerger", VIDEO, true, true, true));
        list.add(t(8, "videoSpeed", "Video Speed",
            "videoSpeed", VIDEO, false, false, true));
        list.add(t(9, "codec", "Video Codec",
            "codec", VIDEO, false, false, true));
        list.add(t(10, "resize", "Resize",
            "resize", VIDEO | IMAGE, false, false, true));
        list.add(t(11, "videoConverter", "Video Converter",
            "videoToAudio", VIDEO, false, false, true));
        list.add(t(12, "audioCutter", "Audio Cutter",
            "audioCutter", AUDIO, false, false, true));
        list.add(t(13, "audioMerger", "Audio Merger",
            "audioMerger", AUDIO, true, true, true));
        list.add(t(14, "toM4a", "To M4A",
            "toM4a", AUDIO, true, false, true));
        list.add(t(15, "audioSpeed", "Audio Speed",
            "audioSpeed", AUDIO, false, false, true));
        list.add(t(16, "audioCompress", "Compress Audio",
            "audioCompress", AUDIO, true, false, true));
        list.add(t(17, "volume", "Volume",
            "volume", AUDIO, false, false, true));
        list.add(t(18, "fade", "Fade",
            "fade", AUDIO, false, true, true));
        list.add(t(19, "cover", "Cover",
            "cover", AUDIO, false, true, true));
        list.add(t(20, "ringtone", "Ringtone",
            "ringtone", AUDIO, false, false, true));
        list.add(t(21, "resetTone", "Reset Tone",
            "resetTone", NONE, false, true, false));
        // Batch Audio converts many VIDEOS to audio (checked in
        // Screens.openBatchConvert: it picks videos), so it is
        // a video-input multi tool, not an audio-input one.
        list.add(t(22, "batchAudio", "Batch Audio",
            "batchAudio", VIDEO, true, true, true));
        list.add(t(23, "gif", "GIF",
            "gif", VIDEO, false, true, true));
        list.add(t(24, "image", "Image",
            "image", IMAGE, true, false, true));
        // Compare is the video pair screen (original beside
        // compressed). Image compare lives in the image viewer
        // and is added by Screens as an extra row, not a tool.
        list.add(t(25, "compare", "Compare",
            "compare", VIDEO, true, false, true));
        list.add(t(26, "presets", "Presets",
            "presets", NONE, false, true, false));
        list.add(t(27, "activity", "Activity",
            "activity", NONE, false, false, false));
        TOOLS = Collections.unmodifiableList(list);
    }

    public static ToolDef byId(String id) {
        if (id == null) return null;
        for (ToolDef d : TOOLS) if (d.id.equals(id)) return d;
        return null;
    }

    /** Kind flag from a mime type, NONE when not media we take. */
    public static int kindFromMime(String mime) {
        if (mime == null) return NONE;
        String m = mime.trim().toLowerCase(java.util.Locale.ROOT);
        if (m.startsWith("video/")) return VIDEO;
        if (m.startsWith("audio/")) return AUDIO;
        if (m.startsWith("image/")) return IMAGE;
        return NONE;
    }

    /** Kind flag from the player kind word used across the app. */
    public static int kindFromWord(String kind) {
        if ("video".equals(kind)) return VIDEO;
        if ("audio".equals(kind)) return AUDIO;
        if ("image".equals(kind)) return IMAGE;
        return NONE;
    }

    public static String kindWord(int kind) {
        if (kind == VIDEO) return "video";
        if (kind == AUDIO) return "audio";
        if (kind == IMAGE) return "image";
        return "";
    }

    /**
     * Tools for one file already in hand (player menu, share /
     * open-with chooser): every file tool accepting this kind,
     * registry order. Multi tools are included: they open
     * seeded with this file and let the user add more, so
     * nothing that can use the file is missed.
     */
    public static List<ToolDef> fileTools(int kind) {
        List<ToolDef> out = new ArrayList<>();
        if (kind == NONE) return out;
        for (ToolDef d : TOOLS) {
            if (d.fileTool && d.accepts(kind)) out.add(d);
        }
        return out;
    }

    /**
     * Tools for a share/open-with of {@code count} files of one
     * kind. One file: same as the player menu. Many files: only
     * multi tools of that kind (Compare takes exactly a pair).
     * Empty means no honest tool exists for that share yet
     * (e.g. many images: there is no batch image tool), and the
     * caller must say so instead of faking one.
     */
    public static List<ToolDef> shareTools(int kind, int count) {
        if (count <= 1) return fileTools(kind);
        List<ToolDef> out = new ArrayList<>();
        if (kind == NONE) return out;
        for (ToolDef d : TOOLS) {
            if (!d.fileTool || !d.multi || !d.accepts(kind)) {
                continue;
            }
            if ("compare".equals(d.id) && count != 2) continue;
            out.add(d);
        }
        return out;
    }
}
