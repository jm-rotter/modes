package dev.rotj.modes;

import android.app.Activity;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** The last Maps screen, over the lock screen. A picture, so it does not move; tap to close. */
public class MapActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!MapShot.has()) { Card.show(this); finish(); return; }
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xFF000000);
        ImageView i = new ImageView(this);
        i.setImageBitmap(MapShot.last);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        i.setContentDescription("Your last Google Maps screen");
        f.addView(i, new FrameLayout.LayoutParams(-1, -1));
        long min = (System.currentTimeMillis() - MapShot.at) / 60_000;
        TextView t = new TextView(this);
        t.setText((min < 1 ? "Just now" : min + " min ago") + " · picture, not live · tap to close");
        t.setTextColor(0xFFFFFFFF); t.setTextSize(14); t.setBackgroundColor(0xCC000000);
        int p = Math.round(12 * getResources().getDisplayMetrics().density);
        t.setPadding(p, p, p, p * 3); t.setGravity(android.view.Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
        f.setOnClickListener(x -> finish());
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        f.postDelayed(this::finish, 2 * 60_000L);
        setContentView(f);
    }
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations()) finish(); }
}
