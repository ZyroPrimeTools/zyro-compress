package com.zyro.compress;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Notification Cancel actions for compression jobs. Not exported;
 * only our own foreground notification can reach it.
 */
public final class JobActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (JobService.ACTION_CANCEL_CURRENT.equals(action)) {
            Runnable handler = JobService.cancelCurrentHandler;
            if (handler != null) handler.run();
        } else if (JobService.ACTION_CANCEL_ALL.equals(action)) {
            Runnable handler = JobService.cancelAllHandler;
            if (handler != null) handler.run();
        }
    }
}
