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
        } else if (JobService.ACTION_PAUSE_RESUME.equals(action)) {
            Runnable handler = JobService.pauseResumeHandler;
            if (handler != null) handler.run();
            else {
                // Process was restarted: open the app, the
                // persisted Batch screen offers Resume there.
                Intent open = new Intent(context, MainActivity.class);
                open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                open.putExtra(JobService.EXTRA_OPEN_ACTIVITY,
                    true);
                try { context.startActivity(open); }
                catch (Exception ignored) {}
            }
        } else if (JobService.ACTION_CANCEL_ALL.equals(action)) {
            Runnable handler = JobService.cancelAllHandler;
            if (handler != null) handler.run();
        }
    }
}
