package dev.rotj.modes;

import android.app.AlarmManager;
import android.app.AutomaticZenRule;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.service.notification.Condition;
import android.service.notification.ZenDeviceEffects;
import android.service.notification.ZenPolicy;
import android.util.Log;
import java.util.Calendar;

/** Shared logic: where you are, what time it is, which modes should be on. */
final class Modes {
    static final String TAG = "Modes";
    static final int OTHER = 0, HOME = 1, UNI = 2;
    static final String CH_REMIND = "remind", CH_MORNING = "morning", CH_INSTA = "insta";
    static final int N_REMIND = 1, N_MORNING = 2, N_INSTA = 3;
    static final String SLEEP = "sleep", WIND = "wind", FOCUS = "uni", QUIET = "quiet";
    static final String CH_CARD = "card", QUIET_UNTIL = "quiet_until";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("modes", Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- time
    // Demo overrides (in memory only, set via adb; gone when the process restarts).
    static volatile int simMin = -1, simPlace = -1;
    static volatile boolean quiet;

    static int nowMin() {
        if (simMin >= 0) return simMin;
        Calendar k = Calendar.getInstance();
        return k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
    }
    static boolean isSleep(int t) { return t >= Config.SLEEP_START || t < Config.WAKE; }
    static boolean isWind(int t) { return t >= Config.WIND_START && t < Config.SLEEP_START; }
    static boolean isHomeFocus(int t) { return t >= Config.WAKE && t < Config.HOME_FREE; }
    static String hhmm(int t) { return String.format("%02d:%02d", t / 60, t % 60); }

    // ---------------------------------------------------------------- place
    static double[] home(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("home_lat")) return new double[]{
                Double.longBitsToDouble(p.getLong("home_lat", 0)),
                Double.longBitsToDouble(p.getLong("home_lon", 0))};
        return new double[]{Config.HOME_LAT, Config.HOME_LON};
    }

    static void setHome(Context c, Location l) {
        prefs(c).edit()
                .putLong("home_lat", Double.doubleToLongBits(l.getLatitude()))
                .putLong("home_lon", Double.doubleToLongBits(l.getLongitude()))
                .putInt("place", OTHER).apply();
        onLocation(c, l);
    }

    static float dist(double a, double b, double c, double d) {
        float[] r = new float[1];
        Location.distanceBetween(a, b, c, d, r);
        return r[0];
    }
    static float distHome(Context c, double lat, double lon) {
        double[] h = home(c);
        return dist(lat, lon, h[0], h[1]);
    }
    static float distUni(double lat, double lon) { return dist(lat, lon, Config.UNI_LAT, Config.UNI_LON); }

    static int place(Context c) { return simPlace >= 0 ? simPlace : prefs(c).getInt("place", OTHER); }
    static String placeName(int p) { return p == HOME ? "Home" : p == UNI ? "Uni" : "Elsewhere"; }

    static void onLocation(Context c, Location l) {
        if (l == null || (l.hasAccuracy() && l.getAccuracy() > Config.MAX_ACCURACY_M)) return;
        double lat = l.getLatitude(), lon = l.getLongitude();
        int cur = place(c), next;
        if (distHome(c, lat, lon) < Config.HOME_RADIUS_M + (cur == HOME ? Config.EXIT_MARGIN_M : 0)) next = HOME;
        else if (distUni(lat, lon) < Config.UNI_RADIUS_M + (cur == UNI ? Config.EXIT_MARGIN_M : 0)) next = UNI;
        else next = OTHER;
        prefs(c).edit().putInt("place", next)
                .putLong("fix_time", System.currentTimeMillis())
                .putLong("fix_lat", Double.doubleToLongBits(lat))
                .putLong("fix_lon", Double.doubleToLongBits(lon)).apply();
        if (next != cur) {
            Log.i(TAG, "place " + placeName(cur) + " -> " + placeName(next));
            apply(c);
        }
    }

    // ---------------------------------------------------------------- blocking
    static boolean paused(Context c) { return System.currentTimeMillis() < prefs(c).getLong("pause_until", 0); }

