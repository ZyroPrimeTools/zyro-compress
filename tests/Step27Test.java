package com.zyro.compress;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Step 27 Activity: ActivityRepository sections,
 *  canonical filter, signed saved total, paging,
 *  signature and wiring. */
public final class Step27Test {
    static int passed = 0;
    static void check(boolean c, String n) {
        if (!c) throw new AssertionError("FAIL: " + n);
        passed++;
    }
    static String read(String p) throws Exception {
        return new String(Files.readAllBytes(Paths.get(p)),
            "UTF-8");
    }
    static ActivityRepository.Item item(int section,
            String tool, String title, long in, long out,
            String key) {
        return new ActivityRepository.Item(section, tool,
            title, "", 1000, in, out, "content://x/" + key,
            null, 0, -1, key);
    }

    public static void main(String[] args) throws Exception {
        // ---- canonical tool key, every section same
        check(ActivityRepository.canonicalTool("Speed", "a.mp4")
            .equals("Video Speed"), "canon speed");
        check(ActivityRepository.canonicalTool("Trim Audio",
            "a.m4a").equals("Audio Cutter"), "canon trim audio");
        check(ActivityRepository.canonicalTool(
            "Video Converter", "a.m4a")
            .equals("Video to Audio"), "canon converter");
        check(ActivityRepository.canonicalTool("Extract Audio",
            "a.m4a").equals("Video to Audio"),
            "canon extract same");
        check(ActivityRepository.canonicalTool("To GIF", "a.gif")
            .equals("GIF"), "canon gif");
        check(ActivityRepository.canonicalTool(null, null)
            .equals("Other"), "canon null other");
        check(ActivityRepository.canonicalTool("Compress",
            "song.m4a").equals("Compress Audio"),
            "canon compress audio by name");
        check(ActivityRepository.canonicalTool("Compress",
            "clip.mp4").equals("Compress Video"),
            "canon compress video by name");

        // ---- snapshot sections, counts, filter
        ActivityRepository.Item running = item(
            ActivityRepository.RUNNING, "Speed", "run.mp4",
            100, 0, "r1");
        List<ActivityRepository.Item> waiting = new ArrayList<>();
        waiting.add(item(ActivityRepository.WAITING,
            "Video Speed", "w1.mp4", 100, 0, "w1"));
        waiting.add(item(ActivityRepository.WAITING,
            "GIF", "w2.mp4", 100, 0, "w2"));
        List<ActivityRepository.Item> failed = new ArrayList<>();
        failed.add(item(ActivityRepository.FAILED,
            "Trim Audio", "f1.m4a", 100, 0, "f1"));
        List<ActivityRepository.Item> done = new ArrayList<>();
        done.add(item(ActivityRepository.DONE,
            "Video Speed", "d1.mp4", 100_000_000,
            40_000_000, "d1"));
        done.add(item(ActivityRepository.DONE,
            "GIF", "d2.gif", 10_000_000, 25_000_000, "d2"));
        done.add(item(ActivityRepository.DONE,
            "Cover", "d3.m4a", 0, 5_000_000, "d3"));

        ActivityRepository.Snapshot all =
            ActivityRepository.build(running, waiting, failed,
                done, "All", false, "", "", "");
        check(all.running.size() == 1, "running 1");
        check(all.waiting.size() == 2, "waiting 2");
        check(all.failed.size() == 1, "failed 1");
        check(all.done.size() == 3, "done 3");
        check(all.total() == 7, "total 7");
        check(all.hasWork(), "has work");
        check(all.tools.get(0).equals("All"), "all first");
        check(all.tools.contains("Video Speed")
            && all.tools.contains("GIF")
            && all.tools.contains("Audio Cutter")
            && all.tools.contains("Cover"), "present tools");
        check(!all.tools.contains("Platform"),
            "absent tool no chip");
        check(all.toolCounts.get("Video Speed") == 3,
            "speed count across sections");
        check(all.toolCounts.get("GIF") == 2, "gif count");

        ActivityRepository.Snapshot speed =
            ActivityRepository.build(running, waiting, failed,
                done, "Video Speed", false, "", "", "");
        check(speed.running.size() == 1
            && speed.waiting.size() == 1
            && speed.failed.isEmpty()
            && speed.done.size() == 1,
            "filter every section");
        check(speed.filter.equals("Video Speed"),
            "filter kept");
        ActivityRepository.Snapshot bogus =
            ActivityRepository.build(running, waiting, failed,
                done, "No Such Tool", false, "", "", "");
        check(bogus.filter.equals("All")
            && bogus.total() == 7, "bogus filter falls to All");
        ActivityRepository.Snapshot empty =
            ActivityRepository.build(null, null, null, null,
                null, false, null, null, null);
        check(empty.total() == 0 && !empty.hasWork()
            && !empty.hasUpdate(), "empty snapshot");

        // ---- signed saved total, unknown excluded
        check(ActivityRepository.totalSavedBytes(done)
            == 45_000_000L, "signed total 60-15");
        check(ActivityRepository.savingKnownCount(done) == 2,
            "unknown excluded");
        check(ActivityRepository.savedLabel(45_000_000)
            .contains("saved"), "saved label");
        check(ActivityRepository.savedLabel(-15_000_000)
            .contains("bigger"), "bigger label honest");
        check(ActivityRepository.savedLabel(0)
            .equals("No size change"), "zero label");
        check(ActivityRepository.savedTotalLabel(done)
            .contains("last 200 finished jobs"),
            "cap label, no lifetime claim");
        List<ActivityRepository.Item> unknown =
            new ArrayList<>();
        unknown.add(item(ActivityRepository.DONE, "Cover",
            "x.m4a", 0, 5_000_000, "x"));
        check(ActivityRepository.savedTotalLabel(unknown)
            .equals("No measured saving yet"),
            "unknown only label");
        check(ActivityRepository.doneSizeLine(done.get(0))
            .contains("saved"), "done line saved");
        check(ActivityRepository.doneSizeLine(done.get(1))
            .contains("bigger"), "done line bigger");
        check(!done.get(2).savingKnown(), "unknown not known");

        // ---- paging hundreds
        List<ActivityRepository.Item> many = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            many.add(item(ActivityRepository.WAITING,
                "Batch", "v" + i + ".mp4", 1, 0, "w" + i));
        }
        check(ActivityRepository.page(many, 30).size() == 30,
            "page 30");
        check(ActivityRepository.hasMore(many, 30),
            "has more");
        check(ActivityRepository.nextShown(30, 500) == 60,
            "next page");
        check(ActivityRepository.nextShown(490, 500) == 500,
            "last page capped");
        check(!ActivityRepository.hasMore(many, 500),
            "no more at end");
        check(ActivityRepository.page(many, 0).isEmpty(),
            "page zero");
        check(ActivityRepository.page(null, 30).isEmpty(),
            "page null");

