package com.zyro.compress;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** v1.5.0 Phase C: GIF, Convert, Extract, Files, Scan, Batch,
 *  splash, theme, touch, back preview, haptics, Speed, Resize,
 *  share, Home, privacy, settings, updates, about. */
public final class Fix150CTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) throws Exception {
        // 5. GIF colours, exact end, 24fps, target auto, dithering.
        check(Logic.normalizeGifColors(20) == 32, "gif colors floor");
        check(Logic.normalizeGifColors(100) == 128, "gif colors mid");
        check(Logic.normalizeGifColors(999) == 256, "gif colors cap");
        check(Logic.GIF_FPS[3] == 24, "gif 24fps offered");
        long[] exact = Logic.gifFrameTimesRange(1000, 6000, 24);
        check(exact.length == 120, "gif exact frame count 24fps");
        check(exact[0] == 1000, "gif exact start");
        check(exact[exact.length - 1] < 6000, "gif last before end");
        check(exact[exact.length - 1]
                + Math.round(1000.0 / 24) >= 5999,
            "gif playback lands on end");
        long[] shortClip = Logic.gifFrameTimesRange(0, 500, 12);
        check(shortClip.length == 6, "gif short exact frames");
        check(Logic.snapGifTimeSec(1.26f, 10f) == 1.3f,
            "gif time snap tenth");
        check(Logic.snapGifTimeSec(99f, 10f) == 10f,
            "gif time snap clamp");
        long est256 = Logic.gifEstimateBytes(480, 270, 60, 256, false);
        long est32 = Logic.gifEstimateBytes(480, 270, 60, 32, false);
        long estDither = Logic.gifEstimateBytes(480, 270, 60, 256, true);
        check(est32 < est256, "gif fewer colours smaller estimate");
        check(estDither > est256, "gif dither estimate honest larger");
        int[] planFit = Logic.gifPlanForTarget(50_000_000L, 0, 5000,
            24, 640, 256, true, 1920, 1080);
        check(planFit[0] == 24 && planFit[1] == 640
            && planFit[2] == 256, "gif target keeps fitting plan");
        int[] planSmall = Logic.gifPlanForTarget(2_000_000L, 0, 10000,
            24, 640, 256, true, 1920, 1080);
        check(planSmall[2] < 256 || planSmall[1] < 640
            || planSmall[0] < 24, "gif target auto steps down");
        int[] next = Logic.gifNextSmallerPlan(24, 640, 256);
        check(next[2] == 128, "gif smaller colours first");
        int[] next2 = Logic.gifNextSmallerPlan(24, 240, 32);
        check(next2[0] == 15, "gif smaller fps last");
        int[] smallest = Logic.gifNextSmallerPlan(8, 240, 32);
        check(smallest[0] == 8 && smallest[1] == 240
            && smallest[2] == 32, "gif smallest plan stable");
        check(Logic.gifPlanLabel(24, 480, 128, true)
            .contains("dithering"), "gif plan label dither");

        // GIF encoder: colours and dithering are real bytes.
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        GifEncoder.encode(plain, 64, 48, 3, 4, index -> {
            int[] px = new int[64 * 48];
            for (int i = 0; i < px.length; i++) {
                int x = i % 64;
                px[i] = 0xFF000000 | (x * 4 << 16)
                    | ((x * 3) << 8) | (255 - x * 4);
            }
            return px;
        }, 32, false);
        ByteArrayOutputStream dithered = new ByteArrayOutputStream();
        GifEncoder.encode(dithered, 64, 48, 3, 4, index -> {
            int[] px = new int[64 * 48];
            for (int i = 0; i < px.length; i++) {
                int x = i % 64;
                px[i] = 0xFF000000 | (x * 4 << 16)
                    | ((x * 3) << 8) | (255 - x * 4);
            }
            return px;
        }, 32, true);
        check(plain.size() > 100, "gif 32 colour encode bytes");
        check(dithered.size() > 100, "gif dither encode bytes");
        check(!Arrays.equals(plain.toByteArray(),
            dithered.toByteArray()), "gif dither changes pixels");
        ByteArrayOutputStream full = new ByteArrayOutputStream();
        GifEncoder.encode(full, 64, 48, 3, 4, index -> {
            int[] px = new int[64 * 48];
            Arrays.fill(px, 0xFF3366CC);
            return px;
        }, 256, false);
        check(full.size() > plain.size(),
            "gif 256 table bigger than 32 table");

