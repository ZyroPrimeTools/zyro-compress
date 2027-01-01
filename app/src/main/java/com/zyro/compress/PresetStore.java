package com.zyro.compress;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Step 26 Presets: the ONE versioned preset store.
 *
 * Before this, presets were two unversioned pipe strings
 * (qualityPresets / targetPresets) with no tool, no id, no
 * default and no built-in flag, and only Compress setup could
 * use them. This store keeps presets per tool as validated
 * setting values, migrates the legacy lists without losing
 * them, and exports/imports one versioned JSON file.
 *
 * Pure Java (no Android imports) so run-tests.sh verifies
 * migration, validation and round trip on the JVM. The JSON
 * reader/writer is deliberately small and strict: a malformed
 * or future-version file is refused whole, never half-applied.
 */
public final class PresetStore {
    private PresetStore() {}

    public static final int FORMAT_VERSION = 1;
    public static final int MAX_NAME = 40;
    public static final int MAX_PRESETS = 500;
    public static final int MAX_IMPORT_BYTES = 2_000_000;

    // -------------------------------------------------- schema

    public static final int T_INT = 0;
    public static final int T_DOUBLE = 1;
    public static final int T_BOOL = 2;
    public static final int T_TEXT = 3;

    public static final class Field {
        public final String key;
        public final String label;
        public final int type;
        public final double min;
        public final double max;
        /** Plain range helper shown under the edit field. */
        public final String helper;
        /** Allowed text values, empty = any short text. */
        public final String[] options;

        Field(String key, String label, int type, double min,
                double max, String helper, String... options) {
            this.key = key; this.label = label; this.type = type;
            this.min = min; this.max = max; this.helper = helper;
            this.options = options;
        }
    }

