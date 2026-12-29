package com.zyro.compress;

public class Update133Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    public static void main(String[] args) {
        // Banner / Later memory
        check(UpdateLogic.shouldShowBanner(9, 10, -1), "banner newer");
        check(!UpdateLogic.shouldShowBanner(9, 10, 10), "later hides same");
        check(UpdateLogic.shouldShowBanner(9, 11, 10), "newer after later");
        check(!UpdateLogic.shouldShowBanner(10, 10, -1), "same no banner");
        check(!UpdateLogic.shouldShowBanner(10, 9, -1), "older no banner");
        // Just updated once
        check(UpdateLogic.justUpdated(9, 10), "just updated");
        check(!UpdateLogic.justUpdated(10, 10), "not again");
        check(!UpdateLogic.justUpdated(0, 10), "fresh install quiet");
        check(!UpdateLogic.justUpdated(10, 9), "downgrade quiet");
        // Short notes
        String notes = "# Title\n- **Fast** fix\n\nversionCode: 10\n- Second line\n- Third";
        check(UpdateLogic.shortNotes(notes, 2).equals("Title\nFast fix"),
                "short notes clean");
        check(UpdateLogic.shortNotes(null, 2).isEmpty(), "notes null");
        check(UpdateLogic.shortNotes("versionCode: 3", 2).isEmpty(),
                "notes only code");
        // Friendly failures, no raw codes
        for (UpdateLogic.Failure f : UpdateLogic.Failure.values()) {
            String m = UpdateLogic.friendlyFailure(f);
            check(m.length() > 20 && !m.contains("HTTP")
                    && !m.contains("Exception"), "friendly " + f);
        }
        check(UpdateLogic.failureForHttp(403)
                == UpdateLogic.Failure.SERVER_BUSY, "403 busy");
        check(UpdateLogic.failureForHttp(429)
                == UpdateLogic.Failure.SERVER_BUSY, "429 busy");
        check(UpdateLogic.failureForHttp(404)
                == UpdateLogic.Failure.NOT_READY, "404 not ready");
        check(UpdateLogic.failureForHttp(503)
                == UpdateLogic.Failure.SERVER_BUSY, "503 busy");
        // Resume contract
        check(UpdateLogic.rangeHeader(0) == null, "no range fresh");
        check("bytes=521-".equals(UpdateLogic.rangeHeader(521)), "range");
        check(UpdateLogic.appendPartial(206, 521), "206 appends");
        check(!UpdateLogic.appendPartial(200, 521), "200 restarts");
        check(!UpdateLogic.appendPartial(206, 0), "206 no part");
        // Storage guard
        check(UpdateLogic.hasStorage(100L<<20, 3L<<20), "storage ok");
        check(!UpdateLogic.hasStorage(4L<<20, 3L<<20), "storage tight");
        check(!UpdateLogic.hasStorage(0, -1), "storage none");
        // Action labels per state
        check(UpdateLogic.actionLabel("READY", "1.3.3", 100)
                .equals("Install update 1.3.3"), "label ready");
        check(UpdateLogic.actionLabel("AVAILABLE", "1.3.3", -1)
                .equals("Update 1.3.3"), "label available");
        check(UpdateLogic.actionLabel("DOWNLOADING", "1.3.3", 42)
                .contains("42%"), "label downloading");
        check(UpdateLogic.actionLabel("FAILED", "1.3.3", -1)
                .equals("Retry update"), "label failed");
        check(UpdateLogic.actionLabel("IDLE", "", -1)
                .equals("Check for updates"), "label idle");
        System.out.println("Update133Test: " + passed + " passed");
    }
}
