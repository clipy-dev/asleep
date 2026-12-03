# asleep

A gamified alarm clock for Android, written in Kotlin with Jetpack Compose.

成功起床就能連勝、賺經驗值、解鎖獎勵徽章 — 像 Duolingo 一樣的鬧鐘 App。

## Features

- Clean multi-screen UI (alarm list, alarm editor, rewards, settings) built with Jetpack Compose
  and Material 3, following patterns from [android/compose-samples](https://github.com/android/compose-samples)
  and animation ideas from [skydoves/compose-animations](https://github.com/skydoves/compose-animations).
- Local-music ringtones: pick any track on your device as an alarm sound via `MediaStore`,
  the same approach used by [Whakaara](https://github.com/ahudson20/whakaara).
- A curated set of built-in alarm tones (AOSP stock sounds), from
  [Android-stock-sounds-library](https://github.com/Aleks-Levet/Android-stock-sounds-library).
- Repeating alarms, snooze, vibration, and four wake-up "missions" (math problem, type a
  phrase, shake the phone, tap-to-move) that must be completed to dismiss — so you can't just
  slap snooze in your sleep.
- Streak + XP + gems + badge system ("成功起床" streak) tracked in Room and surfaced on a
  dedicated Rewards screen.
- In-app language switcher (English / 繁體中文) using AndroidX per-app language APIs — no
  app restart required.
- Boot-safe scheduling: alarms re-arm themselves after a device reboot.

## Project structure

```
app/src/main/java/com/wakequest/app/
  data/           Room entities, DAOs, database, and repositories
  alarm/          AlarmScheduler (AlarmManager), AlarmReceiver, RingingService (foreground)
  ringtone/       Local-music MediaStore picker, built-in sound catalog, preview player
  ui/             Compose navigation graph, ViewModels, and screens (alarm list/edit,
                  rewards, settings, full-screen ringing UI)
  util/           Locale helper for the language switcher
```

## Building

This project does not commit a Gradle wrapper jar (binary file). CI generates one on the fly
via `gradle wrapper --gradle-version 8.7` using a Gradle provisioned by
`gradle/actions/setup-gradle`. To build locally, install Gradle 8.7+ and the Android SDK
(compileSdk 34), then run:

```
gradle wrapper --gradle-version 8.7
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## CI

Every push and pull request triggers `.github/workflows/build.yml`, which assembles a debug
APK and uploads it as a build artifact. **Check the Actions tab after every push** to confirm
the build succeeded — on failure, Gradle's build reports are uploaded as a separate
`gradle-logs` artifact to help diagnose the error.
