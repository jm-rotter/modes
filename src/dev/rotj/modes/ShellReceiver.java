package dev.rotj.modes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.util.Log;

/**
 * Commands for adb only (the receiver requires the DUMP permission, which the shell has):
 *   adb shell am broadcast -a dev.rotj.modes.VOLUME --ei music 0 -n dev.rotj.modes/.ShellReceiver
 */
public class ShellReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        AudioManager am = c.getSystemService(AudioManager.class);
        if ("dev.rotj.modes.VOLUME".equals(i.getAction()) && i.hasExtra("music")) {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int v = Math.max(0, Math.min(max, i.getIntExtra("music", 0)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        }
        if ("dev.rotj.modes.SIM".equals(i.getAction())) {
            // --es time HH:MM|off  --es place home|uni|other  --ez quiet true
            String t = i.getStringExtra("time"), p = i.getStringExtra("place");
            if ("off".equals(t)) { Modes.simMin = -1; Modes.simPlace = -1; Modes.quiet = false; }
            else {
                if (t != null) { String[] hm = t.split(":"); Modes.simMin = Integer.parseInt(hm[0]) * 60 + Integer.parseInt(hm[1]); }
                if (p != null) Modes.simPlace = "home".equals(p) ? Modes.HOME : "uni".equals(p) ? Modes.UNI : Modes.OTHER;
                Modes.quiet = i.getBooleanExtra("quiet", true);
            }
            ModesService.lastNudge = 0;
            Modes.apply(c);
        }
        if ("dev.rotj.modes.INSTA".equals(i.getAction()))    // treat the 30-day snooze as run out
            Modes.prefs(c).edit().putLong(Insta.CHECK_AT, 0).apply();
        if ("dev.rotj.modes.SAY".equals(i.getAction()))
            android.widget.Toast.makeText(c, i.getStringExtra("text"), android.widget.Toast.LENGTH_LONG).show();
        if ("dev.rotj.modes.MORNING".equals(i.getAction())) Modes.morning(c, true);
        if ("dev.rotj.modes.MEDITATE".equals(i.getAction()))   // test the 07:00 flow without touching volume
            Modes.startMeditation(c, false);
        String r = "music=" + am.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        Log.i(Modes.TAG, r);
        setResultData(r);
    }
}
