# Deskling design notes

## Goals

- **Always-on desk display:** a phone that stays plugged in and shows a clock, calendar, photo slideshow and alarms. It should look good at any time of day and adjust itself to the room light.
- **Private by default:** no camera, no microphone, no location. Gestures and light detection use only the light and proximity sensors.
- **A desk pet that rewards good habits:** focusing, getting up on time and coming back each day. It must never punish you.

## Non-goals

- **No accounts or cloud sync:** everything stays on the phone.
- **No Google Calendar API sign-in:** the phone's own calendar provider and private iCal links cover the same calendars without OAuth.

## Modules

| Module | Contents |
|---|---|
| `core` (pure Kotlin, JVM tests) | `PetEngine` (XP, levels, stages, coins, streaks, badges, shop, mood); `Agenda` and the iCal parser (with RRULE expansion); `Ambient` (lux to day/evening/night with hysteresis, brightness curve, burn-in shift); `Astro` (sunrise, sunset, moon phase); Open-Meteo response parsing and the rain countdown; `FocusMath`. |
| `app` | Compose UI, DataStore-backed JSON stores, sensors, alarm scheduling and the alarm service, sound generation, and the code-drawn pet and room art. |

## Main decisions

**Storage.** Each kind of data (settings, alarms, pet, focus log, notes, photos) lives in its own JSON document in DataStore, exposed as a `StateFlow`. This is simple, easy to migrate, and doesn't need a database for data this small.

**Ambient light.** `Ambient.modeFromLight` uses hysteresis: day above about 90 lux, evening below 50, night below 3. This stops the display flickering between modes at dusk. Brightness follows a log curve between the user's minimum and maximum. The night trigger can be automatic (light), a schedule (bedtime and wake time) or never.

**Alarms.**
- `AlarmManager.setAlarmClock` fires `AlarmReceiver`, which starts `AlarmService` as a foreground service: type `systemExempted` on Android 14+, falling back to `mediaPlayback`.
- The service plays the sound through `MediaPlayer` with `USAGE_ALARM`. Gentle alarms ramp the volume over 60 seconds, and vibration starts after 30 seconds.
- The service shows a full-screen notification on a silent channel, so the notification and the ramp don't both make sound. If the service can't start, a loud notification on a backup channel rings instead.
- Alarms snooze themselves after 10 minutes of ringing and are rescheduled after a reboot.

**Wave gesture.** `WaveDetector` watches the proximity sensor for a quick near-then-far pattern. A wave flips panels, wakes the night display for 20 seconds, or snoozes a ringing alarm.

**Pet art.** The pet and its room are drawn with Compose `Canvas` paths and gradients (`PetArt.kt`, `RoomScene.kt`), with no bitmaps. That means it scales cleanly to any screen, every hat and room can be combined without new assets, and the animations (breathing, blinking, hopping, purring, pouncing, sleeping) are just parameters. Higher-fidelity painted art could replace it later. `PetFigure` is the one place that would change.

**Pet rules.**
- Happiness decays 2 points an hour while you're away, but never below 20.
- XP from stroking is capped at 20 a day, free treats at 3 a day, and XP from play at 5 sessions a day. This keeps focus sessions and waking up on time as the main way to grow.
- Streak bonuses grow for the first week and then stay level.

**Photos.** These use the Storage Access Framework with persistable read permission on a chosen folder or on chosen files. No storage permission is needed, and Deskling can't see anything outside what was picked.

## Testing

- **Logic:** `core` has 40 JVM unit tests covering the pet engine, iCal parsing and recurrence, ambient modes, astronomy and weather parsing.
- **Screens:** `app` uses Robolectric with Roborazzi to render 22 screenshots (every panel, all six themes, night mode, the alarm screen, the shop, settings and first run) to `app/screenshots/`. Use these to check layout changes without a device.
- **Not covered:** sensor behaviour, real alarm delivery on locked phones, and OEM battery killers. These need checking on a real phone.
