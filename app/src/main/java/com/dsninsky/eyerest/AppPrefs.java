package com.dsninsky.eyerest;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

final class AppPrefs {
    static final String PREF = "eye_rest_prefs";
    static final int PHASE_WAITING = 0;
    static final int PHASE_COUNTDOWN = 1;
    static final int PHASE_LOCKING = 2;
    static final int PHASE_SNOOZED = 3;

    private static final String K_WORK = "work_min";
    private static final String K_COUNTDOWN = "countdown_sec";
    private static final String K_REST = "rest_sec";
    private static final String K_SNOOZE = "snooze_min";
    private static final String K_AUTO_START = "auto_start";
    private static final String K_PHASE = "phase";
    private static final String K_PHASE_START = "phase_start";
    private static final String K_SNOOZE_COUNT = "snooze_count";

    private AppPrefs() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static int workMinutes(Context c) {
        return prefs(c).getInt(K_WORK, 40);
    }

    static int countdownSeconds(Context c) {
        return prefs(c).getInt(K_COUNTDOWN, 10);
    }

    static int restSeconds(Context c) {
        return prefs(c).getInt(K_REST, 60);
    }

    static int snoozeMinutes(Context c) {
        return prefs(c).getInt(K_SNOOZE, 5);
    }

    static boolean autoStart(Context c) {
        return prefs(c).getBoolean(K_AUTO_START, false);
    }

    static void saveSettings(Context c, int work, int countdown, int rest, int snooze, boolean autoStart) {
        prefs(c).edit()
                .putInt(K_WORK, work)
                .putInt(K_COUNTDOWN, countdown)
                .putInt(K_REST, rest)
                .putInt(K_SNOOZE, snooze)
                .putBoolean(K_AUTO_START, autoStart)
                .apply();
    }

    static int phase(Context c) {
        return prefs(c).getInt(K_PHASE, PHASE_WAITING);
    }

    static long phaseStart(Context c) {
        return prefs(c).getLong(K_PHASE_START, SystemClock.elapsedRealtime());
    }

    static int snoozeCount(Context c) {
        return prefs(c).getInt(K_SNOOZE_COUNT, 0);
    }

    static void setPhase(Context c, int phase) {
        prefs(c).edit()
                .putInt(K_PHASE, phase)
                .putLong(K_PHASE_START, SystemClock.elapsedRealtime())
                .apply();
    }

    static void setSnoozeCount(Context c, int count) {
        prefs(c).edit().putInt(K_SNOOZE_COUNT, count).apply();
    }

    static void resetCycle(Context c) {
        prefs(c).edit()
                .putInt(K_PHASE, PHASE_WAITING)
                .putLong(K_PHASE_START, SystemClock.elapsedRealtime())
                .putInt(K_SNOOZE_COUNT, 0)
                .apply();
    }

    // elapsedRealtime resets on reboot, so a saved timestamp larger than the
    // current one means the device restarted and the cycle must start fresh.
    static void fixAfterReboot(Context c, long nowElapsed) {
        long saved = prefs(c).getLong(K_PHASE_START, 0L);
        if (saved > nowElapsed) {
            resetCycle(c);
        }
    }
}
