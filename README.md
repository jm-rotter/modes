# Modes

Personal daily-routine automation for a Pixel 8 (Android 17). No Gradle; same build as notif-expiry.

| When | Home | Uni |
|---|---|---|
| 07:00 | Wake screen + soft chime → unlock → Healthy Minds opens | — |
| 07:00–20:30 | Instagram, YouTube, Chess, LinkedIn blocked | Same apps blocked + "Uni focus" mode: silent, notifications visible |
| 21:30–22:30 | "Wind down" mode (dark, dim) + bedtime reminder when you use the phone | same |
| 22:30–07:00 | "Sleep" mode: DND (alarms, media, starred calls only), grayscale, apps + Chrome blocked | same |

Modes show up in Settings → Modes and can be switched off by hand there.
The in-app "Pause app blocking for 10 min" button is the escape hatch.

Instagram (`Insta.java`), whenever it is allowed and you open it on the home feed:
- switches to the Following feed (no suggested posts); Back returns to the normal home feed with stories
- keeps "Snooze suggested posts in feed" on: Instagram ends it after 30 days, Modes then turns it on again the next
  time you open Instagram. If it was already on, the end date is unknown, so it looks again every 7 days.
- notifies you if it can't find a control, which usually means Instagram changed its layout or language (English labels)
- turn either off with `IG_SNOOZE` / `IG_FOLLOWING` in `Config.java`

Tweak times, places and the block list in `src/dev/rotj/modes/Config.java`.

## Lock screen buttons (`Card.java`)
A notification card, usable without unlocking:
- **Bored**: one idea, full screen; "Put it away" switches the screen off. Ideas: `Prompts.java`.
- **Quiet 1 h**: "Quiet" mode; calls, alarms, media and Priority conversations get through. Ends itself, or End quiet / +30 min.
- **Map**: appears after you used Google Maps: a picture of the last Maps screen (`MapShot.java`, kept in memory for 3 h).
  Anyone holding the phone can see it. For live directions press Start in Maps, which shows over the lock screen itself.

## Weekly summary (`Weekly.java`)
Mondays 09:00, a notification: unlocks, quick checks (under a minute), WhatsApp visits and time in apps for the past
Monday to Sunday, compared with the week before. Any time: open Modes → Weekly summary. Daily totals stay on the phone
for 100 days, because Android forgets usage events after about ten. Tests: `./test.sh`.

## Build & install

Your home and uni coordinates go in `src/dev/rotj/modes/Private.java` (not in git); the first build creates it from
`Private.example.java`. `debug.keystore` is not in git either: keep a copy, updates must be signed with the same key.

```sh
./build.sh && adb install -r modes.apk
P=dev.rotj.modes
adb shell "pm grant $P android.permission.ACCESS_FINE_LOCATION; pm grant $P android.permission.ACCESS_BACKGROUND_LOCATION;
  pm grant $P android.permission.POST_NOTIFICATIONS; appops set $P USE_FULL_SCREEN_INTENT allow;
  cmd notification allow_dnd $P; cmd deviceidle whitelist +$P; appops set $P GET_USAGE_STATS allow;
  settings put secure enabled_accessibility_services $P/$P.ModesService; settings put secure accessibility_enabled 1"
```
(`enabled_accessibility_services` overwrites the list — append if you enable other services.)

## Morning meditation
07:00 at home: chime screen; the first unlock (up to 3 h later) sets media volume to 8/25, opens Healthy Minds and
taps Explore → Daily Life Meditations → Envisioning Actions (`Config.MORNING_TAPS`; polls every 1.5 s for 3 min).

## adb helpers
```sh
adb shell am broadcast -n dev.rotj.modes/.ShellReceiver -a dev.rotj.modes.VOLUME --ei music 0   # set media volume
adb shell am broadcast -n dev.rotj.modes/.ShellReceiver -a dev.rotj.modes.INSTA                 # check the Instagram snooze on next open
adb shell am broadcast -n dev.rotj.modes/.ShellReceiver -a dev.rotj.modes.MEDITATE              # test morning flow, volume untouched
```
