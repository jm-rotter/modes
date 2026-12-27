package dev.rotj.modes;

import android.app.Activity;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 07:00 screen over the lock screen: soft chime, then unlock → Healthy Minds opens and starts. */
public class MorningActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer chime;
    private int plays;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setPadding(64, 64, 64, 64);
        v.setBackgroundColor(Color.rgb(12, 40, 70));
        TextView t = new TextView(this);
        t.setText("Good morning ☀\n\nUnlock to start your meditation");
        t.setTextColor(Color.WHITE);
        t.setTextSize(26);
        t.setGravity(Gravity.CENTER);
        v.addView(t);
        Button start = new Button(this);
        start.setText("Start meditation");
        start.setOnClickListener(x -> unlockAndStart());
        v.addView(start);
        Button later = new Button(this);
        later.setText("Not today");
        later.setOnClickListener(x -> {
            Modes.prefs(this).edit().remove("morning_pending_until").apply();
            done();
        });
        v.addView(later);
        setContentView(v);

        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km.isKeyguardLocked()) { if (!Modes.quiet) playChime(); }
        else if (Modes.quiet) h.postDelayed(this::unlockAndStart, 4000);   // demo: let the screen be seen
        else unlockAndStart();
    }

    private void playChime() {
        if (plays++ >= 12) return;
        try {
            chime = new MediaPlayer();
            chime.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            chime.setDataSource(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            chime.setVolume(0.5f, 0.5f);
            chime.setOnCompletionListener(m -> { m.release(); chime = null; h.postDelayed(this::playChime, 15_000); });
            chime.prepare();
            chime.start();
        } catch (Exception ignored) {}
    }

    private void unlockAndStart() {
        getSystemService(KeyguardManager.class).requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { launchMeditation(); }
        });
        if (!getSystemService(KeyguardManager.class).isKeyguardLocked()) launchMeditation();
    }

    private boolean launched;
    private void launchMeditation() {
        if (launched) return;
        launched = true;
        // The service may already have started it on unlock (USER_PRESENT); don't start twice.
        if (Modes.morningPending(this)) Modes.startMeditation(this);
        done();
    }

    private void done() {
        h.removeCallbacksAndMessages(null);
        if (chime != null) { chime.release(); chime = null; }
        getSystemService(NotificationManager.class).cancel(Modes.N_MORNING);
        finish();
    }

    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (chime != null) { chime.release(); chime = null; }
        super.onDestroy();
    }
}
