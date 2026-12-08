# W9 — the clock on 9 keys

Alarms, timers, a stopwatch and a world clock for Android phones with a keypad and no
touchscreen.

[![Build](https://github.com/NineTailsFlip/w9/actions/workflows/build.yml/badge.svg)](https://github.com/NineTailsFlip/w9/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/NineTailsFlip/w9)](https://github.com/NineTailsFlip/w9/releases/latest)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)

W9 uses the look and the keys of the [Nine suite](https://git.sr.ht/~timofurrer/nine) (L9, C9,
P9, M9): one column on black, a numbered `*` menu and a hint bar. It is part of
[NineTailsFlip](https://github.com/NineTailsFlip), next to [TG9](https://github.com/NineTailsFlip/tg9),
[G9](https://github.com/NineTailsFlip/g9) and [O9](https://github.com/NineTailsFlip/o9). On
NineTailsFlip's LineageOS for the ALT AT-M140 it replaces the stock clock.

## Features

- **Home:** the time, big, the date and the next alarm; `1`–`4` open alarms, timers, stopwatch
  and world clock.
- **Alarms:** type the time on the number keys (`7` `3` `0` is 07:30), repeat days (`1`–`7` are
  Monday–Sunday), a label, a sound from the phone's alarm sounds and ringtones (heard as you
  move through them), vibration, the snooze length. On and off with `#`, skip the next one,
  delete with a numbered confirmation.
- **Ringing that works:** `setAlarmClock` alarms (exact, through Doze, shown as the next alarm
  in the status bar and on the lock screen), scheduled again after a restart — already before
  the first unlock, as W9 keeps its data in device-protected storage — and after a change of
  time or time zone and an update. The ringing screen comes over the lock screen and turns the
  screen on (a full-screen notification), always at full volume (the alarm stream is turned
  all the way up), getting louder over a few seconds if you like, and stops by itself after a set time, leaving a "missed alarm"
  notification. A sound that can't be played rings as beeps instead, so an alarm is never
  silent by accident.
- **Hardware keys while ringing:** OK or green stops; Back, red, the left soft key, the side keys
  or closing the lid snooze (Settings chooses what the side keys and the lid do). On a flip
  phone's outer screen, with the lid closed, the main key stops and the side keys do the same
  as here (the ringing notification says so with nine-core's `OuterScreen`).
- **Timers:** several at once, typed as on a microwave (`5` `0` `0` is 5:00), each with a
  counting-down notification (pause, +1 min, reset). They ring like an alarm.
- **Stopwatch** to a tenth of a second, with laps, running on with the screen off.
- **World clock:** cities found by name or country, in English or the phone's language, with
  their offset and day.
- **The standard intents** other apps and assistants use: `SET_ALARM`, `SET_TIMER`,
  `SHOW_ALARMS`, `SHOW_TIMERS`, `DISMISS_ALARM`, `SNOOZE_ALARM`, `DISMISS_TIMER`.
- Settings: getting louder, auto-silence, default snooze, the keys, the timers'
  sound; Backup exports the alarms and cities with the settings.
- **Updates** from GitHub Releases come through the phone's Settings → Updates, with the other
  Nine apps.

## Installation

Download the APK from [Releases](https://github.com/NineTailsFlip/w9/releases/latest) and
install it. On NineTailsFlip's LineageOS, new releases come through the phone's Settings →
Updates, which updates every Nine app from one place; W9 doesn't check for updates itself.

W9 needs notifications to ring (that is what puts an alarm over the lock screen); it asks on
first start. Settings → Android shows whether notifications, the full-screen alarm and exact
alarms are allowed.

From adb:

```bash
adb shell am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR 7 --ei android.intent.extra.alarm.MINUTES 30 --ez android.intent.extra.alarm.SKIP_UI true
```

## Usage

| Key | Alarms | Alarm editor | Ringing |
|---|---|---|---|
| 0–9 | Type a time: new alarm | The time; on Repeat, `1`–`7` the days | — |
| OK | Edit | Change the row | Stop |
| Left / Right | Page | ±1 minute; the next choice | — |
| `#` | On / off | — | Timer: +1 min |
| Clear | Delete (asks) | Undo a digit | — |
| Back | Leave | Save | Snooze (timer: stop) |
| Green / red | — | — | Stop / snooze |
| Side keys, lid | — | — | Snooze (Settings) |
| `*` | Menu | Menu: discard, delete | — |
| Hold `*` | Settings | Settings | — |

Timers: digits type a length, OK starts or pauses, `#` resets, Clear deletes. Stopwatch: OK starts
and pauses, `#` takes a lap, Clear resets. The full key map is in the app: Settings → About →
Key mapping.

## Building

Requirements: JDK 17+, Android SDK (platform 34, build-tools 34).

```bash
git clone --recursive https://github.com/NineTailsFlip/w9.git
cd w9
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :app:assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. Tests (Robolectric: the next-alarm
rules, daylight-saving changes, snooze, the intents, the keys): `./gradlew testDebugUnitTest`.

Releases are built by GitHub Actions from a `v<versionName>` tag — see
[RELEASING.md](https://github.com/NineTailsFlip/.github/blob/main/RELEASING.md).

## Project structure

| Path | What's there |
|---|---|
| `app/src/main/java/dev/w9/alarm` | Alarms: the model, the next-time rules (`Schedule`, plain java.time), storage, AlarmManager, the receivers for alarms and system events |
| `app/src/main/java/dev/w9/ring` | Ringing: the controller, the foreground service, the sound and vibration, the ringing screen and its keys |
| `app/src/main/java/dev/w9/timer` | Timers and the stopwatch |
| `app/src/main/java/dev/w9/world` | The world clock's cities (from Android's time zone data) |
| `app/src/main/java/dev/w9/ui` | The screens |
| `app/src/main/java/dev/w9/api` | The `android.provider.AlarmClock` intents |
| `nine-core/` | Git submodule: [nine-core](https://github.com/NineTailsFlip/nine-core) — the Nine suite's `core/` and `update/` (the setup's look, and how Settings finds W9's releases). After a change there: `git -C nine-core pull` and commit the pointer |

## Requirements and limitations

- Android 14+ (minSdk 34), as the Nine suite.
- An alarm can't ring while the phone is off.
- With the phone unlocked and another app in front, Android shows a ringing alarm as a
  notification at the top rather than full screen; its Stop and Snooze buttons work, as do the
  keys once the alarm is opened.
- English only, like the rest of the suite.

## Contributing

Issues and pull requests are welcome; see
[CONTRIBUTING](https://github.com/NineTailsFlip/.github/blob/main/CONTRIBUTING.md).

## License

GPL-3.0-or-later — see [LICENSE](LICENSE). It includes the Nine suite's `core/`, which is
GPL-3.0.
