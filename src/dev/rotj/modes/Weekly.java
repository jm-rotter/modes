package dev.rotj.modes;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Weekly summary. Android forgets usage events after about ten days, so each finished day is saved as a few totals. */
final class Weekly {
    static final int N_WEEK = 5;
    static final String CH_WEEK = "week", SHOWN = "shown", ACTION = "dev.rotj.modes.WEEK";
    private static final int KEEP_DAYS = 100;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("days", Context.MODE_PRIVATE); }

    static boolean allowed(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static LocalDate monday(LocalDate d) { return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); }
    static long at(LocalDate d, int min) { return d.atStartOfDay().plusMinutes(min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }

    static long nextTime() {
        LocalDate m = monday(LocalDate.now());
        long t = at(m, Config.WEEKLY);
        return t > System.currentTimeMillis() ? t : at(m.plusWeeks(1), Config.WEEKLY);
    }

    /** Every alarm and on boot, off the main thread: save finished days; from Monday morning on, show the summary once. */
    static synchronized void tick(Context c) {
        if (!allowed(c)) return;
        saveDays(c);
        Log.i(Modes.TAG, "days saved: " + prefs(c).getAll().keySet().stream().filter(k -> k.startsWith("2")).sorted().toList());
        String week = monday(LocalDate.now()).toString(), shown = prefs(c).getString(SHOWN, null);
        if (week.equals(shown)) return;
        if (shown != null && LocalDateTime.now().isBefore(monday(LocalDate.now()).atStartOfDay().plusMinutes(Config.WEEKLY))) return;
        prefs(c).edit().putString(SHOWN, week).apply();
        if (shown != null) notifyWeek(c); // the very first time: start with the next Monday
    }

    static synchronized void saveDays(Context c) {
        if (!allowed(c)) return;
        LocalDate today = LocalDate.now();
        SharedPreferences p = prefs(c);
        LocalDate missing = null;
        for (int i = 1; i <= 12; i++) if (!p.contains(today.minusDays(i).toString())) missing = today.minusDays(i);
        if (missing == null) return;
        List<DayStats.Ev> evs = events(c, at(missing, 0) - 6 * 60 * 60_000L, System.currentTimeMillis());
        if (evs.isEmpty()) return;
        Set<String> ignore = ignored(c);
        SharedPreferences.Editor e = p.edit();
        for (LocalDate d = missing; d.isBefore(today); d = d.plusDays(1)) {
            // a day that began before Android's oldest event is incomplete
            if (p.contains(d.toString()) || evs.get(0).t() > at(d, 0)) continue;
            e.putString(d.toString(), DayStats.of(evs, at(d, 0), at(d.plusDays(1), 0), ignore).save());
        }
        String oldest = today.minusDays(KEEP_DAYS).toString();
        for (String k : p.getAll().keySet()) if (k.matches("\\d{4}-.*") && k.compareTo(oldest) < 0) e.remove(k);
        e.apply();
    }

    private static List<DayStats.Ev> events(Context c, long from, long to) {
        List<DayStats.Ev> l = new ArrayList<>();
        UsageEvents ev = c.getSystemService(UsageStatsManager.class).queryEvents(from, to);
        while (ev != null && ev.hasNextEvent()) {
            UsageEvents.Event e = new UsageEvents.Event();
            ev.getNextEvent(e);
            switch (e.getEventType()) {
                case DayStats.RESUMED, DayStats.PAUSED, DayStats.SCREEN_OFF, DayStats.LOCKED, DayStats.UNLOCKED, DayStats.SHUTDOWN ->
                        l.add(new DayStats.Ev(e.getEventType(), e.getPackageName(), e.getClassName(), e.getTimeStamp()));
                default -> {}
            }
        }
        return l;
    }

    /** Home screen and system screens are not "using an app". */
    private static Set<String> ignored(Context c) {
        Set<String> s = new HashSet<>(Set.of("android", "com.android.systemui", c.getPackageName(), "com.jmrotter.daylily"));
        for (var r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY)) s.add(r.activityInfo.packageName);
        return s;
    }

    /** The seven days from this Monday; null = no data for that day. */
    static DayStats[] week(Context c, LocalDate monday) {
        DayStats[] w = new DayStats[7];
        for (int i = 0; i < 7; i++) {
            String s = prefs(c).getString(monday.plusDays(i).toString(), null);
            if (s != null) w[i] = DayStats.load(s);
        }
        return w;
    }

    static void notifyWeek(Context c) {
        DayStats[] w = week(c, monday(LocalDate.now()).minusWeeks(1));
        double u = Summary.mean(w, d -> d.unlocks), wa = Summary.mean(w, Summary::whatsapp);
        if (Double.isNaN(u)) return;
        Modes.channels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 5, new Intent(c, WeekActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        c.getSystemService(NotificationManager.class).notify(N_WEEK, new Notification.Builder(c, CH_WEEK)
                .setSmallIcon(R.drawable.ic_card).setContentTitle("Your week on the phone")
                .setContentText(Math.round(u) + " unlocks and " + Math.round(wa) + " WhatsApp visits a day")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setGroup("week").setContentIntent(pi).setAutoCancel(true).build());
        Log.i(Modes.TAG, "weekly summary shown");
    }

    private Weekly() {}
}
