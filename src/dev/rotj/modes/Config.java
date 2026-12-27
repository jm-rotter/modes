package dev.rotj.modes;

import java.util.Set;

/** Everything you might want to tweak. Times are minutes after midnight. */
final class Config {
    static final int WAKE        = 7 * 60;        // 07:00  sleep mode ends, meditation starts (if home)
    static final int HOME_FREE   = 20 * 60 + 30;  // 20:30  distracting apps unlock (blocked 07:00–20:30 everywhere)
    static final int WIND_START  = 21 * 60 + 30;  // 21:30  "almost bedtime" reminders, dark + dim
    static final int SLEEP_START = 22 * 60 + 30;  // 22:30  sleep mode: DND, grayscale, apps blocked

    // The places themselves are in Private.java, which is not in git.
    static final double HOME_LAT = Private.HOME_LAT, HOME_LON = Private.HOME_LON;
    static final float HOME_RADIUS_M = 300;
    static final double UNI_LAT = Private.UNI_LAT, UNI_LON = Private.UNI_LON;
    static final float UNI_RADIUS_M = 700;
    static final float EXIT_MARGIN_M = 150;     // hysteresis so you don't flap in and out at the edge
    static final float MAX_ACCURACY_M = 500;    // ignore fixes worse than this

    /** Blocked everywhere 07:00–20:30 and 22:30–07:00, i.e. only usable 20:30–22:30. */
    static final Set<String> DISTRACTING = Set.of(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.chess",
            "com.linkedin.android");
    /** Additionally blocked during sleep mode only. */
    static final Set<String> NIGHT_EXTRA = Set.of("com.android.chrome");

    static final String MEDITATION_APP = "com.healthyminds";
    /** Texts tapped in order inside Healthy Minds after the 07:00 launch, to start the session automatically. */
    static final String[] MORNING_TAPS = {"EXPLORE", "Daily Life Meditations", "Envisioning Actions"};
    /** Media volume (0–25) set before the meditation starts, so it is audible even if you muted the phone. */
    static final int MORNING_VOLUME = 8;
    static final long MORNING_WINDOW_MS = 3 * 60_000L;          // auto-tapping window after launch
    static final long MORNING_PENDING_MS = 3 * 60 * 60_000L;    // first unlock within 3 h of 07:00 starts it

    // Lock screen card (Card.java). The bored button's ideas are in Prompts.java.
    static final long QUIET_MS = 60 * 60_000L, QUIET_MORE_MS = 30 * 60_000L;

    static final int WEEKLY = 9 * 60; // Mondays 09:00: summary of the past week (Weekly.java)

    static final long PAUSE_MS = 10 * 60_000L;

    // Instagram: hide suggested posts (see Insta.java).
    static final boolean IG_FOLLOWING = true;                    // switch to the Following feed on opening
    static final boolean IG_SNOOZE = true;                       // keep "Snooze suggested posts in feed" on
    static final long IG_SNOOZE_MS = (30 * 24 + 1) * 60 * 60_000L;  // Instagram's 30 days, plus an hour
    static final long IG_RECHECK_MS = 24 * 60 * 60_000L;         // after a failure
    static final long IG_UNKNOWN_MS = 7 * 24 * 60 * 60_000L;     // if it was already on, so the end date is unknown

    private Config() {}
}
