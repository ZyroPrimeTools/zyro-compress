package com.zyro.compress;

/** v1.4.0 top audit: touch targets, search, job notification, share. */
public final class TopAudit140Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    public static void main(String[] args) {
        check(Logic.TOUCH_MIN_DP >= 48, "material touch target 48");
        check(Logic.CHIP_HEIGHT_DP >= 44, "chip height");
        check(Logic.FILES_GRID_CHIP_HEIGHT_DP >= 48, "files chip 48");
        check(Logic.matchesQuery("Family trip.mp4", "Platform Pass", ""),
            "empty query matches");
        check(Logic.matchesQuery("Family trip.mp4", "Platform Pass", null),
            "null query matches");
        check(Logic.matchesQuery("Family trip.mp4", "Platform Pass",
            "family"), "name word");
        check(Logic.matchesQuery("Family trip.mp4", "Platform Pass",
            "FAMILY pass"), "multi word case");
        check(!Logic.matchesQuery("Family trip.mp4", "Trim", "pass"),
            "no match");
        check(!Logic.matchesQuery(null, null, "x"), "null safe");
        check("Quick Compress done".equals(
            Logic.jobNotificationTitle("Quick Compress", 1)), "done title");
        check("Batch working".equals(
            Logic.jobNotificationTitle("Batch", 0)), "working title");
        check("Trim could not finish".equals(
            Logic.jobNotificationTitle("Trim", 2)), "failed title");
        check(Logic.jobNotificationBody(100_000_000, 25_000_000, 100)
            .contains("75% smaller"), "body percent");
        check("40% done".equals(
            Logic.jobNotificationBody(100, 0, 40)), "body progress");
        check(Logic.isVideoMime("video/mp4"), "video mime");
        check(Logic.isVideoMime("video/*"), "video wildcard");
        check(!Logic.isVideoMime("image/png"), "image rejected");
        check(!Logic.isVideoMime(null), "null mime rejected");
        System.out.println("TopAudit140Test: " + passed + " passed");
    }
}