        // ---- labels
        check(ActivityRepository.sectionTitle(
            ActivityRepository.DONE, 3).contains("Done"),
            "section done");
        check(ActivityRepository.etaLabel(80_000)
            .contains("(estimate)"), "eta estimate labelled");
        check(ActivityRepository.etaLabel(-1)
            .contains("Estimating"), "eta estimating");
        check(Logic.jobTimeLabel(80_000, 1000)
            .contains("(estimate)"), "job card eta estimate");
        check(ActivityRepository.waitingLine(
            waiting.get(0), 0, true).contains("Paused"),
            "waiting paused");
        ActivityRepository.Item missing = done.get(0);
        check(ActivityRepository.missingLine(missing)
            .equals("File deleted or moved: d1.mp4"),
            "missing named");

        // ---- signature: same-size swap / error / done arrival
        String sig1 = ActivityRepository.signature(all,
            true, 40);
        List<ActivityRepository.Item> waitingSwap =
            new ArrayList<>(waiting);
        waitingSwap.set(0, item(ActivityRepository.WAITING,
            "Video Speed", "other.mp4", 100, 0, "wX"));
        ActivityRepository.Snapshot swapped =
            ActivityRepository.build(running, waitingSwap,
                failed, done, "All", false, "", "", "");
        check(!sig1.equals(ActivityRepository.signature(
            swapped, true, 40)), "same-size swap signature");
        List<ActivityRepository.Item> doneMore =
            new ArrayList<>(done);
        doneMore.add(0, item(ActivityRepository.DONE,
            "GIF", "new.gif", 10, 5, "dNew"));
        ActivityRepository.Snapshot arrived =
            ActivityRepository.build(running, waiting, failed,
                doneMore, "All", false, "", "", "");
        check(!sig1.equals(ActivityRepository.signature(
            arrived, true, 40)), "done arrival signature");
        check(!sig1.equals(ActivityRepository.signature(
            all, true, 41)), "progress signature");

