# Deskling

Deskling turns a spare Android phone into a desk display that stays plugged in all day. It shows a clock, your calendar, the weather, a photo slideshow, a focus timer and alarms, and it has a small desk pet that grows when you get things done.

It never asks for the camera, the microphone or your location. The full permission list is under [Privacy](#privacy).

![Deskling screens](docs/deskling-overview.png)

## Install

1. Copy the APK to the phone and open it. Use the `Deskling-1.0.apk` file shared with you, or build your own (see [Building from source](#building-from-source)). Android will ask you to allow installs from that source; allow it.
2. Open Deskling. The welcome card offers to set up weather and calendar.
3. In **Settings → Desk setup**, tap **Choose home screen** and pick Deskling. After that, the phone starts in Deskling and the Home button brings you back to it. You can switch back the same way at any time. **All apps** in the same section opens your other apps.
4. On Android 13 and later, the Alarms panel asks for notification permission. On Android 14 and later it also asks for the full-screen alarm permission. Grant both, or alarms can't wake the screen.

The APK is signed with a debug key. That's fine for installing on your own phone, but it can't go on the Play Store as it is.

## What's on each panel

Swipe sideways to move between panels. Turn off the ones you don't need in **Settings → Panels**; Home always stays. A hidden panel keeps working in the background, so alarms still ring. If you wave a hand over the top of the phone, it flips to the next one. At night, a wave brings the normal display back for 20 seconds. After a few minutes untouched, Deskling goes back to Home on its own; you can change the delay in Settings → Light & night.

| Panel | What it does |
|---|---|
| **Home** | Big clock in the theme's style, date, weather with a "rain in N min" countdown, next calendar event, next alarm, and a bar showing today's busy and free time. Next to it sit your widgets: one large spot or two side by side, each holding one or more widgets that take turns. Choose from world clocks, countdowns, air quality and UV (US, India or European AQI), a sticky note you draw with your finger, and sky info (moon phase, sunrise and sunset, and how far through the day, week and year you are). Long-press a widget, or open Settings › Home widgets, to change the layout and what goes where. Now and then your pet gets up and strolls along the bottom of the page and back to its spot. |
| **Pet** | Your desk pet in its room. It gets up on all four legs to wander around (the bunny hops), and if you own more than one room it walks out one side and visits the others. Stroke it, give it treats, play fetch, and visit the shop and the badge wall. |
| **Calendar** | Month grid and an agenda covering two weeks. It reads the phone's own calendars, or private iCal links you paste in. |
| **Photos** | Slideshow from a folder or from photos you pick. It pans slowly over photos that fit the screen and sets the others on a blurred copy of themselves. Tap the left or right edge to go back or forward, and the middle for controls. |
| **Focus** | Pomodoro-style timer (15/3, 25/5, 45/10 or 60/10), optional background sound (rain, ocean, fireplace, two kinds of noise) and a weekly chart. |
| **Alarms** | Repeating or one-off alarms. Each one can have a sunrise glow that warms the screen for 15 minutes beforehand, and a gentle volume that starts soft. Snooze by waving. |

## Light, night and themes

- **Brightness** follows the phone's light sensor, between the dimmest and brightest levels you set.
- **Evening** follows the sun: the theme's softer evening colours start at sunset and end at sunrise. You can turn the evening look off in Settings → Light & night. A dim room in the afternoon never triggers it.
- **Night** starts when the room goes dark (lights off), or at bedtime if you prefer a schedule. The screen waits 30 seconds of steady darkness, with no touches, before it switches, so a hand or a shadow can't trigger it. At night the screen shows a dim red clock on black, or a dimmed version of your theme if you choose that instead. Settings → Light & night says in one line why the screen looks the way it does right now.
- **Burn-in.** Everything shifts by a few pixels each minute to protect the screen.
- **Themes:** Aurora, Minimal, Flip, Neon, Paper and Terminal. Each has its own fonts and clock face, plus a day and an evening palette.

## The desk pet

Choose a cat, fox, red panda, shiba, bunny or raccoon and give it a name. It grows from baby to young at level 5 and to grown-up at level 12.

To switch to a different pet, use **Settings → Desk pet → Change pet**. You pick the new pet, read what changes, and confirm twice. The new pet starts as a baby at level 1; your coins, items, badges and streak stay.

| You… | It gets |
|---|---|
| Finish a focus session | 2 XP per minute, plus coins |
| Get up at the first alarm (tap "I'm up") | 30 XP and 15 coins |
| Come back on consecutive days | Daily streak bonus in coins |
| Stroke it, give treats, play | A little XP each day, and it gets happier |

Coins buy hats, glasses, neckwear, toys, beds and rooms in the shop. Some items unlock at higher levels. There are 12 badges to earn.

The pet never gets sick, never dies and never makes you feel guilty. If you're away its happiness drifts down slowly, but it stops at a floor, and the pet is simply pleased to see you when you're back.

## Privacy

Deskling asks for:

- **Internet:** weather and air quality from Open-Meteo, plus any iCal links you add.
- **Calendar (read only):** only if you turn on phone calendars.
- **Notifications, exact alarms, full-screen intent, vibration, wake lock, foreground service, boot completed:** so alarms ring reliably and come back after a restart.

It does not ask for the camera, microphone, location, contacts or storage. You choose your city by searching for it, and photos come only from folders or files you pick. The only data that leaves the phone is the weather and air-quality requests, which contain your city's coordinates, and the fetches of your iCal links. Nothing else is sent anywhere.

## Tips for a phone that's always plugged in

- If your phone has a charge limit setting ("Protect battery", "Adaptive charging", "Charge to 80%"), turn it on. **Settings → Desk setup → Battery guard** shows the current charge and links to the phone's battery page.
- Turn off the phone's own screen timeout for while it's charging (Developer options → Stay awake), or simply leave it as the home screen. Deskling keeps the screen on while it's in front.
- A phone stand that holds it in landscape works best. Portrait works too.
- If Deskling ever closes on its own, open **Settings → Troubleshooting** the next time it starts. It lists when and why it closed (a crash, a freeze, or the phone closing it, for example to save battery), and **Copy details** or **Share** hands over the full report: what the app was doing when it crashed or froze, and its memory use every half hour over the last two days. Phones that close apps to save battery are the usual cause: set Deskling's battery optimisation to "Don't optimise". The record stays on the phone unless you share it.

## Building from source

Requires JDK 17 and the Android SDK (compile SDK 36).

```
./gradlew :core:test                 # logic tests (78)
./gradlew :app:assembleRelease       # app/build/outputs/apk/release/app-release.apk
./gradlew :app:recordRoborazziDebug  # renders the screenshots in app/screenshots/
```

The project has two modules. `core` is plain Kotlin and holds the logic that can be tested without Android: the pet engine, calendar and iCal parsing, light-to-mode rules, astronomy and weather parsing. `app` is the Jetpack Compose app.

## Credits

Weather data by [Open-Meteo.com](https://open-meteo.com/), licensed CC BY 4.0. Air quality from the Copernicus Atmosphere Monitoring Service (CAMS), via Open-Meteo. Fonts (Bebas Neue, Fraunces, Inter, JetBrains Mono, Orbitron, Space Grotesk) are under the SIL Open Font License 1.1; their license texts are in [`licenses/fonts/`](licenses/fonts/). The pet and room art is drawn in code.