        // Convert honesty, remux, fallback note.
        check(Logic.CONVERT_FORMATS_NOTE.contains("MKV")
            && Logic.CONVERT_FORMATS_NOTE.contains("fake"),
            "convert no fake formats");
        check(Logic.remuxPossible("video/hevc", true,
            "audio/mp4a-latm", true, true), "remux same codec");
        check(!Logic.remuxPossible("video/avc", true,
            "audio/mp4a-latm", true, true), "remux codec differs");
        check(!Logic.remuxPossible("video/hevc", true,
            "audio/opus", true, true), "remux opus audio refused");
        check(!Logic.remuxPossible("video/hevc", true, null,
            false, true), "remux resized refused");
        check(!Logic.remuxPossible("video/hevc", true, null,
            true, false), "remux quality change refused");
        check(Logic.remuxPossible("video/avc", false, null,
            true, true), "remux no audio ok");
        String change = Logic.fallbackChangeNote(true, false,
            1920, 1080, 1280, 720, false, true, 0, 30);
        check(change.contains("H.265 to H.264")
            && change.contains("1920x1080 to 1280x720")
            && change.contains("audio removed")
            && change.contains("30fps"), "fallback note names changes");
        check(Logic.fallbackChangeNote(false, false, 1280, 720,
            1280, 720, false, false, 30, 30)
            .contains("safer"), "fallback note plain when same");

        // Extract Audio copy and tags honesty.
        check(Logic.audioCopyPossible("audio/mp4a-latm"),
            "extract aac copy");
        check(!Logic.audioCopyPossible("audio/opus"),
            "extract opus no copy");
        check(!Logic.audioCopyPossible(null), "extract no audio");
        check(Logic.EXTRACT_TAGS_NOTE.contains("not written"),
            "extract tags honest note");

        // Files sort, type, selection mime.
        check("GIF".equals(Logic.historyType("clip.gif")), "type gif");
        check("Audio".equals(Logic.historyType("song.m4a")),
            "type audio");
        check("Video".equals(Logic.historyType("movie.mp4")),
            "type video");
        check(Logic.historyTypeMatches("clip.gif", "GIF"),
            "type filter gif");
        check(!Logic.historyTypeMatches("clip.gif", "Video"),
            "type filter rejects");
        check(Logic.historyTypeMatches("clip.gif", "All types"),
            "type filter all");
        check(Logic.historySortCompare("Newest", 200, 0, 0,
            100, 0, 0) < 0, "sort newest first");
        check(Logic.historySortCompare("Oldest", 100, 0, 0,
            200, 0, 0) < 0, "sort oldest first");
        check(Logic.historySortCompare("Biggest", 0, 0, 900,
            0, 0, 100) < 0, "sort biggest output first");
        check(Logic.historySortCompare("Most saved", 0, 1000, 100,
            0, 1000, 900) < 0, "sort most saved first");
        check("video/mp4".equals(Logic.selectionShareMime(
            Arrays.asList("a.mp4", "b.mp4"))), "share mime video");
        check("*/*".equals(Logic.selectionShareMime(
            Arrays.asList("a.mp4", "b.gif"))), "share mime mixed");
        check("image/gif".equals(Logic.selectionShareMime(
            Arrays.asList("a.gif"))), "share mime gif");