        // ---- update + paused preserved in snapshot
        ActivityRepository.Snapshot upd =
            ActivityRepository.build(null, waiting, failed,
                done, "All", true, "Restored after restart.",
                "Update available: v9", "Open Settings");
        check(upd.hasUpdate() && upd.queuePaused
            && upd.pauseReason.contains("Restored"),
            "update and paused preserved");

        // ---- icon per tool
        check(Logic.activityIconForTool("GIF").equals("gif"),
            "icon gif");
        check(Logic.activityIconForTool("Compress Audio")
            .equals("audioCompress"), "icon audio");
        check(Logic.activityIconForTool("Nope")
            .equals("activity"), "icon fallback");
        check(Logic.MAX_FAILED_JOBS == 50, "failed cap 50");

        // ---- wiring
        String screen = read("app/src/main/java/com/zyro/"
            + "compress/ActivityScreen.java");
        String screens = read("app/src/main/java/com/zyro/"
            + "compress/Screens.java");
        String main = read("app/src/main/java/com/zyro/"
            + "compress/MainActivity.java");
        String service = read("app/src/main/java/com/zyro/"
            + "compress/JobService.java");
        String repo = read("app/src/main/java/com/zyro/"
            + "compress/ActivityRepository.java");
        check(!repo.contains("import android"),
            "repository pure java");
        check(screens.contains("return ActivityScreen.view(a);"),
            "activity delegates");
        check(screen.contains("ActivityRepository.build"),
            "screen uses repository");
        check(screen.contains("Clear history")
            && screen.contains("files stay")
            || screen.contains("Files were not deleted"),
            "clear history files stay");
        check(screen.contains("openOutputGallery"),
            "finished opens right player");
        check(screen.contains("Remove from history"),
            "deleted remove record");
        check(screen.contains("Show more"), "paging ui");
        check(screen.contains("Resume queue"), "resume ui");
        check(screen.contains("Cancel all jobs?")
            && screen.contains("files stay untouched"),
            "cancel all confirm scope");
        check(screen.contains("Clear filter"),
            "filter empty clear");
        check(main.contains("failed job(s)"),
            "bell failed description");
        check(screen.contains("Retry all failed"),
            "retry all");
        check(main.contains("showMain(\"Activity\");")
            && !main.contains("Screens.openNotifications"),
            "bell opens activity");
        check(service.contains("EXTRA_OPEN_ACTIVITY"),
            "notification extra");
        check(main.contains("EXTRA_OPEN_ACTIVITY"),
            "notification handled");
        check(main.contains("Restored after restart. ")
            && main.contains("queuePaused = true"),
            "restart waiting paused");
        check(!main.contains("extra job(s) could not be kept"),
            "no silent drop toast");
        check(main.contains("MAX_FAILED_JOBS"),
            "failed cap used");
        check(!screens.contains("recordToolHistory"),
            "fake history writer retired");
        check(screens.contains("signed measured total"),
            "hub signed saved");

        // ---- held version / feed untouched
        String gradle = read("app/build.gradle");
        String manifest = read(
            "app/src/main/AndroidManifest.xml");
        check(gradle.contains("versionCode 166")
            && gradle.contains("1.14.86"), "held version");
        check(manifest.contains("versionCode=\"166\"")
            && manifest.contains("1.14.86"),
            "manifest held");
        check(Logic.CHANGELOG_LINES[12]
            .startsWith("v1.14.74:"), "changelog top");
        check(Logic.CHANGELOG_LINES[12]
            .endsWith("Developer Zayed Ali."),
            "changelog credit");
        check(Logic.CHANGELOG_LINES[13]
            .startsWith("v1.14.73"), "previous kept");
        String feed = read("update.json");
        check(feed.contains("1.14.86")
            && feed.contains("166"), "feed v1.14.86 published");

        System.out.println("Step27Test: " + passed
            + " passed");
    }
}