    private static Field i(String k, String l, int min, int max,
            String h) {
        return new Field(k, l, T_INT, min, max, h);
    }
    private static Field d(String k, String l, double min,
            double max, String h) {
        return new Field(k, l, T_DOUBLE, min, max, h);
    }
    private static Field b(String k, String l) {
        return new Field(k, l, T_BOOL, 0, 1, "On or off");
    }
    private static Field t(String k, String l, String... opts) {
        return new Field(k, l, T_TEXT, 0, 0,
            opts.length > 0 ? "One of: " + join(opts, ", ")
                : "Short text", opts);
    }
    private static String join(String[] a, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : a) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }

    /** Tools with real preset-able settings, registry order.
     *  Smart Scan, Reset Tone, Presets and Activity have no
     *  setup settings, so they honestly have no group. */
    public static final String[] TOOL_IDS = {
        "compressVideo", "platform", "custom", "batch",
        "videoCutter", "videoMerger", "videoSpeed", "codec",
        "resize", "videoConverter", "audioCutter",
        "audioMerger", "toM4a", "audioSpeed", "audioCompress",
        "volume", "fade", "cover", "ringtone", "batchAudio",
        "gif", "image", "compare",
    };

    public static boolean isPresetTool(String toolId) {
        if (toolId == null) return false;
        for (String id : TOOL_IDS) if (id.equals(toolId)) return true;
        return false;
    }

    public static List<Field> schema(String toolId) {
        List<Field> f = new ArrayList<>();
        if (toolId == null) return f;
        switch (toolId) {
            case "compressVideo":
                f.add(t("quality", "Quality",
                    "Smallest", "Balanced", "High"));
                f.add(i("height", "Height (0 = original)", 0, 4320,
                    "0 = original, up to 4320"));
                f.add(i("fps", "Framerate (0 = original)", 0, 240,
                    "0 = original, up to 240"));
                f.add(i("audioKbps", "Audio kbps", 32, 512,
                    "32 to 512"));
                f.add(b("h265", "H.265 when available"));
                f.add(b("mute", "Mute sound"));
                break;
            case "platform":
                f.add(t("platform", "Platform"));
                f.add(i("height", "Height (0 = original)", 0, 4320,
                    "0 = original, up to 4320"));
                f.add(i("fps", "Framerate (0 = original)", 0, 240,
                    "0 = original, up to 240"));
                f.add(i("sizePercent", "Size percent", 5, 100,
                    "5 to 100"));
                f.add(i("audioKbps", "Audio kbps", 32, 512,
                    "32 to 512"));
                break;
            case "custom":
                f.add(d("targetMb", "Target size (MB)", 0.1, 8000,
                    "0.1 to 8000 MB, decimal"));
                f.add(t("quality", "Quality",
                    "Smallest", "Balanced", "High"));
                break;
            case "batch":
                f.add(b("usePlatform", "Fit a platform limit"));
                f.add(t("platformName", "Platform"));
                f.add(t("quality", "Quality",
                    "Smallest", "Balanced", "High"));
                f.add(b("pauseOnLowBattery",
                    "Pause on low battery"));
                break;
            case "videoCutter":
                f.add(b("losslessTrim", "Fast copy when possible"));
                break;
            case "videoMerger":
                f.add(i("canvas", "Output size choice", 0, 5,
                    "0 Auto, 1 First clip, 2 16:9, 3 9:16, "
                        + "4 1:1, 5 720p"));
                f.add(i("fit", "Fit choice", 0, 1,
                    "0 Bars, 1 Blurred fill"));
                break;
            case "videoSpeed":
                f.add(d("speed", "Speed", 0.1, 4, "0.1x to 4x"));
                f.add(b("ramp", "Only a selected part"));
                f.add(b("mute", "Mute sound"));
                break;
            case "codec":
                f.add(i("codec", "Codec", 0, 2,
                    "0 H.264, 1 H.265, 2 AV1 if available"));
                f.add(t("quality", "Quality",
                    "Original", "High", "Balanced", "Smallest"));
                f.add(i("bitrateKbps", "Bitrate kbps (0 = auto)",
                    0, 100000, "0 = auto"));
                f.add(i("height", "Height (0 = original)", 0, 4320,
                    "0 = original, up to 4320"));
                f.add(b("hdrKeep", "Keep HDR"));
                break;
            case "resize":
                f.add(i("kind", "Size choice", 0, 2,
                    "0 Preset, 1 Percent, 2 Custom"));
                f.add(i("height", "Preset height", 0, 2160,
                    "0, or 360, 480, 720, 1080, 1440, 2160"));
                f.add(i("percent", "Percent", 0, 100, "1 to 100"));
                f.add(i("mode", "Fit choice", 0, 2,
                    "0 Fit, 1 Crop, 2 Pad"));
                f.add(b("lock", "Lock shape"));
                f.add(i("customW", "Custom width", 0, 7680,
                    "Even pixels"));
                f.add(i("customH", "Custom height", 0, 4320,
                    "Even pixels"));
                break;
            case "videoConverter":
            case "toM4a":
            case "batchAudio":
                f.add(i("format", "Format", 0, 3,
                    "0 M4A, 1 WAV, 2 Opus, 3 MP3"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                f.add(b("copy", "Fast copy when possible"));
                break;
            case "audioCutter":
                f.add(i("mode", "Cut choice", 1, 2,
                    "1 Fast copy, 2 Exact cut"));
                f.add(i("fadeMs", "Edge fade (ms)", 0, 50,
                    "0, 10, 25 or 50"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                break;
            case "audioMerger":
                f.add(i("joinMode", "Join choice", 0, 1,
                    "0 Gap, 1 Crossfade"));
                f.add(i("gapMs", "Gap (ms)", 0, 10000,
                    "0 to 10000"));
                f.add(i("crossfadeMs", "Crossfade (ms)", 0, 10000,
                    "0 to 10000"));
                f.add(b("loudness", "Match loudness"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                f.add(i("rate", "Sample rate (0 = auto)", 0, 48000,
                    "0 = auto, 44100 or 48000"));
                f.add(i("channels", "Channels (0 = auto)", 0, 2,
                    "0 auto, 1 mono, 2 stereo"));
                break;
            case "audioSpeed":
                f.add(d("speed", "Speed", 0.1, 4, "0.1x to 4x"));
                f.add(i("pitch", "Pitch (semitones)", -12, 12,
                    "-12 to +12"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                break;
            case "audioCompress":
                f.add(i("mode", "Choice", 0, 1,
                    "0 Preset cards, 1 Target size"));
                f.add(i("preset", "Preset card", 0, 2,
                    "0 Voice, 1 Music, 2 Smallest"));
                f.add(i("customKbps", "Custom kbps", 16, 512,
                    "16 to 512"));
                f.add(b("customMono", "Custom mono"));
                f.add(d("targetMb", "Target size (MB)", 0, 8000,
                    "0 = not used, up to 8000 MB"));
                break;
            case "volume":
                f.add(i("mode", "Choice", 0, 1,
                    "0 Volume, 1 Normalize"));
                f.add(i("percent", "Volume percent", 10, 200,
                    "10 to 200"));
                f.add(d("targetLufs", "Target LUFS", -40, -5,
                    "-40 to -5"));
                f.add(b("limiter", "Limiter"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                break;
            case "fade":
                f.add(i("fadeInMs", "Fade in (ms)", 0, 15000,
                    "0 to 15000"));
                f.add(i("fadeOutMs", "Fade out (ms)", 0, 15000,
                    "0 to 15000"));
                f.add(i("curve", "Curve", 0, 2,
                    "0 Linear, 1 Exponential, 2 Smooth"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                break;
            case "cover":
                f.add(i("convertFormat", "Convert first to", 0, 3,
                    "0 M4A, 3 MP3"));
                break;
            case "ringtone":
                f.add(b("fadeOn", "Soft fade"));
                f.add(i("type", "Tone type", 1, 4,
                    "1 Ringtone, 2 Notification, 4 Alarm"));
                f.add(i("kbps", "Audio kbps", 32, 512, "32 to 512"));
                break;
            case "gif":
                f.add(i("fps", "Frames per second", 1, 30,
                    "1 to 30"));
                f.add(i("width", "Width", 160, 1280,
                    "160 to 1280"));
                f.add(i("colors", "Colours", 16, 256, "16 to 256"));
                f.add(i("ditherMode", "Dithering", 0, 2,
                    "0 Off, 1 Smooth, 2 Ordered"));
                f.add(i("targetMb", "Target MB (0 = none)", 0, 100,
                    "0 = no target"));
                f.add(i("loop", "Loop choice", 0, 2,
                    "0 Forever, 1 Once, 2 Repeat 3"));
                f.add(i("speedTenths", "Speed x10", 5, 20,
                    "5 = 0.5x, 10 = 1x, 20 = 2x"));
                break;
            case "image":
                f.add(i("tab", "Tab", 0, 3,
                    "0 Compress, 1 Resize, 2 Convert, 3 Compare"));
                f.add(b("targetMode", "Target size"));
                f.add(i("preset", "Compress preset", 0, 2,
                    "0 High, 1 Balanced, 2 Smallest"));
                f.add(i("quality", "Quality", 1, 100, "1 to 100"));
                f.add(i("maxEdge", "Long edge", 320, 12000,
                    "320 to 12000"));
                f.add(i("format", "Format", 0, 4,
                    "0 JPEG, 1 PNG, 2 WebP, 3 AVIF, 4 Auto"));
                f.add(i("resizeEdge", "Resize long edge", 0, 12000,
                    "0 = percent"));
                f.add(i("convertFormat", "Convert format", 0, 3,
                    "0 JPEG, 1 PNG, 2 WebP, 3 AVIF"));
                f.add(i("convertQuality", "Convert quality", 1, 100,
                    "1 to 100"));
                f.add(b("lossless", "Lossless WebP"));
                f.add(i("exifPolicy", "Photo details", 0, 2,
                    "0 Keep, 1 Remove location, 2 Remove all"));
                break;
            case "compare":
                f.add(i("mode", "Mode", 0, 2,
                    "0 Side by side, 1 Wipe, 2 Toggle"));
                f.add(i("soundMode", "Sound", 0, 2,
                    "0 A, 1 B, 2 Mute"));
                f.add(b("loop", "Loop"));
                break;
            default:
                break;
        }
        return f;
    }

    public static Field field(String toolId, String key) {
        for (Field f : schema(toolId)) {
            if (f.key.equals(key)) return f;
        }
        return null;
    }

    // -------------------------------------------------- model

    public static final class Preset {
        public String id = "";
        public String toolId = "";
        public String name = "";
        public boolean builtin;
        public final Map<String, String> values =
            new LinkedHashMap<>();

        public Preset copy() {
            Preset p = new Preset();
            p.id = id; p.toolId = toolId; p.name = name;
            p.builtin = builtin;
            p.values.putAll(values);
            return p;
        }
        public String get(String key, String fallback) {
            String v = values.get(key);
            return v == null ? fallback : v;
        }
        public int getInt(String key, int fallback) {
            try {
                return Integer.parseInt(values.get(key).trim());
            } catch (Exception e) { return fallback; }
        }
        public double getDouble(String key, double fallback) {
            try {
                return Double.parseDouble(values.get(key).trim());
            } catch (Exception e) { return fallback; }
        }
        public boolean getBool(String key, boolean fallback) {
            String v = values.get(key);
            if (v == null) return fallback;
            return "true".equals(v) || "1".equals(v);
        }
        /** Plain settings summary, schema order, max useful. */
        public String summary() {
            StringBuilder sb = new StringBuilder();
            for (Field f : schema(toolId)) {
                String v = values.get(f.key);
                if (v == null || v.isEmpty()) continue;
                if (sb.length() > 0) sb.append(" · ");
                sb.append(f.label).append(' ')
                    .append(displayValue(f, v));
                if (sb.length() > 110) break;
            }
            return sb.length() == 0 ? "No settings saved"
                : sb.toString();
        }
    }

    static String displayValue(Field f, String v) {
        if (f.type == T_BOOL) {
            return ("true".equals(v) || "1".equals(v))
                ? "on" : "off";
        }
        return v;
    }

    public static final class Data {
        public final List<Preset> presets = new ArrayList<>();
        /** toolId -> preset id chosen as default. */
        public final Map<String, String> defaults =
            new LinkedHashMap<>();
        public int nextId = 1;

        public List<Preset> forTool(String toolId) {
            List<Preset> out = new ArrayList<>();
            for (Preset p : presets) {
                if (p.toolId.equals(toolId)) out.add(p);
            }
            return out;
        }
        public Preset byId(String id) {
            if (id == null) return null;
            for (Preset p : presets) if (p.id.equals(id)) return p;
            return null;
        }
        public Preset defaultFor(String toolId) {
            Preset p = byId(defaults.get(toolId));
            return p != null && p.toolId.equals(toolId) ? p : null;
        }
        public boolean isDefault(Preset p) {
            return p != null && p.id.equals(defaults.get(p.toolId));
        }
    }

    // -------------------------------------------------- names

    /** Clean display name: trimmed, single spaces, capped.
     *  Pipe/newline are removed by collapsing whitespace;
     *  unicode names survive (export is JSON). */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        String s = raw.replace('|', ' ')
            .replaceAll("\\s+", " ").trim();
        if (s.length() > MAX_NAME) {
            s = s.substring(0, MAX_NAME).trim();
        }
        return s;
    }

    static String nameKey(String name) {
        return cleanName(name).toLowerCase(Locale.ROOT);
    }

    /** Null when the name can be used in this tool. */
    public static String nameError(Data data, String toolId,
            String name, String exceptId) {
        String clean = cleanName(name);
        if (clean.isEmpty()) return "Give the preset a name.";
        if (name != null && name.trim().length() > MAX_NAME) {
            return "Name is too long. Keep it under "
                + MAX_NAME + " characters.";
        }
        for (Preset p : data.forTool(toolId)) {
            if (exceptId != null && exceptId.equals(p.id)) continue;
            if (nameKey(p.name).equals(nameKey(clean))) {
                return "\"" + p.name
                    + "\" already exists for this tool.";
            }
        }
        return null;
    }

    /** Unique copy name: "Name copy", "Name copy 2", ... */
    public static String copyName(Data data, String toolId,
            String base) {
        String clean = cleanName(base);
        String candidate = cleanName(clean + " copy");
        int n = 2;
        while (nameError(data, toolId, candidate, null) != null) {
            candidate = cleanName(clean + " copy " + n);
            n++;
            if (n > 999) break;
        }
        return candidate;
    }

    // -------------------------------------------------- values

    /** Validate + normalise values against the tool schema.
     *  Returns an error in plain words, or null and fills out.
     *  Unknown keys are dropped, never stored blind. */
    public static String validateValues(String toolId,
            Map<String, String> in, Map<String, String> out) {
        if (!isPresetTool(toolId)) {
            return "That tool cannot use presets.";
        }
        if (in == null || in.isEmpty()) {
            return "No settings to save.";
        }
        for (Field f : schema(toolId)) {
            String raw = in.get(f.key);
            if (raw == null) continue;
            raw = raw.trim();
            if (raw.isEmpty()) continue;
            switch (f.type) {
                case T_INT: {
                    double v;
                    try { v = Double.parseDouble(raw); }
                    catch (Exception e) {
                        return f.label + " must be a number.";
                    }
                    if (v != Math.floor(v) || Double.isNaN(v)) {
                        return f.label + " must be a whole number.";
                    }
                    if (v < f.min || v > f.max) {
                        return f.label + " must be between "
                            + trim(f.min) + " and " + trim(f.max)
                            + ".";
                    }
                    out.put(f.key, String.valueOf((int) v));
                    break;
                }
                case T_DOUBLE: {
                    double v;
                    try { v = Double.parseDouble(raw); }
                    catch (Exception e) {
                        return f.label + " must be a number.";
                    }
                    if (Double.isNaN(v) || Double.isInfinite(v)
                            || v < f.min || v > f.max) {
                        return f.label + " must be between "
                            + trim(f.min) + " and " + trim(f.max)
                            + ".";
                    }
                    out.put(f.key, trim(v));
                    break;
                }
                case T_BOOL: {
                    if ("true".equals(raw) || "1".equals(raw)
                            || "on".equalsIgnoreCase(raw)) {
                        out.put(f.key, "true");
                    } else if ("false".equals(raw)
                            || "0".equals(raw)
                            || "off".equalsIgnoreCase(raw)) {
                        out.put(f.key, "false");
                    } else {
                        return f.label + " must be on or off.";
                    }
                    break;
                }
                default: {
                    String v = cleanName(raw);
                    if (v.isEmpty()) {
                        return f.label + " cannot be empty.";
                    }
                    if (f.options.length > 0) {
                        boolean ok = false;
                        for (String o : f.options) {
                            if (o.equalsIgnoreCase(v)) {
                                v = o; ok = true; break;
                            }
                        }
                        if (!ok) {
                            return f.label + " must be one of: "
                                + join(f.options, ", ") + ".";
                        }
                    }
                    out.put(f.key, v);
                    break;
                }
            }
        }
        if (out.isEmpty()) return "No settings to save.";
        return null;
    }

    static String trim(double v) {
        if (v == Math.floor(v) && Math.abs(v) < 1e15) {
            return String.valueOf((long) v);
        }
        String s = String.format(Locale.US, "%.4f", v);
        while (s.contains(".") && s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    // -------------------------------------------------- built-ins

    static String slug(String name) {
        return name.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");
    }

    static Preset builtin(String toolId, String name,
            String... kv) {
        Preset p = new Preset();
        p.id = "builtin:" + toolId + ":" + slug(name);
        p.toolId = toolId;
        p.name = name;
        p.builtin = true;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            p.values.put(kv[i], kv[i + 1]);
        }
        return p;
    }

    /** Factory built-ins. Legacy quality/target defaults are
     *  part of these (platform High/Medium/Low, custom sizes)
     *  so migration and restore agree. */
    public static List<Preset> builtins() {
        List<Preset> out = new ArrayList<>();
        out.add(builtin("compressVideo", "Balanced",
            "quality", "Balanced", "height", "1080", "fps", "30",
            "audioKbps", "192", "h265", "true", "mute", "false"));
        out.add(builtin("compressVideo", "Smallest",
            "quality", "Smallest", "height", "720", "fps", "30",
            "audioKbps", "128", "h265", "true", "mute", "false"));
        out.add(builtin("compressVideo", "Best quality",
            "quality", "High", "height", "0", "fps", "0",
            "audioKbps", "320", "h265", "false", "mute", "false"));
        for (Logic.QualityPreset q
                : Logic.defaultQualityPresets()) {
            out.add(builtin("platform", q.name,
                "platform", "WhatsApp",
                "height", String.valueOf(q.height),
                "fps", String.valueOf(q.fps),
                "sizePercent", String.valueOf(q.sizePercent),
                "audioKbps", String.valueOf(q.audioKbps)));
        }
        for (Logic.TargetPreset t : Logic.defaultTargetPresets()) {
            out.add(builtin("custom", t.name,
                "targetMb", trim(t.sizeMb),
                "quality", "Balanced"));
        }
        out.add(builtin("batch", "WhatsApp balanced",
            "usePlatform", "true", "platformName", "WhatsApp",
            "quality", "Balanced", "pauseOnLowBattery", "true"));
        out.add(builtin("batch", "Best quality",
            "usePlatform", "false", "platformName", "WhatsApp",
            "quality", "High", "pauseOnLowBattery", "true"));
        out.add(builtin("videoCutter", "Fast copy",
            "losslessTrim", "true"));
        out.add(builtin("videoCutter", "Exact cut",
            "losslessTrim", "false"));
        out.add(builtin("videoMerger", "Auto blurred",
            "canvas", "0", "fit", "1"));
        out.add(builtin("videoMerger", "16:9 bars",
            "canvas", "2", "fit", "0"));
        out.add(builtin("videoSpeed", "1.5x",
            "speed", "1.5", "ramp", "false", "mute", "false"));
        out.add(builtin("videoSpeed", "2x muted",
            "speed", "2", "ramp", "false", "mute", "true"));
        out.add(builtin("videoSpeed", "Slow 0.5x",
            "speed", "0.5", "ramp", "false", "mute", "false"));
        out.add(builtin("codec", "Compatible H.264",
            "codec", "0", "quality", "Original",
            "bitrateKbps", "0", "height", "0", "hdrKeep", "true"));
        out.add(builtin("codec", "Smaller H.265",
            "codec", "1", "quality", "Original",
            "bitrateKbps", "0", "height", "0", "hdrKeep", "true"));
        out.add(builtin("resize", "720p fit",
            "kind", "0", "height", "720", "percent", "0",
            "mode", "0", "lock", "true",
            "customW", "0", "customH", "0"));
        out.add(builtin("resize", "Half size",
            "kind", "1", "height", "0", "percent", "50",
            "mode", "0", "lock", "true",
            "customW", "0", "customH", "0"));
        out.add(builtin("videoConverter", "M4A 192k",
            "format", "0", "kbps", "192", "copy", "true"));
        out.add(builtin("videoConverter", "MP3 192k",
            "format", "3", "kbps", "192", "copy", "false"));
        out.add(builtin("audioCutter", "Exact, no click",
            "mode", "2", "fadeMs", "25", "kbps", "192"));
        out.add(builtin("audioCutter", "Fast copy",
            "mode", "1", "fadeMs", "0", "kbps", "192"));
        out.add(builtin("audioMerger", "Clean join",
            "joinMode", "0", "gapMs", "0", "crossfadeMs", "2000",
            "loudness", "false", "kbps", "192",
            "rate", "0", "channels", "0"));
        out.add(builtin("audioMerger", "Crossfade 2s",
            "joinMode", "1", "gapMs", "0", "crossfadeMs", "2000",
            "loudness", "true", "kbps", "192",
            "rate", "0", "channels", "0"));
        out.add(builtin("toM4a", "M4A 192k",
            "format", "0", "kbps", "192", "copy", "true"));
        out.add(builtin("toM4a", "MP3 192k",
            "format", "3", "kbps", "192", "copy", "false"));
        out.add(builtin("audioSpeed", "1.5x",
            "speed", "1.5", "pitch", "0", "kbps", "192"));
        out.add(builtin("audioSpeed", "2x",
            "speed", "2", "pitch", "0", "kbps", "192"));
        out.add(builtin("audioCompress", "Voice",
            "mode", "0", "preset", "0", "customKbps", "96",
            "customMono", "false", "targetMb", "0"));
        out.add(builtin("audioCompress", "Music",
            "mode", "0", "preset", "1", "customKbps", "96",
            "customMono", "false", "targetMb", "0"));
        out.add(builtin("audioCompress", "Smallest",
            "mode", "0", "preset", "2", "customKbps", "96",
            "customMono", "false", "targetMb", "0"));
        out.add(builtin("volume", "Normalize streaming",
            "mode", "1", "percent", "100", "targetLufs", "-14",
            "limiter", "true", "kbps", "192"));
        out.add(builtin("volume", "Louder 150%",
            "mode", "0", "percent", "150", "targetLufs", "-14",
            "limiter", "true", "kbps", "192"));
        out.add(builtin("fade", "Smooth 3s",
            "fadeInMs", "3000", "fadeOutMs", "3000",
            "curve", "2", "kbps", "192"));
        out.add(builtin("fade", "Quick 1s",
            "fadeInMs", "1000", "fadeOutMs", "1000",
            "curve", "2", "kbps", "192"));
        out.add(builtin("cover", "Convert to M4A",
            "convertFormat", "0"));
        out.add(builtin("cover", "Convert to MP3",
            "convertFormat", "3"));
        out.add(builtin("ringtone", "Ringtone fade",
            "fadeOn", "true", "type", "1", "kbps", "192"));
        out.add(builtin("ringtone", "Notification",
            "fadeOn", "true", "type", "2", "kbps", "192"));
        out.add(builtin("batchAudio", "M4A 192k",
            "format", "0", "kbps", "192", "copy", "true"));
        out.add(builtin("batchAudio", "MP3 192k",
            "format", "3", "kbps", "192", "copy", "false"));
        out.add(builtin("gif", "Balanced",
            "fps", "12", "width", "480", "colors", "256",
            "ditherMode", "1", "targetMb", "0",
            "loop", "0", "speedTenths", "10"));
        out.add(builtin("gif", "Small",
            "fps", "8", "width", "320", "colors", "64",
            "ditherMode", "0", "targetMb", "0",
            "loop", "0", "speedTenths", "10"));
        out.add(builtin("gif", "Sharp",
            "fps", "15", "width", "640", "colors", "256",
            "ditherMode", "1", "targetMb", "0",
            "loop", "0", "speedTenths", "10"));
        out.add(builtin("image", "Balanced",
            "tab", "0", "targetMode", "false", "preset", "1",
            "quality", "82", "maxEdge", "2560", "format", "4",
            "resizeEdge", "1920", "convertFormat", "2",
            "convertQuality", "90", "lossless", "false",
            "exifPolicy", "1"));
        out.add(builtin("image", "High quality",
            "tab", "0", "targetMode", "false", "preset", "0",
            "quality", "92", "maxEdge", "4096", "format", "4",
            "resizeEdge", "1920", "convertFormat", "2",
            "convertQuality", "92", "lossless", "false",
            "exifPolicy", "1"));
        out.add(builtin("compare", "Wipe",
            "mode", "1", "soundMode", "0", "loop", "true"));
        out.add(builtin("compare", "Side by side",
            "mode", "0", "soundMode", "0", "loop", "true"));
        return out;
    }

    public static Preset builtinById(String id) {
        for (Preset p : builtins()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /** Add missing built-ins only. Edited built-ins are kept
     *  exactly as the user left them. Returns how many added. */
    public static int restoreBuiltins(Data data) {
        int added = 0;
        for (Preset b : builtins()) {
            if (data.byId(b.id) != null) continue;
            Preset p = b.copy();
            // A user preset may already use this name in the
            // tool; restore under a copy name, never clash.
            if (nameError(data, p.toolId, p.name, null) != null) {
                p.name = copyName(data, p.toolId, p.name);
            }
            data.presets.add(p);
            added++;
        }
        return added;
    }

    /** Reset one built-in to factory values. */
    public static boolean resetBuiltin(Data data, String id) {
        Preset current = data.byId(id);
        Preset factory = builtinById(id);
        if (current == null || factory == null) return false;
        current.values.clear();
        current.values.putAll(factory.values);
        return true;
    }

    // -------------------------------------------------- migration

    /**
     * First-run data: built-ins for every tool, with the
     * legacy quality/target lists folded in. A legacy entry
     * matching a factory default keeps that built-in (with the
     * user's edited values); any other legacy entry becomes a
     * user preset. Nothing the user saved is dropped.
     * legacyQuality/legacyTarget are the old encoded strings,
     * or null when the key was never written.
     */
    public static Data migrate(String legacyQuality,
            String legacyTarget) {
        Data data = new Data();
        data.presets.addAll(builtins());
        if (legacyQuality != null) {
            // Written before: the list is the truth, even when
            // empty (delete-all stays deleted for this group).
            removeTool(data, "platform");
            for (String line : legacyQuality.split("\n")) {
                Logic.QualityPreset q =
                    Logic.QualityPreset.decode(line.trim());
                if (q == null) continue;
                Preset p = new Preset();
                p.toolId = "platform";
                p.name = cleanName(q.name);
                Preset factory = builtinById(
                    "builtin:platform:" + slug(p.name));
                p.builtin = factory != null;
                p.id = factory != null ? factory.id
                    : nextUserId(data, "platform");
                p.values.put("platform", "WhatsApp");
                p.values.put("height", String.valueOf(q.height));
                p.values.put("fps", String.valueOf(q.fps));
                p.values.put("sizePercent",
                    String.valueOf(q.sizePercent));
                p.values.put("audioKbps",
                    String.valueOf(q.audioKbps));
                addMigrated(data, p);
            }
        }
        if (legacyTarget != null) {
            removeTool(data, "custom");
            for (String line : legacyTarget.split("\n")) {
                Logic.TargetPreset t =
                    Logic.TargetPreset.decode(line.trim());
                if (t == null || t.sizeMb <= 0) continue;
                Preset p = new Preset();
                p.toolId = "custom";
                p.name = cleanName(t.name);
                Preset factory = builtinById(
                    "builtin:custom:" + slug(p.name));
                p.builtin = factory != null;
                p.id = factory != null ? factory.id
                    : nextUserId(data, "custom");
                p.values.put("targetMb", trim(t.sizeMb));
                p.values.put("quality", "Balanced");
                addMigrated(data, p);
            }
        }
        return data;
    }

    static void removeTool(Data data, String toolId) {
        data.presets.removeIf(p -> p.toolId.equals(toolId));
        data.defaults.remove(toolId);
    }

    static void addMigrated(Data data, Preset p) {
        if (p.name.isEmpty()) p.name = "Preset";
        if (nameError(data, p.toolId, p.name, null) != null) {
            p.name = copyName(data, p.toolId, p.name);
        }
        if (data.byId(p.id) != null) {
            p.id = nextUserId(data, p.toolId);
            p.builtin = false;
        }
        data.presets.add(p);
    }

    static String nextUserId(Data data, String toolId) {
        return "user:" + toolId + ":" + (data.nextId++);
    }

    // -------------------------------------------------- operations

    /** Add a user preset. Returns error or null; on success
     *  the created preset is appended to created[0] if given. */
    public static String add(Data data, String toolId,
            String name, Map<String, String> values,
            Preset[] created) {
        if (data.presets.size() >= MAX_PRESETS) {
            return "Too many presets. Delete some first.";
        }
        String err = nameError(data, toolId, name, null);
        if (err != null) return err;
        Map<String, String> clean = new LinkedHashMap<>();
        err = validateValues(toolId, values, clean);
        if (err != null) return err;
        Preset p = new Preset();
        p.id = nextUserId(data, toolId);
        p.toolId = toolId;
        p.name = cleanName(name);
        p.builtin = false;
        p.values.putAll(clean);
        data.presets.add(p);
        if (created != null && created.length > 0) created[0] = p;
        return null;
    }

    /** Edit name + values in place, stable id kept. */
    public static String edit(Data data, String id, String name,
            Map<String, String> values) {
        Preset p = data.byId(id);
        if (p == null) return "That preset is gone.";
        String err = nameError(data, p.toolId, name, id);
        if (err != null) return err;
        Map<String, String> clean = new LinkedHashMap<>();
        err = validateValues(p.toolId, values, clean);
        if (err != null) return err;
        p.name = cleanName(name);
        p.values.clear();
        p.values.putAll(clean);
        return null;
    }

    /** Duplicate directly below the original. */
    public static Preset duplicate(Data data, String id) {
        Preset src = data.byId(id);
        if (src == null
                || data.presets.size() >= MAX_PRESETS) return null;
        Preset p = src.copy();
        p.id = nextUserId(data, src.toolId);
        p.builtin = false;
        p.name = copyName(data, src.toolId, src.name);
        int at = data.presets.indexOf(src);
        data.presets.add(at + 1, p);
        return p;
    }

    /** Delete; deleting the default clears the default.
     *  Returns true when a default was cleared. */
    public static boolean delete(Data data, String id) {
        Preset p = data.byId(id);
        if (p == null) return false;
        boolean wasDefault = data.isDefault(p);
        if (wasDefault) data.defaults.remove(p.toolId);
        data.presets.remove(p);
        return wasDefault;
    }

    public static boolean setDefault(Data data, String id) {
        Preset p = data.byId(id);
        if (p == null) return false;
        data.defaults.put(p.toolId, p.id);
        return true;
    }

    public static void clearDefault(Data data, String toolId) {
        data.defaults.remove(toolId);
    }

    // -------------------------------------------------- JSON

    public static String exportJson(Data data) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"app\": \"Zyro Compress\",\n");
        sb.append("  \"kind\": \"zyro-presets\",\n");
        sb.append("  \"version\": ").append(FORMAT_VERSION)
            .append(",\n");
        sb.append("  \"nextId\": ").append(data.nextId)
            .append(",\n");
        sb.append("  \"defaults\": {");
        boolean first = true;
        for (Map.Entry<String, String> e
                : data.defaults.entrySet()) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(quote(e.getKey())).append(": ")
                .append(quote(e.getValue()));
        }
        sb.append("},\n  \"presets\": [\n");
        for (int i = 0; i < data.presets.size(); i++) {
            Preset p = data.presets.get(i);
            sb.append("    {\"id\": ").append(quote(p.id))
                .append(", \"tool\": ").append(quote(p.toolId))
                .append(", \"name\": ").append(quote(p.name))
                .append(", \"builtin\": ").append(p.builtin)
                .append(", \"values\": {");
            boolean fv = true;
            for (Map.Entry<String, String> e
                    : p.values.entrySet()) {
                if (!fv) sb.append(", ");
                fv = false;
                sb.append(quote(e.getKey())).append(": ")
                    .append(quote(e.getValue()));
            }
            sb.append("}}");
            if (i + 1 < data.presets.size()) sb.append(',');
            sb.append('\n');
        }
        sb.append("  ]\n}\n");
        return sb.toString();
    }

    static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format(
                                Locale.US, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
        }
        return sb.append('"').toString();
    }

    public static final class ImportResult {
        public Data data;
        public String error;
        public int skippedUnknownTool;
        public int skippedInvalid;
    }

    /** Strict parse of an export file. Any structural problem
     *  or a newer version refuses the whole file. */
    public static ImportResult parseImport(String text) {
        ImportResult r = new ImportResult();
        if (text == null || text.trim().isEmpty()) {
            r.error = "That file is empty.";
            return r;
        }
        if (text.length() > MAX_IMPORT_BYTES) {
            r.error = "That file is too large to be presets.";
            return r;
        }
        Object root;
        try {
            JsonParser parser = new JsonParser(text);
            root = parser.parseValue();
            parser.skipWs();
            if (!parser.atEnd()) throw new Exception("trailing");
        } catch (Exception e) {
            r.error = "That is not a Zyro presets file.";
            return r;
        }
        if (!(root instanceof Map)) {
            r.error = "That is not a Zyro presets file.";
            return r;
        }
        Map<?, ?> map = (Map<?, ?>) root;
        if (!"zyro-presets".equals(map.get("kind"))) {
            r.error = "That is not a Zyro presets file.";
            return r;
        }
        double version = num(map.get("version"), -1);
        if (version < 1) {
            r.error = "That presets file has no version.";
            return r;
        }
        if (version > FORMAT_VERSION) {
            r.error = "That presets file is from a newer app "
                + "version. Update Zyro Compress first.";
            return r;
        }
        Object listObj = map.get("presets");
        if (!(listObj instanceof List)) {
            r.error = "That presets file has no presets.";
            return r;
        }
        List<?> list = (List<?>) listObj;
        if (list.size() > MAX_PRESETS) {
            r.error = "That file has too many presets.";
            return r;
        }
        Data data = new Data();
        data.nextId = Math.max(1,
            (int) num(map.get("nextId"), 1));
        for (Object o : list) {
            if (!(o instanceof Map)) {
                r.skippedInvalid++;
                continue;
            }
            Map<?, ?> m = (Map<?, ?>) o;
            String toolId = str(m.get("tool"));
            if (!isPresetTool(toolId)) {
                r.skippedUnknownTool++;
                continue;
            }
            String name = cleanName(str(m.get("name")));
            Map<String, String> raw = new LinkedHashMap<>();
            Object vals = m.get("values");
            if (vals instanceof Map) {
                for (Map.Entry<?, ?> e
                        : ((Map<?, ?>) vals).entrySet()) {
                    raw.put(String.valueOf(e.getKey()),
                        String.valueOf(e.getValue()));
                }
            }
            Map<String, String> clean = new LinkedHashMap<>();
            if (name.isEmpty()
                    || validateValues(toolId, raw, clean)
                        != null) {
                r.skippedInvalid++;
                continue;
            }
            Preset p = new Preset();
            p.toolId = toolId;
            p.name = name;
            p.builtin = Boolean.TRUE.equals(m.get("builtin"))
                && builtinById(str(m.get("id"))) != null;
            String fileId = str(m.get("id"));
            // Keep a well-formed user id so exported defaults
            // still point at the same preset after re-import;
            // anything else is re-minted, never trusted blind.
            boolean keepId = p.builtin
                || fileId.matches("user:[a-zA-Z]+:[0-9]+");
            p.id = keepId ? fileId : nextUserId(data, toolId);
            if (!p.builtin && keepId) {
                try {
                    int n = Integer.parseInt(
                        fileId.substring(
                            fileId.lastIndexOf(':') + 1));
                    if (n >= data.nextId) data.nextId = n + 1;
                } catch (Exception ignored) {}
            }
            p.values.putAll(clean);
            if (data.byId(p.id) != null) {
                p.id = nextUserId(data, toolId);
                p.builtin = false;
            }
            if (nameError(data, toolId, p.name, null) != null) {
                p.name = copyName(data, toolId, p.name);
            }
            data.presets.add(p);
        }
        Object defs = map.get("defaults");
        if (defs instanceof Map) {
            for (Map.Entry<?, ?> e
                    : ((Map<?, ?>) defs).entrySet()) {
                String toolId = String.valueOf(e.getKey());
                // Defaults in a file name presets by id; only
                // built-in ids survive re-import exactly, user
                // ids were re-minted above, so match by tool +
                // exported id when it is a built-in, else skip.
                Preset p = data.byId(String.valueOf(e.getValue()));
                if (p != null && p.toolId.equals(toolId)) {
                    data.defaults.put(toolId, p.id);
                }
            }
        }
        r.data = data;
        return r;
    }

    static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
    static double num(Object o, double fallback) {
        if (o instanceof Number) {
            return ((Number) o).doubleValue();
        }
        try { return Double.parseDouble(String.valueOf(o)); }
        catch (Exception e) { return fallback; }
    }

    public static final int IMPORT_SKIP = 0;
    public static final int IMPORT_REPLACE = 1;
    public static final int IMPORT_COPIES = 2;

    public static final class MergeResult {
        public int added;
        public int skipped;
        public int replaced;
    }

    /** Merge imported presets into current data. Conflict =
     *  same tool + same name (case-insensitive). Never silent:
     *  the caller shows counts before/after. */
    public static MergeResult mergeImport(Data data,
            Data incoming, int mode) {
        MergeResult r = new MergeResult();
        for (Preset src : incoming.presets) {
            Preset clash = null;
            for (Preset p : data.forTool(src.toolId)) {
                if (nameKey(p.name).equals(nameKey(src.name))) {
                    clash = p;
                    break;
                }
            }
            if (clash == null) {
                Preset p = src.copy();
                if (data.byId(p.id) != null) {
                    p.id = nextUserId(data, p.toolId);
                    p.builtin = false;
                }
                data.presets.add(p);
                r.added++;
            } else if (mode == IMPORT_SKIP) {
                r.skipped++;
            } else if (mode == IMPORT_REPLACE) {
                clash.values.clear();
                clash.values.putAll(src.values);
                r.replaced++;
            } else {
                Preset p = src.copy();
                p.id = nextUserId(data, p.toolId);
                p.builtin = false;
                p.name = copyName(data, p.toolId, src.name);
                data.presets.add(p);
                r.added++;
            }
            if (data.presets.size() >= MAX_PRESETS) break;
        }
        // Imported defaults apply only where the exact preset
        // (built-in id) now exists and no default is set yet,
        // so an import never silently changes a default.
        for (Map.Entry<String, String> e
                : incoming.defaults.entrySet()) {
            if (data.defaults.containsKey(e.getKey())) continue;
            Preset p = data.byId(e.getValue());
            if (p != null && p.toolId.equals(e.getKey())) {
                data.defaults.put(e.getKey(), p.id);
            }
        }
        return r;
    }

    /** How many incoming presets clash by tool+name. */
    public static int importConflicts(Data data, Data incoming) {
        int n = 0;
        for (Preset src : incoming.presets) {
            for (Preset p : data.forTool(src.toolId)) {
                if (nameKey(p.name).equals(nameKey(src.name))) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    // -------------------------------------------------- JSON parser

    static final class JsonParser {
        private final String s;
        private int pos;
        JsonParser(String s) { this.s = s; }
        boolean atEnd() { return pos >= s.length(); }
        void skipWs() {
            while (pos < s.length()
                    && Character.isWhitespace(s.charAt(pos))) pos++;
        }
        Object parseValue() throws Exception {
            skipWs();
            if (atEnd()) throw new Exception("eof");
            char c = s.charAt(pos);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't') { expect("true"); return Boolean.TRUE; }
            if (c == 'f') {
                expect("false"); return Boolean.FALSE;
            }
            if (c == 'n') { expect("null"); return null; }
            return parseNumber();
        }
        void expect(String word) throws Exception {
            if (!s.startsWith(word, pos)) {
                throw new Exception("bad literal");
            }
            pos += word.length();
        }
        Map<String, Object> parseObject() throws Exception {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            skipWs();
            if (!atEnd() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                if (atEnd() || s.charAt(pos) != ':') {
                    throw new Exception("colon");
                }
                pos++;
                map.put(key, parseValue());
                skipWs();
                if (atEnd()) throw new Exception("eof object");
                char c = s.charAt(pos++);
                if (c == '}') return map;
                if (c != ',') throw new Exception("comma");
            }
        }
        List<Object> parseArray() throws Exception {
            List<Object> list = new ArrayList<>();
            pos++; // [
            skipWs();
            if (!atEnd() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (atEnd()) throw new Exception("eof array");
                char c = s.charAt(pos++);
                if (c == ']') return list;
                if (c != ',') throw new Exception("comma");
            }
        }
        String parseString() throws Exception {
            if (atEnd() || s.charAt(pos) != '"') {
                throw new Exception("string");
            }
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) break;
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length()) {
                                throw new Exception("unicode");
                            }
                            sb.append((char) Integer.parseInt(
                                s.substring(pos, pos + 4), 16));
                            pos += 4;
                            break;
                        default:
                            throw new Exception("escape");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new Exception("unterminated string");
        }
        Double parseNumber() throws Exception {
            int start = pos;
            while (pos < s.length()
                    && "-+0123456789.eE".indexOf(
                        s.charAt(pos)) >= 0) {
                pos++;
            }
            if (start == pos) throw new Exception("number");
            return Double.parseDouble(s.substring(start, pos));
        }
    }
}
