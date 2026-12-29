package com.zyro.compress;

/** v1.5.2: manual check fresh, latest only with fresh proof. */
public final class Update152Test {
    static int passed = 0;
    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }

    public static void main(String[] args) {
        // The incident: phone on 1.5.0 (15), 1.5.1 (16) published,
        // manual check at 7:24 AM said latest. Manual must bypass
        // the background backoff that kept the cached answer.
        check(UpdateLogic.apiQueryAllowed(1000, 999999, true),
            "manual bypasses rate limit backoff");
        check(!UpdateLogic.apiQueryAllowed(1000, 999999, false),
            "background still backs off");
        check(UpdateLogic.apiQueryAllowed(1000, 0, false),
            "background queries when no backoff");
        check(!UpdateLogic.sendEtag(true),
            "manual sends no ETag, no 304 resurrection");
        check(UpdateLogic.sendEtag(false),
            "background keeps ETag validation");

        // Stale raw plus cached API agreeing on installed version
        // is not proof of latest.
        check(UpdateLogic.checkVerdict(15, 15, false)
                == UpdateLogic.CheckVerdict.UNCONFIRMED,
            "stale agreement never claims latest");
        check(UpdateLogic.checkVerdict(15, 15, true)
                == UpdateLogic.CheckVerdict.UP_TO_DATE,
            "fresh proof confirms latest");
        check(UpdateLogic.checkVerdict(15, 16, false)
                == UpdateLogic.CheckVerdict.UPDATE_AVAILABLE,
            "newer from any source is offered");
        check(UpdateLogic.checkVerdict(15, 16, true)
                == UpdateLogic.CheckVerdict.UPDATE_AVAILABLE,
            "newer fresh is offered");
        check(UpdateLogic.checkVerdict(16, 15, true)
                == UpdateLogic.CheckVerdict.UP_TO_DATE,
            "older remote with fresh proof is up to date");

        check(UpdateLogic.isFreshProof(304, 999),
            "304 validation is fresh proof");
        check(UpdateLogic.isFreshProof(200, 0),
            "200 with no cache age is fresh proof");
        check(!UpdateLogic.isFreshProof(200, 240),
            "200 aged 240s is not fresh proof");
        check(!UpdateLogic.isFreshProof(403, 0),
            "403 is not fresh proof");

        check(UpdateLogic.CONTENTS_API.startsWith(
                "https://api.github.com/repos/"
                + UpdateLogic.REPO + "/contents/update.json"),
            "contents API third source");
        check(UpdateLogic.isAllowedUpdateUrl(
                UpdateLogic.freshUrl(UpdateLogic.CONTENTS_API, 7)),
            "contents URL host allowed");
        check(UpdateLogic.freshUrl(UpdateLogic.CONTENTS_API, 7)
                .contains("&zyro_ts=7"),
            "contents URL cache busts after ref param");
        check(UpdateLogic.UNCONFIRMED_MESSAGE.contains("confirm")
                && !UpdateLogic.UNCONFIRMED_MESSAGE.contains("latest version ("),
            "unconfirmed message is honest");

        System.out.println("Update152Test: " + passed + " passed");
    }
}
