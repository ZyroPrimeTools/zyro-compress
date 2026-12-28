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
}
