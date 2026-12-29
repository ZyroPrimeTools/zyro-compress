package com.zyro.compress;

/** v1.3.1 ghost/blink policy: opaque content, press bounds, debounce. */
public final class GhostTest {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Content, sheets and pill never fade: alpha always 1.
        check(Logic.CONTENT_ALPHA == 1f, "content fully opaque");
        check(Logic.SHEET_ALPHA == 255, "sheet fully opaque");
        check(Logic.REST_ALPHA == 1f, "rest alpha opaque");
        check(Logic.REST_SCALE == 1f, "rest scale exact");
        check(Logic.REST_TRANSLATION == 0f, "rest translation zero");

        // Navigation travels a few dp only, refresh/reduce instant.
        check(Logic.NAV_TRAVEL_DP > 0 && Logic.NAV_TRAVEL_DP <= 16,
            "nav travel small");
        check(Logic.BACK_TRAVEL_DP > 0 && Logic.BACK_TRAVEL_DP <= 20,
            "back travel small");
        check(Logic.screenMotionMs(true, false) == 0,
            "refresh instant, no fade");
        check(Logic.screenMotionMs(false, true) == 0,
            "reduce motion instant");
        check(Logic.screenMotionMs(false, false) > 0
            && Logic.screenMotionMs(false, false) <= 220,
            "navigation short");

        // Press scale: small controls only, never large cards.
        check(Logic.pressScaleFor(120, 44) == Logic.PRESS_SCALE_SMALL,
            "chip scales gently");
        check(Logic.pressScaleFor(240, 76) == Logic.PRESS_SCALE_SMALL,
            "boundary control scales");
        check(Logic.pressScaleFor(360, 120) == 1f,
            "large card never scales");
        check(Logic.pressScaleFor(360, 56) == 1f,
            "full width row never scales");
        check(Logic.pressScaleFor(180, 108) == 1f,
            "tall tile never scales");
        check(Logic.pressScaleFor(0, 0) == 1f, "unmeasured never scales");
        check(Logic.PRESS_SCALE_SMALL >= 0.98f
            && Logic.PRESS_SCALE_SMALL < 1f,
            "press scale subtle, no blur");

        // Double-tap guard for one-shot actions.
        check(Logic.shouldAcceptTap(0, 1000), "first tap accepted");
        check(!Logic.shouldAcceptTap(1000, 1100),
            "double tap rejected");
        check(!Logic.shouldAcceptTap(1000, 1000 + Logic.TAP_DEBOUNCE_MS - 1),
            "tap inside window rejected");
        check(Logic.shouldAcceptTap(1000, 1000 + Logic.TAP_DEBOUNCE_MS),
            "tap after window accepted");
        check(Logic.TAP_DEBOUNCE_MS >= 300
            && Logic.TAP_DEBOUNCE_MS <= 600,
            "debounce window premium range");

        // Player toggle guard.
        check(Logic.shouldAcceptToggle(0, 500), "first toggle accepted");
        check(!Logic.shouldAcceptToggle(500, 650),
            "double toggle rejected");
        check(Logic.shouldAcceptToggle(500, 500 + Logic.TOGGLE_DEBOUNCE_MS),
            "toggle after window accepted");

        // Nav generation guard still holds.
        check(Logic.navAccept(7, 8), "newer generation wins");
        check(!Logic.navAccept(8, 7), "stale generation rejected");

        System.out.println("GhostTest: " + passed + " passed");
    }
}
