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
        public final String restriction;
        public final boolean sizeVerified;
        public Platform(String name, double limitMb) {
            this(name, limitMb, "", true);
        }
        public Platform(String name, double limitMb,
                        String restriction, boolean sizeVerified) {
            this.name = name; this.limitMb = limitMb;
            this.restriction = restriction == null ? "" : restriction;
            this.sizeVerified = sizeVerified;
        }
        // Decimal MB, the way platforms count: 64 MB is exactly
        // 64,000,000 bytes. The old MiB maths made a "16 MB" file
        // 16.78 MB in platform bytes, so PASS could still reject.
        public long limitBytes() { return Math.round(limitMb * 1_000_000); }
        public String label() {
            if (!sizeVerified) return name + " target " + trimNum(limitMb) + " MB";
            if (limitMb >= 1000) return name + " " + trimNum(limitMb / 1000) + " GB";
            return name + " " + trimNum(limitMb) + " MB";
        }
        public String truthLine() {
            if (!sizeVerified) {
                return "SIZE TARGET NOT VERIFIED"
                    + (restriction.isEmpty() ? ""
                        : " \u00b7 RESTRICTIONS: " + restriction);
            }
            return "SIZE LIMIT " + label().substring(name.length()).trim()
                + (restriction.isEmpty() ? ""
                    : " \u00b7 RESTRICTIONS: " + restriction);
        }
    }

    // Platform truth checked 2026-12-29 against official help
    // pages (WhatsApp FAQ, Discord Support, Gmail Help, X Help,
    // Telegram FAQ, YouTube Help, LinkedIn Help). Where no
    // official file-size is published (TikTok, Instagram) the
    // number is a practical target only, marked NOT VERIFIED,
    // never claimed as the platform limit. WhatsApp media is
    // 64 MB on a slow connection, 100 MB fast; 64 is the safe
    // target. Document route is a separate 2 GB preset.
    public static final Platform[] PLATFORMS = {
        new Platform("WhatsApp", 64,
            "media 64 MB slow, 100 MB fast connection", true),
        new Platform("WhatsApp Document", 2000,
            "send as Document, no media compression", true),
        new Platform("Discord", 20,
            "free tier; Android checks size before compression", true),
        new Platform("Discord Nitro Basic", 50,
            "Nitro Basic upload tier", true),
        new Platform("Discord Nitro", 1000,
            "Nitro upload tier, up to 1 GB", true),
        new Platform("Email", 20,
            "safe for most email, Gmail allows 25 MB", false),
        new Platform("TikTok", 72,
            "upload up to 60 min, size not published", false),
        new Platform("YT Shorts", 256,
            "up to 3 min, square or vertical", false),
        new Platform("X", 512, "free up to 2:20", true),
        new Platform("Instagram", 650,
            "Reels up to 20 min, size not published", false),
        new Platform("Telegram", 2000, "", true),
        new Platform("Telegram Premium", 4000,
            "sender needs Premium", true),
        new Platform("LinkedIn", 5000, "up to 15 min", true),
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
    public static final int FILES_FILTER_COUNT = 5;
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
        return encoderSafeSize((int) Math.round(targetW * f),
            (int) Math.round(targetH * f));
    }
    /** Bitrate a fallback attempt should use: never below a
     *  density encoders accept for the size, never absurd. */
    public static int fallbackBitrate(int chosen, int w, int h,
                                      int fps) {
        int rate = fps > 0 ? Math.min(fps, 30) : 25;
        int density = (int) ((long) w * h * rate * 4 / 100);
        return clampVideoBitrate(Math.max(chosen, density), w, h, rate);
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
        int floor = (int) Math.max(50_000,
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
        return Math.max(Math.min(32_000, cap), Math.min(cap, bitrate));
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
            note.append("Crop and visual effects removed; speed reset to "
                + "1x and volume restored to 100% if those effects were active. ");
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
        // v1.5: the resolution the plan will truly encode at, the
        // effective (clamped) bitrate, and why it stepped down.
        public int capShortSide;
        public int outWidth;
        public int outHeight;
        public boolean steppedDown;
        public double bitsPerPixel;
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
            : new int[]{chosenAudioBps, 256_000, 192_000, 128_000,
                        96_000, 64_000, 32_000, 0};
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
        {2160, 1440, 1080, 720, 480, 360, 240};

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
        int srcSide = shortSide(srcWidth, srcHeight);
        int startSide = chosenCap > 0 && srcSide > 0
            ? Math.min(chosenCap, srcSide)
            : (srcSide > 0 ? srcSide : 720);
        int rate = fps > 0 ? fps : 30;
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
            boolean densityFits = bitsPerPixel(plan.videoBitrate,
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
            clampVideoBitrate(MIN_VIDEO_BITRATE, size[0], size[1], rate),
            0, durationMs);
        // Feasible only when the effective encode truly fits.
        if (targetBytes > 0 && durationMs > 0) {
            plan.feasible = plan.estimateBytes <= targetBytes;
        }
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
            int gentle = Math.max(MIN_VIDEO_BITRATE,
                (int) (totalBps * 0.85) - 128_000);
            b.bitrateKbps = gentle / 1000;
            b.estimatedBytes = estimateBytes(gentle, 128_000, durationMs);
            b.reason = resolutionLabel(width, height)
                + " video is already efficient at about "
                + Math.max(1, totalBps / 1000) + " kbps"
                + (fps > 0 ? ", " + fps + "fps" : "")
                + (sourceH265 ? ", H.265" : "")
                + ". Compressing may save little. Keep the original, "
                + "or use Platform Pass when a limit needs it.";
            return b;
        }
        if (totalBps > 0) {
            // Never plan above the source: cap at 85 percent of it.
            int cap = Math.max(MIN_VIDEO_BITRATE,
                (int) (totalBps * 0.85) - 128_000);
            if (suggested > cap) {
                suggested = cap;
                b.bitrateKbps = suggested / 1000;
            }
        }
        b.estimatedBytes = estimateBytes(suggested, 128_000, durationMs);
        StringBuilder reason = new StringBuilder();
        reason.append(resolutionLabel(width, height)).append(" detected");
        if (fps > 0) reason.append(", ").append(fps).append("fps");
        if (totalBps > 0) {
            reason.append(", about ").append(totalBps / 1000)
                .append(" kbps");
        }
        reason.append(". ");
        if (b.capShortSide > 0) {
            reason.append(b.capShortSide)
                .append("p keeps the picture sharp and cuts size hard. ");
        } else {
            reason.append("Keeping the original size. ");
        }
        reason.append(b.h265 ? "H.265 squeeze."
            : "H.264, this phone has no H.265 encoder.");
        if (b.fps > 0) reason.append(" Frame rate capped at 30fps.");
        if (b.estimatedBytes > 0 && sizeBytes > 0) {
            reason.append(" About ").append(formatBytes(b.estimatedBytes))
                .append(" expected.");
        }
        b.reason = reason.toString();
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
            s.estimatedBytes = estimateBytes(bitrate, audio, durationMs);
            if (sizeBytes > 0) {
                s.estimatedBytes = Math.min(s.estimatedBytes,
                    (long) (sizeBytes * frac[i]) + 1024);
            }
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
        g.upscale = srcShortSide > 0
            && (outShortSide > srcShortSide
                || chosenShortSide > srcShortSide);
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
        int next = positionMs + deltaMs;
        if (next < 0) next = 0;
        if (durationMs > 0 && next > durationMs) next = durationMs;
        return next;
    }

    // ---- v1.4 top audit helpers ----
    public static final int TOUCH_MIN_DP = 48;
    public static final int CHIP_HEIGHT_DP = 48;
    // v1.5.3: middle size. Full 48dp drawn read oversized (v1.5.0),
    // 36dp slim read cramped and, with padding wiped by the ripple
    // background, text spilled past the pill (user 7:27 screenshots).
    // 40dp drawn in the 48dp touch box is the premium middle.
    public static final int CHIP_VISUAL_HEIGHT_DP = 40;
    public static final int CHIP_H_PADDING_DP = 16;
    public static final float CHIP_TEXT_SP = 12.5f;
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
            if (mb <= 0 || mb > 100_000) return -1;
            return Math.round(mb * 1_000_000);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Sample window: a real 3-5s slice from a quarter in. */
    public static long[] sampleWindow(long durationMs) {
        long length = Math.min(4000, Math.max(1000, durationMs));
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
        return platformName + " limit " + formatBytes(limitBytes)
            + ": " + (Boolean.TRUE.equals(pass) ? "PASS" : "over limit")
            + " at " + formatBytes(outputBytes) + " measured.";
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
    public static String queuePositionLabel(int indexZeroBased) {
        return "Waiting · position " + (indexZeroBased + 1);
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
        long dur = Math.max(MIN_TRIM_MS, durationMs);
        long start = Math.max(0, Math.min(startMs, dur - MIN_TRIM_MS));
        long end = Math.max(start + MIN_TRIM_MS, Math.min(endMs, dur));
        if (end - start < MIN_TRIM_MS) {
            start = Math.max(0, end - MIN_TRIM_MS);
        }
        return new long[]{start, end};
    }

    /** Which handle a filmstrip touch grabs: 0 start, 1 end, -1 none. */
    public static int trimHandleAt(float touchFraction,
                                   float startFraction,
                                   float endFraction) {
        float grab = 0.09f;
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
                if (v < 0) return -1;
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
    public static int[] cropRect(int srcW, int srcH, int aspect,
                                 float panX, float panY) {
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
            * bytesPerPixel) + palette * 3L + 64;
        return 64 + perFrame * frames;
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
            int[] size = gifSize(srcW, srcH, w);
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

    // ---- Convert and Extract honesty ----

    /** Only formats this phone encoder can truly write. */
    public static final String CONVERT_FORMATS_NOTE =
        "Only MP4 with H.264 or H.265 is offered, because that is "
        + "what this phone encoder can truly write. MKV, WebM and "
        + "AVI are not shown as fake options.";

    public static final String EXTRACT_TAGS_NOTE =
        "Title and artist tags are not written, because the Android "
        + "M4A muxer has no tag API. The file name carries the title.";

    /** AAC source audio can be copied without re-encoding. */
    public static boolean audioCopyPossible(String audioCodec) {
        return "audio/mp4a-latm".equals(audioCodec);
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

    // ---- Files sort, type filter, selection ----

    public static final String[] HISTORY_SORTS =
        {"Newest", "Oldest", "Biggest", "Most saved"};
    public static final String[] HISTORY_TYPES =
        {"All types", "Video", "Audio", "GIF"};

    /** Output type from the real file extension. */
    public static String historyType(String title) {
        String name = title == null ? "" : title.toLowerCase(Locale.US);
        if (name.endsWith(".gif")) return "GIF";
        if (name.endsWith(".m4a") || name.endsWith(".mp3")
                || name.endsWith(".aac")) return "Audio";
        return "Video";
    }

    public static boolean historyTypeMatches(String title,
                                             String typeFilter) {
        return typeFilter == null || "All types".equals(typeFilter)
            || historyType(title).equals(typeFilter);
    }

    /**
     * Comparator for Files sorting. Biggest means biggest output,
     * Most saved means largest input minus output.
     */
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
        long estimate = estimateBytes(bitrate, audioBps, durationMs);
        // A quality encode planned bigger than the source is shown
        // at source size, because that is the honest ceiling.
        return sizeBytes > 0 ? Math.min(estimate, sizeBytes) : estimate;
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
        float snapped = Math.round(speed * 20f) / 20f;
        return Math.max(SPEED_MIN, Math.min(SPEED_MAX, snapped));
    }

    public static String speedLabel(float speed) {
        return playerSpeedLabel(clampSpeed(speed));
    }

    /** Exact output size for a percentage resize, never upscale. */
    public static int[] resizePercentSize(int srcW, int srcH,
                                          int percent) {
        int pct = Math.max(5, Math.min(100, percent));
        int w = srcW > 0 ? srcW : 1280;
        int h = srcH > 0 ? srcH : 720;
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
        return new int[]{evenDown(w), evenDown(h)};
    }

    public static String resizeExactLabel(int width, int height) {
        return width + "x" + height;
    }

    // ---- Share into app ----

    /**
     * Accepted incoming actions: share one, share many, and
     * open-with VIEW. A missing mime on VIEW is accepted here and
     * verified by reading the video, never trusted blindly.
     */
    public static boolean shareActionAccepted(String action,
                                              String mime,
                                              boolean hasData) {
        if (!hasData || action == null) return false;
        if ("android.intent.action.VIEW".equals(action)) {
            return mime == null || isVideoMime(mime);
        }
        if ("android.intent.action.SEND".equals(action)
                || "android.intent.action.SEND_MULTIPLE"
                    .equals(action)) {
            return mime == null || isVideoMime(mime);
        }
        return false;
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
        float p = Math.max(0f, Math.min(1f, progress));
        float travel = p * 28f;
        return swipeEdge == 1 ? -travel : travel;
    }

    public static float backPreviewScale(float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        return 1f - 0.04f * p;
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

    public static final String PRIVACY_UPDATED =
        "Last updated: 29 December 2026";
    public static final String PRIVACY_URL =
        "https://github.com/ZyroPrimeTools/zyro-compress"
        + "/blob/main/PRIVACY.md";

    public static final String[] CHANGELOG_LINES = {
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
        "Android platform: Apache License 2.0",
        "Zyro Compress app code: Developer Z.A.K.",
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

    /** A restored current job was interrupted by process death:
     *  it goes to failed with honest diagnostics, never silently
     *  re-run (that could duplicate output) and never lost. */
    public static final String INTERRUPTED_JOB_ERROR =
        "Interrupted when the app closed. Nothing was saved. "
        + "Tap Retry to run it again with the same settings.";
}
