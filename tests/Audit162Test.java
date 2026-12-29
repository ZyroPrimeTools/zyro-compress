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
        check(Logic.platformByName("Telegram Premium").limitBytes() == 4_000_000_000L, "tg premium 4gb");
        check(Logic.platformByName("X").restriction.contains("2:20"), "x duration");
        check(!Logic.platformByName("TikTok").sizeVerified, "tiktok not verified");
        check(!Logic.platformByName("Instagram").sizeVerified, "instagram not verified");
        check(!Logic.platformByName("YT Shorts").sizeVerified, "shorts size not verified");
        check(Logic.platformByName("YT Shorts").restriction.contains("3 min"), "shorts duration");
        check(Logic.platformByName("TikTok").label().contains("target"), "target label");
        check(Logic.platformByName("TikTok").truthLine().contains("NOT VERIFIED"), "truth line");
        String line = Logic.platformStatusLine(true, false, Logic.platformByName("X"));
        check(line.contains("SIZE PASS") && line.contains("FORMAT") && line.contains("RESTRICTIONS"), "status separate");
        String un = Logic.platformStatusLine(true, true, Logic.platformByName("TikTok"));
        check(un.contains("NOT VERIFIED") && !un.contains("SIZE PASS"), "unverified no pass claim");
        check(Logic.capabilityNote(true, 3840, 2160, 60, 100, 40000, true).contains("3840x2160"), "capability note");
        check(Logic.capabilityNote(false, 0, 0, 0, 0, 0, false).contains("not reported"), "capability honest");
        check(Logic.CHANGELOG_LINES[0].startsWith("v1.6.2"), "changelog");
        System.out.println("Audit162Test: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