        // Smart Scan tiers and sort.
        check("Over 500 MB".equals(Logic.scanTier(600_000_000L)),
            "scan tier big");
        check("100 to 500 MB".equals(Logic.scanTier(100_000_000L)),
            "scan tier mid");
        check("25 to 100 MB".equals(Logic.scanTier(25_000_000L)),
            "scan tier small");
        check("Under 25 MB".equals(Logic.scanTier(1_000_000L)),
            "scan tier tiny");
        check(Logic.scanTierMatches(600_000_000L, "Over 500 MB"),
            "scan tier match");
        check(!Logic.scanTierMatches(600_000_000L, "Under 25 MB"),
            "scan tier reject");
        check(Logic.scanSortCompare("Biggest", 900, 0, "a",
            100, 0, "b") < 0, "scan sort biggest");
        check(Logic.scanSortCompare("Smallest", 100, 0, "a",
            900, 0, "b") < 0, "scan sort smallest");
        check(Logic.scanSortCompare("Longest", 0, 9000, "a",
            0, 1000, "b") < 0, "scan sort longest");
        check(Logic.scanSortCompare("Name", 0, 0, "apple",
            0, 0, "Banana") < 0, "scan sort name");

        // Batch estimate, reorder, retry state.
        long batchEst = Logic.batchItemEstimateBytes(100_000_000L,
            120_000, 1920, 1080, 30, true, 16_000_000L,
            "Balanced", true, 192, false);
        check(batchEst > 0 && batchEst <= 16_000_000L,
            "batch platform estimate inside limit");
        long qualityEst = Logic.batchItemEstimateBytes(100_000_000L,
            120_000, 1920, 1080, 30, false, 0, "Balanced",
            true, 192, false);
        check(qualityEst > 0 && qualityEst < 100_000_000L,
            "batch quality estimate real not flat percent");
        check(qualityEst != 55_000_000L,
            "batch estimate not crude 55 percent");
        List<String> order = new ArrayList<>(
            Arrays.asList("a", "b", "c"));
        check(Logic.moveInList(order, 2, -1) == 1
            && order.get(1).equals("c"), "batch reorder up");
        check(Logic.moveInList(order, 0, -1) == 0
            && order.get(0).equals("a"), "batch reorder clamp top");
        check(Logic.moveInList(order, 0, 1) == 1
            && order.get(1).equals("a"), "batch reorder down");
        check(Logic.batchItemNeedsRun("Failed"), "batch retry failed");
        check(Logic.batchItemNeedsRun("Waiting"), "batch waiting runs");
        check(!Logic.batchItemNeedsRun("PASS \u2713"),
            "batch done skipped");
        check(!Logic.batchItemNeedsRun("Done \u00b7 5 MB"),
            "batch finished skipped");

        // 6. Splash, theme, touch, back preview, haptics.
        check(Logic.SPLASH_CUSTOM_DELAY_MS == 0, "splash no delay");
        check("System".equals(Logic.themeDisplayLabel("Auto")),
            "theme auto shown system");
        check(Logic.themeIsDark("Auto", true), "theme system dark");
        check(!Logic.themeIsDark("Auto", false), "theme system light");
        check(Logic.themeIsDark("Dark", false), "theme dark forced");
        check(!Logic.themeIsDark("Light", true), "theme light forced");
        check(Logic.CHIP_HEIGHT_DP >= 48, "chip touch 48");
        check(Logic.CHIP_TOUCH_HEIGHT_DP >= 48, "chip touch const");
        check(Logic.TOGGLE_TOUCH_HEIGHT_DP >= 48, "toggle hit 48");
        check(Logic.TOGGLE_TOUCH_WIDTH_DP >= 48, "toggle hit width");
        check(Logic.SLIDER_TOUCH_HEIGHT_DP >= 48, "slider touch 48");
        check(Logic.TOUCH_MIN_DP >= 48, "touch min 48");
        check(Logic.backPreviewTranslationDp(0f, 0) == 0f,
            "back preview start");
        check(Logic.backPreviewTranslationDp(1f, 0) == 28f,
            "back preview left edge travel");
        check(Logic.backPreviewTranslationDp(1f, 1) == -28f,
            "back preview right edge travel");
        check(Logic.backPreviewScale(0f) == 1f, "back scale start");
        check(Logic.backPreviewScale(1f) < 1f
            && Logic.backPreviewScale(1f) > 0.9f,
            "back scale gentle");
        check("CONFIRM".equals(Logic.hapticKindName(true)),
            "haptic success confirm");
        check("REJECT".equals(Logic.hapticKindName(false)),
            "haptic error reject");
        check(Logic.sliderTickDue(1f, 1.2f, 0.1f), "slider tick due");
        check(!Logic.sliderTickDue(1f, 1.05f, 0.1f),
            "slider tick quiet inside detent");

