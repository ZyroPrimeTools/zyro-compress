package com.zyro.compress;

import java.util.Locale;

/** Pure logic: target size maths, PASS check, formatting. Unit tested. */
public final class Logic {
    private Logic() {}

    public static final int MIN_VIDEO_BITRATE = 80_000;
    public static final double SAFE_MARGIN = 0.96;

    public static final class Platform {
        public final String name;
        public final double limitMb;
        public Platform(String name, double limitMb) {
            this.name = name; this.limitMb = limitMb;
        }
        public long limitBytes() { return Math.round(limitMb * 1024 * 1024); }
        public String label() {
            if (limitMb >= 1024) return name + " " + trimNum(limitMb / 1024) + " GB";
            return name + " " + trimNum(limitMb) + " MB";
        }
    }

    public static final Platform[] PLATFORMS = {
        new Platform("WhatsApp", 16),
        new Platform("Discord", 20),
        new Platform("Email", 25),
        new Platform("TikTok", 72),
        new Platform("YT Shorts", 256),
        new Platform("X", 512),
        new Platform("Instagram", 650),
        new Platform("Telegram", 2048),
    };

    /**
     * Social platforms for the Platform Pass hero card. Email is a
     * send target in setup, but it is not a social platform, so it
     * never appears in the hero icon row.
     */
    public static Platform[] socialPlatforms() {
        java.util.List<Platform> out = new java.util.ArrayList<>();
        for (Platform p : PLATFORMS) {
            if (!"Email".equals(p.name)) out.add(p);
        }
        return out.toArray(new Platform[0]);
    }

    public static Platform platformByName(String name) {
        if (name != null) {
            for (Platform p : PLATFORMS) {
                if (p.name.equals(name)) return p;
            }
        }
        return PLATFORMS[0];
    }

    // -------------------------------------------------- feel: haptics + motion

    /** Two haptics closer than this are one action, never a double buzz. */
    public static final long HAPTIC_DEDUPE_MS = 160;

    public static boolean shouldEmitHaptic(long lastMs, long nowMs) {
        return lastMs <= 0 || nowMs - lastMs >= HAPTIC_DEDUPE_MS;
    }

    /** Premium motion stays short. Reduced motion means no travel. */
    public static int motionDurationMs(boolean reduceMotion, int normalMs) {
        if (reduceMotion) return 0;
        return Math.max(90, Math.min(340, normalMs));
    }

    /**
     * Screen swap policy after the v1.2.0 ghosting bug. A refresh is
     * an instant in-place swap and a navigation animates only the new
     * screen, so two content screens are never alive together and a
     * cancelled animation can never leave a translucent old screen.
     */
    public static int screenMotionMs(boolean refresh, boolean reduceMotion) {
        if (refresh || reduceMotion) return 0;
        return 160;
    }

    // -------------------------------------- v1.3.1 ghost/blink policy
    // Researched Android practice, applied app-wide: a cancelled
    // ViewPropertyAnimator never runs its end action and leaves the
    // view at whatever partial alpha/scale it reached, so content
    // alpha is never animated at all. Screens, sheets and the message
    // pill travel a few dp at full opacity; press scale is small and
    // only on small controls, because scaling a large card blurs its
    // text and reveals the backdrop at its edges on hold.

    /** Content, sheet and pill alpha: always fully opaque. */
    public static final float CONTENT_ALPHA = 1f;
    /** Navigation travel in dp, translation only, never a fade. */
    public static final int NAV_TRAVEL_DP = 10;
    public static final int BACK_TRAVEL_DP = 14;
    /** Press scale for small controls only. Large surfaces: 1f. */
    public static final float PRESS_SCALE_SMALL = 0.985f;
    public static final float PRESS_SCALE_LARGE = 1f;
    public static final int PRESS_SCALE_MAX_WIDTH_DP = 240;
    public static final int PRESS_SCALE_MAX_HEIGHT_DP = 76;

    public static float pressScaleFor(int widthDp, int heightDp) {
        if (widthDp <= 0 || heightDp <= 0) return PRESS_SCALE_LARGE;
        return widthDp <= PRESS_SCALE_MAX_WIDTH_DP
            && heightDp <= PRESS_SCALE_MAX_HEIGHT_DP
            ? PRESS_SCALE_SMALL : PRESS_SCALE_LARGE;
    }

    /** Resting transform every animator cancel/end must restore. */
    public static final float REST_ALPHA = 1f;
    public static final float REST_SCALE = 1f;
    public static final float REST_TRANSLATION = 0f;

    /**
     * Double-tap guard for one-shot actions (picker, dialog, back,
     * job start). Scoped per action, monotonic clock at call sites.
     * Legitimate rapid tab switching is guarded by state instead,
     * never by this timer.
     */
    public static final long TAP_DEBOUNCE_MS = 450;

    public static boolean shouldAcceptTap(long lastMs, long nowMs) {
        return lastMs <= 0 || nowMs - lastMs >= TAP_DEBOUNCE_MS;
    }

    /** Player play/pause toggle guard against double-tap flipping. */
    public static final long TOGGLE_DEBOUNCE_MS = 300;

    public static boolean shouldAcceptToggle(long lastMs, long nowMs) {
        return lastMs <= 0 || nowMs - lastMs >= TOGGLE_DEBOUNCE_MS;
    }

