package dev.rotj.modes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One day of phone use, counted from Android's usage events. Plain Java, so it can be tested without a phone. */
final class DayStats {
    // UsageEvents.Event types
    static final int RESUMED = 1, PAUSED = 2, SCREEN_OFF = 16, LOCKED = 17, UNLOCKED = 18, SHUTDOWN = 26;
    static final long QUICK_MS = 60_000L;     // an unlock shorter than this is a "quick check"
    static final long SAME_VISIT_MS = 30_000L; // back within this time = the same visit (e.g. Daylily's pause screen in between)
    static final long REAL_VISIT_MS = 3_000L;  // shorter: turned back at the pause screen

    record Ev(int type, String pkg, String cls, long t) {}

    int unlocks, quick;
    long screenMs;
    final Map<String, long[]> apps = new HashMap<>(); // package -> {milliseconds, visits}

    /** Events in time order; may start before `from`, so that something already open at midnight is known. */
    static DayStats of(List<Ev> evs, long from, long to, Set<String> ignore) {
        DayStats d = new DayStats();
        Map<String, long[]> visit = new HashMap<>(); // package -> {last end, length so far}
        String pkg = null, cls = null;
        long since = 0, unlockedAt = -1;
        List<Ev> all = new ArrayList<>(evs);
        all.add(new Ev(-1, "", "", to));
        for (Ev e : all) {
            if (e.t > to) continue;
            boolean off = e.type == SCREEN_OFF || e.type == LOCKED || e.type == SHUTDOWN || e.type == -1;
            boolean leaves = off || e.type == RESUMED || e.type == PAUSED && e.pkg.equals(pkg) && String.valueOf(e.cls).equals(cls);
            if (pkg != null && leaves) {
                long a = Math.max(since, from), ms = e.t - a;
                if (ms > 0 && !ignore.contains(pkg)) {
                    d.screenMs += ms;
                    long[] app = d.apps.computeIfAbsent(pkg, k -> new long[2]);
                    app[0] += ms;
                    long[] v = visit.get(pkg);
                    if (v == null || a - v[0] > SAME_VISIT_MS) visit.put(pkg, v = new long[]{0, 0});
                    if (v[1] < REAL_VISIT_MS && v[1] + ms >= REAL_VISIT_MS) app[1]++;
                    v[0] = e.t; v[1] += ms;
                }
                pkg = null;
            }
            if (e.type == RESUMED) { pkg = e.pkg; cls = String.valueOf(e.cls); since = e.t; }
            if (e.type == UNLOCKED && e.t >= from && e.t < to && unlockedAt < 0) { d.unlocks++; unlockedAt = e.t; }
            if (off && unlockedAt >= 0) {
                if (e.type != -1 && e.t - unlockedAt < QUICK_MS) d.quick++;
                unlockedAt = -1;
            }
        }
        return d;
    }

    String save() {
        StringBuilder s = new StringBuilder(unlocks + "|" + quick + "|" + screenMs + "|");
        apps.forEach((k, v) -> s.append(k).append(':').append(v[0]).append(':').append(v[1]).append(','));
        return s.toString();
    }
    static DayStats load(String s) {
        String[] f = s.split("\\|", -1);
        DayStats d = new DayStats();
        d.unlocks = Integer.parseInt(f[0]); d.quick = Integer.parseInt(f[1]); d.screenMs = Long.parseLong(f[2]);
        for (String a : f[3].split(",")) {
            String[] x = a.split(":");
            if (x.length == 3) d.apps.put(x[0], new long[]{Long.parseLong(x[1]), Long.parseLong(x[2])});
        }
        return d;
    }
}
