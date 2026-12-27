package dev.rotj.modes;

import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One idea, full screen, over the lock screen. "Put it away" switches the screen off again. */
public class BoredActivity extends Activity {
    private TextView idea;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(28), dp(24), dp(28), dp(24));
        idea = new TextView(this);
        idea.setTextColor(0xFFF3EDE2);
        idea.setTextSize(32);
        idea.setLineSpacing(0, 1.15f);
        idea.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        idea.setGravity(Gravity.CENTER_VERTICAL);
        idea.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        v.addView(idea, new LinearLayout.LayoutParams(-1, 0, 1));
        v.addView(button("Another", 0xFF283036, 0xFFF3EDE2, () -> idea.setText(Prompts.next(this))), row());
        v.addView(button("Put it away", 0xFFE9B872, 0xFF14181B, this::away), row());
        android.widget.FrameLayout f = new android.widget.FrameLayout(this); // takes the system bars' space; v keeps its margins
        f.setBackgroundColor(0xFF14181B);
        f.setFitsSystemWindows(true);
        f.addView(v);
        setContentView(f);
        idea.setText(b != null ? b.getString("idea") : Prompts.next(this));
    }

    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); idea.setText(Prompts.next(this)); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("idea", idea.getText().toString()); }
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations()) finish(); }

    private void away() {
        ModesService s = ModesService.instance;
        if (s != null) s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
        finish();
    }

    private LinearLayout.LayoutParams row() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(60));
        p.topMargin = dp(12);
        return p;
    }
    private TextView button(String text, int back, int fore, Runnable r) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(18); t.setTextColor(fore); t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(back); g.setCornerRadius(dp(14));
        t.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), g, null));
        t.setClickable(true); t.setFocusable(true);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View w, android.view.accessibility.AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(w, n); n.setClassName("android.widget.Button");
            }
        });
        t.setOnClickListener(x -> r.run());
        return t;
    }
    private int dp(int x) { return Math.round(x * getResources().getDisplayMetrics().density); }
}
