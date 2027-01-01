package com.zyro.compress;

import java.util.Locale;

/** Pure logic: target size maths, PASS check, formatting. Unit tested. */
public final class Logic {
    private Logic() {}

    public static final int MIN_VIDEO_BITRATE = 80_000;
    // v1.11.0 strong target: a 45-minute video to 5 MB is about
    // 15 kbps total, so the old 80k video + 32k audio floors made
    // it mathematically impossible before encoding even started.
    // Strong plans may go to these floors with 144p + low fps;
    // quality is warned honestly and PASS stays measured-only.
    public static final int STRONG_MIN_VIDEO_BITRATE = 6_000;
    public static final int STRONG_MIN_AUDIO_BITRATE = 8_000;
    public static final int[] EXACT_TARGET_MB_CHIPS =
        {1, 5, 10, 25, 50, 100, 200, 250, 300};
    public static final int EXACT_TARGET_MAX_MB = 500;
    public static final double SAFE_MARGIN = 0.95;

    public static final class Platform {
        public final String name;
        public final double limitMb;
        public final String restriction;
        public final boolean sizeVerified;
        // Step 02 one data table: duration/aspect/source/date.
        // maxDurationMs 0 = no official duration limit stated.
        public final long maxDurationMs;
        public final String aspectAdvice;
        public final String sourceUrl;
        public final String lastChecked;
        public Platform(String name, double limitMb) {
            this(name, limitMb, "", true);
        }
        public Platform(String name, double limitMb,
                        String restriction, boolean sizeVerified) {
            this(name, limitMb, restriction, sizeVerified,
                0, "", "", "");
        }
        public Platform(String name, double limitMb,
                        String restriction, boolean sizeVerified,
                        long maxDurationMs, String aspectAdvice,
                        String sourceUrl, String lastChecked) {
            this.name = name; this.limitMb = limitMb;
            this.restriction = restriction == null ? "" : restriction;
            this.sizeVerified = sizeVerified;
            this.maxDurationMs = Math.max(0, maxDurationMs);
            this.aspectAdvice = aspectAdvice == null ? ""
                : aspectAdvice;
            this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
            this.lastChecked = lastChecked == null ? ""
                : lastChecked;
        }
        // Decimal MB, the way platforms count: 64 MB is exactly
        // 64,000,000 bytes. The old MiB maths made a "16 MB" file
        // 16.78 MB in platform bytes, so PASS could still reject.
        public long limitBytes() { return Math.round(limitMb * 1_000_000); }
        public String label() {
            String shortName = platformShortName(name);
            if (!sizeVerified) return shortName + " target " + trimNum(limitMb) + " MB";
            if (limitMb >= 1000) return shortName + " " + trimNum(limitMb / 1000) + " GB";
            return shortName + " " + trimNum(limitMb) + " MB";
        }
        public String truthLine() {
            if (!sizeVerified) {
                return "SIZE TARGET NOT VERIFIED"
                    + (restriction.isEmpty() ? ""
                        : " \u00b7 RESTRICTIONS: " + restriction);
            }
            return "SIZE LIMIT " + label().substring(platformShortName(name).length()).trim()
                + (restriction.isEmpty() ? ""
                    : " \u00b7 RESTRICTIONS: " + restriction);
        }
    }

    // Step 02 one data table, checked 2027-01-01 against
    // official help pages (research report in AUDIT_STEP02).
    // Where no official file-size is published (TikTok app,
    // YT Shorts, Instagram) or the official page could not be
    // opened (X), the number is a practical target only,
    // marked NOT VERIFIED, never claimed as the limit.
    // WhatsApp media is 64 MB slow / 100 MB fast; 64 is safe.
    public static final Platform[] PLATFORMS = {
        new Platform("WhatsApp", 64,
            "media 64 MB slow, 100 MB fast connection", true,
            0, "480p slow connection, 720p fast",
            "faq.whatsapp.com/453914586839706", "2027-01-01"),
        new Platform("WhatsApp Document", 2000,
            "send as Document, no media compression", true,
            0, "", "faq.whatsapp.com/453914586839706",
            "2027-01-01"),
        new Platform("Discord", 20,
            "free tier; size checked before compression", true,
            0, "", "support.discord.com File Attachments FAQ",
            "2027-01-01"),
        new Platform("Discord Nitro Basic", 50,
            "Nitro Basic upload tier", true,
            0, "", "support.discord.com File Attachments FAQ",
            "2027-01-01"),
        new Platform("Discord Nitro", 1000,
            "Nitro up to 1 GB; some official pages still "
                + "show 500 MB", true,
            0, "", "support.discord.com File Attachments FAQ",
            "2027-01-01"),
        new Platform("Email", 25,
            "Gmail 25 MB total attachments; other providers "
                + "may allow less", true,
            0, "", "support.google.com/mail/answer/6584",
            "2027-01-01"),
        new Platform("TikTok", 72,
            "app size not published; Studio web under 10 GB",
            false, 60L * 60_000,
            "720x1280 or higher (Studio web)",
            "support.tiktok.com camera tools", "2027-01-01"),
        new Platform("YT Shorts", 256,
            "up to 3 min; size not published", false,
            3L * 60_000, "square or vertical, up to 1080p",
            "support.google.com/youtube/answer/15424877",
            "2027-01-01"),
        new Platform("X", 512,
            "free up to 2:20; official page not opened, "
                + "verify pending", false,
            140_000, "aspect 1:2.39 to 2.39:1",
            "help.x.com/en/using-x/x-videos", "2027-01-01"),
        new Platform("Instagram", 650,
            "Reels up to 20 min, over 3 min not recommended "
                + "to new audiences; size not published", false,
            20L * 60_000,
            "aspect 1.91:1 to 9:16, min 720p, min 30fps",
            "help.instagram.com Reels", "2027-01-01"),
        new Platform("Telegram", 2000, "", true,
            0, "", "telegram.org/faq", "2027-01-01"),
        new Platform("Telegram Premium", 4000,
            "sender needs Premium", true,
            0, "", "telegram.org/faq", "2027-01-01"),
        new Platform("LinkedIn", 5000, "up to 15 min", true,
            15L * 60_000,
            "256x144 to 4096x2304, aspect 1:2.4 to 2.4:1",
            "linkedin.com/help answer a7486279",
            "2027-01-01"),
    };

    /**
     * Social platforms for the Platform Pass hero card. Email is a
     * send target in setup, but it is not a social platform, so it
     * never appears in the hero icon row.
     */
    public static Platform[] socialPlatforms() {
        java.util.List<Platform> out = new java.util.ArrayList<>();
        for (Platform p : PLATFORMS) {
            // One Discord icon in the hero; tiers live in setup.
            if (!"Email".equals(p.name)
                    && !p.name.startsWith("Discord Nitro")
                    && !"WhatsApp Document".equals(p.name)
                    && !"Telegram Premium".equals(p.name)
                    && !"LinkedIn".equals(p.name)) out.add(p);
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

    // Step 02 PlatformFitEngine pure core (JVM tested).
    public static final int PLATFORM_FITS_ALREADY = 0;
    public static final int PLATFORM_FIT_ENCODE = 1;
    public static final int PLATFORM_TOO_LONG = 2;
    public static final int PLATFORM_IMPOSSIBLE = 3;

    /** Aim slightly below the limit; PASS is still measured
     *  against the full limit after encode + corrections. */
    public static long platformAimBytes(Platform p) {
        if (p == null) return 0;
        return p.limitBytes() * 98L / 100L;
    }

    public static boolean platformTooLong(long durationMs,
                                          Platform p) {
        return p != null && p.maxDurationMs > 0
            && durationMs > p.maxDurationMs;
    }

    /**
     * Size AND duration gate before encoding. Duration wins
     * over size: a short-enough file is never promised to a
     * platform that would reject its length. planFeasible is
     * the CompressVideo planner verdict at the aim bytes.
     */
    public static int platformAssess(long sizeBytes,
            long durationMs, Platform p, boolean planFeasible) {
        if (p == null) return PLATFORM_IMPOSSIBLE;
        if (platformTooLong(durationMs, p)) {
            return PLATFORM_TOO_LONG;
        }
        if (sizeBytes > 0 && sizeBytes <= p.limitBytes()) {
            return PLATFORM_FITS_ALREADY;
        }
        return planFeasible ? PLATFORM_FIT_ENCODE
            : PLATFORM_IMPOSSIBLE;
    }

    public static String platformAssessLine(int state,
            Platform p, long sizeBytes, long durationMs) {
        if (p == null) return "Pick a platform first.";
        switch (state) {
            case PLATFORM_FITS_ALREADY:
                return "Already fits " + p.name + ": "
                    + formatBytes(sizeBytes) + " is inside "
                    + formatBytes(p.limitBytes())
                    + (p.sizeVerified ? "." : " target.");
            case PLATFORM_TOO_LONG:
                return "Too long for " + p.name + ": "
                    + formatDuration(durationMs) + " is over "
                    + formatDuration(p.maxDurationMs)
                    + ". Trim it or split it into parts.";
            case PLATFORM_IMPOSSIBLE:
                return "This cannot fit " + p.name
                    + " at a watchable quality. Trim it, "
                    + "split it, or pick a bigger limit.";
            default:
                return "Fit for " + p.name + ": aim "
                    + formatBytes(platformAimBytes(p))
                    + ", limit " + formatBytes(p.limitBytes())
                    + (p.sizeVerified ? "." : " target, not verified.");
        }
    }

    /** Split ranges [startMs,endMs) each within maxDurationMs,
     *  covering the whole video with no gap or overlap. */
    public static long[][] platformSplitRanges(long durationMs,
                                               long maxDurationMs) {
        if (durationMs <= 0 || maxDurationMs <= 0) {
            return new long[0][];
        }
        int parts = (int) Math.max(1,
            (durationMs + maxDurationMs - 1) / maxDurationMs);
        long[][] ranges = new long[parts][2];
        for (int i = 0; i < parts; i++) {
            ranges[i][0] = i * maxDurationMs;
            ranges[i][1] = Math.min(durationMs,
                (i + 1) * maxDurationMs);
        }
        return ranges;
    }

    /** Measured PASS/OVER: size inside limit AND duration
     *  inside the platform duration limit when one exists. */
    public static boolean platformPass(long actualBytes,
            long actualDurationMs, Platform p) {
        if (p == null || actualBytes <= 0) return false;
        if (!isPass(actualBytes, p.limitBytes())) return false;
        return !platformTooLong(actualDurationMs, p);
    }

    // -------------------------------------------------- feel: haptics + motion

    /** Two haptics closer than this are one action, never a double buzz. */
    public static final long HAPTIC_DEDUPE_MS = 160;

    public static boolean shouldEmitHaptic(long lastMs, long nowMs) {
        return lastMs <= 0 || nowMs - lastMs >= HAPTIC_DEDUPE_MS;
    }

    /** API 24-safe file read (java.nio.file.Files is API 26). */
    public static byte[] readFileBytes(java.io.File file)
            throws java.io.IOException {
        try (java.io.FileInputStream in =
                new java.io.FileInputStream(file);
             java.io.ByteArrayOutputStream out =
                new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n > 0) out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** API 24-safe file write (java.nio.file.Files is API 26). */
    public static void writeFileBytes(java.io.File file,
            byte[] bytes) throws java.io.IOException {
        try (java.io.FileOutputStream out =
                new java.io.FileOutputStream(file)) {
            out.write(bytes);
        }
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
        // v1.14.39 owner video: any whole-page/list travel read
        // as double text (name, breadcrumb, dock) in Manager,
        // however opaque it was. Navigation is now a clean
        // instant swap like Samsung My Files: old gone, new
        // resting, one screen in every frame. Small state
        // motion (pill, dock hide, tick) is unchanged.
        return 0;
    }

    /** Material 3 shared-axis X: incoming content only. */
    public static final int SHARED_AXIS_DP = 0;
    public static final int SHARED_AXIS_MS = 0;
    /** Material 3 emphasized cubic-bezier(0.2, 0, 0, 1). */
    public static final float EMPHASIZED_X1 = 0.2f;
    public static final float EMPHASIZED_Y1 = 0f;
    public static final float EMPHASIZED_X2 = 0f;
    public static final float EMPHASIZED_Y2 = 1f;
    // v1.14.2 one motion system (Material 3 tokens): enter
    // 250-300ms emphasized-decelerate feel, exit 180-200ms,
    // small state 200ms, press 90/160ms. Transform/alpha only.
    public static final int MOTION_ENTER_MS = 300;
    public static final int MOTION_EXIT_MS = 190;
    public static final int MOTION_SMALL_MS = 200;
    public static final int MOTION_PRESS_IN_MS = 90;
    public static final int MOTION_PRESS_OUT_MS = 160;
    public static final int MOTION_DOCK_MS = 260;
    public static final int MOTION_TOAST_IN_MS = 240;
    public static final int MOTION_BANNER_MS = 300;
    public static final int MOTION_SELECTION_MS = 240;
    public static final int MOTION_MENU_MS = 300;
    public static final int MOTION_RISE_DP = 14;
    // v1.14.7 picker All <-> Folder clean transition: a short
    // translation-only slide on the list. Alpha stays 1: fading
    // a whole multi-screen list forces a huge offscreen layer
    // and reads as a ghost/double screen on device. Chunks join
    // only after the slide ends, never during it.
    public static final int LIST_SLIDE_DP = 0;
    // v1.14.8 Manager chips: the browse grid is edge-to-edge,
    // so a 16dp whole-column slide left a blank strip and read
    // as a ghost. Half the travel, same soft timing, alpha 1.
    public static final int BROWSE_LIST_SLIDE_DP = 0;
    public static final int LIST_SLIDE_MS = 0;
    public static final int LIST_CHUNK_DELAY_MS = 16;

    /** Sliding segment pill x for a half: 0 or half the inner
     *  track width. Pure so rapid switching maths is tested. */
    public static float segmentPillX(int innerWidthPx, int index) {
        if (innerWidthPx <= 0 || index <= 0) return 0f;
        return innerWidthPx / 2f;
    }

    /**
     * v1.14.7 original-quality viewer: decode the real file at
     * full resolution. A power-of-two sample is used ONLY when
     * the image is huge (over 8192px on a side or over about
     * 20 megapixels, roughly 80 MB as ARGB_8888), so normal
     * photos stay pixel-for-pixel original and pinch zoom is
     * sharp, while a giant image cannot OOM the viewer.
     */
    public static int originalSampleSize(int width, int height) {
        if (width <= 0 || height <= 0) return 1;
        int sample = 1;
        while (width / sample > 8192 || height / sample > 8192
                || (long) (width / sample) * (height / sample)
                    > 20_000_000L) {
            sample *= 2;
        }
        return sample;
    }
    public static int motionMs(boolean reduceMotion, int normalMs) {
        return reduceMotion ? 0 : normalMs;
    }
    /** Sheets use Material 3 fade-through, never a window fade. */
    public static final float SHEET_FADE_THROUGH_SCALE = 1f;
    public static final int SHEET_FADE_THROUGH_MS = 0;
    /** Main pager order: Home, Compress, Files. */
    public static int mainTabIndex(String tab) {
        if ("Home".equals(tab)) return 0;
        if ("Compress".equals(tab)) return 1;
        if ("Files".equals(tab) || "History".equals(tab)) return 2;
        return -1;
    }
    /**
     * v1.14.20 Output Folder chip strip (owner): inside Output
     * the tool chips move ONLY left/right under the finger and
     * the list ONLY up/down. Axis lock for a drag starting on
     * the chip strip: +1 horizontal wins (strip scrolls, parent
     * list must not intercept), -1 vertical wins (list scrolls,
     * strip stays), 0 still undecided under the touch slop.
     */
    public static int chipDragAxis(float dx, float dy, float slop) {
        float ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax < slop && ay < slop) return 0;
        return ax >= ay ? 1 : -1;
    }

    /**
     * Scroll target that rests a chip FULLY inside the strip
     * viewport with the smallest possible movement: already
     * fully visible chips do not move the row at all, a chip
     * clipped at the right scrolls just enough to show its
     * right edge, a chip clipped at the left aligns to the
     * inset. Never rests half-clipped, never overscrolls.
     */
    public static int chipRevealTarget(int scrollX, int viewportW,
            int chipLeft, int chipRight, int inset, int maxScroll) {
        if (viewportW <= 0 || maxScroll <= 0) return 0;
        int target = scrollX;
        if (chipLeft - inset < scrollX) {
            target = chipLeft - inset;
        } else if (chipRight + inset > scrollX + viewportW) {
            target = chipRight + inset - viewportW;
        }
        return Math.max(0, Math.min(maxScroll, target));
    }

    /** +1 page arrives from the right, -1 from the left. */
    public static int slideDirection(int fromIndex, int toIndex) {
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
            return 0;
        }
        return toIndex > fromIndex ? 1 : -1;
    }
    /** Canonical Output chip for a recorded history label.
     *  Jobs record internal names (Speed, Convert,
     *  Trim Audio, Convert Audio, Compress); chips must
     *  match those, not only pretty names (Step 31 critic:
     *  five chips matched nothing). "Compress" is split by
     *  output extension so audio never lands under video. */
    public static String canonicalOutputChip(String entryTool,
            String title) {
        String tool = entryTool == null ? "" : entryTool.trim();
        switch (tool) {
            case "Speed": return "Video Speed";
            case "Convert": return "Video Codec";
            case "Trim": return "Video Cutter";
            case "Trim Audio": return "Audio Cutter";
            case "Convert Audio": return "To M4A";
            case "Extract Audio":
            case "Video Converter": return "Video to Audio";
            case "Batch convert": return "Batch Audio";
            case "To GIF": return "GIF";
            case "Fade in/out": return "Fade";
            case "Cover change": return "Cover";
            case "Compress":
                return isAudioName(title)
                    ? "Compress Audio" : "Compress Video";
            default: return tool;
        }
    }

    /** Step 27: running-job icon by canonical tool, so a
     *  GIF or audio job never wears the compress icon. */
    public static String activityIconForTool(String tool) {
        if (tool == null) return "activity";
        switch (tool) {
            case "Compress Video": case "Quick Compress":
                return "compressVideo";
            case "Platform": return "platform";
            case "Custom": return "custom";
            case "Batch": return "batch";
            case "Video Cutter": return "videoCutter";
            case "Video Merger": return "videoMerger";
            case "Video Speed": return "videoSpeed";
            case "Video Codec": return "codec";
            case "Resize": return "resize";
            case "Video to Audio": return "heroConverter";
            case "Batch Audio": return "batchAudio";
            case "GIF": return "gif";
            case "Audio Cutter": return "audioCutter";
            case "Audio Merger": return "audioMerger";
            case "To M4A": return "toM4a";
            case "Audio Speed": return "audioSpeed";
            case "Compress Audio": return "audioCompress";
            case "Volume": return "volume";
            case "Fade": return "fade";
            case "Cover": return "cover";
            case "Ringtone": return "ringtone";
            case "Compress Image": case "Resize Image":
            case "Convert Image": return "image";
            default: return "activity";
        }
    }

    public static boolean isAudioName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.US);
        return n.endsWith(".m4a") || n.endsWith(".mp3")
            || n.endsWith(".aac") || n.endsWith(".ogg")
            || n.endsWith(".opus") || n.endsWith(".wav")
            || n.endsWith(".flac");
    }

    /** Output label match, including honest tool aliases. */
    public static boolean outputLabelMatches(String label,
                                             String entryTool) {
        return outputLabelMatches(label, entryTool, null);
    }

    public static boolean outputLabelMatches(String label,
            String entryTool, String title) {
        if (label == null || "All".equals(label)) return true;
        return label.equals(
            canonicalOutputChip(entryTool, title));
    }

    // ------------------------------------------------ Step 31 Manager
    /** Output Folder filters: every tool that writes a file,
     *  canonical labels, including image Resize/Convert and
     *  Batch (Step 31 audit: those three were missing, so
     *  their outputs only showed under All). File-less tools
     *  (Smart Scan, Compare, Reset Tone, Presets, Activity)
     *  write no output and get no chip. */
    public static final String[] OUTPUT_TOOL_FILTERS = {
        "All", "Compress Video", "Platform", "Custom",
        "Quick Compress", "Batch", "Video Cutter",
        "Video Merger", "Video Speed", "Video Codec",
        "Resize", "Video to Audio", "Batch Audio", "GIF",
        "Audio Cutter", "Audio Merger", "To M4A",
        "Audio Speed", "Compress Audio", "Volume", "Fade",
        "Cover", "Ringtone", "Compress Image",
        "Resize Image", "Convert Image"};

    /** MediaStore page size for the repository engine. Pages
     *  are read until a short page arrives: no total cap, so
     *  a 10,000-file library is fully visible (Step 31; the
     *  old 4000-per-type cap hid the rest). */
    public static final int MEDIA_PAGE_SIZE = 500;

    public static int mediaPageOffset(int page) {
        return Math.max(0, page) * MEDIA_PAGE_SIZE;
    }

    /** Another page exists only when this page came back full. */
    public static boolean mediaHasMore(int rowsInPage) {
        return rowsInPage >= MEDIA_PAGE_SIZE;
    }

    public static int mediaPageCount(int totalRows) {
        if (totalRows <= 0) return 0;
        return (totalRows + MEDIA_PAGE_SIZE - 1)
            / MEDIA_PAGE_SIZE;
    }

    /** Picker truth from the registry: accepted kinds + multi
     *  for one tool id, or null for a file-less/unknown tool.
     *  Every tool opens only its own type (Step 31). */
    public static ToolRegistry.ToolDef pickerTool(String id) {
        ToolRegistry.ToolDef d = ToolRegistry.byId(id);
        return d != null && d.fileTool ? d : null;
    }

    /**
     * Tools for a Manager selection of {@code count} files of
     * one kind. One file: the full registry menu for that
     * kind (Merger/Batch/Batch Audio/Audio Merger/Compare
     * included, seeded). Many files: only multi tools of
     * that kind, Compare only for exactly two. Many images
     * honestly return empty: there is no batch image tool.
     */
    public static String[][] selectionTools(String kind,
            int count) {
        if (count <= 1) return playerTools(kind);
        int flag = ToolRegistry.kindFromWord(kind);
        if (flag == ToolRegistry.NONE) return new String[0][];
        java.util.List<String[]> rows =
            new java.util.ArrayList<>();
        for (ToolRegistry.ToolDef d : ToolRegistry.TOOLS) {
            if (!d.fileTool || !d.multi || !d.accepts(flag)) {
                continue;
            }
            if ("compare".equals(d.id) && count != 2) continue;
            rows.add(new String[]{d.id, d.name});
        }
        // Step 25: exactly two images compare too (image
        // compare lives in the Image screen Compare tab).
        if (flag == ToolRegistry.IMAGE && count == 2) {
            rows.add(new String[]{"imageCompare", "Compare"});
        }
        return rows.toArray(new String[0][]);
    }

    /** Android 11+ (API 30): modifying/deleting other apps'
     *  media needs the system consent flow
     *  (createDeleteRequest / createWriteRequest). */
    public static boolean needsMediaConsentFlow(int sdk) {
        return sdk >= 30;
    }

    /** System consent requests accept at most 2000 URIs
     *  (targetSdk 36 throws above that); chunk below it. */
    public static final int CONSENT_CHUNK = 1500;

    public static int consentChunkCount(int uris) {
        if (uris <= 0) return 0;
        return (uris + CONSENT_CHUNK - 1) / CONSENT_CHUNK;
    }

    /** Honest access state for the Manager banner:
     *  "full", "limited" (Android 14+ selected photos only)
     *  or "none". Limited is real access, never a prompt. */
    public static String mediaAccessState(int sdk,
            boolean fullVideo, boolean fullImage,
            boolean visualSelected) {
        if (fullVideo && fullImage) return "full";
        if (sdk >= 34 && visualSelected) return "limited";
        if (fullVideo || fullImage) return "full";
        return "none";
    }

    /** Facts a picker row shows for the tool in hand: size,
     *  duration, dimensions and real average bitrate
     *  (size x 8 / duration), only what is known. */
    public static String pickerFactLine(long sizeBytes,
            long durationMs, int width, int height) {
        StringBuilder sb = new StringBuilder();
        if (sizeBytes > 0) sb.append(formatBytes(sizeBytes));
        if (durationMs > 0) {
            if (sb.length() > 0) sb.append(" \u00B7 ");
            sb.append(formatDuration(durationMs));
        }
        if (width > 0 && height > 0) {
            if (sb.length() > 0) sb.append(" \u00B7 ");
            sb.append(width).append("\u00D7").append(height);
        }
        if (sizeBytes > 0 && durationMs >= 1000) {
            long bps = sizeBytes * 8L * 1000L / durationMs;
            String br = bitrateLabel(bps);
            if (!br.isEmpty()) {
                if (sb.length() > 0) sb.append(" \u00B7 ");
                sb.append(br);
            }
        }
        return sb.toString();
    }

    /** Output cell saved label, honest both ways. */
    public static String outputSavedLabel(long inputBytes,
            long outputBytes) {
        if (inputBytes <= 0 || outputBytes <= 0) return "";
        int pct = savedPercent(inputBytes, outputBytes);
        if (pct > 0) return pct + "% saved";
        if (pct < 0) return (-pct) + "% bigger";
        return "Same size";
    }

    /** Fast-scroller thumb fraction 0..1, clamped. */
    public static float fastScrollFraction(int scrollY,
            int contentH, int viewportH) {
        int range = contentH - viewportH;
        if (range <= 0) return 0f;
        float f = (float) scrollY / (float) range;
        return Math.max(0f, Math.min(1f, f));
    }

    public static int fastScrollY(float fraction,
            int contentH, int viewportH) {
        int range = Math.max(0, contentH - viewportH);
        float f = Math.max(0f, Math.min(1f, fraction));
        return Math.round(f * range);
    }

    // v1.12.8 Samsung Gallery dock: hide on scroll down,
    // show on scroll up, always show near the top.
    public static final int DOCK_HIDE_AFTER_DP = 28;
    public static final int DOCK_SHOW_AFTER_DP = 14;
    public static final int DOCK_TOP_SHOW_DP = 72;
    /** Returns 1 show, -1 hide, 0 keep. accumulatedDy in dp. */
    public static int dockScrollDecision(int scrollYDp,
            int accumulatedDyDp, boolean hidden) {
        if (scrollYDp <= DOCK_TOP_SHOW_DP) return 1;
        if (!hidden && accumulatedDyDp >= DOCK_HIDE_AFTER_DP) return -1;
        if (hidden && accumulatedDyDp <= -DOCK_SHOW_AFTER_DP) return 1;
        return 0;
    }
    /** Gallery date section key: same local day = same key. */
    public static long galleryDayKey(long timeMs, long zoneOffsetMs) {
        long local = timeMs + zoneOffsetMs;
        return Math.floorDiv(local, 86400000L);
    }
    public static String galleryDateLabel(long dayKey, long todayKey,
            String formatted) {
        if (dayKey == todayKey) return "Today";
        if (dayKey == todayKey - 1) return "Yesterday";
        return formatted;
    }

    // -------------------------------------- v1.3.1 ghost/blink policy
    // Researched Android practice, applied app-wide: a cancelled
    // ViewPropertyAnimator never runs its end action and leaves the
    // view at whatever partial alpha/scale it reached. Every motion
    // entry point therefore resets first and restores on end/cancel.
    // v1.14.22: no alpha fade on any transition. Outgoing
    // content is removed before incoming is visible and the
    // incoming slide stays opaque, so no ghost/overlap.

    /** Resting content, sheet and pill alpha: fully opaque. */
    public static final float CONTENT_ALPHA = 1f;
    /** v1.14.22: incoming content is opaque from frame one.
     *  Alpha fade + slide read as double/ghost text in the
     *  owner video, so transitions are translation only. */
    public static final float CONTENT_FADE_START_ALPHA = 1f;
    /** Soft vertical navigation travel for non-tab screens. */
    public static final int NAV_TRAVEL_DP = 0;
    public static final int BACK_TRAVEL_DP = 0;
    /** Press scale for small controls only. Large surfaces: 1f. */
    public static final float PRESS_SCALE_SMALL = 0.97f;
    public static final float PRESS_SCALE_LARGE = 1f;
    public static final int PRESS_SCALE_MAX_WIDTH_DP = 220;
    public static final int PRESS_SCALE_MAX_HEIGHT_DP = 120;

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
    public static final int FILES_FILTER_COLUMNS = 4;
    public static final int FILES_FILTER_COUNT = 4;
    public static final int FILES_GRID_CHIP_HEIGHT_DP = 48;
    public static final int FILES_GRID_GAP_DP = 8;
    public static final int FILES_SUMMARY_STRIP_HEIGHT_DP = 64;
    public static final int FILES_SUMMARY_ICON_DP = 34;
    public static final int FILES_EMPTY_CARD_MAX_DP = 136;
    public static final float FILES_CHIP_MAX_SP = 12.5f;
    public static final float FILES_CHIP_MIN_SP = 10.5f;

    /** Empty history uses the empty-state card, not a zero-stat strip. */
    public static boolean showFilesSummary(int finishedJobs) {
        // v1.7.3 user crossed the summary card out: never show it.
        return false;
    }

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
        return filesTextWidthDp("Image", 11) <= inner;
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
        // Clean Files header is only the two filter rows.
        return filesFilterRows() * FILES_GRID_CHIP_HEIGHT_DP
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

    /** Encoder alignment: many hardware encoders require width
     *  and height aligned to 16 and reject e.g. 404x720 outright
     *  (user device, 2026-12-29). Align down, never upscale. */
    public static int align16Down(int value) {
        int v = value - (value % 16);
        return Math.max(32, v);
    }
    public static int[] encoderSafeSize(int w, int h) {
        return new int[]{align16Down(w), align16Down(h)};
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
        if (srcWidth <= 0 || srcHeight <= 0) return new int[]{0, 0};
        int w = srcWidth;
        int h = srcHeight;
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
        public final boolean softwareDecoder;
        /** Backward-compatible test/API alias; now means decoder only. */
        @Deprecated public final boolean softwareCodec;
        public final boolean hdrSdr;
        public final boolean clearEffects;
        FallbackStep(boolean h265, int cap, int fps, int volume,
                     String label) {
            this(h265, cap, fps, volume, label, 128_000, false,
                false, false, false);
        }
        FallbackStep(boolean h265, int cap, int fps, int volume,
                     String label, int audioBitrate, boolean mute,
                     boolean softwareDecoder, boolean hdrSdr,
                     boolean clearEffects) {
            this.h265 = h265; this.capShortSide = cap;
            this.frameRate = fps; this.volumePercent = volume;
            this.label = label; this.audioBitrate = audioBitrate;
            this.mute = mute; this.softwareDecoder = softwareDecoder;
            this.softwareCodec = softwareDecoder;
            this.hdrSdr = hdrSdr; this.clearEffects = clearEffects;
        }
        String key() {
            return h265 + "/" + capShortSide + "/" + frameRate
                + "/" + volumePercent + "/" + audioBitrate + "/" + mute
                + "/" + softwareDecoder + "/" + hdrSdr + "/" + clearEffects;
        }
    }

    /**
     * Attempts from the user's chosen settings down to the safest
     * setting this phone is likely to accept. Output size alone
     * cannot fix a decoder that rejects the source size and rate
     * (1080x2340 is the known case), so later steps also switch to
     * the software decoder while keeping encoder selection independent,
     * cap frame rate, normalise audio, then mute, clear crop and speed
     * effects, and force HDR input to SDR. The final low-resolution
     * attempt returns to Media3's default hardware-first decoder list.
     * Duplicates are removed.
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
            addStep(out, seen, new FallbackStep(false, 0, 0, 100,
                "Default audio decoder final retry", 64_000, false,
                false, false, true));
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
        // If the strict software decoder also rejects the source,
        // make one final low-resolution attempt with Media3's normal
        // hardware-first decoder selection. Decoder and encoder fallback
        // remain independent; this avoids ending on an unavailable
        // software decoder when the device hardware can still decode it.
        int finalCap = Math.min(360, safeCap);
        addStep(out, seen, new FallbackStep(false, finalCap, 24, 100,
            "H.264 " + finalCap + "p default decoder fallback",
            96_000, true, false, true, true));
        return out;
    }

    /** Fallback target size: every retry must truly shrink.
     *  The old chain scaled by cap/baseShort, which is 1.0 when
     *  the chosen target (404) is already below every cap, so
     *  all five tries encoded the identical rejected size.
     *  Steps now scale 100/85/70/55/40 percent, aligned to 16. */
    public static int[] fallbackTargetSize(int targetW, int targetH,
                                           int stepIndex) {
        double[] scale = {1.0, 0.85, 0.70, 0.55, 0.40};
        double f = scale[Math.min(stepIndex, scale.length - 1)];
        int w = (int) Math.round(targetW * f);
        int h = (int) Math.round(targetH * f);
        // Encoder minimum floor (CI #320 evidence): shrinking a
        // small target further (160x120 and below) makes the
        // encoder reject the format outright, so a retry below
        // a 176px short side is not safer, it is guaranteed to
        // fail on encoders with that minimum. Never retry below
        // 176 short side, and never below the chosen target when
        // the target itself is already smaller than that.
        int floor = Math.min(176, shortSide(targetW, targetH));
        int side = shortSide(w, h);
        if (side > 0 && side < floor) {
            double up = (double) floor / side;
            w = (int) Math.round(w * up);
            h = (int) Math.round(h * up);
        }
        return encoderSafeSize(w, h);
    }
    /** Bitrate a fallback attempt should use: never below a
     *  density encoders accept for the size, never absurd. */
    public static int fallbackBitrate(int chosen, int w, int h,
                                      int fps) {
        int rate = fps > 0 ? Math.min(fps, 30) : 25;
        int density = (int) ((long) w * h * rate * 4 / 100);
        return clampVideoBitrate(Math.max(chosen, density), w, h, rate);
    }
    /**
     * Bitrate for one encode attempt. Attempt 0 is the plan the
     * user was shown, so it is only clamped into the encoder band
     * and never raised to a density floor above the promised
     * target. Density raising is a fallback behaviour and starts
     * at attempt 1, where the first settings were refused.
     */
    public static int attemptBitrate(int chosen, int w, int h,
                                     int fps, int stepIndex) {
        if (stepIndex <= 0) {
            return clampVideoBitrate(chosen, w, h, fps);
        }
        return fallbackBitrate(chosen, w, h, fps);
    }

    /** Pre-encode badge words. PASS is a measured verdict and is
     *  never shown before a real file exists; an estimate that
     *  fits says so, and only an already-under original (whose
     *  size is already measured) may say it already fits. */
    public static String preEncodeBadgeLabel(boolean feasible,
                                             boolean alreadyUnder) {
        if (alreadyUnder) return "ALREADY FITS";
        return feasible ? "FITS ESTIMATE" : "EXTREME";
    }

    /**
     * Never-bigger estimate plan: cap the total at 90 percent of
     * the source, then clamp the video bitrate UP to the encoder
     * floor the real encode will use, so the estimate is computed
     * from the effective encode bitrate, never below it. Returns
     * {videoBitrate, audioBitrate, estimateBytes}. When the floor
     * alone exceeds the source, the estimate honestly shows that
     * instead of promising a smaller file the encoder cannot make.
     */
    public static long[] neverBiggerPlan(long sourceBytes,
                                         long durationMs,
                                         int videoBitrate,
                                         int audioBitrate,
                                         int width, int height,
                                         int fps) {
        int video = videoBitrate;
        int audio = audioBitrate;
        if (sourceBytes > 0 && durationMs > 0
                && estimateBytes(video, audio, durationMs)
                        >= sourceBytes) {
            long budgetBps = sourceBytes * 8000L * 90L
                / (durationMs * 100L);
            if (audio > 0) {
                audio = (int) Math.max(32_000,
                    Math.min(audio, budgetBps * 35L / 100L));
            }
            video = (int) Math.max(30_000, budgetBps - audio);
        }
        video = clampVideoBitrate(video, width, height, fps);
        return new long[]{video, audio,
            estimateBytes(video, audio, durationMs)};
    }

    /** True when the user asked for an edit a plain copy of the
     *  original would silently discard. */
    public static boolean copyWouldDiscardEdits(int aspect,
                                                boolean mute,
                                                int chosenHeight,
                                                int sourceShortSide,
                                                int chosenFps,
                                                int sourceFps,
                                                int volumePercent) {
        if (aspect != 0 || mute || volumePercent != 100) return true;
        if (chosenHeight > 0 && sourceShortSide > 0
                && chosenHeight < sourceShortSide) return true;
        return chosenFps > 0 && sourceFps > 0
            && chosenFps < sourceFps;
    }

    /** Measured Platform corrections allowed before giving up. */
    public static final int MAX_PLATFORM_CORRECTIONS = 5;

    /** One more correction only while truly over the limit. */
    public static boolean shouldCorrectPlatform(long actualBytes,
                                                long limitBytes,
                                                int correctionsDone) {
        return limitBytes > 0 && actualBytes > limitBytes
            && correctionsDone < MAX_PLATFORM_CORRECTIONS;
    }

    // Engine wait decisions, pure so cancel/timeout behaviour is
    // unit tested even though Transformer itself needs a device.
    public static final int ENGINE_WAIT = 0;
    public static final int ENGINE_THROW_CANCELLED = 1;
    public static final int ENGINE_THROW_TIMEOUT = 2;

    public static int engineWaitDecision(boolean cancelled,
                                         long cancelSeenAtMs,
                                         long nowMs,
                                         long deadlineMs) {
        if (cancelled && cancelSeenAtMs > 0
                && nowMs - cancelSeenAtMs > 10000) {
            return ENGINE_THROW_CANCELLED;
        }
        if (nowMs > deadlineMs) return ENGINE_THROW_TIMEOUT;
        return ENGINE_WAIT;
    }

    /** A new Transformer may start only when no orphaned export
     *  is still stopping, or its callback has been seen. */
    public static boolean engineReuseAllowed(boolean orphanActive,
                                             boolean orphanCallbackSeen) {
        return !orphanActive || orphanCallbackSeen;
    }

    /** Real codec label from a probed mime type, never assumed. */
    public static String codecLabel(String mime) {
        if (mime == null) return "Unknown codec";
        String m = mime.toLowerCase(java.util.Locale.US);
        if (m.contains("hevc") || m.contains("h265")
                || m.contains("265")) return "H.265";
        if (m.contains("avc") || m.contains("h264")
                || m.contains("264")) return "H.264";
        if (m.contains("av01") || m.contains("av1")) return "AV1";
        if (m.contains("vp9")) return "VP9";
        if (m.contains("vp8")) return "VP8";
        if (m.contains("mp4v")) return "MPEG-4";
        if (m.contains("mp4a") || m.contains("aac")) return "AAC";
        if (m.contains("mpeg") || m.contains("mp3")) return "MP3";
        if (m.contains("wav")) return "WAV";
        if (m.contains("amr")) return "AMR";
        if (m.contains("opus")) return "Opus";
        if (m.contains("flac")) return "FLAC";
        if (m.contains("vorbis")) return "Vorbis";
        if (m.contains("eac3")) return "E-AC-3";
        if (m.contains("ac3")) return "AC-3";
        return mime;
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
        int rate0 = fps > 0 ? Math.min(fps, 60) : 30;
        long px0 = Math.max(1L, (long) width * height);
        // Floor from pixel rate, not a flat table: the old 400k
        // floor at 720p raised every estimate above an already
        // efficient 337 kbps source and made all quality chips
        // identical (user screenshots 2026-12-29).
        int floor = (int) Math.max(STRONG_MIN_VIDEO_BITRATE,
            Math.min(400_000, px0 * rate0 * 15 / 1000));
        int rate = fps > 0 ? Math.min(fps, 60) : 30;
        long pixels = Math.max(1L, (long) width * height);
        long ceiling = Math.max(floor, pixels * rate / 4);
        if (bitrate <= 0) return (int) Math.min(ceiling,
            Math.max(floor, pixels * rate / 12));
        return (int) Math.max(floor, Math.min(ceiling, bitrate));
    }

    /**
     * AAC bitrate band. 320k stereo AAC is a real encoder setting,
     * so the old silent 192k cap made the 320/256k chips fake.
     * The floor is 32k so a target plan that lowers audio to fit
     * is not silently raised back over the limit by the encoder.
     */
    public static final int MAX_AUDIO_BITRATE = 320_000;
    public static int clampAudioBitrate(int bitrate) {
        return clampAudioBitrate(bitrate, MAX_AUDIO_BITRATE);
    }
    /** Clamp to what this phone encoder truly supports. */
    public static int clampAudioBitrate(int bitrate, int maxSupported) {
        int cap = maxSupported > 0
            ? Math.min(MAX_AUDIO_BITRATE, maxSupported)
            : MAX_AUDIO_BITRATE;
        if (bitrate <= 0) return Math.min(128_000, cap);
        return Math.max(Math.min(STRONG_MIN_AUDIO_BITRATE, cap),
            Math.min(cap, bitrate));
    }
    /**
     * Audio chips this phone can truly deliver. A chip above the
     * encoder cap is removed, never shown and silently capped.
     */
    public static int[] audioChipsKbps(int maxSupportedKbps) {
        int cap = maxSupportedKbps > 0
            ? Math.min(320, maxSupportedKbps) : 320;
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (int kb : new int[]{320, 256, 192, 128, 96}) {
            if (kb <= cap) out.add(kb);
        }
        if (out.isEmpty() || out.get(0) < cap) out.add(0, cap);
        int[] result = new int[out.size()];
        for (int i = 0; i < out.size(); i++) result[i] = out.get(i);
        return result;
    }

    // ---- Audio Tools (v1.9.6) ----

    /** Compress Audio bitrate choices, low to high. Every chip is
     *  at or under the phone AAC encoder cap, never fake. */
    public static final int[] AUDIO_COMPRESS_KBPS =
        {32, 48, 64, 96, 128, 192, 256};

    public static int[] audioCompressChipsKbps(int maxSupportedKbps) {
        int cap = maxSupportedKbps > 0
            ? Math.min(320, maxSupportedKbps) : 320;
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (int kb : AUDIO_COMPRESS_KBPS) {
            if (kb <= cap) out.add(kb);
        }
        if (out.isEmpty()) out.add(Math.max(32, cap));
        int[] result = new int[out.size()];
        for (int i = 0; i < out.size(); i++) result[i] = out.get(i);
        return result;
    }

    /**
     * Default Compress Audio bitrate: about half the source rate,
     * snapped down to a real chip, never above 128k and never at
     * or above the source rate when the source is known. A source
     * already at 32k or below returns 32k and the screen says the
     * file is already small instead of promising a shrink.
     */
    public static int defaultAudioCompressKbps(int sourceKbps,
                                               int maxSupportedKbps) {
        int[] chips = audioCompressChipsKbps(maxSupportedKbps);
        if (sourceKbps <= 0) {
            for (int kb : chips) if (kb == 96) return 96;
            return chips[0];
        }
        int want = Math.min(128, sourceKbps / 2);
        int best = chips[0];
        for (int kb : chips) {
            if (kb <= want) best = kb;
        }
        if (best >= sourceKbps && chips[0] < sourceKbps) {
            best = chips[0];
            for (int kb : chips) {
                if (kb < sourceKbps) best = kb;
            }
        }
        return best;
    }

    /** True when compressing cannot honestly promise smaller. */
    public static boolean audioAlreadySmall(int sourceKbps,
                                            int chosenKbps) {
        return sourceKbps > 0 && chosenKbps >= sourceKbps;
    }

    /**
     * Honest audio size estimate from bitrate and duration.
     * Container overhead is included; the measured file after
     * encoding is the truth and never-bigger retries guard it.
     */
    public static long audioEstimateBytes(int kbps, long durationMs,
                                          float speed) {
        if (kbps <= 0 || durationMs <= 0) return 0;
        float s = (Float.isNaN(speed) || Float.isInfinite(speed)
            || speed <= 0) ? 1f : speed;
        double seconds = durationMs / 1000.0 / s;
        return Math.round(kbps * 1000.0 / 8.0 * seconds) + 4096;
    }

    // ---- Step 16 Compress Audio ----

    public static final int AUDIO_PRESET_VOICE = 0;
    public static final int AUDIO_PRESET_MUSIC = 1;
    public static final int AUDIO_PRESET_SMALLEST = 2;
    public static final int AUDIO_PRESET_TARGET = 3;
    public static final int AUDIO_PRESET_CUSTOM = 4;
    /** AAC audio object types (official CodecProfileLevel
     *  values): LC = 2, HE (SBR) = 5. */
    public static final int AAC_PROFILE_LC = 2;
    public static final int AAC_PROFILE_HE = 5;
    /** HE-AAC only at very low bitrate, never for Music. */
    public static final int AUDIO_HE_MAX_KBPS = 48;
    /** Honest floor for target mode: below this the sound
     *  is too soft to promise, so the target is refused. */
    public static final int AUDIO_TARGET_MIN_KBPS = 16;

    public static int audioPresetKbps(int preset) {
        switch (preset) {
            case AUDIO_PRESET_VOICE: return 64;
            case AUDIO_PRESET_MUSIC: return 128;
            case AUDIO_PRESET_SMALLEST: return 32;
            default: return 0;
        }
    }

    public static boolean audioPresetMono(int preset) {
        return preset == AUDIO_PRESET_VOICE
            || preset == AUDIO_PRESET_SMALLEST;
    }

    public static String audioPresetName(int preset) {
        switch (preset) {
            case AUDIO_PRESET_VOICE: return "Voice";
            case AUDIO_PRESET_MUSIC: return "Music";
            case AUDIO_PRESET_SMALLEST: return "Smallest";
            case AUDIO_PRESET_TARGET: return "Target size";
            default: return "Custom";
        }
    }

    public static String audioPresetSub(int preset) {
        switch (preset) {
            case AUDIO_PRESET_VOICE:
                return "Mono, best for speech and voice notes";
            case AUDIO_PRESET_MUSIC:
                return "Keeps stereo, good everyday quality";
            case AUDIO_PRESET_SMALLEST:
                return "Mono, softest sound, smallest file";
            default:
                return "";
        }
    }

    /** Profile truth: HE only very low bitrate, only when
     *  the phone encoder really supports it, never Music. */
    public static int audioCompressProfile(int preset,
            int kbps, boolean heSupported) {
        if (heSupported && kbps > 0
                && kbps <= AUDIO_HE_MAX_KBPS
                && preset != AUDIO_PRESET_MUSIC) {
            return AAC_PROFILE_HE;
        }
        return AAC_PROFILE_LC;
    }

    public static String audioProfileName(int profile) {
        return profile == AAC_PROFILE_HE ? "HE-AAC" : "AAC-LC";
    }

    public static final String AUDIO_HE_COMPAT_NOTE =
        "HE-AAC: some old players may not play this file. "
        + "Voice and Music use AAC-LC, which plays almost "
        + "everywhere.";

    public static final String AUDIO_HE_UNSUPPORTED_NOTE =
        "HE-AAC is not supported by this phone encoder, "
        + "so this uses AAC-LC and will sound softer.";

    /** Kbps a target size needs, container overhead and a
     *  3% safety margin already taken out. 0 = unknown. */
    public static int audioTargetKbps(long targetBytes,
            long durationMs) {
        if (targetBytes <= 4096 || durationMs <= 0) return 0;
        double usable = targetBytes * 0.97 - 4096;
        if (usable <= 0) return 0;
        double kbps = usable * 8.0 / (durationMs / 1000.0)
            / 1000.0;
        return (int) Math.floor(kbps);
    }

    /** Smallest honest size for this length (target floor). */
    public static long audioSmallestBytes(long durationMs) {
        return audioEstimateBytes(AUDIO_TARGET_MIN_KBPS,
            durationMs, 1f);
    }

    /**
     * Plan error or null. Never-bigger is the promise: a
     * preset whose estimate is not below the source is
     * refused plainly instead of silently retrying lower
     * behind a "cannot shrink" message (Step 16 critic).
     */
    public static String audioCompressPlanError(
            long sourceBytes, long durationMs, int preset,
            int kbps, long targetBytes) {
        if (durationMs <= 0) {
            return "Could not read that audio file.";
        }
        if (preset == AUDIO_PRESET_TARGET) {
            if (targetBytes <= 0) {
                return "Type a target size first.";
            }
            if (sourceBytes > 0
                    && sourceBytes <= targetBytes) {
                return "This file is already "
                    + formatBytes(sourceBytes)
                    + ", under your "
                    + formatBytes(targetBytes)
                    + " target. Share it unchanged or "
                    + "save a copy.";
            }
            int need = audioTargetKbps(targetBytes,
                durationMs);
            if (need < AUDIO_TARGET_MIN_KBPS) {
                return "Too small for this length. The "
                    + "smallest honest size is about "
                    + formatBytes(
                        audioSmallestBytes(durationMs))
                    + ".";
            }
            return null;
        }
        if (kbps <= 0) return "Choose a preset first.";
        long est = audioEstimateBytes(kbps, durationMs, 1f);
        if (sourceBytes > 0 && est >= sourceBytes) {
            return "Already smaller than this preset. "
                + "Compressing at " + kbps
                + " kbps cannot honestly make this file "
                + "smaller.";
        }
        return null;
    }

    /** Default preset, quality first: Music for real
     *  stereo music, Voice for mono, else the first preset
     *  that honestly shrinks. Smallest is never default
     *  unless nothing else can shrink. */
    public static int audioCompressDefaultPreset(
            long sourceBytes, long durationMs,
            int sourceChannels) {
        if (sourceChannels == 1) {
            if (audioCompressPlanError(sourceBytes,
                    durationMs, AUDIO_PRESET_VOICE,
                    audioPresetKbps(AUDIO_PRESET_VOICE), 0)
                    == null) {
                return AUDIO_PRESET_VOICE;
            }
            return AUDIO_PRESET_SMALLEST;
        }
        if (audioCompressPlanError(sourceBytes, durationMs,
                AUDIO_PRESET_MUSIC,
                audioPresetKbps(AUDIO_PRESET_MUSIC), 0)
                == null) {
            return AUDIO_PRESET_MUSIC;
        }
        if (audioCompressPlanError(sourceBytes, durationMs,
                AUDIO_PRESET_VOICE,
                audioPresetKbps(AUDIO_PRESET_VOICE), 0)
                == null) {
            return AUDIO_PRESET_VOICE;
        }
        return AUDIO_PRESET_SMALLEST;
    }

    /** Measured correction: proportional, 3% margin, at
     *  least 1 kbps of movement, floor 8 kbps. */
    public static int audioCompressCorrectedKbps(
            int kbps, long actualBytes, long limitBytes) {
        if (kbps <= 0 || actualBytes <= 0
                || limitBytes <= 0) {
            return kbps;
        }
        double scaled = kbps * (double) limitBytes
            / actualBytes * 0.97;
        int next = (int) Math.floor(scaled);
        if (actualBytes > limitBytes && next >= kbps) {
            next = kbps - 1;
        }
        if (actualBytes < limitBytes && next <= kbps) {
            next = kbps + 1;
        }
        return Math.max(8, next);
    }

    /** The never-bigger / never-above-target gate, measured. */
    public static boolean audioCompressResultOk(
            long actualBytes, long sourceBytes,
            long targetBytes) {
        if (actualBytes <= 0) return false;
        if (sourceBytes > 0 && actualBytes >= sourceBytes) {
            return false;
        }
        return targetBytes <= 0
            || actualBytes <= targetBytes;
    }

    public static String audioCompressSavingText(
            long sourceBytes, long estimateBytes) {
        if (sourceBytes <= 0 || estimateBytes <= 0
                || estimateBytes >= sourceBytes) {
            return "";
        }
        return "Save about "
            + formatBytes(sourceBytes - estimateBytes)
            + " (" + savedPercent(sourceBytes,
                estimateBytes) + "%)";
    }

    public static String audioCompressOutputName(
            String sourceName, int preset, int kbps) {
        String base = sourceName == null ? "audio"
            : sourceName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.trim().replaceAll("\\s+", "_");
        if (base.isEmpty()) base = "audio";
        String tag;
        switch (preset) {
            case AUDIO_PRESET_VOICE: tag = "voice"; break;
            case AUDIO_PRESET_MUSIC: tag = "music"; break;
            case AUDIO_PRESET_SMALLEST:
                tag = "smallest"; break;
            case AUDIO_PRESET_TARGET: tag = "target"; break;
            default: tag = "custom"; break;
        }
        return base + "_" + tag + "_" + Math.max(0, kbps)
            + "k.m4a";
    }

    /** A/B listen window: 10 seconds from the seed
     *  position or the quarter point, clamped inside. */
    public static long[] audioCompressSampleWindow(
            long durationMs, long seedMs) {
        long length = Math.min(10_000,
            Math.max(0, durationMs));
        long start = seedMs > 0 ? seedMs
            : Math.max(0, durationMs / 4);
        start = Math.max(0,
            Math.min(start, Math.max(0,
                durationMs - length)));
        return new long[]{start, start + length, length};
    }

    /** Output duration after a speed change, milliseconds. */
    public static long audioSpeedDurationMs(long durationMs,
                                            float speed) {
        if (durationMs <= 0) return 0;
        float s = clampSpeed(speed);
        return Math.max(1L, Math.round(durationMs / s));
    }

    /** Volume tool range: 10 percent to 200 percent. */
    public static int clampVolumePercent(int percent) {
        return Math.max(10, Math.min(200, percent));
    }

    public static String volumeLabel(int percent) {
        int p = clampVolumePercent(percent);
        return p == 100 ? "Original volume" : p + "% volume";
    }

    // ------------------------------------------------ Step 17 Volume
    // Loudness maths, ITU-R BS.1770 integrated loudness:
    // K-weighting (high shelf + RLB high-pass, coefficients
    // derived parametrically per sample rate so they match
    // the published 48 kHz table at 48 kHz), 400 ms blocks
    // stepping 100 ms, channel weights 1.0 (L/R/C) and 1.41
    // (surround), absolute gate -70 LUFS, relative gate
    // -10 LU, L = -0.691 + 10*log10(mean block power).
    // Sanity vector: 0 dBFS 997 Hz sine, one channel,
    // reads -3.01 LUFS; both channels -23 dBFS reads
    // -23 LUFS. All processing is 32-bit float streaming;
    // a whole file is never held in memory.

    public static final int VOLUME_MODE_GAIN = 0;
    public static final int VOLUME_MODE_NORMALIZE = 1;
    /** Sample-peak ceiling, stated honestly as sample
     *  peak, not true peak. */
    public static final double VOLUME_CEILING_DB = -1.0;
    public static final double VOLUME_MAX_BOOST_DB = 24.0;

    /** Normalize targets offered, plain words in UI. */
    public static double[] normalizeTargetsLufs() {
        return new double[]{-14, -16, -23};
    }

    public static String normalizeTargetLabel(double lufs) {
        if (lufs == -14) return "-14 LUFS · Streaming";
        if (lufs == -16) return "-16 LUFS · Podcast";
        if (lufs == -23) return "-23 LUFS · Broadcast";
        return Math.round(lufs) + " LUFS";
    }

    public static double percentToDb(int percent) {
        return 20.0 * Math.log10(
            clampVolumePercent(percent) / 100.0);
    }

    public static double dbToLinear(double db) {
        return Math.pow(10.0, db / 20.0);
    }

    public static double linearToDb(double linear) {
        return linear <= 0 ? Double.NEGATIVE_INFINITY
            : 20.0 * Math.log10(linear);
    }

    public static String dbLabel(double db) {
        if (Double.isInfinite(db) || Double.isNaN(db)) {
            return "-inf dB";
        }
        return String.format(java.util.Locale.US,
            "%+.1f dB", db);
    }

    public static String lufsLabel(double lufs) {
        if (Double.isInfinite(lufs) || Double.isNaN(lufs)) {
            return "silent";
        }
        return String.format(java.util.Locale.US,
            "%.1f LUFS", lufs);
    }

    public static String peakDbLabel(double peakDb) {
        if (Double.isInfinite(peakDb)
                || Double.isNaN(peakDb)) {
            return "no peak";
        }
        return String.format(java.util.Locale.US,
            "%.1f dB peak", peakDb);
    }

    /** K-weighting biquads for a sample rate:
     *  [stage][b0,b1,b2,a1,a2], stage 0 shelf, 1 RLB. */
    public static double[][] kWeightingCoeffs(int sampleRate) {
        double fs = sampleRate > 0 ? sampleRate : 48000;
        // Stage 1: high shelf (head effect).
        double f0 = 1681.974450955533;
        double g = 3.999843853973347;
        double q = 0.7071752369554196;
        double k = Math.tan(Math.PI * f0 / fs);
        double vh = Math.pow(10.0, g / 20.0);
        double vb = Math.pow(vh, 0.4996667741545416);
        double a0 = 1.0 + k / q + k * k;
        double[] shelf = {
            (vh + vb * k / q + k * k) / a0,
            2.0 * (k * k - vh) / a0,
            (vh - vb * k / q + k * k) / a0,
            2.0 * (k * k - 1.0) / a0,
            (1.0 - k / q + k * k) / a0};
        // Stage 2: RLB high-pass.
        double f1 = 38.13547087602444;
        double q1 = 0.5003270373238773;
        double k1 = Math.tan(Math.PI * f1 / fs);
        double a01 = 1.0 + k1 / q1 + k1 * k1;
        double[] hp = {1.0, -2.0, 1.0,
            2.0 * (k1 * k1 - 1.0) / a01,
            (1.0 - k1 / q1 + k1 * k1) / a01};
        return new double[][]{shelf, hp};
    }

    /** BS.1770 channel weight by position (L R C Ls Rs,
     *  then LFE excluded). Mono/stereo are exact. */
    public static double loudnessChannelWeight(int index) {
        if (index < 0) return 0;
        if (index <= 2) return 1.0;
        if (index <= 4) return 1.41;
        return 0.0;
    }

    /**
     * Streaming BS.1770 meter. Feed interleaved float
     * frames in chunks of any size; only one energy value
     * per 100 ms hop is kept, so a long audiobook costs
     * almost no memory. Also tracks sample peak and
     * full-scale (clipped) sample count.
     */
    public static final class LoudnessMeter {
        private final int sampleRate;
        private final int channels;
        private final double[][] coeff;
        private final double[][] state; // per ch [x1,x2,y1,y2] x2 stages packed
        private final int hopFrames;
        private double hopEnergy;
        private int hopCount;
        private final java.util.ArrayList<Double> hops =
            new java.util.ArrayList<>();
        private double peak;
        private long clippedSamples;
        private long clippedRun;
        private long clippedMaxRun;
        private long totalSamples;
        private long totalFrames;

        public LoudnessMeter(int sampleRate, int channels) {
            this.sampleRate = sampleRate > 0
                ? sampleRate : 48000;
            this.channels = Math.max(1, channels);
            this.coeff = kWeightingCoeffs(this.sampleRate);
            this.state = new double[this.channels][8];
            this.hopFrames = Math.max(1,
                this.sampleRate / 10);
        }

        public void accept(float[] frames, int frameCount) {
            if (frames == null || frameCount <= 0) return;
            int limit = Math.min(frameCount,
                frames.length / channels);
            for (int i = 0; i < limit; i++) {
                double frameEnergy = 0;
                for (int ch = 0; ch < channels; ch++) {
                    double x = frames[i * channels + ch];
                    double ax = Math.abs(x);
                    if (ax > peak) peak = ax;
                    if (ax >= 0.999) {
                        clippedSamples++;
                        clippedRun++;
                        if (clippedRun > clippedMaxRun) {
                            clippedMaxRun = clippedRun;
                        }
                    } else {
                        clippedRun = 0;
                    }
                    totalSamples++;
                    double y = biquad(x, coeff[0],
                        state[ch], 0);
                    y = biquad(y, coeff[1], state[ch], 4);
                    frameEnergy +=
                        loudnessChannelWeight(ch) * y * y;
                }
                hopEnergy += frameEnergy;
                hopCount++;
                totalFrames++;
                if (hopCount >= hopFrames) {
                    hops.add(hopEnergy);
                    hopEnergy = 0;
                    hopCount = 0;
                }
            }
        }

        private static double biquad(double x, double[] c,
                double[] s, int off) {
            double y = c[0] * x + c[1] * s[off]
                + c[2] * s[off + 1]
                - c[3] * s[off + 2] - c[4] * s[off + 3];
            s[off + 1] = s[off];
            s[off] = x;
            s[off + 3] = s[off + 2];
            s[off + 2] = y;
            return y;
        }

        /** 400 ms block powers (75% overlap). A file
         *  shorter than one block is one block. */
        public double[] blockPowers() {
            java.util.ArrayList<Double> all =
                new java.util.ArrayList<>(hops);
            if (hopCount > 0) all.add(hopEnergy);
            if (all.isEmpty() || totalFrames == 0) {
                return new double[0];
            }
            if (all.size() < 4) {
                double sum = 0;
                for (double h : all) sum += h;
                return new double[]{sum / totalFrames};
            }
            double[] blocks = new double[all.size() - 3];
            for (int i = 0; i < blocks.length; i++) {
                double sum = all.get(i) + all.get(i + 1)
                    + all.get(i + 2) + all.get(i + 3);
                blocks[i] = sum / (4.0 * hopFrames);
            }
            return blocks;
        }

        /** Integrated loudness, -inf when silent (no
         *  block clears the -70 LUFS absolute gate). */
        public double integratedLufs() {
            return gatedLufs(blockPowers());
        }

        public double peakLinear() { return peak; }
        public double peakDb() { return linearToDb(peak); }
        public long clippedSamples() {
            return clippedSamples;
        }
        public long totalSamples() { return totalSamples; }
        public long totalFrames() { return totalFrames; }
        public boolean silent() {
            return peak <= 0
                || Double.isInfinite(integratedLufs());
        }
        /** Already clipped: flat tops, meaning runs of
         *  full-scale samples in a row. A clean sine
         *  touching 0 dBFS only visits full scale for a
         *  sample or two and is not flagged. */
        public boolean alreadyClipped() {
            return clippedMaxRun >= 8;
        }
        public long clippedMaxRun() {
            return clippedMaxRun;
        }
    }

    /** BS.1770 gating over block powers. */
    public static double gatedLufs(double[] blockPowers) {
        if (blockPowers == null || blockPowers.length == 0) {
            return Double.NEGATIVE_INFINITY;
        }
        double absSum = 0;
        int absCount = 0;
        for (double p : blockPowers) {
            if (p > 0 && -0.691 + 10.0 * Math.log10(p)
                    > -70.0) {
                absSum += p;
                absCount++;
            }
        }
        if (absCount == 0) {
            return Double.NEGATIVE_INFINITY;
        }
        double relGate = -0.691
            + 10.0 * Math.log10(absSum / absCount) - 10.0;
        double sum = 0;
        int count = 0;
        for (double p : blockPowers) {
            if (p > 0 && -0.691 + 10.0 * Math.log10(p)
                    > Math.max(-70.0, relGate)) {
                sum += p;
                count++;
            }
        }
        if (count == 0) return Double.NEGATIVE_INFINITY;
        return -0.691 + 10.0 * Math.log10(sum / count);
    }

    /**
     * Gain for Normalize. With the limiter on, the full
     * loudness gain is applied and the limiter holds the
     * ceiling; with it off, gain stops at the ceiling so
     * nothing clips, and the result may sit below target
     * (said plainly, never faked). Boost is capped.
     */
    public static double normalizeGainDb(double lufs,
            double peakDb, double targetLufs,
            boolean limiter) {
        if (Double.isInfinite(lufs) || Double.isNaN(lufs)) {
            return 0;
        }
        double gain = targetLufs - lufs;
        gain = Math.max(-VOLUME_MAX_BOOST_DB,
            Math.min(VOLUME_MAX_BOOST_DB, gain));
        if (!limiter && !Double.isInfinite(peakDb)) {
            gain = Math.min(gain,
                VOLUME_CEILING_DB - peakDb);
        }
        return gain;
    }

    /** True when normalize cannot reach the target
     *  without the limiter (peak ceiling binds). */
    public static boolean normalizePeakLimited(double lufs,
            double peakDb, double targetLufs) {
        if (Double.isInfinite(lufs)
                || Double.isInfinite(peakDb)) {
            return false;
        }
        return targetLufs - lufs
            > VOLUME_CEILING_DB - peakDb + 0.05;
    }

    /** Predicted peak after gain, limiter-aware. */
    public static double predictedPeakDb(double peakDb,
            double gainDb, boolean limiter) {
        if (Double.isInfinite(peakDb)) return peakDb;
        double after = peakDb + gainDb;
        return limiter
            ? Math.min(after, VOLUME_CEILING_DB) : after;
    }

    /** Plan error or null. measuredLufs may be NaN when
     *  measurement has not run yet (gain mode only). */
    public static String volumePlanError(long durationMs,
            int mode, int percent, double targetLufs,
            double measuredLufs) {
        if (durationMs <= 0) {
            return "This file could not be read.";
        }
        if (!Double.isNaN(measuredLufs)
                && Double.isInfinite(measuredLufs)) {
            return "This file is silent. Volume cannot "
                + "add sound that is not there.";
        }
        if (mode == VOLUME_MODE_NORMALIZE) {
            return null;
        }
        if (clampVolumePercent(percent) == 100) {
            return "Volume is already original. Move the "
                + "slider or choose Normalize.";
        }
        return null;
    }

    public static String volumeOutputName(String name,
            int mode, int percent, double targetLufs) {
        String base = name == null ? "audio" : name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("[^A-Za-z0-9_-]+", "_");
        if (base.isEmpty()) base = "audio";
        if (mode == VOLUME_MODE_NORMALIZE) {
            return base + "_normalized_"
                + Math.abs(Math.round(targetLufs))
                + "lufs.m4a";
        }
        return base + "_volume_"
            + clampVolumePercent(percent) + "pct.m4a";
    }

    // ------------------------------------------------ Step 18 Fade
    // Fade maths, one truth for the drawn curve, the
    // preview samples and the saved file: every gain
    // below is what the owner hears. Curves follow the
    // professional shapes (linear t, exponential t^2,
    // S-curve cosine (1-cos(pi t))/2 with zero slope at
    // both ends); fade-out is the same curve mirrored.
    // Fades never overlap longer than the file: when
    // fade-in + fade-out exceed the length they shrink
    // in the same proportion and the screen shows the
    // real lengths, never a silent clamp.

    public static final int FADE_CURVE_LINEAR = 0;
    public static final int FADE_CURVE_EXPONENTIAL = 1;
    public static final int FADE_CURVE_SMOOTH = 2;
    public static final int FADE_MAX_MS = 15_000;
    public static final int FADE_DEFAULT_MS = 3_000;

    public static int clampFadeCurve(int curve) {
        return curve == FADE_CURVE_LINEAR
                || curve == FADE_CURVE_EXPONENTIAL
            ? curve : FADE_CURVE_SMOOTH;
    }

    public static int clampFadeMs(int ms) {
        return Math.max(0, Math.min(FADE_MAX_MS, ms));
    }

    public static String fadeCurveLabel(int curve) {
        switch (clampFadeCurve(curve)) {
            case FADE_CURVE_LINEAR: return "Linear";
            case FADE_CURVE_EXPONENTIAL:
                return "Exponential";
            default: return "Smooth";
        }
    }

    public static String fadeCurvePlain(int curve) {
        switch (clampFadeCurve(curve)) {
            case FADE_CURVE_LINEAR:
                return "Steady rate. Short fades.";
            case FADE_CURVE_EXPONENTIAL:
                return "Gentle start, stronger end. "
                    + "Musical fade-outs.";
            default:
                return "Soft at both ends. Long fades.";
        }
    }

    /** Curve gain at t in 0..1 (0 silence, 1 full). */
    public static double fadeCurveGain(int curve,
            double t) {
        double x = Math.max(0, Math.min(1, t));
        switch (clampFadeCurve(curve)) {
            case FADE_CURVE_LINEAR: return x;
            case FADE_CURVE_EXPONENTIAL: return x * x;
            default:
                return (1.0 - Math.cos(Math.PI * x)) / 2.0;
        }
    }

    /**
     * Real fade lengths {inMs, outMs} for a file: chosen
     * 0-15 s each, shrunk in proportion when together
     * they exceed the file, so they meet but never
     * overlap past the whole file.
     */
    public static long[] effectiveFadeMs(int fadeInMs,
            int fadeOutMs, long durationMs) {
        long in = clampFadeMs(fadeInMs);
        long out = clampFadeMs(fadeOutMs);
        if (durationMs > 0 && in + out > durationMs) {
            double scale = (double) durationMs
                / (in + out);
            in = Math.round(in * scale);
            out = durationMs - in;
            if (out < 0) {
                out = 0;
                in = durationMs;
            }
        }
        return new long[]{in, out};
    }

    /** True when the chosen fades had to shrink. */
    public static boolean fadeWasClamped(int fadeInMs,
            int fadeOutMs, long durationMs) {
        long[] eff = effectiveFadeMs(fadeInMs, fadeOutMs,
            durationMs);
        return eff[0] != clampFadeMs(fadeInMs)
            || eff[1] != clampFadeMs(fadeOutMs);
    }

    /**
     * Gain for one result frame. Fade-in reaches full
     * exactly at its last frame; fade-out reaches near
     * silence at the final frame. Where the two meet
     * the gains multiply, exactly as drawn.
     */
    public static double fadeGainAt(long frameIndex,
            long totalFrames, long fadeInFrames,
            long fadeOutFrames, int curve) {
        if (totalFrames <= 0) return 1.0;
        double gain = 1.0;
        if (fadeInFrames > 0
                && frameIndex < fadeInFrames) {
            gain *= fadeCurveGain(curve,
                (frameIndex + 1.0) / fadeInFrames);
        }
        long fromEnd = totalFrames - 1 - frameIndex;
        if (fadeOutFrames > 0 && fromEnd < fadeOutFrames) {
            gain *= fadeCurveGain(curve,
                (fromEnd + 1.0) / fadeOutFrames);
        }
        return gain;
    }

    /** Same gain by time, for drawing the curve. */
    public static double fadeGainAtMs(long positionMs,
            long durationMs, long fadeInMs,
            long fadeOutMs, int curve) {
        if (durationMs <= 0) return 1.0;
        double gain = 1.0;
        if (fadeInMs > 0 && positionMs < fadeInMs) {
            gain *= fadeCurveGain(curve,
                (double) positionMs / fadeInMs);
        }
        long fromEnd = durationMs - positionMs;
        if (fadeOutMs > 0 && fromEnd < fadeOutMs) {
            gain *= fadeCurveGain(curve,
                (double) fromEnd / fadeOutMs);
        }
        return gain;
    }

    /** Plan error or null; resultMs is after any seed. */
    public static String fadePlanError(long resultMs,
            int fadeInMs, int fadeOutMs) {
        if (resultMs <= 0) {
            return "This file could not be read.";
        }
        if (resultMs < 200) {
            return "This audio is too short to fade.";
        }
        if (clampFadeMs(fadeInMs) <= 0
                && clampFadeMs(fadeOutMs) <= 0) {
            return "Choose a fade first. Both are off.";
        }
        return null;
    }

    public static String fadeSecondsLabel(long ms) {
        if (ms <= 0) return "Off";
        return String.format(java.util.Locale.US,
            "%.1f seconds", ms / 1000.0);
    }

    public static String fadeOutputName(String name,
            int fadeInMs, int fadeOutMs, int curve,
            long startMs) {
        String base = name == null ? "audio" : name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("[^A-Za-z0-9_-]+", "_");
        if (base.isEmpty()) base = "audio";
        return base + "_fade_in"
            + (clampFadeMs(fadeInMs) / 100)
            + "_out" + (clampFadeMs(fadeOutMs) / 100)
            + "_" + fadeCurveLabel(curve)
                .toLowerCase(java.util.Locale.US)
            + (startMs > 0
                ? "_from" + (startMs / 1000) + "s" : "")
            + ".m4a";
    }

    // ---- Step 20 Ringtone ----
    // Type values match RingtoneManager.TYPE_* exactly
    // (official: RINGTONE=1, NOTIFICATION=2, ALARM=4);
    // 0 is Zyro's save-only choice, never sent to Android.
    public static final int TONE_SAVE_ONLY = 0;
    public static final int TONE_RINGTONE = 1;
    public static final int TONE_NOTIFICATION = 2;
    public static final int TONE_ALARM = 4;
    public static final long TONE_SUGGEST_MS = 30_000;
    public static final long TONE_MIN_MS = 1_000;
    public static final long TONE_WARN_MS = 60_000;

    public static int clampToneType(int type) {
        return type == TONE_RINGTONE
                || type == TONE_NOTIFICATION
                || type == TONE_ALARM
            ? type : TONE_SAVE_ONLY;
    }

    public static String toneTypeLabel(int type) {
        switch (clampToneType(type)) {
            case TONE_RINGTONE: return "Ringtone";
            case TONE_NOTIFICATION: return "Notification";
            case TONE_ALARM: return "Alarm";
            default: return "Save only";
        }
    }

    /** MediaStore folder per type (official audio
     *  collections: Ringtones/, Notifications/, Alarms/). */
    public static String toneFolderName(int type) {
        switch (clampToneType(type)) {
            case TONE_NOTIFICATION: return "Notifications";
            case TONE_ALARM: return "Alarms";
            default: return "Ringtones";
        }
    }

    /** {IS_RINGTONE, IS_NOTIFICATION, IS_ALARM} values:
     *  exactly one flag is 1 for a real tone type. */
    public static int[] toneFlags(int type) {
        int t = clampToneType(type);
        return new int[]{
            t == TONE_RINGTONE ? 1 : 0,
            t == TONE_NOTIFICATION ? 1 : 0,
            t == TONE_ALARM ? 1 : 0};
    }

    /**
     * Suggested selection {startMs, endMs}: the whole
     * file when it is 30 s or shorter, else a 30-second
     * window from the seed moment (player position).
     * A seed at/past the end falls back to the last
     * 30 seconds so the screen never opens empty; the
     * seed itself is stated on screen either way.
     */
    public static long[] suggestedToneRange(
            long durationMs, long seedMs) {
        long dur = Math.max(0, durationMs);
        if (dur <= TONE_SUGGEST_MS) {
            return new long[]{0, dur};
        }
        long start = Math.max(0, seedMs);
        if (start >= dur) start = dur - TONE_SUGGEST_MS;
        long end = Math.min(dur, start + TONE_SUGGEST_MS);
        return new long[]{start, end};
    }

    /** Plan error or null for a tone selection. */
    public static String toneRangeError(long durationMs,
            long startMs, long endMs) {
        if (durationMs <= 0) {
            return "This file could not be read.";
        }
        if (startMs < 0 || endMs <= startMs
                || endMs > durationMs) {
            return "Choose a part inside the file.";
        }
        if (endMs - startMs < TONE_MIN_MS) {
            return "Choose at least 1 second of sound.";
        }
        return null;
    }

    /**
     * Fade lengths {inMs, outMs} when the fade switch
     * is on: a soft 0.5 s in and 1 s out, shrunk on
     * short selections so a full-volume middle stays.
     * Off is exactly {0, 0}.
     */
    public static long[] toneFadeMs(boolean fadeOn,
            long lengthMs) {
        if (!fadeOn || lengthMs <= 0) {
            return new long[]{0, 0};
        }
        long in = Math.min(500, lengthMs / 10);
        long out = Math.min(1000, lengthMs / 5);
        return new long[]{in, out};
    }

    /** User tone name, cleaned; never empty. */
    public static String toneNameClean(String name,
            String fallback) {
        String n = name == null ? "" : name.trim();
        int dot = n.lastIndexOf('.');
        if (dot > 0 && n.length() - dot <= 5) {
            n = n.substring(0, dot).trim();
        }
        n = safeDisplayName(n);
        if ("video.mp4".equals(n) || n.isEmpty()) {
            n = fallback == null ? "" : fallback.trim();
            int d = n.lastIndexOf('.');
            if (d > 0) n = n.substring(0, d).trim();
            n = safeDisplayName(n);
            if ("video.mp4".equals(n) || n.isEmpty()) {
                n = "Zyro Ringtone";
            }
        }
        if (n.length() > 60) n = n.substring(0, 60).trim();
        return n.isEmpty() ? "Zyro Ringtone" : n;
    }

    /** Unique output name per plan, so two tones from
     *  one file never collide in the queue. */
    public static String toneOutputName(String toneName,
            int type, long startMs, long endMs,
            boolean fadeOn) {
        String base = toneNameClean(toneName, null)
            .replaceAll("[^A-Za-z0-9_-]+", "_");
        if (base.isEmpty()) base = "Zyro_Ringtone";
        long lenSec = Math.max(0, endMs - startMs) / 1000;
        return base + "_"
            + toneTypeLabel(type)
                .toLowerCase(java.util.Locale.US)
                .replace(' ', '_')
            + "_from" + (Math.max(0, startMs) / 1000)
            + "s_len" + lenSec + "s"
            + (fadeOn ? "_fade" : "") + ".m4a";
    }

    /**
     * Which previous tone to remember before a set:
     * when the current default is already ours, keep
     * the older saved previous (the pre-Zyro tone);
     * otherwise the current default becomes previous.
     * Nulls are silent/none and stay null.
     */
    public static String tonePreviousToKeep(
            String currentUri, String ourUri,
            String savedPreviousUri) {
        if (currentUri != null && ourUri != null
                && ourUri.equals(currentUri)) {
            return savedPreviousUri;
        }
        return currentUri;
    }

    /** Read-back proof: the system default really is
     *  the tone we set. Anything else is not success. */
    public static boolean toneSetVerified(
            String actualUri, String copiedUri) {
        return actualUri != null && copiedUri != null
            && actualUri.equals(copiedUri);
    }

    // ---- Step 21 Reset Tone history ----
    // One history list per type, newest first, shared
    // storage with the Ringtone tool. An entry is
    // {uri, name, timeMs, source}; uri "" is silent/none
    // (the phone had no tone), timeMs 0 is a tone saved
    // before history existed. Sources say how the entry
    // got there, in plain words on screen.
    public static final int TONE_HISTORY_MAX = 20;
    public static final String TONE_SRC_PREVIOUS = "previous";
    public static final String TONE_SRC_ZYRO = "zyro";
    public static final String TONE_SRC_BEFORE_RESTORE =
        "before-restore";
    public static final String TONE_SRC_SYSTEM = "system";

    public static String toneSourceLabel(String source) {
        if (TONE_SRC_ZYRO.equals(source)) {
            return "Zyro tone";
        }
        if (TONE_SRC_BEFORE_RESTORE.equals(source)) {
            return "Was current before a restore";
        }
        if (TONE_SRC_SYSTEM.equals(source)) {
            return "Phone default";
        }
        return "Previous tone";
    }

    private static String toneFieldEscape(String s) {
        if (s == null) return "";
        return s.replace("%", "%25")
            .replace("\t", "%09")
            .replace("\n", "%0A")
            .replace("\r", "%0D");
    }

    private static String toneFieldUnescape(String s) {
        if (s == null) return "";
        return s.replace("%09", "\t")
            .replace("%0A", "\n")
            .replace("%0D", "\r")
            .replace("%25", "%");
    }

    /** Encode history entries for SharedPreferences. */
    public static String toneHistoryEncode(
            java.util.List<String[]> entries) {
        if (entries == null || entries.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (String[] e : entries) {
            if (e == null || count >= TONE_HISTORY_MAX) {
                continue;
            }
            if (count > 0) out.append('\n');
            out.append(toneFieldEscape(
                    e.length > 0 ? e[0] : ""))
                .append('\t')
                .append(toneFieldEscape(
                    e.length > 1 ? e[1] : ""))
                .append('\t')
                .append(e.length > 2 ? e[2] : "0")
                .append('\t')
                .append(toneFieldEscape(
                    e.length > 3 ? e[3] : TONE_SRC_PREVIOUS));
            count++;
        }
        return out.toString();
    }

    /** Decode history; damaged lines are skipped, never
     *  crash the screen, and the list is capped. */
    public static java.util.List<String[]> toneHistoryDecode(
            String encoded) {
        java.util.List<String[]> out =
            new java.util.ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return out;
        for (String line : encoded.split("\n", -1)) {
            if (line.isEmpty()
                    || out.size() >= TONE_HISTORY_MAX) {
                continue;
            }
            String[] f = line.split("\t", -1);
            if (f.length < 4) continue;
            long time;
            try {
                time = Long.parseLong(f[2].trim());
            } catch (Exception e) {
                continue;
            }
            out.add(new String[]{
                toneFieldUnescape(f[0]),
                toneFieldUnescape(f[1]),
                String.valueOf(Math.max(0, time)),
                toneFieldUnescape(f[3])});
        }
        return out;
    }

    /**
     * Add one entry at the front. The same Uri already
     * in history moves to the front with its new name,
     * time and source instead of duplicating, so the
     * list stays a clean set of tones the user can pick.
     */
    public static String toneHistoryAdd(String encoded,
            String uri, String name, long timeMs,
            String source) {
        String cleanUri = uri == null ? "" : uri;
        java.util.List<String[]> entries =
            toneHistoryDecode(encoded);
        entries.removeIf(e -> cleanUri.equals(e[0]));
        entries.add(0, new String[]{cleanUri,
            name == null ? "" : name.trim(),
            String.valueOf(Math.max(0, timeMs)),
            source == null || source.isEmpty()
                ? TONE_SRC_PREVIOUS : source});
        return toneHistoryEncode(entries);
    }

    /** First history entry that is not already current,
     *  or null: the one-tap Restore target. */
    public static String[] toneHistoryRestoreTarget(
            java.util.List<String[]> entries,
            String currentUri) {
        if (entries == null) return null;
        String current = currentUri == null ? "" : currentUri;
        for (String[] e : entries) {
            if (e != null && e.length > 0
                    && !current.equals(e[0])) {
                return e;
            }
        }
        return null;
    }

    // Restore decision codes, one truth for engine+screen.
    public static final int TONE_RESTORE_OK = 0;
    public static final int TONE_RESTORE_ALREADY = 1;
    public static final int TONE_RESTORE_DELETED = 2;
    public static final int TONE_RESTORE_NO_PERMISSION = 3;
    public static final int TONE_RESTORE_NOTHING = 4;

    public static int toneRestoreDecision(
            String currentUri, String targetUri,
            boolean targetExists, boolean canWrite,
            boolean hasTarget) {
        if (!hasTarget) return TONE_RESTORE_NOTHING;
        String current = currentUri == null ? "" : currentUri;
        String target = targetUri == null ? "" : targetUri;
        if (current.equals(target)) {
            return TONE_RESTORE_ALREADY;
        }
        if (!target.isEmpty() && !targetExists) {
            return TONE_RESTORE_DELETED;
        }
        if (!canWrite) return TONE_RESTORE_NO_PERMISSION;
        return TONE_RESTORE_OK;
    }

    /** System-default restore proof: Android may store
     *  the settings Uri itself or the resolved tone Uri,
     *  either read-back is a real confirmation. */
    public static boolean toneSystemDefaultVerified(
            String actualUri, String defaultUri,
            String resolvedUri) {
        if (actualUri == null || actualUri.isEmpty()) {
            return false;
        }
        return actualUri.equals(defaultUri)
            || actualUri.equals(resolvedUri);
    }

    /** When a history entry was saved, plain words.
     *  timeMs 0 means saved before history existed. */
    public static String toneHistoryTimeLabel(
            long timeMs, long nowMs) {
        if (timeMs <= 0) return "Saved earlier";
        long diff = Math.max(0, nowMs - timeMs);
        if (diff < 60_000) return "Just now";
        if (diff < 3_600_000) {
            long min = diff / 60_000;
            return min + (min == 1 ? " minute ago"
                : " minutes ago");
        }
        if (diff < 86_400_000) {
            long hours = diff / 3_600_000;
            return hours + (hours == 1 ? " hour ago"
                : " hours ago");
        }
        return new java.text.SimpleDateFormat(
            "d MMM yyyy, h:mm a", Locale.US)
            .format(new java.util.Date(timeMs));
    }

    /**
     * Streaming fade writer state, 32-bit float: frames
     * are held back only by the fade-out length, so a
     * released frame is guaranteed past the fade-out
     * region; at the end the held tail gets its exact
     * fade-out gains. Memory is bounded by one fade-out
     * (max 15 s), however long the file is. Fade-in
     * gains apply as frames arrive. The same
     * fadeGainAt maths drives preview and export.
     */
    public static final class FadeStream {
        private final int channels;
        private final long fadeInFrames;
        private final long fadeOutFrames;
        private final int curve;
        private final float[] ring;
        private int ringHead;
        private int ringCount;
        private long framesIn;
        private long framesOut;

        public FadeStream(int channels, long fadeInFrames,
                long fadeOutFrames, int curve) {
            this.channels = Math.max(1, channels);
            this.fadeInFrames = Math.max(0, fadeInFrames);
            this.fadeOutFrames =
                Math.max(0, fadeOutFrames);
            this.curve = clampFadeCurve(curve);
            this.ring = new float[(int) Math.min(
                fadeOutFrames, Integer.MAX_VALUE
                    / Math.max(1, channels))
                * this.channels];
        }

        private double fadeInGain(long frameIndex) {
            if (fadeInFrames <= 0
                    || frameIndex >= fadeInFrames) {
                return 1.0;
            }
            return fadeCurveGain(curve,
                (frameIndex + 1.0) / fadeInFrames);
        }

        /** Feed frames; returns frames safe to encode. */
        public float[] accept(float[] frames,
                int frameCount) {
            if (frames == null || frameCount <= 0) {
                return new float[0];
            }
            int limit = Math.min(frameCount,
                frames.length / channels);
            float[] out = new float[limit * channels];
            int outFrames = 0;
            for (int i = 0; i < limit; i++) {
                double g = fadeInGain(framesIn);
                if (fadeOutFrames <= 0) {
                    for (int ch = 0; ch < channels; ch++) {
                        out[outFrames * channels + ch] =
                            (float) (frames[
                                i * channels + ch] * g);
                    }
                    outFrames++;
                    framesOut++;
                } else {
                    if (ringCount == fadeOutFrames) {
                        int head = ringHead;
                        for (int ch = 0;
                                ch < channels; ch++) {
                            out[outFrames * channels + ch]
                                = ring[head * channels
                                    + ch];
                        }
                        outFrames++;
                        framesOut++;
                        ringHead = (int) ((ringHead + 1)
                            % fadeOutFrames);
                        ringCount--;
                    }
                    int tail = (int) ((ringHead + ringCount)
                        % fadeOutFrames);
                    for (int ch = 0; ch < channels; ch++) {
                        ring[tail * channels + ch] =
                            (float) (frames[
                                i * channels + ch] * g);
                    }
                    ringCount++;
                }
                framesIn++;
            }
            if (outFrames == limit) return out;
            float[] trimmed =
                new float[outFrames * channels];
            System.arraycopy(out, 0, trimmed, 0,
                trimmed.length);
            return trimmed;
        }

        /** Held tail with exact fade-out gains. */
        public float[] flush() {
            float[] out =
                new float[ringCount * channels];
            for (int i = 0; i < ringCount; i++) {
                long frameIndex = framesOut + i;
                long fromEnd = framesIn - 1 - frameIndex;
                double g = fadeOutFrames > 0
                    ? fadeCurveGain(curve,
                        (fromEnd + 1.0) / fadeOutFrames)
                    : 1.0;
                int src = (int) ((ringHead + i)
                    % Math.max(1, fadeOutFrames));
                for (int ch = 0; ch < channels; ch++) {
                    out[i * channels + ch] = (float)
                        (ring[src * channels + ch] * g);
                }
            }
            framesOut += ringCount;
            ringCount = 0;
            ringHead = 0;
            return out;
        }

        public long framesIn() { return framesIn; }
        public long framesOut() { return framesOut; }
    }

    // ------------------------------------------------ Step 19 Cover

    /** Cover container truth, from magic bytes first. */
    public static final int COVER_FMT_UNKNOWN = 0;
    public static final int COVER_FMT_M4A = 1;
    public static final int COVER_FMT_MP3 = 2;
    public static final int COVER_FMT_OPUS = 3;
    public static final int COVER_FMT_VORBIS = 4;
    public static final int COVER_FMT_OTHER = 5;
    public static final int COVER_MAX_SIDE = 1024;

    public static int coverFormatFromMagic(byte[] head,
            String name) {
        if (head != null && head.length >= 12) {
            String at4 = new String(head, 4, 4,
                java.nio.charset.StandardCharsets.US_ASCII);
            if ("ftyp".equals(at4)) return COVER_FMT_M4A;
            String at0 = new String(head, 0, 4,
                java.nio.charset.StandardCharsets.US_ASCII);
            if ("OggS".equals(at0)) {
                String text = new String(head,
                    java.nio.charset.StandardCharsets.US_ASCII);
                if (text.contains("OpusHead")) {
                    return COVER_FMT_OPUS;
                }
                if (text.contains("vorbis")) {
                    return COVER_FMT_VORBIS;
                }
                return COVER_FMT_OTHER;
            }
            if ("fLaC".equals(at0) || "RIFF".equals(at0)
                    || at0.startsWith("#!AM")) {
                return COVER_FMT_OTHER;
            }
        }
        if (head != null && head.length >= 3
                && head[0] == 'I' && head[1] == 'D'
                && head[2] == '3') {
            return COVER_FMT_MP3;
        }
        if (head != null && head.length >= 2
                && (head[0] & 0xFF) == 0xFF
                && (head[1] & 0xE0) == 0xE0
                && (head[1] & 0x06) != 0) {
            return COVER_FMT_MP3; // MPEG audio frame sync
        }
        String n = name == null ? ""
            : name.toLowerCase(java.util.Locale.US);
        if (n.endsWith(".m4a") || n.endsWith(".mp4")
                || n.endsWith(".m4b")) {
            return COVER_FMT_M4A;
        }
        if (n.endsWith(".mp3")) return COVER_FMT_MP3;
        if (n.endsWith(".opus")) return COVER_FMT_OPUS;
        if (n.endsWith(".ogg") || n.endsWith(".oga")) {
            return COVER_FMT_VORBIS;
        }
        if (n.endsWith(".flac") || n.endsWith(".wav")
                || n.endsWith(".amr") || n.endsWith(".aac")
                || n.endsWith(".wma")) {
            return COVER_FMT_OTHER;
        }
        return COVER_FMT_UNKNOWN;
    }

    public static String coverFormatLabel(int format) {
        switch (format) {
            case COVER_FMT_M4A: return "M4A";
            case COVER_FMT_MP3: return "MP3";
            case COVER_FMT_OPUS: return "Opus";
            case COVER_FMT_VORBIS: return "Ogg Vorbis";
            case COVER_FMT_OTHER: return "Audio";
            default: return "Unknown";
        }
    }

    /** Saved extension; conversion target wins. */
    public static String coverExtension(int format,
            int convertFormat) {
        if (convertFormat >= 0) {
            return extractExtension(convertFormat);
        }
        switch (format) {
            case COVER_FMT_MP3: return "mp3";
            case COVER_FMT_OPUS: return "opus";
            case COVER_FMT_VORBIS: return "ogg";
            default: return "m4a";
        }
    }

    public static boolean coverNeedsConversion(int format) {
        return format != COVER_FMT_M4A
            && format != COVER_FMT_MP3
            && format != COVER_FMT_OPUS
            && format != COVER_FMT_VORBIS;
    }

    public static int clampCoverZoom(int zoomPermille) {
        return Math.max(1000, Math.min(4000, zoomPermille));
    }

    /**
     * Square crop rectangle {x, y, side} in source pixels.
     * Zoom 1000 = largest square that fits; pan -1000..1000
     * moves across the slack on each axis. The drawn
     * preview and the saved JPEG use this one maths.
     */
    public static int[] coverCropRect(int width, int height,
            int zoomPermille, int panX, int panY) {
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        int zoom = clampCoverZoom(zoomPermille);
        int side = Math.max(1,
            Math.min(w, h) * 1000 / zoom);
        int slackX = w - side;
        int slackY = h - side;
        int px = Math.max(-1000, Math.min(1000, panX));
        int py = Math.max(-1000, Math.min(1000, panY));
        int x = slackX * (px + 1000) / 2000;
        int y = slackY * (py + 1000) / 2000;
        return new int[]{x, y, side};
    }

    /** Saved square side: never upscale a small picture. */
    public static int coverOutputSide(int cropSide) {
        return Math.max(1,
            Math.min(COVER_MAX_SIDE, cropSide));
    }

    public static long coverEstimateBytes(long sourceBytes,
            long oldCoverBytes, long newCoverBytes,
            boolean converting, int kbps, long durationMs) {
        if (converting) {
            long audio = audioEstimateBytes(kbps,
                durationMs, 1f);
            return audio > 0
                ? audio + Math.max(0, newCoverBytes) + 4096
                : -1;
        }
        if (sourceBytes <= 0) return -1;
        return Math.max(1024, sourceBytes
            - Math.max(0, oldCoverBytes)
            + Math.max(0, newCoverBytes) + 4096);
    }

    public static String coverOutputName(String name,
            int format, int convertFormat) {
        String base = name == null ? "audio" : name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("[^A-Za-z0-9_-]+", "_");
        if (base.isEmpty()) base = "audio";
        return base + "_cover."
            + coverExtension(format, convertFormat);
    }

    /** Distinct output name per edit so two different
     *  covers/details for one file are two queue jobs,
     *  never a false duplicate. Suffix is a short hash
     *  of the edit itself (fields + staged picture). */
    public static String coverOutputName(String name,
            int format, int convertFormat, String editKey) {
        String plain = coverOutputName(name, format,
            convertFormat);
        int dot = plain.lastIndexOf('.');
        int hash = editKey == null ? 0 : editKey.hashCode();
        return plain.substring(0, dot) + "_"
            + String.format(java.util.Locale.US, "%06x",
                hash & 0xFFFFFF)
            + plain.substring(dot);
    }

    public static String coverYearError(String year) {
        String y = year == null ? "" : year.trim();
        if (y.isEmpty()) return null;
        if (y.length() != 4) {
            return "Year should be 4 numbers, like 2024.";
        }
        for (int i = 0; i < 4; i++) {
            if (!Character.isDigit(y.charAt(i))) {
                return "Year should be 4 numbers, like 2024.";
            }
        }
        return null;
    }

    public static String coverTrackError(String track) {
        String t = track == null ? "" : track.trim();
        if (t.isEmpty()) return null;
        String[] parts = t.split("/", -1);
        if (parts.length > 2) {
            return "Track should be like 3 or 3/12.";
        }
        for (String part : parts) {
            try {
                int v = Integer.parseInt(part.trim());
                if (v <= 0 || v > 999) {
                    return "Track should be like 3 or 3/12.";
                }
            } catch (Exception e) {
                return "Track should be like 3 or 3/12.";
            }
        }
        return null;
    }

    private static final int[] OGG_CRC_TABLE =
        buildOggCrcTable();

    private static int[] buildOggCrcTable() {
        int[] table = new int[256];
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int j = 0; j < 8; j++) {
                r = (r & 0x80000000) != 0
                    ? (r << 1) ^ 0x04C11DB7 : r << 1;
            }
            table[i] = r;
        }
        return table;
    }

    /** Ogg page CRC (polynomial 0x04C11DB7, no reflection,
     *  initial 0). Pure; page CRC field must be zeroed. */
    public static int oggCrc32(byte[] data, int off,
            int len) {
        int crc = 0;
        int end = Math.min(data.length, off + len);
        for (int i = Math.max(0, off); i < end; i++) {
            crc = (crc << 8) ^ OGG_CRC_TABLE[
                ((crc >>> 24) ^ data[i]) & 0xFF];
        }
        return crc;
    }

    /** ID3 synchsafe size decode, -1 when invalid. */
    public static int id3Synchsafe(byte[] b, int off) {
        if (b == null || off + 4 > b.length) return -1;
        int value = 0;
        for (int i = 0; i < 4; i++) {
            if ((b[off + i] & 0x80) != 0) return -1;
            value = (value << 7) | (b[off + i] & 0x7F);
        }
        return value;
    }

    public static void writeId3Synchsafe(
            java.io.ByteArrayOutputStream out, int value) {
        int v = Math.max(0, value);
        out.write((v >> 21) & 0x7F);
        out.write((v >> 14) & 0x7F);
        out.write((v >> 7) & 0x7F);
        out.write(v & 0x7F);
    }

    /** Image bytes inside a FLAC picture block, or null. */
    public static byte[] flacPictureImage(byte[] block) {
        if (block == null || block.length < 32) return null;
        int pos = 4; // picture type
        long mimeLen = readBe32(block, pos); pos += 4;
        if (mimeLen < 0 || pos + mimeLen + 4 > block.length) {
            return null;
        }
        pos += (int) mimeLen;
        long descLen = readBe32(block, pos); pos += 4;
        if (descLen < 0 || pos + descLen + 20 > block.length) {
            return null;
        }
        pos += (int) descLen + 16; // w/h/depth/colours
        long dataLen = readBe32(block, pos); pos += 4;
        if (dataLen <= 0 || pos + dataLen > block.length) {
            return null;
        }
        byte[] image = new byte[(int) dataLen];
        System.arraycopy(block, pos, image, 0,
            (int) dataLen);
        return coverMime(image) != null ? image : null;
    }

    private static long readBe32(byte[] b, int off) {
        if (off + 4 > b.length) return -1;
        return ((long) (b[off] & 0xFF) << 24)
            | ((b[off + 1] & 0xFF) << 16)
            | ((b[off + 2] & 0xFF) << 8)
            | (b[off + 3] & 0xFF);
    }

    /**
     * Streaming lookahead limiter, 32-bit float. Gain is
     * applied first; a 5 ms lookahead ring lets the gain
     * envelope pull down before a peak arrives, with a
     * soft-knee ceiling as the final guard, so 200%
     * stays clean instead of harsh-clipping. Output is
     * delayed by the lookahead; flush() emits the tail
     * so length is preserved exactly.
     */
    public static final class Limiter {
        private final int channels;
        private final int lookaheadFrames;
        private final double ceiling;
        private final double knee;
        private final double releaseCoeff;
        private final float[] ring;
        private int ringHead;
        private int ringCount;
        private double envelope = 1.0;
        private long framesIn;
        private long framesOut;

        public Limiter(int sampleRate, int channels,
                double ceilingDb) {
            this.channels = Math.max(1, channels);
            int rate = sampleRate > 0 ? sampleRate : 48000;
            this.lookaheadFrames =
                Math.max(16, rate * 5 / 1000);
            this.ceiling = dbToLinear(ceilingDb);
            this.knee = ceiling * 0.7;
            // ~100 ms release.
            this.releaseCoeff = Math.exp(
                -1.0 / (0.100 * rate));
            this.ring = new float[
                (lookaheadFrames + 1) * this.channels];
        }

        public int lookaheadFrames() {
            return lookaheadFrames;
        }

        /** Soft-knee ceiling: identity below the knee,
         *  smoothly approaching the ceiling above it,
         *  never reaching full scale. */
        public double softClip(double x) {
            double ax = Math.abs(x);
            if (ax <= knee) return x;
            double over = (ax - knee) / (ceiling - knee);
            double y = knee + (ceiling - knee)
                * Math.tanh(over);
            return x < 0 ? -y : y;
        }

        /**
         * Process gained frames. Returns frames ready to
         * write (input minus lookahead still held).
         * When limiter is off the caller still gets the
         * soft ceiling only if it asks for it; plain
         * gain without limiter is the caller's choice
         * and is labelled as clipping risk in the UI.
         */
        public float[] process(float[] frames,
                int frameCount, double gainLinear) {
            int limit = Math.min(frameCount,
                frames.length / channels);
            float[] out = new float[
                Math.max(0, limit) * channels];
            int outFrames = 0;
            for (int i = 0; i < limit; i++) {
                // Frame peak after gain drives envelope.
                double framePeak = 0;
                for (int ch = 0; ch < channels; ch++) {
                    double v = frames[i * channels + ch]
                        * gainLinear;
                    ring[ringHead * channels + ch] =
                        (float) v;
                    framePeak = Math.max(framePeak,
                        Math.abs(v));
                }
                ringHead = (ringHead + 1)
                    % (lookaheadFrames + 1);
                ringCount++;
                framesIn++;
                double needed = framePeak > ceiling
                    ? ceiling / framePeak : 1.0;
                if (needed < envelope) {
                    // Attack is spread over the lookahead
                    // by construction: the peak is still
                    // held in the ring when this lands.
                    envelope = needed;
                } else {
                    envelope = needed
                        + (envelope - needed)
                            * releaseCoeff;
                }
                if (ringCount > lookaheadFrames) {
                    int tail = (ringHead
                        - lookaheadFrames - 1
                        + (lookaheadFrames + 1) * 2)
                        % (lookaheadFrames + 1);
                    for (int ch = 0; ch < channels; ch++) {
                        double v = ring[tail * channels
                            + ch] * envelope;
                        out[outFrames * channels + ch] =
                            (float) softClip(v);
                    }
                    outFrames++;
                    framesOut++;
                    ringCount--;
                }
            }
            if (outFrames == limit) return out;
            float[] trimmed =
                new float[outFrames * channels];
            System.arraycopy(out, 0, trimmed, 0,
                trimmed.length);
            return trimmed;
        }

        /** Emit the held lookahead tail at end. */
        public float[] flush() {
            float[] out = new float[ringCount * channels];
            int outFrames = 0;
            while (ringCount > 0) {
                int tail = (ringHead - ringCount
                    + (lookaheadFrames + 1) * 2)
                    % (lookaheadFrames + 1);
                for (int ch = 0; ch < channels; ch++) {
                    double v = ring[tail * channels + ch]
                        * envelope;
                    out[outFrames * channels + ch] =
                        (float) softClip(v);
                }
                outFrames++;
                framesOut++;
                ringCount--;
            }
            return out;
        }

        public long framesIn() { return framesIn; }
        public long framesOut() { return framesOut; }
        public double envelope() { return envelope; }
    }

    /** Plain codec name for an audio mime, never invented. */
    public static String audioCodecLabel(String mime) {
        if (mime == null) return "Audio";
        switch (mime) {
            case "audio/mp4a-latm": return "AAC";
            case "audio/mpeg": return "MP3";
            case "audio/opus": return "Opus";
            case "audio/vorbis": return "Vorbis";
            case "audio/flac": return "FLAC";
            case "audio/raw": return "WAV";
            case "audio/amr-wb": return "AMR-WB";
            case "audio/amr": return "AMR";
            case "audio/3gpp": return "AMR";
            case "audio/ac3": return "AC-3";
            case "audio/eac3": return "E-AC-3";
            default: return "Audio";
        }
    }

    /** Snap a kbps value down to a real chip, never above cap. */
    public static int snapAudioKbps(int kbps, int maxSupportedKbps) {
        int[] chips = audioCompressChipsKbps(maxSupportedKbps);
        int best = chips[0];
        for (int kb : chips) if (kb <= kbps) best = kb;
        return best;
    }

    public static final String CONVERT_AUDIO_NOTE =
        "Convert audio to M4A, MP3, WAV or Opus. Only "
        + "formats this phone can truly write are offered; "
        + "nothing fake is shown.";

    /** Audio tool labels that save an M4A result. */
    public static boolean isAudioToolLabel(String tool) {
        return "Compress Audio".equals(tool)
            || "Extract Audio".equals(tool)
            || "Trim Audio".equals(tool)
            || "Convert Audio".equals(tool)
            || "To M4A".equals(tool)
            || "Audio Speed".equals(tool)
            || "Volume".equals(tool);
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
    public static String exportErrorMessage(String codeName,
                                            String raw) {
        return exportErrorMessage(codeName, raw, false);
    }

    /** Audio jobs get audio advice, never video advice. */
    public static String exportErrorMessage(String codeName,
                                            String raw,
                                            boolean audio) {
        String code = codeName == null ? "" : codeName;
        String low = raw == null ? "" : raw.toLowerCase(Locale.US);
        if (code.contains("NO_PERMISSION") || low.contains("permission")) {
            return "Zyro Compress no longer has access to that "
                + (audio ? "audio file. " : "video. ")
                + "Pick it again and try once more.";
        }
        if (code.contains("FILE_NOT_FOUND")
                || low.contains("no such file")) {
            return "That " + (audio ? "audio" : "video")
                + " file could not be found. "
                + "It may have been moved or deleted. Pick it again.";
        }
        if (code.contains("DECOD") || low.contains("decoder")
                || low.contains("sizeandrate")) {
            return audio
                ? "This phone decoder could not read this audio "
                    + "file, even with the software decoder. "
                    + "The file itself is not damaged."
                : "This phone decoder could not read this video "
                    + "at its original size, even with the software "
                    + "decoder. The video itself is not damaged.";
        }
        if (code.contains("AUDIO_PROCESSING")) {
            return audio
                ? "This audio could not be processed on this "
                    + "phone. Try a lower bitrate, or pick the "
                    + "file again."
                : "The audio in this video could not be processed. "
                    + "Try Mute in the options, then compress again.";
        }
        if (code.contains("MUXING")) {
            return "The finished file could not be written. "
                + "Check free storage, then try again.";
        }
        if (code.contains("ENCOD") || code.contains("FRAME_PROCESSING")
                || low.contains("encoder") || low.contains("codec")
                || low.contains("frame processing")) {
            return audio
                ? "This phone codec rejected this audio, even "
                    + "after safer retries at lower bitrate with "
                    + "the software decoder."
                : "This phone codec rejected this video, even "
                    + "after safer H.264 retries with the software "
                    + "decoder and no audio.";
        }
        if (low.contains("cancel")) return "Cancelled";
        return audio
            ? "This audio job failed. Try a lower bitrate, or "
                + "pick the file again."
            : "Compression failed on this video. Try H.264 "
                + "Compatible with a lower resolution, or pick "
                + "the video again.";
    }

    /** Explain non-size fallback changes without hiding encoder choice. */
    public static String fallbackEngineNote(boolean softwareDecoder,
                                            boolean hdrSdr,
                                            boolean clearEffects,
                                            boolean defaultDecoderRetry,
                                            int originalAudioBitrate,
                                            int actualAudioBitrate) {
        StringBuilder note = new StringBuilder();
        if (softwareDecoder) {
            note.append("Software decoder used; video encoder remains automatic. ");
        }
        if (defaultDecoderRetry) {
            note.append("Final retry used Media3's default hardware-first decoder selection. ");
        }
        if (originalAudioBitrate > 0 && actualAudioBitrate > 0
                && actualAudioBitrate < originalAudioBitrate) {
            note.append("Audio bitrate reduced from ")
                .append(originalAudioBitrate / 1000).append(" to ")
                .append(actualAudioBitrate / 1000).append(" kbps. ");
        }
        if (hdrSdr) note.append("HDR input interpreted as SDR. ");
        if (clearEffects) {
            note.append("Crop and visual effects removed; volume "
                + "restored to 100% if it was changed. Speed kept. ");
        }
        return note.toString();
    }

    public static String trimNum(double v) {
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
        return (int) Math.max(STRONG_MIN_VIDEO_BITRATE,
            Math.round(total - audioBitrate));
    }

    /** Output must be retried smaller when it did not shrink. */
    public static boolean shouldRetrySmaller(long actualBytes,
                                             long inputBytes) {
        return inputBytes > 0 && actualBytes >= inputBytes;
    }

    /** Corrected total bitrate aiming safely under the original. */
    public static int smallerRetryVideoBitrate(int previousVideoBitrate,
            int audioBitrate, long actualBytes, long inputBytes) {
        if (actualBytes <= 0 || inputBytes <= 0) {
            return Math.max(MIN_VIDEO_BITRATE, previousVideoBitrate / 2);
        }
        long target = Math.max(1L, inputBytes * 82L / 100L);
        return retryVideoBitrate(previousVideoBitrate, audioBitrate,
            actualBytes, target);
    }

    /** Audio retry bitrate, always truly lower than before. */
    public static int smallerRetryAudioBitrate(int previousAudioBitrate,
            long actualBytes, long inputBytes) {
        int prev = previousAudioBitrate > 0 ? previousAudioBitrate : 128_000;
        double scale = actualBytes > 0 && inputBytes > 0
            ? Math.min(0.7, (double) inputBytes / actualBytes * 0.82)
            : 0.5;
        return clampAudioBitrate((int) Math.round(prev * scale));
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

    /** Decimal units, matching platform limits: 1 MB = 1,000,000 B. */
    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        double kb = bytes / 1000.0;
        if (kb < 1000) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1000;
        if (mb < 1000) {
            return mb < 100 ? String.format(Locale.US, "%.1f MB", mb)
                           : String.format(Locale.US, "%.0f MB", mb);
        }
        double gb = mb / 1000;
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
            return sanitizePresetName(name) + "|" + height + "|" + fps
                + "|" + sizePercent + "|" + audioKbps;
        }
        public static QualityPreset decode(String raw) {
            try {
                // Parse the four numbers from the right so an old
                // name containing a pipe still recovers whole.
                String[] p = raw.split("\\|", -1);
                int n = p.length;
                if (n < 5) return null;
                StringBuilder name = new StringBuilder();
                for (int i = 0; i < n - 4; i++) {
                    if (i > 0) name.append(' ');
                    name.append(p[i]);
                }
                return new QualityPreset(
                    sanitizePresetName(name.toString()),
                    Integer.parseInt(p[n - 4]),
                    Integer.parseInt(p[n - 3]),
                    Integer.parseInt(p[n - 2]),
                    Integer.parseInt(p[n - 1]));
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
        public long bytes() { return Math.round(sizeMb * 1_000_000); }
        public String encode() {
            return sanitizePresetName(name) + "|" + sizeMb;
        }
        public static TargetPreset decode(String raw) {
            try {
                int i = raw.lastIndexOf('|');
                return new TargetPreset(
                    sanitizePresetName(raw.substring(0, i)),
                    Double.parseDouble(raw.substring(i + 1)));
            } catch (Exception e) { return null; }
        }
        public String sizeLabel() {
            if (sizeMb >= 1000) return trimNum(sizeMb / 1000) + " GB";
            return trimNum(sizeMb) + " MB";
        }
    }

    public static TargetPreset[] defaultTargetPresets() {
        return new TargetPreset[]{
            new TargetPreset("GitHub", 10),
            new TargetPreset("Discord", 20),
            new TargetPreset("Gmail", 25),
            new TargetPreset("Stories / Nitro Basic", 50),
            new TargetPreset("Messenger / BlueSky", 100),
            new TargetPreset("Nitro / Reels", 1000),
            new TargetPreset("Twitter / X", 512),
            new TargetPreset("WhatsApp Document / Telegram", 2000),
            new TargetPreset("Telegram Premium", 4000),
            new TargetPreset("Large target", 8000),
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

    // -------------------------------------------------- Files home
    // v1.14.18 Files redesign (owner preview): real storage
    // maths, Downloads detection, favourites encoding and the
    // Compress route for a selection. Pure, so tests pin them.

    /** Used percent of internal storage, 0..100, never fake. */
    public static int storageUsedPercent(long usedBytes,
                                         long totalBytes) {
        if (totalBytes <= 0 || usedBytes <= 0) return 0;
        long pct = Math.round(usedBytes * 100.0 / totalBytes);
        return (int) Math.max(0, Math.min(100, pct));
    }

    /** Preview style GB: 136.9 GB, whole totals as 256 GB. */
    public static String formatGb(long bytes) {
        if (bytes <= 0) return "0 GB";
        double gb = bytes / 1_000_000_000.0;
        if (gb >= 100 && Math.abs(gb - Math.round(gb)) < 0.05) {
            return Math.round(gb) + " GB";
        }
        return String.format(Locale.US, "%.1f GB", gb);
    }

    /** True when a media row lives in a Download(s) folder. */
    public static boolean isDownloadPath(String bucket,
                                         String relPath) {
        if (bucket != null) {
            String b = bucket.trim().toLowerCase(Locale.US);
            if (b.equals("download") || b.equals("downloads")) {
                return true;
            }
        }
        if (relPath != null) {
            for (String seg : relPath.split("/")) {
                String s = seg.trim().toLowerCase(Locale.US);
                if (s.equals("download") || s.equals("downloads")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Favourites persist as newline-joined media URIs. */
    public static java.util.List<String> decodeFavourites(
            String raw) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            String key = line.trim();
            if (!key.isEmpty() && !out.contains(key)) out.add(key);
        }
        return out;
    }

    public static String encodeFavourites(
            java.util.List<String> keys) {
        StringBuilder sb = new StringBuilder();
        if (keys != null) {
            for (String key : keys) {
                if (key == null || key.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(key.trim());
            }
        }
        return sb.toString();
    }

    /** Toggle one favourite key; true when now favourited. */
    public static boolean toggleFavourite(
            java.util.List<String> keys, String key) {
        if (keys == null || key == null || key.isEmpty()) {
            return false;
        }
        if (keys.remove(key)) return false;
        keys.add(key);
        return true;
    }

    /**
     * Where a Files selection goes on Compress: many videos use
     * the real Batch setup, one file uses its own tool setup,
     * many same-type audio/image and mixed selections use the
     * first file (the caller says so plainly, never silently).
     */
    public static String filesCompressRoute(int videos,
                                            int audios,
                                            int images) {
        int total = videos + audios + images;
        if (total <= 0) return "none";
        if (videos == total) return total > 1 ? "batchVideo" : "video";
        if (audios == total) {
            // Step 16: many audio files batch-compress.
            return total > 1 ? "batchAudioCompress"
                : "audio";
        }
        if (images == total) return "image";
        return "mixedFirst";
    }

    // v1.14.21 Files depth (owner, Samsung My Files video):
    // real nested folder paths from MediaStore RELATIVE_PATH,
    // Essentials scope, collapsing title and back-to-top.
    // Pure maths, so tests pin every rule.

    /** "DCIM/Camera/" -> "DCIM/Camera"; "" stays "". */
    public static String normalizeFolderPath(String path) {
        if (path == null) return "";
        String p = path.trim().replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p;
    }

    /** Path segments: "DCIM/Camera" -> [DCIM, Camera]. */
    public static java.util.List<String> folderSegments(
            String path) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String seg : normalizeFolderPath(path).split("/")) {
            if (!seg.trim().isEmpty()) out.add(seg.trim());
        }
        return out;
    }

    /**
     * Immediate child folder of currentPath that holds a file
     * whose directory is relPath: "DCIM/Camera" inside "DCIM"
     * -> "Camera". "" = the file sits directly in currentPath.
     * null = outside currentPath. Case-insensitive prefix, the
     * returned segment keeps its real case. Never invents a
     * path MediaStore did not report.
     */
    public static String childFolderName(String relPath,
                                         String currentPath) {
        String rel = normalizeFolderPath(relPath);
        String cur = normalizeFolderPath(currentPath);
        if (cur.isEmpty()) {
            int slash = rel.indexOf('/');
            return slash < 0 ? (rel.isEmpty() ? "" : rel)
                : rel.substring(0, slash);
        }
        String relLow = rel.toLowerCase(Locale.US);
        String curLow = cur.toLowerCase(Locale.US);
        if (relLow.equals(curLow)) return "";
        if (!relLow.startsWith(curLow + "/")) return null;
        String rest = rel.substring(cur.length() + 1);
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    /** Essentials scope: the folders people actually open. */
    public static boolean isEssentialFolder(String name,
                                            String path) {
        java.util.List<String> segs = folderSegments(path);
        String top = segs.isEmpty()
            ? (name == null ? "" : name.trim()) : segs.get(0);
        switch (top.toLowerCase(Locale.US)) {
            case "dcim": case "download": case "downloads":
            case "movies": case "music": case "pictures":
            case "ringtones": case "zyrocompress":
            case "documents": case "recordings":
            case "notifications": case "alarms":
            case "podcasts": case "audiobooks":
            case "screenshots": case "screen recordings":
                return true;
            default:
                return false;
        }
    }

    /** 0 at top, 1 once scrolled rangePx: soft title shrink. */
    public static float collapseFraction(int scrollY,
                                         int rangePx) {
        if (rangePx <= 0 || scrollY <= 0) return 0f;
        return Math.min(1f, scrollY / (float) rangePx);
    }

    /** Samsung floating pill header: once the list is
     *  scrolled past the big-title zone, back/search/menu
     *  ride in floating round pills and the breadcrumb
     *  stays sticky under them. */
    public static boolean floatingHeaderVisible(int scrollY,
                                                int thresholdPx) {
        return scrollY > Math.max(0, thresholdPx);
    }

    /** Real free-space line under the big Files title,
     *  Samsung "119 GB free" style. */
    public static String freeSpaceLabel(long freeBytes) {
        return formatBytes(Math.max(0, freeBytes)) + " free";
    }

    /** Back-to-top shows only deep in a long list. */
    public static boolean backToTopVisible(int scrollY,
                                           int thresholdPx) {
        return scrollY > Math.max(0, thresholdPx);
    }

    /** Sort label for the Files sort menu (browse values). */
    public static String filesSortLabel(int sort) {
        switch (sort) {
            case 1: return "Size";
            case 2: return "Duration";
            case 3: return "Name";
            case 4: return "Type";
            default: return "Date";
        }
    }

    // -------------------------------------------------- tool paths

    /** Folders a tool picker shows first (v1.14.6 tool path
     *  audit): every tool lands on its own location, never a
     *  wrong one. Kinds mirror FileManager KIND_*: 1 video,
     *  2 audio, 3 image. Ringtone has its own list below. */
    public static String[] preferredFolders(int kind) {
        switch (kind) {
            case 1:
                return new String[]{"Camera", "Movies", "DCIM",
                    "Screen recordings", "Download",
                    "ZyroCompress"};
            case 2:
                return new String[]{"Music", "Audio", "Download",
                    "Recordings", "ZyroCompress"};
            case 3:
                return new String[]{"Camera", "Pictures", "DCIM",
                    "Screenshots", "Download", "ZyroCompress"};
            default:
                return new String[0];
        }
    }

    /** Ringtone tool: ringtone locations first, then the rest
     *  of the audio library stays one tap away in All. */
    public static String[] ringtoneFolders() {
        return new String[]{"Ringtones", "Notifications",
            "Alarms", "Music", "Download"};
    }

    /** Rank of a folder in a preferred list: 0..n-1 for a
     *  preferred folder (matched by bucket name or by any
     *  path segment, case-insensitive), n for everything
     *  else. Lower sorts first. */
    public static int folderRank(String bucket, String relPath,
            String[] preferred) {
        if (preferred == null) return 0;
        for (int i = 0; i < preferred.length; i++) {
            String want = preferred[i].toLowerCase(Locale.US);
            if (bucket != null
                    && bucket.trim().toLowerCase(Locale.US)
                        .equals(want)) {
                return i;
            }
            if (relPath != null) {
                for (String seg : relPath.split("/")) {
                    if (seg.trim().toLowerCase(Locale.US)
                            .equals(want)) {
                        return i;
                    }
                }
            }
        }
        return preferred.length;
    }

    /** True when this folder is a ringtone location. */
    public static boolean isRingtoneFolder(String bucket,
            String relPath) {
        return folderRank(bucket, relPath,
            new String[]{"Ringtones", "Notifications",
                "Alarms"}) < 3;
    }

    /** Size in the user's chosen unit style for display options. */
    public static String formatBytesUnit(long bytes, String unit) {
        if ("MB".equals(unit)) {
            return String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0);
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
        if (on) return 0xFF6C5CE7;
        return dark ? 0xFF343A5E : 0xFFD9DCE8;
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
        if (n.contains("linkedin")) return "linkedin";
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
        // v1.5: the resolution the plan will truly encode at, the
        // effective (clamped) bitrate, and why it stepped down.
        public int capShortSide;
        public int outWidth;
        public int outHeight;
        public boolean steppedDown;
        public double bitsPerPixel;
        // v1.11.0 strong target plan.
        public int outFps;
        public boolean extreme;
        public long totalBitrate;
    }

    /**
     * First-attempt headroom. Long / low-bitrate encodes drift
     * further from the requested bitrate, so a flat 4% margin
     * still overshot and forced a full retry after 100%.
     * 30+ min or sub-200k budget: 10% headroom; 10+ min: 7%.
     */
    public static double planMargin(long targetBytes,
                                    long durationMs) {
        if (targetBytes <= 0 || durationMs <= 0) return SAFE_MARGIN;
        double budgetBps = targetBytes * 8.0
            / (durationMs / 1000.0);
        // v1.11.8 researched tarteeb (see AUDIT_v1.11.8):
        // target tools reserve ~2-7% for container/variation,
        // audio ~20% of budget, then analysis pass + encode.
        // Long files take the 7% end; calibration sample then
        // corrects from this encoder's measured rate.
        if (budgetBps < 64_000) return 0.95; // extreme
        if (durationMs >= 1_800_000 || budgetBps < 200_000) {
            return 0.93;
        }
        if (durationMs >= 600_000) return 0.94;
        return SAFE_MARGIN;
    }

    /** Audio ceiling for a target: at most 20% of budget (researched tarteeb). */
    public static int targetAudioCapBps(long targetBytes,
                                        long durationMs,
                                        int chosenAudioBps) {
        if (targetBytes <= 0 || durationMs <= 0
                || chosenAudioBps <= 0) return chosenAudioBps;
        double budgetBps = targetBytes * 8.0
            * planMargin(targetBytes, durationMs)
            / (durationMs / 1000.0);
        return (int) Math.max(STRONG_MIN_AUDIO_BITRATE,
            Math.min(chosenAudioBps, budgetBps * 0.20));
    }

    public static TargetPlan targetPlan(long targetBytes, long durationMs,
                                        int chosenAudioBps, boolean muted) {
        TargetPlan plan = new TargetPlan();
        plan.minEstimateBytes = estimateBytes(STRONG_MIN_VIDEO_BITRATE, 0,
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
            : new int[]{chosenAudioBps, 256_000, 192_000, 128_000,
                        96_000, 64_000, 32_000, 16_000, 8_000, 0};
        // v1.11.7: audio cap applies to EVERY target budget, no
        // >=1 Mbps exemption. Audio above 30% of the total budget
        // starves video and guarantees an overshoot retry on long
        // files (256k audio alone is ~446 MB over 3:52:24).
        double margin = planMargin(targetBytes, durationMs);
        double budgetBps = targetBytes * 8.0 * margin
            / (durationMs / 1000.0);
        int audioCap = (int) Math.max(STRONG_MIN_AUDIO_BITRATE,
            Math.min(chosenAudioBps, budgetBps * 0.20));
        for (int audio : audioSteps) {
            if (audio > chosenAudioBps && !muted) continue;
            if (!muted && audio > audioCap) continue;
            double totalBps = budgetBps;
            double video = totalBps - audio;
            if (video >= STRONG_MIN_VIDEO_BITRATE) {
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
        plan.videoBitrate = STRONG_MIN_VIDEO_BITRATE;
        plan.audioBitrate = 0;
        plan.audioLowered = !muted && chosenAudioBps > 0;
        plan.estimateBytes = plan.minEstimateBytes;
        return plan;
    }


    /** Bits per pixel: the honest quality density of an encode. */
    public static double bitsPerPixel(int videoBitrate, int width,
                                      int height, int fps) {
        long pixels = (long) Math.max(1, width) * Math.max(1, height);
        int rate = fps > 0 ? fps : 30;
        return videoBitrate / (pixels * (double) rate);
    }

    /** Watchable floor: below this, step resolution down first. */
    public static double minBitsPerPixel(boolean h265) {
        return h265 ? 0.045 : 0.065;
    }

    public static final int[] RESOLUTION_LADDER =
        {2160, 1440, 1080, 720, 480, 360, 240, 144};

    /** Next ladder step below a short side, 0 when none. */
    public static int nextLowerCap(int shortSide) {
        for (int cap : RESOLUTION_LADDER) {
            if (cap < shortSide) return cap;
        }
        return 0;
    }

    /**
     * Full target plan with resolution step-down. The old plan
     * ignored the encoder bitrate floor: a 720p+ encode was
     * clamped up to at least 400 kbps, so a long video with a
     * small target came out several times the estimate and the
     * retry stuck at the same floor. Now the plan steps the
     * resolution down until both the encoder floor and the
     * bits-per-pixel floor fit the target bitrate, and the
     * estimate is computed from the effective clamped bitrate
     * that will truly be encoded.
     */
    public static TargetPlan planEncode(long targetBytes, long durationMs,
                                        int chosenAudioBps, boolean muted,
                                        int srcWidth, int srcHeight,
                                        int chosenCap, int fps,
                                        boolean h265) {
        TargetPlan plan = targetPlan(targetBytes, durationMs,
            chosenAudioBps, muted);
        if (srcWidth <= 0 || srcHeight <= 0) {
            // Unknown dimensions: no invented 1280x720 plan (D-44).
            plan.feasible = false;
            plan.outWidth = 0;
            plan.outHeight = 0;
            plan.estimateBytes = 0;
            return plan;
        }
        int srcSide = shortSide(srcWidth, srcHeight);
        int startSide = chosenCap > 0 && srcSide > 0
            ? Math.min(chosenCap, srcSide)
            : (srcSide > 0 ? srcSide : 720);
        int rate = fps > 0 ? fps : 30;
        // Strong target: tiny total bitrate steps fps down too,
        // so 144p frames get enough bits each instead of a
        // 30fps smear the encoder floor then blows past target.
        plan.totalBitrate = durationMs > 0
            ? Math.round(targetBytes * 8.0
                * planMargin(targetBytes, durationMs)
                / (durationMs / 1000.0)) : 0;
        plan.extreme = plan.totalBitrate > 0
            && plan.totalBitrate < 64_000;
        if (plan.videoBitrate < 16_000) rate = Math.min(rate, 8);
        else if (plan.videoBitrate < 32_000) rate = Math.min(rate, 12);
        else if (plan.videoBitrate < 64_000) rate = Math.min(rate, 15);
        else if (plan.videoBitrate < 128_000) rate = Math.min(rate, 24);
        plan.outFps = rate;
        // Candidate sides: the starting side, then ladder below it.
        java.util.List<Integer> sides = new java.util.ArrayList<>();
        sides.add(startSide);
        for (int cap : RESOLUTION_LADDER) {
            if (cap < startSide) sides.add(cap);
        }
        int chosenSide = sides.get(sides.size() - 1);
        for (int side : sides) {
            int[] size = encodeSize(srcWidth, srcHeight,
                side < srcSide ? side : 0);
            int effective = clampVideoBitrate(plan.videoBitrate,
                size[0], size[1], rate);
            boolean floorFits = effective <= plan.videoBitrate * 1.02;
            boolean densityFits = plan.extreme
                ? side <= 240
                : bitsPerPixel(plan.videoBitrate,
                    size[0], size[1], rate) >= minBitsPerPixel(h265);
            chosenSide = side;
            if (floorFits && densityFits) break;
        }
        int[] size = encodeSize(srcWidth, srcHeight,
            chosenSide < srcSide ? chosenSide : 0);
        plan.capShortSide = chosenSide < srcSide ? chosenSide : 0;
        plan.outWidth = size[0];
        plan.outHeight = size[1];
        plan.steppedDown = chosenSide < startSide;
        plan.videoBitrate = clampVideoBitrate(plan.videoBitrate,
            size[0], size[1], rate);
        plan.bitsPerPixel = bitsPerPixel(plan.videoBitrate,
            size[0], size[1], rate);
        plan.estimateBytes = estimateBytes(plan.videoBitrate,
            plan.audioBitrate, durationMs);
        plan.minEstimateBytes = estimateBytes(
            clampVideoBitrate(STRONG_MIN_VIDEO_BITRATE,
                size[0], size[1], rate),
            0, durationMs);
        // Feasible only when the effective encode truly fits.
        if (targetBytes > 0 && durationMs > 0) {
            plan.feasible = plan.estimateBytes <= targetBytes;
        }
        return plan;
    }

    // -------------------------------------------------- Step 01 Compress Video

    /**
     * Explicit bitrate budget for a target: the margin reserve is
     * the container overhead + encoder drift allowance, audio is
     * taken out next, what remains is the video budget. Returns
     * {totalBps, videoBps, overheadBytes}. Pure, tests pin it.
     */
    public static long[] bitrateBudget(long targetBytes,
                                       long durationMs,
                                       int audioBps) {
        if (targetBytes <= 0 || durationMs <= 0) {
            return new long[]{0, 0, 0};
        }
        double margin = planMargin(targetBytes, durationMs);
        long overhead = Math.round(targetBytes * (1.0 - margin));
        long totalBps = Math.round((targetBytes - overhead) * 8.0
            / (durationMs / 1000.0));
        long videoBps = Math.max(0, totalBps - Math.max(0, audioBps));
        return new long[]{totalBps, videoBps, overhead};
    }

    /** Smallest sensible exact target (whole MB) for a minimum
     *  estimate: never below the measured floor, at least 1 MB. */
    public static long smallestSensibleMb(long minEstimateBytes) {
        if (minEstimateBytes <= 0) return 1;
        return Math.max(1,
            (minEstimateBytes + 999_999L) / 1_000_000L);
    }

    /**
     * Honest encode-time estimate from pixel rate. Hardware
     * encoders run a few times realtime at 1080p and slower at
     * 4K / H.265 / AV1; this is labelled "about", never exact.
     * codec: 0 H.264, 1 H.265, 2 AV1.
     */
    public static long estimateEncodeSeconds(long durationMs,
            int width, int height, int fps, int codec) {
        if (durationMs <= 0) return 0;
        int w = width > 0 ? width : 1280;
        int h = height > 0 ? height : 720;
        int rate = fps > 0 ? fps : 30;
        double megapixelsPerSec = (double) w * h * rate / 1_000_000.0;
        double capacity = codec == 2 ? 70.0
            : codec == 1 ? 130.0 : 180.0;
        double seconds = durationMs / 1000.0
            * megapixelsPerSec / capacity;
        return Math.max(3, Math.round(seconds));
    }

    public static String encodeTimeLabel(long seconds) {
        if (seconds <= 0) return "";
        if (seconds < 60) return "about " + seconds + " sec";
        long min = Math.max(1, Math.round(seconds / 60.0));
        return "about " + min + (min == 1 ? " min" : " min");
    }

    /** Thermal status (PowerManager, API 29+): 0 none, 1 light,
     *  2 moderate, 3 severe, 4 critical, 5 emergency, 6 shutdown.
     *  Severe and above blocks a new encode with a clear message;
     *  moderate warns and lets the owner decide. */
    public static boolean thermalBlocksEncode(int status) {
        return status >= 3;
    }

    public static String thermalWarning(int status) {
        if (status >= 4) {
            return "Phone is too hot. Let it cool down, "
                + "then compress.";
        }
        if (status == 3) {
            return "Phone is hot and slowing down. "
                + "Let it cool a little, then compress.";
        }
        if (status == 2) {
            return "Phone is warm. Compressing may be slower "
                + "than usual.";
        }
        return null;
    }

    /** HDR from MediaFormat colour values: ST2084 (PQ) or HLG
     *  transfer is HDR; BT.2020 alone is wide gamut, not proof. */
    public static boolean isHdrTransfer(int colorTransfer) {
        return colorTransfer == 6 || colorTransfer == 7;
    }

    /** AV1 is offered only with a real hardware encoder.
     *  isHardwareAccelerated exists from API 29; below that the
     *  honest answer is not offered. */
    public static boolean av1Offered(int sdkInt,
                                     boolean hasHardwareEncoder) {
        return sdkInt >= 29 && hasHardwareEncoder;
    }

    /** Exact-size promise: measured output at or under the limit,
     *  or the job fails honestly and nothing over-limit is saved. */
    public static boolean exactLimitKept(long actualBytes,
                                         long limitBytes) {
        return limitBytes > 0 && actualBytes > 0
            && actualBytes <= limitBytes;
    }

    public static String exactFailMessage(long actualBytes,
                                          long limitBytes) {
        return "Could not fit under " + formatBytes(limitBytes)
            + ". Smallest this phone made was "
            + formatBytes(actualBytes)
            + ", so nothing over the limit was saved. "
            + "Try a bigger target or trim the video.";
    }

    /** Quality mode is VBR, exact/platform target mode is CBR. */
    public static boolean compressUsesVbr(boolean hasTargetLimit) {
        return !hasTargetLimit;
    }

    // -------------------------------------------------- Tool 01 A1
    // Compress Video A1 (owner video frames): Presets | Video |
    // Audio. Pure mapping + plan so tests pin every control to a
    // real encode value; the screen only renders this truth.

    public static final int A1_PRESET_HIGH = 0;
    public static final int A1_PRESET_MEDIUM = 1;
    public static final int A1_PRESET_LOW = 2;
    public static final int A1_PRESET_CUSTOM = -1;

    /** Target chips from the owner frames, decimal MB. */
    public static final String[] A1_TARGET_NAMES = {
        "GitHub", "Discord", "Email", "Stories",
        "Nitro Basic", "Messenger", "BlueSky"};
    public static final int[] A1_TARGET_MB = {
        10, 20, 25, 50, 50, 100, 100};

    public static long a1TargetBytes(int chipIndex) {
        if (chipIndex < 0 || chipIndex >= A1_TARGET_MB.length) {
            return 0;
        }
        return A1_TARGET_MB[chipIndex] * DECIMAL_MB;
    }

    /** Preset -> resolution choice: 0 Original, 1 1080p,
     *  2 three-quarter, 3 720p. High is bitrate-only. */
    public static int a1PresetResolutionChoice(int preset) {
        if (preset == A1_PRESET_MEDIUM) return 1;
        if (preset == A1_PRESET_LOW) return 3;
        return 0;
    }

    /** Preset -> framerate choice: 0 Original, 1 60, 2 30. */
    public static int a1PresetFpsChoice(int preset) {
        return preset == A1_PRESET_HIGH ? 0 : 2;
    }

    public static String a1PresetQualityName(int preset) {
        if (preset == A1_PRESET_HIGH) return "High";
        if (preset == A1_PRESET_LOW) return "Smallest";
        return "Balanced";
    }

    /** Resolution choice -> short-side cap, 0 = original.
     *  Never upscales: a cap at/above the source is original. */
    public static int a1ResolutionCap(int choice, int srcShortSide) {
        if (srcShortSide <= 0) return 0;
        int cap;
        switch (choice) {
            case 1: cap = 1080; break;
            case 2: cap = Math.max(144,
                (srcShortSide * 3 / 4) & ~1); break;
            case 3: cap = 720; break;
            default: return 0;
        }
        return cap >= srcShortSide ? 0 : cap;
    }

    /** Framerate choice -> real fps, capped at the source:
     *  asking 60 from a 30fps video never invents frames. */
    public static int a1Fps(int choice, int srcFps) {
        int src = srcFps > 0 ? srcFps : 30;
        if (choice == 1) return Math.min(60, src);
        if (choice == 2) return Math.min(30, src);
        return src;
    }

    /** Audio choice: 0 Original, 1..4 = 160/128/96/64 kbps.
     *  Original uses the probed source audio bitrate, clamped
     *  to a sane AAC range; unknown falls back to 192 kbps and
     *  the estimate says so through the same number. */
    public static int a1AudioBitrate(int choice, int srcAudioBps,
                                     boolean hasAudio,
                                     boolean removed) {
        if (!hasAudio || removed) return 0;
        switch (choice) {
            case 1: return 160_000;
            case 2: return 128_000;
            case 3: return 96_000;
            case 4: return 64_000;
            default:
                if (srcAudioBps > 0) {
                    return Math.max(32_000,
                        Math.min(320_000, srcAudioBps));
                }
                return 192_000;
        }
    }

    /** Volume slider percent, 0..200, default 100. Gain is
     *  percent/100 through Engine.VolumeProcessor (clamped
     *  samples, never wraps). */
    public static int a1VolumePercent(int percent) {
        return Math.max(0, Math.min(200, percent));
    }

    public static float a1VolumeGain(int percent) {
        return a1VolumePercent(percent) / 100f;
    }

    /** Advanced target slider: 0 Less, 1 Balanced, 2 Higher.
     *  Quality mode scales video bitrate; target mode scales
     *  the planned size inside the exact limit. */
    public static double a1SliderFactor(int slider,
                                        boolean targetMode) {
        if (targetMode) {
            return slider == 0 ? 0.75 : slider == 2 ? 1.0 : 0.98;
        }
        return slider == 0 ? 0.7 : slider == 2 ? 1.3 : 1.0;
    }

    /** Full-control target slider range: smallest feasible
     *  size (about 48 kbps total floor) to the original.
     *  Log scale so small sizes get fine control. Thumb
     *  position and MB value are exact inverses, so they
     *  can never disagree (owner screenshot mismatch). */
    public static long a1TargetSliderMinBytes(long srcBytes,
                                              long durationMs) {
        // Range adapts to the video: tiny files get a
        // tiny floor, GB files start at 0.5 MB; impossible
        // sizes warn + gate Start instead of hiding range.
        long min = srcBytes > 0 && srcBytes < 2_000_000L
            ? Math.max(1_000L, srcBytes / 100)
            : srcBytes >= 100_000_000L ? 500_000L : 100_000L;
        if (srcBytes > 0) min = Math.min(min, srcBytes);
        return Math.max(1L, min);
    }

    public static long a1TargetBytesForProgress(int progress,
            int max, long minBytes, long maxBytes) {
        if (maxBytes <= minBytes) return maxBytes;
        double f = max <= 0 ? 0
            : Math.max(0, Math.min(1, progress / (double) max));
        double bytes = Math.exp(Math.log(minBytes)
            + f * (Math.log(maxBytes) - Math.log(minBytes)));
        return Math.max(minBytes,
            Math.min(maxBytes, Math.round(bytes)));
    }

    public static int a1TargetProgressForBytes(long bytes,
            int max, long minBytes, long maxBytes) {
        if (maxBytes <= minBytes || max <= 0) return max;
        long clamped = Math.max(minBytes,
            Math.min(maxBytes, bytes));
        double f = (Math.log(clamped) - Math.log(minBytes))
            / (Math.log(maxBytes) - Math.log(minBytes));
        return Math.max(0, Math.min(max,
            (int) Math.round(f * max)));
    }

    /** 0 Less Space, 1 Balanced, 2 Higher Quality by
     *  thumb position thirds. */
    public static int a1TargetZone(int progress, int max) {
        if (max <= 0) return 1;
        double f = progress / (double) max;
        return f < 1.0 / 3 ? 0 : f < 2.0 / 3 ? 1 : 2;
    }

    /** One A1 plan: every number the estimate card and the
     *  encode spec share, so they can never disagree. */
    public static final class A1Plan {
        public int videoBitrate;
        public int audioBitrate;
        public int capShortSide;
        public int outWidth;
        public int outHeight;
        public int outFps;
        public long estimateBytes;
        public long targetBytes;
        public boolean feasible = true;
        public boolean impossible;
        public long smallestMb;
        public boolean audioLowered;
        public boolean steppedDown;
        public boolean alreadySmaller;
        public boolean estimateCapped;
        /** Nearest sensible target when the chosen one cannot
         *  be met, or would force a hard quality step-down.
         *  0 = no suggestion needed. Same plan object drives
         *  estimate, warning, suggestion and encode. */
        public long suggestedTargetMb;
    }

    public static A1Plan a1Plan(int srcWidth, int srcHeight,
            int srcFps, long durationMs, long srcBytes,
            int srcBitrate, int srcAudioBps, boolean hasAudio,
            int preset, long targetBytes, int slider,
            boolean h265, int resolutionChoice, int fpsChoice,
            int audioChoice, boolean removeAudio) {
        A1Plan plan = new A1Plan();
        plan.targetBytes = Math.max(0, targetBytes);
        int srcSide = shortSide(srcWidth, srcHeight);
        int cap = a1ResolutionCap(resolutionChoice, srcSide);
        int fps = a1Fps(fpsChoice, srcFps);
        int audioBps = a1AudioBitrate(audioChoice, srcAudioBps,
            hasAudio, removeAudio);
        plan.outFps = fps;
        if (srcWidth <= 0 || srcHeight <= 0 || durationMs <= 0) {
            // Corrupt / unreadable probe: no invented plan.
            plan.feasible = false;
            plan.impossible = true;
            plan.estimateBytes = 0;
            return plan;
        }
        if (plan.targetBytes > 0) {
            // Target only limits downward: never fill the limit.
            // Aim is the smaller of the target and the quality
            // estimate for the chosen settings, so a 20 MB video
            // with a 100 MB target estimates near 20 MB, not 93.
            A1Plan quality = a1Plan(srcWidth, srcHeight, srcFps,
                durationMs, srcBytes, srcBitrate, srcAudioBps,
                hasAudio, preset, 0, slider, h265,
                resolutionChoice, fpsChoice, audioChoice,
                removeAudio);
            long qualityAim = quality.estimateBytes > 0
                ? quality.estimateBytes : plan.targetBytes;
            if (srcBytes > 0) {
                qualityAim = Math.min(qualityAim, srcBytes);
            }
            plan.alreadySmaller = srcBytes > 0
                && srcBytes <= plan.targetBytes;
            if (plan.alreadySmaller) {
                // Owner round2: already under target must keep
                // best chosen quality. planEncode density rules
                // dropped 1080p to 426x240 + false warning for
                // a 21.7MB/9:11 source under 25/50/100MB.
                if (quality.estimateBytes > srcBytes
                        && quality.estimateBytes > 0) {
                    // Higher Quality slider inside a bigger
                    // target: cap at source size, never the
                    // 27.6MB jump / false impossible.
                    double scale = (double) srcBytes
                        / quality.estimateBytes;
                    quality.videoBitrate = Math.max(16_000,
                        (int) Math.round(
                            quality.videoBitrate * scale));
                    quality.estimateBytes = srcBytes;
                    quality.estimateCapped = true;
                }
                quality.targetBytes = plan.targetBytes;
                quality.alreadySmaller = true;
                quality.steppedDown = false;
                quality.feasible = quality.estimateBytes > 0
                    && quality.estimateBytes <= plan.targetBytes;
                quality.impossible = !quality.feasible;
                return quality;
            }
            long aim = Math.min(Math.round(plan.targetBytes
                * a1SliderFactor(slider, true)), qualityAim);
            aim = Math.max(1, aim);
            TargetPlan tp = planEncode(aim, durationMs, audioBps,
                removeAudio || !hasAudio, srcWidth, srcHeight,
                cap, fps, h265);
            plan.videoBitrate = tp.videoBitrate;
            plan.audioBitrate = tp.audioBitrate;
            plan.capShortSide = tp.capShortSide;
            plan.outWidth = tp.outWidth;
            plan.outHeight = tp.outHeight;
            plan.outFps = tp.outFps > 0 ? tp.outFps : fps;
            plan.estimateBytes = tp.estimateBytes;
            plan.audioLowered = tp.audioLowered;
            plan.steppedDown = tp.steppedDown;
            plan.feasible = tp.feasible
                && plan.estimateBytes > 0
                && plan.estimateBytes <= plan.targetBytes;
            plan.impossible = !plan.feasible;
            plan.smallestMb = smallestSensibleMb(
                tp.minEstimateBytes);
            plan.suggestedTargetMb = a1SuggestedTargetMb(plan);
            return plan;
        }
        int effSide = cap > 0 ? cap : srcSide;
        int[] size = aspectSize(srcWidth, srcHeight, cap, 0);
        plan.outWidth = size[0];
        plan.outHeight = size[1];
        plan.capShortSide = cap;
        int base = suggestedBitrate(effSide, fps, h265,
            a1PresetQualityName(preset));
        int ratio = preset == A1_PRESET_LOW ? 45 : 70;
        int video = quickVideoBitrate(srcBytes, durationMs,
            srcBitrate, audioBps, ratio, base);
        video = (int) Math.round(video
            * a1SliderFactor(slider, false));
        video = clampVideoBitrate(video, size[0], size[1], fps);
        long[] capped = neverBiggerPlan(srcBytes, durationMs,
            video, audioBps, size[0], size[1], fps);
        plan.videoBitrate = (int) capped[0];
        plan.audioBitrate = (int) capped[1];
        plan.estimateBytes = capped[2];
        // Owner device bug: Medium estimated 27.6 MB from a
        // 21.7 MB original (encoder floor clamped bitrate up
        // after the never-bigger cap). Presets never estimate
        // bigger than the original: scale the video bitrate
        // down to fit 95% of the source. Only the explicit
        // Higher Quality slider may estimate bigger, honestly.
        if (srcBytes > 0 && durationMs > 0
                && plan.estimateBytes >= srcBytes
                && slider != 2) {
            long budgetBps = srcBytes * 8000L * 95L
                / (durationMs * 100L);
            int audio = plan.audioBitrate;
            if (audio > budgetBps / 2) {
                audio = (int) Math.max(0, budgetBps / 2);
            }
            int video2 = (int) Math.max(16_000,
                budgetBps - audio);
            plan.videoBitrate = video2;
            plan.audioBitrate = audio;
            plan.estimateBytes = Math.min(srcBytes - 1,
                estimateBytes(video2, audio, durationMs));
            if (plan.estimateBytes <= 0) {
                plan.estimateBytes = Math.max(1,
                    srcBytes * 95L / 100L);
            }
            plan.estimateCapped = true;
        }
        plan.feasible = plan.estimateBytes > 0;
        plan.impossible = !plan.feasible;
        return plan;
    }

    /** Amber warning truth: target cannot be met at all, or
     *  only by stepping resolution/fps below the chosen
     *  settings. The estimate card always shows the real
     *  output size, so the step-down is never silent. */
    public static boolean a1TargetWarning(A1Plan plan,
                                          int chosenFps) {
        if (plan == null || plan.targetBytes <= 0
                || plan.alreadySmaller) return false;
        return plan.impossible || plan.steppedDown
            || (chosenFps > 0 && plan.outFps < chosenFps);
    }

    /** Nearest sensible target suggestion (decimal MB):
     *  impossible -> smallest sensible; stepped-down ->
     *  the smallest target that keeps chosen quality,
     *  approximated by the estimate at full settings and
     *  never below the chosen target. 0 when no warning. */
    public static long a1SuggestedTargetMb(A1Plan plan) {
        if (plan == null || plan.targetBytes <= 0
                || plan.alreadySmaller) return 0;
        if (plan.impossible) {
            return Math.max(plan.smallestMb,
                plan.targetBytes / DECIMAL_MB + 1);
        }
        if (plan.steppedDown) {
            // Stepped-down estimate already fits the target,
            // so +1 MB would loop. Suggest a meaningful
            // jump: 1.5x the chosen target (rounded up),
            // at least the smallest sensible size.
            long chosen = plan.targetBytes / DECIMAL_MB;
            long jump = (chosen * 3 + 1) / 2;
            return Math.max(Math.max(chosen + 5, jump),
                plan.smallestMb);
        }
        return 0;
    }

    /** Editable target chip MB: 1..8000, invalid -> fallback. */
    public static int a1EditableTargetMb(String raw,
                                         int fallback) {
        try {
            int v = Integer.parseInt(raw == null ? ""
                : raw.trim());
            if (v >= 1 && v <= 8000) return v;
        } catch (Exception ignored) {}
        return Math.max(1, Math.min(8000, fallback));
    }

    /** Tool 1 exact custom target typed by the user.
     *  Decimal MB/GB, floor to whole bytes so the typed
     *  ceiling is never exceeded by rounding. -1 invalid.
     *  Cap 100 GB. No artificial minimum: a tiny target is
     *  valid input and the impossible flow suggests a size. */
    public static long a1ExactTargetBytes(String raw,
                                          boolean gb) {
        if (raw == null) return -1;
        String t = raw.trim().replace(',', '.');
        if (!t.matches("\\d+(\\.\\d+)?")) return -1;
        try {
            double v = Double.parseDouble(t);
            if (!(v > 0) || Double.isInfinite(v)) return -1;
            double bytes = v * (gb ? DECIMAL_GB : DECIMAL_MB);
            if (bytes < 1 || bytes > 100.0 * DECIMAL_GB) {
                return -1;
            }
            return (long) Math.floor(bytes);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Precision-preserving input text for exact bytes:
     *  12,250,000 bytes reopens as "12.25", never "12.3". */
    public static String a1ExactInputText(long bytes,
                                          boolean gb) {
        if (bytes <= 0) return "";
        long unit = gb ? DECIMAL_GB : DECIMAL_MB;
        long whole = bytes / unit;
        long rem = bytes % unit;
        if (rem == 0) return Long.toString(whole);
        int digits = gb ? 9 : 6;
        String frac = String.format(Locale.US,
            "%0" + digits + "d", rem);
        int end = frac.length();
        while (end > 0 && frac.charAt(end - 1) == '0') end--;
        return whole + "." + frac.substring(0, end);
    }

    /** Visible exact ceiling label, e.g. "\u2264 12.5 MB". */
    public static String a1ExactTargetLabel(long bytes,
                                            boolean gb) {
        if (bytes <= 0) return "Custom";
        return "\u2264 " + a1ExactInputText(bytes, gb)
            + (gb ? " GB" : " MB");
    }

    /** Filename pattern tokens for Tool 1 output:
     *  {name} {preset} {size} {height} {date}. Unknown
     *  tokens drop out, result is always a safe .mp4 name. */
    public static String a1Filename(String pattern,
            String originalName, String preset,
            long estimateBytes, int height, String dateStamp) {
        String base = originalName == null ? "video"
            : originalName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("[^A-Za-z0-9 _-]", "")
            .trim().replace(' ', '_');
        if (base.isEmpty()) base = "video";
        String size = estimateBytes > 0
            ? Math.max(1, Math.round(
                estimateBytes / (double) DECIMAL_MB)) + "MB"
            : "";
        String pat = pattern == null || pattern.trim().isEmpty()
            ? "{name}_compressed" : pattern.trim();
        String out = pat
            .replace("{name}", base)
            .replace("{preset}", preset == null ? ""
                : preset.replaceAll("[^A-Za-z0-9_-]", ""))
            .replace("{size}", size)
            .replace("{height}", height > 0
                ? height + "p" : "")
            .replace("{date}", dateStamp == null ? ""
                : dateStamp.replaceAll("[^0-9]", ""))
            .replaceAll("\\{[^}]*\\}", "")
            .replaceAll("[^A-Za-z0-9 _-]", "")
            .trim().replace(' ', '_')
            .replaceAll("_+", "_")
            .replaceAll("^_+|_+$", "");
        if (out.isEmpty()) out = base + "_compressed";
        if (out.length() > 80) out = out.substring(0, 80);
        return out + ".mp4";
    }

    /** Plain failure reason for the failure screen: never a
     *  raw exception, always one clear next step. */
    public static String a1FailureReason(String raw) {
        String m = raw == null ? "" : raw.trim();
        String low = m.toLowerCase(Locale.US);
        if (low.contains("cancel")) {
            return "Compression was cancelled. "
                + "Nothing was saved.";
        }
        if (low.contains("space") || low.contains("storage")
                || low.contains("no space")) {
            return "Not enough free space on this phone. "
                + "Free up space, then try again.";
        }
        if (low.contains("thermal") || low.contains("hot")
                || low.contains("temperature")) {
            return "The phone is too hot to encode safely. "
                + "Let it cool down, then try again.";
        }
        if (low.contains("encoder") || low.contains("codec")
                || low.contains("format")
                || low.contains("unsupported")) {
            return "This phone could not encode that video "
                + "with these settings. Try H.264, a lower "
                + "resolution, or another video.";
        }
        if (low.contains("permission")
                || low.contains("access")
                || low.contains("denied")) {
            return "The app could not access that video. "
                + "Allow video access, then try again.";
        }
        if (low.contains("fit") || low.contains("limit")
                || low.contains("target")) {
            return "The video could not fit under that "
                + "target, so nothing over the limit was "
                + "saved. Try a bigger target.";
        }
        if (!m.isEmpty() && m.length() <= 140
                && !low.contains("exception")
                && !low.contains("java.")) {
            return m;
        }
        return "Something stopped the compression. "
            + "Your original video is safe. "
            + "Try again or change the settings.";
    }

    /** Press feedback: gentle scale, never on scroll rows.
     *  0.98 at full press, 200ms in/out, reduced motion
     *  means no scale at all. */
    public static float pressScale(boolean pressed,
                                   boolean reduceMotion) {
        if (reduceMotion || !pressed) return 1f;
        return 0.98f;
    }

    public static final int PRESS_MOTION_MS = 200;
    public static final int BORDER_MOTION_MS = 240;

    /** Picker collection (album) label, never blank. */
    public static String a1CollectionLabel(String bucket,
                                           String relPath) {
        if (bucket != null && !bucket.trim().isEmpty()) {
            return bucket.trim();
        }
        if (relPath != null && !relPath.trim().isEmpty()) {
            String path = relPath.trim();
            while (path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            int slash = path.lastIndexOf('/');
            String last = slash >= 0
                ? path.substring(slash + 1) : path;
            if (!last.isEmpty()) return last;
        }
        return "Videos";
    }

    /** Progress size words: measured temp bytes when the
     *  encode file is readable, otherwise the labelled
     *  estimate. Never a fake live size. */
    public static String a1ProgressSizeLabel(long tempBytes,
            long estimateBytes) {
        if (tempBytes > 0) {
            return formatBytes(tempBytes) + " so far";
        }
        if (estimateBytes > 0) {
            return "Estimated " + formatBytes(estimateBytes);
        }
        return "";
    }

    /** Saving phase size: the real finished bytes, never
     *  "Estimated" once encoding is done. */
    public static String a1SavingSizeLabel(long tempBytes,
            long estimateBytes) {
        if (tempBytes > 0) return formatBytes(tempBytes);
        if (estimateBytes > 0) {
            return formatBytes(estimateBytes);
        }
        return "";
    }

    /** Saving watchdog: generous for huge files, bounded
     *  so 99% can never hang forever. */
    public static long savingTimeoutMs(long bytes) {
        long mb = Math.max(0, bytes) / 1_000_000L;
        return Math.min(180_000L,
            Math.max(25_000L, 25_000L + mb * 500L));
    }

    /** Complete line: "120 MB -> 48 MB  -60%", honest when
     *  the result is not smaller. */
    public static String a1CompleteLine(long inputBytes,
                                        long outputBytes) {
        String base = formatBytes(inputBytes) + " \u2192 "
            + formatBytes(outputBytes);
        if (inputBytes <= 0 || outputBytes <= 0) return base;
        int pct = savedPercent(inputBytes, outputBytes);
        if (pct > 0) return base + "  -" + pct + "%";
        if (pct < 0) return base + "  +" + (-pct) + "%";
        return base + "  same size";
    }

    // -------------------------------------------------- v1.3 foundation

    /** Sheets are always opaque. Alpha 255, never glass-through. */
    public static final int SHEET_ALPHA = 255;
    public static final float SHEET_DIM = 0.62f;

    // ------------------------------------------------ sheet drag
    // Owner 2027-01-01: picker handle was decorative, drag down
    // did nothing. One shared maths for every sheet: drag down
    // follows the finger, release past the threshold (or a fast
    // downward fling) dismisses, otherwise it settles back.
    // Drag up expands an expandable sheet (picker grid) between
    // its collapsed and expanded heights, Samsung-style.
    public static final int SHEET_SETTLE = 0;
    public static final int SHEET_DISMISS = 1;
    public static final float SHEET_DISMISS_DP = 110f;
    public static final float SHEET_FLING_MIN_DP = 40f;
    public static final float SHEET_FLING_DP_PER_SEC = 900f;

    /** Release decision for a dragged sheet. translationDp is
     *  how far below rest the sheet sits, velocityDpPerSec is
     *  positive downward. */
    public static int sheetDragOutcome(float translationDp,
            float velocityDpPerSec) {
        if (translationDp >= SHEET_DISMISS_DP) return SHEET_DISMISS;
        if (translationDp >= SHEET_FLING_MIN_DP
                && velocityDpPerSec >= SHEET_FLING_DP_PER_SEC) {
            return SHEET_DISMISS;
        }
        return SHEET_SETTLE;
    }

    /** Expandable sheet height while dragging: dyDp positive is
     *  finger moving down. Height stays inside [collapsed,
     *  expanded]; leftover downward travel past collapsed is
     *  returned by sheetDragTranslationDp as sheet movement. */
    public static float sheetDragHeightDp(float startHeightDp,
            float dyDp, float collapsedDp, float expandedDp) {
        float h = startHeightDp - dyDp;
        if (h < collapsedDp) h = collapsedDp;
        if (h > expandedDp) h = expandedDp;
        return h;
    }

    /** Sheet translation below rest while dragging an expandable
     *  sheet: shrinking to collapsed eats the first part of a
     *  downward drag, the rest moves the whole sheet. */
    public static float sheetDragTranslationDp(float startHeightDp,
            float dyDp, float collapsedDp) {
        float shrinkRoom = Math.max(0f, startHeightDp - collapsedDp);
        return Math.max(0f, dyDp - shrinkRoom);
    }

    /** Snap target after release: expanded when past halfway or
     *  flung up, collapsed otherwise. */
    public static float sheetSnapHeightDp(float heightDp,
            float velocityDpPerSec, float collapsedDp,
            float expandedDp) {
        if (velocityDpPerSec <= -SHEET_FLING_DP_PER_SEC) {
            return expandedDp;
        }
        if (velocityDpPerSec >= SHEET_FLING_DP_PER_SEC) {
            return collapsedDp;
        }
        return heightDp >= (collapsedDp + expandedDp) / 2f
            ? expandedDp : collapsedDp;
    }

    /** Rapid navigation guard: a stale generation never wins. */
    public static boolean navAccept(int currentGen, int incomingGen) {
        return incomingGen >= currentGen;
    }

    /** Percent smaller, negative when the estimate grew. */
    public static int smallerPercent(long inputBytes, long outputBytes) {
        if (inputBytes <= 0) return 0;
        return (int) Math.round((inputBytes - outputBytes) * 100.0 / inputBytes);
    }

    /** Width/height ratio for an aspect code, 0 for original. */
    public static double aspectRatio(int aspect) {
        switch (aspect) {
            case 169: return 16.0 / 9.0;
            case 916: return 9.0 / 16.0;
            case 11: return 1.0;
            case 45: return 4.0 / 5.0;
            case 43: return 4.0 / 3.0;
            case 219: return 21.0 / 9.0;
            default: return 0;
        }
    }

    /**
     * Exact even output size for an aspect choice, cropped from the
     * source, never upscaled. aspect: 0 original, 169, 916, 11, 45,
     * 43, 219. Returns {width, height}; original aspect keeps
     * encodeSize result.
     */
    public static int[] aspectSize(int srcW, int srcH, int capShortSide,
                                   int aspect) {
        int[] base = encodeSize(srcW, srcH, capShortSide);
        if (aspect == 0 || srcW <= 0 || srcH <= 0) return base;
        double ratio = aspectRatio(aspect);
        if (ratio <= 0) return base;
        int w = base[0], h = base[1];
        if (w / (double) h > ratio) w = (int) Math.round(h * ratio);
        else h = (int) Math.round(w / ratio);
        // 404x720 (9:16 from square 720 cap) is rejected by
        // encoders needing 16 alignment; 400x720 encodes.
        return encoderSafeSize(w, h);
    }

    public static String aspectLabel(int aspect) {
        switch (aspect) {
            case 169: return "16:9";
            case 916: return "9:16";
            case 11: return "1:1";
            case 45: return "4:5";
            case 43: return "4:3";
            case 219: return "21:9";
            default: return "Original";
        }
    }

    /** One-tap Smart Best pick, read from the video itself. */
    public static final class SmartBest {
        public boolean h265 = true;
        public int capShortSide;
        public int fps;
        public int audioKbps;
        public int bitrateKbps; // 0 = auto
        public String quality;
        public String reason;
        public boolean alreadyEfficient;
        public int sourceBitrate;
        public long estimatedBytes;
    }

    public static SmartBest smartBest(int width, int height, int fps,
                                      long sizeBytes, long durationMs) {
        return smartBest(width, height, fps, sizeBytes, durationMs,
            0, null, true);
    }

    /**
     * Smart Best from the real video: actual frame rate, source
     * bitrate from size and duration, source codec and whether
     * this phone truly has an H.265 encoder. A video that is
     * already efficient is told so instead of being squeezed
     * into a bigger or worse file.
     */
    public static SmartBest smartBest(int width, int height, int fps,
                                      long sizeBytes, long durationMs,
                                      int sourceBitrate, String codec,
                                      boolean h265EncoderAvailable) {
        SmartBest b = new SmartBest();
        int side = shortSide(width, height);
        int rate = fps > 0 ? fps : 30;
        int totalBps = sourceBitrate > 0 ? sourceBitrate
            : (sizeBytes > 0 && durationMs > 0
                ? (int) Math.min(Integer.MAX_VALUE,
                    sizeBytes * 8000L / durationMs) : 0);
        b.sourceBitrate = totalBps;
        double sourceBpp = totalBps > 0
            ? bitsPerPixel(Math.max(0, totalBps - 128_000),
                width, height, rate) : 0;
        boolean sourceH265 = codec != null
            && (codec.contains("hevc") || codec.contains("h265")
                || codec.contains("265"));
        b.h265 = h265EncoderAvailable;
        b.audioKbps = 128;
        b.fps = fps > 30 ? 30 : 0;
        int outRate = b.fps > 0 ? b.fps : rate;
        if (side > 1080) { b.capShortSide = 1080; b.quality = "Balanced"; }
        else if (side > 720) { b.capShortSide = 0; b.quality = "Balanced"; }
        else { b.capShortSide = 0; b.quality = "High"; }
        int[] outSize = encodeSize(width, height, b.capShortSide);
        int suggested = suggestedBitrate(shortSide(outSize[0], outSize[1]),
            outRate, b.h265, b.quality);
        // Already efficient: low density already, or source bitrate
        // at or under what we would encode at anyway.
        b.alreadyEfficient = totalBps > 0
            && (sourceBpp > 0 && sourceBpp <= 0.05
                || totalBps <= suggested + 128_000);
        if (b.alreadyEfficient) {
            b.capShortSide = 0;
            b.quality = "High";
            b.fps = 0;
            int gentle = clampVideoBitrate(Math.max(
                MIN_VIDEO_BITRATE,
                (int) (totalBps * 0.85) - 128_000),
                width, height, rate);
            b.bitrateKbps = gentle / 1000;
            b.estimatedBytes = estimateBytes(gentle, 128_000, durationMs);
            b.reason = "Already efficient \u00b7 about "
                + Math.max(1, totalBps / 1000) + " kbps.";
            return b;
        }
        if (totalBps > 0) {
            // Never plan above the source: cap at 85 percent of it.
            int cap = Math.max(MIN_VIDEO_BITRATE,
                (int) (totalBps * 0.85) - 128_000);
            if (suggested > cap) {
                suggested = cap;
                b.bitrateKbps = clampVideoBitrate(suggested,
                    outSize[0], outSize[1], outRate) / 1000;
            }
        }
        // Estimate from the effective clamped encode bitrate.
        suggested = clampVideoBitrate(suggested,
            outSize[0], outSize[1], outRate);
        b.estimatedBytes = estimateBytes(suggested, 128_000, durationMs);
        b.reason = resolutionLabel(width, height)
            + (b.h265 ? " \u00b7 H.265" : " \u00b7 H.264")
            + (b.estimatedBytes > 0 && sizeBytes > 0
                ? " \u00b7 about " + formatBytes(b.estimatedBytes) : "")
            + ".";
        return b;
    }

    /** Honest encoder capability note from real device ranges. */
    public static String capabilityNote(boolean h265, int maxW, int maxH,
                                        int maxFps, int minKbps,
                                        int maxKbps, boolean perfKnown) {
        if (maxW <= 0 || maxH <= 0) {
            return "Encoder capability not reported by this phone.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(h265 ? "H.265" : "H.264").append(" encoder up to ")
            .append(maxW).append('x').append(maxH);
        if (maxFps > 0) sb.append(" at ").append(maxFps).append("fps");
        if (minKbps > 0 && maxKbps >= minKbps) {
            sb.append(", ").append(minKbps).append(" to ")
                .append(maxKbps).append(" kbps");
        }
        sb.append(perfKnown ? ". Performance points reported."
            : ". Performance points not reported.");
        return sb.toString();
    }

    /** One Smart Best suggestion chip with its honest estimate. */
    public static final class SmartSuggestion {
        public String label;
        public String quality;
        public int capShortSide;
        public long estimatedBytes;
    }

    public static SmartSuggestion[] smartSuggestions(
            int width, int height, int fps, long sizeBytes,
            long durationMs, int sourceBitrate, boolean h265) {
        int side = shortSide(width, height);
        int rate = fps > 30 ? 30 : (fps > 0 ? fps : 30);
        int totalBps = sourceBitrate > 0 ? sourceBitrate
            : (sizeBytes > 0 && durationMs > 0
                ? (int) Math.min(Integer.MAX_VALUE,
                    sizeBytes * 8000L / durationMs) : 0);
        String[] labels = {"Keep quality", "Balanced", "Smallest"};
        String[] qualities = {"High", "Balanced", "Smallest"};
        int[] caps = {0, side > 1080 ? 1080 : 0, side > 720 ? 720 : 0};
        double[] frac = {0.90, 0.65, 0.40};
        int[] audioK = {128, 96, 64};
        SmartSuggestion[] out = new SmartSuggestion[3];
        for (int i = 0; i < 3; i++) {
            SmartSuggestion s = new SmartSuggestion();
            s.label = labels[i];
            s.quality = qualities[i];
            s.capShortSide = caps[i];
            int[] size = encodeSize(width, height, caps[i]);
            int audio = audioK[i] * 1000;
            int bitrate;
            if (totalBps > 0) {
                // Distinct fractions of the real source total, so
                // chips never collapse to one identical estimate
                // and never plan above the source.
                bitrate = Math.max(MIN_VIDEO_BITRATE,
                    (int) (totalBps * frac[i]) - audio);
            } else {
                bitrate = suggestedBitrate(
                    shortSide(size[0], size[1]), rate, h265,
                    qualities[i]);
            }
            bitrate = clampVideoBitrate(bitrate, size[0], size[1], rate);
            // Honest estimate from the effective encode bitrate.
            // The old cap at a fraction of the source could show a
            // size below what the encoder floor will produce.
            s.estimatedBytes = estimateBytes(bitrate, audio, durationMs);
            out[i] = s;
        }
        return out;
    }

    /** Quality Guard verdicts, checked before any job starts. */
    public static final class Guard {
        public boolean biggerThanInput;
        public boolean upscale;
        public boolean veryLowBitrate;
        public boolean lowDensity;
        public double bitsPerPixel;
        public int fixCapShortSide; // 0 = no resolution fix
        public String fixLabel;     // one-tap fix, null when clean
        public String warning; // null when clean
    }

    public static Guard qualityGuard(long inputBytes, long estimateBytes,
                                     int srcShortSide, int outShortSide,
                                     int videoBitrate) {
        return qualityGuard(inputBytes, estimateBytes, srcShortSide,
            outShortSide, videoBitrate, 0, 0, 30, true, outShortSide);
    }

    /**
     * Bits-per-pixel guard. The old flat 250 kbps line called a
     * starved 1080p encode fine and a healthy 360p encode bad,
     * and the upscale warning could never fire because the
     * caller capped the height first; the chosen height is now
     * checked too. Every warning carries a one-tap fix.
     */
    public static Guard qualityGuard(long inputBytes, long estimateBytes,
                                     int srcShortSide, int outShortSide,
                                     int videoBitrate, int outWidth,
                                     int outHeight, int fps, boolean h265,
                                     int chosenShortSide) {
        Guard g = new Guard();
        g.biggerThanInput = inputBytes > 0 && estimateBytes >= inputBytes;
        // A stepped-down plan (144p from a 720p source) is not
        // an upscale just because a quality cap sat above the
        // source. Warn only when output is at/above source and
        // the chosen size would push it past the original.
        g.upscale = srcShortSide > 0
            && (outShortSide > srcShortSide
                || (chosenShortSide > srcShortSide
                    && outShortSide >= srcShortSide));
        int w = outWidth > 0 ? outWidth : outShortSide * 16 / 9;
        int h = outHeight > 0 ? outHeight : outShortSide;
        g.bitsPerPixel = videoBitrate > 0
            ? bitsPerPixel(videoBitrate, w, h, fps) : 0;
        double floor = minBitsPerPixel(h265);
        g.lowDensity = videoBitrate > 0 && g.bitsPerPixel < floor;
        g.veryLowBitrate = g.lowDensity
            || (videoBitrate > 0 && videoBitrate < 150_000);
        if (g.upscale) {
            g.warning = "Quality Guard: chosen resolution is larger "
                + "than the original picture. Upscaling adds size, "
                + "never detail.";
            g.fixLabel = "Fix: original resolution";
            g.fixCapShortSide = 0;
        } else if (g.biggerThanInput) {
            g.warning = "Quality Guard: this estimate is not smaller "
                + "than the original. The original copy is better.";
            g.fixLabel = "Fix: smallest quality";
        } else if (g.lowDensity) {
            int fix = nextLowerCap(outShortSide);
            g.fixCapShortSide = fix;
            g.warning = "Quality Guard: bitrate is very low for "
                + outShortSide + "p, quality will drop a lot."
                + (fix > 0 ? " " + fix + "p will look sharper "
                    + "at this size." : "");
            g.fixLabel = fix > 0 ? "Fix: use " + fix + "p" : null;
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
        long next = (long) positionMs + deltaMs;
        if (next < 0) next = 0;
        if (durationMs > 0 && next > durationMs) next = durationMs;
        return (int) next;
    }

    // v1.11.4 large-video seek (user: 2.52 GB, 3:52:24, seek stuck
    // and jumped back to start). Root cause: progress * duration
    // overflowed int (1000 * 13,944,000 ms), so seeks wrapped to
    // negative/start. All seek maths is long now. Official Media3
    // guidance (developer.android.com/media/media3/exoplayer/
    // scrubbing, checked 2026-12-30): frequent seekTo aborts the
    // in-flight seek and resets the decoder, so scrubbing seeks
    // are throttled/coalesced and sync-point seeking is faster
    // than exact on large files. This player is MediaPlayer, so
    // the equivalent is SEEK_CLOSEST_SYNC + throttled preview.
    public static final int SEEK_BAR_MAX = 1000;
    public static final long SEEK_PREVIEW_THROTTLE_MS = 400;
    public static final int SEEK_SKIP_MS = 10_000;

    public static long seekProgressMs(int progress, long durationMs) {
        if (durationMs <= 0) return 0;
        int p = Math.max(0, Math.min(SEEK_BAR_MAX, progress));
        return p * durationMs / SEEK_BAR_MAX;
    }

    public static int seekBarProgress(long positionMs, long durationMs) {
        if (durationMs <= 0 || positionMs <= 0) return 0;
        long p = positionMs * SEEK_BAR_MAX / durationMs;
        return (int) Math.max(0, Math.min(SEEK_BAR_MAX, p));
    }

    /** Position the UI must show: pending seek target wins over a
     *  stale decoder position until the seek completes. */
    public static long displayPositionMs(long pendingSeekMs,
                                         long currentMs) {
        return pendingSeekMs >= 0 ? pendingSeekMs
            : Math.max(0, currentMs);
    }

    public static boolean seekPreviewDue(long lastSeekMs, long nowMs) {
        return nowMs - lastSeekMs >= SEEK_PREVIEW_THROTTLE_MS;
    }

    // ---- v1.4 top audit helpers ----
    public static final int TOUCH_MIN_DP = 48;
    public static final int CHIP_HEIGHT_DP = 48;
    // v1.5.3: middle size. Full 48dp drawn read oversized (v1.5.0),
    // 36dp slim read cramped and, with padding wiped by the ripple
    // background, text spilled past the pill (user 7:27 screenshots).
    // 40dp drawn in the 48dp touch box is the premium middle.
    public static final int CHIP_VISUAL_HEIGHT_DP = 40;
    public static final int CHIP_H_PADDING_DP = 10;
    public static final float CHIP_TEXT_SP = 12f;
    public static final int CHIP_VISUAL_INSET_DP =
        (CHIP_HEIGHT_DP - CHIP_VISUAL_HEIGHT_DP) / 2;
    public static final int CHIP_RADIUS_DP = 20;
    public static final int TONAL_VISUAL_HEIGHT_DP = 44;
    public static final int TONAL_H_PADDING_DP = 16;
    public static final int TONAL_VISUAL_INSET_DP =
        (TOUCH_MIN_DP - TONAL_VISUAL_HEIGHT_DP) / 2;
    public static final int SECTION_LABEL_TOP_DP = 14;
    public static final int SECTION_LABEL_BOTTOM_DP = 8;
    public static final int PAGE_BOTTOM_PAD_DP = 28;
    public static final int FLOW_ROW_GAP_DP = 8;
    // v1.14.17 (owner Settings screenshot): a lone last chip on
    // its own line (480p, 12fps) reads broken. Short-label rows
    // of up to six chips fit ONE equal-width line with slightly
    // smaller padding/text; longer rows wrap balanced so the
    // last line never holds a single orphan chip.
    public static final int CHIP_FIT_GAP_DP = 5;
    public static final int CHIP_FIT_H_PADDING_DP = 2;
    public static final float CHIP_FIT_MIN_TEXT_SP = 9f;
    public static final int CHIP_ONE_LINE_MAX = 6;
    public static final int CHIP_ONE_LINE_MAX_LABEL = 9;

    /** Chips per line for a wrapping chip row. Natural fit keeps
     *  one line; short labels up to six squeeze to one equal
     *  line; anything else wraps into balanced lines whose
     *  counts differ by at most one (never 5 + 1). */
    public static int[] chipRowPlan(int count, int totalNaturalDp,
                                    int availDp, int longestLabel) {
        if (count <= 0) return new int[0];
        if (availDp <= 0 || totalNaturalDp <= availDp) {
            return new int[]{count};
        }
        if (count <= CHIP_ONE_LINE_MAX
                && longestLabel <= CHIP_ONE_LINE_MAX_LABEL) {
            return new int[]{count};
        }
        int rows = (totalNaturalDp + availDp - 1) / availDp;
        if (rows < 2) rows = 2;
        if (rows > count) rows = count;
        int[] plan = new int[rows];
        int base = count / rows, extra = count % rows;
        for (int i = 0; i < rows; i++) {
            plan[i] = base + (i < extra ? 1 : 0);
        }
        return plan;
    }

    /** Grid columns that never leave one orphan cell on the
     *  last line: 9 chips in a 4-wide grid become 3+3+3,
     *  5 become 3+2, 6 become 3+3. */
    public static int balancedGridCols(int count, int maxCols) {
        if (count <= maxCols) return Math.max(1, count);
        int rows = (count + maxCols - 1) / maxCols;
        return (count + rows - 1) / rows;
    }
    // v1.9.7 (user Smart Scan screenshot 2026-12-30): sort chips
    // and the video list sat too low. Pull the instruction line
    // up into the editorial head's 18dp bottom gap (net 10dp)
    // and halve the instruction-to-chips spacer 12dp to 6dp, so
    // chips + list move up 14dp total. Chip touch box stays
    // 48dp; visual gap to chips is 6 + 4dp inset = 10dp.
    public static final int SCAN_INSTRUCTION_PULL_UP_DP = 8;
    public static final int SCAN_CHIPS_TOP_GAP_DP = 4;
    // v1.11.2 (user Smart Scan screenshots): videos were fully
    // attached to the buttons above. Clear breathing gaps, slim
    // selected bar, small circular tick, never huge blocks.
    public static final int SCAN_CHIPS_LIST_GAP_DP = 16;
    public static final int SCAN_SELECTED_BAR_HEIGHT_DP = 44;
    public static final int SCAN_ROW_GAP_DP = 12;
    public static final int CHECK_CIRCLE_DP = 22;
    // v1.11.3 (user marked screenshot): player out of its card,
    // wide and screen-fit. Only screen padding remains (8dp each
    // side), height follows the real video aspect so there are
    // no black empty bars, portrait capped and centred narrower
    // instead of cropped or distorted.
    public static final int PLAYER_SIDE_PAD_DP = 8;
    public static final int PLAYER_MAX_HEIGHT_DP = 460;
    public static final int PLAYER_RADIUS_DP = 20;
    // Logo lives in exactly one in-app place: the Home header.
    // Splash and launcher are system surfaces, not counted.
    public static final int LOGO_IN_APP_PLACES = 1;

    /** Wide player box {widthDp, heightDp} for a screen width and
     *  the video's real display size. Unknown size assumes 16:9.
     *  Aspect is always preserved: when the height cap binds, the
     *  width shrinks with it (centred by the caller), never crop. */
    public static int[] playerBoxDp(int screenWidthDp, int videoW,
                                    int videoH) {
        int avail = Math.max(160, screenWidthDp
            - PLAYER_SIDE_PAD_DP * 2);
        int w = videoW > 0 ? videoW : 16;
        int h = videoH > 0 ? videoH : 9;
        int height = Math.round(avail * (float) h / w);
        if (height > PLAYER_MAX_HEIGHT_DP) {
            height = PLAYER_MAX_HEIGHT_DP;
            avail = Math.round(height * (float) w / h);
        }
        return new int[]{avail, Math.max(90, height)};
    }

    /** Compare / wipe stage box {widthDp, heightDp} inside an
     *  already-padded column: fills the available width for
     *  landscape and square video, portrait grows tall but is
     *  bounded, then width shrinks with the cap so the caller can
     *  centre it. Aspect is always preserved, never cropped.
     *  Unknown size assumes 16:9 until real dimensions arrive. */
    public static final int COMPARE_MAX_HEIGHT_DP = 440;
    public static int[] compareBoxDp(int availWidthDp, int videoW,
                                     int videoH) {
        int avail = Math.max(160, availWidthDp);
        int w = videoW > 0 ? videoW : 16;
        int h = videoH > 0 ? videoH : 9;
        int height = Math.round(avail * (float) h / w);
        if (height > COMPARE_MAX_HEIGHT_DP) {
            height = COMPARE_MAX_HEIGHT_DP;
            avail = Math.round(height * (float) w / h);
        }
        return new int[]{avail, Math.max(90, height)};
    }

    /** Activity job-card tap route: running job returns to its
     *  originating progress screen; finished work opens Files. */
    public static String jobCardTapRoute(String originRoute,
                                         boolean running) {
        if (!running) return "Files";
        if (originRoute == null || originRoute.isEmpty()
                || "Activity".equals(originRoute)) return "Setup";
        return originRoute;
    }

    /** Clean Smart Scan row meta: resolution and duration only.
     *  The size tier truncated to "Ov..." beside the size column,
     *  which already shows the real size. */
    public static String scanRowMeta(String resolutionLabel,
                                     long durationMs) {
        return resolutionLabel + " \u00b7 "
            + formatDuration(durationMs);
    }

    /** Measured chip width: text plus both side paddings. The pill
     *  is always this wide, so text can never spill past it. */
    public static double chipWidthDp(String label) {
        return filesTextWidthDp(label, CHIP_TEXT_SP)
            + CHIP_H_PADDING_DP * 2;
    }

    /** True when every label fits the content width at this screen
     *  width (page padding 20dp each side), wrapping rows allowed. */
    public static boolean chipLabelsFit(int screenWidthDp,
                                        String[] labels) {
        int content = screenWidthDp - 40;
        for (String label : labels) {
            if (chipWidthDp(label) > content) return false;
        }
        return true;
    }

    /** Hero social icon hit size: all icons fit inside the card
     *  (page 20 + card 20 padding each side), never cut at the edge.
     *  The old minimum 48dp overflowed and clipped the last icon. */
    public static int heroIconHitDp(int screenWidthDp, int count) {
        int content = screenWidthDp - 80;
        int hit = count <= 0 ? 44 : content / count;
        return Math.max(30, Math.min(48, hit));
    }

    public static boolean heroIconsFit(int screenWidthDp, int count) {
        return heroIconHitDp(screenWidthDp, count) * count
            <= screenWidthDp - 80;
    }

    /** Filename tokens not chosen yet, in builder order. */
    public static String[] availableNameTokens(String[] chosen) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String token : NAME_TOKENS) {
            boolean used = false;
            if (chosen != null) {
                for (String c : chosen) {
                    if (token.equals(c)) { used = true; break; }
                }
            }
            if (!used) out.add(token);
        }
        return out.toArray(new String[0]);
    }

    /** Short save-folder chip label; full path is helper text. */
    public static String saveFolderChipLabel(String folder) {
        return folder == null ? "" : folder;
    }

    public static String saveFolderPath(String folder) {
        return (folder == null ? "Movies" : folder) + "/ZyroCompress";
    }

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

    /** Honest running status per tool. */
    public static String jobStatusFor(String toolLabel) {
        if (toolLabel == null) return "Working";
        switch (toolLabel) {
            case "Trim":
            case "Trim Audio": return "Trimming";
            case "Convert":
            case "Convert Audio":
            case "To M4A": return "Converting";
            case "Speed":
            case "Audio Speed": return "Changing speed";
            case "Volume": return "Changing volume";
            case "Fade": return "Applying fade";
            case "Cover": return "Saving cover";
            case "Ringtone": return "Making ringtone";
            case "Extract Audio":
            case "Batch Audio": return "Extracting audio";
            case "Resize": return "Resizing";
            case "GIF":
            case "To GIF": return "Creating GIF";
            default: return "Compressing";
        }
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
            int pct = smallerPercent(inputBytes, outputBytes);
            return formatBytes(inputBytes) + " to "
                + formatBytes(outputBytes)
                + (pct > 0 ? ", " + pct + "% smaller" : "");
        }
        if (progress > 0) return progress + "% done";
        return "Tap to open Zyro Compress";
    }

    /** Share intent accepted only for video mime types. */
    public static boolean isVideoMime(String mime) {
        return mime != null && mime.startsWith("video/");
    }

    // -------------------------------------------------- v1.5 phase A

    /** Preset name safe for pipe and newline storage. */
    public static String sanitizePresetName(String name) {
        if (name == null) return "";
        return name.replace('|', ' ').replace('\n', ' ')
            .replace('\r', ' ').replaceAll("\\s+", " ").trim();
    }

    /**
     * Why a preset name cannot be saved, or null when it can.
     * Duplicate names are rejected case-insensitively, ignoring
     * the preset being edited itself.
     */
    public static String presetNameError(String name,
                                         java.util.List<String> existing,
                                         int selfIndex) {
        String clean = sanitizePresetName(name);
        if (clean.isEmpty()) return "Give the preset a name first.";
        if (existing != null) {
            for (int i = 0; i < existing.size(); i++) {
                if (i == selfIndex) continue;
                if (clean.equalsIgnoreCase(
                        sanitizePresetName(existing.get(i)))) {
                    return "A preset named \"" + clean
                        + "\" already exists. Pick another name.";
                }
            }
        }
        return null;
    }

    /** Advanced bitrate is only honoured outside target mode. */
    public static boolean advancedBitrateEnabled(boolean targetMode) {
        return !targetMode;
    }

    /** Effective bitrate line, always the number truly encoded. */
    public static String effectiveBitrateLine(int effectiveKbps,
                                              boolean targetMode,
                                              int chosenKbps) {
        if (targetMode) {
            return "Effective bitrate: " + effectiveKbps
                + " kbps, set by the target size. Advanced bitrate "
                + "is off in target mode.";
        }
        if (chosenKbps > 0 && chosenKbps != effectiveKbps) {
            return "Effective bitrate: " + effectiveKbps
                + " kbps. The encoder floor for this resolution "
                + "raised your " + chosenKbps + " kbps choice.";
        }
        return "Effective bitrate: " + effectiveKbps + " kbps.";
    }

    /**
     * Where inline playback resumes after fullscreen. The old
     * code sought back to the position from before fullscreen,
     * so everything watched fullscreen was replayed.
     */
    public static int fullscreenReturnPosition(int inlinePosMs,
                                               int fullscreenPosMs,
                                               int durationMs) {
        int pos = fullscreenPosMs > 0 ? fullscreenPosMs : inlinePosMs;
        if (pos < 0) pos = 0;
        if (durationMs > 0 && pos > durationMs) pos = durationMs;
        return pos;
    }

    /** Fallback retries never reset the chosen speed. */
    public static float fallbackSpeed(float chosenSpeed,
                                      boolean clearEffects) {
        return chosenSpeed > 0 ? chosenSpeed : 1f;
    }

    /** Exact MB typing debounce before the estimate rebuilds. */
    public static final long EXACT_DEBOUNCE_MS = 600;
    public static boolean exactDebounceDue(long typedAtMs, long nowMs) {
        return nowMs - typedAtMs >= EXACT_DEBOUNCE_MS;
    }

    /** Decimal MB text to bytes, -1 when not a usable number. */
    public static long exactMbToBytes(String text) {
        try {
            double mb = Double.parseDouble(
                text == null ? "" : text.trim());
            if (Double.isNaN(mb) || Double.isInfinite(mb)
                    || mb <= 0 || mb > 100_000) return -1;
            return Math.round(mb * 1_000_000);
        } catch (Exception e) {
            return -1;
        }
    }

    // -------------------------------------------------- Step 03 Custom

    /** Decimal SI units, honestly labelled: 1 MB = 1,000,000
     *  bytes, 1 GB = 1,000,000,000 bytes (never MiB/GiB). */
    public static final long DECIMAL_MB = 1_000_000L;
    public static final long DECIMAL_GB = 1_000_000_000L;

    public static long exactSizeToBytes(String text, boolean gb) {
        try {
            double value = Double.parseDouble(
                text == null ? "" : text.trim());
            if (Double.isNaN(value) || Double.isInfinite(value)
                    || value <= 0) return -1;
            double bytes = value * (gb ? DECIMAL_GB : DECIMAL_MB);
            if (bytes < 1 || bytes > 100_000.0 * DECIMAL_MB) {
                return -1;
            }
            return Math.round(bytes);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Exact byte count beside the friendly unit, so a 25 MB
     *  target can never be read as 25 MiB. */
    public static String exactTargetLabel(long targetBytes) {
        if (targetBytes <= 0) return "No target";
        return formatBytes(targetBytes) + " ("
            + String.format(Locale.US, "%,d", targetBytes)
            + " bytes)";
    }

    public static String exactInputText(long targetBytes,
                                        boolean gb) {
        if (targetBytes <= 0) return "";
        return trimNum(targetBytes
            / (double) (gb ? DECIMAL_GB : DECIMAL_MB));
    }

    /** Live quality word from planned bits-per-pixel density. */
    public static String exactQualityLevel(TargetPlan plan,
                                           boolean h265) {
        if (plan == null || !plan.feasible || plan.extreme) {
            return "Poor";
        }
        double floor = minBitsPerPixel(h265);
        if (plan.bitsPerPixel >= floor * 2.2) return "Good";
        if (plan.bitsPerPixel >= floor) return "OK";
        return "Poor";
    }

    public static final int CUSTOM_INVALID = 0;
    public static final int CUSTOM_CAN_FIT = 1;
    public static final int CUSTOM_ALREADY_SMALLER = 2;
    public static final int CUSTOM_TOO_SMALL = 3;

    public static int customAssess(long sourceBytes,
                                   long targetBytes,
                                   boolean feasible) {
        if (targetBytes <= 0) return CUSTOM_INVALID;
        if (sourceBytes > 0 && sourceBytes <= targetBytes) {
            return CUSTOM_ALREADY_SMALLER;
        }
        return feasible ? CUSTOM_CAN_FIT : CUSTOM_TOO_SMALL;
    }

    /** Bounded correction: down when over, up only when the
     *  measured file is far under (quality left on the table),
     *  never pad. Returns -1 down, 0 stop, 1 up. */
    public static int exactCorrectionDirection(long actualBytes,
            long targetBytes, int correctionsDone,
            int upwardDone) {
        if (actualBytes <= 0 || targetBytes <= 0
                || correctionsDone >= MAX_PLATFORM_CORRECTIONS) {
            return 0;
        }
        if (actualBytes > targetBytes) return -1;
        if (actualBytes < targetBytes * 85L / 100L
                && upwardDone < 1) return 1;
        return 0;
    }

    /** Best under target = largest measured file still inside;
     *  an over-target candidate never replaces a good one. */
    public static boolean isBetterExactCandidate(
            long candidateBytes, long bestBytes,
            long targetBytes) {
        if (candidateBytes <= 0 || targetBytes <= 0) return false;
        if (bestBytes <= 0) return true;
        boolean candidateIn = candidateBytes <= targetBytes;
        boolean bestIn = bestBytes <= targetBytes;
        if (candidateIn && !bestIn) return true;
        if (!candidateIn && bestIn) return false;
        return candidateIn ? candidateBytes > bestBytes
            : candidateBytes < bestBytes;
    }

    /** Recent custom sizes: newest first, deduped, capped 6. */
    public static java.util.List<Long> addRecentCustomSize(
            java.util.List<Long> recent, long targetBytes) {
        java.util.List<Long> out = new java.util.ArrayList<>();
        if (targetBytes > 0) out.add(targetBytes);
        if (recent != null) {
            for (Long size : recent) {
                if (size != null && size > 0
                        && !out.contains(size) && out.size() < 6) {
                    out.add(size);
                }
            }
        }
        return out;
    }

    public static String encodeRecentCustomSizes(
            java.util.List<Long> recent) {
        StringBuilder sb = new StringBuilder();
        if (recent != null) {
            for (Long size : recent) {
                if (size == null || size <= 0) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(size);
            }
        }
        return sb.toString();
    }

    public static java.util.List<Long> decodeRecentCustomSizes(
            String raw) {
        java.util.List<Long> out = new java.util.ArrayList<>();
        if (raw == null) return out;
        for (String part : raw.split(",")) {
            try {
                long size = Long.parseLong(part.trim());
                if (size > 0 && !out.contains(size)
                        && out.size() < 6) out.add(size);
            } catch (Exception ignored) {}
        }
        return out;
    }

    /** Sample window: a real 3-5s slice from a quarter in. */
    public static long[] sampleWindow(long durationMs) {
        long length = Math.min(2500, Math.max(1000, durationMs)); // v1.11.9 shorter calibration
        long start = Math.max(0, Math.min(durationMs - length,
            durationMs / 4));
        return new long[]{start, start + length, length};
    }

    /** Full-size estimate scaled from a measured sample encode. */
    public static long sampleEstimateBytes(long sampleBytes,
                                           long sampleMs,
                                           long durationMs) {
        if (sampleBytes <= 0 || sampleMs <= 0 || durationMs <= 0) {
            return 0;
        }
        return Math.round(sampleBytes * (double) durationMs / sampleMs);
    }

    /** A sample projection is only shown when it agrees with
     *  the plan estimate. Hardware encoders can ignore a tiny
     *  extreme bitrate; scaling that sample (755 KB/4s to a
     *  511 MB "full" guess for a 1 MB target) is absurd, so the
     *  UI hides the projection instead of printing it. */
    public static boolean sampleProjectionConsistent(
            long sampleBytes, long sampleMs, long durationMs,
            long estimateBytes) {
        long full = sampleEstimateBytes(sampleBytes, sampleMs,
            durationMs);
        if (full <= 0 || estimateBytes <= 0) return false;
        double ratio = (double) full / (double) estimateBytes;
        return ratio >= 0.4 && ratio <= 2.5;
    }

    /**
     * v1.11.8 calibration: a short sample encoded with the exact
     * plan settings measures this phone encoder's real bytes/sec.
     * If scaling that sample projects over the limit, lower the
     * video bitrate before the full encode so the first full
     * attempt lands inside instead of retrying after 100%.
     * Never raises above the shown plan.
     */
    public static int calibratedVideoBitrate(int planVideoBps,
            int audioBps, long sampleBytes, long sampleMs,
            long fullMs, long limitBytes) {
        if (planVideoBps <= 0 || sampleBytes <= 0 || sampleMs <= 0
                || fullMs <= 0 || limitBytes <= 0) {
            return planVideoBps;
        }
        long projected = sampleEstimateBytes(sampleBytes, sampleMs,
            fullMs);
        if (projected <= limitBytes * 0.98) return planVideoBps;
        double measuredTotalBps = sampleBytes * 8000.0 / sampleMs;
        double allowedTotalBps = limitBytes * 8.0 * 0.97
            / (fullMs / 1000.0);
        double measuredVideo = Math.max(1, measuredTotalBps
            - Math.max(0, audioBps));
        double allowedVideo = allowedTotalBps
            - Math.max(0, audioBps);
        if (allowedVideo <= 0) return STRONG_MIN_VIDEO_BITRATE;
        double corrected = planVideoBps * allowedVideo
            / measuredVideo;
        return (int) Math.max(STRONG_MIN_VIDEO_BITRATE,
            Math.min(planVideoBps, Math.round(corrected)));
    }

    /** v1.11.9 fast path: calibration only when plan is tight
     *  against the limit (>82% projected). Loose plans skip the
     *  sample encode entirely; measured correction still guards. */
    public static String uniqueDisplayName(String name, long stamp) {
        int dot = name.lastIndexOf('.');
        if (dot > 0) return name.substring(0, dot) + "_" + stamp
            + name.substring(dot);
        return name + "_" + stamp;
    }

    public static boolean needsCalibration(long limitBytes,
            long durationMs, int videoBps, int audioBps) {
        if (limitBytes <= 0 || durationMs <= 12_000
                || videoBps <= 0) return false;
        double projected = (videoBps + Math.max(0, audioBps))
            * (durationMs / 1000.0) / 8.0;
        return projected > limitBytes * 0.82;
    }

    /** v1.11.9: simple resize/bitrate needs no GL effect when the
     *  target equals source size; encoder scales on its own. */
    public static boolean needsPresentation(int tw, int th,
            int sw, int sh, int aspect, boolean cropToFit) {
        if (tw <= 0 || th <= 0) return false;
        if (aspect != 0 && cropToFit) return true;
        return tw != sw || th != sh;
    }

    /** Dedupe key for failed jobs: same input+tool+output. */
    public static String failedJobKey(String uri, String tool,
            String outputName) {
        return (uri == null ? "" : uri) + "|" + tool + "|"
            + outputName;
    }

    /** Display progress: 100 only when truly done. */
    public static int displayProgress(int percent, boolean done) {
        int pct = Math.max(0, Math.min(100, percent));
        return done ? 100 : Math.min(99, pct);
    }

    /** Plain quality word for a bits-per-pixel density. */
    public static String qualityDensityLabel(double bpp, boolean h265) {
        double floor = minBitsPerPixel(h265);
        if (bpp >= floor * 2.4) return "sharp";
        if (bpp >= floor * 1.4) return "good";
        if (bpp >= floor) return "watchable";
        return "soft, expect visible loss";
    }

    /** Honest Platform Pass status: size is measured, format is
     *  MP4/H.264 or H.265/AAC, platform acceptance itself is
     *  never guaranteed by a size check alone. */
    public static String platformStatusLine(boolean sizePass,
                                            boolean h265) {
        return platformStatusLine(sizePass, h265, null);
    }

    /** Size, format and restrictions stated separately. */
    public static String platformStatusLine(boolean sizePass,
                                            boolean h265,
                                            Platform platform) {
        String size = platform != null && !platform.sizeVerified
            ? (sizePass ? "SIZE TARGET MET, NOT VERIFIED"
                : "SIZE OVER TARGET, NOT VERIFIED")
            : (sizePass ? "SIZE PASS" : "SIZE OVER LIMIT");
        String line = size
            + " \u00b7 FORMAT " + (h265
                ? "H.265/AAC MP4 (compatibility varies)"
                : "H.264/AAC MP4 (broad compatibility)");
        if (platform != null && !platform.restriction.isEmpty()) {
            line += " \u00b7 RESTRICTIONS: " + platform.restriction;
        }
        return line + " \u00b7 platform acceptance not guaranteed";
    }
    /** Send Ready line naming the platform and its real limit. */
    public static String sendReadyLine(String platformName,
                                       long limitBytes,
                                       long outputBytes,
                                       Boolean pass) {
        if (platformName == null || platformName.isEmpty()
                || limitBytes <= 0) {
            return "Real output " + formatBytes(outputBytes)
                + ", measured after encoding.";
        }
        Platform p = platformByName(platformName);
        boolean unverified = p.name.equals(platformName)
            && !p.sizeVerified;
        return platformName + (unverified ? " target " : " limit ")
            + formatBytes(limitBytes)
            + ": " + (Boolean.TRUE.equals(pass) ? "PASS" : "over limit")
            + " at " + formatBytes(outputBytes) + " measured."
            + (unverified ? " Target not verified." : "");
    }

    /** Output spec row for the Send Ready report. */
    public static String specLine(int width, int height, boolean h265,
                                  int fps, int videoKbps,
                                  int audioKbps, boolean muted) {
        StringBuilder sb = new StringBuilder();
        if (width > 0 && height > 0) {
            sb.append(width).append('x').append(height).append(" · ");
        }
        sb.append(h265 ? "H.265" : "H.264");
        if (fps > 0) sb.append(" · ").append(fps).append("fps");
        if (videoKbps > 0) {
            sb.append(" · ").append(videoKbps).append(" kbps video");
        }
        sb.append(muted || audioKbps <= 0 ? " · no audio"
            : " · " + audioKbps + "k audio");
        return sb.toString();
    }

    /**
     * Quick Compress bitrate from the source itself: the ratio
     * target, the quality suggestion and 85 percent of the
     * source bitrate all compete, the smallest wins, so an
     * already-efficient video is never planned bigger.
     */
    public static int quickVideoBitrate(long sourceBytes,
                                        long durationMs,
                                        int sourceBitrate,
                                        int audioBps, int ratioPercent,
                                        int qualityBitrate) {
        int best = qualityBitrate > 0 ? qualityBitrate
            : Integer.MAX_VALUE;
        if (sourceBytes > 0 && durationMs > 0 && ratioPercent > 0) {
            long ratioTarget = sourceBytes * ratioPercent / 100;
            best = Math.min(best, targetVideoBitrate(ratioTarget,
                durationMs, audioBps));
        }
        int totalBps = sourceBitrate > 0 ? sourceBitrate
            : (sourceBytes > 0 && durationMs > 0
                ? (int) Math.min(Integer.MAX_VALUE,
                    sourceBytes * 8000L / durationMs) : 0);
        if (totalBps > 0) {
            int cap = Math.max(MIN_VIDEO_BITRATE,
                (int) (totalBps * 0.85) - audioBps);
            best = Math.min(best, cap);
        }
        if (best == Integer.MAX_VALUE) best = MIN_VIDEO_BITRATE;
        return Math.max(MIN_VIDEO_BITRATE, best);
    }

    public static final int NEVER_BIGGER_KEEP = 0;
    public static final int NEVER_BIGGER_COPY_ORIGINAL = 1;

    /**
     * Never-bigger guard verdict. The original is copied back
     * only when its container matches the output name, so a
     * renamed file never lies about its format.
     */
    public static int neverBiggerAction(long actualBytes,
                                        long inputBytes,
                                        String originalName,
                                        String outputExtension) {
        if (inputBytes <= 0 || actualBytes < inputBytes) {
            return NEVER_BIGGER_KEEP;
        }
        String name = originalName == null ? ""
            : originalName.toLowerCase(Locale.US);
        String ext = outputExtension == null ? ""
            : outputExtension.toLowerCase(Locale.US);
        if (name.endsWith("." + ext)
                || ("mp4".equals(ext) && name.endsWith(".m4v"))) {
            return NEVER_BIGGER_COPY_ORIGINAL;
        }
        return NEVER_BIGGER_KEEP;
    }

    // -------------------------------------------------- v1.5 phase B

    // ---- Activity queue + ETA ----

    /** Waiting jobs cap, so a queue can never grow without bound. */
    public static final int MAX_QUEUED_JOBS = 500;
    /** Failed jobs kept for Retry, explicit cap (Step 27;
     *  was a silent 10 that dropped restored jobs). */
    public static final int MAX_FAILED_JOBS = 50;
    public static final int QUEUE_START_NOW = 0;
    public static final int QUEUE_WAIT = 1;
    public static final int QUEUE_FULL = 2;

    /**
     * A second job is queued, never rejected, while a job runs.
     * Only a truly full queue (20 waiting) refuses, with a reason.
     */
    public static int queueDecision(boolean running, int queuedCount) {
        if (!running && queuedCount <= 0) return QUEUE_START_NOW;
        if (queuedCount >= MAX_QUEUED_JOBS) return QUEUE_FULL;
        return QUEUE_WAIT;
    }

    /** 1-based place in line, as shown to the user. */
    /** Short platform name that fits one line on a tile. */

    public static String platformShortName(String name) {
        if (name == null) return "";
        return name.replace("WhatsApp Document", "WhatsApp Doc")
            .replace("Discord Nitro Basic", "Nitro Basic")
            .replace("Discord Nitro", "Nitro")
            .replace("Telegram Premium", "TG Premium");
    }

    /** Same file + tool + output already running or waiting. */
    public static boolean isDuplicateJob(String aUri, String aTool,
            String aOut, String bUri, String bTool, String bOut) {
        return aUri != null && aUri.equals(bUri)
            && java.util.Objects.equals(aTool, bTool)
            && java.util.Objects.equals(aOut, bOut);
    }

    /** A finished job may only navigate from its own screen. */
    public static boolean callbackMayNavigate(String jobRoute,
            String currentRoute) {
        if (jobRoute == null || currentRoute == null) return false;
        if (jobRoute.equals(currentRoute)) return true;
        // Tool 1 phases are one screen family: setup ->
        // progress -> complete/failure. Exact-route matching
        // swallowed Done/failure as a toast and left the
        // progress screen stuck at 99% Saving / 92%.
        return jobRoute.startsWith("CompressVideoA1:")
            && currentRoute.startsWith("CompressVideoA1:");
    }

    /** Cancel button label: honest when a queue waits behind. */
    public static String cancelButtonLabel(int waiting) {
        return waiting > 0 ? "Cancel this job" : "Cancel";
    }

    public static String queuePositionLabel(int indexZeroBased) {
        return "Waiting " + (indexZeroBased + 1);
    }

    /**
     * Milliseconds left from real progress speed: elapsed time for
     * the percent already done, scaled to the percent remaining.
     * -1 while there is not enough real progress to estimate from,
     * so the UI says Estimating instead of inventing a number.
     */
    public static long etaMs(long elapsedMs, int progressPercent) {
        if (elapsedMs < 1500 || progressPercent < 2) return -1;
        if (progressPercent >= 100) return 0;
        double perPercent = elapsedMs / (double) progressPercent;
        return Math.round(perPercent * (100 - progressPercent));
    }

    /**
     * ETA from the recent speed between two progress samples, which
     * reacts when the encoder speeds up or slows down mid-job.
     * -1 when the samples cannot support an estimate.
     */
    public static long etaFromSamples(int fromPercent, long fromMs,
                                      int toPercent, long toMs) {
        int gained = toPercent - fromPercent;
        long spent = toMs - fromMs;
        if (gained < 2 || spent < 1000) return -1;
        if (toPercent >= 100) return 0;
        double perPercent = spent / (double) gained;
        return Math.round(perPercent * (100 - toPercent));
    }

    /** Smooth a fresh ETA into the shown one, no jumpy numbers. */
    public static long smoothEta(long shownMs, long freshMs) {
        if (freshMs < 0) return shownMs;
        if (shownMs < 0) return freshMs;
        return Math.round(shownMs * 0.6 + freshMs * 0.4);
    }

    /** Plain ETA words: About 1:20 left, or Estimating. */
    public static String etaLabel(long etaMs) {
        if (etaMs < 0) return "Estimating time left...";
        if (etaMs < 1000) return "Almost done";
        long s = Math.round(etaMs / 1000.0);
        if (s < 60) return "About " + s + "s left";
        return "About " + playerTime(s * 1000) + " left";
    }

    /** Elapsed words for the loading bar: 0:42 elapsed. */
    public static String elapsedLabel(long elapsedMs) {
        if (elapsedMs < 0) return "0:00 elapsed";
        return playerTime(elapsedMs) + " elapsed";
    }

    /** Loading meta: ETA plus elapsed, one clean line. */
    public static String jobTimeLabel(long etaMs, long elapsedMs) {
        // Step 27: time left is always labelled an estimate.
        return (etaMs < 0 ? etaLabel(etaMs)
                : etaLabel(etaMs) + " (estimate)")
            + " \u00b7 " + elapsedLabel(elapsedMs);
    }

    /** Foreground notification body: progress, ETA and queue truth. */
    public static String jobForegroundBody(int progress, long etaMs,
                                           int queuedCount) {
        StringBuilder sb = new StringBuilder();
        sb.append(Math.max(0, Math.min(100, progress))).append("% done");
        if (etaMs >= 0) sb.append(" · ").append(etaLabel(etaMs));
        if (queuedCount > 0) {
            sb.append(" · ").append(queuedCount)
                .append(queuedCount == 1 ? " job waiting"
                                          : " jobs waiting");
        }
        return sb.toString();
    }

    /** Pause is never claimed: Media3 Transformer cannot pause. */
    public static final String PAUSE_HONEST_NOTE =
        "Pause is not supported by the encoder, so a job runs to "
            + "finish or cancel. Queued jobs start on their own.";

    // ---- Before / after wipe ----

    /** Divider fraction from a touch x, clamped inside the frame. */
    public static float wipeFraction(float touchX, float width) {
        if (width <= 0) return 0.5f;
        float f = touchX / width;
        if (f < 0.02f) return 0.02f;
        if (f > 0.98f) return 0.98f;
        return f;
    }

    /** Same moment in both files for a fair wipe frame. */
    public static long wipeFrameMs(long inputDurationMs,
                                   long outputDurationMs) {
        long shortest = inputDurationMs > 0 && outputDurationMs > 0
            ? Math.min(inputDurationMs, outputDurationMs)
            : Math.max(inputDurationMs, outputDurationMs);
        if (shortest <= 0) return 0;
        return shortest / 2;
    }

    /** Wipe side label with measured size and real resolution. */
    public static String wipeLabel(String side, long bytes,
                                   int width, int height) {
        StringBuilder sb = new StringBuilder(side);
        if (bytes > 0) sb.append(" · ").append(formatBytes(bytes));
        if (width > 0 && height > 0) {
            sb.append(" · ").append(width).append('x').append(height);
        }
        return sb.toString();
    }

    // ---- Trim handles, manual time, loop, lossless honesty ----

    public static final long MIN_TRIM_MS = 1000;

    /**
     * Clamp a trim selection inside the video with a real minimum
     * length. Returns {startMs, endMs}.
     */
    public static long[] clampTrim(long startMs, long endMs,
                                   long durationMs) {
        if (durationMs <= 0) return new long[]{0, 0};
        long dur = durationMs;
        long minLen = Math.min(MIN_TRIM_MS, dur);
        long start = Math.max(0, Math.min(startMs, dur - minLen));
        long end = Math.max(start + minLen, Math.min(endMs, dur));
        if (end - start < minLen) {
            start = Math.max(0, end - minLen);
        }
        return new long[]{start, end};
    }

    /** Which handle a filmstrip touch grabs: 0 start, 1 end, -1 none. */
    public static int trimHandleAt(float touchFraction,
                                   float startFraction,
                                   float endFraction) {
        float grab = 0.12f; // 48dp-class grab area (D-35)
        float dStart = Math.abs(touchFraction - startFraction);
        float dEnd = Math.abs(touchFraction - endFraction);
        if (dStart <= grab && dStart <= dEnd) return 0;
        if (dEnd <= grab) return 1;
        return -1;
    }

    /**
     * Manual time input: "83", "1:23", "1:02:03", decimals allowed
     * on the last part. Milliseconds, or -1 when not a real time.
     */
    public static long parseTimeInput(String text) {
        if (text == null) return -1;
        String t = text.trim();
        if (t.isEmpty()) return -1;
        String[] parts = t.split(":");
        if (parts.length > 3) return -1;
        try {
            double totalSec = 0;
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i].trim();
                if (p.isEmpty()) return -1;
                double v = Double.parseDouble(p);
                if (Double.isNaN(v) || Double.isInfinite(v)
                        || v < 0) return -1;
                if (i < parts.length - 1 && v != Math.floor(v)) return -1;
                if (parts.length > 1 && i > 0 && v >= 60) return -1;
                totalSec = totalSec * 60 + v;
            }
            return Math.round(totalSec * 1000);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Editable time text for the manual fields, m:ss. */
    public static String timeInputText(long ms) {
        return playerTime(Math.max(0, ms));
    }

    /** Play-selection loop: restart once playback passes the end. */
    public static boolean trimLoopRestart(long positionMs, long startMs,
                                          long endMs) {
        return endMs > startMs && positionMs >= endMs;
    }

    /**
     * Stream copy (lossless trim) is only possible for MP4-family
     * video and AAC audio tracks. Anything else must re-encode,
     * and the result says so. Never a fake lossless label.
     */
    public static boolean losslessTrimMimeOk(String videoMime,
                                             String audioMime) {
        boolean videoOk = "video/avc".equals(videoMime)
            || "video/hevc".equals(videoMime)
            || "video/mp4v-es".equals(videoMime);
        boolean audioOk = audioMime == null
            || "audio/mp4a-latm".equals(audioMime);
        return videoOk && audioOk;
    }

    public static final String LOSSLESS_TRIM_NOTE =
        "Lossless copy copies the original stream without "
            + "re-encoding when this file allows it. The start "
            + "snaps to the nearest keyframe, so the clip may "
            + "begin a little earlier. If copy is not possible, "
            + "Zyro re-encodes and the result says so.";

    public static final String LOSSLESS_DONE_NOTE =
        "Lossless trim: copied without re-encoding, start snapped "
            + "to the nearest keyframe.";
    public static final String LOSSLESS_FALLBACK_NOTE =
        "Lossless copy was not possible for this file, so it was "
            + "re-encoded instead.";

    // ---- Step 06 Video Cutter pure range logic ----

    public static final int MAX_CUT_RANGES = 20;
    /** Keyframe gap above this is called sparse in Fast mode. */
    public static final long SPARSE_KEYFRAME_MS = 10_000;

    /** Clear edge message, or null when the range is real. */
    public static String cutRangeError(long startMs, long endMs,
                                       long durationMs) {
        if (durationMs <= 0) return "This video has no readable duration.";
        if (startMs < 0) return "Start cannot be before 0:00.";
        if (endMs <= startMs) {
            return "End must be after Start. Set End later than Start.";
        }
        if (startMs >= durationMs) {
            return "Start is at or after the end of the video.";
        }
        if (endMs > durationMs) {
            return "End is after the end of the video ("
                + formatDuration(durationMs) + ").";
        }
        if (endMs - startMs < Math.min(MIN_TRIM_MS, durationMs)) {
            return "Clip is shorter than 1 second. "
                + "Make the selection at least 1 second long.";
        }
        return null;
    }

    /** Validate a multi-range list; first clear error or null.
     *  Order is the user's order, overlaps are kept as chosen. */
    public static String cutRangesError(long[][] ranges,
                                        long durationMs) {
        if (ranges == null || ranges.length == 0) {
            return "Add at least one range first.";
        }
        if (ranges.length > MAX_CUT_RANGES) {
            return "Save at most " + MAX_CUT_RANGES
                + " ranges in one pass.";
        }
        for (int i = 0; i < ranges.length; i++) {
            if (ranges[i] == null || ranges[i].length < 2) {
                return "Range " + (i + 1) + " is incomplete.";
            }
            String err = cutRangeError(ranges[i][0], ranges[i][1],
                durationMs);
            if (err != null) return "Range " + (i + 1) + ": " + err;
        }
        return null;
    }

    public static long cutRangesTotalMs(long[][] ranges) {
        long total = 0;
        if (ranges == null) return 0;
        for (long[] r : ranges) {
            if (r != null && r.length >= 2 && r[1] > r[0]) {
                total += r[1] - r[0];
            }
        }
        return total;
    }

    /** Split one selection at a point inside it, else null. */
    public static long[][] splitCutRange(long startMs, long endMs,
                                         long atMs, long durationMs) {
        if (cutRangeError(startMs, endMs, durationMs) != null) {
            return null;
        }
        if (atMs - startMs < MIN_TRIM_MS
                || endMs - atMs < MIN_TRIM_MS) {
            return null;
        }
        return new long[][]{{startMs, atMs}, {atMs, endMs}};
    }

    /** Split the whole video in two at a point, else null. */
    public static long[][] splitWholeVideo(long atMs,
                                           long durationMs) {
        return splitCutRange(0, durationMs, atMs, durationMs);
    }

    /**
     * Real Fast-mode start: the keyframe at or before the
     * requested start (stream copy cannot begin between
     * keyframes). keyframesMs sorted ascending; -1 unknown.
     */
    public static long realFastStartMs(long requestedMs,
                                       long[] keyframesMs) {
        if (keyframesMs == null || keyframesMs.length == 0) return -1;
        long real = -1;
        for (long k : keyframesMs) {
            if (k <= requestedMs) real = k;
            else break;
        }
        return real < 0 ? keyframesMs[0] : real;
    }

    /** Next keyframe strictly after a time, -1 when none. */
    public static long nextKeyframeMs(long atMs, long[] keyframesMs) {
        if (keyframesMs == null) return -1;
        for (long k : keyframesMs) if (k > atMs) return k;
        return -1;
    }

    public static boolean sparseKeyframes(long prevMs, long nextMs) {
        return prevMs >= 0 && nextMs > prevMs
            && nextMs - prevMs > SPARSE_KEYFRAME_MS;
    }

    public static long stepCutTimeMs(long currentMs, long deltaMs,
                                     long durationMs) {
        long v = currentMs + deltaMs;
        if (v < 0) v = 0;
        if (durationMs > 0 && v > durationMs) v = durationMs;
        return v;
    }

    /** End from Start + Length, clamped to the video. */
    public static long cutEndFromLength(long startMs, long lengthMs,
                                        long durationMs) {
        long end = startMs + Math.max(0, lengthMs);
        return durationMs > 0 ? Math.min(end, durationMs) : end;
    }

    /**
     * Filmstrip zoom window {windowStartMs, windowEndMs}.
     * Level 0 = whole video; higher levels show a shorter
     * window around the centre so a 2-hour video stays
     * precise and responsive (frames only for the window).
     */
    public static long[] cutZoomWindow(long durationMs,
                                       long centreMs, int level) {
        if (durationMs <= 0) return new long[]{0, 0};
        long[] spans = {durationMs, 600_000, 300_000, 120_000,
            60_000, 30_000, 10_000};
        int lv = Math.max(0, Math.min(level, spans.length - 1));
        long span = Math.min(durationMs, spans[lv]);
        long start = centreMs - span / 2;
        start = Math.max(0, Math.min(start, durationMs - span));
        return new long[]{start, start + span};
    }

    public static int maxCutZoomLevel(long durationMs) {
        long[] spans = {600_000, 300_000, 120_000, 60_000,
            30_000, 10_000};
        int level = 0;
        for (int i = 0; i < spans.length; i++) {
            if (durationMs > spans[i]) level = i + 1;
        }
        return level;
    }

    /** Even frame times inside a zoom window for the strip. */
    public static long[] filmstripFrameTimes(long windowStartMs,
                                             long windowEndMs,
                                             int count) {
        if (count <= 0 || windowEndMs <= windowStartMs) {
            return new long[0];
        }
        long[] out = new long[count];
        for (int i = 0; i < count; i++) {
            out[i] = windowStartMs + (long) ((windowEndMs
                - windowStartMs) * (i + 0.5f) / count);
        }
        return out;
    }

    /** Proportional size estimate for ranges; -1 unknown. */
    public static long cutEstimateBytes(long sizeBytes,
                                        long durationMs,
                                        long totalRangeMs) {
        if (sizeBytes <= 0 || durationMs <= 0 || totalRangeMs <= 0) {
            return -1;
        }
        return Math.max(1, sizeBytes * totalRangeMs / durationMs);
    }

    // ---- Step 12 Audio Cutter pure logic ----

    /** Shortest honest audio cut. Below this the selection
     *  is a tap, not a clip, and the screen says so. */
    public static final long AUDIO_CUT_MIN_MS = 200;
    public static final int MAX_AUDIO_CUTS = 20;
    /** Edge fade choices in ms; 0 = off. Only the exact
     *  re-encode path can fade, copy never pretends to. */
    public static final int[] AUDIO_EDGE_FADE_MS =
        {0, 10, 25, 50};

    public static int clampEdgeFadeMs(int ms) {
        int best = 0;
        for (int v : AUDIO_EDGE_FADE_MS) {
            if (v <= ms) best = v;
        }
        return best;
    }

    /** Clear edge message, or null when the cut is real.
     *  Typed values are never silently clamped: the user
     *  sees exactly what is wrong (Step 06 honesty). */
    public static String audioCutError(long startMs, long endMs,
                                       long durationMs) {
        if (durationMs <= 0) {
            return "This audio has no readable duration.";
        }
        if (startMs < 0) return "Start cannot be before 0:00.";
        if (endMs <= startMs) {
            return "End must be after Start. "
                + "Set End later than Start.";
        }
        if (startMs >= durationMs) {
            return "Start is at or after the end of the audio.";
        }
        if (endMs > durationMs) {
            return "End is after the end of the audio ("
                + formatDuration(durationMs) + ").";
        }
        if (endMs - startMs
                < Math.min(AUDIO_CUT_MIN_MS, durationMs)) {
            return "Selection is too short. Keep at least "
                + "0.2 seconds of audio.";
        }
        return null;
    }

    /** Validate a multi-cut list; first clear error or null.
     *  Order is the user's order, overlaps kept as chosen. */
    public static String audioCutsError(long[][] cuts,
                                        long durationMs) {
        if (cuts == null || cuts.length == 0) {
            return "Add at least one cut first.";
        }
        if (cuts.length > MAX_AUDIO_CUTS) {
            return "Save at most " + MAX_AUDIO_CUTS
                + " cuts in one pass.";
        }
        for (int i = 0; i < cuts.length; i++) {
            if (cuts[i] == null || cuts[i].length < 2) {
                return "Cut " + (i + 1) + " is incomplete.";
            }
            String err = audioCutError(cuts[i][0], cuts[i][1],
                durationMs);
            if (err != null) return "Cut " + (i + 1) + ": " + err;
        }
        return null;
    }

    public static long audioCutsTotalMs(long[][] cuts) {
        long total = 0;
        if (cuts == null) return 0;
        for (long[] c : cuts) {
            if (c != null && c.length >= 2 && c[1] > c[0]) {
                total += c[1] - c[0];
            }
        }
        return total;
    }

    /** Clamp a dragged selection inside the audio, keeping
     *  the minimum length. Dragging clamps; typing errors. */
    public static long[] audioCutClamp(long startMs, long endMs,
                                       long durationMs) {
        if (durationMs <= 0) return new long[]{0, 0};
        long minLen = Math.min(AUDIO_CUT_MIN_MS, durationMs);
        long start = Math.max(0,
            Math.min(startMs, durationMs - minLen));
        long end = Math.max(start + minLen,
            Math.min(endMs, durationMs));
        if (end - start < minLen) {
            start = Math.max(0, end - minLen);
        }
        return new long[]{start, end};
    }

    /** Samples in one encoded frame: AAC 1024, MP3 1152.
     *  0 when the codec frame size is not a fixed truth. */
    public static int audioFrameSamples(String mime) {
        if ("audio/mp4a-latm".equals(mime)) return 1024;
        if ("audio/mpeg".equals(mime)) return 1152;
        return 0;
    }

    /** One encoded frame in ms, -1 when unknown. This is
     *  the real granularity of a lossless copy cut. */
    public static long audioFrameMs(String mime, int sampleRate) {
        int samples = audioFrameSamples(mime);
        if (samples <= 0 || sampleRate <= 0) return -1;
        return Math.max(1,
            Math.round(samples * 1000.0 / sampleRate));
    }

    /** Lossless copy is AAC into M4A only, same gate as
     *  Step 11. MP3 (incl. VBR) and everything else takes
     *  the exact PCM path and the screen says so. */
    public static boolean audioCutCopyPossible(String mime) {
        return audioCopyPossible(mime);
    }

    public static String audioCutCopyNote(long requestedStartMs,
                                          long realStartMs) {
        if (realStartMs < 0) {
            return "Fast copy starts at the nearest audio "
                + "frame at or before your Start, so the "
                + "clip can begin a fraction earlier. "
                + "Quality is unchanged.";
        }
        return "Fast copy real start "
            + formatDuration(realStartMs)
            + " (nearest audio frame at or before "
            + formatDuration(requestedStartMs)
            + "). Quality is unchanged, no re-encoding.";
    }

    public static String audioCutExactNote(String mime,
                                           int edgeFadeMs) {
        String base = "Exact cut decodes the sound and "
            + "re-encodes to M4A at the exact times you set";
        if ("audio/mpeg".equals(mime)) {
            base += ". MP3 frames cannot be copied "
                + "frame-exact into M4A, and variable "
                + "bitrate seeking is handled by decoding "
                + "from an earlier frame and skipping exact "
                + "samples";
        }
        if (edgeFadeMs > 0) {
            base += ". A " + edgeFadeMs + " ms fade at both "
                + "edges removes clicks";
        }
        return base + ".";
    }

    public static String audioCutLongNote(long durationMs) {
        return durationMs >= 2L * 3600_000
            ? "Very long audio: cuts run in the queue with "
                + "a notification, and you can leave the "
                + "app. Zoom the waveform for exact handles."
            : "";
    }

    /** Waveform buckets for the cutter: about 2 per second
     *  so a zoomed window still shows real bars, bounded
     *  so a very long file stays light. Decode cost is the
     *  same; only the peak array grows. */
    public static int audioCutBuckets(long durationMs) {
        if (durationMs <= 0) return 360;
        long want = durationMs / 500;
        return (int) Math.max(360, Math.min(7200, want));
    }

    /** Edge-fade gain for one PCM frame: linear ramp up
     *  over the first fadeFrames, down over the last.
     *  Fade longer than half the clip is capped at half
     *  so the middle never dips twice. */
    public static float edgeFadeGain(long frameIndex,
                                     long totalFrames,
                                     long fadeFrames) {
        if (fadeFrames <= 0 || totalFrames <= 0) return 1f;
        long fade = Math.min(fadeFrames, totalFrames / 2);
        if (fade <= 0) return 1f;
        float gain = 1f;
        if (frameIndex < fade) {
            gain = Math.min(gain,
                (frameIndex + 1f) / (fade + 1f));
        }
        long fromEnd = totalFrames - 1 - frameIndex;
        if (fromEnd < fade) {
            gain = Math.min(gain,
                (fromEnd + 1f) / (fade + 1f));
        }
        return Math.max(0f, Math.min(1f, gain));
    }

    public static long edgeFadeFrames(int fadeMs, int sampleRate) {
        if (fadeMs <= 0 || sampleRate <= 0) return 0;
        return Math.max(1,
            Math.round(fadeMs * sampleRate / 1000.0));
    }

    /** Apply edge fade in place to interleaved PCM16.
     *  startFrame is this chunk's first frame index in the
     *  whole clip; totalFrames is the whole clip length. */
    public static void applyEdgeFade(short[] pcm, int channels,
                                     long startFrame,
                                     long totalFrames,
                                     long fadeFrames) {
        if (pcm == null || channels <= 0 || fadeFrames <= 0
                || totalFrames <= 0) {
            return;
        }
        int frames = pcm.length / channels;
        for (int i = 0; i < frames; i++) {
            float gain = edgeFadeGain(startFrame + i,
                totalFrames, fadeFrames);
            if (gain >= 1f) continue;
            for (int c = 0; c < channels; c++) {
                int idx = i * channels + c;
                pcm[idx] = (short) Math.round(pcm[idx] * gain);
            }
        }
    }

    // ---- Step 13 Audio Merger pure logic ----

    /** Join mode: silence gap, or equal-power crossfade.
     *  Never both: the screen picks one plainly. */
    public static final int AUDIO_JOIN_GAP = 0;
    public static final int AUDIO_JOIN_CROSSFADE = 1;
    /** Gap / crossfade length choices in ms, 0..10 s. */
    public static final int[] AUDIO_JOIN_MS =
        {0, 500, 1000, 2000, 3000, 5000, 10000};
    public static final int MAX_AUDIO_MERGE_TRACKS = 100;

    public static int clampAudioJoinMs(int ms) {
        int best = 0;
        for (int v : AUDIO_JOIN_MS) {
            if (v <= ms) best = v;
        }
        return best;
    }

    public static String audioJoinMsLabel(int ms) {
        if (ms <= 0) return "None";
        if (ms % 1000 == 0) return (ms / 1000) + "s";
        return (ms / 1000.0) + "s";
    }

    /** Effective crossfade at one join. Capped at half of
     *  each side so a middle track's fade-in plus fade-out
     *  can never overlap itself; the screen shows this
     *  real number when it is shorter than chosen. */
    public static long audioCrossfadeMs(int chosenMs,
                                        long prevMs, long nextMs) {
        if (chosenMs <= 0 || prevMs <= 0 || nextMs <= 0) {
            return 0;
        }
        return Math.min(chosenMs,
            Math.min(prevMs, nextMs) / 2);
    }

    /** Total merged length: sum, plus gaps, minus the
     *  overlapped crossfades. Unknown durations (<=0)
     *  make the total unknown: -1, never invented. */
    public static long audioMergeTotalMs(long[] durationsMs,
                                         int joinMode,
                                         int joinMs) {
        if (durationsMs == null || durationsMs.length == 0) {
            return -1;
        }
        long total = 0;
        for (long d : durationsMs) {
            if (d <= 0) return -1;
            total += d;
        }
        int joins = durationsMs.length - 1;
        if (joinMode == AUDIO_JOIN_CROSSFADE) {
            for (int i = 0; i < joins; i++) {
                total -= audioCrossfadeMs(joinMs,
                    durationsMs[i], durationsMs[i + 1]);
            }
        } else {
            total += (long) joins * clampAudioJoinMs(joinMs);
        }
        return Math.max(0, total);
    }

    /** Join start times in the merged file (start of the
     *  gap / crossfade). Empty when a duration is unknown. */
    public static long[] audioMergeJoinPointsMs(
            long[] durationsMs, int joinMode, int joinMs) {
        if (durationsMs == null || durationsMs.length < 2) {
            return new long[0];
        }
        for (long d : durationsMs) {
            if (d <= 0) return new long[0];
        }
        long[] out = new long[durationsMs.length - 1];
        long at = durationsMs[0];
        for (int i = 0; i < out.length; i++) {
            if (joinMode == AUDIO_JOIN_CROSSFADE) {
                long fade = audioCrossfadeMs(joinMs,
                    durationsMs[i], durationsMs[i + 1]);
                out[i] = at - fade;
                at += durationsMs[i + 1] - fade;
            } else {
                out[i] = at;
                at += clampAudioJoinMs(joinMs)
                    + durationsMs[i + 1];
            }
        }
        return out;
    }

    /** Equal-power crossfade gains {outgoing, incoming}
     *  at position 0..1: cos/sin quarter turn, so squared
     *  gains sum to 1 and unrelated tracks keep steady
     *  level through the join (no 3 dB dip). */
    public static float[] crossfadeGains(double position) {
        double t = Math.max(0, Math.min(1, position));
        double angle = t * Math.PI / 2;
        return new float[]{(float) Math.cos(angle),
            (float) Math.sin(angle)};
    }

    /** Loudness-match gain for one track: move its
     *  measured RMS toward the target, capped at
     *  +/-12 dB and peak-safe so gain never clips.
     *  Silent / unmeasured tracks keep unity. */
    public static float loudnessGain(double trackRms,
                                     double trackPeak,
                                     double targetRms) {
        if (trackRms <= 0 || targetRms <= 0
                || Double.isNaN(trackRms)
                || Double.isNaN(targetRms)) {
            return 1f;
        }
        double gain = targetRms / trackRms;
        double maxGain = Math.pow(10, 12.0 / 20); // +12 dB
        double minGain = Math.pow(10, -12.0 / 20);
        gain = Math.max(minGain, Math.min(maxGain, gain));
        if (trackPeak > 0) {
            // -1 dBFS ceiling: matched track cannot clip.
            gain = Math.min(gain, 0.891 / trackPeak);
        }
        return (float) Math.max(0, gain);
    }

    /** Median RMS is the match target, so the merged
     *  level stays near the tracks' own level. 0 when
     *  nothing measurable. */
    public static double loudnessTargetRms(double[] rms) {
        if (rms == null || rms.length == 0) return 0;
        double[] vals = new double[rms.length];
        int n = 0;
        for (double v : rms) {
            if (v > 0 && !Double.isNaN(v)) vals[n++] = v;
        }
        if (n == 0) return 0;
        java.util.Arrays.sort(vals, 0, n);
        return n % 2 == 1 ? vals[n / 2]
            : (vals[n / 2 - 1] + vals[n / 2]) / 2;
    }

    public static String gainDbLabel(float gain) {
        if (gain <= 0 || Float.isNaN(gain)) return "0 dB";
        double db = 20 * Math.log10(gain);
        if (Math.abs(db) < 0.05) return "0 dB";
        return String.format(java.util.Locale.US,
            "%+.1f dB", db);
    }

    /** Common output format: highest sample rate (AAC
     *  ceiling 48k) and stereo if any track is stereo,
     *  unless the user picked rate/channels. Mono into
     *  stereo is duplicated honestly, never fake width. */
    public static int audioMergeRate(int chosenRate,
                                     int[] trackRates) {
        if (chosenRate > 0) return chosenRate;
        int best = 0;
        if (trackRates != null) {
            for (int r : trackRates) best = Math.max(best, r);
        }
        if (best <= 0) return 44100;
        return Math.min(48000, best);
    }

    public static int audioMergeChannels(int chosenChannels,
                                         int[] trackChannels) {
        if (chosenChannels == 1 || chosenChannels == 2) {
            return chosenChannels;
        }
        if (trackChannels != null) {
            for (int c : trackChannels) {
                if (c >= 2) return 2;
            }
        }
        return 1;
    }

    public static String audioMergeError(int trackCount) {
        if (trackCount < 2) {
            return "Pick at least 2 audio files to merge.";
        }
        if (trackCount > MAX_AUDIO_MERGE_TRACKS) {
            return "Merge at most " + MAX_AUDIO_MERGE_TRACKS
                + " tracks at once. Split the list and "
                + "merge the results.";
        }
        return null;
    }

    // ---- Aspect crop pan and fit modes ----

    public static final int FIT_CROP = 0;
    public static final int FIT_BLUR = 1;
    public static final int FIT_MATTE = 2;

    public static String fitLabel(int fitMode) {
        switch (fitMode) {
            case FIT_BLUR: return "Blur";
            case FIT_MATTE: return "Matte";
            default: return "Crop";
        }
    }

    /**
     * Crop rectangle in source pixels for an aspect choice, moved
     * by pan -1..1 on each axis (0 is centre). Returns {x,y,w,h}
     * with even size, always inside the source.
     */
    public static final float CROP_SCALE_MIN = 0.35f;
    public static final float CROP_SCALE_MAX = 1f;

    public static float clampCropScale(float scale) {
        if (Float.isNaN(scale) || Float.isInfinite(scale)) return 1f;
        return Math.max(CROP_SCALE_MIN,
            Math.min(CROP_SCALE_MAX, scale));
    }

    public static int[] cropRect(int srcW, int srcH, int aspect,
                                 float panX, float panY) {
        return cropRect(srcW, srcH, aspect, panX, panY, 1f);
    }

    /**
     * Zoomable crop window. Scale 1 is the largest aspect window;
     * smaller scales shrink it so the user can place it on BOTH
     * axes even when the largest window fills the source height
     * or width (1920x800 to 16:9 had zero vertical travel).
     * Zoomed size is 16-aligned where the source allows it; the
     * preview and encoder consume this exact rectangle.
     */
    public static int[] cropRect(int srcW, int srcH, int aspect,
                                 float panX, float panY,
                                 float cropScale) {
        if (srcW <= 0 || srcH <= 0) return new int[]{0, 0, 0, 0};
        double ratio = aspectRatio(aspect);
        if (ratio <= 0) return new int[]{0, 0, srcW, srcH};
        int w, h;
        if (srcW / (double) srcH > ratio) {
            h = srcH;
            w = (int) Math.round(h * ratio);
        } else {
            w = srcW;
            h = (int) Math.round(w / ratio);
        }
        float scale = clampCropScale(cropScale);
        w = Math.round(w * scale);
        h = Math.round(h * scale);
        if (scale < 0.999f) {
            w = Math.max(16, (w / 16) * 16);
            h = Math.max(16, (h / 16) * 16);
        }
        w = Math.max(2, Math.min(srcW, evenDown(w)));
        h = Math.max(2, Math.min(srcH, evenDown(h)));
        float px = Math.max(-1f, Math.min(1f, panX));
        float py = Math.max(-1f, Math.min(1f, panY));
        int x = Math.round((srcW - w) * (0.5f + px / 2f));
        int y = Math.round((srcH - h) * (0.5f + py / 2f));
        x = Math.max(0, Math.min(srcW - w, x));
        y = Math.max(0, Math.min(srcH - h, y));
        return new int[]{x, y, w, h};
    }

    /** Pinch: spreading fingers zooms in, shrinking the window. */
    public static float cropScaleAfterPinch(float startScale,
                                            float spanRatio) {
        if (spanRatio <= 0 || Float.isNaN(spanRatio)) {
            return clampCropScale(startScale);
        }
        return clampCropScale(startScale / spanRatio);
    }

    /** Corner drag resize, aspect locked by cropRect itself. */
    public static float cropScaleAfterCornerDrag(float startScale,
            float dragX, float dragY, float frameW, float frameH,
            int cornerSignX, int cornerSignY) {
        float span = Math.max(1f, frameW + frameH);
        float delta = (dragX * cornerSignX
            + dragY * cornerSignY) / span;
        return clampCropScale(startScale * (1f + delta));
    }

    /** Pan after a drag, in crop-rectangle travel units, clamped. */
    public static float panAfterDrag(float pan, float dragPx,
                                     float travelPx) {
        if (travelPx <= 0) return pan;
        float next = pan + dragPx / travelPx * 2f;
        return Math.max(-1f, Math.min(1f, next));
    }

    /**
     * Sharp-frame scale for Blur fit: the whole source stays
     * visible over a blurred fill of itself. 1 when aspects match.
     */
    public static float blurOverlayScale(int srcW, int srcH,
                                         int aspect) {
        double ratio = aspectRatio(aspect);
        if (ratio <= 0 || srcW <= 0 || srcH <= 0) return 1f;
        double source = srcW / (double) srcH;
        double scale = Math.min(ratio / source, source / ratio);
        return (float) Math.max(0.05, Math.min(1.0, scale));
    }

    /**
     * Where the sharp frame lands inside the target frame for
     * Blur and Matte fit, as fractions {left, top, right, bottom}.
     */
    public static float[] fitInnerRect(int srcW, int srcH, int aspect) {
        double ratio = aspectRatio(aspect);
        if (ratio <= 0 || srcW <= 0 || srcH <= 0) {
            return new float[]{0f, 0f, 1f, 1f};
        }
        double source = srcW / (double) srcH;
        float w, h;
        if (source > ratio) { w = 1f; h = (float) (ratio / source); }
        else { h = 1f; w = (float) (source / ratio); }
        float left = (1f - w) / 2f;
        float top = (1f - h) / 2f;
        return new float[]{left, top, left + w, top + h};
    }

    // ---- Compare sync ----

    /** Drift past this is corrected by seeking the follower. */
    public static final int COMPARE_DRIFT_MS = 350;

    /**
     * Follower seek target when drift is real, else -1 (leave it
     * playing). The original is the master clock.
     */
    public static int compareDriftSeek(int masterPosMs,
                                       int followerPosMs) {
        if (Math.abs(masterPosMs - followerPosMs) <= COMPARE_DRIFT_MS) {
            return -1;
        }
        return Math.max(0, masterPosMs);
    }

    /** Shared seek: one fraction, each video seeks its own length. */
    public static int sharedSeekMs(float fraction, int durationMs) {
        if (durationMs <= 0) return 0;
        float f = Math.max(0f, Math.min(1f, fraction));
        return Math.round(f * durationMs);
    }

    public static final int COMPARE_SOUND_ORIGINAL = 0;
    public static final int COMPARE_SOUND_COMPRESSED = 1;
    public static final int COMPARE_SOUND_MUTE = 2;

    /** One side muted by default, never both tracks at once. */
    public static boolean compareSideMuted(int soundMode,
                                           boolean originalSide) {
        if (soundMode == COMPARE_SOUND_MUTE) return true;
        return originalSide
            ? soundMode != COMPARE_SOUND_ORIGINAL
            : soundMode != COMPARE_SOUND_COMPRESSED;
    }

    // Step 25 Compare: one absolute shared clock for both
    // sides, three modes, synced zoom/pan, measured info.
    // The old fraction-of-each-duration seek compared
    // different moments when lengths differed; it is gone
    // from the screen (sharedSeekMs stays for old callers).
    public static final int COMPARE_MODE_SIDE = 0;
    public static final int COMPARE_MODE_WIPE = 1;
    public static final int COMPARE_MODE_TOGGLE = 2;
    public static final String[] COMPARE_MODE_NAMES =
        {"Side by side", "Wipe", "Toggle"};

    public static int clampCompareMode(int mode) {
        return mode < 0 || mode > 2 ? COMPARE_MODE_SIDE : mode;
    }

    /** Shared clock length: the longer side sets the end. */
    public static long compareClockMs(long durationA,
                                      long durationB) {
        return Math.max(Math.max(0L, durationA),
            Math.max(0L, durationB));
    }

    /** Where one side sits on the shared clock: clamped to
     *  its own end, so the shorter side holds its last
     *  frame instead of looping out of phase. */
    public static long compareSideMs(long clockMs,
                                     long durationMs) {
        long clock = Math.max(0L, clockMs);
        return durationMs > 0 ? Math.min(clock, durationMs)
            : clock;
    }

    public static boolean compareSideEnded(long clockMs,
                                           long durationMs) {
        return durationMs > 0 && clockMs >= durationMs;
    }

    // Drift handling: small drift is eased out with a tiny
    // speed change (no visible jump), large drift seeks.
    // Codes: 0 aligned, 1 follower ahead (slow it),
    // 2 follower behind (speed it), 3 seek to master.
    public static final int COMPARE_SYNC_OK = 0;
    public static final int COMPARE_SYNC_SLOW = 1;
    public static final int COMPARE_SYNC_FAST = 2;
    public static final int COMPARE_SYNC_SEEK = 3;
    public static final int COMPARE_SOFT_DRIFT_MS = 80;

    public static int compareSyncDecision(long masterMs,
                                          long followerMs) {
        long drift = followerMs - masterMs;
        long abs = Math.abs(drift);
        if (abs <= COMPARE_SOFT_DRIFT_MS) {
            return COMPARE_SYNC_OK;
        }
        if (abs > COMPARE_DRIFT_MS) return COMPARE_SYNC_SEEK;
        return drift > 0 ? COMPARE_SYNC_SLOW
            : COMPARE_SYNC_FAST;
    }

    public static float compareSyncSpeed(int decision) {
        if (decision == COMPARE_SYNC_SLOW) return 0.98f;
        if (decision == COMPARE_SYNC_FAST) return 1.02f;
        return 1f;
    }

    /** Frame step on the shared clock at the faster fps. */
    public static long compareFrameStepMs(long clockMs,
            int fpsA, int fpsB, int direction, long clockDurMs) {
        int fps = Math.max(fpsA, fpsB);
        return frameStepTarget(clockMs, fps, direction,
            clockDurMs);
    }

    public static float clampCompareZoom(float zoom) {
        if (Float.isNaN(zoom) || zoom < 1f) return 1f;
        return Math.min(4f, zoom);
    }

    /** Pan is a fraction of the stage; at zoom z the
     *  content overflows by (z-1)/2 on each side. */
    public static float clampComparePan(float pan, float zoom) {
        float z = clampCompareZoom(zoom);
        float max = (z - 1f) / 2f;
        if (Float.isNaN(pan)) return 0f;
        return Math.max(-max, Math.min(max, pan));
    }

    public static String compareZoomLabel(float zoom) {
        float z = clampCompareZoom(zoom);
        return String.format(Locale.US, "%.1fx", z);
    }

    /** Toggle mode flips A/B; anything else shows A. */
    public static int compareToggleSide(int currentSide) {
        return currentSide == 1 ? 0 : 1;
    }

    /** Time with tenths for frame-accurate transport. */
    public static String compareTimeTenths(long ms) {
        long clamped = Math.max(0L, ms);
        long tenths = (clamped % 1000) / 100;
        return playerTime(clamped) + "." + tenths;
    }

    public static String compareBitrateLabel(long bitrate) {
        if (bitrate <= 0) return "Not known";
        if (bitrate >= 1_000_000) {
            return String.format(Locale.US, "%.1f Mb/s",
                bitrate / 1_000_000.0);
        }
        return Math.round(bitrate / 1000.0) + " kb/s";
    }

    public static String compareResolutionLabel(int w, int h) {
        return w > 0 && h > 0 ? w + "x" + h : "Not known";
    }

    /** Measured difference summary, plain words only. */
    public static String compareSummary(long bytesA, long bytesB,
            int wA, int hA, int wB, int hB,
            long durA, long durB) {
        StringBuilder sb = new StringBuilder();
        if (bytesA > 0 && bytesB > 0) {
            if (bytesA == bytesB) {
                sb.append("A and B are the same size (")
                    .append(formatBytes(bytesA)).append(").");
            } else {
                boolean bSmaller = bytesB < bytesA;
                long diff = Math.abs(bytesA - bytesB);
                int pct = savedPercent(
                    Math.max(bytesA, bytesB),
                    Math.min(bytesA, bytesB));
                sb.append(bSmaller ? "B" : "A").append(" is ")
                    .append(formatBytes(diff))
                    .append(" smaller (").append(pct)
                    .append("%).");
            }
        }
        if (wA > 0 && hA > 0 && wB > 0 && hB > 0) {
            if (sb.length() > 0) sb.append(' ');
            if (wA == wB && hA == hB) {
                sb.append("Same resolution.");
            } else {
                sb.append("A is ").append(wA).append('x')
                    .append(hA).append(", B is ").append(wB)
                    .append('x').append(hB).append('.');
                double shapeA = wA / (double) hA;
                double shapeB = wB / (double) hB;
                if (Math.abs(shapeA - shapeB) > 0.02) {
                    sb.append(" Different shapes, both "
                        + "shown in full.");
                }
            }
        }
        if (durA > 0 && durB > 0
                && Math.abs(durA - durB) > 1000) {
            if (sb.length() > 0) sb.append(' ');
            boolean bShorter = durB < durA;
            sb.append(bShorter ? "B" : "A").append(" is ")
                .append(String.format(Locale.US, "%.1f",
                    Math.abs(durA - durB) / 1000.0))
                .append(" s shorter and holds its last "
                    + "frame at the end.");
        }
        return sb.length() == 0
            ? "Pick two videos to compare them."
            : sb.toString();
    }

    /** Plain reason one side could not open; never a
     *  silent black box, never a sync claim. */
    public static String compareSideError(String sideLabel,
                                          String plainText) {
        String side = sideLabel == null || sideLabel.isEmpty()
            ? "This video" : sideLabel;
        String why = plainText == null || plainText.isEmpty()
            ? "This phone could not open it." : plainText;
        return side + " could not open. " + why
            + " The other side can still play on its own; "
            + "nothing is claimed in sync.";
    }

    /** Compare chip: measured size, resolution and length. */
    public static String compareChip(long bytes, int width, int height,
                                     long durationMs) {
        StringBuilder sb = new StringBuilder();
        if (bytes > 0) sb.append(formatBytes(bytes));
        if (width > 0 && height > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(width).append('x').append(height);
        }
        if (durationMs > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(playerTime(durationMs));
        }
        return sb.length() == 0 ? "Reading file..." : sb.toString();
    }

    // ---- Player speed, double tap, auto-hide, buffering ----

    public static final float[] PLAYER_SPEEDS =
        {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};

    /** Next speed chip value, wrapping back to the slowest. */
    public static float nextPlayerSpeed(float current) {
        for (int i = 0; i < PLAYER_SPEEDS.length; i++) {
            if (Math.abs(PLAYER_SPEEDS[i] - current) < 0.01f) {
                return PLAYER_SPEEDS[(i + 1) % PLAYER_SPEEDS.length];
            }
        }
        return 1f;
    }

    public static String playerSpeedLabel(float speed) {
        if (speed == Math.floor(speed)) return (int) speed + "x";
        String text = String.format(Locale.US, "%.2f", speed);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "x";
    }

    // ---- Step 29 Video Player engine logic (pure, tested) ----

    /** One frame in ms from the real fps; 30fps when unknown. */
    public static long frameStepMs(int fps) {
        int f = fps >= 1 && fps <= 240 ? fps : 30;
        return Math.max(1L, Math.round(1000.0 / f));
    }

    /** Frame-step target, clamped inside the video. */
    public static long frameStepTarget(long positionMs, int fps,
                                       int direction,
                                       long durationMs) {
        long target = positionMs
            + (direction < 0 ? -frameStepMs(fps)
                             : frameStepMs(fps));
        long max = durationMs > 0 ? durationMs : target;
        return Math.max(0L, Math.min(max, target));
    }

    /** Resume only a real mid-video place: not the first
     *  seconds, not the end credits. 0 means start fresh. */
    public static long resumePositionMs(long savedMs,
                                        long durationMs) {
        if (savedMs < 5000 || durationMs <= 0) return 0;
        if (savedMs > durationMs - 5000) return 0;
        if (savedMs * 100 >= durationMs * 95) return 0;
        return savedMs;
    }

    /** Fit modes: 0 fit, 1 fill, 2 zoom. Next in the cycle. */
    public static int nextFitMode(int mode) {
        return mode < 0 || mode > 2 ? 0 : (mode + 1) % 3;
    }

    public static String fitModeLabel(int mode) {
        return mode == 1 ? "Fill" : mode == 2 ? "Zoom" : "Fit";
    }

    /** Surface size for a fit mode inside a stage. Fit keeps
     *  the whole frame, Fill covers the stage (crop), Zoom
     *  covers then magnifies 1.6x. Returns {width, height}. */
    public static int[] playerSurfaceSize(int stageW, int stageH,
            int videoW, int videoH, int mode) {
        if (stageW <= 0 || stageH <= 0) return new int[]{0, 0};
        if (videoW <= 0 || videoH <= 0) {
            return new int[]{stageW, stageH};
        }
        float stageRatio = stageW / (float) stageH;
        float videoRatio = videoW / (float) videoH;
        float w, h;
        boolean cover = mode == 1 || mode == 2;
        if (cover == (videoRatio > stageRatio)) {
            h = stageH;
            w = h * videoRatio;
        } else {
            w = stageW;
            h = w / videoRatio;
        }
        if (mode == 2) { w *= 1.6f; h *= 1.6f; }
        return new int[]{Math.max(1, Math.round(w)),
            Math.max(1, Math.round(h))};
    }

    /** Vertical gesture value: dragging up raises it. Fraction
     *  is drag distance over stage height, value is 0..1. */
    public static float gestureLevel(float startLevel,
                                     float dragFraction) {
        float v = startLevel + dragFraction;
        return Math.max(0f, Math.min(1f, v));
    }

    /** Plain error text for a Media3 PlaybackException code.
     *  Codes are PlaybackException.ERROR_CODE_* values; the
     *  user never sees a code, only what to do. */
    public static String playerErrorText(int errorCode) {
        switch (errorCode) {
            case 2000: // IO_UNSPECIFIED
            case 2001: // IO_NETWORK_CONNECTION_FAILED
            case 2002: // IO_NETWORK_CONNECTION_TIMEOUT
            case 2004: // IO_BAD_HTTP_STATUS
            case 2005: // IO_FILE_NOT_FOUND
            case 2006: // IO_NO_PERMISSION
            case 2007: // IO_CLEARTEXT_NOT_PERMITTED
            case 2008: // IO_READ_POSITION_OUT_OF_RANGE
                return "Could not open that video file. "
                    + "It may have been moved or deleted.";
            case 3001: // PARSING_CONTAINER_MALFORMED
            case 3002: // PARSING_MANIFEST_MALFORMED
            case 3003: // PARSING_CONTAINER_UNSUPPORTED
            case 3004: // PARSING_MANIFEST_UNSUPPORTED
                return "This video format is not supported "
                    + "on this phone.";
            case 4001: // DECODING_INIT_FAILED
            case 4002: // DECODING_FAILED
            case 4003: // DECODING_FORMAT_EXCEEDS_CAPABILITIES
            case 4004: // DECODING_FORMAT_UNSUPPORTED
                return "This phone cannot decode that video. "
                    + "Try Compress Video to make a copy "
                    + "that plays everywhere.";
            case 6000: // DRM_UNSPECIFIED
            case 6001: // DRM_SCHEME_UNSUPPORTED
            case 6002: // DRM_PROVISIONING_FAILED
            case 6003: // DRM_CONTENT_ERROR
            case 6004: // DRM_LICENSE_ACQUISITION_FAILED
            case 6005: // DRM_DISALLOWED_OPERATION
            case 6006: // DRM_SYSTEM_ERROR
            case 6007: // DRM_DEVICE_REVOKED
            case 6008: // DRM_LICENSE_EXPIRED
                return "This video is protected and cannot "
                    + "be played here.";
            default:
                return "Could not play that video.";
        }
    }

    // ---- Step 30 Audio Player engine logic (pure, tested) ----

    /** Plain audio error text, same Media3 codes as video. */
    public static String audioPlayerErrorText(int errorCode) {
        if (errorCode >= 2000 && errorCode < 3000) {
            return "Could not open that audio file. "
                + "It may have been moved or deleted.";
        }
        if (errorCode >= 3000 && errorCode < 4000) {
            return "This audio format is not supported "
                + "on this phone.";
        }
        if (errorCode >= 4000 && errorCode < 5000) {
            return "This phone cannot decode that audio. "
                + "Try To M4A to make a copy that plays "
                + "everywhere.";
        }
        if (errorCode >= 6000 && errorCode < 7000) {
            return "This audio is protected and cannot "
                + "be played here.";
        }
        return "Could not play that audio file.";
    }

    /** Sleep timer choices in minutes; -1 = end of track,
     *  0 = off. Order is the menu order. */
    public static final int[] SLEEP_MINUTES =
        {0, 5, 10, 15, 30, 60, -1};

    public static String sleepLabel(int minutes) {
        if (minutes < 0) return "End of track";
        if (minutes == 0) return "Off";
        return minutes + " min";
    }

    /** Sleep chip text: plain "Sleep" when off, the real
     *  remaining whole minutes while a timer runs. */
    public static String sleepChipLabel(long remainingMs,
                                        boolean endOfTrack) {
        if (endOfTrack) return "Sleep · end";
        if (remainingMs <= 0) return "Sleep";
        long mins = (remainingMs + 59_999) / 60_000;
        return "Sleep " + mins + "m";
    }

    /** Waveform bucket for a moment in the track. */
    public static int waveformBucketIndex(long positionMs,
            long durationMs, int buckets) {
        if (buckets <= 0) return 0;
        if (durationMs <= 0 || positionMs <= 0) return 0;
        long idx = positionMs * buckets / durationMs;
        return (int) Math.max(0,
            Math.min(buckets - 1, idx));
    }

    /** Normalise real peaks to 0..1 by the loudest bucket.
     *  Silence stays silence; nothing is invented. */
    public static float[] normalizePeaks(float[] peaks) {
        if (peaks == null) return new float[0];
        float max = 0f;
        for (float v : peaks) {
            if (v > max) max = v;
        }
        float[] out = new float[peaks.length];
        if (max <= 0f) return out;
        for (int i = 0; i < peaks.length; i++) {
            out[i] = Math.max(0f,
                Math.min(1f, peaks[i] / max));
        }
        return out;
    }

    /** Current index after dragging queue row from -> to. */
    public static int reorderedIndex(int current, int from,
                                     int to) {
        if (current == from) return to;
        if (from < current && to >= current) return current - 1;
        if (from > current && to <= current) return current + 1;
        return current;
    }

    /** Channel count in plain words; empty when unknown. */
    public static String channelsLabel(int channels) {
        if (channels == 1) return "Mono";
        if (channels == 2) return "Stereo";
        if (channels > 2) return channels + " channels";
        return "";
    }

    /** Sample rate like "44.1 kHz"; empty when unknown. */
    public static String sampleRateLabel(int sampleRate) {
        if (sampleRate <= 0) return "";
        float khz = sampleRate / 1000f;
        if (khz == Math.floor(khz)) return (int) khz + " kHz";
        String text = String.format(Locale.US, "%.1f", khz);
        return text + " kHz";
    }

    /** Bitrate like "320 kbps"; empty when unknown. */
    public static String bitrateLabel(long bitrate) {
        if (bitrate <= 0) return "";
        return Math.round(bitrate / 1000.0) + " kbps";
    }

    /** A/B switch position clamped inside the other side
     *  when its duration is known (trim results are
     *  shorter); unknown duration keeps the position. */
    public static long abClampPositionMs(long positionMs,
                                         long otherDurationMs) {
        long pos = Math.max(0, positionMs);
        if (otherDurationMs > 500) {
            pos = Math.min(pos, otherDurationMs - 250);
        }
        return pos;
    }

    /** A/B side label for the result compare player. */
    public static String abLabel(boolean resultSide) {
        return resultSide ? "B · Result" : "A · Original";
    }

    /** HDR label from MediaFormat color transfer + standard.
     *  Transfer 6 = ST2084 (PQ), 7 = HLG; standard 6 = BT2020.
     *  Empty string means plain SDR, nothing to claim. */
    public static String hdrLabel(int colorTransfer,
                                  int colorStandard) {
        if (colorTransfer == 6) return "HDR10 (PQ)";
        if (colorTransfer == 7) return "HLG HDR";
        if (colorStandard == 6) return "BT.2020";
        return "";
    }

    /** Track row label: language/name, honest fallback. */
    public static String trackLabel(String language, String label,
                                    int index, boolean audio) {
        String lang = language == null ? "" : language.trim();
        String name = label == null ? "" : label.trim();
        String kind = audio ? "Audio" : "Subtitles";
        if (!name.isEmpty() && !lang.isEmpty()
                && !name.equalsIgnoreCase(lang)) {
            return name + " (" + lang + ")";
        }
        if (!name.isEmpty()) return name;
        if (!lang.isEmpty()) {
            return kind + " " + (index + 1) + " (" + lang + ")";
        }
        return kind + " " + (index + 1);
    }

    /** Double tap zone: -10000 left, +10000 right, 0 centre. */
    public static int doubleTapSkipMs(float touchX, float width) {
        if (width <= 0) return 0;
        float f = touchX / width;
        if (f < 0.35f) return -10_000;
        if (f > 0.65f) return 10_000;
        return 0;
    }

    /** Controls hide only while playing, after a quiet delay. */
    public static final long CONTROLS_HIDE_MS = 3000;
    public static boolean controlsHideDue(boolean playing,
                                          long lastTouchMs, long nowMs) {
        return playing && nowMs - lastTouchMs >= CONTROLS_HIDE_MS;
    }

    /** MediaPlayer info codes mapped to a buffering verdict. */
    public static boolean bufferingFromInfo(int what, boolean current) {
        if (what == 701) return true;   // MEDIA_INFO_BUFFERING_START
        if (what == 702) return false;  // MEDIA_INFO_BUFFERING_END
        if (what == 3) return false;    // VIDEO_RENDERING_START
        return current;
    }

    // -------------------------------------------------- v1.5 phase C

    // ---- GIF: colours, dithering, exact end, target size ----

    /** GIF colour counts the encoder truly writes. */
    public static final int[] GIF_COLORS = {32, 64, 128, 256};
    public static final int[] GIF_FPS = {8, 12, 15, 24};

    public static int normalizeGifColors(int colors) {
        int best = 256;
        for (int c : GIF_COLORS) {
            if (colors <= c) { best = c; break; }
        }
        return best;
    }

    /** Snap a GIF trim time to a tenth of a second, inside range. */
    public static float snapGifTimeSec(float sec, float maxSec) {
        float snapped = Math.round(sec * 10f) / 10f;
        return Math.max(0f, Math.min(Math.max(0f, maxSec), snapped));
    }

    /**
     * Frame times for an exact start to end trim. The frame count
     * is floor(length x fps), so the last frame plus its delay
     * lands on the chosen end, never past it.
     */
    public static long[] gifFrameTimesRange(long startMs, long endMs,
                                            int fps) {
        int rate = Math.max(1, Math.min(30, fps));
        long lengthMs = Math.max(100, endMs - startMs);
        int frames = Math.max(1,
            (int) Math.floor(lengthMs * rate / 1000.0));
        long[] times = new long[frames];
        for (int i = 0; i < frames; i++) {
            times[i] = startMs + Math.round(i * 1000.0 / rate);
        }
        return times;
    }

    /**
     * Honest GIF size estimate from pixels, frames and colours.
     * Dithering adds detail the LZW stage cannot squeeze as well,
     * so it is estimated larger, never hidden.
     */
    public static long gifEstimateBytes(int width, int height,
                                        int frames, int colors,
                                        boolean dither) {
        if (width <= 0 || height <= 0 || frames <= 0) return 0;
        int palette = normalizeGifColors(colors);
        double bytesPerPixel = palette >= 256 ? 0.55
            : palette >= 128 ? 0.45
            : palette >= 64 ? 0.36 : 0.28;
        if (dither) bytesPerPixel *= 1.15;
        long perFrame = Math.round(width * (double) height
            * bytesPerPixel) + 64;
        return 64 + palette * 3L + perFrame * frames;
    }

    /**
     * Auto plan for a target size: keep the chosen settings when
     * the estimate fits, otherwise step colours, width, then fps
     * down until it fits or the smallest honest plan is reached.
     * Returns {fps, width, colors}.
     */
    public static int[] gifPlanForTarget(long targetBytes,
                                         long startMs, long endMs,
                                         int fps, int width,
                                         int colors, boolean dither,
                                         int srcW, int srcH) {
        int rate = Math.max(1, fps);
        int w = Math.max(160, width);
        int palette = normalizeGifColors(colors);
        if (targetBytes <= 0) return new int[]{rate, w, palette};
        for (int guard = 0; guard < 24; guard++) {
            int[] size = gifOutputSize(srcW, srcH, w);
            int frames = gifFrameTimesRange(startMs, endMs, rate).length;
            long estimate = gifEstimateBytes(size[0], size[1],
                frames, palette, dither);
            if (estimate <= targetBytes) break;
            int[] next = gifNextSmallerPlan(rate, w, palette);
            if (next[0] == rate && next[1] == w && next[2] == palette) {
                break;
            }
            rate = next[0]; w = next[1]; palette = next[2];
        }
        return new int[]{rate, w, palette};
    }

    /** One step smaller GIF plan, colours first, then width, fps. */
    public static int[] gifNextSmallerPlan(int fps, int width,
                                           int colors) {
        int palette = normalizeGifColors(colors);
        if (palette > 32) {
            return new int[]{fps, width, palette / 2};
        }
        if (width > 240) {
            return new int[]{fps, Math.max(240, width * 3 / 4), palette};
        }
        if (fps > 8) {
            int next = fps > 15 ? 15 : fps > 12 ? 12 : 8;
            return new int[]{next, width, palette};
        }
        return new int[]{fps, width, palette};
    }

    public static String gifPlanLabel(int fps, int width, int colors,
                                      boolean dither) {
        return fps + "fps · " + width + "px · " + colors
            + " colours" + (dither ? " · dithering on" : "");
    }

    // ---- Step 23 GIF: presets, loop, speed, caption, caps ----

    /** Dithering modes the encoder truly writes. */
    public static final int GIF_DITHER_OFF = 0;
    public static final int GIF_DITHER_SMOOTH = 1;
    public static final int GIF_DITHER_ORDERED = 2;

    public static int clampGifDitherMode(int mode) {
        return mode < 0 ? GIF_DITHER_OFF
            : mode > 2 ? GIF_DITHER_ORDERED : mode;
    }

    public static String gifDitherLabel(int mode) {
        switch (clampGifDitherMode(mode)) {
            case GIF_DITHER_SMOOTH: return "Smooth";
            case GIF_DITHER_ORDERED: return "Ordered";
            default: return "Off";
        }
    }

    /** Presets: {fps, width, colours, ditherMode}. Balanced
     *  keeps the long-standing default plan; Small trades
     *  smoothness for size; Sharp is the quality ceiling. */
    public static final String[] GIF_PRESET_NAMES =
        {"Small", "Balanced", "Sharp"};

    public static int[] gifPresetPlan(int preset) {
        switch (preset) {
            case 0: return new int[]{8, 320, 64,
                GIF_DITHER_OFF};
            case 2: return new int[]{15, 640, 256,
                GIF_DITHER_SMOOTH};
            default: return new int[]{12, 480, 256,
                GIF_DITHER_SMOOTH};
        }
    }

    /** Which preset a plan matches exactly, -1 = Custom. */
    public static int gifPresetFor(int fps, int width,
            int colors, int ditherMode) {
        for (int i = 0; i < GIF_PRESET_NAMES.length; i++) {
            int[] plan = gifPresetPlan(i);
            if (plan[0] == fps && plan[1] == width
                    && plan[2] == normalizeGifColors(colors)
                    && plan[3] == clampGifDitherMode(ditherMode)) {
                return i;
            }
        }
        return -1;
    }

    /** Loop choices written to the file: -1 plays once (no
     *  loop extension), 0 loops forever, n repeats n times. */
    public static final int[] GIF_LOOP_CHOICES = {0, -1, 3};

    public static int clampGifLoop(int loop) {
        for (int choice : GIF_LOOP_CHOICES) {
            if (choice == loop) return loop;
        }
        return 0;
    }

    public static String gifLoopLabel(int loop) {
        switch (clampGifLoop(loop)) {
            case -1: return "Play once";
            case 3: return "Repeat 3 times";
            default: return "Loop forever";
        }
    }

    /** Playback speed choices, tenths (5 = 0.5x). */
    public static final int[] GIF_SPEED_TENTHS =
        {5, 10, 15, 20};

    public static int clampGifSpeedTenths(int tenths) {
        int best = 10;
        for (int choice : GIF_SPEED_TENTHS) {
            if (Math.abs(choice - tenths)
                    < Math.abs(best - tenths)) {
                best = choice;
            }
        }
        return best;
    }

    public static String gifSpeedLabel(int tenths) {
        int t = clampGifSpeedTenths(tenths);
        return t == 10 ? "Normal speed"
            : (t / 10) + "." + (t % 10) + "x speed";
    }

    /** Per-frame delays (centiseconds) whose total matches
     *  the chosen range and speed. A single rounded delay
     *  drifts (12fps -> 8cs is really 12.5fps); distributing
     *  the remainder keeps the average exact. GIF delays
     *  under 2cs are ignored by players, so 2 is the floor
     *  and the effective rate is stated from these delays. */
    public static int[] gifDelaySequence(int frames, int fps,
            int speedTenths) {
        int count = Math.max(0, frames);
        int[] delays = new int[count];
        if (count == 0) return delays;
        double exactCs = 100.0
            / (Math.max(1, fps)
                * (clampGifSpeedTenths(speedTenths) / 10.0));
        double carry = 0;
        for (int i = 0; i < count; i++) {
            carry += exactCs;
            int delay = (int) Math.floor(carry);
            carry -= delay;
            delays[i] = Math.max(2, delay);
        }
        return delays;
    }

    /** Effective playback fps from written delays. */
    public static double gifEffectiveFps(int[] delays) {
        if (delays == null || delays.length == 0) return 0;
        long totalCs = 0;
        for (int d : delays) totalCs += Math.max(2, d);
        return totalCs <= 0 ? 0
            : delays.length * 100.0 / totalCs;
    }

    /** Hard caps, stated on screen: a GIF is a short clip.
     *  Streaming keeps memory bounded, but frame extraction
     *  time and file size still need an honest ceiling. */
    public static final long GIF_MAX_RANGE_MS = 30_000;
    public static final int GIF_MAX_FRAMES = 480;
    public static final int GIF_MAX_HEIGHT = 1280;

    /** Output size with the height cap applied too, so a
     *  very tall video cannot demand unbounded memory. */
    public static int[] gifOutputSize(int srcW, int srcH,
            int maxWidth) {
        int[] size = gifSize(srcW, srcH, maxWidth);
        if (size[1] > GIF_MAX_HEIGHT) {
            int w = Math.max(2, Math.round(size[0]
                * (float) GIF_MAX_HEIGHT / size[1]));
            size = new int[]{w, GIF_MAX_HEIGHT};
        }
        return size;
    }

    /** Why this GIF cannot start, or null when it can. */
    public static String gifPlanError(long durationMs,
            long startMs, long endMs, int fps) {
        if (durationMs <= 0) {
            return "Could not read that video file.";
        }
        if (startMs < 0 || endMs <= startMs
                || endMs - startMs < 500) {
            return "Choose at least half a second of video.";
        }
        if (startMs >= durationMs) {
            return "That moment is at the end of the video. "
                + "Pick an earlier start.";
        }
        if (endMs - startMs > GIF_MAX_RANGE_MS) {
            return "GIFs are short clips: choose up to "
                + (GIF_MAX_RANGE_MS / 1000)
                + " seconds. Trim the video first for "
                + "something longer.";
        }
        int frames = gifFrameTimesRange(startMs, endMs,
            fps).length;
        if (frames > GIF_MAX_FRAMES) {
            return frames + " frames is too many for one "
                + "GIF (max " + GIF_MAX_FRAMES
                + "). Shorten the clip or lower the frame "
                + "rate.";
        }
        return null;
    }

    /** Caption truth: trimmed, one line, capped length so
     *  it always fits the frame. Empty means no caption. */
    public static final int GIF_CAPTION_MAX = 60;

    public static String cleanGifCaption(String caption) {
        if (caption == null) return "";
        String clean = caption.replaceAll("\\s+", " ").trim();
        if (clean.length() > GIF_CAPTION_MAX) {
            clean = clean.substring(0, GIF_CAPTION_MAX).trim();
        }
        return clean;
    }

    /** Target loop decision from measured bytes: 0 accept,
     *  1 encode smaller, 2 honest fail (smallest plan is
     *  still over; nothing over target is ever saved). */
    public static int gifTargetDecision(long actualBytes,
            long targetBytes, boolean smallestPlan) {
        if (targetBytes <= 0 || actualBytes <= targetBytes) {
            return 0;
        }
        return smallestPlan ? 2 : 1;
    }

    public static boolean gifSmallestPlan(int fps, int width,
            int colors) {
        int[] next = gifNextSmallerPlan(fps, width, colors);
        return next[0] == fps && next[1] == width
            && next[2] == normalizeGifColors(colors);
    }

    /** Distinct output suffix so two GIFs of one video with
     *  different settings are different queue jobs. */
    public static String gifOutputSuffix(long startMs,
            long endMs, int fps, int width, int colors,
            int ditherMode, int loop, int speedTenths,
            String caption) {
        String base = "_gif_" + (startMs / 100) + "-"
            + (endMs / 100) + "_" + fps + "fps_" + width
            + "px_" + normalizeGifColors(colors) + "c"
            + clampGifDitherMode(ditherMode)
            + "_loop" + clampGifLoop(loop)
            + "_sp" + clampGifSpeedTenths(speedTenths);
        String clean = cleanGifCaption(caption);
        if (!clean.isEmpty()) {
            base += "_cap" + Integer.toHexString(
                clean.hashCode() & 0xFFFF);
        }
        return base + ".gif";
    }


    // ---- Step 24 Image: compress / resize / convert ----
    // One pure truth for modes, formats, exact output
    // pixels, quality search, EXIF policy and labels.
    // Screen, engine, queue persistence and tests all read
    // these, so preview, estimate and saved file agree.
    public static final int IMAGE_COMPRESS = 0;
    public static final int IMAGE_RESIZE = 1;
    public static final int IMAGE_CONVERT = 2;
    public static final int IMAGE_COMPARE = 3;
    public static final String[] IMAGE_TAB_NAMES =
        {"Compress", "Resize", "Convert", "Compare"};

    public static int clampImageMode(int mode) {
        return mode < 0 || mode > 3 ? IMAGE_COMPRESS : mode;
    }

    public static final int IMAGE_JPEG = 0;
    public static final int IMAGE_PNG = 1;
    public static final int IMAGE_WEBP = 2;
    public static final int IMAGE_AVIF = 3;
    public static final int IMAGE_AUTO = 4;

    public static int clampImageFormat(int format) {
        return format < 0 || format > 4 ? IMAGE_JPEG : format;
    }

    public static String imageFormatName(int format) {
        switch (clampImageFormat(format)) {
            case IMAGE_PNG: return "PNG";
            case IMAGE_WEBP: return "WebP";
            case IMAGE_AVIF: return "AVIF";
            case IMAGE_AUTO: return "Auto";
            default: return "JPEG";
        }
    }

    public static String imageFormatExtension(int format) {
        switch (clampImageFormat(format)) {
            case IMAGE_PNG: return "png";
            case IMAGE_WEBP: return "webp";
            case IMAGE_AVIF: return "avif";
            default: return "jpg";
        }
    }

    public static String imageFormatMime(int format) {
        switch (clampImageFormat(format)) {
            case IMAGE_PNG: return "image/png";
            case IMAGE_WEBP: return "image/webp";
            case IMAGE_AVIF: return "image/avif";
            default: return "image/jpeg";
        }
    }

    public static String imageFormatSub(int format) {
        switch (clampImageFormat(format)) {
            case IMAGE_PNG:
                return "Lossless. Keeps transparency. "
                    + "Often bigger.";
            case IMAGE_WEBP:
                return "Small and keeps transparency.";
            case IMAGE_AVIF:
                return "Smallest files. Some apps cannot "
                    + "open AVIF yet.";
            case IMAGE_AUTO:
                return "Smallest honest choice for "
                    + "this image.";
            default:
                return "Smallest for photos. "
                    + "No transparency.";
        }
    }

    /** History / Output Folder label per tab. Compare
     *  writes nothing and has no label. */
    public static String imageToolLabel(int mode) {
        switch (clampImageMode(mode)) {
            case IMAGE_RESIZE: return "Resize Image";
            case IMAGE_CONVERT: return "Convert Image";
            case IMAGE_COMPARE: return "Compare";
            default: return "Compress Image";
        }
    }

    /** AVIF encode is real only on Android 14+ (API 34)
     *  with a phone AV1 encoder (AndroidX AvifWriter).
     *  Below that, or without the encoder, the card is
     *  shown unavailable with the reason, never faked. */
    public static boolean imageAvifAvailable(int sdk,
            boolean av1Encoder) {
        return sdk >= 34 && av1Encoder;
    }

    public static String imageAvifUnavailableNote(int sdk) {
        return sdk < 34
            ? "AVIF needs Android 14 or newer. JPEG, PNG "
                + "and WebP still work."
            : "This phone cannot save AVIF images. JPEG, "
                + "PNG and WebP still work.";
    }

    /** Auto format: transparency keeps WebP, photos take
     *  JPEG; an already-PNG graphic stays PNG only when
     *  it is small enough that lossless is honest. */
    public static int imageAutoFormat(boolean hasAlpha,
            String sourceMime, long sourceBytes,
            int width, int height) {
        if (hasAlpha) return IMAGE_WEBP;
        if ("image/png".equals(sourceMime)
                && sourceBytes > 0 && width > 0
                && height > 0
                && sourceBytes < (long) width * height / 4) {
            return IMAGE_PNG;
        }
        return IMAGE_JPEG;
    }

    public static int clampImageQuality(int quality) {
        return Math.max(30, Math.min(100, quality));
    }

    /** Compress presets {quality, maxLongEdge}: quality
     *  first, the size cap is always labelled on screen,
     *  never the old silent 1920px cap. */
    public static final String[] IMAGE_PRESET_NAMES =
        {"High quality", "Balanced", "Smallest"};

    public static int[] imagePresetPlan(int preset) {
        switch (preset) {
            case 0: return new int[]{90, 0};
            case 2: return new int[]{68, 1600};
            default: return new int[]{82, 2560};
        }
    }

    public static int imagePresetFor(int quality,
            int maxLongEdge) {
        for (int i = 0; i < 3; i++) {
            int[] p = imagePresetPlan(i);
            if (p[0] == quality && p[1] == maxLongEdge) {
                return i;
            }
        }
        return -1;
    }

    /** Display pixels after EXIF orientation: quarter
     *  turns swap width and height, flips do not. */
    public static int[] imageDisplaySize(int width,
            int height, int orientation) {
        if (width <= 0 || height <= 0) return new int[]{0, 0};
        // EXIF 5,6,7,8 are the quarter-turn family.
        if (orientation >= 5 && orientation <= 8) {
            return new int[]{height, width};
        }
        return new int[]{width, height};
    }

    /** Exact output pixels for a longest-side cap.
     *  Never upscales; aspect kept; at least 1px. */
    public static int[] imageLongEdgeSize(int width,
            int height, int longEdge) {
        if (width <= 0 || height <= 0) return new int[]{0, 0};
        int edge = Math.max(width, height);
        if (longEdge <= 0 || edge <= longEdge) {
            return new int[]{width, height};
        }
        double scale = longEdge / (double) edge;
        return new int[]{
            Math.max(1, (int) Math.round(width * scale)),
            Math.max(1, (int) Math.round(height * scale))};
    }

    /** Exact output pixels for a percent resize. */
    public static int[] imagePercentSize(int width,
            int height, int percent) {
        if (width <= 0 || height <= 0) return new int[]{0, 0};
        int p = Math.max(1, Math.min(100, percent));
        return new int[]{
            Math.max(1, (int) Math.round(width * p / 100.0)),
            Math.max(1, (int) Math.round(height * p / 100.0))};
    }

    /** Custom resize: aspect lock derives the other side;
     *  never upscales past the source on either side. */
    public static int[] imageCustomSize(int width,
            int height, int customW, int customH,
            boolean lockShape) {
        if (width <= 0 || height <= 0) return new int[]{0, 0};
        int w = customW > 0 ? Math.min(customW, width) : 0;
        int h = customH > 0 ? Math.min(customH, height) : 0;
        if (lockShape) {
            if (w > 0 && (h <= 0
                    || Math.abs(w / (double) width
                        - h / (double) height) > 0.001)) {
                // Width was edited last in the UI contract;
                // derive height from it when both disagree.
                if (h <= 0) {
                    h = Math.max(1, (int) Math.round(
                        height * w / (double) width));
                }
            }
            if (w <= 0 && h > 0) {
                w = Math.max(1, (int) Math.round(
                    width * h / (double) height));
            }
            if (w > 0 && h > 0) {
                // Fit inside both, shape exact.
                double scale = Math.min(
                    w / (double) width, h / (double) height);
                w = Math.max(1, (int) Math.round(width * scale));
                h = Math.max(1, (int) Math.round(height * scale));
            }
        }
        if (w <= 0) w = width;
        if (h <= 0) h = height;
        return new int[]{w, h};
    }

    /** Memory-safe decode sample: power of two so decoded
     *  pixels stay under the cap (50MP photo decodes at
     *  sample 2, about 12.5MP, instead of OOM). The plan
     *  note states it when sampling shrinks the output. */
    public static final long IMAGE_MAX_DECODE_PIXELS =
        36_000_000L;

    public static int imageSampleSize(int width, int height,
            int targetLongEdge) {
        if (width <= 0 || height <= 0) return 1;
        int sample = 1;
        while (sample < 64) {
            long pixels = (long) (width / (sample * 2))
                * (height / (sample * 2));
            int edge = Math.max(width, height) / (sample * 2);
            boolean overPixels =
                (long) (width / sample) * (height / sample)
                    > IMAGE_MAX_DECODE_PIXELS;
            boolean overTarget = targetLongEdge > 0
                && edge >= targetLongEdge;
            if (!overPixels && !overTarget) break;
            if (pixels <= 0) break;
            sample *= 2;
        }
        return sample;
    }

    /** Quality search step for a target size: measured
     *  bytes steer a binary search between lo and hi.
     *  Returns the next quality to try, or -1 when the
     *  search is done (best-under is kept by the caller). */
    public static int imageNextQuality(int lo, int hi,
            int triedQuality, long measuredBytes,
            long targetBytes) {
        if (targetBytes <= 0 || measuredBytes <= 0) return -1;
        int low = Math.max(30, lo);
        int high = Math.min(100, hi);
        if (measuredBytes > targetBytes) {
            high = Math.min(high, triedQuality - 1);
        } else {
            low = Math.max(low, triedQuality + 1);
        }
        if (low > high) return -1;
        int next = (low + high) / 2;
        return next == triedQuality ? -1 : next;
    }

    /** Target decision: 0 fits, 1 try smaller (lower
     *  quality or pixels), 2 smallest possible still
     *  over: honest fail, nothing saved. */
    public static int imageTargetDecision(long measuredBytes,
            long targetBytes, boolean smallestPlan) {
        if (targetBytes <= 0
                || measuredBytes <= targetBytes) return 0;
        return smallestPlan ? 2 : 1;
    }

    /** Compress honesty: output must be truly smaller. */
    public static boolean imageCompressAcceptable(
            long outputBytes, long inputBytes,
            long targetBytes) {
        if (outputBytes <= 0) return false;
        if (targetBytes > 0 && outputBytes > targetBytes) {
            return false;
        }
        return inputBytes <= 0 || outputBytes < inputBytes;
    }

    /** Labelled estimate only; measured file is truth.
     *  Bits-per-pixel grows with quality; PNG is lossless
     *  and estimated from pixels, often bigger. */
    public static long imageEstimateBytes(int width,
            int height, int format, int quality,
            boolean lossless) {
        if (width <= 0 || height <= 0) return -1;
        long pixels = (long) width * height;
        double bpp;
        switch (clampImageFormat(format)) {
            case IMAGE_PNG:
                bpp = 12.0; break;
            case IMAGE_AVIF:
                bpp = 0.4 + clampImageQuality(quality)
                    / 100.0 * 1.6; break;
            case IMAGE_WEBP:
                bpp = lossless ? 8.0
                    : 0.5 + clampImageQuality(quality)
                        / 100.0 * 2.2;
                break;
            default:
                bpp = 0.6 + clampImageQuality(quality)
                    / 100.0 * 3.0;
                break;
        }
        return Math.max(1024, Math.round(pixels * bpp / 8.0));
    }

    // EXIF policy: 0 keep details, 1 remove location
    // (default, privacy first), 2 remove all details.
    public static final int IMAGE_EXIF_KEEP = 0;
    public static final int IMAGE_EXIF_NO_LOCATION = 1;
    public static final int IMAGE_EXIF_NONE = 2;

    public static int clampImageExifPolicy(int policy) {
        return policy < 0 || policy > 2
            ? IMAGE_EXIF_NO_LOCATION : policy;
    }

    public static String imageExifPolicyLabel(int policy) {
        switch (clampImageExifPolicy(policy)) {
            case IMAGE_EXIF_KEEP: return "Keep details";
            case IMAGE_EXIF_NONE: return "Remove all details";
            default: return "Remove location";
        }
    }

    public static String imageExifPolicyNote(int policy) {
        switch (clampImageExifPolicy(policy)) {
            case IMAGE_EXIF_KEEP:
                return "Date, camera and location stay in "
                    + "the new file, where the format "
                    + "supports them.";
            case IMAGE_EXIF_NONE:
                return "Date, camera and location are "
                    + "removed. The photo is still saved "
                    + "upright.";
            default:
                return "Date and camera stay. Location "
                    + "is removed.";
        }
    }

    /** GPS tags never copied unless policy is Keep. */
    public static boolean imageExifTagKept(String tag,
            int policy) {
        if (tag == null) return false;
        int p = clampImageExifPolicy(policy);
        if (p == IMAGE_EXIF_NONE) return false;
        if (tag.startsWith("GPS")) {
            return p == IMAGE_EXIF_KEEP;
        }
        // Orientation and pixel size are rewritten from
        // the upright output, never copied stale.
        if ("Orientation".equals(tag)
                || "PixelXDimension".equals(tag)
                || "PixelYDimension".equals(tag)
                || "ImageWidth".equals(tag)
                || "ImageLength".equals(tag)) {
            return false;
        }
        return true;
    }

    /** Animated input truth from mime/name; frame count
     *  is probed from the file where the format allows. */
    public static boolean imageAnimatedLikely(String mime,
            String name) {
        String m = mime == null ? "" : mime.toLowerCase(
            java.util.Locale.US);
        String n = name == null ? "" : name.toLowerCase(
            java.util.Locale.US);
        return "image/gif".equals(m) || n.endsWith(".gif");
    }

    public static String imageAnimatedNote(int frames) {
        return frames > 1
            ? "This is an animated image (" + frames
                + " frames). Image tools save the first "
                + "frame only, so the result will not "
                + "move. The original stays unchanged."
            : "This is an animated image. Image tools "
                + "save the first frame only, so the "
                + "result will not move. The original "
                + "stays unchanged.";
    }

    /** Background choices for transparency into JPEG. */
    public static final String[] IMAGE_BG_NAMES =
        {"White", "Black", "Blue", "Grey"};
    public static final int[] IMAGE_BG_COLORS =
        {0xFFFFFFFF, 0xFF000000, 0xFF2F7CF6, 0xFF808080};

    public static int clampImageBg(int bg) {
        return bg < 0 || bg >= IMAGE_BG_COLORS.length
            ? 0 : bg;
    }

    /** Output suffix carries the settings so different
     *  plans for one image are different queue jobs. */
    public static String imageOutputSuffix(int mode,
            int format, int quality, long targetBytes,
            int outW, int outH, int exifPolicy, int bg) {
        String base;
        switch (clampImageMode(mode)) {
            case IMAGE_RESIZE:
                base = "_resized_" + outW + "x" + outH;
                break;
            case IMAGE_CONVERT:
                base = "_converted_"
                    + imageFormatName(format)
                        .toLowerCase(java.util.Locale.US);
                break;
            default:
                base = "_compressed";
                if (targetBytes > 0) {
                    base += "_" + (targetBytes / 1000) + "kb";
                } else {
                    base += "_q" + clampImageQuality(quality);
                }
                break;
        }
        int policy = clampImageExifPolicy(exifPolicy);
        base += policy == IMAGE_EXIF_KEEP ? "_keepdetails"
            : policy == IMAGE_EXIF_NONE ? "_nodetails"
            : "_nolocation";
        if (clampImageBg(bg) != 0) {
            base += "_" + IMAGE_BG_NAMES[clampImageBg(bg)]
                .toLowerCase(java.util.Locale.US) + "bg";
        }
        return base + "." + imageFormatExtension(format);
    }

    public static String imagePlanLine(int mode, int format,
            int outW, int outH, long estimateBytes,
            long inputBytes) {
        StringBuilder sb = new StringBuilder();
        sb.append(imageFormatName(format));
        if (outW > 0 && outH > 0) {
            sb.append(" · ").append(outW).append("x")
                .append(outH);
        }
        if (estimateBytes > 0) {
            sb.append(" · About ")
                .append(formatBytes(estimateBytes))
                .append(" estimated");
            if (inputBytes > 0
                    && estimateBytes < inputBytes) {
                sb.append(" · Saves about ")
                    .append(formatBytes(
                        inputBytes - estimateBytes));
            } else if (inputBytes > 0
                    && estimateBytes > inputBytes) {
                sb.append(" · About ")
                    .append(formatBytes(
                        estimateBytes - inputBytes))
                    .append(" bigger than the original");
            }
        }
        return sb.toString();
    }

    /** Exact measured line for plan/result: bytes are
     *  truth, the friendly size sits beside them. */
    public static String imageExactSizeLine(long inputBytes,
            long outputBytes) {
        if (inputBytes <= 0 || outputBytes <= 0) return "";
        int pct = savedPercent(inputBytes, outputBytes);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(java.util.Locale.US,
            "%,d", inputBytes)).append(" bytes (")
            .append(formatBytes(inputBytes)).append(") → ")
            .append(String.format(java.util.Locale.US,
                "%,d", outputBytes)).append(" bytes (")
            .append(formatBytes(outputBytes)).append(")");
        if (pct > 0) {
            sb.append(" · Saves ")
                .append(String.format(java.util.Locale.US,
                    "%,d", inputBytes - outputBytes))
                .append(" bytes (").append(pct).append("%)");
        } else if (pct < 0) {
            sb.append(" · ").append(-pct)
                .append("% bigger than the original");
        }
        return sb.toString();
    }


    // ---- Convert and Extract honesty ----

    /** Only formats this phone encoder can truly write. */
    public static final String CONVERT_FORMATS_NOTE =
        "Only MP4 is offered, with the codecs this phone can "
        + "truly write. MKV, WebM and AVI are not shown as "
        + "fake options.";

    public static final String EXTRACT_TAGS_NOTE =
        "Title and artist are written as real tags in the "
        + "chosen format.";

    /** AAC source audio can be copied without re-encoding. */
    public static boolean audioCopyPossible(String audioCodec) {
        return "audio/mp4a-latm".equals(audioCodec);
    }

    // ---- Step 11 Video Converter (video to audio) ----
    // Format codes are the one truth for extension, mime,
    // codec, estimate and tag support. Copy is AAC into M4A
    // only; an AAC file is never named .mp3.
    public static final int EXTRACT_M4A = 0;
    public static final int EXTRACT_WAV = 1;
    public static final int EXTRACT_OPUS = 2;
    public static final int EXTRACT_MP3 = 3;

    public static String extractFormatName(int format) {
        switch (format) {
            case EXTRACT_WAV: return "WAV";
            case EXTRACT_OPUS: return "Opus";
            case EXTRACT_MP3: return "MP3";
            default: return "M4A";
        }
    }

    public static String extractExtension(int format) {
        switch (format) {
            case EXTRACT_WAV: return "wav";
            case EXTRACT_OPUS: return "opus";
            case EXTRACT_MP3: return "mp3";
            default: return "m4a";
        }
    }

    public static String extractMime(int format) {
        switch (format) {
            case EXTRACT_WAV: return "audio/x-wav";
            case EXTRACT_OPUS: return "audio/opus";
            case EXTRACT_MP3: return "audio/mpeg";
            default: return "audio/mp4";
        }
    }

    /** Format code from a saved file name, -1 when not audio. */
    public static int extractFormatForName(String name) {
        String n = name == null ? ""
            : name.toLowerCase(java.util.Locale.US);
        if (n.endsWith(".m4a") || n.endsWith(".aac")) {
            return EXTRACT_M4A;
        }
        if (n.endsWith(".wav")) return EXTRACT_WAV;
        if (n.endsWith(".opus") || n.endsWith(".ogg")) {
            return EXTRACT_OPUS;
        }
        if (n.endsWith(".mp3")) return EXTRACT_MP3;
        return -1;
    }

    public static String extractFormatSub(int format) {
        switch (format) {
            case EXTRACT_WAV:
                return "Uncompressed PCM, biggest, exact";
            case EXTRACT_OPUS:
                return "Small, modern, great quality";
            case EXTRACT_MP3:
                return "Plays almost everywhere";
            default:
                return "AAC, best for phones";
        }
    }

    /** Fast copy exists only for AAC source into M4A. */
    public static boolean extractCopyPossible(int format,
            String trackCodec) {
        return format == EXTRACT_M4A
            && audioCopyPossible(trackCodec);
    }

    /** Bitrate chips per format; WAV has none (PCM size is
     *  fixed by sample rate and channels). Caps are real:
     *  AAC by this phone encoder, Opus 256k, MP3 320k. */
    public static int[] extractChipsKbps(int format,
            int aacCapKbps) {
        switch (format) {
            case EXTRACT_WAV: return new int[0];
            case EXTRACT_OPUS:
                return new int[]{256, 192, 128, 96, 64};
            case EXTRACT_MP3:
                return new int[]{320, 256, 192, 128, 96};
            default: {
                int cap = aacCapKbps > 0
                    ? Math.min(320, aacCapKbps) : 320;
                java.util.List<Integer> out =
                    new java.util.ArrayList<>();
                for (int kb : new int[]{320, 256, 192, 128, 96}) {
                    if (kb <= cap) out.add(kb);
                }
                if (out.isEmpty()) out.add(Math.max(32, cap));
                int[] r = new int[out.size()];
                for (int i = 0; i < out.size(); i++) {
                    r[i] = out.get(i);
                }
                return r;
            }
        }
    }

    /** Snap a kbps choice into the format's real chips. */
    public static int extractSnapKbps(int format, int kbps,
            int aacCapKbps) {
        int[] chips = extractChipsKbps(format, aacCapKbps);
        if (chips.length == 0) return 0;
        int best = chips[chips.length - 1];
        for (int kb : chips) {
            if (kb <= kbps) { best = kb; break; }
        }
        if (kbps >= chips[0]) best = chips[0];
        return best;
    }

    /**
     * Honest extract size estimate, the same number the
     * format card shows and the free-space gate uses.
     * Copy with unknown source bitrate returns 0 (unknown,
     * never invented from the chip value).
     */
    public static long extractEstimateBytes(int format,
            boolean copy, int kbps, long durationMs,
            int sampleRate, int channels,
            int sourceTrackKbps) {
        if (durationMs <= 0) return 0;
        double seconds = durationMs / 1000.0;
        if (copy) {
            if (sourceTrackKbps <= 0) return 0;
            return Math.round(sourceTrackKbps * 1000.0 / 8.0
                * seconds) + 8192;
        }
        if (format == EXTRACT_WAV) {
            int rate = sampleRate > 0 ? sampleRate : 44100;
            int ch = channels > 0 ? Math.min(2, channels) : 2;
            return Math.round(rate * (double) ch * 2.0
                * seconds) + 4096;
        }
        if (kbps <= 0) return 0;
        return Math.round(kbps * 1000.0 / 8.0 * seconds)
            + 8192;
    }

    /** Tag truth per format, shown before starting. */
    public static String extractTagsNote(int format) {
        switch (format) {
            case EXTRACT_WAV:
                return "Title and artist are written as WAV "
                    + "INFO tags. Some players ignore them; "
                    + "the file name carries the title too.";
            case EXTRACT_OPUS:
                return "Title and artist are written as Opus "
                    + "tags.";
            case EXTRACT_MP3:
                return "Title and artist are written as MP3 "
                    + "ID3 tags.";
            default:
                return "Title and artist are written as M4A "
                    + "tags.";
        }
    }

    /** Clean a user file-name field; locked extension is
     *  added by the caller, never typed by the user. */
    public static String extractCleanName(String raw,
            String fallback) {
        String n = raw == null ? "" : raw.trim();
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        // Strip a typed audio extension; format decides it.
        String lower = n.toLowerCase(java.util.Locale.US);
        for (String ext : new String[]{".m4a", ".mp3",
                ".wav", ".opus", ".ogg", ".aac", ".mp4"}) {
            if (lower.endsWith(ext)) {
                n = n.substring(0, n.length() - ext.length())
                    .trim();
                break;
            }
        }
        while (n.startsWith(".")) n = n.substring(1).trim();
        while (n.endsWith(".")) {
            n = n.substring(0, n.length() - 1).trim();
        }
        if (n.length() > 80) n = n.substring(0, 80).trim();
        if (n.isEmpty()) {
            n = fallback == null ? "audio" : fallback.trim();
            String fl = n.toLowerCase(java.util.Locale.US);
            int dot = fl.lastIndexOf('.');
            if (dot > 0) n = n.substring(0, dot);
            n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_")
                .trim();
            if (n.isEmpty()) n = "audio";
        }
        return n;
    }

    /** Default track: first audio track, -1 when none.
     *  Retained choice falls back when it no longer exists. */
    public static int extractDefaultTrack(int trackCount,
            int retainedIndex) {
        if (trackCount <= 0) return -1;
        if (retainedIndex >= 0 && retainedIndex < trackCount) {
            return retainedIndex;
        }
        return 0;
    }

    /** Trim clamp for extract: at least 0.5s when the file
     *  allows, never past the real duration. */
    public static long[] extractClampTrim(long startMs,
            long endMs, long durationMs) {
        long dur = Math.max(0, durationMs);
        long start = Math.max(0, Math.min(startMs, dur));
        long end = Math.max(0, Math.min(endMs, dur));
        if (end <= start) {
            end = Math.min(dur, start + 500);
            if (end <= start) start = Math.max(0, end - 500);
        }
        return new long[]{start, end};
    }

    public static String extractNoAudioMessage() {
        return "This video has no audio track, so there is "
            + "nothing to extract.";
    }


    // ---- Step 14 To M4A (audio converter) ----
    // Same format codes as Step 11 (EXTRACT_*): one truth
    // for extension, mime, estimate and tags. The tile
    // keeps the name To M4A; inside, M4A / MP3 / WAV /
    // Opus are all real. AAC copy into M4A only.

    /** Quality chips for converting: Step 11 ladder plus
     *  64k/32k so a voice note is not forced to music
     *  bitrates. WAV has none (PCM size is fixed). */
    public static int[] convertChipsKbps(int format,
            int aacCapKbps) {
        switch (format) {
            case EXTRACT_WAV: return new int[0];
            case EXTRACT_OPUS:
                return new int[]{256, 192, 128, 96, 64, 32};
            case EXTRACT_MP3:
                return new int[]{320, 256, 192, 128, 96,
                    64, 32};
            default: {
                int cap = aacCapKbps > 0
                    ? Math.min(320, aacCapKbps) : 320;
                java.util.List<Integer> out =
                    new java.util.ArrayList<>();
                for (int kb : new int[]{320, 256, 192, 128,
                        96, 64, 32}) {
                    if (kb <= cap) out.add(kb);
                }
                if (out.isEmpty()) out.add(Math.max(32, cap));
                int[] r = new int[out.size()];
                for (int i = 0; i < out.size(); i++) {
                    r[i] = out.get(i);
                }
                return r;
            }
        }
    }

    /** Snap a kbps choice into the convert chips. */
    public static int convertSnapKbps(int format, int kbps,
            int aacCapKbps) {
        int[] chips = convertChipsKbps(format, aacCapKbps);
        if (chips.length == 0) return 0;
        int best = chips[chips.length - 1];
        for (int kb : chips) {
            if (kb <= kbps) { best = kb; break; }
        }
        if (kbps >= chips[0]) best = chips[0];
        return best;
    }

    /** Default quality: matched to the source, never
     *  pretending a voice note is music. An 8 kHz AMR
     *  note defaults to 32k, 16 kHz to at most 64k. */
    public static int convertDefaultKbps(int format,
            int sourceKbps, int sampleRate,
            int aacCapKbps) {
        if (format == EXTRACT_WAV) return 0;
        int want = sourceKbps > 0 ? sourceKbps : 192;
        if (sampleRate > 0 && sampleRate <= 8000) {
            want = Math.min(want, 32);
        } else if (sampleRate > 0 && sampleRate <= 16000) {
            want = Math.min(want, 64);
        }
        return convertSnapKbps(format, want, aacCapKbps);
    }

    /** True when the source already is the chosen format;
     *  converting then only re-encodes or copies. */
    public static boolean convertAlreadyFormat(int format,
            String sourceMime) {
        if (sourceMime == null) return false;
        switch (format) {
            case EXTRACT_WAV:
                return "audio/raw".equals(sourceMime);
            case EXTRACT_OPUS:
                return "audio/opus".equals(sourceMime);
            case EXTRACT_MP3:
                return "audio/mpeg".equals(sourceMime);
            default:
                return audioCopyPossible(sourceMime);
        }
    }

    /** Lossless source: FLAC or WAV/PCM. */
    public static boolean convertLosslessSource(
            String sourceMime) {
        return "audio/flac".equals(sourceMime)
            || "audio/raw".equals(sourceMime);
    }

    /** Low sample rate voice note (AMR 8/16 kHz, Opus
     *  voice). Converting keeps the rate; it cannot add
     *  detail that was never recorded. */
    public static boolean convertVoiceNote(int sampleRate) {
        return sampleRate > 0 && sampleRate < 22050;
    }

    /** Batch cap for one convert list (queue cap is
     *  higher; 100 keeps the list and gate honest). */
    public static final int CONVERT_MAX_FILES = 100;

    /** Real output sample rate: Opus always 48 kHz,
     *  standard rates kept, hi-res capped at 48 kHz,
     *  odd rates saved at 44.1 kHz. One truth for the
     *  engine and the WAV estimate. */
    public static int convertOutputRate(int format,
            int srcRate) {
        if (format == EXTRACT_OPUS) return 48000;
        int[] ok = {8000, 11025, 12000, 16000, 22050,
            24000, 32000, 44100, 48000};
        for (int rate : ok) if (rate == srcRate) return rate;
        return srcRate > 48000 ? 48000 : 44100;
    }

    /** Next lower quality chip for an encoder-reject
     *  retry, 0 when already at the floor. */
    public static int convertLowerKbps(int format,
            int kbps, int aacCapKbps) {
        int[] chips = convertChipsKbps(format, aacCapKbps);
        for (int kb : chips) {
            if (kb < kbps) return kb;
        }
        return 0;
    }

    /** Voice-note rate truth per output format: Opus
     *  always saves 48 kHz, other formats keep the rate.
     *  Either way detail stays voice-note level. */
    public static String convertVoiceNoteText(int format,
            int sampleRate) {
        if (!convertVoiceNote(sampleRate)) return "";
        if (format == EXTRACT_OPUS) {
            return "Voice note saved at 48 kHz for Opus; "
                + "detail stays voice-note level, "
                + "converting cannot add what was never "
                + "recorded.";
        }
        return "Voice-note sample rate kept at "
            + (sampleRate / 1000)
            + " kHz; converting cannot add detail that "
            + "was never recorded.";
    }

    /** Cover art can be carried in M4A (covr), MP3 (APIC)
     *  and Opus (picture comment). WAV has no standard
     *  cover, so it is dropped and said plainly. */
    public static boolean convertCoverKept(int format) {
        return format != EXTRACT_WAV;
    }

    /** Tags + cover truth per format, shown before start. */
    public static String convertTagsCoverNote(int format) {
        switch (format) {
            case EXTRACT_WAV:
                return "Title and artist are written as WAV "
                    + "INFO tags; some players ignore them. "
                    + "Cover art cannot be kept in WAV.";
            case EXTRACT_OPUS:
                return "Title, artist and cover art are "
                    + "kept as Opus tags.";
            case EXTRACT_MP3:
                return "Title, artist and cover art are "
                    + "kept as MP3 ID3 tags.";
            default:
                return "Title, artist and cover art are "
                    + "kept as M4A tags.";
        }
    }

    /** Output name: same base name, real extension. When
     *  the source already has that extension the result
     *  is marked converted, never the original name. */
    public static String convertOutputName(String sourceName,
            int format) {
        String base = extractCleanName(null, sourceName);
        String ext = extractExtension(format);
        String lower = sourceName == null ? ""
            : sourceName.toLowerCase(Locale.US);
        if (lower.endsWith("." + ext)) {
            base = base + "_converted";
        }
        return base + "." + ext;
    }

    /** Batch output names made unique in order, so two
     *  same-named files from different folders never hit
     *  the queue duplicate guard or overwrite each other. */
    public static String[] convertUniqueNames(
            String[] names) {
        if (names == null) return new String[0];
        String[] out = new String[names.length];
        java.util.Set<String> used =
            new java.util.HashSet<>();
        for (int i = 0; i < names.length; i++) {
            String name = names[i] == null
                    || names[i].trim().isEmpty()
                ? "audio.m4a" : names[i].trim();
            String candidate = name;
            int n = 2;
            while (!used.add(candidate.toLowerCase(
                    Locale.US))) {
                int dot = name.lastIndexOf('.');
                candidate = dot > 0
                    ? name.substring(0, dot) + " (" + n + ")"
                        + name.substring(dot)
                    : name + " (" + n + ")";
                n++;
            }
            out[i] = candidate;
        }
        return out;
    }

    /** Measured output codec must match the chosen
     *  format, else the job fails honestly before save. */
    public static boolean convertResultCodecOk(int format,
            String probedMime) {
        if (probedMime == null) return false;
        switch (format) {
            case EXTRACT_WAV:
                return "audio/raw".equals(probedMime);
            case EXTRACT_OPUS:
                return "audio/opus".equals(probedMime);
            case EXTRACT_MP3:
                return "audio/mpeg".equals(probedMime);
            default:
                return audioCopyPossible(probedMime);
        }
    }

    /** Cover image mime from magic bytes, null when the
     *  picture is neither JPEG nor PNG (then it is not
     *  written and the note says so). */
    public static String coverMime(byte[] image) {
        if (image == null || image.length < 4) return null;
        if ((image[0] & 0xFF) == 0xFF
                && (image[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if ((image[0] & 0xFF) == 0x89
                && image[1] == 'P' && image[2] == 'N'
                && image[3] == 'G') {
            return "image/png";
        }
        return null;
    }

    /** FLAC picture block (the Opus/Vorbis cover format):
     *  type 3 front cover, mime, empty description,
     *  zero dimensions, then the image bytes. Pure. */
    public static byte[] flacPictureBlock(String mime,
            byte[] image) {
        if (mime == null || image == null
                || image.length == 0) {
            return new byte[0];
        }
        byte[] mimeBytes = mime.getBytes(
            java.nio.charset.StandardCharsets.US_ASCII);
        java.io.ByteArrayOutputStream out =
            new java.io.ByteArrayOutputStream();
        writeBe32(out, 3);
        writeBe32(out, mimeBytes.length);
        out.write(mimeBytes, 0, mimeBytes.length);
        writeBe32(out, 0); // description length
        writeBe32(out, 0); // width
        writeBe32(out, 0); // height
        writeBe32(out, 0); // colour depth
        writeBe32(out, 0); // colours used
        writeBe32(out, image.length);
        out.write(image, 0, image.length);
        return out.toByteArray();
    }

    private static void writeBe32(
            java.io.ByteArrayOutputStream out, int value) {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    public static String extractLongNote(long durationMs) {
        return durationMs >= 2L * 3600_000
            ? "Very long video: extraction runs in the "
                + "queue with a notification, and you can "
                + "leave the app. WAV will be very large."
            : "";
    }

    /**
     * Stream-copy remux is possible only when the chosen codec is
     * already the source codec, size stays original, quality is
     * Original, and audio is AAC or absent.
     */
    public static boolean remuxPossible(String sourceCodec,
                                        boolean chosenH265,
                                        String audioCodec,
                                        boolean originalSize,
                                        boolean originalQuality) {
        if (!originalSize || !originalQuality) return false;
        String wanted = chosenH265 ? "video/hevc" : "video/avc";
        if (!wanted.equals(sourceCodec)) return false;
        return audioCodec == null || audioCopyPossible(audioCodec);
    }

    public static final String REMUX_DONE_NOTE =
        "Stream copy remux: video and audio were copied without "
        + "re-encoding, so quality is unchanged.";
    public static final String REMUX_FALLBACK_NOTE =
        "Stream copy was not possible for this file, so it was "
        + "re-encoded instead.";

    // ---- Step 09 Video Codec pure logic ----
    // Codec codes everywhere: 0 H.264, 1 H.265, 2 AV1.
    public static String codecTargetMime(int codecCode) {
        return codecCode == 2 ? "video/av01"
            : codecCode == 1 ? "video/hevc" : "video/avc";
    }
    public static String codecTargetName(int codecCode) {
        return codecCode == 2 ? "AV1"
            : codecCode == 1 ? "H.265" : "H.264";
    }
    public static String codecChoiceTitle(int codecCode) {
        return codecCode == 2 ? "Smallest · AV1"
            : codecCode == 1 ? "Smaller · H.265"
            : "Compatible · H.264";
    }
    /** AV1 hardware-only, H.265 only with a real encoder. */
    public static boolean codecChoiceAvailable(int codecCode,
            boolean phoneH265, boolean phoneAv1Hardware) {
        if (codecCode == 2) return phoneAv1Hardware;
        if (codecCode == 1) return phoneH265;
        return true;
    }
    public static String codecChoiceSub(int codecCode,
            boolean available) {
        if (!available) {
            return codecCode == 2
                ? "Not on this phone: no hardware AV1 encoder. "
                    + "Software AV1 is never offered, it would "
                    + "be very slow and hot."
                : "Not on this phone: no H.265 encoder, so "
                    + "this choice cannot be made honestly.";
        }
        return codecCode == 2
            ? "Smallest file at the same quality. Newer phones "
                + "and apps only, and encoding is slower."
            : codecCode == 1
            ? "Smaller file at the same quality. Most newer "
                + "phones play it, some old ones do not."
            : "Plays on almost every phone, TV and app, "
                + "including old ones. Bigger file.";
    }
    public static String codecCompatibilityWarning(int codecCode) {
        return codecCode == 2
            ? "Compatibility: AV1 will not play on many older "
                + "phones, TVs and apps. Choose H.264 if you "
                + "will share it widely."
            : codecCode == 1
            ? "Compatibility: H.265 plays on most newer "
                + "phones, but some older phones, TVs and "
                + "apps cannot play it."
            : "Compatibility: H.264 plays almost everywhere, "
                + "including old phones.";
    }
    /** 10-bit from probed profile (MediaCodecInfo constants
     *  inlined so Logic stays pure): HEVC Main10=2,
     *  Main10HDR10=8192, Main10HDR10Plus=16384, VP9
     *  profile 2/3, AVC High10=110. HDR transfer also
     *  implies 10-bit in practice. */
    public static boolean isTenBitSource(String mime, int profile,
            boolean hdr) {
        if (hdr) return true;
        if (mime == null) return false;
        if ("video/hevc".equals(mime)) {
            return profile == 2 || profile == 8192
                || profile == 16384;
        }
        if ("video/x-vnd.on2.vp9".equals(mime)) {
            return profile == 2 || profile == 3;
        }
        if ("video/avc".equals(mime)) return profile == 110;
        return false;
    }
    public static boolean audioNeedsTranscode(String audioCodec) {
        return audioCodec != null && !audioCopyPossible(audioCodec);
    }
    /**
     * Full remux gate: same codec, original size, Original
     * quality with auto bitrate, audio AAC or absent, and
     * HDR choice matches the source (tone-map needs a
     * re-encode). 10-bit same-codec copy stays 10-bit.
     */
    public static boolean codecRemuxGate(String sourceCodec,
            int codecCode, String audioCodec,
            boolean originalSize, boolean originalQuality,
            boolean sourceHdr, boolean hdrKeep) {
        if (!originalSize || !originalQuality) return false;
        if (!codecTargetMime(codecCode).equals(sourceCodec)) {
            return false;
        }
        if (audioNeedsTranscode(audioCodec)) return false;
        if (sourceHdr && !hdrKeep) return false;
        // H.264 cannot hold HDR/10-bit: never copy-claim it.
        if (codecCode == 0 && sourceHdr) return false;
        return true;
    }
    public static String codecPlanError(long durationMs,
            int codecCode, boolean phoneH265,
            boolean phoneAv1Hardware, int height,
            int sourceShortSide) {
        if (durationMs <= 0) return "This video could not be read.";
        if (!codecChoiceAvailable(codecCode, phoneH265,
                phoneAv1Hardware)) {
            return codecCode == 2
                ? "This phone has no hardware AV1 encoder, "
                    + "so AV1 cannot be made here. Choose "
                    + "H.265 or H.264."
                : "This phone has no H.265 encoder, so "
                    + "H.265 cannot be made here. Choose H.264.";
        }
        if (height > 0 && sourceShortSide > 0
                && height >= sourceShortSide) {
            return "Choose a resolution smaller than the "
                + "original, or keep Original size.";
        }
        return null;
    }
    /** Labelled estimate; remux is about the source size. */
    public static long codecEstimateBytes(boolean remux,
            long sourceBytes, int videoBitrate, int audioBitrate,
            long durationMs, boolean hasAudio) {
        if (remux) return sourceBytes > 0 ? sourceBytes : -1;
        if (videoBitrate <= 0 || durationMs <= 0) return -1;
        long bps = videoBitrate + (hasAudio ? audioBitrate : 0);
        return bps * durationMs / 8000 * 102 / 100;
    }
    public static int codecSuggestedBitrate(int height, int fps,
            int codecCode, String quality) {
        int base = suggestedBitrate(height, fps,
            codecCode == 1, quality);
        if (codecCode == 2) {
            // AV1 about 30% under H.265 (0.65 of H.264)
            // at same quality: 0.45 of the H.264 base.
            base = (int) Math.round(base * 0.45);
        }
        return Math.max(MIN_VIDEO_BITRATE, base);
    }
    /** Plain warnings for the chosen plan, never hidden. */
    public static String codecPlanWarning(int codecCode,
            boolean remux, boolean sourceHdr, boolean hdrKeep,
            boolean tenBit, String audioCodec,
            int audioTracks, int subtitleTracks) {
        StringBuilder sb = new StringBuilder();
        sb.append(codecCompatibilityWarning(codecCode));
        if (remux) {
            sb.append(" Copy, no quality loss: video and "
                + "audio are copied without re-encoding, "
                + "so this is fast and identical quality.");
        } else if (audioNeedsTranscode(audioCodec)) {
            sb.append(" Sound is ").append(audioCodecLabel(audioCodec))
                .append(", which MP4 cannot copy here, so "
                    + "sound will be converted to AAC.");
        }
        if (sourceHdr && !remux) {
            sb.append(hdrKeep && codecCode != 0
                ? " HDR will be kept when this phone can "
                    + "edit HDR; if it cannot, the result "
                    + "note will say so."
                : " HDR will be tone-mapped to standard "
                    + "colour (SDR), so colours stay right "
                    + "on normal screens.");
        }
        if (tenBit && codecCode == 0 && !remux) {
            sb.append(" This is a 10-bit video; H.264 output "
                + "is 8-bit, so fine colour steps can be "
                + "lost. H.265 keeps 10-bit better.");
        } else if (tenBit && !remux) {
            sb.append(" 10-bit colour is kept as far as "
                + "this phone encoder allows.");
        }
        if (audioTracks > 1 || subtitleTracks > 0) {
            sb.append(" Extra audio or subtitle tracks are "
                + "not kept; the main video and first sound "
                + "track are used.");
        }
        return sb.toString();
    }

    /**
     * Result note naming exactly what a safer fallback changed,
     * so a codec, size, fps or mute change is never silent.
     */
    public static String fallbackChangeNote(boolean chosenH265,
                                            boolean actualH265,
                                            int chosenW, int chosenH,
                                            int actualW, int actualH,
                                            boolean chosenMute,
                                            boolean actualMute,
                                            int chosenFps,
                                            int actualFps) {
        StringBuilder sb = new StringBuilder();
        if (chosenH265 != actualH265) {
            sb.append("codec ").append(chosenH265 ? "H.265" : "H.264")
                .append(" to ").append(actualH265 ? "H.265" : "H.264");
        }
        if (actualW > 0 && actualH > 0
                && (actualW != chosenW || actualH != chosenH)) {
            if (sb.length() > 0) sb.append(", ");
            sb.append("size ").append(chosenW).append('x')
                .append(chosenH).append(" to ").append(actualW)
                .append('x').append(actualH);
        }
        if (chosenMute != actualMute) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(actualMute ? "audio removed for safety"
                                 : "audio kept");
        }
        if (actualFps > 0 && actualFps != chosenFps) {
            if (sb.length() > 0) sb.append(", ");
            sb.append("framerate to ").append(actualFps).append("fps");
        }
        if (sb.length() == 0) {
            return "Finished with safer encoder settings. ";
        }
        return "Finished with safer encoder settings. Changed: "
            + sb + ". ";
    }

    /** Full fallback note: audio, volume and effects included,
     *  so no silent mutation (D-15). */
    public static String fallbackChangeNoteFull(boolean chosenH265,
            boolean actualH265, int chosenW, int chosenH,
            int actualW, int actualH, boolean chosenMute,
            boolean actualMute, int chosenFps, int actualFps,
            int chosenAudioKbps, int actualAudioKbps,
            int chosenVolume, int actualVolume,
            boolean effectsCleared) {
        String base = fallbackChangeNote(chosenH265, actualH265,
            chosenW, chosenH, actualW, actualH, chosenMute,
            actualMute, chosenFps, actualFps);
        StringBuilder extra = new StringBuilder();
        if (!actualMute && chosenAudioKbps > 0 && actualAudioKbps > 0
                && chosenAudioKbps != actualAudioKbps) {
            extra.append("audio ").append(chosenAudioKbps)
                .append("k to ").append(actualAudioKbps).append("k");
        }
        if (chosenVolume > 0 && actualVolume > 0
                && chosenVolume != actualVolume) {
            if (extra.length() > 0) extra.append(", ");
            extra.append("volume reset to ").append(actualVolume)
                .append("%");
        }
        if (effectsCleared) {
            if (extra.length() > 0) extra.append(", ");
            extra.append("crop and speed effects cleared");
        }
        if (extra.length() == 0) return base;
        return base + "Also changed: " + extra + ". ";
    }

    /** Free-space precheck: need about 3x the expected output
     *  (tmp + saved copy + headroom) before starting (D-26). */
    public static boolean hasFreeSpace(long freeBytes,
                                       long expectedBytes) {
        if (expectedBytes <= 0) return freeBytes > 0;
        // Overflow-safe: free >= 3*expected, without multiplying.
        return expectedBytes <= freeBytes / 3;
    }

    /** Sanitized legacy display name, no path traversal (D-23). */
    public static String safeDisplayName(String name) {
        String n = name == null ? "video.mp4" : name.trim();
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        while (n.startsWith(".")) n = n.substring(1);
        if (n.isEmpty()) n = "video.mp4";
        if (n.length() > 120) n = n.substring(0, 120);
        return n;
    }

    /** Same scan file via two volumes: name+size+duration (D-43). */
    public static String scanDedupeKey(String name, long sizeBytes,
                                       long durationMs) {
        return scanDedupeKey(null, name, sizeBytes, durationMs);
    }

    /** Dedupe key including folder when known, so two different
     *  videos sharing name+size+duration are not merged (F-8). */
    public static String scanDedupeKey(String relativePath,
                                       String name, long sizeBytes,
                                       long durationMs) {
        String path = relativePath == null ? ""
            : relativePath.toLowerCase(Locale.US);
        return path + "|" + (name == null ? ""
            : name.toLowerCase(Locale.US))
            + "|" + sizeBytes + "|" + durationMs;
    }

    // ---- Files sort, type filter, selection ----

    public static final String[] HISTORY_SORTS =
        {"Newest", "Oldest", "Biggest", "Most saved"};
    public static final String[] HISTORY_TYPES =
        {"Video", "Audio", "Image", "GIF"};

    /** Output type from the real file extension. */
    public static String historyType(String title) {
        String name = title == null ? "" : title.toLowerCase(Locale.US);
        if (name.endsWith(".gif")) return "GIF";
        if (name.endsWith(".m4a") || name.endsWith(".mp3")
                || name.endsWith(".aac") || name.endsWith(".wav")
                || name.endsWith(".ogg") || name.endsWith(".opus")
                || name.endsWith(".flac")) return "Audio";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")
                || name.endsWith(".png") || name.endsWith(".webp")
                || name.endsWith(".heic") || name.endsWith(".heif")
                || name.endsWith(".avif") || name.endsWith(".bmp")) {
            return "Image";
        }
        return "Video";
    }

    public static boolean historyTypeMatches(String title,
                                             String typeFilter) {
        return typeFilter == null || "All types".equals(typeFilter)
            || historyType(title).equals(typeFilter);
    }

    /**
     * Files media tab match. Extension is the truth; the tool name
     * only rescues older entries whose saved title lost its
     * extension, so Audio/GIF/Image never leak into Video.
     */
    public static boolean filesMediaMatches(String title, String tool,
                                            String typeFilter) {
        String filter = typeFilter == null ? "Video" : typeFilter;
        String type = historyType(title);
        String name = title == null ? "" : title.toLowerCase(Locale.US);
        boolean knownExtension = !"Video".equals(type)
            || name.endsWith(".mp4") || name.endsWith(".mov")
            || name.endsWith(".mkv") || name.endsWith(".webm")
            || name.endsWith(".avi") || name.endsWith(".3gp");
        if (!knownExtension && tool != null) {
            if (isAudioToolLabel(tool)) type = "Audio";
            else if ("GIF".equals(tool)
                    || "To GIF".equals(tool)) type = "GIF";
            else if ("Compress Image".equals(tool)
                    || "Resize Image".equals(tool)
                    || "Convert Image".equals(tool)) {
                type = "Image";
            }
        }
        return type.equals(filter);
    }

    public static String filesCompressLabel(String typeFilter) {
        if ("Audio".equals(typeFilter)) return "Compress audio";
        if ("Image".equals(typeFilter)) return "Compress image";
        if ("GIF".equals(typeFilter)) return "Compress GIF";
        return "Compress video";
    }

    /**
     * Comparator for Files sorting. Biggest means biggest output,
     * Most saved means largest input minus output.
     */
    /** Cycle Output sort left/right (finger swipe on Sort row):
     *  direction +1 next, -1 previous, wraps at both ends.
     *  Unknown current value falls back to Newest. */
    public static String cycleHistorySort(String current,
                                          int direction) {
        int idx = 0;
        for (int i = 0; i < HISTORY_SORTS.length; i++) {
            if (HISTORY_SORTS[i].equals(current)) { idx = i; break; }
        }
        int next = (idx + (direction < 0 ? -1 : 1)
            + HISTORY_SORTS.length) % HISTORY_SORTS.length;
        return HISTORY_SORTS[next];
    }

    public static int historySortCompare(String sort,
                                         long aTime, long aIn,
                                         long aOut,
                                         long bTime, long bIn,
                                         long bOut) {
        if ("Oldest".equals(sort)) return Long.compare(aTime, bTime);
        if ("Biggest".equals(sort)) return Long.compare(bOut, aOut);
        if ("Most saved".equals(sort)) {
            return Long.compare(Math.max(0, bIn - bOut),
                Math.max(0, aIn - aOut));
        }
        return Long.compare(bTime, aTime);
    }

    /** Share mime for a selection: one type, or mixed wildcard. */
    public static String selectionShareMime(java.util.List<String> titles) {
        String type = null;
        if (titles != null) {
            for (String title : titles) {
                String t = historyType(title);
                if (type == null) type = t;
                else if (!type.equals(t)) return "*/*";
            }
        }
        if ("GIF".equals(type)) return "image/gif";
        if ("Audio".equals(type)) return "audio/mp4";
        if ("Image".equals(type)) {
            // Step 24: real mime per extension; mixed
            // image formats share as image/*, never a
            // JPEG label on a PNG/WebP/AVIF file.
            String mime = null;
            if (titles != null) {
                for (String title : titles) {
                    String t = title == null ? ""
                        : title.toLowerCase(
                            java.util.Locale.US);
                    String m = t.endsWith(".png")
                            ? "image/png"
                        : t.endsWith(".webp") ? "image/webp"
                        : t.endsWith(".avif") ? "image/avif"
                        : "image/jpeg";
                    if (mime == null) mime = m;
                    else if (!mime.equals(m)) {
                        return "image/*";
                    }
                }
            }
            return mime == null ? "image/*" : mime;
        }
        return "video/mp4";
    }

    // ---- Smart Scan tiers, sort, selection ----

    public static final String[] SCAN_TIERS =
        {"All sizes", "Over 500 MB", "100 to 500 MB",
         "25 to 100 MB", "Under 25 MB"};
    public static final String[] SCAN_SORTS =
        {"Biggest", "Smallest", "Longest", "Name"};

    public static String scanTier(long sizeBytes) {
        if (sizeBytes > 500_000_000L) return "Over 500 MB";
        if (sizeBytes >= 100_000_000L) return "100 to 500 MB";
        if (sizeBytes >= 25_000_000L) return "25 to 100 MB";
        return "Under 25 MB";
    }

    public static boolean scanTierMatches(long sizeBytes, String tier) {
        return tier == null || "All sizes".equals(tier)
            || scanTier(sizeBytes).equals(tier);
    }

    public static int scanSortCompare(String sort,
                                      long aSize, long aDuration,
                                      String aName,
                                      long bSize, long bDuration,
                                      String bName) {
        if ("Smallest".equals(sort)) return Long.compare(aSize, bSize);
        if ("Longest".equals(sort)) {
            return Long.compare(bDuration, aDuration);
        }
        if ("Name".equals(sort)) {
            String x = aName == null ? "" : aName;
            String y = bName == null ? "" : bName;
            return x.compareToIgnoreCase(y);
        }
        return Long.compare(bSize, aSize);
    }

    // ---- Step 04 Smart Scan filters / estimate / duplicates ----

    /** Filter chips; sorts above stay exactly as they were. */
    public static final String[] SCAN_FILTERS =
        {"All", "Biggest", "Old", "Long", "High bitrate",
         "Duplicates"};
    public static final long SCAN_BIG_BYTES = 100_000_000L;
    public static final long SCAN_OLD_MS = 180L * 24 * 3600 * 1000;
    public static final long SCAN_LONG_MS = 600_000L;

    /** Real average container bitrate, 0 when unknown. */
    public static long scanBitrateBps(long sizeBytes,
                                      long durationMs) {
        if (sizeBytes <= 0 || durationMs < 1000) return 0;
        return sizeBytes * 8L * 1000L / durationMs;
    }

    /** High for its resolution: real bitrate well above the
     *  Balanced target for that short side (30fps assumed,
     *  H.264 baseline). Unknown size/duration/resolution is
     *  never guessed into the filter. */
    public static boolean scanHighBitrate(long sizeBytes,
            long durationMs, int width, int height) {
        long bps = scanBitrateBps(sizeBytes, durationMs);
        int side = shortSide(width, height);
        if (bps <= 0 || side <= 0) return false;
        long target = suggestedBitrate(
            effectiveHeight(qualityHeightCap("Balanced"), side),
            30, false, "Balanced") + 128_000L;
        if (bps <= target * 3 / 2) return false;
        long saving = scanSavingBytes(sizeBytes, durationMs,
            width, height, false);
        return saving >= 5_000_000L
            && saving * 10 >= sizeBytes;
    }

    public static boolean scanFilterMatches(String filter,
            long sizeBytes, long durationMs, long dateMs,
            long nowMs, int width, int height,
            boolean duplicateMatch) {
        if (filter == null || "All".equals(filter)) return true;
        if ("Biggest".equals(filter)) {
            return sizeBytes >= SCAN_BIG_BYTES;
        }
        if ("Old".equals(filter)) {
            return dateMs > 0 && nowMs > dateMs
                && nowMs - dateMs >= SCAN_OLD_MS;
        }
        if ("Long".equals(filter)) {
            return durationMs >= SCAN_LONG_MS;
        }
        if ("High bitrate".equals(filter)) {
            return scanHighBitrate(sizeBytes, durationMs,
                width, height);
        }
        if ("Duplicates".equals(filter)) return duplicateMatch;
        return true;
    }

    /** Estimated output at a realistic Balanced target
     *  (1080p cap, H.265 only when the user enabled it,
     *  128 kbps audio). -1 unknown; never above the source,
     *  because a saving claim must stay honest. This is an
     *  estimate, labelled as one everywhere it shows. */
    public static long scanEstimateBytes(long sizeBytes,
            long durationMs, int width, int height,
            boolean h265) {
        if (sizeBytes <= 0 || durationMs < 1000) return -1;
        if (width <= 0 || height <= 0) return -1;
        // Same estimate Batch shows, so Scan and Batch agree.
        long est = batchItemEstimateBytes(sizeBytes, durationMs,
            width, height, 30, false, 0, "Balanced", h265,
            128, false);
        if (est <= 0) return -1;
        return Math.min(sizeBytes, est);
    }

    public static long scanSavingBytes(long sizeBytes,
            long durationMs, int width, int height,
            boolean h265) {
        long est = scanEstimateBytes(sizeBytes, durationMs,
            width, height, h265);
        if (est < 0) return 0;
        return Math.max(0, sizeBytes - est);
    }

    /** Duplicate candidates only: same size AND duration.
     *  A candidate is not a match until the partial hash
     *  agrees; the UI shows hash matches only. */
    public static String scanDuplicateKey(long sizeBytes,
                                          long durationMs) {
        if (sizeBytes <= 0 || durationMs <= 0) return null;
        return sizeBytes + "|" + durationMs;
    }

    public static final int SCAN_HASH_CHUNK = 64 * 1024;

    /** Partial-hash sample plan {offset,length} rows: head,
     *  middle and tail. Small files hash whole, once. */
    public static long[][] scanHashPlan(long sizeBytes) {
        if (sizeBytes <= 0) return new long[0][];
        if (sizeBytes <= SCAN_HASH_CHUNK * 3L) {
            return new long[][]{{0, sizeBytes}};
        }
        long mid = sizeBytes / 2 - SCAN_HASH_CHUNK / 2;
        return new long[][]{
            {0, SCAN_HASH_CHUNK},
            {mid, SCAN_HASH_CHUNK},
            {sizeBytes - SCAN_HASH_CHUNK, SCAN_HASH_CHUNK}};
    }

    /** Pages needed for a library, no cap anywhere. */
    public static int scanPageCount(int totalRows) {
        if (totalRows <= 0) return 0;
        return (totalRows + MEDIA_PAGE_SIZE - 1)
            / MEDIA_PAGE_SIZE;
    }

    // ---- Batch per-item estimate and reorder ----

    /**
     * Real per-item estimate from the same plan the job will use:
     * platform target plan, or quality bitrate over real duration.
     * Never a flat percentage of the input.
     */
    public static long batchItemEstimateBytes(long sizeBytes,
                                              long durationMs,
                                              int srcW, int srcH,
                                              int fps,
                                              boolean usePlatform,
                                              long limitBytes,
                                              String quality,
                                              boolean h265,
                                              int audioKbps,
                                              boolean mute) {
        int audioBps = mute ? 0 : Math.max(0, audioKbps) * 1000;
        int side = shortSide(srcW, srcH);
        int effH = effectiveHeight(qualityHeightCap(quality),
            side > 0 ? side : 1080);
        if (usePlatform && limitBytes > 0) {
            TargetPlan plan = planEncode(limitBytes, durationMs,
                audioBps, mute, srcW, srcH, effH,
                fps > 0 ? fps : 30, h265);
            return plan.estimateBytes;
        }
        int bitrate = suggestedBitrate(effH, fps > 0 ? fps : 30,
            h265, quality);
        int[] size = encodeSize(srcW, srcH,
            effH < side ? effH : 0);
        bitrate = clampVideoBitrate(bitrate, size[0], size[1],
            fps > 0 ? fps : 30);
        // Estimate from the effective encode bitrate, even when
        // that is honestly larger than the source.
        return estimateBytes(bitrate, audioBps, durationMs);
    }

    /** Move one list item up or down. Returns the new index. */
    public static <T> int moveInList(java.util.List<T> list,
                                     int index, int delta) {
        if (list == null || index < 0 || index >= list.size()) {
            return index;
        }
        int target = Math.max(0,
            Math.min(list.size() - 1, index + delta));
        if (target != index) {
            T item = list.remove(index);
            list.add(target, item);
        }
        return target;
    }

    /** Batch item still needs work: waiting, queued or failed. */
    public static boolean batchItemNeedsRun(String state) {
        // Queued is already in the queue: re-running it would
        // duplicate the job. Only waiting, failed and cancelled
        // items need a (re)run.
        return state == null || "Waiting".equals(state)
            || "Failed".equals(state)
            || "Cancelled".equals(state);
    }

    // ---- Speed and Resize ----

    public static final float SPEED_MIN = 0.1f;
    public static final float SPEED_MAX = 4f;

    public static float clampSpeed(float speed) {
        if (Float.isNaN(speed) || Float.isInfinite(speed)) return 1f;
        float snapped = Math.round(speed * 20f) / 20f;
        return Math.max(SPEED_MIN, Math.min(SPEED_MAX, snapped));
    }

    public static String speedLabel(float speed) {
        return playerSpeedLabel(clampSpeed(speed));
    }

    // ---- Step 08 Video Speed plan (pure, JVM-tested) ----

    public static float[] videoSpeedPresets() {
        return new float[]{0.25f, 0.5f, 1f, 1.5f, 2f, 4f};
    }

    /** Segments {startMs,endMs,speedMilli}: whole video, or
     *  ramp before=1x / selected part=chosen / after=1x.
     *  Adjacent equal speeds merge; bounds clamp to duration. */
    public static long[][] speedSegments(long durationMs,
            float speed, boolean ramp, long partStartMs,
            long partEndMs) {
        long dur = Math.max(0, durationMs);
        long milli = Math.round(clampSpeed(speed) * 1000f);
        if (!ramp || dur <= 0) {
            return new long[][]{{0, dur, milli}};
        }
        long start = Math.max(0, Math.min(dur, partStartMs));
        long end = Math.max(start, Math.min(dur, partEndMs));
        java.util.List<long[]> out = new java.util.ArrayList<>();
        if (start > 0) out.add(new long[]{0, start, 1000});
        if (end > start) out.add(new long[]{start, end, milli});
        if (end < dur) out.add(new long[]{end, dur, 1000});
        if (out.isEmpty()) out.add(new long[]{0, dur, milli});
        java.util.List<long[]> merged = new java.util.ArrayList<>();
        for (long[] s : out) {
            if (!merged.isEmpty()
                    && merged.get(merged.size() - 1)[2] == s[2]
                    && merged.get(merged.size() - 1)[1] == s[0]) {
                merged.get(merged.size() - 1)[1] = s[1];
            } else {
                merged.add(new long[]{s[0], s[1], s[2]});
            }
        }
        return merged.toArray(new long[0][]);
    }

    public static long speedOutputDurationMs(long[][] segments) {
        if (segments == null) return 0;
        double total = 0;
        for (long[] s : segments) {
            if (s == null || s.length < 3 || s[2] <= 0) continue;
            total += Math.max(0, s[1] - s[0]) * 1000.0 / s[2];
        }
        return Math.round(total);
    }

    public static long speedOutputDurationMs(long durationMs,
            float speed, boolean ramp, long partStartMs,
            long partEndMs) {
        return speedOutputDurationMs(speedSegments(durationMs,
            speed, ramp, partStartMs, partEndMs));
    }

    /** Speed milli at a source time; last segment wins at end. */
    public static long speedMilliAtMs(long[][] segments,
            long timeMs) {
        if (segments == null || segments.length == 0) return 1000;
        for (long[] s : segments) {
            if (timeMs >= s[0] && timeMs < s[1]) return s[2];
        }
        return segments[segments.length - 1][2];
    }

    /** Next segment boundary after timeMs, or -1 when none. */
    public static long speedNextChangeMs(long[][] segments,
            long timeMs) {
        if (segments == null) return -1;
        long next = -1;
        for (long[] s : segments) {
            if (s[0] > timeMs && (next < 0 || s[0] < next)) {
                next = s[0];
            }
        }
        return next;
    }

    /** Clear edge-case message, or null when the plan is real. */
    public static String speedPlanError(long durationMs,
            float speed, boolean ramp, long partStartMs,
            long partEndMs, boolean mute) {
        if (durationMs < 300) {
            return "This clip is too short for a speed change. "
                + "Pick a video at least 0.3 seconds long.";
        }
        float chosen = clampSpeed(speed);
        if (ramp) {
            long start = Math.max(0,
                Math.min(durationMs, partStartMs));
            long end = Math.max(0,
                Math.min(durationMs, partEndMs));
            if (end - start < 200) {
                return "Select a part at least 0.2 seconds "
                    + "long for the speed change.";
            }
            if (chosen == 1f) {
                return "Choose a speed other than 1x for "
                    + "the selected part.";
            }
        } else if (chosen == 1f && !mute) {
            return "Choose a speed other than 1x, or turn "
                + "mute on to save a silent copy.";
        }
        return null;
    }

    /** Unique motion fps after slowing: 240fps at 0.25x still
     *  shows 60 unique frames a second; 30fps at 0.5x shows
     *  15, the rest are repeated frames. 0 when unknown. */
    public static float speedEffectiveMotionFps(int sourceFps,
            float speed) {
        if (sourceFps <= 0) return 0f;
        return sourceFps * clampSpeed(speed);
    }

    public static String speedFpsLine(int sourceFps,
            float speed, boolean ramp) {
        float chosen = clampSpeed(speed);
        String where = ramp ? " in the selected part" : "";
        if (sourceFps <= 0) {
            return chosen < 1f
                ? "Source frame rate is unknown. Below 1x, "
                    + "frames repeat unless the source was "
                    + "shot at high fps" + where + "."
                : "Source frame rate is unknown. Audio "
                    + "pitch stays natural.";
        }
        if (chosen < 1f) {
            float eff = speedEffectiveMotionFps(sourceFps,
                chosen);
            String effText = eff == Math.round(eff)
                ? String.valueOf(Math.round(eff))
                : String.format(java.util.Locale.US,
                    "%.1f", eff);
            return "Source " + sourceFps + " fps. At "
                + speedLabel(chosen) + where
                + " motion is about " + effText
                + " unique fps"
                + (eff >= 24f
                    ? ", so slow motion stays smooth."
                    : ", so frames repeat and motion will "
                        + "look stepped. High-fps source "
                        + "stays smoother.");
        }
        if (chosen > 1f) {
            return "Source " + sourceFps + " fps. At "
                + speedLabel(chosen) + where
                + " frames are dropped to keep the new "
                + "length. Audio pitch stays natural.";
        }
        return "Source " + sourceFps
            + " fps. Speed is unchanged"
            + (ramp ? " outside the selected part." : ".");
    }

    /** Duration with tenths under 10s, never a fake 0:00
     *  for a real short result (Step 08). */
    public static String speedDurationText(long ms) {
        long v = Math.max(0, ms);
        if (v >= 10_000) return formatDuration(v);
        long sec = v / 1000;
        long tenth = (v % 1000 + 50) / 100;
        if (tenth == 10) { sec++; tenth = 0; }
        return "0:" + (sec < 10 ? "0" : "") + sec
            + "." + tenth;
    }

    /** Output fps cap: speeding up must not demand an
     *  absurd frame rate (240fps at 4x). 60 cap, 0 = keep. */
    public static int speedFrameRateCap(int sourceFps,
            float speed) {
        if (sourceFps <= 0) return 0;
        return sourceFps * clampSpeed(speed) > 60f ? 60 : 0;
    }

    public static String speedOutputSuffix(float speed,
            boolean ramp) {
        return (ramp ? "_ramp_" : "_speed_")
            + speedLabel(speed).toLowerCase(
                java.util.Locale.US) + ".mp4";
    }

    // ---- Step 15 Audio Speed plan (pure, JVM-tested) ----

    public static final int PITCH_MIN_SEMITONES = -12;
    public static final int PITCH_MAX_SEMITONES = 12;

    /** Audiobook-friendly presets; extremes stay on the
     *  slider/steppers (0.1x to 4x). */
    public static float[] audioSpeedPresets() {
        return new float[]{0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
    }

    public static int clampPitchSemitones(int semitones) {
        return Math.max(PITCH_MIN_SEMITONES,
            Math.min(PITCH_MAX_SEMITONES, semitones));
    }

    /** Pitch factor for Sonic / preview: 2^(n/12), so
     *  +12 is one octave higher, -12 one octave lower,
     *  0 is exactly natural pitch. */
    public static float pitchFactor(int semitones) {
        return (float) Math.pow(2.0,
            clampPitchSemitones(semitones) / 12.0);
    }

    /** Plain-words pitch value, semitone word kept small. */
    public static String pitchLabel(int semitones) {
        int n = clampPitchSemitones(semitones);
        if (n == 0) return "0 · Original pitch";
        String signed = (n > 0 ? "+" : "") + n;
        if (n == 12) return signed + " · One octave higher";
        if (n == -12) return signed + " · One octave lower";
        return signed + (n > 0 ? " · Higher voice"
            : " · Lower voice");
    }

    public static String pitchHelperLine() {
        return "0 keeps the original voice. + makes the "
            + "voice higher, - makes it lower, in semitone "
            + "steps. Pitch does not change speed or length.";
    }

    /** Clear edge-case message, or null when the plan is
     *  real. Neutral 1x + pitch 0 is a no-op and blocked
     *  (Step 08 honesty), never a silent re-encode. */
    public static String audioSpeedPlanError(
            long durationMs, float speed, int semitones) {
        if (durationMs < 300) {
            return "This clip is too short for a speed "
                + "change. Pick audio at least 0.3 seconds "
                + "long.";
        }
        if (clampSpeed(speed) == 1f
                && clampPitchSemitones(semitones) == 0) {
            return "Choose a speed or pitch different from "
                + "the original.";
        }
        return null;
    }

    /** Honest quality note at extremes; empty in the
     *  comfortable range. Pitch is kept by Sonic, but
     *  time-stretching far still sounds stretched. */
    public static String audioSpeedQualityNote(float speed,
            int semitones) {
        float s = clampSpeed(speed);
        int n = clampPitchSemitones(semitones);
        StringBuilder sb = new StringBuilder();
        if (s <= 0.25f) {
            sb.append("At ").append(speedLabel(s))
                .append(" the file becomes about ")
                .append(Math.round(1f / s))
                .append(" times longer and voice may sound "
                    + "stretched, even though pitch is kept.");
        } else if (s >= 3f) {
            sb.append("At ").append(speedLabel(s))
                .append(" words can blur together. Pitch "
                    + "is kept, but fast speech may be hard "
                    + "to follow.");
        }
        if (Math.abs(n) >= 8) {
            if (sb.length() > 0) sb.append(" ");
            sb.append("Pitch ").append(n > 0 ? "+" : "")
                .append(n)
                .append(" will sound very unnatural.");
        }
        return sb.toString();
    }

    /** Very long audio (audiobook) plain note. */
    public static String audioSpeedLongNote(
            long durationMs, float speed) {
        if (durationMs < 3600_000L) return "";
        return "Long audio is processed as a stream, "
            + "never loaded whole into memory. New length "
            + "about " + formatDuration(
                audioSpeedDurationMs(durationMs, speed))
            + ".";
    }

    /** Output name carries speed and pitch so different
     *  choices are different queue jobs, never duplicates. */
    public static String audioSpeedOutputName(String name,
            float speed, int semitones) {
        String base = name == null ? "audio" : name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = safeDisplayName(base);
        if (base.endsWith(".m4a")) {
            base = base.substring(0, base.length() - 4);
        }
        int n = clampPitchSemitones(semitones);
        return base + "_speed_"
            + speedLabel(speed).toLowerCase(
                java.util.Locale.US)
            + (n == 0 ? "" : "_pitch_"
                + (n > 0 ? "plus" + n : "minus" + (-n)))
            + ".m4a";
    }

    /** Measured output duration must match the speed
     *  maths within encoder/Sonic tail tolerance, else
     *  the job fails honestly instead of saving wrong. */
    public static boolean audioSpeedDurationOk(
            long expectedMs, long measuredMs) {
        if (expectedMs <= 0 || measuredMs <= 0) return false;
        long tolerance = Math.max(1500L, expectedMs / 20L);
        return Math.abs(measuredMs - expectedMs)
            <= tolerance;
    }

    /** Durable queue encoding of speed segments. */
    public static String encodeSpeedSegments(
            long[][] segments) {
        if (segments == null || segments.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (long[] seg : segments) {
            if (sb.length() > 0) sb.append(';');
            sb.append(seg[0]).append(',').append(seg[1])
                .append(',').append(seg[2]);
        }
        return sb.toString();
    }

    public static long[][] decodeSpeedSegments(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            String[] parts = text.split(";");
            long[][] out = new long[parts.length][3];
            for (int i = 0; i < parts.length; i++) {
                String[] v = parts[i].split(",");
                if (v.length != 3) return null;
                for (int j = 0; j < 3; j++) {
                    out[i][j] = Long.parseLong(v[j]);
                }
                if (out[i][2] <= 0) return null;
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    public static long speedEstimateBytes(int videoBps,
            int audioBps, long outputMs, boolean mute) {
        if (outputMs <= 0 || videoBps <= 0) return -1;
        long bps = videoBps + (mute ? 0
            : Math.max(0, audioBps));
        return Math.round(bps / 8.0 * outputMs / 1000.0
            * 1.03);
    }

    /** Exact output size for a percentage resize, never upscale. */
    public static int[] resizePercentSize(int srcW, int srcH,
                                          int percent) {
        int pct = Math.max(5, Math.min(100, percent));
        if (srcW <= 0 || srcH <= 0) return new int[]{0, 0};
        int w = srcW;
        int h = srcH;
        return new int[]{evenDown(w * pct / 100.0),
            evenDown(h * pct / 100.0)};
    }

    /**
     * Custom exact size: even numbers, at least 144 on each side,
     * never larger than the source on either side.
     */
    public static int[] customResizeSize(int srcW, int srcH,
                                         int wantW, int wantH) {
        int maxW = srcW > 0 ? srcW : 3840;
        int maxH = srcH > 0 ? srcH : 2160;
        int w = Math.max(Math.min(144, maxW),
            Math.min(maxW, wantW));
        int h = Math.max(Math.min(144, maxH),
            Math.min(maxH, wantH));
        // Step 10: even exact pixels planned here, so the
        // size shown before encoding is the size requested
        // and later measured. Standard sizes stay standard.
        return new int[]{evenDown(w), evenDown(h)};
    }

    public static String resizeExactLabel(int width, int height) {
        return width + "x" + height;
    }

    /** Honest note when alignment changed the typed size. */
    public static String resizeAlignNote(int wantW, int wantH,
                                         int outW, int outH) {
        if (wantW == outW && wantH == outH) return "";
        return "Even size " + outW + "x" + outH + ".";
    }

    // ---- Step 10 Video Resize plan (pure, JVM-tested) ----
    // Display dimensions are the truth everywhere here:
    // Store.videoInfo already swaps coded W/H for 90/270
    // rotation, and cards, plan, preview and measured verify
    // all speak display pixels. Every planned side is even
    // at plan time (standard sizes stay standard: 1080p is
    // 1920x1080, never 1920x1072), so the exact pixels
    // on the card are the exact pixels requested from
    // Media3 Presentation and later measured on the output.
    public static final int RESIZE_FIT = 0;  // whole frame, canvas shrinks to aspect
    public static final int RESIZE_CROP = 1; // exact canvas, edges cropped
    public static final int RESIZE_PAD = 2;  // exact canvas, bars added

    public static int[] resizePresetHeights() {
        return new int[]{2160, 1440, 1080, 720, 480, 360};
    }

    /** Preset by short side (2160p..360p), never upscale.
     *  {0,0} when the preset is not smaller than source. */
    public static int[] resizePresetSize(int srcW, int srcH,
                                         int preset) {
        if (srcW <= 0 || srcH <= 0 || preset <= 0) {
            return new int[]{0, 0};
        }
        int side = shortSide(srcW, srcH);
        if (preset >= side) return new int[]{0, 0};
        double scale = (double) preset / side;
        return new int[]{evenDown(srcW * scale),
            evenDown(srcH * scale)};
    }

    /** Percent plan on the same aligned truth as presets.
     *  resizePercentSize stays for older callers/tests. */
    public static int[] resizePercentPlanSize(int srcW, int srcH,
                                              int percent) {
        if (srcW <= 0 || srcH <= 0) return new int[]{0, 0};
        int pct = Math.max(5, Math.min(95, percent));
        return new int[]{evenDown(srcW * pct / 100.0),
            evenDown(srcH * pct / 100.0)};
    }

    /** Custom canvas: no upscale on either side, aligned.
     *  FIT shrinks the canvas to the source aspect inside
     *  the typed box; CROP/PAD keep the exact typed canvas. */
    public static int[] resizeCustomPlanSize(int srcW, int srcH,
            int wantW, int wantH, int mode) {
        if (srcW <= 0 || srcH <= 0) return new int[]{0, 0};
        int boxW = Math.max(32, Math.min(srcW, wantW));
        int boxH = Math.max(32, Math.min(srcH, wantH));
        if (mode == RESIZE_FIT) {
            double scale = Math.min((double) boxW / srcW,
                (double) boxH / srcH);
            scale = Math.min(1.0, scale);
            return new int[]{evenDown(srcW * scale),
                evenDown(srcH * scale)};
        }
        return new int[]{evenDown(boxW), evenDown(boxH)};
    }

    /** Aspect-lock partner side from the typed side. */
    public static int resizeLockedSide(int srcW, int srcH,
                                       int typed, boolean typedIsWidth) {
        if (srcW <= 0 || srcH <= 0 || typed <= 0) return 0;
        double v = typedIsWidth
            ? typed * (double) srcH / srcW
            : typed * (double) srcW / srcH;
        return Math.max(32, (int) Math.round(v));
    }

    public static boolean resizeAspectChanged(int srcW, int srcH,
                                              int outW, int outH) {
        if (srcW <= 0 || srcH <= 0 || outW <= 0 || outH <= 0) {
            return false;
        }
        double src = (double) srcW / srcH;
        double out = (double) outW / outH;
        return Math.abs(src - out) / src > 0.02;
    }

    public static String resizeModeName(int mode) {
        return mode == RESIZE_CROP ? "Crop"
            : mode == RESIZE_PAD ? "Pad" : "Fit";
    }

    public static String resizeModeLine(int mode, int srcW,
            int srcH, int outW, int outH) {
        if (!resizeAspectChanged(srcW, srcH, outW, outH)) {
            return "Same shape as the original. No crop, "
                + "no bars, no stretch.";
        }
        if (mode == RESIZE_CROP) {
            return "Crop: fills " + outW + "x" + outH
                + " exactly, edges are cut. No bars.";
        }
        if (mode == RESIZE_PAD) {
            return "Pad: whole video inside " + outW + "x"
                + outH + " with bars. Nothing is cut.";
        }
        return "Fit: whole video, canvas follows the "
            + "original shape at " + outW + "x" + outH + ".";
    }

    /** Frame rect inside the output canvas as fractions
     *  {x,y,w,h} for the live preview. PAD/FIT contain,
     *  CROP covers (offsets go negative, size over 1). */
    public static float[] resizePreviewRect(int srcW, int srcH,
            int outW, int outH, int mode) {
        if (srcW <= 0 || srcH <= 0 || outW <= 0 || outH <= 0) {
            return new float[]{0f, 0f, 1f, 1f};
        }
        double srcAspect = (double) srcW / srcH;
        double outAspect = (double) outW / outH;
        double w, h;
        if (mode == RESIZE_CROP) {
            if (srcAspect > outAspect) {
                h = 1.0; w = srcAspect / outAspect;
            } else {
                w = 1.0; h = outAspect / srcAspect;
            }
        } else {
            if (srcAspect > outAspect) {
                w = 1.0; h = outAspect / srcAspect;
            } else {
                h = 1.0; w = srcAspect / outAspect;
            }
        }
        return new float[]{(float) ((1 - w) / 2),
            (float) ((1 - h) / 2), (float) w, (float) h};
    }

    /** Bitrate scaled by pixel count from the source video
     *  rate, so quality density is kept, never raised above
     *  the source rate for fewer pixels. Unknown source
     *  rate falls back to the suggested table. */
    public static int resizeScaledBitrate(int srcW, int srcH,
            int outW, int outH, int sourceTotalBps,
            int audioBps, int fps, boolean h265) {
        if (outW <= 0 || outH <= 0) return 0;
        int rate = fps > 0 ? fps : 30;
        int sourceVideo = sourceTotalBps > Math.max(0, audioBps)
            ? sourceTotalBps - Math.max(0, audioBps) : 0;
        int scaled;
        if (sourceVideo > 0 && srcW > 0 && srcH > 0) {
            double ratio = ((double) outW * outH)
                / ((double) srcW * srcH);
            scaled = (int) Math.round(sourceVideo
                * Math.min(1.0, ratio));
        } else {
            scaled = suggestedBitrate(shortSide(outW, outH),
                rate, h265, "High");
        }
        return clampVideoBitrate(scaled, outW, outH, rate);
    }

    public static long resizeEstimateBytes(int videoBps,
            int audioBps, long durationMs, boolean hasAudio) {
        if (durationMs <= 0 || videoBps <= 0) return -1;
        long bps = videoBps + (hasAudio
            ? Math.max(0, audioBps) : 0);
        return Math.round(bps / 8.0 * durationMs / 1000.0
            * 1.03);
    }

    /** Clear edge-case message, or null when plan is real. */
    public static String resizePlanError(int srcW, int srcH,
            int outW, int outH, long durationMs) {
        if (srcW <= 0 || srcH <= 0) {
            return "This video size could not be read. "
                + "Pick another video.";
        }
        if (durationMs <= 0) {
            return "This video length could not be read. "
                + "Pick another video.";
        }
        if (outW < 32 || outH < 32) {
            return "That size is too small to encode. "
                + "Choose a larger size.";
        }
        if (outW > srcW || outH > srcH) {
            return "Resize never upscales. The output "
                + "cannot be larger than the original "
                + srcW + "x" + srcH + ".";
        }
        if (outW >= srcW - 15 && outH >= srcH - 15) {
            // Within encoder alignment of the source is
            // not a resize, it is a fake near-original.
            return "Already this size. Choose a size "
                + "smaller than the original first.";
        }
        return null;
    }

    /** Honest note when typed custom was clamped/aligned. */
    public static String resizeCustomNote(int srcW, int srcH,
            int wantW, int wantH, int outW, int outH) {
        StringBuilder sb = new StringBuilder();
        if (wantW > srcW || wantH > srcH) {
            sb.append("No upscale: larger than the "
                + "original was brought down. ");
        }
        String align = resizeAlignNote(
            Math.min(wantW, srcW), Math.min(wantH, srcH),
            outW, outH);
        if (!align.isEmpty()) sb.append(align);
        return sb.toString().trim();
    }

    /** Measured output must equal the stated exact pixels. */
    public static boolean resizeMeasuredExact(int planW,
            int planH, int measuredW, int measuredH) {
        return planW > 0 && planH > 0
            && planW == measuredW && planH == measuredH;
    }

    public static String resizeVerifyError(int planW, int planH,
            int measuredW, int measuredH) {
        if (resizeMeasuredExact(planW, planH,
                measuredW, measuredH)) {
            return null;
        }
        if (measuredW <= 0 || measuredH <= 0) {
            return "The resized file could not be measured, "
                + "so it was not saved. Your original "
                + "file is safe.";
        }
        return "This phone saved " + measuredW + "x"
            + measuredH + " instead of the exact "
            + planW + "x" + planH + ", so it was not "
            + "saved. Try another size. Your original "
            + "file is safe.";
    }

    public static String resizeResultNote(int srcW, int srcH,
            int outW, int outH, int mode, int rotation) {
        StringBuilder sb = new StringBuilder();
        sb.append("Resized from ").append(srcW).append('x')
            .append(srcH).append(" to exact ")
            .append(outW).append('x').append(outH)
            .append(", measured on the saved file. ");
        if (rotation != 0) {
            sb.append("Sizes are display size; the video "
                + "is rotated ").append(rotation)
                .append(" degrees. ");
        }
        if (resizeAspectChanged(srcW, srcH, outW, outH)) {
            sb.append(resizeModeLine(mode, srcW, srcH,
                outW, outH)).append(' ');
        }
        sb.append("Bitrate was scaled to the new pixel "
            + "count. Original is never overwritten.");
        return sb.toString();
    }

    // ---- Share into app ----

    /**
     * Accepted incoming actions: share one, share many, and
     * open-with VIEW, for video, audio and image (Step 28;
     * before, only video was accepted). A missing mime is
     * accepted here and verified by reading the file and its
     * real type, never trusted blindly.
     */
    public static boolean shareActionAccepted(String action,
                                              String mime,
                                              boolean hasData) {
        if (!hasData || action == null) return false;
        if (!"android.intent.action.VIEW".equals(action)
                && !"android.intent.action.SEND".equals(action)
                && !"android.intent.action.SEND_MULTIPLE"
                    .equals(action)) {
            return false;
        }
        return mime == null
            || ToolRegistry.kindFromMime(mime)
                != ToolRegistry.NONE;
    }

    // ---- Splash, theme, touch, back preview, haptics ----

    /** No custom splash delay: system splash, then Home at once. */
    public static final long SPLASH_CUSTOM_DELAY_MS = 0;

    /** Stored theme value Auto is shown as System. */
    public static String themeDisplayLabel(String stored) {
        if ("Light".equals(stored)) return "Light";
        if ("Dark".equals(stored)) return "Dark";
        return "System";
    }

    public static boolean themeIsDark(String stored,
                                      boolean systemDark) {
        if ("Light".equals(stored)) return false;
        if ("Dark".equals(stored)) return true;
        return systemDark;
    }

    public static final int CHIP_TOUCH_HEIGHT_DP = 48;
    public static final int TOGGLE_TOUCH_WIDTH_DP = 60;
    public static final int TOGGLE_TOUCH_HEIGHT_DP = 48;
    public static final int SLIDER_TOUCH_HEIGHT_DP = 48;

    /**
     * Predictive back preview travel in dp. Edge 0 is left,
     * edge 1 is right. Translation only, alpha never changes.
     */
    public static float backPreviewTranslationDp(float progress,
                                                 int swipeEdge) {
        // v1.14.39: no preview transform at all. Scaling /
        // translating the whole content (header, breadcrumb,
        // dock) during the back gesture was the double-text
        // ghost in the owner video.
        return 0f;
    }

    public static float backPreviewScale(float progress) {
        return 1f;
    }

    /** Distinct success and error haptic kinds. */
    public static String hapticKindName(boolean success) {
        return success ? "CONFIRM" : "REJECT";
    }

    /** Slider tick when the value crosses one detent step. */
    public static boolean sliderTickDue(float lastTickValue,
                                        float value, float step) {
        if (step <= 0) return false;
        return Math.abs(value - lastTickValue) >= step;
    }

    // ---- Settings summaries, updates, privacy, about ----

    public static String videoSettingsSummary(boolean h265,
                                              int height, int fps,
                                              int targetRatio) {
        return (h265 ? "H.265" : "H.264") + " · "
            + (height == 0 ? "Original size" : height + "p")
            + " · " + (fps == 0 ? "Original fps" : fps + "fps")
            + " · " + targetRatio + "% target";
    }

    public static String audioSettingsSummary(int audioKbps,
                                              boolean mute,
                                              int volumePercent) {
        if (mute) return audioKbps + "k · Muted by default";
        return audioKbps + "k · Volume " + volumePercent + "%";
    }

    public static String appearanceSummary(String storedTheme,
                                           boolean haptics,
                                           boolean reduceMotion) {
        return themeDisplayLabel(storedTheme) + " theme · Haptics "
            + (haptics ? "on" : "off") + " · Motion "
            + (reduceMotion ? "reduced" : "full");
    }

    /** Default audio aligns with the Medium preset and Extract. */
    public static final int DEFAULT_AUDIO_KBPS = 192;

    public static final String H265_TRADEOFF_NOTE =
        "H.265 makes smaller files at the same quality, but encodes "
        + "slower and some older players cannot play it. H.264 is "
        + "faster and plays almost everywhere.";

    public static String updateIntervalLine(boolean autoCheck) {
        return autoCheck
            ? "Auto check runs on app open and about every 15 "
                + "minutes in the background. Nothing downloads "
                + "without your tap."
            : "Auto check is off. Use Check for updates any time. "
                + "Nothing downloads without your tap.";
    }

    /** Anchored menu placement (v1.14.23): menu opens beside
     *  the button that opened it, below when it fits, above
     *  when below does not, always clamped on screen.
     *  Returns {x, y, below?1:0}. */
    /** v1.14.25: a chosen folder counts as ONE selected
     *  entry, never as every file inside it (owner screenshot
     *  showed 300 selected for four ticked folders). */
    public static int selectionEntryCount(int files, int folders) {
        return Math.max(0, files) + Math.max(0, folders);
    }
    /** Files view choices: 1 Grid, 2 List, 3 Detailed list. */
    public static String filesViewLabel(int view) {
        return view == 1 ? "Grid" : view == 3 ? "Detailed list" : "List";
    }
    public static boolean filesViewIsList(int view) {
        return view == 2 || view == 3;
    }
    /** Split a file name into base + extension (dot kept). */
    public static String[] splitFileName(String name) {
        String n = name == null ? "" : name.trim();
        int dot = n.lastIndexOf('.');
        if (dot <= 0 || dot == n.length() - 1) return new String[]{n, ""};
        return new String[]{n.substring(0, dot), n.substring(dot)};
    }
    /** A rename base must be non-empty and path-safe. */
    public static boolean validRenameBase(String base) {
        if (base == null) return false;
        String b = base.trim();
        return !b.isEmpty() && !b.contains("/") && !b.contains("\\")
            && !b.equals(".") && !b.equals("..");
    }
    /** MediaStore relative path for a move/copy target folder. */
    public static String moveTargetRelPath(String folderPath) {
        String p = normalizeFolderPath(folderPath);
        return p.isEmpty() ? "" : p + "/";
    }
    /** Samsung-style contains line for Details. */
    public static String containsLabel(int files, int folders) {
        StringBuilder sb = new StringBuilder();
        if (files > 0) sb.append(files).append(files == 1 ? " file" : " files");
        if (folders > 0) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(folders).append(folders == 1 ? " folder" : " folders");
        }
        return sb.length() == 0 ? "Nothing" : sb.toString();
    }

    // v1.14.41 compact Samsung menu (owner: 3-dot menu
    // opened far too big, not Samsung style). One size
    // system for every popup menu in the app: small row,
    // small icon, width fitted to the longest name, and
    // the menu scrolls inside itself instead of covering
    // the screen when there are many items.
    public static final int MENU_ROW_DP = 48; // 48dp touch minimum (final audit)
    public static final int MENU_ICON_DP = 19;
    public static final float MENU_TEXT_SP = 14f;
    public static final int MENU_CARD_PAD_DP = 6;
    public static final int MENU_RADIUS_DP = 20;
    public static final int MENU_MIN_WIDTH_DP = 176;
    public static final int MENU_MAX_WIDTH_DP = 228;

    /** Menu width in dp fitted to the longest label. */
    public static int menuWidthDp(int longestTextDp,
            boolean hasIcon, boolean hasCount) {
        int w = Math.max(0, longestTextDp)
            + (hasIcon ? MENU_ICON_DP + 12 : 0)
            + (hasCount ? 30 : 0)
            + 20 + MENU_CARD_PAD_DP * 2;
        return Math.max(MENU_MIN_WIDTH_DP,
            Math.min(MENU_MAX_WIDTH_DP, w));
    }

    /** Tallest a popup menu may grow, in dp: about three
     *  fifths of the screen, then it scrolls inside. */
    public static int menuMaxHeightDp(int screenHeightDp) {
        int cap = Math.max(252, screenHeightDp * 62 / 100);
        return Math.min(cap, Math.max(200,
            screenHeightDp - 24));
    }

    public static int[] menuPlacement(int anchorX, int anchorY,
            int anchorW, int anchorH, int menuW, int menuH,
            int screenW, int screenH, int margin, int gap,
            boolean alignEnd) {
        int x = alignEnd ? anchorX + anchorW - menuW : anchorX;
        x = Math.max(margin,
            Math.min(x, Math.max(margin, screenW - margin - menuW)));
        int belowY = anchorY + anchorH + gap;
        int aboveY = anchorY - gap - menuH;
        boolean below = belowY + menuH <= screenH - margin
            || aboveY < margin;
        int y = below ? belowY : aboveY;
        y = Math.max(margin,
            Math.min(y, Math.max(margin, screenH - margin - menuH)));
        return new int[]{x, y, below ? 1 : 0};
    }


    // ------------------------------------------------ v1.14.32 players
    /** Tools that belong to one media kind, built from the
     *  one ToolRegistry (Step 28) so a player menu can never
     *  miss a tool again. Owner rule: video tools with
     *  video, audio tools with audio, image tools with
     *  image, never a wrong tool. Rows are {toolId, label};
     *  dispatch is by id, never by label text. Image keeps
     *  its two viewer actions (Convert, Compare) after the
     *  registry tools, as before. */
    public static String[][] playerTools(String kind) {
        int flag = ToolRegistry.kindFromWord(kind);
        if (flag == ToolRegistry.NONE) return new String[0][];
        java.util.List<String[]> rows =
            new java.util.ArrayList<>();
        if (flag == ToolRegistry.IMAGE) {
            // Step 31 Image Viewer menu, owner order:
            // Compress, Resize, Convert, Compare. The
            // registry image tool is named "Image" on Home;
            // in the viewer it is the compress action and
            // says so plainly.
            rows.add(new String[]{"image", "Compress"});
            rows.add(new String[]{"resize", "Resize"});
            rows.add(new String[]{"convert", "Convert"});
            rows.add(new String[]{"imageCompare", "Compare"});
            return rows.toArray(new String[0][]);
        }
        for (ToolRegistry.ToolDef d
                : ToolRegistry.fileTools(flag)) {
            rows.add(new String[]{d.id, d.name});
        }
        return rows.toArray(new String[0][]);
    }

    /** Repeat modes: 0 off, 1 all, 2 one. */
    public static int nextRepeatMode(int mode) {
        return mode < 0 || mode > 2 ? 0 : (mode + 1) % 3;
    }

    public static String repeatLabel(int mode) {
        return mode == 1 ? "Repeat all"
            : mode == 2 ? "Repeat one" : "Repeat off";
    }

    /** Next queue index on completion, or -1 to stop. */
    public static int nextQueueIndex(int index, int size,
                                     int repeatMode) {
        if (size <= 0) return -1;
        if (repeatMode == 2) return Math.max(0,
            Math.min(index, size - 1));
        if (index + 1 < size) return index + 1;
        return repeatMode == 1 ? 0 : -1;
    }

/** Shuffle next: a different track whenever one exists.
     *  randomValue is any int (caller passes a real random);
     *  size 1 returns the same track, empty returns -1. */
    public static int shuffleNextIndex(int index, int size,
                                       int randomValue) {
        if (size <= 0) return -1;
        if (size == 1) return 0;
        int cur = Math.max(0, Math.min(index, size - 1));
        int pick = Math.floorMod(randomValue, size - 1);
        return pick < cur ? pick : pick + 1;
    }

    /** Completion/manual next with shuffle taken into account.
     *  Repeat one always wins; shuffle picks another track and
     *  only stops at the end when repeat is off and every track
     *  has played (playedCount covers the whole queue). */
    public static int nextQueueIndex(int index, int size,
            int repeatMode, boolean shuffle, int randomValue,
            int playedCount) {
        if (size <= 0) return -1;
        if (repeatMode == 2) return Math.max(0,
            Math.min(index, size - 1));
        if (!shuffle) return nextQueueIndex(index, size,
            repeatMode);
        if (size == 1) return repeatMode == 1 ? 0 : -1;
        if (repeatMode == 0 && playedCount >= size) return -1;
        return shuffleNextIndex(index, size, randomValue);
    }

    /** Blurred cover backdrop strength: the cover colour shows
     *  softly behind the player while the palette scrim keeps
     *  every label readable, dark and light. */
    public static int audioBackdropAlpha(boolean dark) {
        return dark ? 150 : 96;
    }

    public static int audioScrimAlpha(boolean dark) {
        return dark ? 168 : 196;
    }

    /** v1.14.38 player fit: every fixed row under the cover
     *  (top bar, two-line name, meta, count, seek, controls,
     *  speed row, queue bar, Share/Open bar, paddings and the
     *  system bars) is reserved first; the square cover only
     *  gets what is left. The old fixed 320dp cover made the
     *  whole column taller than the phone, so the bottom
     *  Share/Open bar was cut off at the screen edge. */
    public static final int PLAYER_CHROME_RESERVE_DP = 612;

    public static int playerArtworkDp(int screenWidthDp,
                                      int screenHeightDp,
                                      float fontScale) {
        float scale = fontScale <= 0f ? 1f
            : Math.min(1.6f, Math.max(1f, fontScale));
        int reserve = Math.round(PLAYER_CHROME_RESERVE_DP
            + 90f * (scale - 1f));
        int byWidth = Math.max(0, screenWidthDp - 96);
        int byHeight = Math.max(0, screenHeightDp - reserve);
        int size = Math.min(320, Math.min(byWidth, byHeight));
        // Very short screens scroll the middle column instead
        // (bottom bars stay pinned), so never go microscopic.
        return Math.max(150, size);
    }

    /** Downscale target for the backdrop blur: tiny bitmap,
     *  drawn full screen with filtering, reads as soft blur. */
    public static int blurSampleSize(int width, int height) {
        int longest = Math.max(width, height);
        if (longest <= 32) return Math.max(1, longest);
        return 32;
    }

    /** v1.14.40 owner pics: embedded titles carry double
     *  spaces ("AADAT  Addiction  official") and the
     *  details line repeated a segment ("Audio \u00B7
     *  3:32 \u00B7 3.4 MB \u00B7 Audio \u00B7 date" when
     *  the folder is also called Audio). Display text is
     *  cleaned once here: whitespace collapsed, meta
     *  segments de-duplicated, order kept. */
    public static String cleanDisplayText(String s) {
        if (s == null) return "";
        return s.replaceAll("\\s+", " ").trim();
    }

    public static String cleanTrackMeta(String meta) {
        String m = cleanDisplayText(meta);
        if (m.isEmpty()) return "";
        java.util.List<String> seen =
            new java.util.ArrayList<>();
        StringBuilder out = new StringBuilder();
        for (String part : m.split("\\u00B7")) {
            String seg = cleanDisplayText(part);
            if (seg.isEmpty()) continue;
            String key = seg.toLowerCase(
                java.util.Locale.ROOT);
            if (seen.contains(key)) continue;
            seen.add(key);
            if (out.length() > 0) out.append(" \u00B7 ");
            out.append(seg);
        }
        return out.toString();
    }

    /** Real title/artist from the file when present, honest
     *  file name otherwise. Never invents an artist. */
    public static String trackDisplayTitle(String embeddedTitle,
                                           String fileName) {
        String t = cleanDisplayText(embeddedTitle);
        if (!t.isEmpty() && !"<unknown>".equalsIgnoreCase(t)) {
            return t;
        }
        return cleanDisplayText(fileName);
    }

    public static String trackDisplayMeta(String artist,
                                          String meta) {
        String a = cleanDisplayText(artist);
        String m = cleanTrackMeta(meta);
        if ("<unknown>".equalsIgnoreCase(a)) a = "";
        if (a.isEmpty()) return m;
        return cleanTrackMeta(a + " \u00B7 " + m);
    }

    /** Favourite toggle on the saved key list (real save):
     *  returns the new list, key added once or removed. */
    public static java.util.List<String> toggleFavouriteKey(
            java.util.List<String> keys, String key) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (keys != null) out.addAll(keys);
        if (key == null || key.isEmpty()) return out;
        if (out.contains(key)) out.remove(key);
        else out.add(key);
        return out;
    }

    /** Previous tap: restart when well into the track. */
    public static boolean restartOnPrevious(long positionMs) {
        return positionMs > 3000;
    }

    public static final String PRIVACY_UPDATED =
        "Last updated: 1 January 2027";
    public static final String PRIVACY_URL =
        "https://github.com/ZyroPrimeTools/zyro-compress"
        + "/blob/main/PRIVACY.md";

    public static final String[] CHANGELOG_LINES = {
        "v1.14.86: Compress Video ghost and smooth scrolling fix from your phone video, Clean, Modern and Beautiful with soft and smoothness. The picker is now one clean sheet: the permission sheet closes before Videos and Collections open, so no second layer sits behind and double text while dragging is gone. Videos and Collections scroll softly and smoothly with recycled cells and native fling, the whole library is in one list with no 45 limit, and the footer with Preview and Done always stays visible. The clean design you liked is unchanged, tickmarks stay a white circle with a blue tick, and Cancel stays real. Developer Zayed Ali.",
        "v1.14.85: Compress Video A-Z fix from your full phone video, Clean, Modern and Beautiful with soft and smoothness. Every tickmark is now a white circle with a blue tick, exactly like your screenshot. Ghost and double text while scrolling, picking, switching tabs, moving the slider and opening settings is gone. The big warning box is removed: a small warning shows only in Video when a target size is not possible, and never in Audio. Saving no longer sticks at 99 percent, the complete screen opens as soon as compression finishes, and a failed size opens a proper failure screen with the reason instead of leaving the progress screen stuck. Cancel stays real and the clean design you liked is unchanged. Developer Zayed Ali.",
        "v1.14.84: Compress Video target slider full control, Clean, Modern and Beautiful with soft and smoothness. The thick target bar with its line handle now moves over the full range for every video size, small to many GB, and the MB value, estimate, saving and resolution update live as you drag. Tap the MB value to type your exact size in MB or GB, presets move the slider to their size, and a target that is not possible shows a warning you can tap for the nearest sensible size. The saved file is never bigger than the target you chose. Cancel really stops compression, ghost and double text stay gone, and the clean design you liked is unchanged. Developer Zayed Ali.",
        "v1.14.83: Compress Video design restored to the clean look you liked, Clean, Modern and Beautiful with soft and smoothness. Thumbnail and filename card, Original to Estimated, blue filled tabs and selected options, clean target chips and big measured MB progress with red Cancel are back exactly as approved. Code fixes stay: Cancel really stops compression and deletes the partial file, custom exact target size in MB or GB never exceeded, ghost and double text gone. Developer Zayed Ali.",
        "v1.14.82: Compress Video ghost, Cancel and custom target size fix from real phone testing, Clean, Modern and Beautiful with soft and smoothness. Ghost and double text while scrolling, switching tabs, moving sliders and watching progress is gone, and the design is back to the clean v1.14.78 proportions. Cancel now really stops compression, deletes the partial file and never leaves work running behind. Target Size lets you type your own exact size in MB or GB with a Custom chip, the estimate updates live, and the saved file is never bigger than the size you typed. Developer Zayed Ali.",
        "v1.14.81: Compress Video compact clean design restored from real phone testing, Clean, Modern and Beautiful with soft and smoothness. Target size chips now show the full text like 10 MB GitHub with nothing cut, audio chips fit cleanly, the Volume and Target sliders are slim and soft, and option, tab and preset cards are compact again. The picker selected tab is clearly blue and the estimate card no longer repeats the same detail. Sheet drag, saving, haptic feedback and smoothness all stay. Developer Zayed Ali.",
        "v1.14.80: Compress Video final polish, Clean, Modern and Beautiful with soft and smoothness. The picker sheet now follows your finger down to close and up to grow, saving never sticks at 99 percent, and tabs, presets and chips move softly with haptic feedback. One plan drives the estimate and the compression, an impossible target suggests the nearest sensible size, and a failure shows a proper screen with the reason and Try Again. The gear holds editable target sizes, file name pattern, save folder and haptics. Developer Zayed Ali.",
        "v1.14.79: Compress Video second polish from real phone testing, Clean, Modern and Beautiful with soft and smoothness. Ghost and double text while scrolling, switching tabs, moving the slider and watching progress is gone, and the estimate card is clean and simple with Original, Estimated and the saving. A video already smaller than your target keeps its full quality with no wrong quality warning, the target slider estimate moves smoothly in one direction, and audio controls look properly off when there is no audio. Compression finishes cleanly without endless retries, Cancel works right away even while saving, Done in the picker stays off until a video is picked, and collections never overlap. Developer Zayed Ali.",
        "v1.14.78: Compress Video polish from real phone testing. Ghost and double text while opening the picker, switching tabs and finishing is gone, the empty screen shows a clean + circle, and Done and Preview stay off until a video is picked. Estimates are honest now: quality presets never estimate bigger than your original, and a target size only limits downward, so a small video with a big target stays small. Labels are complete, Advanced Options and Target Size show the MB value, audio controls truly turn off when there is no audio or Remove Audio is on, the preview time is never cut, and the result offers Delete Original Video and Compress Another Video. Developer Zayed Ali.",
        "v1.14.77: Compress Video is now clean and simple inside, like the outside. Pick a video from Videos or Collections, see Original vs Estimated, then Presets, Video and Audio tabs: quality presets and target size chips, encoding, resolution and framerate, remove audio, audio bitrate and volume, all real and the estimate updates live. Exact target sizes are measured and never saved over the limit. Progress shows the real size so far with Cancel, and the result offers Share, Saved, Delete Original and Compress Another. Developer Zayed Ali.",
        "v1.14.76: File Manager back button is always visible beside the folder path. Developer Zayed Ali.",
        "v1.14.75: Final audit polish. Every Pro row on the Pro screen now really opens its tool with its real name, tool icons are one blue family with no orange, pink or green, menu rows and Pro pills have full 48dp touch targets, the logo is back in exactly one place in the Home header, and white text on blue buttons meets contrast. Privacy text now names the crash-report relay and every permission honestly. Developer Zayed Ali.",
        "v1.14.74: Activity next level. Activity now has its own ActivityRepository, one source of truth for running, waiting, failed and finished jobs from every tool, in Running, Waiting, Failed and Done sections with a filter by tool. Live progress and time left (estimate) stay, waiting jobs can be cancelled one by one or all together, the queue can pause after the current job and resume, and failed jobs retry with their exact settings or dismiss. Done shows the real signed saved-space total from measured history, bigger outputs counted honestly and unknown sizes excluded, with Open in the right player, Share, and Clear history that clears records here and in Output Folder while your files stay exactly where they are. A finished file that was deleted or moved is named plainly with Remove from history instead of a blank player. The bell and job notifications open Activity, app-update notices show there too, and waiting jobs restored after a restart stay waiting and paused for your Resume instead of being dumped into Failed or dropped. Hundreds of entries page in with Show more, and filter, paging and scroll stay where you left them. Developer Zayed Ali.",
        "v1.14.73: Presets next level. Presets now has its own PresetStore with a versioned format: your old quality and target size presets are carried over exactly, and every tool with settings now keeps its own presets, grouped by tool with a plain summary of what each one sets. Built-in presets can be restored without overwriting your edits, any preset can be duplicated, edited with clear validation, deleted, or set as the default that a fresh setup starts with, and deleting everything shows an honest empty screen with restore. Export saves all presets to one file you choose, and Import reads it back with a preview first: skip duplicates, replace them, or add them as copies, and a bad or newer file changes nothing. Every setup screen shows its presets with Save current as preset, and tapping a preset fills the real controls in place; changing a control by hand makes it Custom again. Settings and Home open the same Presets screen. Developer Zayed Ali.",
        "v1.14.72: Compare next level. Compare now has its own screen and CompareController with two real players on one shared clock: the same moment plays on both sides, drift is corrected gently and by seek when needed, and a shorter video holds its last frame with an Ended mark instead of looping out of step. Side by side, Wipe and Toggle modes, a large scrub bar with exact time, frame step both ways, restart, swap and loop, and sound from A, B or mute without restarting. Pinch zooms both videos together to the same region with drag to move and double tap to reset, and the info table shows measured size, resolution, bitrate, codec, frame rate, length, audio and HDR for both files, with a plain measured summary of the difference. Image compare gains the same three modes and synced zoom and pan. Compare opens from any video result, from Files with two videos, from the Video Player and from Home, makes no new file, and never changes or deletes your files; if one side cannot play on this phone, the other still plays and the screen says plainly that they are not in sync. Developer Zayed Ali.",
        "v1.14.71: Image next level. Compress, Resize, Convert and Compare now live in one Image screen with its own ImageEngine: a before and after wipe with exact sizes, quality presets and a target size search that never saves over the target and never saves a bigger file in Compress, JPEG, PNG and WebP plus AVIF where the phone can really save it, and a photo details choice to keep details, remove location or remove all details, checked in the saved file. Many images work in one batch, large photos decode memory-safe, transparent and animated images say plainly what will happen, and every result saves to Pictures/ZyroCompress and is complete only after the saved file is read back and measured. The original is never overwritten. Developer Zayed Ali.",
        "v1.14.70: GIF next level. GIF now has its own screen and GifEngine with our own GIF89a encoder: trim on a real filmstrip with draggable handles, a live animated preview with the same timing, colours, loop, speed and caption as the saved file, and Small, Balanced and Sharp presets over frame rate, width and colours. The palette is sampled across the whole clip so colours do not shift mid-GIF, dithering can be Smooth, Ordered or Off, only changed pixels are written so still backgrounds stay small, and per-frame timing adds up to the exact clip length at normal, slow or fast speed. Loop forever, play once or repeat, and add a caption shown at the bottom of every frame. A target size is exact: if the real file is over, it encodes again smaller, and if even the smallest plan is over, nothing is saved and the smallest size is stated plainly. Every GIF saves to Pictures/ZyroCompress, is complete only after the saved file is read back and measured, plays animated in the result and Output Folder, and the original video is never overwritten. Developer Zayed Ali.",
        "v1.14.69: Batch Audio next level. Batch Audio now has its own screen and BatchAudioEngine: pick many videos, see each one with its thumbnail, length, audio track and status, choose one format for all, M4A, MP3, WAV or Opus, the same formats as Video Converter, with a labelled size estimate before you start. AAC sound can Fast copy into M4A without re-encoding, quality unchanged, and an AAC file is never named MP3. A video with no audio track is skipped and explained on its own row while the rest still run, same-named videos save with unique names shown before starting, and duplicate picks are skipped plainly. Pause after this video, Resume, Retry failed and Cancel all work per batch, progress and the measured total saved are shown honestly, even when WAV audio is bigger than the videos. Every file is its own queue job with notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and measured, with Play and Use in another tool on its row and an Output Folder history entry. Closing the app does not lose the batch: done files stay done and the rest can resume. Originals are never overwritten. Developer Zayed Ali.",
        "v1.14.68: Reset Tone next level. Reset Tone now has its own screen and ToneRestoreEngine: ringtone, notification and alarm each show the current tone, the previous tone and the full saved history by name and time, and every tone can be played before you restore it. Every restore asks first, moves the current tone into history so you can undo, and is called restored only after the phone confirms the change. Restore all brings back every type that has a previous tone and counts only confirmed restores. A previous tone whose file was deleted is named plainly and the system default is offered instead of a fake restore, removing a history record never deletes the file, and Android permission is explained before Settings is ever opened. Developer Zayed Ali.",
        "v1.14.67: Ringtone next level. Ringtone now has its own screen and RingtoneEngine: a real waveform with a draggable selection and a suggested 30 seconds, Start, End and Length boxes, and a preview that loops the exact part with the exact fade at tone volume. Choose Ringtone, Notification or Alarm, or Save only, name your tone, and keep the soft fade in and out or turn it off. Set as ringtone from the player starts at that moment on screen, never blind. The previous tone for each type is remembered and can be restored per type, current tones are shown by name, and Android permission is explained before Settings is ever opened; refusing it saves the tone only and says so. The job runs in the queue with notification, saves to Music/ZyroCompress and the tone folder with the right flag, and is complete only after the saved file is verified and the phone confirms the new default; a phone that limits the change is stated plainly, never faked. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.66: Cover next level. Cover now has its own screen and CoverTagEngine: current and new cover side by side, choose a picture and crop it square with drag or sliders and zoom, remove the cover, and edit title, artist, album, year, genre and track. M4A, MP3, Opus and Ogg Vorbis are edited in place inside the file with no audio re-encode, and the saved file is read back to prove the cover and details are really there and the audio is unchanged. Other audio formats offer conversion to M4A or MP3 first in the same job, with the re-encode stated plainly. The job runs in the queue with notification, saves to Music/ZyroCompress, and is complete only after the saved file is verified. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.65: Fade next level. Fade now runs on its own FadeEngine with a real waveform from your file, draggable fade handles and the exact curve drawn over the sound, so what you see is what you hear. Fade in and fade out run 0 to 15 seconds with half-second steps, and three curves in plain words: Linear steady, Exponential gentle then stronger, and Smooth soft at both ends for long fades. Play start and Play end play real preview samples with the exact chosen fade before you save. On a short file the fades are kept inside the file and the real lengths are shown, never silently overlapped, and the screen says how much full-volume middle remains. Fade this part from the player starts the result at that moment with its length stated, processing streams so a long file is never loaded whole, title, artist, album and cover art are carried into the M4A, and the job runs in the queue with notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and measured. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.64: Volume next level. Volume now runs on its own LoudnessEngine that measures your file the broadcast way, integrated loudness in LUFS with K-weighting and gating plus sample peak, before anything changes. The waveform is your real file scaled to the new volume with ceiling lines and a predicted peak meter, so you see clipping before you save. Volume runs 10 to 200 percent with the dB value beside it, presets and fine steppers, and a limiter on by default holds peaks at -1 dB with lookahead and a soft knee, so 200 percent stays clean instead of harsh-clipping; turning it off is your choice and clipping risk is said plainly. Normalize brings any file to one loudness, -14 LUFS for streaming, -16 for podcast or -23 for broadcast, and says plainly what it can reach without the limiter instead of faking the target. A 10-second listen check plays the original and a real adjusted sample at the same moment, silent files are refused plainly, already-clipped files are named and never claimed repaired, and processing streams in 32-bit float so a long audiobook is never loaded whole. Title, artist, album and cover art are carried into the M4A, the job runs in the queue with notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and its loudness measured again. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.63: Compress Audio next level. Compress Audio now runs on its own AudioCompressEngine with three preset cards, Voice mono for speech, Music stereo for everyday quality and Smallest mono for the tiniest file, each with a labelled size estimate and saving before you start. A target size mode lets you type the MB you want and the result is measured and never saved above your target. HE-AAC is used only at very low bitrate and only when this phone encoder truly supports it, with a plain note that some old players may not play it; otherwise AAC-LC is used and said so. The old bitrate chips stay under More control, a 10-second listen check plays the original and a real compressed sample at the same moment so you hear the difference before saving, and many files compress in one batch with already-small files skipped plainly instead of silently re-encoded bigger. A file that is already small says so and offers Share unchanged or Save copy. Title, artist, album and cover art are carried into the M4A, jobs run in the queue with notification, save to Music/ZyroCompress, and complete only after the saved audio is read back and measured smaller than the original. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.62: Audio Speed next level. Audio Speed now runs on its own AudioSpeedEngine with streaming Sonic processing, so even a very long audiobook is never loaded whole into memory. Speed runs from 0.1x to 4x with pitch kept natural, big speed value, audiobook presets, fine slider and steppers, and a real waveform from your file with a playhead you can tap to seek. New voice pitch control from -12 to +12 semitones makes the voice higher or lower without changing speed or length, and preview plays at exactly the chosen speed and pitch so what you hear is what saves. A fresh file starts at neutral 1x and original pitch, and saving an unchanged copy is blocked plainly instead of silently re-encoding. Length before and after, a labelled size estimate and honest warnings at extreme speeds show before you start, free space is checked against the estimate, title, artist, album and cover art are carried into the M4A, and the job runs in the queue with notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and its length measured against the speed maths. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.61: To M4A next level. To M4A now runs on its own AudioConvertEngine and converts audio to M4A, MP3, WAV or Opus from format cards that say plainly when to use each, with a labelled size estimate for the whole batch before you start. Pick many files at once; each file is its own queue job with its own verified output and history entry, and one broken file is named and blocks the batch until you remove it instead of being silently skipped. AAC into M4A can Fast copy without re-encoding, quality unchanged; MP3 is real LAME, WAV is uncompressed with no fake bitrate, and Opus is offered only when your phone truly has an Opus encoder. FLAC, OGG, AMR and WAV files convert too, voice-note sample rates are kept honestly, and title, artist, album and cover art are carried where the format allows, with WAV cover loss said plainly before you start. Free space is checked against the same estimate on the card, jobs run in the queue with notification, save to Music/ZyroCompress, and are complete only after each saved file is read back and measured. Originals are never overwritten. Developer Zayed Ali.",
        "v1.14.60: Audio Merger next level. Audio Merger now runs on its own AudioMergeEngine: every track is decoded and streamed, never held whole in memory, into one M4A at one sample rate and channel count, so MP3, M4A, WAV, FLAC and Opus join without speed or pitch error and a mono first track no longer makes the whole merge mono. Track cards show the real waveform, codec, rate and channels, drag or use the arrows to reorder, and each join can be previewed with the real transition. Joins are clean, a silence gap, or an equal-power crossfade up to 10 seconds that keeps the level steady, shown at its real length when a track is short. Match loudness measures each track first and balances volume with peak-safe gain, shown per track. A broken track is named and blocks the merge instead of being silently skipped. The job runs in the queue with a notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and measured. Originals are never overwritten. Developer Zayed Ali.",
        "v1.14.59: Audio Cutter next level. Audio Cutter now runs on its own AudioCutEngine with a large real waveform decoded from your file, zoom for long audio, draggable handles, a playhead while the selection loops in preview, and Start, End and Length boxes with fine step buttons. Fast copy copies AAC sound into M4A without re-encoding, quality unchanged, and shows the real frame start before you save because a copy can only begin on an audio frame. Exact cut decodes the sound and cuts at the exact samples you set, with an optional 10, 25 or 50 millisecond edge fade that removes clicks; choosing a fade turns Fast copy off plainly instead of pretending. MP3, including variable bitrate, FLAC, Opus and WAV use Exact cut and the screen says why. Add several cuts or split in two and save them in one pass, each verified with its own history entry, free space checked against the estimate, and the result offers Set as ringtone and Fade this cut. Saves to Music/ZyroCompress as M4A, complete only after the saved audio is read back and measured. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.58: Video Converter next level. Video to audio now runs on its own AudioExtractEngine with four real formats on format cards, each showing a labelled size estimate before you start: M4A AAC for phones, WAV uncompressed PCM, Opus when your phone truly has an Opus encoder, and MP3 through the LAME encoder, and an AAC file is never named MP3. When the soundtrack is already AAC, Fast copy copies it without re-encoding and quality is unchanged; otherwise the chosen track is decoded and encoded at your bitrate chips, 96k to 320k, with WAV honestly having no bitrate. The screen shows the real source sound, lets you choose between several audio tracks, draws the real waveform of the chosen soundtrack with trim handles plus exact trim sliders, and a video with no audio says so plainly instead of failing later. File name, title and artist are yours to set, and title and artist are written as real tags in every format. Free space is checked against the same estimate on the card, the job runs in the queue with notification, saves to Music/ZyroCompress, and is complete only after the saved audio is read back and measured, then it opens in the Audio Player with Share, Details and Use in another tool in Output Folder. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.57: Video Resize next level. Resize now runs on its own VideoResizeEngine with visual size cards for 2160p to 360p and 75, 50 and 25 percent, each card showing the exact output pixels and a labelled size estimate before you start. Custom width and height have an aspect lock that stays on by default, and when you change the shape you choose Fit, Crop or Pad with a live frame preview showing exactly what will be cut or where black bars will sit. Sizes are display size, so rotated videos are planned the way you see them, odd sizes are aligned honestly at plan time, and resize never upscales. Bitrate is scaled to the new pixel count so quality density is kept, codec, frame rate and HDR are preserved as closely as your phone allows, and free space is checked. The job runs in the queue with notification, and the result is complete only after the saved MP4 is read back and its measured size matches the exact pixels on the card, with Play, Share, Details and Use in another tool in Output Folder. Image resize stays in the Image tool. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.56: Video Codec next level. Video Codec now runs on its own CodecConvertEngine with a source info card showing the real codec, size, bitrate, resolution, frame rate, HDR and sound, and three large plain choices: Compatible H.264 that plays almost everywhere, Smaller H.265, and Smallest AV1 only when your phone truly has a hardware AV1 encoder, otherwise it says plainly why not instead of faking it. A phone without an H.265 encoder says so honestly too. When codec, size, quality and sound already match, the job is a copy with no quality loss and says so; otherwise it re-encodes with your quality, bitrate and resolution controls, a labelled size estimate and a plain compatibility warning before you start. HDR can be kept or tone-mapped to standard colour, 10-bit sources are named and warned about for H.264, and sound that MP4 cannot copy is converted to AAC and said plainly. Free space is checked, the job runs in the queue with notification, and the result is complete only after the saved MP4 is read back and measured, with Play, Share, Details and Use in another tool in Output Folder. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.55: Video Speed next level. Video Speed now runs on its own high-level engine on the current Media3 speed API with pitch kept natural: whole video from 0.1x to 4x, or only a selected part while the rest stays 1x, with real before, part and after segments kept in sync. Big speed value, presets, fine slider and steppers, preview plays at the chosen speed and part preview loops the selected part, mute toggle mirrors in preview, and length before and after plus a labelled size estimate show before you start. Below 1x the screen says plainly what your source frame rate means: high-fps video stays smooth slow motion, normal fps repeats frames, unknown fps is said unknown. Very short clips and no-audio videos get clear messages, free space is checked against the real estimate, the job runs in the queue with notification, and the result is complete only after the saved MP4 is read back and measured, with Play, Share, Details and Use in another tool in Output Folder. Original is never overwritten. Developer Zayed Ali.",
        "v1.14.54: Video Merger next level. Video Merger now runs on its own high-level engine that reads every clip first: codec, size with rotation, frame rate, HDR and audio. Clips join on a timeline with real thumbnails and duration, drag to reorder or use the arrows, add or remove clips, and preview every join with the real end and start frames. Output size and aspect are your choice, Auto, First clip, 16:9, 9:16, 1:1 or 720p, and every clip fits whole with blurred fill or bars, never cropped. One frame rate and one AAC audio track keep sound in sync, silence is added where a clip has no audio, HDR mixed with standard clips is converted to standard colour and said plainly, and all-HDR keeps HDR. When every clip is truly identical the join is fast with no re-encoding and original quality kept, and the result says plainly when this phone re-encoded instead and why. Total length and a labelled size estimate show before you start, free space is checked, the job runs in the queue with notification, and the result is only complete after the saved MP4 is read back and measured, with Play, Share, Details and Use in another tool. Originals are never overwritten. Developer Zayed Ali.",
        "v1.14.53: Video Cutter next level. Video Cutter now runs on its own high-level engine with two honest modes. Fast copy copies the original stream without re-encoding and shows the real keyframe start before you save, with a clear warning when keyframes are far apart. Exact cut starts at the exact moment you set, tries to re-encode only the cut edge and copy the rest, and the result says plainly which one this phone actually did. The filmstrip zooms in for long videos so a two-hour video stays precise, Start, End and Length boxes take typed times, frame and second step buttons move each handle exactly, and the selection loops in preview. Split in two or add several ranges and save them in one pass, each clip verified and saved to Movies/ZyroCompress with its own history entry. Original size, frame rate, rotation and quality are kept, HDR is kept when this phone can edit HDR, a video with no audio says so, and the original is never overwritten. Developer Zayed Ali.",
        "v1.14.52: Batch next level. Batch now runs on its own BatchEngine with every video kept in a saved state, waiting, running, done, failed or cancelled, written after every change. Kill the app or restart the phone and the batch is still there: done videos stay done with their measured results, the interrupted video honestly waits again, and nothing is redone or lost, even with 50 or more videos. One bad or deleted file fails alone and the rest keep going, duplicates are skipped with a clear count, and the same setting for all can be overridden per video. The top shows total progress, time left as a clear estimate and measured saved space, each row shows its own progress and result with Use in another tool, and Pause after this video, Resume, Retry failed and cancelled, Cancel all and Add more are on the screen and in the notification. A hot phone, low battery when you allow it, or low free space pauses the batch with a clear message instead of failing videos. Originals are never overwritten. Developer Zayed Ali.",
        "v1.14.51: Smart Scan next level. Smart Scan now runs on its own LibraryScanEngine with a paged scan and no item limit, a summary of total video space and possible saving as a clear estimate, and filters for Biggest, Old, Long, High bitrate and possible duplicates confirmed by a real partial hash, beside the Biggest, Smallest, Longest and Name sorts. Rows show thumbnail, resolution, duration, codec, date, folder, size and estimated saving, tapping plays in the Video Player and returns to the same place, and the sticky Compress selected bar sends the ticked videos to Batch. Scan progress can be cancelled, limited access is shown honestly, and nothing is changed or deleted without you asking. Developer Zayed Ali.",
        "v1.14.50: Custom next level. Custom now runs on its own ExactSizeEngine with a large decimal MB and GB number, 1 MB is exactly 1,000,000 bytes and the exact byte count is shown, a live slider, recent sizes and saved size presets from the Presets store. The live line shows expected resolution and quality Good, OK or Poor, a too-small target offers the smallest sensible size, and a video already smaller than the target can be shared unchanged or saved as a copy, with Encode anyway only when you insist and a clear note that it adds no quality. Calibration and bounded measured corrections keep the best result under the target, the saved file is measured and never above it, and it is never padded just to reach the target. Developer Zayed Ali.",
        "v1.14.49: Platform next level. Platform now runs on its own high-level fit engine with one checked table for WhatsApp, WhatsApp Document, Discord, Discord Nitro Basic, Discord Nitro, Email, TikTok, YT Shorts, X, Instagram, Telegram, Telegram Premium and LinkedIn, with size and duration limits, aspect advice, source and checked date, and unverified targets marked honestly. Size and duration are checked before encoding, a too-long video offers Trim to the platform maximum or Split into parts, the encode aims slightly below the limit and is measured and corrected, and PASS or OVER is the measured file only. A video that already fits can be shared unchanged or saved as a copy, the result has a direct Share button, and the original is never overwritten. Developer Zayed Ali.",
        "v1.14.48: Compress Video next level. Compress Video now runs on its own high-level engine with three clear tabs: Quality for best quality, Exact size for a measured promise that the saved file is never above your limit, and For app for platform targets. Quality mode uses VBR and exact mode CBR with a calibration sample and measured correction retries, AV1 appears only when your phone has a hardware AV1 encoder, HDR videos can keep HDR or tone-map to SDR, and difficult files fall back to the software decoder. The estimate now shows size and about how long it will take, a hot phone or low free space is warned before starting, a too-small target offers the smallest sensible size, the sample shows a before and after wipe, and advanced codec, resolution, frame rate, audio and crop options are one tap away. A result is only complete after the saved file is read back and measured, and the original is never overwritten. Developer Zayed Ali.",
        "v1.14.47: Manager, Output Folder and Image Viewer next level. Files now runs on its own media repository engine: the whole library loads page by page with no 4000-file cap, so even 10,000 files show complete, new files appear by themselves, thumbnails are cached on disk for instant reopening, and a fast scroller jumps through long lists while more rows load as you scroll. Delete, Move and Rename of files from other apps now use the Android system permission dialog instead of failing, limited photo access is shown honestly with Allow all, and your selection, tab and scroll place are kept when you return. Every tool picker shows only its own type with size, duration, dimensions and bitrate, and selecting files offers every matching tool including Merger, Batch, Batch Audio, Audio Merger and Compare with all selected files. Output Folder filters cover every tool that writes a file including Batch and image Resize and Convert, each item shows its tool, saved percent and PASS, and Use in another tool opens it in any matching tool. The image viewer menu is Compress, Resize, Convert and Compare with original-quality zoom. Developer Zayed Ali.",
        "v1.14.46: Audio Player next level. Music now plays on its own high-level Media3 ExoPlayer engine with a gapless queue, real shuffle order and repeat off, all and one. The seek bar is a real waveform decoded from your file, the cover colours softly fill the screen, and the queue scrolls smooth even with 500 tracks and can be reordered by dragging. There is a sleep timer for minutes or the end of the track, an Audio info panel with real codec, bitrate, sample rate, channels and size, and Cut from here, Set as ringtone and Fade this part at the exact moment playing. A finished audio result plays in the app with A/B switching against the original at the same position. Broken or unsupported files say plainly why, with tap to try again. Playback still pauses for calls and unplugged headphones and never restarts by itself. Developer Zayed Ali.",
        "v1.14.45: Video Player next level. Videos now play on their own high-level Media3 ExoPlayer engine with accurate seeking, a real thumbnail while you scrub, frame-by-frame step, fit, fill and zoom, brightness on the left and volume on the right with a finger slide, hold for 2x, rotation lock, and resume where you left off. The menu shows every video tool from the one registry, plus Cut from here and GIF from here at the exact moment on screen, audio track and subtitle choice when the file has them, and a Video info panel with real codec, resolution, frame rate, bitrate, size, HDR and tracks, with Make smaller one tap away. A finished result can be played in the app with one tap, and Compare still plays original and result together. Broken or unsupported files say plainly why, with Try again, never a silent black screen. Playback still pauses for calls and unplugged headphones and never restarts by itself. Developer Zayed Ali.",
        "v1.14.44: Shared base and fixes. Every tool now comes from one registry, so player menus show every tool that fits the file, including Custom, Video Merger, Batch Audio, Compare, Audio Merger and To M4A, and sharing or opening an audio file or image into Zyro Compress works with only its matching tools. Playback pauses for calls, other apps and unplugged headphones, and never restarts by itself. One Samsung blue accent everywhere, coral and pink are gone, small white text sits on deep blue for clear reading, bell and gear touch areas are a full 48dp and the Pro badge text is readable. Premium text no longer says Remove ads because the app has no ads, and the update text now says plainly that internet is used for updates and crash reports. Developer Zayed Ali.",
        "v1.14.43: A to Z audit and polish. White mode is now Samsung-style clean and eye-safe: neutral soft page, pure white cards and icon tiles with a clear soft border, deep readable text. Dark mode stays deep navy, softer on the eyes, and sheets and menus are navy again instead of graphite inside a navy app. The pink-orange hero is gone, Pro blue is deeper for clear small text, the toggle is Samsung blue, tool tiles fit narrow phones, audio controls fit a 360dp screen, embedded cover art is decoded sampled so a huge cover cannot jank or run out of memory, seek thumbs move smoothly, filmstrip cells no longer shrink or fade, zoom keeps its ratio when the original image replaces the preview, crash upload cannot run twice at once and a settings reset no longer turns crash reports back on. Dead constants and stale colours were cleaned. Developer Zayed Ali.",
        "v1.14.42: Ghost and double text are gone at the root, everywhere. Screen changes were already instant, but small movements were still alive all over the app: buttons and rows shrank a little under the finger, the dock and selection bar slid, the segment pill slid, the queue and menus slid, the count and tick badge scaled, the viewer stage slid between items, and the Files title changed size on every scroll frame. On the phone each of those painted a second offset copy of the same text, so the title, breadcrumb, segment, dock, queue and menu all read as doubled ghost. Every one of those movements is now removed: press answer is the clipped ripple only, dock, selection bar, segment, queue, menu, sheet, player and viewer all appear and disappear at rest in one clean swap, the Files title never changes size on scroll, the breadcrumb back circle space is always reserved so the path never shifts, and window enter and exit animation is off in the theme itself. Alpha stays 1, one screen in every frame, nothing translucent over anything. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.41: Compact Samsung menu. The 3-dot menu opened far too big, a wide card with tall rows covering most of the screen, not the small Samsung style. Every popup menu in the app now uses one compact size system: 42dp rows, 19dp icons, 14sp names on one line, small card padding and gentle corners, and the width is measured from the longest name so there is no empty right side. It applies to the video and image viewer menu, the audio player menu, the Files menu, Show, Sort by, selection More and the Output Folder choose-tool menu, in dark and light, opening beside its button as before. When there are many items the menu stops at about three fifths of the screen and scrolls inside itself instead of covering the screen. No tick marks, selected is highlight only, and Details, Share, Open, Delete and every tool work exactly as before. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.40: Audio player polish, from the owner screenshots. The black strip under the player is really gone now: the player window lays out with no limits and its navigation bar is painted the exact background colour, white in light and dark in dark to the very bottom, and the main screens and tool fullscreen follow the same rule. The volume slider was a red line and the seek bar was thin and washed out, because every slider shared one coral style; now every slider in the app, player seek and volume, viewer seek, tool sliders and fade, is the same thick rounded Samsung-blue track with a clear filled part and a solid blue thumb with a white ring, and the speaker icon is clean blue with no pink arcs. In light mode the back and menu circles were washed out with no edge; player circles, chips and the queue bar now sit on clean white cards with a real border, the top menu circle is the same size as back, and the speed, heart and volume row is one equal height. The generated artwork is calmer and more premium, the big letter and diagonal lines much fainter behind the music note. Track names no longer show double spaces and the details line no longer repeats a word. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.39: Manager navigation is clean and smooth now, with no double text anywhere. Opening a folder, going back, switching Manager and Output Folder and moving between tabs used to travel the whole page or list a little, and the back gesture scaled the whole screen under your finger, so names, the breadcrumb path and the dock read as doubled ghost text however opaque the movement was. Every navigation is now one clean instant swap like Samsung My Files: the old screen is gone and the new one rests in its place, one screen in every frame, forward and back alike, and the rest of a long list fills in on the next frame instead of popping in late. Menus and sheets, including the audio player menu, open and close in place with no scale ghost. Light mode is no longer washed out: the page sits a step deeper so white cards stand clear, secondary text is darker, and borders, folder dividers, chips and the breadcrumb pill are clearly visible, while dark mode is exactly as it was. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.38: Player screens are clean and fully fitted now. Opening the audio player after the image or video viewer could leave the old screen ghosting over the new one, filmstrip and name showing through with double text, because two full-screen windows could stack and the player window was not forced opaque with no window animation. Only one full-screen player or viewer can exist at a time now, opening one closes the other first, and every full-screen window is opaque, alpha-free and animation-free from its first frame. The bottom Share and Open bar was cut off at the screen edge because the fixed big cover made the whole player taller than the phone: the cover now sizes itself from the real screen height after reserving every row under it, the long name keeps its clean two lines without pushing anything off, the queue and Share and Open bars stay pinned fully above the gesture bar, and on very short screens only the middle scrolls. The black strip at the bottom is gone on the player, the queue and the tool fullscreen alike, white in light and dark in dark to the very bottom. Coverless audio keeps the app artwork from the last version everywhere. Developer Zayed Ali.",
        "v1.14.37: Audio files with no cover of their own now get the app's own premium artwork instead of a plain grey speaker on a pale tile. Every coverless track gets a rich gradient chosen from its name, so the same file always wears the same colours and different files look different, with a soft glow, a glass circle holding a clean music note, a wave of bars seeded by the name and its first letter faint behind. It is the same artwork in the grid, the list, the player with its blurred backdrop, the queue, Output Folder and the picker, and a real embedded cover always wins wherever the file has one. Video and image placeholders join the same family with their own play and picture artwork, so no grey tile is left anywhere, and the duration and name badges stay clear to read on top. Artwork is cached so scrolling stays fast. Developer Zayed Ali.",
        "v1.14.36: The audio player now feels like a proper music player, in our own way. The cover art colours softly fill the whole screen behind the player, blurred and calm, with every name and button still clear to read in dark and light. Under the controls a queue bar shows what plays next: pull it up or tap it and the full list of the visible audio files opens, the playing track is highlighted, tap any track to play it, pull down or tap close to return to the player. Shuffle joins repeat, previous and next, and a heart saves the track to Favourites for real, the same Favourites list Files already uses. When the file itself carries a real song title and artist they are shown, otherwise the honest file name stays. Seek, speed, volume, the top menu with only audio tools and the bottom Share and Open bar stay exactly as they were, and music still never starts by itself after leaving the app. Developer Zayed Ali.",
        "v1.14.35: Nothing is duplicated in the players any more, everything lives in one place. Under a video or image the Share, Open, Delete bar sat at the bottom while the same Share, Open and Delete already lived in the top menu, and the small info button at the top repeated the menu Details. That bottom bar and the info button are gone for video and image alike. Now the top right holds one round menu button, back on the left, and Details, Share, Open, Delete and only that type of tools sit once inside that menu with full names, beside its button. The audio player design is exactly as it was, its bottom Share and Open bar stays, and the black strip under it is gone: its background now runs to the very bottom of the screen, white in light and dark in dark, with no black navigation strip, and the tool fullscreen player is the same. Every other screen was checked at the bottom too and already runs edge to edge. The filmstrip, seek bar and controls stay exactly as they were, the empty space closes clean with no layout jump, and the media gets the room back. Developer Zayed Ali.",
        "v1.14.34: The duplicate tool strip under the player is gone. Under a video or image, and under the audio player, a row of tool buttons sat with cut-off names like Com, Video and Resiz, repeating the same tools that already live in the top menu with their full names. That bottom strip is removed for video, image and audio alike: tools now live only in the top menu, beside its button, with full names like Compress Video, Video Cutter and Resize, and only the tools of that type, video tools for video, image tools for image, audio tools for audio. The audio player gets the same top menu as the viewer, Details, Share, Open and its audio tools. The filmstrip and the Share, Open, Delete bar stay exactly as they were, and the empty space closes clean with no layout jump. Developer Zayed Ali.",
        "v1.14.33: Scrolling works everywhere again. Manager home, the folder list and Output Folder would not move up or down when the list was short, and the last folder sat hidden behind the dock, because the dock clearance sat on the scroll view itself instead of inside the list, so short lists had no scroll range at all while long grids scrolled fine. The clearance now lives inside every list, and Manager and Output Folder lists always carry a real scroll range, so short lists scroll, the big title collapses and the dock hides and shows exactly like long lists. Output Folder gets its missing pieces back: the hamburger menu icon was never actually drawn and showed as an empty slot, and the tool chips with the hamburger now stay fixed above the list instead of scrolling away, with sort inside the menu, the converting row, the empty state and each side keeping its own scroll place. Home, Compress, tool screens and Settings keep the same clearance rule, and the pro players are unchanged. Developer Zayed Ali.",
        "v1.14.32: The players inside Files are now pro level, like Samsung. Audio opens in a full pro player instead of the small sheet: big cover art, name and details, seek bar with times, a big round play button with previous and next through your audio list, speed, repeat off, all or one, and volume with mute. Video plays like Samsung Gallery: tap shows or hides the controls softly, a big centre play and pause, double tap to skip 10 seconds with a clear label, scrubbing shows the exact time in the middle, speed from 0.5x to 2x, mute and rotate, and the controls fade away on their own while playing. Images zoom smoothly on double tap and pinch, swipe and the filmstrip stay. Under every player sit only that type of tools: video gets Platform, Compress Video, Video Cutter, Resize, Video Codec, Video Speed, Video to Audio and GIF; audio gets Compress Audio, Audio Cutter, Audio Speed, Volume, Fade, Ringtone and Cover; image gets Compress Image, Resize, Convert and Compare, all real and opening with that exact file. Name, size and date sit with the media, dark and light both fit clean, and sound still stops when the app leaves the screen and never starts by itself. The picker inside tools keeps its mini preview. Developer Zayed Ali.",
        "v1.14.31: Files Manager audit fixes, soft and smooth like a pro file manager, design exactly the same. Output Folder keeps its own list position again when you switch Manager and Output Folder, the selection header and bar always clear cleanly after Delete, Move, Copy, Rename, Favourites and Compress, and a long-press that does not move can no longer hijack your next scroll. Move and Copy run one at a time on a fixed snapshot with the bar locked, the viewer filmstrip builds only the neighbours around the current file so big libraries stay light, and sharing many files grants every file. The floating header no longer cuts the last breadcrumb name or jumps the list, All off only unticks what is on screen, a ticked folder never double-counts the files inside it, and the double empty gap at the end of the list is gone. Pink accents in Manager and Output Folder are Samsung blue now, Images, Favourites, storage bar, recent placeholders, the empty art, Share and the dock selected tint, other category colours unchanged. Output chips are a real 48 touch with a 40 drawn pill and the Output menu matches the Manager menu. Dead code is removed and long videos seek correctly. Developer Zayed Ali.",
        "v1.14.30: The photo and video grid now runs the full width of the screen, edge to edge like Samsung Gallery. Before, empty space sat on both sides of the grid inside a folder and the cells never reached the screen edges. Now four equal square cells fill the whole width with only a thin gap between them, the first cell touches the left edge and the last touches the right, date headings like Yesterday and 25 Dec sit clean on the left, and a lone cell in a section keeps the same size as every other cell. The Output Folder grid is the same full width. Header and breadcrumb are unchanged. Developer Zayed Ali.",
        "v1.14.29: Files header now behaves the Samsung way on scroll, confirmed against the owner video. The big Files title carries the real free space under it, like 119 GB free, read live from the phone storage. Scroll a folder list and the header becomes floating round pills: a round back button on the left and search plus menu together in one pill on the right, while the breadcrumb path strip stays sticky and clean under them with no double or ghost text. While selecting, scrolling turns the selection header into the same floating pill, All and the count on the left and Cancel on the right, and the real total size of what you picked now sits under the selected count. Nested folder paths still slide sideways in the breadcrumb, drag select, Move, Copy and the Samsung blue selection all work exactly as before. Developer Zayed Ali.",
        "v1.14.28: Files selection now looks like a pro Samsung file manager. Selecting no longer paints the whole row pink; the row stays clean and only the tick circle carries the colour, now Samsung blue instead of pink, and the PRO pill is the same blue so nothing mixes. The selection header is the Samsung way: All circle with All under it on the left, big N selected beside it and plain Cancel text on the right, no pills, and the Files title, PRO and Manager | Output Folder segment hide while you select so the list gets the full screen, with the breadcrumb and All/Sort still showing. The bottom action bar is a thin liquid pill, deep soft grey in dark and white in light, with Compress in the same blue. Count, drag select, Move, Copy, Share, Delete, More and the soft tick animation work exactly as before. Developer Zayed Ali.",
        "v1.14.27: Music never starts by itself again. Before, leaving or closing the app while a video or song was playing could keep the sound going in the background, and reopening the app could restart it on its own. The cause was that nothing paused the players when the app left the screen. Now every sound source in the app, the tool player, fullscreen, the Gallery viewer, Compare and the audio preview, sits in one guard: the moment the app goes to the background or you leave the screen, all playback pauses, and coming back never resumes it by itself, only your play tap does. Closing a viewer or tool releases its player completely, and starting one sound pauses any other, so exactly one sound plays at a time. A Files crash found through the automatic crash reports is also fixed: opening Files could crash the app, and that faulty loop is gone. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.26: Reopening the app is clean from the first frame. Leaving and coming back used to show Home and Compress on top of each other for a moment, double title, double tools and double dock, because the system snapshot of the last screen was drawn over the rebuilt screen and a half-finished slide could freeze in the background and resume over the settled screen. Back on Home now parks the app instead of closing it, so reopening resumes the exact screen you left; the snapshot preview window is off, the splash leaves in the same frame, and every transition animator is cancelled and rested when the app leaves, so tab switch, background return, rotate, theme change and the first open after an update all show exactly one screen, one title and one dock. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.25: Files selection now counts the way Samsung does. A ticked folder counts as one selected item, never as every file inside it, so four ticked folders say 4 selected. The tick is soft and smooth: the pink circle fills and the tick draws itself, the row lights gently, the count changes softly and the bottom bar rises cleanly with no ghost or double text. Hold and drag across files or folders to select many at once in grid and list. The bottom bar now holds Compress, Move, Copy, Share, Delete and More, all equal. Move and Copy open a real Select folder sheet with the folder list, path strip, Create folder where Android allows it, Cancel and Move here or Copy here; files really move or copy, a chosen folder moves the media inside it, and anything Android refuses is said plainly, never a fake success. Details shows total size, the last modified range and what the selection contains in real files and folders. The View menu offers List, Detailed list and Grid, and More gains a real Rename for a file or folder beside Details, Compress and Favourites. Dark and light, dedicated Manager and Output Folder scroll, menus beside their button and the viewer only from Manager and Output Folder all stay. Developer Zayed Ali.",
        "v1.14.24: Settings chips now sit in soft Samsung-style cards. Video and Audio has one smooth rounded card for Default codec, Default resolution, Default framerate and Default audio bitrate, with the heading inside the card. Chips are equal wide pills that fill the whole card width: six resolution and framerate chips on one equal line, five bitrate chips on one equal line, no small circles, no text spilling out and no empty space on the right. The selected chip is a clean ink pill with white text in light mode and a white pill in dark mode. Every chip row in the app follows the same equal pill rule, longer choices still wrap balanced so no chip sits alone underneath, and dark and light are both soft and premium. Features are exactly the same. Developer Zayed Ali.",
        "v1.14.23: Menus now open right beside the button you tapped, like Samsung. The Files three-dot menu opens at the top right under the three dots with Select, View and Settings, instead of rising from the bottom of the screen. The same rule now holds everywhere: the All filter menu opens under All, Sort opens under Sort, the Output Folder menu opens under its button, the selection More menu opens just above the More button in the bottom bar, and the viewer More menu opens under its dots at the top. A menu never leaves the screen, never overlaps itself and closes with an outside tap. Real sheets like the sample preview and preset editor stay sheets. Layout, colours and features are exactly the same. Developer Zayed Ali.",
        "v1.14.22: No more double or ghost text on any screen change. The owner video showed the Files title, Manager and Output Folder, folder rows and the path strip doubled during transitions, because screens slid and faded at the same time. Every transition in the app is now one clean light movement at full opacity: tab switch, Manager and Output Folder, folder in and out, categories, sort and filter menus, search, selection and the dock, with the old screen gone in the same frame and never a faded copy under the new one. The path strip now matches the Samsung style from your screenshots: one full-width round pill ending before the round search and menu buttons, home icon fixed at the left, then Internal storage and every folder after it, the last part in colour, long paths sliding sideways so the last folder rests fully visible, and no count inside the pill. The big Files title shrinks in clean steps without shifting the screen under your finger. Developer Zayed Ali.",
        "v1.14.21: Files now goes inside your real folders, learned from the Samsung file manager video and made our own. Tap a folder and you step inside it, tap the next folder and go deeper, with the full path Home, Internal storage and every folder after it in one strip you can slide sideways; tap any part of the path to jump back there, and Back steps up one folder at a time. The All menu gains Essentials, showing only the folders you actually use like DCIM, Download, Movies, Music, Pictures, Ringtones and ZyroCompress. The three-dot menu holds Select, a real Grid and List view switch for folders and files, and Settings, with nothing extra. Folder rows now show their total size beside the item count, and list view shows every file size too. The big Files title shrinks softly and stays pinned as you scroll, and deep in a long list a small round button appears to jump back to the top. Manager and Output Folder keep their own scroll places, selection with Compress, Share, Open, Delete and More stays, the viewer still opens only from Manager and Output Folder, and the picker inside tools is unchanged. Developer Zayed Ali.",
        "v1.14.20: Output Folder tool chips now scroll only left and right under your finger, in their own dedicated strip. Sliding a finger sideways on the chips moves only the chips, never the list under them, and scrolling the list up or down never moves the chips. The strip rests exactly where you left it when you switch to Manager and back, tap a chip and it selects and rests fully visible, never half cut at the edge, and the row eases to a clean chip start instead of stopping mid-chip. Manager is unchanged, with no old chip strip brought back. Developer Zayed Ali.",
        "v1.14.19: Files is clean, with no old and new mix. The old Recent, Videos, Audio, Images and Folders chip strip inside the lists is removed completely, because the new Files home already opens every list: Downloads, Images, Audio and Videos from the categories card, Folders and Favourites beside them, and Recent from Recent files and See all. Inside a list you now see only the clean new system: the Home breadcrumb with the place name and count, search, the All filter and the Sort menu. Manager and Output Folder keep their own scroll places, selection with Compress, Share, Open, Delete and More stays, and the picker inside tools is unchanged. Nothing else changed. Developer Zayed Ali.",
        "v1.14.18: Files has a new clean home, like the preview you approved. Big Files title with the pink PRO pill, Manager and Output Folder segment, then Downloads, Images, Audio and Videos in one card with round colour icons, Folders and Favourites beside them, a real Internal storage card with used space and percent, and your Recent files with real thumbnails and See all. Folders open as a clean list with a Home breadcrumb, yellow folder icons, date and item count, an All filter and a Sort menu for Name, Date, Size, Type and Duration with a direction arrow that really reorders folders and files. Long-press to select: a count pill and Cancel at the top, pink circle ticks on files and folders, and a dark floating bar with Compress, Share, Open, Delete and More. More opens Details with the real name, size, date, type, path and dimensions or duration, Compress sends videos to video compress (many videos to Batch), audio to Compress Audio and images to image compress, and Favourites saves files in a real Favourites list you can open and remove from. Search and the Recent, Videos, Audio, Images and Folders chips stay in the lists, Manager and Output Folder keep their own scroll places, and the picker inside tools is unchanged. Dark and light both follow the preview colours. Developer Zayed Ali.",
        "v1.14.17: Chip rows sit clean on one line. In Settings, Video and Audio, the resolution chips (Original to 480p) and framerate chips (Original to 12fps) now fit on one equal line each, with no lone chip dropped underneath. Every chip row in Settings and the tool screens follows the same rule: short choices fit one clean line with the text always whole, and longer choices wrap into balanced lines so the last line never holds a single chip alone. Colours, layout and features are exactly the same. Developer Zayed Ali.",
        "v1.14.16: Crash reporting is now fully connected. If the app crashes or a tool fails, the technical report saved on the phone is sent to the developer relay the next time the app opens or internet is available, and old pending reports go too. The same crash is grouped as one report with a count, so problems can be found and fixed faster. The report holds only the tool and screen in use, the last actions, the error type and where in the code it happened, the app version, phone model, Android version and time. Never your videos, photos, audio or file names. No popup ever appears; it is written plainly in Settings, Privacy Policy, with a Crash reports switch to turn it off. Layout, colours and features are exactly the same. Developer Zayed Ali.",
        "v1.14.15: Crash reports now reach the developer automatically so problems get fixed faster. If the app crashes or a tool fails, a technical report is saved on the phone and sent the next time the app opens or internet is available; old pending reports and new ones all go, and the same crash is grouped as one report with a count instead of flooding. The report holds only the tool and screen in use, the last actions, the error type and where in the code it happened, the app version, phone model, Android version and time. Never your videos, photos, audio or file names. No popup ever appears; it is written plainly in Settings, Privacy Policy, with a Crash reports switch to turn it off. Layout, colours and features are exactly the same. Developer Zayed Ali.",
        "v1.14.14: Manager and Output Folder now scroll on their own. The Manager chips (Recent, Videos, Audio, Images, Folders) scroll left and right in their own dedicated row, and the Output Folder tool chips scroll in theirs; moving one row never moves the other. Switch between Manager and Output Folder, or leave Files and come back, and each side rests exactly where you left it: chip row position, list position, and the Manager tab you were on. Nothing is shared or locked together any more. Layout, colours and features are exactly the same. Developer Zayed Ali.",
        "v1.14.13: No name is written twice. Every tool screen now shows its name once, in the top header only; the big repeated title under it is gone, so the video or audio starts straight away. The Compress tab says Compress once at the top and the tools start directly, with no repeated COMPRESS label. The working screen, Fade and Ringtone follow the same one-name rule, and different section labels like SAVED stay. Colours are the previous ones from v1.14.12, and layout and features are exactly the same. Developer Zayed Ali.",
        "v1.14.12: Previous colours are back. The graphite palette from v1.14.11 is removed and the app looks exactly like v1.14.10 again: dark navy background and cards, light cool white page with white cards, pink Pro pill, coral buttons and accents, gradient fills and soft backdrop glow. Selected chips and segments, the slim dock, the slim selection bar with its refined Next button, the same pink Pro on every tab and the Compress tab title from v1.14.10 all stay. Layout and features are exactly the same, only colours changed back. Developer Zayed Ali.",
        "v1.14.11: New premium colours in both themes. Dark mode is now graphite instead of navy: a deep graphite page with layered cards, soft hairline borders and clean light text. Light mode is soft white: a light grey page with white cards and clean dark text. One accent colour everywhere, the Zyro pink from the Pro pill: selected chips and segments, main buttons, switches, sliders and the bottom dock selected tab are all the same pink, and the old coral and orange-red are gone. No gradients and no glow anywhere; cards, dialogs, sheets, Files, Settings and every tool screen follow the same coordinated colours. Layout and features are exactly the same, only colours changed. Developer Zayed Ali.",
        "v1.14.10: Light mode bars are now slim and premium. The bottom dock is a slimmer floating pill with a soft shadow, clear border and an inset selected tint instead of a huge white taskbar, and it matches dark mode. The file selection bar is the same slim pill family: count and total on the left, Clear, and a refined Next button instead of a huge orange blob. The Pro pill is now the same pink on Home, Compress and Files in both themes, no orange-red Pro on Files. Home keeps the Zyro Compress title, the Compress tab now says Compress only because it holds the compress tools, and Files keeps Files. Nothing else changed. Developer Zayed Ali.",
        "v1.14.9: Pictures and video show again everywhere. Output Folder thumbnails for compressed images and videos load their real frames instead of blank dark cells, the Gallery viewer image opens from the original file instead of a black stage, its filmstrip neighbours load, and viewer video shows its frames while it plays instead of a black screen with only the time moving. Thumbnails now fall back to decoding the real file when the phone thumbnailer refuses, the viewer stage loads on its own thread so a busy thumbnail queue can never leave it black, and a fallback icon appears only when a file truly cannot be read. Manager and Output Folder both checked. Developer Zayed Ali.",
        "v1.14.8: Files Manager chips now switch cleanly. Recent, Videos, Audio, Images and Folders change with one soft slide, no ghost, no double screen and no double names: the old list is gone in the same frame, the selected chip is clear at once, and the item count belongs to the chip you tapped. Opening a folder and then tapping another chip no longer leaves that folder filter behind, so Audio and Videos never show a false No matches for a folder you already left; the empty state only appears when that chip is truly empty and it replaces the list instead of sitting over it. Fast repeated chip switching stays smooth and the rest of the grid fills in after the slide. Output Folder chips and the Manager and Output Folder switch use the same clean slide with no faded double screen. Finger swipe no longer switches tabs or segments anywhere: Home, Compress and Files, Manager and Output Folder, All and Folder, Output labels and the Target size and Quality presets tabs now change by tap only, so scrolling or sliding a finger over content can never jump to another tab by accident. Swipe stays only where it is the natural gesture: moving between files in the Gallery viewer, the before and after wipe divider, seek and scrub bars, trim and crop handles, and the Output Sort row. Developer Zayed Ali.",
        "v1.14.7: Gallery viewer is now true full screen and original quality. Select Files is cleaner: the folder name chip under Sort is gone because every tool already opens on its own connected path, folder choice stays in the Folder tab and Back returns to the folder list. The back button is softer and faded and now fits the left edge exactly like the Device button fits the right, same height and centre line, and tool and Settings back arrows match the same faded family in both themes. Image and video in the Files Manager and Output Folder use the whole display with the status and navigation bars hidden like Samsung Gallery, controls floating over the media, and the bars come back when you leave, in portrait and landscape. Images now open from the original file at full resolution instead of a thumbnail, so they stay sharp when you pinch zoom; only a truly huge image is reduced a little so the viewer cannot run out of memory. Video plays the original file with no quality reduction. Compare now fits portrait and landscape video properly: each mini player is centred at the real aspect, tall but bounded for portrait and full width for landscape, with the size pill and Change button in one clean row under it, and the Done before and after wipe uses the same real-aspect frame on both sides instead of a cropped wide box. Switching between All and Folder in Select Files is now one clean soft slide with no ghost or double screen: the white pill slides across, the old list is gone in the same frame, folder rows and grid cells never overlap, and the rest of the list fills in after the slide so fast repeated switching stays smooth. Developer Zayed Ali.",
        "v1.14.6: Image and video open in a full-screen Gallery viewer like Samsung Gallery, only in the Files Manager and Output Folder. Pure black stage, circular back button, dark action pill, filmstrip of neighbouring files with the current one outlined, and a pill action bar with real Share, Open, Use in tool and Delete. Swipe moves between files, tap hides or shows the controls softly, images pinch and double-tap zoom with pan, video autoplays with a time pill, filmstrip scrub and seek bar, mute and rotate. Inside tools and file picking, image and video stay in the mini viewer and mini player, never full screen. No fake buttons. Every tool now opens on its own location: video tools on videos, audio tools on audio, image tools on images, Cover asks audio first then a picture, Compare asks video on both sides, and Ringtone opens on the Folder tab with Ringtones, Notifications and Alarms first while every audio file stays pickable in All. Folder lists put the tool folders first and show the real folder path, and same-name folders from different paths no longer mix. The All and Folder segment is a little slimmer, and switching between All and Folder is soft and smooth with no lag. Developer Zayed Ali.",
        "v1.14.5: Output Folder grid fixed. A single file in a day section no longer stretches across the whole row with a tall cropped thumbnail; every Output cell is now a uniform square like the Manager, thumbnail filling it cleanly, filename one small line at the bottom and the size badge clear above it. Select Files All and Folder are now a premium full-width segment like Manager and Output Folder, selected white pill with dark text, no red underline. Developer Zayed Ali.",
        "v1.14.4: Full A to Z audit and cleanup. Dead code, old icon artwork, unused imports and faltu leftovers removed with no feature, layout or logic change. Player controls and the search clear button now fade softly instead of appearing instantly. Files and Output Folder thumbnails are now gallery clean: the image fills its cell and the filename is one small line on a subtle bottom gradient instead of two bold lines covering the picture, with size and duration badges clear of the name. Developer Zayed Ali.",
        "v1.14.3: Video Converter hero icon is now clean and simple: a white film clapperboard with a play triangle beside a white rounded square with a music note, clear spacing, no clutter. Nothing else changed. Developer Zayed Ali.",
        "v1.14.2: Soft, smooth animation everywhere. Screens, menu, sheets, dock, selection bar, message pill, update banner, chips, toggles and progress now move with one Material 3 motion system, no blink, no ghost, no jump. Reduce motion in Settings turns it all off. Video Converter hero now has a crisp white clapperboard convert icon matching the new tool icons. Files search bar now runs full width edge-to-edge, same as the Manager and Output Folder segment above it. Developer Zayed Ali.",
        "v1.14.1: Light mode fixed. Choosing Light now turns the whole app light at once: white background, dark readable text, light tiles and dock on Home, Compress, Files and Settings. Dark stays the same premium dark, and System follows your phone. Output Folder sort now changes by swiping left or right with your finger on the Sort row in the menu instead of opening a list, and applies at once while the menu stays open. Developer Zayed Ali.",
        "v1.14.0: Every tool icon is now detailed two-tone artwork on a clean slate tile, Home and Compress alike, so each tool is easy to spot. Settings is now clean and simple: plain back arrow, Premium card, accent section headings and simple text rows. Faltu items removed, including the dead Space saved toggle, filename builder, size units and long guides; Video and Audio defaults are one page. Developer Zayed Ali.",
        "v1.13.9: Manager and Output Folder segment now runs full width edge-to-edge in Files, with no empty gaps on the sides, in both themes. The floating dock hides while the keyboard is open and returns when it closes. Output Folder tool chips always rest fully visible beside the menu button, never clipped, and the menu opens a small scrollable card below the button instead of a full sheet, with no tickmark. Selecting files now shows one slim bar in place of the dock, never two big bars stacked. Developer Zayed Ali.",
        "v1.13.8: Files header stays fixed between Manager and Output Folder with no jump; Choose tool sheet has grouped rows with icons, file counts and selected check, plus a separate Sort group. Developer Zayed Ali.",
        "v1.13.7: Material 3 shared-axis soft transition between tabs and segments, sequential fade over the opaque theme background with no ghost or overlap; sheets fade through gently. Output Folder segment tap is reliable and side swipe is easier. Developer Zayed Ali.",
        "v1.13.6: Pages slide softly in the direction you move, swipe works between Home, Compress and Files, Manager and Output Folder, All and Folder, and Output labels; converting files show live in Output Folder with notification progress. Fully opaque, no ghost, white and dark.",
        "v1.13.5: Output Folder matches the clean reference layout with menu, side-scrolling tool chips and centred empty state; Settings is slimmer and premium with a back button and no search.",
        "v1.13.4: Files header is compact and premium so the grid starts high, Finished is now Output Folder with compact tool chips and a centred empty state.",
        "v1.13.3: selection bar now matches the premium floating taskbar with aligned Clear and Next and hides on scroll, full-screen edge-to-edge insets with no bottom strip, and Images permission fixed for full and limited access on Android 14 to 17.",
        "v1.13.2: premium modern Settings with grouped sections, dock auto hide and show on every scroll surface including Files, picker and tool setups, and full two-line tool labels that never clip.",
        "v1.13.1: every screen fits the phone width in one "
            + "straight line, full tool labels, compact equal "
            + "header actions, consistent Files grid columns, "
            + "full All and Folder picker tabs, smaller selection "
            + "badges and a smooth fade between screens.",
        "v1.13.0: every tool picks inside Zyro manager by type "
            + "(video, audio, image), Device option at the top "
            + "for system files, and Back now goes one step at "
            + "a time through folders, selection, settings and "
            + "results. Only Home exits.",
        "v1.12.9: Premium filled duotone colourful icons, clean "
            + "Select Files picker with All and Folder tabs, "
            + "Finished tool chips, icon-only actions and the "
            + "same scroll dock on every main screen.",
        "v1.12.8: Samsung Gallery style dock hides on scroll down and returns on scroll up; Files and picker are a gallery grid with date sections; developer credit is Zayed Ali.",
        "v1.12.7: premium white mode, no taskbar strip, tinted tiles, video-only picker, compact chips and settings, smooth press feedback.",
        "v1.12.6: duplicate and hidden tools cleaned; each tool one home place, Compress keeps only compress shortcuts.",
        "v1.12.5: Files is Zyro own Files manager with Finished segment; Home hero is Video Converter (video to audio).",
        "v1.12.4: Compress starts with compress tools, remaining tools below, floating dock restored with clearance.",
        "v1.12.3: Compress tab is compress-only with real saved stats, Home keeps every tool, every tool checked end to end.",
        "v1.12.2: clean header and flat bottom bar, compact Settings and Files, single-line tool labels, real settings gear.",
        "v1.12.1: cleaner Home and Compress, every tool visible outside in Video, Audio and More, no tool hidden inside another.",
        "v1.12.0: new clean design, file manager, audio and video merger, fade, ringtone, batch convert, cover change, Pro open while testing.",
        "v1.11.9: gallery save fixed, encoded file never lost on save failure, faster simple compress (no needless effects, audio copy when it fits, calibration only on tight limits), duplicate failed jobs removed.",
        "v1.11.8: calibration sample before full encode, CBR target mode, progress reaches 100 only when done, faster encode path.",
        "v1.11.7: first attempt fits better, honest retry time, player play/stop in crop edit, calm Smart Scan, single loading card.",
        "v1.11.6: crop frame full control, drag both ways, pinch or slider to shrink, corner resize, Centre and Reset.",
        "v1.11.5: Compress a video moved into Quick Actions as the first row, same design as Smart Scan and Batch, no orange pill.",
        "v1.11.4: large-video player seek fixed, no jump back to start. Big targets 200, 250, 300 MB and slider to 500 MB.",
        "v1.11.3: wide screen-fit player out of its card, clean setup head, logo only on Home.",
        "v1.11.2: Smart Scan clean spacing, slim selected bar, circular tick. Activity job tap returns to its progress screen.",
        "v1.11.1: Quick Compress clean premium declutter, One-tap frame, no faltu guides, honest sample and warnings.",
        "v1.11.0: clean simple premium screens, straight aligned text and chips, strong target compress down to 5 MB and 1 MB with measured retries.",
        "v1.10.1: confirmed Home design. Quick Actions card with Smart Scan and Batch, Platform Pass header, social platforms below in premium tiles.",
        "v1.10.0: Platform Pass card follows the theme, premium white in light mode and premium dark in dark mode, full names.",
        "v1.9.9: Platform Pass premium card moved to the bottom of Home, rich ink design, full platform names.",
        "v1.9.8: Home Platform Pass premium card with every platform, tap to fit its limit.",
        "v1.9.7: Smart Scan sort chips and video list moved a little up, compact and clean.",
        "v1.9.6: new Audio Tools section with only audio tools. Compress, extract, trim, convert, speed and volume, all real.",
        "v1.9.5: full polish audit, every tool and theme checked, smoother animations, honest errors everywhere.",
        "v1.9.4: honest estimates and PASS, safer updates, back and message fixes.",
        "v1.9.3: same design, smoother everywhere, one Close on info sheets.",
        "v1.9.2: ghost layers removed, estimate never bigger, clean setup.",
        "v1.9.1: Home rebuilt simple, fits above the dock, scrolls freely when needed.",
        "v1.9.0: Cancel, Remove and Back fixed. Every tool checked, clean premium UI.",
        "v1.8.9: Home scroll fixed, full page moves down and up freely.",
        "v1.8.8: deep scroll performance work on every screen.",
        "v1.8.7: smooth premium scroll on every screen, no glitch or stuck feel.",
        "v1.8.6: every screen scrolls freely, nothing stuck or cut.",
        "v1.8.5: Files empty line removed, premium button polished.",
        "v1.8.4: dock floats with no background strip behind it.",
        "v1.8.3: Files Video Audio Image GIF tabs, premium empty state.",
        "v1.8.2: white dock on white theme, dark dock on dark theme.",
        "v1.8.1: white logo on white theme, dark logo on dark theme.",
        "v1.8.0: exact ivory ink coral theme, editorial UI, ink dock.",
        "v1.7.5: clean Files and Smart Scan, never-bigger retry.",
        "v1.6.2: Platform Pass truth, official limits, "
            + "fail-closed signing, encoder capability in Smart Best.",
        "v1.6.1: square-video compress fixed, encoder-aligned "
            + "sizes, fallback truly shrinks, honest estimates.",
        "v1.6.0: Android 7 support, full Smart Scan with no cap, "
            + "queue survives app restart, compatibility audit.",
        "v1.5.3: chip text always inside the pill, no tick marks, "
            + "premium middle chip size, hero icons never cut.",
        "v1.5.2: manual update check always fresh, latest is only "
            + "claimed with fresh proof, Smart Scan selection states.",
        "v1.5.1: slim premium chips, clear section spacing, "
            + "compact Files and General settings.",
        "v1.5.0: every tool fixed against top apps, queue, wipe, "
            + "trim handles, honest sizes and bitrates.",
        "v1.4.0: top audit fixes, 48dp targets, predictive back, "
            + "share into app, Files search.",
        "v1.3.6: back goes one level, readable toggles, equal "
            + "dialog buttons, player icons.",
        "v1.3.5: update feed freshness from both sources.",
        "v1.3.4: Files redesign and safer encoder fallback.",
        "v1.3.3: premium update banner, resume and notifications.",
        "v1.3.0: foundation rework, Smart Best and Quality Guard.",
        "v1.2.0: premium polish from device notes.",
        "v1.1.0: design board rework, Logo A Liquid Glass.",
        "v1.0.0: first release, Platform Pass and tools.",
    };

    public static final String[] LICENSE_LINES = {
        "AndroidX Media3: Apache License 2.0",
        "AndroidX Core and Lifecycle: Apache License 2.0",
        "Guava: Apache License 2.0",
        "AndroidX Annotation, ExifInterface and HeifWriter: Apache License 2.0",
        "Kotlin standard library and coroutines: Apache License 2.0",
        "Concurrent Futures and FailureAccess: Apache License 2.0",
        "Android platform: Apache License 2.0",
        "LAME MP3 encoder library: GNU Lesser General "
            + "Public License v2 (LGPL). Source: "
            + "lame.sourceforge.io. Exact LAME 3.100 "
            + "source and build script are in the app "
            + "repository (native/ and tools/build_lame.sh); "
            + "you may relink the library under the LGPL.",
        "Zyro Compress app code: Developer Zayed Ali",
    };

    // ------------------------------------------------ v1.6.0 ultimate
    /** Rows rendered per Smart Scan page. The scan has no cap;
     *  only card building is paged for large libraries. */
    public static final int SCAN_PAGE_SIZE = 60;

    public static String scanSummaryLine(int count, long totalBytes,
                                         boolean complete) {
        String line = count + (count == 1 ? " video" : " videos")
            + " \u00b7 " + formatBytes(totalBytes) + " total";
        if (!complete) {
            line += " \u00b7 scan incomplete, some storage could "
                + "not be read";
        }
        return line;
    }

    /** Storage route by Android version: scoped MediaStore from
     *  API 29, legacy public folder on Android 7-9. */
    public static boolean useScopedStorage(int sdkInt) {
        return sdkInt >= 29;
    }

    public static boolean needsLegacyWritePermission(int sdkInt) {
        return sdkInt >= 24 && sdkInt <= 28;
    }

    /** Video read permission name by version, null when the
     *  classic storage permission covers it. */
    public static String videoReadPermission(int sdkInt) {
        if (sdkInt >= 33) return "android.permission.READ_MEDIA_VIDEO";
        return "android.permission.READ_EXTERNAL_STORAGE";
    }

    /** Durable queue record: one job as key=value pairs joined by
     *  a unit separator, values escaped, so a queued job survives
     *  process death with its exact settings. Pure and testable. */
    public static String encodeJobRecord(
            java.util.Map<String, String> fields) {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String> e
                : fields.entrySet()) {
            if (sb.length() > 0) sb.append('\u001f');
            sb.append(e.getKey()).append('=')
                .append(escapeField(e.getValue()));
        }
        return sb.toString();
    }

    public static java.util.Map<String, String> decodeJobRecord(
            String record) {
        java.util.Map<String, String> out =
            new java.util.LinkedHashMap<>();
        if (record == null || record.isEmpty()) return out;
        for (String part : record.split("\u001f", -1)) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            out.put(part.substring(0, eq),
                unescapeField(part.substring(eq + 1)));
        }
        return out;
    }

    private static String escapeField(String v) {
        if (v == null) return "";
        return v.replace("\\", "\\\\")
            .replace("\u001f", "\\u001f")
            .replace("\n", "\\n");
    }

    private static String unescapeField(String v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '\\' && i + 1 < v.length()) {
                char n = v.charAt(i + 1);
                if (n == 'n') { sb.append('\n'); i++; continue; }
                if (n == '\\') { sb.append('\\'); i++; continue; }
                if (n == 'u' && i + 5 < v.length()
                        && v.substring(i + 2, i + 6).equals("001f")) {
                    sb.append('\u001f'); i += 5; continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }


    // ------------------------------------------------ artwork
    /** Stable hash of a file name for its own artwork colours:
     *  same file always the same gradient, different files
     *  spread across the palette family. */
    public static int artworkPaletteIndex(String name,
            int paletteCount) {
        if (paletteCount <= 0) return 0;
        int h = 0;
        String n = name == null ? "" : name;
        for (int i = 0; i < n.length(); i++) {
            h = h * 31 + n.charAt(i);
        }
        return Math.floorMod(h, paletteCount);
    }

    /** First real letter/digit of the name, upper case, for
     *  the faint identity letter on generated artwork. */
    public static String artworkLetter(String name) {
        if (name == null) return "";
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                return String.valueOf(
                    Character.toUpperCase(ch));
            }
        }
        return "";
    }

    /** Deterministic wave bar heights (18..100) seeded by the
     *  name, so each coverless audio file has its own wave. */
    public static int[] artworkWaveHeights(String name,
            int count) {
        int[] out = new int[Math.max(0, count)];
        long seed = 1469598103934665603L;
        String n = name == null ? "" : name;
        for (int i = 0; i < n.length(); i++) {
            seed ^= n.charAt(i);
            seed *= 1099511628211L;
        }
        for (int i = 0; i < out.length; i++) {
            seed ^= seed << 13;
            seed ^= seed >>> 7;
            seed ^= seed << 17;
            double wave = 0.5 + 0.5 * Math.sin(
                i * 0.85 + (seed & 0xFF) / 40.0);
            int jitter = (int) Math.floorMod(seed >> 8, 26);
            out[i] = Math.max(18, Math.min(100,
                (int) Math.round(30 + 55 * wave) + jitter - 13));
        }
        return out;
    }

    // ---- Step 07 Video Merger pure plan ----
    public static final int MERGE_CANVAS_AUTO = 0;
    public static final int MERGE_CANVAS_FIRST = 1;
    public static final int MERGE_CANVAS_WIDE = 2;
    public static final int MERGE_CANVAS_TALL = 3;
    public static final int MERGE_CANVAS_SQUARE = 4;
    public static final int MERGE_CANVAS_HD = 5;
    public static final int MERGE_FIT_BARS = 0;
    public static final int MERGE_FIT_BLUR = 1;

    static int evenDim(int v) {
        v = Math.max(2, v);
        return v % 2 == 0 ? v : v - 1;
    }

    /** Output canvas for a merge. dims are display sizes
     *  (rotation already applied). Auto = largest clip area,
     *  long side capped at 3840 for encoder safety. */
    public static int[] mergeCanvasSize(int[][] dims, int choice) {
        switch (choice) {
            case MERGE_CANVAS_WIDE: return new int[]{1920, 1080};
            case MERGE_CANVAS_TALL: return new int[]{1080, 1920};
            case MERGE_CANVAS_SQUARE: return new int[]{1080, 1080};
            case MERGE_CANVAS_HD: return new int[]{1280, 720};
            default: break;
        }
        int bw = 0, bh = 0;
        long best = -1;
        if (dims != null) {
            for (int[] d : dims) {
                if (d == null || d.length < 2
                        || d[0] <= 0 || d[1] <= 0) continue;
                if (choice == MERGE_CANVAS_FIRST) {
                    bw = d[0]; bh = d[1]; break;
                }
                long area = (long) d[0] * d[1];
                if (area > best) { best = area; bw = d[0]; bh = d[1]; }
            }
        }
        if (bw <= 0) return new int[]{1920, 1080};
        int longest = Math.max(bw, bh);
        if (longest > 3840) {
            float s = 3840f / longest;
            bw = Math.round(bw * s); bh = Math.round(bh * s);
        }
        return new int[]{evenDim(bw), evenDim(bh)};
    }

    public static String mergeCanvasLabel(int choice) {
        switch (choice) {
            case MERGE_CANVAS_FIRST: return "First clip";
            case MERGE_CANVAS_WIDE: return "16:9";
            case MERGE_CANVAS_TALL: return "9:16";
            case MERGE_CANVAS_SQUARE: return "1:1";
            case MERGE_CANVAS_HD: return "720p";
            default: return "Auto";
        }
    }

    /** Whole clip fitted inside the canvas, never cropped. */
    public static int[] mergeFitSize(int srcW, int srcH,
                                     int outW, int outH) {
        if (srcW <= 0 || srcH <= 0 || outW <= 0 || outH <= 0) {
            return new int[]{evenDim(outW), evenDim(outH)};
        }
        float s = Math.min((float) outW / srcW,
            (float) outH / srcH);
        return new int[]{evenDim(Math.round(srcW * s)),
            evenDim(Math.round(srcH * s))};
    }

    /** Sharp-frame fractions {x,y} over a blurred fill. */
    public static float[] mergeBlurScale(int srcW, int srcH,
                                         int outW, int outH) {
        if (srcW <= 0 || srcH <= 0 || outW <= 0 || outH <= 0) {
            return new float[]{1f, 1f};
        }
        int[] fit = mergeFitSize(srcW, srcH, outW, outH);
        return new float[]{(float) fit[0] / outW,
            (float) fit[1] / outH};
    }

    /** One output frame rate: highest real clip rate, cap 60. */
    public static int mergeTargetFps(int[] fps) {
        int best = 0;
        if (fps != null) {
            for (int f : fps) if (f > best && f <= 240) best = f;
        }
        if (best <= 0) return 30;
        return Math.min(60, Math.max(1, best));
    }

    /** One output audio rate; 0 when no clip has audio. */
    public static int mergeTargetSampleRate(boolean[] hasAudio) {
        if (hasAudio != null) {
            for (boolean h : hasAudio) if (h) return 48000;
        }
        return 0;
    }

    public static boolean mergeSilenceNeeded(boolean[] hasAudio) {
        boolean any = false, missing = false;
        if (hasAudio != null) {
            for (boolean h : hasAudio) {
                if (h) any = true; else missing = true;
            }
        }
        return any && missing;
    }

    public static long mergeTotalMs(long[] durationsMs) {
        long total = 0;
        if (durationsMs != null) {
            for (long d : durationsMs) if (d > 0) total += d;
        }
        return total;
    }

    /** Join moments in the output, one per boundary. */
    public static long[] mergeJoinPointsMs(long[] durationsMs) {
        if (durationsMs == null || durationsMs.length < 2) {
            return new long[0];
        }
        long[] out = new long[durationsMs.length - 1];
        long at = 0;
        for (int i = 0; i < out.length; i++) {
            at += Math.max(0, durationsMs[i]);
            out[i] = at;
        }
        return out;
    }

    /** Quality-first video bitrate: keep the clips' own
     *  average rate, bounded by a sane bits-per-pixel range
     *  for the chosen canvas. */
    public static int mergeVideoBitrate(long totalInputBytes,
            long totalMs, int outW, int outH, int fps) {
        long avg = (totalInputBytes > 0 && totalMs > 0)
            ? totalInputBytes * 8 * 1000 / totalMs : 0;
        long pixels = (long) Math.max(1, outW) * Math.max(1, outH);
        long floor = pixels * Math.max(1, fps) / 10;   // 0.10 bpp
        long ceil = pixels * Math.max(1, fps) / 2;     // 0.50 bpp
        long pick = avg > 0 ? avg : pixels * Math.max(1, fps) / 5;
        pick = Math.max(floor, Math.min(ceil, pick));
        return (int) Math.max(400_000, Math.min(80_000_000, pick));
    }

    public static long mergeEstimateBytes(int videoBitrate,
            int audioBitrate, long totalMs) {
        if (videoBitrate <= 0 || totalMs <= 0) return -1;
        return (long) (videoBitrate + Math.max(0, audioBitrate))
            * totalMs / 8000;
    }

    /** Fast join (no re-encode) gate. Returns null only when
     *  every clip is truly identical in codec, display size,
     *  fps, rotation, HDR, audio format AND codec config
     *  bytes; otherwise the plain reason it must re-encode. */
    public static String mergeFastJoinBlocker(String[] videoMime,
            int[][] dims, int[] fps, int[] rotation,
            boolean[] hdr, boolean[] hasAudio,
            String[] audioMime, int[] sampleRate, int[] channels,
            boolean codecConfigEqual) {
        if (videoMime == null || videoMime.length < 2) {
            return "Pick at least 2 videos.";
        }
        for (int i = 1; i < videoMime.length; i++) {
            if (videoMime[i] == null
                    || !videoMime[i].equals(videoMime[0])) {
                return "Clips use different video codecs.";
            }
            if (dims == null || dims[i] == null || dims[0] == null
                    || dims[i][0] != dims[0][0]
                    || dims[i][1] != dims[0][1]) {
                return "Clips have different sizes.";
            }
            if (fps == null || fps[i] <= 0 || fps[i] != fps[0]) {
                return "Clips have different frame rates.";
            }
            if (rotation != null && rotation[i] != rotation[0]) {
                return "Clips have different rotation.";
            }
            if (hdr != null && hdr[i] != hdr[0]) {
                return "HDR and standard clips are mixed.";
            }
            boolean a0 = hasAudio != null && hasAudio[0];
            boolean ai = hasAudio != null && hasAudio[i];
            if (a0 != ai) {
                return "Some clips have no audio.";
            }
            if (ai && (audioMime == null || audioMime[i] == null
                    || !audioMime[i].equals(audioMime[0])
                    || sampleRate == null
                    || sampleRate[i] != sampleRate[0]
                    || channels == null
                    || channels[i] != channels[0])) {
                return "Clips have different audio formats.";
            }
        }
        if (!codecConfigEqual) {
            return "Clip codec settings differ inside the files.";
        }
        return null;
    }

    /** Named clip validation; null when the clip can merge. */
    public static String mergeClipError(int index, boolean readable,
            boolean hasVideo, long durationMs) {
        String who = "Clip " + (index + 1);
        if (!readable) return who + " could not be read. Remove it and try again.";
        if (!hasVideo) return who + " has no video track. Remove it and try again.";
        if (durationMs <= 0) return who + " has no length. Remove it and try again.";
        return null;
    }

    /** A restored current job was interrupted by process death:
     *  it goes to failed with honest diagnostics, never silently
     *  re-run (that could duplicate output) and never lost. */
    public static final String INTERRUPTED_JOB_ERROR =
        "Interrupted when the app closed. Nothing was saved. "
        + "Tap Retry to run it again with the same settings.";
}