    /** Why this app may not be opened right now, or null if it may. */
    static String blockReason(Context c, String pkg) {
        if (pkg == null || paused(c)) return null;
        int t = nowMin();
        boolean distracting = Config.DISTRACTING.contains(pkg);
        if (isSleep(t) && (distracting || Config.NIGHT_EXTRA.contains(pkg)))
            return label(c, pkg) + " is blocked until " + hhmm(Config.WAKE) + ". Time to sleep 🌙";
        if (distracting && isHomeFocus(t))   // everywhere, not only at home
            return label(c, pkg) + " unlocks at " + hhmm(Config.HOME_FREE);
        return null;
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    // ---------------------------------------------------------------- modes (Settings → Modes)
    static void apply(Context c) {
        int t = nowMin();
        boolean sleep = isSleep(t);
        setMode(c, SLEEP, sleep);
        setMode(c, WIND, isWind(t));
        setMode(c, FOCUS, place(c) == UNI && !sleep);
        setMode(c, QUIET, System.currentTimeMillis() < prefs(c).getLong(QUIET_UNTIL, 0));
        schedule(c);
        Card.show(c);
        ModesService s = ModesService.instance;
        if (s != null) s.enforceActive();
    }

    /** Quiet button: until this time, 0 = end now. The alarm at that time runs apply(), which switches it off. */
    static void quietUntil(Context c, long until) {
        prefs(c).edit().putLong(QUIET_UNTIL, until).remove("state_" + QUIET).apply();
        apply(c);
    }
    /** Also false if you switched the mode off by hand in Settings. */
    static boolean quietOn(Context c) {
        if (System.currentTimeMillis() >= prefs(c).getLong(QUIET_UNTIL, 0)) return false;
        String id = prefs(c).getString("rule_" + QUIET, null);
        return id != null && c.getSystemService(NotificationManager.class).getAutomaticZenRuleState(id) == Condition.STATE_TRUE;
    }

    static Uri cond(String key) { return Uri.parse("condition://dev.rotj.modes/" + key); }

    /** Turns a mode on/off, but only on transitions, so turning one off by hand sticks until the next change. */
    static void setMode(Context c, String key, boolean on) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        String id = ruleId(c, nm, key);
        if (id == null) return;
        SharedPreferences p = prefs(c);
        String k = "state_" + key;
        if (p.contains(k) && p.getBoolean(k, false) == on) return;
        int src = FOCUS.equals(key) ? Condition.SOURCE_CONTEXT : Condition.SOURCE_SCHEDULE;
        nm.setAutomaticZenRuleState(id, new Condition(cond(key), on ? "On" : "Off",
                on ? Condition.STATE_TRUE : Condition.STATE_FALSE, src));
        p.edit().putBoolean(k, on).apply();
        Log.i(TAG, key + " -> " + on);
    }

    static String ruleId(Context c, NotificationManager nm, String key) {
        if (!nm.isNotificationPolicyAccessGranted()) return null;
        SharedPreferences p = prefs(c);
        String id = p.getString("rule_" + key, null);
        if (id != null && nm.getAutomaticZenRule(id) != null) return id;
        try {
            id = nm.addAutomaticZenRule(buildRule(c, key));
            p.edit().putString("rule_" + key, id).remove("state_" + key).apply();
            return id;
        } catch (RuntimeException e) {
            Log.e(TAG, "cannot create mode " + key, e);
            return null;
        }
    }