    // -------------------------------------- v1.3.2 Files header policy
    // The summary sits in a slim frame beside the filter chips, in
    // the space the second chip row leaves empty, top and bottom
    // aligned with the two chip rows. One header block, no big card
    // under the filters and no wasted space. Narrow screens stack
    // the same slim frame under the chips instead of squeezing text.
    public static final int FILES_CHIP_HEIGHT_DP = 38;
    public static final int FILES_CHIP_GAP_DP = 8;
    public static final int FILES_HEADER_MIN_SIDE_DP = 340;
    public static final int FILES_EMPTY_TOP_DP = 12;
    public static final int FILES_EMPTY_ICON_DP = 48;

    /** Height of the two filter rows: the summary frame matches it. */
    public static int filesSummaryHeightDp() {
        return FILES_CHIP_HEIGHT_DP * 2 + FILES_CHIP_GAP_DP;
    }

    public static boolean filesHeaderSideBySide(int widthDp) {
        return widthDp >= FILES_HEADER_MIN_SIDE_DP;
    }

    // -------------------------------------- v1.3.4 Files redesign
    // User screenshot: summary text ellipsised ("0 finished...",
    // "Saved..."), PASS orphaned on a third chip row, oversized
    // empty card over half a screen of nothing. The redesign is a
    // full-width slim summary strip, an equal 3x2 filter grid (no
    // orphan chip, every label measured to fit), and a compact
    // horizontal empty card. Text is never ellipsised here: labels
    // auto-size down within a tested floor instead of clipping.
    public static final int FILES_PAGE_PAD_DP = 20;
    public static final int FILES_FILTER_COLUMNS = 3;
    public static final int FILES_FILTER_COUNT = 6;
    public static final int FILES_GRID_CHIP_HEIGHT_DP = 48;
    public static final int FILES_GRID_GAP_DP = 8;
    public static final int FILES_SUMMARY_STRIP_HEIGHT_DP = 80;
    public static final int FILES_SUMMARY_ICON_DP = 38;
    public static final int FILES_EMPTY_CARD_MAX_DP = 136;
    public static final float FILES_CHIP_MAX_SP = 12.5f;
    public static final float FILES_CHIP_MIN_SP = 10.5f;

    /** Rows in the equal filter grid. Six filters, three columns. */
    public static int filesFilterRows() {
        return (FILES_FILTER_COUNT + FILES_FILTER_COLUMNS - 1)
            / FILES_FILTER_COLUMNS;
    }

    /** True when the last grid row is full, so no chip hangs alone. */
    public static boolean filesFilterGridBalanced() {
        return FILES_FILTER_COUNT % FILES_FILTER_COLUMNS == 0;
    }

    /** Width of one equal grid chip at a given screen width. */
    public static int filesGridChipWidthDp(int screenWidthDp) {
        int content = screenWidthDp - FILES_PAGE_PAD_DP * 2;
        return (content - FILES_GRID_GAP_DP
            * (FILES_FILTER_COLUMNS - 1)) / FILES_FILTER_COLUMNS;
    }

    /**
     * Conservative text width estimate in dp: bold sans averages
     * about 0.62 of the point size per character. Used only to
     * prove labels fit before shipping, never to truncate them.
     */
    public static double filesTextWidthDp(String label, float sizeSp) {
        return label.length() * sizeSp * 0.62;
    }

    /** Longest filter label fits its equal chip at this width. */
    public static boolean filesChipLabelFits(int screenWidthDp) {
        int inner = filesGridChipWidthDp(screenWidthDp) - 12;
        return filesTextWidthDp("Compressed", FILES_CHIP_MIN_SP) <= inner;
    }

    /**
     * Text column left in the summary strip after icon, gaps and
     * card padding. Full width is what stops the ellipsising the
     * old side frame caused.
     */
    public static int filesSummaryTextWidthDp(int screenWidthDp,
                                              boolean clearButton) {
        int content = screenWidthDp - FILES_PAGE_PAD_DP * 2 - 28;
        int used = FILES_SUMMARY_ICON_DP + 11
            + (clearButton ? 92 : 0);
        return content - used;
    }

    /** Count and saved lines fit whole at this width, no ellipsis. */
    public static boolean filesSummaryTextFits(int screenWidthDp) {
        int w = filesSummaryTextWidthDp(screenWidthDp, true);
        int savedW = filesSummaryTextWidthDp(screenWidthDp, false);
        return filesTextWidthDp("128 finished jobs", 10.5f) <= w
            && filesTextWidthDp("1.2 GB saved \u00b7 Newest first",
                10.5f) <= savedW;
    }

    /** Whole header height: strip, gap, two chip rows. */
    public static int filesHeaderHeightDp() {
        return FILES_SUMMARY_STRIP_HEIGHT_DP + 12
            + filesFilterRows() * FILES_GRID_CHIP_HEIGHT_DP
            + (filesFilterRows() - 1) * FILES_GRID_GAP_DP;
    }

    // -------------------------------------------------- encode geometry

    /** The side resolution labels mean: 1080x2400 is a 1080p video. */
    public static int shortSide(int width, int height) {
        if (width <= 0) return Math.max(0, height);
        if (height <= 0) return width;
        return Math.min(width, height);
    }

    public static String resolutionLabel(int width, int height) {
        int side = shortSide(width, height);
        if (side >= 2160) return "4K";
        if (side >= 1440) return "1440p";
        if (side >= 1080) return "1080p";
        if (side >= 720) return "720p";
        if (side >= 480) return "480p";
        if (side > 0) return side + "p";
        return "Video";
    }

    private static int evenDown(double value) {
        int v = (int) Math.floor(value);
        if (v % 2 != 0) v--;
        return Math.max(2, v);
    }

