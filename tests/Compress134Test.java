package com.zyro.compress;

import java.util.List;

/** v1.3.4: compress must actually work, safest fallback chain. */
public final class Compress134Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // The user's video: 1080x2340 portrait, Quick Compress.
        List<Logic.FallbackStep> steps = Logic.fallbackSteps(
            true, 0, 0, 100, 1080, 2340, false);
        check(steps.size() >= 5, "deep fallback chain");
        check(steps.get(0).h265, "chosen settings first");
        check(!steps.get(1).h265, "then H.264");
        boolean software = false, mute = false, hdr = false,
            clear = false;
        for (Logic.FallbackStep st : steps) {
            software |= st.softwareCodec;
            mute |= st.mute;
            hdr |= st.hdrSdr;
            clear |= st.clearEffects;
            check(st.audioBitrate >= 64_000
                    && st.audioBitrate <= 192_000,
                "audio bitrate in safe band: " + st.label);
        }
        check(software, "software decoder step exists");
        check(mute, "mute retry exists");
        check(hdr, "HDR to SDR step exists");
        check(clear, "effects cleared on safest steps");
        Logic.FallbackStep last = steps.get(steps.size() - 1);
        check(!last.h265 && last.capShortSide == 360 && last.mute
                && !last.softwareDecoder
                && last.label.contains("default decoder")
                && last.frameRate <= 30,
            "last step H.264 360p mute default decoder");
        for (int i = 0; i < steps.size(); i++) {
            for (int j = i + 1; j < steps.size(); j++) {
                check(!steps.get(i).key().equals(steps.get(j).key()),
                    "no repeated failed setting");
            }
        }

        // Even an already-safe choice still gets software and mute
        // retries, because the decoder can reject the source itself.
        List<Logic.FallbackStep> safe = Logic.fallbackSteps(
            false, 360, 0, 100, 640, 360, false);
        check(safe.size() >= 4, "safe choice still has retries");
        check(safe.stream().anyMatch(st -> st.softwareDecoder),
            "safe choice includes software decoder retry");
        check(!safe.get(safe.size() - 1).softwareDecoder,
            "safe choice ends at default decoder retry");

        // Audio-only jobs try software decoding, then restore the
        // default decoder as a final low-bitrate fallback.
        List<Logic.FallbackStep> audio = Logic.fallbackSteps(
            true, 0, 0, 150, 1080, 2340, true);
        check(audio.size() == 4, "audio chain four steps");
        check(audio.get(2).softwareDecoder, "audio software decoder");
        check(!audio.get(3).softwareDecoder
                && audio.get(3).label.contains("Default audio decoder"),
            "audio final default decoder");

        // Bitrate clamps: floor for resolution, ceiling for pixels.
        check(Logic.clampVideoBitrate(80_000, 1080, 2340, 30)
                == 400_000, "tiny bitrate raised to 1080 floor");
        check(Logic.clampVideoBitrate(80_000, 720, 1560, 30)
                == 400_000, "tiny bitrate raised to 720 floor");
        // v1.6.1: floor is pixel-rate based, not flat, so an
        // already efficient source is not planned bigger.
        check(Logic.clampVideoBitrate(80_000, 360, 780, 24)
                > 80_000
                && Logic.clampVideoBitrate(80_000, 360, 780, 24)
                < 150_000, "tiny bitrate raised to density floor");
        check(Logic.clampVideoBitrate(50_000_000, 720, 1560, 30)
                < 50_000_000, "absurd bitrate capped");
        check(Logic.clampVideoBitrate(1_500_000, 1080, 2340, 30)
                == 1_500_000, "sane bitrate untouched");
        check(Logic.clampVideoBitrate(0, 720, 1560, 30) >= 400_000,
            "default bitrate sane");
        check(Logic.clampAudioBitrate(320_000) == 320_000,
            "audio 320k is real, not silently capped");
        check(Logic.clampAudioBitrate(32_000) == 32_000,
            "audio 32k floor honoured for target plans");
        check(Logic.clampAudioBitrate(0) == 128_000,
            "audio default 128k");

        // Real failing stage classification, decoder not hidden.
        check("decoder".equals(Logic.classifyExportFailure(
            "ERROR_CODE_DECODING_FAILED",
            "CodecException: decoder configure failed")),
            "decoder failure classified");
        check("decoder".equals(Logic.classifyExportFailure(
            "ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED",
            "NoSupport [sizeAndRate.support, 1080x2340@30]")),
            "size and rate rejection is decoder");
        check("encoder".equals(Logic.classifyExportFailure(
            "ERROR_CODE_ENCODING_FAILED", "encoder start failed")),
            "encoder failure classified");
        check("audio".equals(Logic.classifyExportFailure(
            "ERROR_CODE_AUDIO_PROCESSING_FAILED", "audio")),
            "audio failure classified");
        String decMsg = Logic.exportErrorMessage(
            "ERROR_CODE_DECODING_FAILED", "decoder sizeAndRate");
        check(decMsg.contains("decoder")
                && decMsg.contains("not damaged"),
            "decoder message honest");
        check(!decMsg.contains("ERROR_CODE"),
            "no raw code in decoder message");

        System.out.println("Compress134Test: " + passed + " passed");
    }
}