    static AutomaticZenRule buildRule(Context c, String key) {
        ComponentName cfg = new ComponentName(c, MainActivity.class);
        AutomaticZenRule.Builder b;
        switch (key) {
            case SLEEP:
                b = new AutomaticZenRule.Builder("Sleep", cond(key))
                        .setType(AutomaticZenRule.TYPE_SCHEDULE_TIME)
                        .setTriggerDescription(hhmm(Config.SLEEP_START) + "–" + hhmm(Config.WAKE))
                        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        .setZenPolicy(new ZenPolicy.Builder()
                                .disallowAllSounds()
                                .allowAlarms(true).allowMedia(true)
                                .allowCalls(ZenPolicy.PEOPLE_TYPE_STARRED).allowRepeatCallers(true)
                                .hideAllVisualEffects().build())
                        .setDeviceEffects(new ZenDeviceEffects.Builder()
                                .setShouldDisplayGrayscale(true).setShouldDimWallpaper(true)
                                .setShouldUseNightMode(true).setShouldSuppressAmbientDisplay(true).build());
                break;
            case WIND:
                b = new AutomaticZenRule.Builder("Wind down", cond(key))
                        .setType(AutomaticZenRule.TYPE_SCHEDULE_TIME)
                        .setTriggerDescription(hhmm(Config.WIND_START) + "–" + hhmm(Config.SLEEP_START))
                        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                        .setDeviceEffects(new ZenDeviceEffects.Builder()
                                .setShouldUseNightMode(true).setShouldDimWallpaper(true).build());
                break;
            case QUIET:
                b = new AutomaticZenRule.Builder("Quiet", cond(key))
                        .setType(AutomaticZenRule.TYPE_OTHER)
                        .setTriggerDescription("Quiet button on the lock screen")
                        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        // notifications stay in the list, or the card with "End quiet" would vanish too
                        .setZenPolicy(new ZenPolicy.Builder()
                                .disallowAllSounds()
                                .allowAlarms(true).allowMedia(true)
                                .allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).allowRepeatCallers(true)
                                .allowConversations(ZenPolicy.CONVERSATION_SENDERS_IMPORTANT)
                                .hideAllVisualEffects().showInNotificationList(true).build());
                break;
            default: // FOCUS
                b = new AutomaticZenRule.Builder("Uni focus", cond(key))
                        .setType(AutomaticZenRule.TYPE_OTHER)
                        .setTriggerDescription("At uni")
                        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        .setZenPolicy(new ZenPolicy.Builder()
                                .disallowAllSounds()
                                .allowAlarms(true).allowMedia(true)
                                .allowCalls(ZenPolicy.PEOPLE_TYPE_STARRED).allowRepeatCallers(true)
                                .showAllVisualEffects().build());
        }
        return b.setConfigurationActivity(cfg).setManualInvocationAllowed(true).build();
    }

    // ---------------------------------------------------------------- alarms
    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        long next = Long.MAX_VALUE;
        for (int m : new int[]{Config.WAKE, Config.HOME_FREE, Config.WIND_START, Config.SLEEP_START})
            next = Math.min(next, nextAt(m));
        long q = prefs(c).getLong(QUIET_UNTIL, 0);
        if (q > System.currentTimeMillis()) next = Math.min(next, q);
        setAlarm(c, am, 1, AlarmReceiver.TICK, next);
        setAlarm(c, am, 2, AlarmReceiver.MORNING, nextAt(Config.WAKE));
        setAlarm(c, am, 4, Weekly.ACTION, Weekly.nextTime());
    }

    static long nextAt(int m) {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, m / 60);
        k.set(Calendar.MINUTE, m % 60);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_YEAR, 1);
        return k.getTimeInMillis();
    }

    static void setAlarm(Context c, AlarmManager am, int req, String action, long at) {
        PendingIntent pi = PendingIntent.getBroadcast(c, req,
                new Intent(c, AlarmReceiver.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    // ---------------------------------------------------------------- morning + notifications
    static void morning(Context c, boolean force) {
        apply(c);
        if (!force && place(c) != HOME) {
            Log.i(TAG, "morning: not home, no meditation");
            return;
        }
        // Until 10:00 (or 3 h), the first unlock starts the meditation.
        prefs(c).edit().putLong("morning_pending_until", System.currentTimeMillis() + Config.MORNING_PENDING_MS).apply();
        channels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 3,
                new Intent(c, MorningActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CH_MORNING)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Good morning ☀")
                .setContentText("Unlock to start your wake-up meditation")
                .setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(pi, true).setContentIntent(pi).setAutoCancel(true).build();
        c.getSystemService(NotificationManager.class).notify(N_MORNING, n);
        // A full-screen intent only shows as a banner when the phone is already unlocked: open the screen directly.
        if (!c.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked())
            c.startActivity(new Intent(c, MorningActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    static boolean morningPending(Context c) {
        return System.currentTimeMillis() < prefs(c).getLong("morning_pending_until", 0);
    }

    /** Opens the meditation app; the accessibility service then taps through Config.MORNING_TAPS. */
    static void startMeditation(Context c) { startMeditation(c, true); }

    static void startMeditation(Context c, boolean setVolume) {
        if (setVolume && !quiet) c.getSystemService(android.media.AudioManager.class)
                .setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Config.MORNING_VOLUME, 0);
        prefs(c).edit().remove("morning_pending_until")
                .putLong("morning_until", System.currentTimeMillis() + Config.MORNING_WINDOW_MS)
                .putInt("morning_step", 0).apply();
        c.getSystemService(NotificationManager.class).cancel(N_MORNING);
        Intent i = c.getPackageManager().getLaunchIntentForPackage(Config.MEDITATION_APP);
        // CLEAR_TASK: start from the app's home screen, not wherever it was left.
        if (i != null) c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Log.i(TAG, "meditation started");
    }

    static void remind(Context c, String title, String text) {
        channels(c);
        Notification n = new Notification.Builder(c, CH_REMIND)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title).setContentText(text)
                .setGroup("remind").setTimeoutAfter(10 * 60_000L).setAutoCancel(true).build();
        c.getSystemService(NotificationManager.class).notify(N_REMIND, n);
    }

    static void instaProblem(Context c, String title, String text) {
        channels(c);
        c.getSystemService(NotificationManager.class).notify(N_INSTA, new Notification.Builder(c, CH_INSTA)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).build());
    }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_REMIND, "Bedtime reminders", NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel m = new NotificationChannel(CH_MORNING, "Morning meditation", NotificationManager.IMPORTANCE_HIGH);
        m.setSound(null, null);
        nm.createNotificationChannel(m);
        // default importance without a sound: this phone hides silent notifications on the lock screen
        NotificationChannel k = new NotificationChannel(CH_CARD, "Lock screen buttons", NotificationManager.IMPORTANCE_DEFAULT);
        k.setSound(null, null);
        k.setShowBadge(false);
        nm.createNotificationChannel(k);
        nm.createNotificationChannel(new NotificationChannel(Weekly.CH_WEEK, "Weekly summary", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_INSTA, "Instagram helper problems", NotificationManager.IMPORTANCE_DEFAULT));
    }

    private Modes() {}
}
