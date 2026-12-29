package com.zyro.compress;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Notification actions that must not open the app: cancel a running
 * update download, or dismiss (Later) one update version. Explicit
 * intents only, receiver is not exported.
 */
public class UpdateActionReceiver extends BroadcastReceiver {
    public static final String ACTION_CANCEL =
            "com.zyro.compress.UPDATE_CANCEL";
    public static final String ACTION_LATER =
            "com.zyro.compress.UPDATE_LATER";
    public static final String EXTRA_CODE = "update_code";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (ACTION_CANCEL.equals(intent.getAction())) {
            Updater.cancelDownload(context);
        } else if (ACTION_LATER.equals(intent.getAction())) {
            int code = intent.getIntExtra(EXTRA_CODE, -1);
            if (code > 0) Updater.dismissVersion(context, code);
            Updater.cancelNotification(context);
        }
    }
}
