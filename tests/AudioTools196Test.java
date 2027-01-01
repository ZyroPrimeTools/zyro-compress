package com.zyro.compress;

import java.nio.file.Files;
import java.nio.file.Paths;

public class AudioTools196Test {
    static int passed = 0;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAIL: " + name);
        passed++;
        System.out.println("PASS " + name);
    }
    static String read(String p) throws Exception {
        return new String(Files.readAllBytes(Paths.get(p)), "UTF-8");
    }
    public static void main(String[] args) throws Exception {
        // Compress chips respect the encoder cap, low rates real.
        int[] chips = Logic.audioCompressChipsKbps(192);
        check(chips[0] == 32 && chips[chips.length - 1] == 192,
            "compress chips capped");
        check(Logic.audioCompressChipsKbps(0).length == 7,
            "compress chips default");
        // Default is about half the source, never at/above it.
        check(Logic.defaultAudioCompressKbps(256, 320) == 128,
            "default half of 256");
        check(Logic.defaultAudioCompressKbps(128, 320) == 64,
            "default half of 128");
        check(Logic.defaultAudioCompressKbps(96, 320) == 48,
            "default half of 96");
        check(Logic.defaultAudioCompressKbps(64, 320) == 32,
            "default half of 64");
        check(Logic.defaultAudioCompressKbps(40, 320) == 32,
            "default below source 40");
        check(Logic.defaultAudioCompressKbps(0, 320) == 96,
            "default unknown source");
        check(Logic.defaultAudioCompressKbps(320, 128) == 128,
            "default capped by encoder");
        // Already-small honesty.
        check(Logic.audioAlreadySmall(64, 64), "already small equal");
        check(Logic.audioAlreadySmall(64, 96), "already small above");
        check(!Logic.audioAlreadySmall(128, 64), "can shrink");
        check(!Logic.audioAlreadySmall(0, 64), "unknown not small");
        // Estimate maths: 64k for 60s = 480000 + overhead.
        check(Logic.audioEstimateBytes(64, 60000, 1f) == 484096,
            "estimate 64k 60s");
        check(Logic.audioEstimateBytes(64, 60000, 2f) == 244096,
            "estimate speed halves");
        check(Logic.audioEstimateBytes(0, 60000, 1f) == 0,
            "estimate zero kbps");
        check(Logic.audioEstimateBytes(64, 0, 1f) == 0,
            "estimate zero duration");
        check(Logic.audioEstimateBytes(64, 60000, Float.NaN)
            == 484096, "estimate NaN speed safe");
        // Speed duration.
        check(Logic.audioSpeedDurationMs(60000, 1.5f) == 40000,
            "speed duration 1.5x");
        check(Logic.audioSpeedDurationMs(60000, 0.5f) == 120000,
            "speed duration half");
        check(Logic.audioSpeedDurationMs(0, 2f) == 0,
            "speed duration zero");
        check(Logic.audioSpeedDurationMs(60000, Float.NaN) == 60000,
            "speed duration NaN safe");
        // Volume clamp and label.
        check(Logic.clampVolumePercent(0) == 10, "volume floor");
        check(Logic.clampVolumePercent(500) == 200, "volume cap");
        check(Logic.volumeLabel(100).equals("Original volume"),
            "volume label original");
        check(Logic.volumeLabel(150).equals("150% volume"),
            "volume label 150");
        // Codec labels honest.
        check(Logic.audioCodecLabel("audio/mp4a-latm").equals("AAC"),
            "codec AAC");
        check(Logic.audioCodecLabel("audio/mpeg").equals("MP3"),
            "codec MP3");
        check(Logic.audioCodecLabel("audio/raw").equals("WAV"),
            "codec WAV");
        check(Logic.audioCodecLabel(null).equals("Audio"),
            "codec null");
        check(Logic.audioCodecLabel("audio/unknown").equals("Audio"),
            "codec unknown");
        check(Logic.CONVERT_AUDIO_NOTE.contains("M4A")
            && Logic.CONVERT_AUDIO_NOTE.contains("fake"),
            "convert note honest");
        // Tool labels and Files routing.
        for (String tool : new String[]{"Compress Audio",
                "Extract Audio", "Trim Audio", "Convert Audio",
                "Audio Speed", "Volume"}) {
            check(Logic.isAudioToolLabel(tool), "audio label " + tool);
            check(Logic.filesMediaMatches("old", tool, "Audio"),
                "files audio rescue " + tool);
            check(!Logic.filesMediaMatches("old", tool, "Video"),
                "files no video leak " + tool);
        }
        check(!Logic.isAudioToolLabel("Trim"), "video trim not audio");
        check(Logic.historyType("song.m4a").equals("Audio"),
            "m4a history audio");
        // Trim bounds adversarial.
        long[] t = Logic.clampTrim(-5000, 999999, 60000);
        check(t[0] >= 0 && t[1] <= 60000 && t[1] > t[0],
            "audio trim clamped");
        long[] rev = Logic.clampTrim(50000, 10000, 60000);
        check(rev[1] > rev[0], "reversed trim fixed");
        // Source wiring: hub, picker, pipeline truth guards.
        String sc = read(
            "app/src/main/java/com/zyro/compress/Screens.java");
        String ma = read(
            "app/src/main/java/com/zyro/compress/MainActivity.java");
        check(!sc.contains("audioToolsHub"), "hidden hub removed v1.12.6");
        check(sc.contains("\"Compress Audio\""), "audio tool outside");
        check(sc.contains("\"AUDIO\""), "audio section home");
        for (String tool : new String[]{"Compress Audio",
                "Trim Audio", "Convert Audio", "Audio Speed",
                "\"Volume\""}) {
            check(sc.contains(tool), "screen has " + tool);
        }
        check(sc.contains("pickAudioInfo"), "audio picker used");
        check(ma.contains("void systemPick(String mime"),
            "audio mime picker");
        check(ma.contains("info.audioCodec == null"),
            "no-audio-track refused");
        check(!ma.contains("|| audio;"),
            "never-bigger not for all audio");
        check(ma.contains("attempt.audioBitrate = Math.min("),
            "fallback never raises audio bitrate");
        check(ma.contains("Logic.audioCodecLabel(probed.audioCodec)"),
            "measured audio spec line");
        check(Logic.CHANGELOG_LINES[83].startsWith("v1.14.3"),
            "changelog current");

        // Re-audit fixes: snap, status, audio error advice.
        check(Logic.snapAudioKbps(187, 0) == 128, "snap down 187");
        check(Logic.snapAudioKbps(64, 0) == 64, "snap exact 64");
        check(Logic.snapAudioKbps(999, 128) == 128, "snap cap");
        check(Logic.snapAudioKbps(12, 0) == 32, "snap floor chip");
        check("Trimming".equals(Logic.jobStatusFor("Trim Audio")),
            "status trim");
        check("Changing volume".equals(
            Logic.jobStatusFor("Volume")), "status volume");
        check("Compressing".equals(
            Logic.jobStatusFor("Compress Audio")), "status compress");
        String audioErr = Logic.exportErrorMessage(
            "ERROR_CODE_AUDIO_PROCESSING_FAILED", "", true);
        check(!audioErr.contains("Mute"), "audio error no mute");
        check(audioErr.contains("lower bitrate"),
            "audio error advice");
        String encErr = Logic.exportErrorMessage(
            "ERROR_CODE_ENCODER_FAILED", "", true);
        check(!encErr.contains("H.264"), "audio enc no H264");
        check(!Logic.jobNotificationBody(1000, 2000, 0)
            .contains("smaller"), "notif no negative smaller");
        System.out.println("AudioTools196Test: " + passed
            + " checks passed");
    }
}
