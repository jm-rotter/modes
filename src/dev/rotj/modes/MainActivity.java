package dev.rotj.modes;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Status page + a few buttons. */
public class MainActivity extends Activity {
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(48, 48, 48, 48);
        status = new TextView(this);
        status.setTextSize(15);
        v.addView(status);
        button(v, "Weekly summary", () -> startActivity(new Intent(this, WeekActivity.class)));
        button(v, "Set home = where I am now", this::setHomeHere);
        button(v, "Pause app blocking for 10 min", () -> {
            Modes.prefs(this).edit().putLong("pause_until", System.currentTimeMillis() + Config.PAUSE_MS).apply();
            refresh();
        });
        button(v, "Test morning wake-up", () -> Modes.morning(this, true));
        button(v, "Refresh", this::refreshLocation);
        ScrollView s = new ScrollView(this);
        s.setFitsSystemWindows(true);
        s.addView(v);
        setContentView(s);
    }

    private void button(LinearLayout v, String text, Runnable r) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setOnClickListener(x -> r.run());
        v.addView(btn);
    }

    @Override protected void onResume() {
        super.onResume();
        Modes.apply(this);
        refreshLocation();
    }

    private void refreshLocation() {
        refresh();
        try {
            getSystemService(LocationManager.class).getCurrentLocation(LocationManager.FUSED_PROVIDER, null,
                    getMainExecutor(), l -> { Modes.onLocation(this, l); refresh(); });
        } catch (SecurityException ignored) {}
    }

    private void setHomeHere() {
        try {
            getSystemService(LocationManager.class).getCurrentLocation(LocationManager.FUSED_PROVIDER, null,
                    getMainExecutor(), l -> {
                        if (l == null || l.getAccuracy() > 150) {
                            Toast.makeText(this, "No accurate fix yet; try again outside or by a window", Toast.LENGTH_LONG).show();
                            return;
                        }
                        Modes.setHome(this, l);
                        Toast.makeText(this, "Home saved", Toast.LENGTH_SHORT).show();
                        refresh();
                    });
        } catch (SecurityException e) {
            Toast.makeText(this, "Location permission missing", Toast.LENGTH_LONG).show();
        }
    }

    private void refresh() {
        var p = Modes.prefs(this);
        int t = Modes.nowMin();
        StringBuilder s = new StringBuilder("MODES\n\n");
        s.append("Place: ").append(Modes.placeName(Modes.place(this)));
        long fix = p.getLong("fix_time", 0);
        if (fix > 0) {
            double lat = Double.longBitsToDouble(p.getLong("fix_lat", 0)), lon = Double.longBitsToDouble(p.getLong("fix_lon", 0));
            s.append(String.format("  (home %.0f m, uni %.0f m, fix %d min ago)",
                    Modes.distHome(this, lat, lon), Modes.distUni(lat, lon), (System.currentTimeMillis() - fix) / 60_000));
        }
        s.append("\nHome is ").append(p.contains("home_lat") ? "set by you" : "the one in Private.java");
        s.append("\n\nNow ").append(Modes.hhmm(t)).append(":");
        if (Modes.isSleep(t)) s.append("\n • Sleep mode (DND, grayscale, apps blocked)");
        if (Modes.isWind(t)) s.append("\n • Wind down (reminders, dark, dim)");
        if (Modes.place(this) == Modes.UNI && !Modes.isSleep(t)) s.append("\n • Uni focus (silent)");
        if (Modes.isHomeFocus(t)) s.append("\n • Focus (apps blocked until 20:30)");
        if (Modes.paused(this)) s.append("\n • Blocking PAUSED");
        s.append("\n\nBlocked: ");
        for (String pkg : Config.DISTRACTING) s.append(Modes.label(this, pkg)).append(", ");
        s.append("+ ").append(String.join(", ", Config.NIGHT_EXTRA.stream().map(x -> Modes.label(this, x)).toList())).append(" at night");

        long ig = Modes.prefs(this).getLong(Insta.CHECK_AT, 0);
        s.append("\n\nInstagram: Following feed on opening; suggested posts snooze ").append(ig <= System.currentTimeMillis()
                ? "is renewed next time you open it" : "next checked " + java.text.DateFormat.getDateInstance().format(ig));
        s.append("\n\nSetup:");
        s.append("\n ").append(ok(a11yOn())).append(" App blocker (accessibility)");
        s.append("\n ").append(ok(getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted())).append(" Do Not Disturb access");
        s.append("\n ").append(ok(granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION))).append(" Background location");
        s.append("\n ").append(ok(granted(Manifest.permission.POST_NOTIFICATIONS))).append(" Notifications");
        s.append("\n ").append(ok(getSystemService(NotificationManager.class).canUseFullScreenIntent())).append(" Full-screen morning alarm");
        s.append("\n ").append(ok(Weekly.allowed(this))).append(" Usage access (weekly summary)");
        status.setText(s);
    }

    private static String ok(boolean b) { return b ? "✓" : "✗"; }
    private boolean granted(String perm) { return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }
    private boolean a11yOn() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName());
    }
}