    /**
     * Exact encoder size for a resolution cap. The cap limits the
     * short side, aspect is preserved, nothing is upscaled and both
     * sides are even. The old height-only scaling turned a portrait
     * 1080x2400 screen recording into a narrow 486x1080 frame, which
     * some phone encoders reject with a frame processing error.
     */
    public static int[] encodeSize(int srcWidth, int srcHeight,
                                   int capShortSide) {
        int w = srcWidth > 0 ? srcWidth : 1280;
        int h = srcHeight > 0 ? srcHeight : 720;
        int side = shortSide(w, h);
        double scale = capShortSide > 0 && side > capShortSide
            ? (double) capShortSide / side : 1.0;
        return new int[]{evenDown(w * scale), evenDown(h * scale)};
    }

    /** One encoder attempt in the automatic fallback chain. */
    public static final class FallbackStep {
        public final boolean h265;
        public final int capShortSide; // 0 = original size
        public final int frameRate;    // 0 = original frame rate
        public final int volumePercent;
        public final String label;
        // v1.3.4: the old chain only changed codec and output size.
        // Every retry kept the same bitrate, audio, crop and the
        // same hardware decoder, so a video the phone decoder
        // rejects at 1080x2340 failed every attempt identically.
        public final int audioBitrate;
        public final boolean mute;
        public final boolean softwareCodec;
        public final boolean hdrSdr;
        public final boolean clearEffects;
        FallbackStep(boolean h265, int cap, int fps, int volume,
                     String label) {
            this(h265, cap, fps, volume, label, 128_000, false,
                false, false, false);
        }
        FallbackStep(boolean h265, int cap, int fps, int volume,
                     String label, int audioBitrate, boolean mute,
                     boolean softwareCodec, boolean hdrSdr,
                     boolean clearEffects) {
            this.h265 = h265; this.capShortSide = cap;
            this.frameRate = fps; this.volumePercent = volume;
            this.label = label; this.audioBitrate = audioBitrate;
            this.mute = mute; this.softwareCodec = softwareCodec;
            this.hdrSdr = hdrSdr; this.clearEffects = clearEffects;
        }
        String key() {
            return h265 + "/" + capShortSide + "/" + frameRate
                + "/" + volumePercent + "/" + audioBitrate + "/" + mute
                + "/" + softwareCodec + "/" + hdrSdr + "/" + clearEffects;
        }
    }

    /**
     * Attempts from the user's chosen settings down to the safest
     * setting this phone is likely to accept. Output size alone
     * cannot fix a decoder that rejects the source size and rate
     * (1080x2340 is the known case), so later steps also switch to
     * the software decoder and encoder, cap frame rate, normalise
     * audio, then mute, clear crop and speed effects, and force
     * HDR input to SDR. Duplicates are removed.
     */
    public static java.util.List<FallbackStep> fallbackSteps(
            boolean h265, int capShortSide, int frameRate,
            int volumePercent, int srcWidth, int srcHeight,
            boolean removeVideo) {
        java.util.List<FallbackStep> out = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        addStep(out, seen, new FallbackStep(h265, capShortSide,
            frameRate, volumePercent, "Chosen settings"));
        if (removeVideo) {
            addStep(out, seen, new FallbackStep(false, 0, 0, 100,
                "Safe audio settings", 128_000, false, false,
                false, true));
            addStep(out, seen, new FallbackStep(false, 0, 0, 100,
                "Software audio decoder", 96_000, false, true,
                false, true));
            return out;
        }
        int effectiveCap = capShortSide > 0 ? capShortSide
            : shortSide(srcWidth, srcHeight);
        addStep(out, seen, new FallbackStep(false, capShortSide, 0, 100,
            "H.264 compatible", 128_000, false, false, false, false));
        int safeCap = Math.min(effectiveCap > 0 ? effectiveCap : 720, 720);
        addStep(out, seen, new FallbackStep(false, safeCap, 30, 100,
            "H.264 " + safeCap + "p safe decoder", 128_000, false,
            true, true, false));
        addStep(out, seen, new FallbackStep(false, safeCap, 30, 100,
            "H.264 " + safeCap + "p no audio", 128_000, true,
            true, true, true));
        for (int cap : new int[]{480, 360}) {
            if (cap < safeCap) {
                addStep(out, seen, new FallbackStep(false, cap,
                    cap == 360 ? 24 : 30, 100,
                    "H.264 " + cap + "p safest", 128_000, true,
                    true, true, true));
            }
        }
        return out;
    }

    private static void addStep(java.util.List<FallbackStep> out,
                                java.util.Set<String> seen,
                                FallbackStep step) {
        if (seen.add(step.key())) out.add(step);
    }

    /**
     * Encoder-safe video bitrate for an output size. Hardware
     * encoders reject bitrates far below their floor for the
     * resolution, and absurd ceilings for the pixel rate. The
     * chosen bitrate is clamped into a sane band on retries.
     */
    public static int clampVideoBitrate(int bitrate, int width,
                                        int height, int fps) {
        int side = shortSide(width, height);
        int floor = side >= 720 ? 400_000
            : side >= 480 ? 250_000 : 150_000;
        int rate = fps > 0 ? Math.min(fps, 60) : 30;
        long pixels = Math.max(1L, (long) width * height);
        long ceiling = Math.max(floor, pixels * rate / 4);
        if (bitrate <= 0) return (int) Math.min(ceiling,
            Math.max(floor, pixels * rate / 12));
        return (int) Math.max(floor, Math.min(ceiling, bitrate));
    }

