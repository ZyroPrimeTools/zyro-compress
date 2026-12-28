package com.zyro.compress;

/** v1.2.0 premium polish: hero social icons, haptics, motion. */
public final class PolishTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Hero card shows social platforms only, never Email.
        Logic.Platform[] social = Logic.socialPlatforms();
        check(social.length == 7, "seven social platforms");
        boolean hasEmail = false;
        boolean hasWhatsApp = false;
        boolean hasTelegram = false;
        for (Logic.Platform p : social) {
            if ("Email".equals(p.name)) hasEmail = true;
            if ("WhatsApp".equals(p.name)) hasWhatsApp = true;
            if ("Telegram".equals(p.name)) hasTelegram = true;
        }
        check(!hasEmail, "email not in hero icons");
        check(hasWhatsApp, "whatsapp in hero icons");
        check(hasTelegram, "telegram in hero icons");
        check(Logic.platformByName("Discord").limitMb == 20,
            "hero tap preselects discord limit");
        check(Logic.platformByName("TikTok").limitMb == 72,
            "hero tap preselects tiktok limit");
        check(Logic.platformByName("Nope") == Logic.PLATFORMS[0],
            "unknown platform falls back safely");
        check(Logic.platformByName(null) == Logic.PLATFORMS[0],
            "null platform falls back safely");

        // One action, one haptic. A second buzz inside the window
        // is the same action and must stay silent.
        check(Logic.shouldEmitHaptic(0, 1000), "first haptic emits");
        check(!Logic.shouldEmitHaptic(1000, 1050),
            "double haptic inside window blocked");
        check(!Logic.shouldEmitHaptic(1000, 1000 + Logic.HAPTIC_DEDUPE_MS - 1),
            "haptic just inside window blocked");
        check(Logic.shouldEmitHaptic(1000, 1000 + Logic.HAPTIC_DEDUPE_MS),
            "haptic after window emits");
        check(Logic.shouldEmitHaptic(1000, 5000),
            "later action haptic emits");

        // Motion stays short and premium, reduced motion is instant.
        check(Logic.motionDurationMs(true, 250) == 0,
            "reduced motion has no travel");
        check(Logic.motionDurationMs(false, 250) == 250,
            "normal motion keeps duration");
        check(Logic.motionDurationMs(false, 40) == 90,
            "motion never too abrupt");
        check(Logic.motionDurationMs(false, 900) == 340,
            "motion never too long");

        System.out.println("PolishTest: " + passed + " passed");
    }
}
