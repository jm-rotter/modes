package dev.rotj.modes;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The lock screen card with the Bored, Quiet and Map buttons. None of them needs the phone unlocked. */
public class Card extends BroadcastReceiver {
    static final String QUIET_ON = "quiet_on", QUIET_MORE = "quiet_more", QUIET_OFF = "quiet_off", REPOST = "repost", BORED = "bored", MAP = "map";
    static final int N_CARD = 4;

    @Override public void onReceive(Context c, Intent i) {
        long now = System.currentTimeMillis(), until = Modes.prefs(c).getLong(Modes.QUIET_UNTIL, 0);
        String a = i.getAction();
        if (QUIET_ON.equals(a)) Modes.quietUntil(c, now + Config.QUIET_MS);
        else if (QUIET_MORE.equals(a)) Modes.quietUntil(c, Math.max(now, until) + Config.QUIET_MORE_MS);
        else if (QUIET_OFF.equals(a)) Modes.quietUntil(c, 0);
        else if (BORED.equals(a)) launch(c, BoredActivity.class);
        else if (MAP.equals(a)) launch(c, MapActivity.class);
        else show(c);
    }

    /** A button that opens a screen directly makes Android ask for the PIN first; the accessibility service may open it. */
    private static void launch(Context c, Class<?> a) {
        Context from = ModesService.instance != null ? ModesService.instance : c;
        from.startActivity(new Intent(c, a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Only on the lock screen, or anywhere while Quiet is on (a live card also puts a chip next to the clock). */
    static void show(Context c) {
        if (Modes.quietOn(c) || c.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()) post(c);
        else hide(c);
    }
    static void hide(Context c) { c.getSystemService(NotificationManager.class).cancel(N_CARD); }

    static void post(Context c) {
        boolean quiet = Modes.quietOn(c);
        long until = Modes.prefs(c).getLong(Modes.QUIET_UNTIL, 0);
        Notification.Builder b = new Notification.Builder(c, Modes.CH_CARD)
                .setSmallIcon(R.drawable.ic_card)
                .setContentTitle(quiet ? "Quiet until " + android.text.format.DateFormat.getTimeFormat(c).format(until) : "Before you unlock")
                .setContentText(quiet ? "Calls and Priority people still get through" : "Bored, or need some quiet?")
                .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STATUS)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setLocalOnly(true)
                .setGroup("card") // or Android bundles it with the bedtime reminder and the buttons disappear
                .setDeleteIntent(send(c, REPOST, 20));
        // "Live" card, like navigation: stays on top of the lock screen with its buttons open. Android only lists the top
        // notification there, so a normal one disappears behind every new message. Not allowed with a custom layout.
        android.os.Bundle live = new android.os.Bundle();
        live.putBoolean("android.requestPromotedOngoing", true); // Notification.EXTRA_REQUEST_PROMOTED_ONGOING, API 36
        b.addExtras(live);
        b.addAction(button("Bored", send(c, BORED, 21)));
        b.addAction(quiet ? button("End quiet", send(c, QUIET_OFF, 22)) : button("Quiet 1 h", send(c, QUIET_ON, 24)));
        if (MapShot.has()) b.addAction(button("Map", send(c, MAP, 25)));
        else if (quiet) b.addAction(button("+30 min", send(c, QUIET_MORE, 23)));
        Modes.channels(c);
        c.getSystemService(NotificationManager.class).notify(N_CARD, b.build());
    }

    private static PendingIntent send(Context c, String action, int req) {
        return PendingIntent.getBroadcast(c, req, new Intent(c, Card.class).setAction(action), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static Notification.Action button(String label, PendingIntent p) {
        return new Notification.Action.Builder(null, label, p).setAuthenticationRequired(false).build();
    }
}
