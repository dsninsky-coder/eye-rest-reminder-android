package com.dsninsky.eyerest;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_NOTIFICATION = 1001;

    private ReminderService service;
    private boolean bound;
    private final Handler handler = new Handler();
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 500L);
        }
    };
    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            service = ((ReminderService.LocalBinder) b).getService();
            bound = true;
            refresh();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            bound = false;
        }
    };

    private TextView statusLabel;
    private TextView statusTime;
    private TextView summaryText;
    private Button btnToggle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusLabel = findViewById(R.id.statusLabel);
        statusTime = findViewById(R.id.statusTime);
        summaryText = findViewById(R.id.summaryText);
        btnToggle = findViewById(R.id.btnToggleService);

        btnToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && service != null) {
                    unbindService(conn);
                    bound = false;
                    service = null;
                    ReminderService.stop(MainActivity.this);
                } else {
                    ReminderService.start(MainActivity.this);
                    bindService();
                }
                refresh();
            }
        });

        findViewById(R.id.btnRemindNow).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && service != null) {
                    service.enterLocking();
                } else {
                    ReminderService.start(MainActivity.this);
                    bindService();
                }
            }
        });

        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });

        ReminderService.start(this);
        bindService();
        requestNotificationPermission();
    }

    private void bindService() {
        if (bound) {
            return;
        }
        bindService(new Intent(this, ReminderService.class), conn, Context.BIND_AUTO_CREATE);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATION
                && (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, R.string.notification_permission_hint, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresher);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (bound) {
            unbindService(conn);
            bound = false;
        }
        super.onDestroy();
    }

    private void refresh() {
        boolean running = ReminderService.isRunning();
        btnToggle.setText(running ? R.string.main_toggle_off : R.string.main_toggle_on);

        int phase = AppPrefs.phase(this);
        int label;
        switch (phase) {
            case AppPrefs.PHASE_COUNTDOWN:
                label = R.string.status_countdown;
                break;
            case AppPrefs.PHASE_LOCKING:
                label = R.string.status_locking;
                break;
            case AppPrefs.PHASE_SNOOZED:
                label = R.string.status_snoozed;
                break;
            default:
                label = R.string.status_waiting;
                break;
        }
        statusLabel.setText(label);

        if (bound && service != null) {
            int sec = service.remainingSeconds();
            statusTime.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
        } else {
            statusTime.setText("--:--");
        }

        summaryText.setText(getString(R.string.main_summary_format,
                AppPrefs.workMinutes(this),
                AppPrefs.countdownSeconds(this),
                AppPrefs.restSeconds(this),
                AppPrefs.snoozeMinutes(this)));
    }
}
