package com.dsninsky.eyerest;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

public class CountdownActivity extends Activity {
    private ReminderService service;
    private boolean bound;
    private final Handler handler = new Handler();
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 250L);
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

    private TextView secondsText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_countdown);

        int density = (int) getResources().getDisplayMetrics().density;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int width = Math.min(screenW - 32, 380 * density);
        getWindow().setLayout(Math.max(240 * density, width), WindowManager.LayoutParams.WRAP_CONTENT);

        secondsText = findViewById(R.id.countdownSeconds);
        Button snoozeBtn = findViewById(R.id.btnSnooze);
        snoozeBtn.setText(getString(R.string.snooze_btn_format, AppPrefs.snoozeMinutes(this)));

        findViewById(R.id.btnStartNow).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && service != null) {
                    service.enterLocking();
                }
            }
        });

        snoozeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && service != null) {
                    service.snooze();
                }
            }
        });

        bindService(new Intent(this, ReminderService.class), conn, Context.BIND_AUTO_CREATE);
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
        if (!bound || service == null) {
            return;
        }
        if (AppPrefs.phase(this) != AppPrefs.PHASE_COUNTDOWN) {
            finish();
            return;
        }
        secondsText.setText(String.valueOf(service.remainingSeconds()));
    }
}
