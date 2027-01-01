package com.zyro.compress;
/** v1.6.2 ChatGPT audit: platform truth and capability. */
public final class Audit162Test {
    static int passed, failed;
    static void check(boolean ok, String name) {
        if (ok) passed++; else { failed++; System.out.println("FAIL " + name); }
    }
    public static void main(String[] args) {
        check(Logic.platformByName("WhatsApp").limitBytes() == 64_000_000L, "whatsapp media 64");
        check(Logic.platformByName("WhatsApp Document").limitBytes() == 2_000_000_000L, "whatsapp doc 2gb");
        check(Logic.platformByName("WhatsApp").restriction.contains("100 MB fast"),
            "whatsapp fast connection tier disclosed");
        check(Logic.platformByName("Discord").limitBytes() == 20_000_000L,
            "discord free 20mb");
        check(Logic.platformByName("Discord Nitro Basic").limitBytes() == 50_000_000L,
            "discord basic 50mb");
        check(Logic.platformByName("Discord Nitro").limitBytes() == 1_000_000_000L,
            "discord nitro 1gb");
        check(Logic.platformByName("Telegram Premium").limitBytes() == 4_000_000_000L, "tg premium 4gb");
        check(Logic.platformByName("X").restriction.contains("2:20"), "x duration");
        check(!Logic.platformByName("TikTok").sizeVerified, "tiktok not verified");
        check(!Logic.platformByName("Instagram").sizeVerified, "instagram not verified");
        check(!Logic.platformByName("YT Shorts").sizeVerified, "shorts size not verified");
        check(Logic.platformByName("YT Shorts").restriction.contains("3 min"), "shorts duration");
        check(Logic.platformByName("TikTok").label().contains("target"), "target label");
        check(Logic.platformByName("TikTok").truthLine().contains("NOT VERIFIED"), "truth line");
        String line = Logic.platformStatusLine(true, false, Logic.platformByName("WhatsApp"));
        check(line.contains("SIZE PASS") && line.contains("FORMAT") && line.contains("RESTRICTIONS"), "status separate");
        check(line.contains("broad compatibility"), "H.264 compatibility disclosed");
        String un = Logic.platformStatusLine(true, true, Logic.platformByName("TikTok"));
        check(un.contains("NOT VERIFIED") && !un.contains("SIZE PASS"), "unverified no pass claim");
        check(un.contains("compatibility varies"), "H.265 compatibility caveat disclosed");
        check(Logic.capabilityNote(true, 3840, 2160, 60, 100, 40000, true).contains("3840x2160"), "capability note");
        check(Logic.capabilityNote(false, 0, 0, 0, 0, 0, false).contains("not reported"), "capability honest");
        java.util.List<Logic.FallbackStep> fallback =
            Logic.fallbackSteps(true, 0, 0, 100, 1920, 1080, false);
        check(!fallback.get(0).softwareDecoder,
            "first attempt keeps normal decoder selection");
        boolean softwareDecodeRetry = false;
        boolean mutedSoftwareDecodeRetry = false;
        for (Logic.FallbackStep step : fallback) {
            if (step.softwareDecoder && !step.mute) softwareDecodeRetry = true;
            if (step.softwareDecoder && step.mute) mutedSoftwareDecodeRetry = true;
        }
        check(softwareDecodeRetry, "fallback includes software decoder retry");
        check(mutedSoftwareDecodeRetry, "fallback includes muted software decoder retry");
        Logic.FallbackStep finalFallback = fallback.get(fallback.size() - 1);
        check(!finalFallback.softwareDecoder
                && finalFallback.label.contains("default decoder"),
            "last retry restores default hardware-first decoder selection");
        java.util.List<Logic.FallbackStep> audioFallback =
            Logic.fallbackSteps(false, 0, 0, 100, 1920, 1080, true);
        Logic.FallbackStep finalAudio =
            audioFallback.get(audioFallback.size() - 1);
        check(!finalAudio.softwareDecoder
                && finalAudio.label.contains("Default audio decoder"),
            "audio extraction returns to default decoder for final retry");
        String engineNote =
            Logic.fallbackEngineNote(true, true, true, false,
                128_000, 96_000);
        String defaultDecoderNote =
            Logic.fallbackEngineNote(false, true, true, true,
                128_000, 64_000);
        check(engineNote.contains("video encoder remains automatic"),
            "software decoder does not imply software encoder");
        check(engineNote.contains("HDR input interpreted as SDR"),
            "HDR fallback reported");
        check(engineNote.contains("128 to 96 kbps"),
            "audio bitrate fallback reported");
        check(engineNote.contains("visual effects removed"),
            "cleared effects reported");
        check(defaultDecoderNote.contains("hardware-first decoder selection"),
            "final default decoder fallback reported");
        check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"), "changelog");
        System.out.println("Audit162Test: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
