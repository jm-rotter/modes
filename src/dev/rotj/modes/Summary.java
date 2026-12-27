package dev.rotj.modes;

import java.util.function.ToDoubleFunction;

/** Averages and wording for the weekly summary. Plain Java. */
final class Summary {
    static final int MIN_DAYS = 4; // fewer days than this in a week are no fair comparison

    static double whatsapp(DayStats d) { long[] a = d.apps.get("com.whatsapp"); return a == null ? 0 : a[1]; }

    static int days(DayStats[] w) { int n = 0; for (DayStats d : w) if (d != null) n++; return n; }

    /** Average per day over the days with data; NaN if there are none. */
    static double mean(DayStats[] w, ToDoubleFunction<DayStats> f) {
        double s = 0;
        for (DayStats d : w) if (d != null) s += f.applyAsDouble(d);
        return s / (days(w) == 0 ? Double.NaN : days(w));
    }

    static String change(DayStats[] now, DayStats[] before, ToDoubleFunction<DayStats> f, boolean time) {
        if (days(now) < MIN_DAYS || days(before) < MIN_DAYS) return "";
        long a = Math.round(mean(now, f)), b = Math.round(mean(before, f)), x = Math.abs(a - b);
        if (x == 0) return "same as the week before";
        return (time ? time(x) : "" + x) + (a < b ? (time ? " less" : " fewer") : " more") + " than the week before";
    }

    static String time(long min) { return min < 60 ? min + " min" : min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min"); }

    private Summary() {}
}
