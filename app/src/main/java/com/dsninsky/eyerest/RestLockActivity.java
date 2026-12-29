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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class RestLockActivity extends Activity {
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

    private TextView remainingText;
    private TextView snoozeNote;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(R.layout.activity_rest_lock);

        remainingText = findViewById(R.id.restRemaining);
        snoozeNote = findViewById(R.id.snoozeNote);
        progress = findViewById(R.id.restProgress);

        Button snoozeBtn = findViewById(R.id.btnSnooze);
        snoozeBtn.setText(getString(R.string.snooze_btn_format, AppPrefs.snoozeMinutes(this)));

        View.OnClickListener unlock = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bound && service != null) {
                    service.unlock();
                }
            }
        };
        findViewById(R.id.btnUnlock).setOnClickListener(unlock);
        findViewById(R.id.btnCornerUnlock).setOnClickListener(unlock);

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
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        refresh();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresher);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        Toast.makeText(this, R.string.back_hint, Toast.LENGTH_SHORT).show();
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
        if (AppPrefs.phase(this) != AppPrefs.PHASE_LOCKING) {
            finish();
            return;
        }
        int sec = service.remainingSeconds();
        remainingText.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
        int total = service.totalPhaseSeconds();
        progress.setMax(Math.max(1, total));
        progress.setProgress(Math.min(total, sec));
        int count = service.snoozeCount();
        snoozeNote.setText(count > 0
                ? getString(R.string.snooze_note_format, count)
                : "");
    }
}
