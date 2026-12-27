package dev.rotj.modes;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Keeps a picture of the last Google Maps screen (route, platform, times) so the lock screen can show it without
 * unlocking. Only Maps, only while it is in front, in memory only: gone after 3 h, a restart, or the next picture.
 */
final class MapShot {
    static final String MAPS = "com.google.android.apps.maps";
    static final long KEEP_MS = 3 * 60 * 60_000L, EVERY_MS = 3000;
    static volatile Bitmap last;
    static volatile long at;

    private final ModesService s;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean running;
    MapShot(ModesService s) { this.s = s; }

    static boolean has() {
        if (last != null && System.currentTimeMillis() - at > KEEP_MS) last = null;
        return last != null;
    }

    void mapsSeen() { if (!running) { running = true; h.postDelayed(look, 1200); } }
    void stop() { running = false; h.removeCallbacks(look); }

    private final Runnable look = new Runnable() {
        @Override public void run() {
            if (!mapsInFront()) { running = false; return; }
            s.takeScreenshot(Display.DEFAULT_DISPLAY, s.getMainExecutor(), new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult r) {
                    try (var buf = r.getHardwareBuffer()) {
                        // it may have changed while the picture was taken: never keep another app's screen
                        if (!mapsInFront()) return;
                        Bitmap hw = Bitmap.wrapHardwareBuffer(buf, r.getColorSpace());
                        if (hw == null) return;
                        boolean first = !has();
                        last = hw.copy(Bitmap.Config.RGB_565, false);
                        at = System.currentTimeMillis();
                        if (first) Card.show(s);
                    }
                }
                @Override public void onFailure(int code) {}
            });
            h.postDelayed(this, EVERY_MS);
        }
    };

    private boolean mapsInFront() {
        if (!s.getSystemService(PowerManager.class).isInteractive()
                || s.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()) return false;
        AccessibilityNodeInfo r = s.getRootInActiveWindow();
        return r != null && MAPS.contentEquals(r.getPackageName() == null ? "" : r.getPackageName());
    }
}