        // Speed and Resize.
        check(Logic.clampSpeed(0.01f) == 0.1f, "speed min 0.1");
        check(Logic.clampSpeed(99f) == 4f, "speed max 4");
        check(Logic.clampSpeed(1.53f) == 1.55f, "speed snap");
        check("0.25x".equals(Logic.speedLabel(0.25f)),
            "speed label slow");
        check("4x".equals(Logic.speedLabel(4f)), "speed label fast");
        int[] half = Logic.resizePercentSize(1920, 1080, 50);
        check(half[0] == 960 && half[1] == 540, "resize percent half");
        int[] quarter = Logic.resizePercentSize(1080, 2340, 25);
        check(quarter[0] == 270 && quarter[1] == 584,
            "resize percent portrait even");
        int[] custom = Logic.customResizeSize(1920, 1080, 1000, 562);
        check(custom[0] == 1000 && custom[1] == 562,
            "resize custom exact");
        int[] customClamp = Logic.customResizeSize(1920, 1080,
            8000, 8000);
        check(customClamp[0] == 1920 && customClamp[1] == 1080,
            "resize custom no upscale");
        int[] customFloor = Logic.customResizeSize(1920, 1080, 10, 10);
        check(customFloor[0] >= 144 && customFloor[1] >= 144,
            "resize custom floor");
        check("1280x720".equals(Logic.resizeExactLabel(1280, 720)),
            "resize exact label");

        // Share open-with acceptance.
        check(Logic.shareActionAccepted(
            "android.intent.action.VIEW", "video/mp4", true),
            "share view video");
        check(Logic.shareActionAccepted(
            "android.intent.action.VIEW", null, true),
            "share view no mime verified later");
        check(!Logic.shareActionAccepted(
            "android.intent.action.VIEW", "image/png", true),
            "share view image refused");
        check(Logic.shareActionAccepted(
            "android.intent.action.SEND", "video/*", true),
            "share send video");
        check(Logic.shareActionAccepted(
            "android.intent.action.SEND_MULTIPLE", null, true),
            "share multiple clipdata");
        check(!Logic.shareActionAccepted(
            "android.intent.action.VIEW", "video/mp4", false),
            "share no data refused");

        // Settings summaries, audio align, video helper.
        check(Logic.videoSettingsSummary(true, 1080, 30, 70)
            .contains("H.265"), "settings video summary");
        check(Logic.audioSettingsSummary(192, true, 100)
            .contains("Muted"), "settings audio muted summary");
        check(Logic.audioSettingsSummary(192, false, 120)
            .contains("120%"), "settings audio volume summary");
        check(Logic.appearanceSummary("Auto", true, false)
            .contains("System"), "settings appearance summary");
        check(Logic.DEFAULT_AUDIO_KBPS == 192,
            "audio default aligned 192");
        check(Logic.H265_TRADEOFF_NOTE.contains("smaller")
            && Logic.H265_TRADEOFF_NOTE.contains("slower"),
            "video h265 tradeoff helper");

        // Updates, privacy, about.
        check(Logic.updateIntervalLine(true).contains("15"),
            "updates interval line");
        check(Logic.updateIntervalLine(false).contains("off"),
            "updates interval off line");
        check(Logic.PRIVACY_UPDATED.contains("2026"),
            "privacy date present");
        check(Logic.PRIVACY_URL.endsWith("PRIVACY.md")
            && Logic.PRIVACY_URL.contains("github.com"),
            "privacy hosted link");
        check(Logic.CHANGELOG_LINES.length >= 5
            && Logic.CHANGELOG_LINES[0].contains("v1.5.0"),
            "about changelog lines");
        check(Logic.LICENSE_LINES.length >= 4
            && Logic.LICENSE_LINES[0].contains("Media3"),
            "about license lines");

        System.out.println("Fix150CTest: " + passed + " passed");
    }
}
