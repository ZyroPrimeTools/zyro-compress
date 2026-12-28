package com.zyro.compress;

import java.io.ByteArrayOutputStream;
import java.util.List;

/** v1.1.0 rework tests: presets, filename builder, GIF, search. */
public class ReworkTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean cond) {
        if (cond) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    public static void main(String[] args) throws Exception {
        // Quality presets default + round trip
        Logic.QualityPreset[] qp = Logic.defaultQualityPresets();
        check("quality presets count", qp.length == 3);
        check("high preset", qp[0].height == 0 && qp[0].sizePercent == 70
            && qp[0].audioKbps == 320);
        check("medium preset", qp[1].height == 1080 && qp[1].fps == 30
            && qp[1].sizePercent == 40);
        Logic.QualityPreset decoded =
            Logic.QualityPreset.decode(qp[2].encode());
        check("quality preset round trip", decoded != null
            && decoded.name.equals("Low") && decoded.height == 720
            && decoded.audioKbps == 128);
        check("quality preset bad decode",
            Logic.QualityPreset.decode("junk") == null);

        // Target presets default + round trip
        Logic.TargetPreset[] tp = Logic.defaultTargetPresets();
        check("target presets count", tp.length == 10);
        check("github 10mb", tp[0].bytes() == 10L * 1024 * 1024);
        Logic.TargetPreset td = Logic.TargetPreset.decode(
            new Logic.TargetPreset("My / App", 12.5).encode());
        check("target preset round trip", td != null
            && td.name.equals("My / App") && td.sizeMb == 12.5);
        check("target gb label",
            new Logic.TargetPreset("X", 8192).sizeLabel().equals("8 GB"));

        // Filename builder
        Logic.NameContext ctx = new Logic.NameContext();
        ctx.originalName = "Family trip.mp4";
        ctx.prefix = "Zyro";
        ctx.suffix = "final";
        ctx.date = "20261229";
        ctx.time = "0315";
        ctx.random = 777;
        ctx.height = 720;
        ctx.fps = 30;
        ctx.videoKbps = 900;
        ctx.audioKbps = 128;
        ctx.encoding = "H265";
        ctx.preset = "WhatsApp";
        String built = Logic.buildFileName(
            new String[]{"prefix", "name", "compressed", "resolution",
                "preset", "date"},
            ctx, "mp4");
        check("filename builder order",
            built.equals("Zyro_Family_trip_compressed_720p_WhatsApp_20261229.mp4"));
        ctx.muted = true;
        String muted = Logic.buildFileName(
            new String[]{"name", "abitrate", "audiostatus"}, ctx, "mp4");
        check("filename muted skips abitrate",
            muted.equals("Family_trip_muted.mp4"));
        String empty = Logic.buildFileName(new String[]{}, ctx, "mp4");
        check("filename empty fallback",
            empty.equals("Family_trip_compressed.mp4"));
        String[] parsed = Logic.parseTokens("name,bogus,date");
        check("parse tokens filters unknown",
            parsed.length == 2 && parsed[1].equals("date"));
        check("join tokens",
            Logic.joinTokens(parsed).equals("name,date"));
        check("token label", Logic.tokenLabel("vbitrate")
            .equals("Video Bitrate"));

        // GIF planning
        long[] times = Logic.gifFrameTimes(1000, 5, 12);
        check("gif frame count", times.length == 60);
        check("gif frame spacing", times[0] == 1000 && times[12] == 2000);
        check("gif delay", Logic.gifDelayCs(12) == 8);
        int[] size = Logic.gifSize(1920, 1080, 480);
        check("gif size aspect", size[0] == 480 && size[1] == 270);
        int[] portrait = Logic.gifSize(720, 1280, 480);
        check("gif portrait", portrait[0] == 480 && portrait[1] == 853);

        // GIF encoder produces a real GIF89a
        int w = 64, h = 48;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        GifEncoder.encode(out, w, h, 4, 8, index -> {
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int r = (x * 4 + index * 40) & 0xFF;
                    int g = (y * 5) & 0xFF;
                    int b = ((x + y) * 3) & 0xFF;
                    px[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
            return px;
        });
        byte[] gif = out.toByteArray();
        check("gif header", gif.length > 100
            && gif[0] == 'G' && gif[1] == 'I' && gif[2] == 'F'
            && gif[3] == '8' && gif[4] == '9' && gif[5] == 'a');
        check("gif trailer", gif[gif.length - 1] == 0x3B);
        check("gif dimensions",
            (gif[6] & 0xFF) == w && (gif[8] & 0xFF) == h);
        String asText = new String(gif, "ISO-8859-1");
        check("gif loop extension", asText.contains("NETSCAPE2.0"));
        int imageDescriptors = 0;
        for (byte b : gif) if (b == 0x2C) imageDescriptors++;
        check("gif frames present", imageDescriptors >= 4);

        // Solid colour GIF compresses small (LZW really runs)
        ByteArrayOutputStream solid = new ByteArrayOutputStream();
        GifEncoder.encode(solid, 128, 128, 2, 10, index -> {
            int[] px = new int[128 * 128];
            java.util.Arrays.fill(px, 0xFF7C5CFF);
            return px;
        });
        check("gif lzw compresses", solid.size() < 4000);

        // Settings search
        check("search empty matches",
            Logic.matchesSearch("", "anything"));
        check("search words", Logic.matchesSearch("audio volume",
            "Audio bitrate mute volume defaults"));
        check("search no match",
            !Logic.matchesSearch("audio codec", "Audio bitrate mute"));

        // Units
        check("units mb", Logic.formatBytesUnit(16L * 1024 * 1024, "MB")
            .equals("16.0 MB"));
        check("units auto", Logic.formatBytesUnit(16L * 1024 * 1024, "Auto")
            .contains("MB"));

        System.out.println("ReworkTest: " + passed + " passed, "
            + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
