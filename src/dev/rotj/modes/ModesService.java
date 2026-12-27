package dev.rotj.modes;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

/** Always-running core: watches which app is in front, tracks location, nudges at bedtime. */
public class ModesService extends AccessibilityService {
    private LocationManager lm;
    private final LocationListener listener = l -> Modes.onLocation(this, l);
    static long lastNudge;
    private long lastTap, lastBlockToast;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable retry = this::autoplay;
    static ModesService instance;
    private final Insta insta = new Insta(this);

    /** Close the app on screen if it is blocked now. Called when blocking times change and when the screen turns on. */
    void enforceActive() {
        AccessibilityNodeInfo w = getRootInActiveWindow();
        if (w != null && w.getPackageName() != null) enforce(w.getPackageName().toString());
    }

    private boolean enforce(String pkg) {
        String why = Modes.blockReason(this, pkg);
        if (why == null) return false;
        performGlobalAction(GLOBAL_ACTION_HOME);
        long now = System.currentTimeMillis();
        if (now - lastBlockToast > 3000) { Toast.makeText(this, why, Toast.LENGTH_LONG).show(); lastBlockToast = now; }
        return true;
    }

    private final Runnable cardCheck = () -> Card.show(this);

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // these events can arrive late or before the lock state has changed: look once more
            handler.removeCallbacks(cardCheck);
            handler.postDelayed(cardCheck, 1500);
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { Card.post(c); return; } // the lock may follow a moment later
            // just unlocked: the system may still report "locked" for a moment
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction()) && !Modes.quietOn(c)) Card.hide(c); else Card.show(c);
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) insta.unlocked();
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction()) && Modes.morningPending(c)) {
                Modes.startMeditation(c);
                return;
            }
            enforceActive();
            nudge(60_000L);
        }
    };

    private final MapShot maps = new MapShot(this);

    @Override protected void onServiceConnected() {
        Modes.channels(this);
        startLocation();
        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        // exported, because "unlocked" comes from System UI, not the system itself; only the system may send these three
        registerReceiver(screen, f, Context.RECEIVER_EXPORTED);
        instance = this;
        Modes.apply(this);
    }

    private void startLocation() {
        lm = getSystemService(LocationManager.class);
        try {
            Modes.onLocation(this, lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER));
            lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER,
                    new LocationRequest.Builder(5 * 60_000L)
                            .setQuality(LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
                            .setMinUpdateIntervalMillis(60_000L).build(),
                    getMainExecutor(), listener);
            lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER,
                    new LocationRequest.Builder(60_000L).build(), getMainExecutor(), listener);
        } catch (SecurityException | IllegalArgumentException e) {
            Log.e(Modes.TAG, "location unavailable", e);
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        CharSequence p = e.getPackageName();
        if (p == null) return;
        String pkg = p.toString();
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isOtherApp(pkg)) insta.left();
            if (pkg.equals(MapShot.MAPS)) maps.mapsSeen();
            if (enforce(pkg)) return;
            nudge(10 * 60_000L);
        }
        if (pkg.equals(Config.MEDITATION_APP)) autoplay();
        if (pkg.equals(Insta.PKG) && Modes.blockReason(this, pkg) == null) insta.onEvent();
    }

    /** A real app other than Instagram, i.e. not the keyboard, notification shade, system pop-ups or a Modes toast. */
    private boolean isOtherApp(String pkg) {
        if (pkg.equals(Insta.PKG) || pkg.equals(getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) return false;
        String ime = android.provider.Settings.Secure.getString(getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
        return ime == null || !ime.startsWith(pkg + "/");
    }

    /** Bedtime reminder while you're using the phone, at most once per minGap. */
    private void nudge(long minGap) {
        long now = System.currentTimeMillis();
        if (now - lastNudge < minGap) return;
        int t = Modes.nowMin();
        if (Modes.isWind(t)) {
            int left = Config.SLEEP_START - t;
            Modes.remind(this, "🌙 Bedtime in " + left + " min",
                    "It's " + Modes.hhmm(t) + ". Start winding down and put the phone away soon.");
            lastNudge = now;
        } else if (Modes.isSleep(t) && (t >= Config.SLEEP_START || t < Config.WAKE - 30)) {
            Toast.makeText(this, "It's " + Modes.hhmm(t) + ". You should be asleep 🌙", Toast.LENGTH_LONG).show();
            lastNudge = now;
        }
    }

    /** After the 07:00 launch, tap through Config.MORNING_TAPS inside the meditation app. */
    private void autoplay() {
        SharedPreferences sp = Modes.prefs(this);
        long now = System.currentTimeMillis();
        if (now > sp.getLong("morning_until", 0)) return;
        int step = sp.getInt("morning_step", 0);
        if (step >= Config.MORNING_TAPS.length) return;
        // The app doesn't always send events after a tap, so keep polling while the window is open.
        handler.removeCallbacks(retry);
        handler.postDelayed(retry, 1500);
        if (now - lastTap < 1500) return;
        AccessibilityNodeInfo active = getRootInActiveWindow();
        if (active == null || !Config.MEDITATION_APP.contentEquals(active.getPackageName())) return;
        AccessibilityNodeInfo root = active;
        if (root == null) { Log.d(Modes.TAG, "autoplay: no root"); return; }
        String want = Config.MORNING_TAPS[step];
        AccessibilityNodeInfo target = null, fallback = null;
        for (AccessibilityNodeInfo n : find(root, want)) {
            if (!n.isVisibleToUser()) continue;
            if (n.isClickable()) { target = n; break; }        // prefer the tappable card itself
            if (fallback == null) fallback = n;
        }
        if (target == null && fallback != null) {
            target = fallback;
            while (target != null && !target.isClickable()) target = target.getParent();
        }
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastTap = now;
            sp.edit().putInt("morning_step", step + 1).apply();
            Log.i(Modes.TAG, "morning tap " + want);
            return;
        }
        // Not on screen: on the first step a pop-up may be in the way; later steps may need a scroll.
        if (step == 0) {
            for (AccessibilityNodeInfo n : find(root, "Close"))
                if (n.isVisibleToUser() && n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { lastTap = now; return; }
        } else {
            AccessibilityNodeInfo sc = findScrollable(root);
            if (sc != null && sc.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) lastTap = now;
        }
    }

    /** All nodes whose text or content description contains s (case-insensitive), in screen order. */
    private static java.util.List<AccessibilityNodeInfo> find(AccessibilityNodeInfo root, String s) {
        java.util.List<AccessibilityNodeInfo> out = new java.util.ArrayList<>();
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        String want = s.toLowerCase();
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            CharSequence t = n.getText(), d = n.getContentDescription();
            if ((t != null && t.toString().toLowerCase().contains(want))
                    || (d != null && d.toString().toLowerCase().contains(want))) out.add(n);
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch != null) q.add(ch);
            }
        }
        return out;
    }

    private static AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable() && n.isVisibleToUser()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findScrollable(n.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    @Override public void onInterrupt() {}

    @Override public void onDestroy() {
        maps.stop();
        try { unregisterReceiver(screen); } catch (IllegalArgumentException ignored) {}
        if (lm != null) lm.removeUpdates(listener);
        handler.removeCallbacksAndMessages(null);
        insta.stop();
        instance = null;
        super.onDestroy();
    }
}
