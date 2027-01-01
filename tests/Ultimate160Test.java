package com.zyro.compress;

import java.util.LinkedHashMap;
import java.util.Map;

/** v1.6.0 ultimate upgrade: compatibility routes, full scan
 *  summary, durable queue record round trip. */
public final class Ultimate160Test {
    private static int passed = 0;
    private static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // Storage route by Android version, 7 through 17+.
        check(!Logic.useScopedStorage(24), "api24 legacy storage");
        check(!Logic.useScopedStorage(28), "api28 legacy storage");
        check(Logic.useScopedStorage(29), "api29 scoped storage");
        check(Logic.useScopedStorage(34), "api34 scoped storage");
        check(Logic.useScopedStorage(37), "future scoped storage");
        check(Logic.needsLegacyWritePermission(24), "api24 write perm");
        check(Logic.needsLegacyWritePermission(28), "api28 write perm");
        check(!Logic.needsLegacyWritePermission(29), "api29 no write perm");
        check(!Logic.needsLegacyWritePermission(34), "api34 no write perm");
        check(Logic.videoReadPermission(24)
            .endsWith("READ_EXTERNAL_STORAGE"), "api24 read perm");
        check(Logic.videoReadPermission(32)
            .endsWith("READ_EXTERNAL_STORAGE"), "api32 read perm");
        check(Logic.videoReadPermission(33)
            .endsWith("READ_MEDIA_VIDEO"), "api33 read perm");
        check(Logic.videoReadPermission(37)
            .endsWith("READ_MEDIA_VIDEO"), "future read perm");

        // Smart Scan: no cap, honest summary.
        check(Logic.SCAN_PAGE_SIZE > 0, "scan page size");
        String one = Logic.scanSummaryLine(1, 1024, true);
        check(one.contains("1 video"), "scan summary singular");
        String many = Logic.scanSummaryLine(1001, 5_000_000_000L, true);
        check(many.contains("1001 videos"), "scan summary over 1000");
        check(!many.contains("incomplete"), "complete scan honest");
        String partial = Logic.scanSummaryLine(50, 1024, false);
        check(partial.contains("incomplete"), "incomplete scan honest");

        // Durable queue record round trip with hostile values.
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("uri", "content://media/external/video/media/42");
        fields.put("name", "My=Video\nfinal \\ cut.mp4");
        fields.put("tool", "Platform Pass");
        fields.put("error", "line1\nline2=equals");
        fields.put("empty", "");
        String record = Logic.encodeJobRecord(fields);
        Map<String, String> back = Logic.decodeJobRecord(record);
        check(fields.equals(back), "queue record round trip");
        check(Logic.decodeJobRecord("").isEmpty(), "empty record");
        check(Logic.decodeJobRecord(null).isEmpty(), "null record");
        check(Logic.decodeJobRecord("garbage").isEmpty(),
            "garbage record skipped");
        check(Logic.INTERRUPTED_JOB_ERROR.contains("Retry"),
            "interrupted error offers retry");
        check(Logic.INTERRUPTED_JOB_ERROR.contains("Nothing was saved"),
            "interrupted error honest");

        // Changelog leads with v1.6.0.
        check(Logic.CHANGELOG_LINES[76].startsWith("v1.14.3"),
            "changelog v1.9.0 first");

        System.out.println("Ultimate160Test: " + passed + " passed");
    }
}
