package dev.rotj.modes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires at 07:00 / 20:30 / 21:30 / 22:30 (and on boot / clock change) to switch modes. */
public class AlarmReceiver extends BroadcastReceiver {
    static final String TICK = "dev.rotj.modes.TICK", MORNING = "dev.rotj.modes.MORNING";

    @Override public void onReceive(Context c, Intent i) {
        if (MORNING.equals(i.getAction())) Modes.morning(c, false);
        else Modes.apply(c);
        PendingResult r = goAsync();
        new Thread(() -> {
            try { Weekly.tick(c); } catch (RuntimeException e) { android.util.Log.e(Modes.TAG, "weekly summary", e); } finally { r.finish(); }
        }).start();
    }
}
