package com.dsninsky.eyerest;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private ReminderService service;
    private boolean bound;
    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            service = ((ReminderService.LocalBinder) b).getService();
            bound = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            bound = false;
        }
    };

    private CheckBox chkAutoStart;
    private EditText inputWork;
    private EditText inputCountdown;
    private EditText inputRest;
    private EditText inputSnooze;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        chkAutoStart = findViewById(R.id.chkAutoStart);
        inputWork = findViewById(R.id.inputWorkMinutes);
        inputCountdown = findViewById(R.id.inputCountdownSeconds);
        inputRest = findViewById(R.id.inputRestSeconds);
        inputSnooze = findViewById(R.id.inputSnoozeMinutes);

        chkAutoStart.setChecked(AppPrefs.autoStart(this));
        inputWork.setText(String.valueOf(AppPrefs.workMinutes(this)));
        inputCountdown.setText(String.valueOf(AppPrefs.countdownSeconds(this)));
        inputRest.setText(String.valueOf(AppPrefs.restSeconds(this)));
        inputSnooze.setText(String.valueOf(AppPrefs.snoozeMinutes(this)));

        findViewById(R.id.btnOpenAppSettings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + getPackageName()));
                try {
                    startActivity(i);
                } catch (Exception ignored) {
                }
            }
        });

        findViewById(R.id.btnSave).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });

        findViewById(R.id.btnCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        bindService(new Intent(this, ReminderService.class), conn, Context.BIND_AUTO_CREATE);
    }

    private void save() {
        int work = parseInt(inputWork);
        int countdown = parseInt(inputCountdown);
        int rest = parseInt(inputRest);
        int snooze = parseInt(inputSnooze);

        if (work < 1 || work > 240
                || countdown < 0 || countdown > 120
                || rest < 10 || rest > 600
                || snooze < 1 || snooze > 120) {
            Toast.makeText(this, R.string.invalid_input, Toast.LENGTH_SHORT).show();
            return;
        }

        AppPrefs.saveSettings(this, work, countdown, rest, snooze, chkAutoStart.isChecked());
        if (bound && service != null) {
            service.refreshSchedule();
        }
        Toast.makeText(this, R.string.saved_toast, Toast.LENGTH_SHORT).show();
        finish();
    }

    private int parseInt(EditText field) {
        try {
            return Integer.parseInt(field.getText().toString().trim());
        } catch (NumberFormatException e) {
            return Integer.MIN_VALUE;
        }
    }

    @Override
    protected void onDestroy() {
        if (bound) {
            unbindService(conn);
            bound = false;
        }
        super.onDestroy();
    }
}