    /** AAC bitrate band every phone encoder accepts. */
    public static int clampAudioBitrate(int bitrate) {
        if (bitrate <= 0) return 128_000;
        return Math.max(64_000, Math.min(192_000, bitrate));
    }

    /**
     * Which stage really failed, from the flattened cause chain.
     * Media3 surfaces only "Video frame processing error" on top,
     * which hid decoder rejections behind an encoder message.
     */
    public static String classifyExportFailure(String codeName,
                                               String chain) {
        String code = codeName == null ? "" : codeName;
        String low = chain == null ? ""
            : chain.toLowerCase(Locale.US);
        if (code.contains("DECOD") || low.contains("decoder")
                || low.contains("no decoder")
                || low.contains("sizeandrate")) return "decoder";
        if (code.contains("AUDIO") || low.contains("audio")) {
            return "audio";
        }
        if (code.contains("MUXING") || low.contains("muxer")) {
            return "muxer";
        }
        if (code.contains("ENCOD") || low.contains("encoder")) {
            return "encoder";
        }
        if (code.contains("FRAME_PROCESSING")) return "frame";
        return "unknown";
    }

    /**
     * Plain English for an export failure, with the next step. The
     * raw Media3 message is never shown on its own.
     */
    public static String exportErrorMessage(String codeName, String raw) {
        String code = codeName == null ? "" : codeName;
        String low = raw == null ? "" : raw.toLowerCase(Locale.US);
        if (code.contains("NO_PERMISSION") || low.contains("permission")) {
            return "Zyro Compress no longer has access to that video. "
                + "Pick it again and try once more.";
        }
        if (code.contains("FILE_NOT_FOUND")
                || low.contains("no such file")) {
            return "That video file could not be found. "
                + "It may have been moved or deleted. Pick it again.";
        }
        if (code.contains("DECOD") || low.contains("decoder")
                || low.contains("sizeandrate")) {
            return "This phone decoder could not read this video "
                + "at its original size, even with the software "
                + "decoder. The video itself is not damaged.";
        }
        if (code.contains("AUDIO_PROCESSING")) {
            return "The audio in this video could not be processed. "
                + "Try Mute in the options, then compress again.";
        }
        if (code.contains("MUXING")) {
            return "The finished file could not be written. "
                + "Check free storage, then try again.";
        }
        if (code.contains("ENCOD") || code.contains("FRAME_PROCESSING")
                || low.contains("encoder") || low.contains("codec")
                || low.contains("frame processing")) {
            return "This phone codec rejected this video, even "
                + "after safer retries down to H.264 360p with the "
                + "software decoder and no audio.";
        }
        if (low.contains("cancel")) return "Cancelled";
        return "Compression failed on this video. Try H.264 Compatible "
            + "with a lower resolution, or pick the video again.";
    }

    private static String trimNum(double v) {
        if (v == Math.round(v)) return String.valueOf(Math.round(v));
        return String.format(Locale.US, "%.1f", v);
    }

    /** Video bitrate so video+audio fits targetBytes over durationMs. */
    public static int targetVideoBitrate(long targetBytes, long durationMs,
                                         int audioBitrate) {
        if (durationMs <= 0 || targetBytes <= 0) return MIN_VIDEO_BITRATE;
        double totalBps = targetBytes * 8.0 * SAFE_MARGIN / (durationMs / 1000.0);
        double video = totalBps - audioBitrate;
        return (int) Math.min(Integer.MAX_VALUE,
            Math.max(MIN_VIDEO_BITRATE, Math.round(video)));
    }

    public static long estimateBytes(int videoBitrate, int audioBitrate,
                                     long durationMs) {
        if (durationMs <= 0) return 0;
        return Math.round((videoBitrate + (double) audioBitrate) * durationMs / 8000.0);
    }

    /** Corrected bitrate for one automatic retry after measuring actual. */
    public static int retryVideoBitrate(int previousVideoBitrate, int audioBitrate,
                                        long actualBytes, long targetBytes) {
        if (actualBytes <= 0 || targetBytes <= 0) return previousVideoBitrate;
        double scale = (double) targetBytes / actualBytes * 0.97;
        double total = (previousVideoBitrate + audioBitrate) * scale;
        return (int) Math.max(MIN_VIDEO_BITRATE, Math.round(total - audioBitrate));
    }

    /** PASS only when the measured file is truly at or under the limit. */
    public static boolean isPass(long actualBytes, long limitBytes) {
        return actualBytes > 0 && actualBytes <= limitBytes;
    }

    public static int suggestedBitrate(int height, int fps, boolean h265,
                                       String quality) {
        double base;
        if (height >= 2160) base = 16_000_000;
        else if (height >= 1440) base = 10_000_000;
        else if (height >= 1080) base = 6_000_000;
        else if (height >= 720) base = 3_500_000;
        else if (height >= 480) base = 1_800_000;
        else if (height >= 360) base = 1_000_000;
        else base = 600_000;
        if (fps > 30) base *= 1.4;
        if (h265) base *= 0.65;
        if ("High".equals(quality)) base *= 1.5;
        else if ("Smallest".equals(quality)) base *= 0.5;
        return (int) Math.max(MIN_VIDEO_BITRATE, Math.round(base));
    }

