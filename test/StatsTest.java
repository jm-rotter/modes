package dev.rotj.modes;
import java.util.*;
public class StatsTest {
    static int bad;
    static void eq(String n, Object a, Object b) { if (!a.equals(b)) { bad++; System.out.println("FAIL " + n + ": " + a + " expected " + b); } }
    static DayStats.Ev e(int type, String p, long s) { return new DayStats.Ev(type, p, p + "A", s * 1000); }
    static DayStats day(DayStats.Ev... l) { return DayStats.of(List.of(l), 1000_000, 2000_000, Set.of("home")); }
    static long visits(DayStats d, String p) { return d.apps.containsKey(p) ? d.apps.get(p)[1] : 0; }
    public static void main(String[] x) {
        String W = "com.whatsapp";
        DayStats d = day(e(18, "android", 1100), e(1, W, 1101), e(2, W, 1121), e(1, "home", 1121), e(16, "android", 1130));
        eq("unlock", d.unlocks, 1); eq("quick", d.quick, 1); eq("home not counted", d.screenMs, 20_000L); eq("visit", visits(d, W), 1L);
        d = day(e(18, "android", 1100), e(1, W, 1101), e(16, "android", 1300), e(17, "android", 1300));
        eq("long one is not quick", d.quick, 0); eq("screen off ends it", d.screenMs, 199_000L);
        d = day(e(1, W, 1100), e(2, W, 1101), e(1, "daylily", 1101), e(2, "daylily", 1112), e(1, W, 1112), e(2, W, 1200));
        eq("pause screen in between = one visit", visits(d, W), 1L);
        d = day(e(1, W, 1100), e(2, W, 1101), e(1, "home", 1101));
        eq("turned back = no visit", visits(d, W), 0L);
        d = day(e(1, W, 1100), e(2, W, 1110), e(1, W, 1200), e(2, W, 1210));
        eq("two visits", visits(d, W), 2L);
        d = day(e(1, W, 900), e(2, W, 1010), e(18, "android", 990));
        eq("over midnight: only this day", d.apps.get(W)[0], 10_000L); eq("unlock the day before", d.unlocks, 0);
        d = day(e(18, "android", 1980), e(1, W, 1990), e(2, W, 2050));
        eq("open at the end", d.apps.get(W)[0], 10_000L); eq("not quick at midnight", d.quick, 0); eq("unlock counted", d.unlocks, 1);
        d = day(new DayStats.Ev(1, W, "List", 1100_000), new DayStats.Ev(1, W, "Chat", 1105_000), new DayStats.Ev(2, W, "List", 1105_100), new DayStats.Ev(2, W, "Chat", 1120_000));
        eq("late pause of the old screen", d.apps.get(W)[0], 20_000L);
        d = DayStats.load(d.save()); eq("saved", d.apps.get(W)[0], 20_000L); eq("saved visits", visits(d, W), 1L);
        eq("save empty", DayStats.load(new DayStats().save()).unlocks, 0);
        DayStats[] a = new DayStats[7], b = new DayStats[7];
        for (int i = 0; i < 7; i++) { a[i] = new DayStats(); a[i].unlocks = 50; a[i].screenMs = 90 * 60_000L; if (i < 4) { b[i] = new DayStats(); b[i].unlocks = 60; b[i].screenMs = 30 * 60_000L; } }
        eq("fewer", Summary.change(a, b, q -> q.unlocks, false), "10 fewer than the week before");
        eq("time", Summary.change(a, b, q -> q.screenMs / 60_000.0, true), "1 h more than the week before");
        eq("same", Summary.change(a, a, q -> q.unlocks, false), "same as the week before");
        b[0] = null; eq("too little data", Summary.change(a, b, q -> q.unlocks, false), "");
        eq("h min", Summary.time(95), "1 h 35 min");
        System.out.println(bad == 0 ? "all ok" : bad + " failed"); System.exit(bad);
    }
}
