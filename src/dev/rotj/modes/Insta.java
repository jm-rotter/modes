package dev.rotj.modes;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps suggested posts out of Instagram. Each time you open it and the home feed shows:
 *  1. if the 30-day "Snooze suggested posts in feed" has run out, turn it on again (Profile → Options → Content preferences);
 *  2. switch to the Following feed.
 * Every step looks at what is on screen now, so an interrupted run just times out. It only taps controls it recognises.
 */
final class Insta {
    static final String PKG = "com.instagram.android";
    static final String CHECK_AT = "ig_snooze_check", FAILS = "ig_following_fails";
    private static final int IDLE = 0, SNOOZE = 1, RETURN = 2, FOLLOWING = 3;
    private static final long STEP_MS = 900, POLL_MS = 400;

    private final ModesService s;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private int goal = IDLE;
    private boolean fresh = true;      // a new visit whose home feed we have not handled yet
    private long awaySince, deadline, lastAct;
    private boolean toggled;

    Insta(ModesService s) { this.s = s; }

    /** Another app came to the front (not the keyboard, notification shade or Modes itself). */
    void left() { if (awaySince == 0) awaySince = System.currentTimeMillis(); }

    /** Phone unlocked: treat as a new visit. */
    void unlocked() { if (goal == IDLE) fresh = true; }

    void stop() { h.removeCallbacksAndMessages(null); goal = IDLE; }

    /** Any event from Instagram while it is allowed. */
    void onEvent() {
        long now = System.currentTimeMillis();
        if (awaySince != 0) {
            fresh = true;      // however short: a restarted Instagram is back on the normal feed
            awaySince = 0;
        }
        if (!fresh || goal != IDLE) return;
        AccessibilityNodeInfo root = root();
        if (root == null) return;
        if (onFollowing(root)) { fresh = false; return; }
        if (id(root, "title_logo") == null) return;      // opened on a message, profile...: wait for the home feed
        fresh = false;
        if (Config.IG_SNOOZE && now >= Modes.prefs(s).getLong(CHECK_AT, 0)) { toggled = false; begin(SNOOZE, 30_000L); }
        else following();
    }

    private void following() { if (Config.IG_FOLLOWING) begin(FOLLOWING, 10_000L); else goal = IDLE; }

    private void begin(int g, long ms) {
        goal = g;
        deadline = System.currentTimeMillis() + ms;
        Log.i(Modes.TAG, "insta goal " + g);
        h.removeCallbacks(tick);
        h.postDelayed(tick, POLL_MS);
    }

    private AccessibilityNodeInfo root() {
        AccessibilityNodeInfo r = s.getRootInActiveWindow();
        return r != null && PKG.contentEquals(String.valueOf(r.getPackageName())) ? r : null;
    }

    private void tick() {
        if (goal == IDLE) return;
        long now = System.currentTimeMillis();
        if (awaySince != 0 && root() != null) awaySince = 0;     // late event from the app before: Instagram is in front
        if (now - awaySince > 2000 && awaySince != 0 || Modes.blockReason(s, PKG) != null) {   // you left: try next time
            Log.i(Modes.TAG, "insta goal " + goal + " interrupted");
            goal = IDLE;
            fresh = true;
            return;
        }
        if (now > deadline) { timeout(); return; }
        h.postDelayed(tick, POLL_MS);
        if (now - lastAct < STEP_MS) return;
        AccessibilityNodeInfo r = root();
        if (r == null) return;
        if (goal == SNOOZE) snooze(r);
        else if (goal == RETURN) goHome(r);
        else if (goal == FOLLOWING) follow(r);
    }

    private void timeout() {
        int g = goal;
        Log.w(Modes.TAG, "insta goal " + g + " timed out");
        SharedPreferences p = Modes.prefs(s);
        if (g == SNOOZE) {
            p.edit().putLong(CHECK_AT, System.currentTimeMillis() + Config.IG_RECHECK_MS).apply();
            Modes.instaProblem(s, "Couldn't renew the suggested posts snooze",
                    "Turn it on in Instagram → Settings → Content preferences. Modes tries again tomorrow.");
            begin(RETURN, 10_000L);
            return;
        }
        goal = IDLE;
        if (g == RETURN) return;
        int n = p.getInt(FAILS, 0) + 1;
        p.edit().putInt(FAILS, n).apply();
        if (n == 3) Modes.instaProblem(s, "Couldn't open the Following feed",
                "Failed 3 times in a row. Instagram's layout may have changed, so Modes needs an update.");
    }