    public static int qualityHeightCap(String quality) {
        if ("Balanced".equals(quality)) return 1080;
        if ("Smallest".equals(quality)) return 720;
        return 0;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1024;
        if (mb < 1024) {
            return mb < 100 ? String.format(Locale.US, "%.1f MB", mb)
                           : String.format(Locale.US, "%.0f MB", mb);
        }
        double gb = mb / 1024;
        return gb < 10 ? String.format(Locale.US, "%.2f GB", gb)
                       : String.format(Locale.US, "%.1f GB", gb);
    }

    public static String formatDuration(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    public static int savedPercent(long inputBytes, long outputBytes) {
        if (inputBytes <= 0) return 0;
        return (int) Math.round((inputBytes - outputBytes) * 100.0 / inputBytes);
    }

    public static String outputName(String pattern, String originalName,
                                    String platform, String dateStamp,
                                    String extension) {
        String base = originalName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (base.isEmpty()) base = "video";
        base = base.replace(' ', '_');
        String stem;
        switch (pattern == null ? "" : pattern) {
            case "zyro_name": stem = "Zyro_" + base; break;
            case "name_platform":
                stem = (platform != null && !platform.isEmpty())
                    ? base + "_" + platform.replace(' ', '_')
                    : base + "_compressed";
                break;
            case "name_date": stem = base + "_" + dateStamp; break;
            default: stem = base + "_compressed";
        }
        return stem + "." + extension;
    }

    public static int effectiveHeight(int chosen, int original) {
        if (chosen <= 0) return original;
        return Math.min(chosen, original);
    }

    // -------------------------------------------------- presets (editable)

    /** Editable quality preset, Compressor style. height 0 = original. */
    public static final class QualityPreset {
        public String name;
        public int height;       // 0 original
        public int fps;          // 0 original
        public int sizePercent;  // of original size
        public int audioKbps;
        public QualityPreset(String name, int height, int fps,
                             int sizePercent, int audioKbps) {
            this.name = name; this.height = height; this.fps = fps;
            this.sizePercent = sizePercent; this.audioKbps = audioKbps;
        }
        public String encode() {
            return name + "|" + height + "|" + fps + "|" + sizePercent
                + "|" + audioKbps;
        }
        public static QualityPreset decode(String raw) {
            try {
                String[] p = raw.split("\\|", -1);
                return new QualityPreset(p[0], Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                    Integer.parseInt(p[4]));
            } catch (Exception e) { return null; }
        }
        public String summary() {
            return (height == 0 ? "Original" : height + "p") + " · "
                + (fps == 0 ? "Original fps" : fps + "fps") + " · "
                + sizePercent + "% size · " + audioKbps + "k audio";
        }
    }

    public static QualityPreset[] defaultQualityPresets() {
        return new QualityPreset[]{
            new QualityPreset("High", 0, 0, 70, 320),
            new QualityPreset("Medium", 1080, 30, 40, 192),
            new QualityPreset("Low", 720, 30, 20, 128),
        };
    }

    /** Editable target-size preset, Compressor style. */
    public static final class TargetPreset {
        public String name;
        public double sizeMb;
        public TargetPreset(String name, double sizeMb) {
            this.name = name; this.sizeMb = sizeMb;
        }
        public long bytes() { return Math.round(sizeMb * 1024 * 1024); }
        public String encode() { return name + "|" + sizeMb; }
        public static TargetPreset decode(String raw) {
            try {
                int i = raw.lastIndexOf('|');
                return new TargetPreset(raw.substring(0, i),
                    Double.parseDouble(raw.substring(i + 1)));
            } catch (Exception e) { return null; }
        }
        public String sizeLabel() {
            if (sizeMb >= 1024) return trimNum(sizeMb / 1024) + " GB";
            return trimNum(sizeMb) + " MB";
        }
    }

    public static TargetPreset[] defaultTargetPresets() {
        return new TargetPreset[]{
            new TargetPreset("GitHub", 10),
            new TargetPreset("Discord", 20),
            new TargetPreset("Email", 25),
            new TargetPreset("Stories / Nitro Basic", 50),
            new TargetPreset("Messenger / BlueSky", 100),
            new TargetPreset("Nitro / Reels", 500),
            new TargetPreset("Twitter / X", 512),
            new TargetPreset("WhatsApp / Telegram", 2048),
            new TargetPreset("TG Premium / Feed", 4096),
            new TargetPreset("X Premium", 8192),
        };
    }

    // -------------------------------------------------- filename builder

    /** Tokens the filename builder can arrange, Compressor style. */
    public static final String[] NAME_TOKENS = {
        "prefix", "name", "compressed", "suffix", "date", "time",
        "random", "resolution", "framerate", "vbitrate", "abitrate",
        "encoding", "audiostatus", "preset",
    };

    public static String tokenLabel(String token) {
        switch (token) {
            case "prefix": return "Prefix";
            case "name": return "Original Name";
            case "compressed": return "Compressed";
            case "suffix": return "Suffix";
            case "date": return "Date";
            case "time": return "Time";
            case "random": return "Random #";
            case "resolution": return "Resolution";
            case "framerate": return "Framerate";
            case "vbitrate": return "Video Bitrate";
            case "abitrate": return "Audio Bitrate";
            case "encoding": return "Encoding";
            case "audiostatus": return "Audio Status";
            case "preset": return "Preset";
            default: return token;
        }
    }

    public static final class NameContext {
        public String originalName = "video.mp4";
        public String prefix = "";
        public String suffix = "";
        public String date = "20261229";
        public String time = "0315";
        public int random = 42;
        public int height = 1080;
        public int fps = 30;
        public int videoKbps = 2500;
        public int audioKbps = 128;
        public String encoding = "H265";
        public boolean muted = false;
        public String preset = "WhatsApp";
    }

    static String cleanPart(String s) {
        if (s == null) return "";
        return s.replaceAll("[^A-Za-z0-9_-]", "").trim();
    }

    /**
     * Build a file name from ordered tokens joined with underscores.
     * Empty parts are skipped so no double underscores appear.
     */
    public static String buildFileName(String[] tokens, NameContext ctx,
                                       String extension) {
        String base = ctx.originalName == null ? "video" : ctx.originalName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = cleanPart(base.replace(' ', '_'));
        if (base.isEmpty()) base = "video";
        StringBuilder sb = new StringBuilder();
        if (tokens != null) {
            for (String token : tokens) {
                String part;
                switch (token == null ? "" : token) {
                    case "prefix": part = cleanPart(ctx.prefix); break;
                    case "name": part = base; break;
                    case "compressed": part = "compressed"; break;
                    case "suffix": part = cleanPart(ctx.suffix); break;
                    case "date": part = cleanPart(ctx.date); break;
                    case "time": part = cleanPart(ctx.time); break;
                    case "random": part = String.valueOf(ctx.random); break;
                    case "resolution":
                        part = ctx.height > 0 ? ctx.height + "p" : ""; break;
                    case "framerate":
                        part = ctx.fps > 0 ? ctx.fps + "fps" : ""; break;
                    case "vbitrate":
                        part = ctx.videoKbps > 0 ? ctx.videoKbps + "kbps" : "";
                        break;
                    case "abitrate":
                        part = ctx.muted ? "" : ctx.audioKbps + "kbps"; break;
                    case "encoding": part = cleanPart(ctx.encoding); break;
                    case "audiostatus": part = ctx.muted ? "muted" : "audio";
                        break;
                    case "preset": part = cleanPart(
                        ctx.preset == null ? "" : ctx.preset.replace(' ', '_'));
                        break;
                    default: part = "";
                }
                if (!part.isEmpty()) {
                    if (sb.length() > 0) sb.append('_');
                    sb.append(part);
                }
            }
        }
        if (sb.length() == 0) sb.append(base).append("_compressed");
        return sb + "." + extension;
    }

    public static String[] parseTokens(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return new String[]{"name", "compressed"};
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String t : raw.split(",")) {
            t = t.trim();
            for (String known : NAME_TOKENS) {
                if (known.equals(t)) { out.add(t); break; }
            }
        }
        if (out.isEmpty()) return new String[]{"name", "compressed"};
        return out.toArray(new String[0]);
    }

