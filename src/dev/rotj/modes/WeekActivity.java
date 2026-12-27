package dev.rotj.modes;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** The weekly summary: last Monday to Sunday, compared with the week before. */
public class WeekActivity extends Activity {
    private static final int BACK = 0xFF14181B, TEXT = 0xFFF3EDE2, DIM = 0xFFA9B0B3, ACCENT = 0xFFE9B872;
    private LinearLayout v;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(28), dp(24), dp(28), dp(36));
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BACK);
        s.setFitsSystemWindows(true);
        s.addView(v);
        setContentView(s);
        getWindow().getInsetsController().setSystemBarsAppearance(0, android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        new Thread(() -> { Weekly.saveDays(this); runOnUiThread(this::fill); }).start();
    }

    private void fill() {
        if (isDestroyed()) return;
        LocalDate m = Weekly.monday(LocalDate.now()).minusWeeks(1);
        DayStats[] w = Weekly.week(this, m), old = Weekly.week(this, m.minusWeeks(1));
        int n = Summary.days(w);
        text("Your week", 32, TEXT, 0).setTypeface(Typeface.create("serif", Typeface.NORMAL));
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
        text(f.format(m) + " to " + f.format(m.plusDays(6)) + ", average per day", 15, DIM, 4);
        if (n == 0) {
            text(Weekly.allowed(this) ? "No data for this week yet." : "Modes needs usage access: Settings → Apps → Special app access → Usage access.", 18, TEXT, 28);
            return;
        }
        if (n < 7) text("Data for " + n + " of 7 days.", 15, DIM, 4);
        if (Summary.days(old) < Summary.MIN_DAYS) text("Comparisons start once two weeks are recorded.", 15, DIM, 4);
        row("Unlocks", "" + Math.round(Summary.mean(w, d -> d.unlocks)), Summary.change(w, old, d -> d.unlocks, false));
        v.addView(new Bars(w, m), new LinearLayout.LayoutParams(-1, dp(110)));
        row("Quick checks, under a minute", "" + Math.round(Summary.mean(w, d -> d.quick)), Summary.change(w, old, d -> d.quick, false));
        row("WhatsApp visits", "" + Math.round(Summary.mean(w, Summary::whatsapp)), Summary.change(w, old, Summary::whatsapp, false));
        ToDoubleFunction<DayStats> min = d -> d.screenMs / 60_000.0;
        row("Time in apps", Summary.time(Math.round(Summary.mean(w, min))), Summary.change(w, old, min, true));
        text("Most time", 15, DIM, 28);
        Map<String, Long> sum = new HashMap<>();
        for (DayStats d : w) if (d != null) d.apps.forEach((k, a) -> sum.merge(k, a[0], Long::sum));
        sum.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(5)
                .forEach(e -> text(Modes.label(this, e.getKey()) + "  " + Summary.time(Math.round(e.getValue() / 60_000.0 / n)), 18, TEXT, 6));
    }

    private void row(String name, String value, String change) {
        text(name, 15, DIM, 28);
        text(value, 34, ACCENT, 0);
        if (!change.isEmpty()) text(change, 15, TEXT, 0);
    }
    private TextView text(String s, int size, int color, int top) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        v.addView(t, p);
        return t;
    }
    private int dp(int x) { return Math.round(x * getResources().getDisplayMetrics().density); }

    /** Unlocks for each day. */
    private final class Bars extends View {
        private final DayStats[] w;
        private final LocalDate m;
        Bars(DayStats[] w, LocalDate m) {
            super(WeekActivity.this);
            this.w = w; this.m = m;
            StringBuilder s = new StringBuilder("Unlocks by day: ");
            for (int i = 0; i < 7; i++) s.append(name(i, TextStyle.FULL)).append(' ').append(w[i] == null ? "no data" : w[i].unlocks).append(", ");
            setContentDescription(s);
        }
        private String name(int i, TextStyle t) { return m.plusDays(i).getDayOfWeek().getDisplayName(t, Locale.ENGLISH); }
        @Override protected void onDraw(Canvas c) {
            int max = 1;
            for (DayStats d : w) if (d != null) max = Math.max(max, d.unlocks);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
            float step = getWidth() / 7f, line = p.getTextSize() * 1.5f, base = getHeight() - line, room = base - 2 * line;
            for (int i = 0; i < 7; i++) {
                float x = step * (i + .5f);
                p.setColor(DIM);
                c.drawText(name(i, TextStyle.SHORT), x, getHeight() - line * .2f, p);
                if (w[i] == null) { c.drawText("–", x, base - line * .3f, p); continue; }
                float top = base - Math.max(dp(2), room * w[i].unlocks / max);
                c.drawText("" + w[i].unlocks, x, top - line * .3f, p);
                p.setColor(ACCENT);
                c.drawRoundRect(x - step * .3f, top, x + step * .3f, base, dp(3), dp(3), p);
            }
        }
    }
}
