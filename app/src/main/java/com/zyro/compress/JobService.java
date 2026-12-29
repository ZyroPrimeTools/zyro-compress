package com.zyro.compress;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground service for compression jobs, so a long encode keeps
 * running with a visible notification and a real Cancel action
 * when the user leaves the app. API 35+ uses mediaProcessing for
 * transcoding, with a bounded timeout handler that preserves the
 * waiting queue. Older Android versions use dataSync fallback.
 * The job itself runs in MainActivity's queue; this service only
 * holds the process foreground and shows progress.
 */
public final class JobService extends Service {

    static final String ACTION_CANCEL_CURRENT =
        "com.zyro.compress.CANCEL_CURRENT_JOB";
    static final String ACTION_CANCEL_ALL =
        "com.zyro.compress.CANCEL_ALL_JOBS";
    static final int NOTIFICATION_ID = 7701;
    static final int DONE_NOTIFICATION_ID = 7702;
    private static final String CHANNEL = "compression";

    /** Set by MainActivity while its queue owns the jobs. */
    static volatile Runnable cancelCurrentHandler;
    static volatile Runnable cancelAllHandler;
    static volatile Runnable timeoutHandler;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /**
     * Android 15+ enforces a six-hour rolling limit for mediaProcessing.
     * Stop the queue promptly, persist waiting jobs as cancelled/failed
     * through the activity handler, and stop this service before the
     * system's short timeout grace period expires.
     */
    @Override
    public void onTimeout(int startId, int fgsType) {
        try {
            Runnable timeout = timeoutHandler;
            if (timeout != null) {
                timeout.run();
            } else {
                Runnable cancel = cancelCurrentHandler;
                if (cancel != null) cancel.run();
            }
        } catch (Exception ignored) {
        } finally {
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {}
            stopSelf(startId);
        }
    }

    @Override
    public void onDestroy() {
        // Never leave a stale ongoing notification behind when
        // Android stops the service (timeout, task removal).
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String title = intent != null
            ? intent.getStringExtra("title") : null;
        String body = intent != null
            ? intent.getStringExtra("body") : null;
        int progress = intent != null
            ? intent.getIntExtra("progress", 0) : 0;
        int queued = intent != null
            ? intent.getIntExtra("queued", 0) : 0;
        Notification notification = buildNotification(this,
            title != null ? title : "Zyro Compress working",
            body != null ? body : "Compressing",
            progress, queued);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = Build.VERSION.SDK_INT >= 35
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
                startForeground(NOTIFICATION_ID, notification, type);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (Exception ignored) {
            // If the system refuses foreground here, the job still
            // runs and the plain notification still shows.
            notifyPlain(this, notification);
        }
        return START_NOT_STICKY;
    }

    static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
            context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(
            CHANNEL, "Compression",
            NotificationManager.IMPORTANCE_LOW));
    }

    static Notification buildNotification(Context context, String title,
                                          String body, int progress,
                                          int queued) {
        ensureChannel(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 77,
            open, PendingIntent.FLAG_UPDATE_CURRENT
                | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL)
            : new Notification.Builder(context);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, Math.max(0, Math.min(100, progress)),
                progress <= 0);
        Intent cancel = new Intent(context, JobActionReceiver.class);
        cancel.setAction(ACTION_CANCEL_CURRENT);
        PendingIntent cancelPi = PendingIntent.getBroadcast(context,
            7703, cancel, PendingIntent.FLAG_UPDATE_CURRENT
                | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(android.R.drawable.ic_menu_close_clear_cancel,
            queued > 0 ? "Cancel this job" : "Cancel", cancelPi);
        if (queued > 0) {
            Intent cancelAll = new Intent(context,
                JobActionReceiver.class);
            cancelAll.setAction(ACTION_CANCEL_ALL);
            PendingIntent allPi = PendingIntent.getBroadcast(context,
                7704, cancelAll, PendingIntent.FLAG_UPDATE_CURRENT
                    | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel all", allPi);
        }
        return b.build();
    }

    private static void notifyPlain(Context context,
                                    Notification notification) {
        try {
            NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIFICATION_ID, notification);
        } catch (Exception ignored) {}
    }

    /** Start (or refresh) the foreground service for the queue. */
    static void start(Context context, String title, String body,
                      int progress, int queued) {
        try {
            Intent intent = new Intent(context, JobService.class);
            intent.putExtra("title", title);
            intent.putExtra("body", body);
            intent.putExtra("progress", progress);
            intent.putExtra("queued", queued);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            // Background start refused: plain ongoing notification
            // still carries progress and Cancel.
            notifyPlain(context, buildNotification(context, title,
                body, progress, queued));
        }
    }

    /** Update the running notification in place, no service restart. */
    static void update(Context context, String title, String body,
                       int progress, int queued) {
        notifyPlain(context, buildNotification(context, title, body,
            progress, queued));
    }

    static void stop(Context context) {
        try {
            context.stopService(new Intent(context, JobService.class));
        } catch (Exception ignored) {}
        try {
            NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIFICATION_ID);
        } catch (Exception ignored) {}
    }

    /** Finished or failed note after the queue drains. */
    static void notifyDone(Context context, String title, String body) {
        try {
            ensureChannel(context);
            Intent open = new Intent(context, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(context, 78,
                open, PendingIntent.FLAG_UPDATE_CURRENT
                    | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
            b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(pi)
                .setAutoCancel(true);
            NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(DONE_NOTIFICATION_ID, b.build());
        } catch (Exception ignored) {}
    }
}