    public static String joinTokens(String[] tokens) {
        StringBuilder sb = new StringBuilder();
        for (String t : tokens) {
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        return sb.toString();
    }

    // -------------------------------------------------- GIF planning

    /** Frame timestamps (ms) for a GIF clip, evenly spaced. */
    public static long[] gifFrameTimes(long startMs, int durationSec,
                                       int fps) {
        int frames = Math.max(2, durationSec * fps);
        long[] times = new long[frames];
        for (int i = 0; i < frames; i++) {
            times[i] = startMs + Math.round(i * 1000.0 / fps);
        }
        return times;
    }

    public static int gifDelayCs(int fps) {
        return Math.max(2, Math.round(100f / Math.max(1, fps)));
    }

    /** GIF output height keeping aspect, width capped, even numbers. */
    public static int[] gifSize(int srcW, int srcH, int maxWidth) {
        if (srcW <= 0 || srcH <= 0) return new int[]{maxWidth, maxWidth * 9 / 16};
        int w = Math.min(srcW, maxWidth);
        int h = Math.max(2, Math.round(w * (float) srcH / srcW));
        return new int[]{w, h};
    }

    // -------------------------------------------------- settings search

    /** True when every word of the query appears in the haystack. */
    public static boolean matchesSearch(String query, String haystack) {
        if (query == null || query.trim().isEmpty()) return true;
        String hay = haystack == null ? "" : haystack.toLowerCase(Locale.US);
        for (String word : query.toLowerCase(Locale.US).trim().split("\\s+")) {
            if (!word.isEmpty() && !hay.contains(word)) return false;
        }
        return true;
    }

    /** Size in the user's chosen unit style for display options. */
    public static String formatBytesUnit(long bytes, String unit) {
        if ("MB".equals(unit)) {
            return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        }
        if ("MiB".equals(unit)) {
            return String.format(Locale.US, "%.1f MiB", bytes / 1048576.0);
        }
        return formatBytes(bytes);
    }


    // -------------------------------------------------- navigation

    /**
     * Where system Back goes from a route. Null means close the app,
     * which only happens on Home. Every other screen goes one level
     * back inside the app.
     */
    public static String backRoute(String route) {
        if (route == null || "Home".equals(route)) return null;
        if ("SettingsSub".equals(route)) return "Settings";
        if ("Setup".equals(route) || "Tool".equals(route)
                || "Scan".equals(route) || "Batch".equals(route)
                || "Compare".equals(route)) return "Compress";
        if ("Result".equals(route)) return "Files";
        return "Home";
    }

    // Dialog and sheet action policy (v1.3.6): confirming and
    // dismissive actions are the same size, full width, stacked
    // with confirming first (Material stacked dialog actions).
    public static final int DIALOG_BUTTON_HEIGHT_DP = 54;
    public static final int DIALOG_BUTTON_RADIUS_DP = 17;
    public static boolean dialogButtonsEqual(int h1, int h2) {
        return h1 == DIALOG_BUTTON_HEIGHT_DP
            && h2 == DIALOG_BUTTON_HEIGHT_DP;
    }

    // Toggle policy (v1.3.6, Material switch): on is accent track
    // with knob right, off is muted track with knob left. State is
    // read from position and colour together, never colour alone.
    public static final int TOGGLE_WIDTH_DP = 52;
    public static final int TOGGLE_HEIGHT_DP = 32;
    public static final int TOGGLE_KNOB_DP = 24;
    public static float toggleKnobFraction(boolean on) {
        return on ? 1f : 0f;
    }
    public static int toggleTrackColor(boolean on, boolean dark) {
        if (on) return 0xFF7C5CFF;
        return dark ? 0xFF33334D : 0xFFC9C9DE;
    }

    // -------------------------------------------------- chip wrapping

    /**
     * How many rows wrapping chips need at a given width. Pure layout
     * maths mirroring Ui.FlowLayout, unit tested so chips can never
     * silently clip at the right edge again.
     */
    public static int flowRows(int[] chipWidths, int maxWidth, int gap) {
        if (chipWidths == null || chipWidths.length == 0) return 0;
        int rows = 1, x = 0;
        for (int w : chipWidths) {
            if (x > 0 && x + w > maxWidth) {
                rows++;
                x = 0;
            }
            x += w + gap;
        }
        return rows;
    }

    // -------------------------------------------------- platform icons

    /** Icon key for a platform or preset name, for Ui.PlatformIconView. */
    public static String platformIconKey(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        if (n.contains("whatsapp")) return "whatsapp";
        if (n.contains("discord") || n.contains("nitro")) return "discord";
        if (n.contains("email") || n.contains("mail")) return "email";
        if (n.contains("tiktok")) return "tiktok";
        if (n.contains("shorts") || n.contains("youtube")) return "youtube";
        if (n.contains("instagram")) return "instagram";
        if (n.contains("telegram") || n.contains("tg ")) return "telegram";
        if (n.contains("messenger")) return "messenger";
        if (n.contains("facebook")) return "facebook";
        if (n.contains("github")) return "github";
        if (n.contains("bluesky")) return "bluesky";
        if (n.contains("reels") || n.contains("feed")) return "reels";
        if (n.contains("stories")) return "stories";
        if (n.contains("premium")) return "star";
        if (n.equals("x") || n.contains("twitter")) return "x";
        if (n.contains("exact")) return "target";
        return "play";
    }

    // -------------------------------------------------- target planning

    /**
     * Honest plan for a target size. feasible means the estimate fits
     * the limit. When the chosen audio bitrate alone would blow the
     * target, audio is lowered step by step and audioLowered says so.
     * When even the minimum video bitrate with no audio cannot fit
     * (very long video, tiny limit), feasible is false and estimate
     * is the smallest possible result, never a fake PASS.
     */
    public static final class TargetPlan {
        public boolean feasible;
        public int videoBitrate;
        public int audioBitrate;
        public boolean audioLowered;
        public long estimateBytes;
        public long minEstimateBytes;
    }

    public static TargetPlan targetPlan(long targetBytes, long durationMs,
                                        int chosenAudioBps, boolean muted) {
        TargetPlan plan = new TargetPlan();
        plan.minEstimateBytes = estimateBytes(MIN_VIDEO_BITRATE, 0,
            durationMs);
        if (targetBytes <= 0 || durationMs <= 0) {
            plan.feasible = false;
            plan.videoBitrate = MIN_VIDEO_BITRATE;
            plan.audioBitrate = muted ? 0 : chosenAudioBps;
            plan.estimateBytes = estimateBytes(plan.videoBitrate,
                plan.audioBitrate, durationMs);
            return plan;
        }
        int[] audioSteps = muted
            ? new int[]{0}
            : new int[]{chosenAudioBps, 128_000, 96_000, 64_000,
                        32_000, 0};
        for (int audio : audioSteps) {
            if (audio > chosenAudioBps && !muted) continue;
            double totalBps = targetBytes * 8.0 * SAFE_MARGIN
                / (durationMs / 1000.0);
            double video = totalBps - audio;
            if (video >= MIN_VIDEO_BITRATE) {
                plan.feasible = true;
                plan.videoBitrate = (int) Math.min(Integer.MAX_VALUE,
                    Math.round(video));
                plan.audioBitrate = audio;
                plan.audioLowered = !muted && audio < chosenAudioBps;
                plan.estimateBytes = estimateBytes(plan.videoBitrate,
                    audio, durationMs);
                return plan;
            }
        }
        plan.feasible = false;
        plan.videoBitrate = MIN_VIDEO_BITRATE;
        plan.audioBitrate = 0;
        plan.audioLowered = !muted && chosenAudioBps > 0;
        plan.estimateBytes = plan.minEstimateBytes;
        return plan;
    }

    // -------------------------------------------------- v1.3 foundation

    /** Sheets are always opaque. Alpha 255, never glass-through. */
    public static final int SHEET_ALPHA = 255;
    public static final float SHEET_DIM = 0.62f;

    /** Rapid navigation guard: a stale generation never wins. */
    public static boolean navAccept(int currentGen, int incomingGen) {
        return incomingGen >= currentGen;
    }

    /** Percent smaller, negative when the estimate grew. */
    public static int smallerPercent(long inputBytes, long outputBytes) {
        if (inputBytes <= 0) return 0;
        return (int) Math.round((inputBytes - outputBytes) * 100.0 / inputBytes);
    }

    /**
     * Exact even output size for an aspect choice, cropped from the
     * source, never upscaled. aspect: 0 original, 169, 916, 11, 45.
     * Returns {width, height}; original aspect keeps encodeSize result.
     */
    public static int[] aspectSize(int srcW, int srcH, int capShortSide,
                                   int aspect) {
        int[] base = encodeSize(srcW, srcH, capShortSide);
        if (aspect == 0 || srcW <= 0 || srcH <= 0) return base;
        double ratio;
        switch (aspect) {
            case 169: ratio = 16.0 / 9.0; break;
            case 916: ratio = 9.0 / 16.0; break;
            case 11: ratio = 1.0; break;
            case 45: ratio = 4.0 / 5.0; break;
            default: return base;
        }
        int w = base[0], h = base[1];
        if (w / (double) h > ratio) w = (int) Math.round(h * ratio);
        else h = (int) Math.round(w / ratio);
        w = Math.max(2, evenDown(w));
        h = Math.max(2, evenDown(h));
        return new int[]{w, h};
    }

    public static String aspectLabel(int aspect) {
        switch (aspect) {
            case 169: return "16:9";
            case 916: return "9:16";
            case 11: return "1:1";
            case 45: return "4:5";
            default: return "Original";
        }
    }

    /** One-tap Smart Best pick, read from the video itself. */
    public static final class SmartBest {
        public boolean h265 = true;
        public int capShortSide;
        public int fps;
        public int audioKbps;
        public String quality;
        public String reason;
    }

    public static SmartBest smartBest(int width, int height, int fps,
                                      long sizeBytes, long durationMs) {
        SmartBest b = new SmartBest();
        int side = shortSide(width, height);
        if (side > 1080) { b.capShortSide = 1080; b.quality = "Balanced"; }
        else if (side > 720) { b.capShortSide = 0; b.quality = "Balanced"; }
        else { b.capShortSide = 0; b.quality = "High"; }
        b.fps = fps > 30 ? 30 : 0;
        b.audioKbps = 128;
        b.h265 = true;
        b.reason = (side > 1080
                ? resolutionLabel(width, height) + " detected. 1080p keeps "
                    + "the picture sharp and cuts the size hard."
                : resolutionLabel(width, height) + " detected. Keeping the "
                    + "original size, squeezing with H.265.")
            + (fps > 30 ? " Frame rate capped at 30fps." : "");
        return b;
    }

    /** Quality Guard verdicts, checked before any job starts. */
    public static final class Guard {
        public boolean biggerThanInput;
        public boolean upscale;
        public boolean veryLowBitrate;
        public String warning; // null when clean
    }

    public static Guard qualityGuard(long inputBytes, long estimateBytes,
                                     int srcShortSide, int outShortSide,
                                     int videoBitrate) {
        Guard g = new Guard();
        g.biggerThanInput = inputBytes > 0 && estimateBytes >= inputBytes;
        g.upscale = srcShortSide > 0 && outShortSide > srcShortSide;
        g.veryLowBitrate = videoBitrate > 0 && videoBitrate < 250_000;
        if (g.upscale) {
            g.warning = "Quality Guard: output would be larger than the "
                + "original picture. Upscaling is blocked.";
        } else if (g.biggerThanInput) {
            g.warning = "Quality Guard: this estimate is not smaller than "
                + "the original. Pick a smaller quality or a target size.";
        } else if (g.veryLowBitrate) {
            g.warning = "Quality Guard: bitrate is very low for this "
                + "length, quality will drop a lot.";
        }
        return g;
    }

    /** Player time label, m:ss or h:mm:ss. */
    public static String playerTime(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return h + ":" + String.format("%02d:%02d", m, sec);
        return m + ":" + String.format("%02d", sec);
    }

    /** Seek clamp for skip buttons. */
    public static int seekClamp(int positionMs, int deltaMs, int durationMs) {
        int next = positionMs + deltaMs;
        if (next < 0) next = 0;
        if (durationMs > 0 && next > durationMs) next = durationMs;
        return next;
    }

    // ---- v1.4 top audit helpers ----
    public static final int TOUCH_MIN_DP = 48;
    public static final int CHIP_HEIGHT_DP = 44;

    /** History search: every word must match name or tool. */
    public static boolean matchesQuery(String name, String tool,
                                       String query) {
        if (query == null || query.trim().isEmpty()) return true;
        String hay = ((name == null ? "" : name) + " "
            + (tool == null ? "" : tool)).toLowerCase();
        for (String w : query.trim().toLowerCase().split("\\s+")) {
            if (!hay.contains(w)) return false;
        }
        return true;
    }

    /** Job notification text, plain English, no raw codes. */
    public static String jobNotificationTitle(String tool, int state) {
        if (state == 1) return tool + " done";
        if (state == 2) return tool + " could not finish";
        return tool + " working";
    }
    public static String jobNotificationBody(long inputBytes,
                                             long outputBytes,
                                             int progress) {
        if (outputBytes > 0 && inputBytes > 0) {
            return formatBytes(inputBytes) + " to "
                + formatBytes(outputBytes) + ", "
                + smallerPercent(inputBytes, outputBytes)
                + "% smaller";
        }
        if (progress > 0) return progress + "% done";
        return "Tap to open Zyro Compress";
    }

    /** Share intent accepted only for video mime types. */
    public static boolean isVideoMime(String mime) {
        return mime != null && mime.startsWith("video/");
    }
}
