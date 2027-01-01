package com.zyro.compress;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Non-exported entry point for update notification taps.
 *
 * MainActivity is exported for share/open-with, so it must never
 * trust update extras arriving directly: any app could forge
 * them and trigger a download or installer prompt. Notification
 * PendingIntents target this activity instead. It is not
 * exported, so only our own notifications can reach it. It
 * forwards to MainActivity with a one-time in-process token that
 * MainActivity consumes and verifies; a forged intent sent
 * straight to MainActivity has no valid token and is ignored.
 */
public final class UpdateTrampolineActivity extends Activity {
    static final String EXTRA_TOKEN = "zyro_update_token";
    private static volatile String pendingToken;

    /** Called by MainActivity: true only for the exact one-time
     *  token this trampoline just issued. Consumes the token. */
    static boolean consumeToken(String token) {
        String expected = pendingToken;
        pendingToken = null;
        return expected != null && expected.equals(token);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent incoming = getIntent();
        String token = java.util.UUID.randomUUID().toString();
        pendingToken = token;
        Intent open = new Intent(this, MainActivity.class);
        if (incoming != null && incoming.getExtras() != null) {
            open.putExtras(incoming.getExtras());
        }
        open.putExtra(EXTRA_TOKEN, token);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(open);
        finish();
    }
}