    // ---------------------------------------------------------------- steps
    private void snooze(AccessibilityNodeInfo r) {
        AccessibilityNodeInfo row = null;
        for (AccessibilityNodeInfo n : all(r))
            if (n.getContentDescription() != null && shown(n)
                    && n.getContentDescription().toString().startsWith("Snooze suggested posts in feed")) { row = n; break; }
        if (row != null) {
            AccessibilityNodeInfo sw = switchBeside(r, row);
            if (sw == null) return;
            if (sw.isChecked()) {
                // Already on without us: we don't know when it ends, so look again in a week.
                long next = System.currentTimeMillis() + (toggled ? Config.IG_SNOOZE_MS : Config.IG_UNKNOWN_MS);
                Modes.prefs(s).edit().putLong(CHECK_AT, next).apply();
                Log.i(Modes.TAG, "insta snooze on, renewed=" + toggled);
                begin(RETURN, 10_000L);
            } else if (!toggled) {
                toggled = tap(sw);
            }
            return;
        }
        if (text(r, "Settings and activity") != null) {
            AccessibilityNodeInfo item = text(r, "Content preferences");
            if (item != null) { tap(item); return; }
            AccessibilityNodeInfo list = lastScrollable(r);
            if (list != null && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) lastAct = System.currentTimeMillis();
            return;
        }
        AccessibilityNodeInfo tab = id(r, "profile_tab");
        if (tab == null) return;
        if (!tab.isSelected()) { tap(tab); return; }
        AccessibilityNodeInfo menu = desc(r, "Options");
        if (menu != null) tap(menu);
    }

    private void goHome(AccessibilityNodeInfo r) {
        if (id(r, "title_logo") != null) { following(); return; }
        AccessibilityNodeInfo tab = id(r, "feed_tab");
        if (tab != null) tap(tab);
        else { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); lastAct = System.currentTimeMillis(); }
    }

    private void follow(AccessibilityNodeInfo r) {
        if (onFollowing(r)) {
            goal = IDLE;
            Modes.prefs(s).edit().putInt(FAILS, 0).apply();
            Log.i(Modes.TAG, "insta following feed open");
            return;
        }
        for (AccessibilityNodeInfo n : all(r))
            if (isId(n, "context_menu_item") && is(n.getContentDescription(), "Following") && shown(n)) { tap(n); return; }
        AccessibilityNodeInfo logo = id(r, "title_logo");
        if (logo != null) tap(logo);
    }

    // ---------------------------------------------------------------- finding and tapping
    private static boolean onFollowing(AccessibilityNodeInfo r) {
        AccessibilityNodeInfo t = id(r, "action_bar_title");
        return t != null && is(t.getText(), "Following");
    }

    /** The switch centred on this row. "Reset suggested content" is right below, so it must match. */
    private static AccessibilityNodeInfo switchBeside(AccessibilityNodeInfo r, AccessibilityNodeInfo row) {
        Rect l = bounds(row);
        for (AccessibilityNodeInfo n : all(r)) {
            Rect b = bounds(n);
            if (n.isCheckable() && shown(n) && b.centerY() > l.top && b.centerY() < l.bottom && b.left >= l.right) return n;
        }
        return null;
    }

    private boolean tap(AccessibilityNodeInfo n) {
        lastAct = System.currentTimeMillis();
        Log.i(Modes.TAG, "insta tap " + n.getViewIdResourceName() + " / " + n.getText() + " / " + n.getContentDescription());
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            // Only a parent about the size of the control itself, never a whole screen.
            if (p != n && bounds(p).height() > 2 * bounds(n).height()) break;
            if (p.isClickable() && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        Rect b = bounds(n);
        Path path = new Path();
        path.moveTo(b.centerX(), b.centerY());
        return s.dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build(), null, null);
    }

    private static List<AccessibilityNodeInfo> all(AccessibilityNodeInfo r) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(r);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            out.add(n);
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return out;
    }

    private static Rect bounds(AccessibilityNodeInfo n) { Rect b = new Rect(); n.getBoundsInScreen(b); return b; }
    private static boolean shown(AccessibilityNodeInfo n) { return n.isVisibleToUser() && !bounds(n).isEmpty(); }
    private static boolean is(CharSequence a, String b) { return a != null && b.contentEquals(a); }
    private static boolean isId(AccessibilityNodeInfo n, String id) { return (PKG + ":id/" + id).equals(n.getViewIdResourceName()); }

    private static AccessibilityNodeInfo id(AccessibilityNodeInfo r, String id) {
        for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId(PKG + ":id/" + id)) if (shown(n)) return n;
        return null;
    }
    private static AccessibilityNodeInfo text(AccessibilityNodeInfo r, String t) {
        for (AccessibilityNodeInfo n : all(r)) if (is(n.getText(), t) && shown(n)) return n;
        return null;
    }
    private static AccessibilityNodeInfo desc(AccessibilityNodeInfo r, String t) {
        for (AccessibilityNodeInfo n : all(r)) if (is(n.getContentDescription(), t) && shown(n)) return n;
        return null;
    }
    /** The innermost list, not the pager around the whole screen. */
    private static AccessibilityNodeInfo lastScrollable(AccessibilityNodeInfo r) {
        AccessibilityNodeInfo out = null;
        for (AccessibilityNodeInfo n : all(r)) if (n.isScrollable() && shown(n)) out = n;
        return out;
    }
}
