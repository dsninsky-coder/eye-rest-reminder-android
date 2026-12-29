package com.dsninsky.eyerest;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.Locale;

public class ReminderService extends Service {
    private static final String CHANNEL_ID = "eye_rest_channel";
    private static final int NOTIFY_ID = 1001;
    private static boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, 500L);
        }
    };
    private final IBinder binder = new LocalBinder();

    public class LocalBinder extends Binder {
        public ReminderService getService() {
            return ReminderService.this;
        }
    }

    public static void start(Context c) {
        Intent i = new Intent(c, ReminderService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(i);
        } else {
            c.startService(i);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, ReminderService.class));
    }

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        AppPrefs.fixAfterReboot(this, SystemClock.elapsedRealtime());
        ensureChannel();
        startForeground(NOTIFY_ID, buildNotification());
        scheduleAlarm(totalPhaseMs());
        handler.post(ticker);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        AppPrefs.fixAfterReboot(this, SystemClock.elapsedRealtime());
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(ticker);
        running = false;
        super.onDestroy();
    }

    private void tick() {
        long elapsed = SystemClock.elapsedRealtime() - AppPrefs.phaseStart(this);
        int phase = AppPrefs.phase(this);

        if (phase == AppPrefs.PHASE_WAITING && elapsed >= AppPrefs.workMinutes(this) * 60000L) {
            enterCountdown();
        } else if (phase == AppPrefs.PHASE_COUNTDOWN && elapsed >= AppPrefs.countdownSeconds(this) * 1000L) {
            enterLocking();
        } else if (phase == AppPrefs.PHASE_LOCKING && elapsed >= AppPrefs.restSeconds(this) * 1000L) {
            unlock();
        } else if (phase == AppPrefs.PHASE_SNOOZED && elapsed >= AppPrefs.snoozeMinutes(this) * 60000L) {
            enterLocking();
        } else {
            updateNotification();
        }
    }

    public void enterCountdown() {
        if (AppPrefs.countdownSeconds(this) <= 0) {
            enterLocking();
            return;
        }
        AppPrefs.setPhase(this, AppPrefs.PHASE_COUNTDOWN);
        scheduleAlarm(totalPhaseMs());
        openActivity(CountdownActivity.class);
        updateNotification();
    }

    public void enterLocking() {
        AppPrefs.setPhase(this, AppPrefs.PHASE_LOCKING);
        scheduleAlarm(totalPhaseMs());
        openActivity(RestLockActivity.class);
        updateNotification();
    }

    public void unlock() {
        AppPrefs.resetCycle(this);
        scheduleAlarm(totalPhaseMs());
        updateNotification();
    }

    public void snooze() {
        AppPrefs.setSnoozeCount(this, AppPrefs.snoozeCount(this) + 1);
        AppPrefs.setPhase(this, AppPrefs.PHASE_SNOOZED);
        scheduleAlarm(totalPhaseMs());
        Toast.makeText(this,
                getString(R.string.snoozed_toast_format, AppPrefs.snoozeMinutes(this)),
                Toast.LENGTH_SHORT).show();
        updateNotification();
    }

    public void refreshSchedule() {
        scheduleAlarm(totalPhaseMs());
        updateNotification();
    }

    public int remainingSeconds() {
        long elapsed = SystemClock.elapsedRealtime() - AppPrefs.phaseStart(this);
        return (int) Math.max(0L, (totalPhaseMs() - elapsed) / 1000L);
    }

    public int totalPhaseSeconds() {
        return (int) (totalPhaseMs() / 1000L);
    }

    public int snoozeMinutes() {
        return AppPrefs.snoozeMinutes(this);
    }

    public int snoozeCount() {
        return AppPrefs.snoozeCount(this);
    }

    private long totalPhaseMs() {
        switch (AppPrefs.phase(this)) {
            case AppPrefs.PHASE_COUNTDOWN:
                return AppPrefs.countdownSeconds(this) * 1000L;
            case AppPrefs.PHASE_LOCKING:
                return AppPrefs.restSeconds(this) * 1000L;
            case AppPrefs.PHASE_SNOOZED:
                return AppPrefs.snoozeMinutes(this) * 60000L;
            default:
                return AppPrefs.workMinutes(this) * 60000L;
        }
    }

    private void scheduleAlarm(long delayMs) {
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent i = new Intent(this, AlarmReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(this, 0, i, flags);
        long trigger = System.currentTimeMillis() + Math.max(1000L, delayMs);
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
    }

    private void openActivity(Class<?> cls) {
        Intent i = new Intent(this, cls);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(i);
        } catch (Exception ignored) {
            // Android may restrict background Activity starts; the notification
            // remains available as a fallback entry point.
        }
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, phaseActivity());
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        return builder
                .setSmallIcon(R.drawable.ic_eye)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(statusText())
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private Class<?> phaseActivity() {
        switch (AppPrefs.phase(this)) {
            case AppPrefs.PHASE_COUNTDOWN:
                return CountdownActivity.class;
            case AppPrefs.PHASE_LOCKING:
                return RestLockActivity.class;
            default:
                return MainActivity.class;
        }
    }

    private String statusText() {
        int sec = remainingSeconds();
        String time = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
        switch (AppPrefs.phase(this)) {
            case AppPrefs.PHASE_COUNTDOWN:
                return getString(R.string.status_countdown) + " " + time;
            case AppPrefs.PHASE_LOCKING:
                return getString(R.string.status_locking) + " " + time;
            case AppPrefs.PHASE_SNOOZED:
                return getString(R.string.status_snoozed) + " " + time;
            default:
                return getString(R.string.status_waiting) + " " + time;
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIFY_ID, buildNotification());
        }
    }
}
