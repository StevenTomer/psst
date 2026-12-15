# Psst

Psst is an open-source Android alarm app for alarms that should ring through the earphones you choose instead of waking everyone nearby.

[Download Psst for Android](https://tomerhome.org/utils/android/#psst) · [GitHub releases](https://github.com/StevenTomer/psst/releases)

The download is a signed release (package `org.psst`) that installs over earlier releases and keeps your alarms. It installs on Android 8.0 and later. Confirmed earphone routing requires Android 9 or later. Use **Settings → Alarm readiness → Test alarm** on your own phone before relying on a new earphone setup.

## Features

- Named alarms with labels shown in the list, editor, notification, and ringing screen.
- Per-alarm earphone policy: wired, Bluetooth, any personal device, or no device requirement.
- Per-alarm no-device behavior: vibrate only, play on the speaker, or skip the alarm.
- Once, Daily, Weekdays, and Weekends presets, plus individual days.
- A next-alarm countdown and optional gradually increasing volume.
- Quick "Skip next", one-off skip dates, and annual rules for nth weekday and fixed date.
- Global and per-alarm skip rules; alarms can opt out of global rules.
- Bundled chimes, system ringtones, user-picked music files, and spoken text-to-speech messages.
- User-picked audio can be copied into app storage for reliability or linked in place.
- Per-alarm ring duration and default snooze, plus **Snooze for…** for a one-off duration while ringing.

## Build

Use JDK 21 and Android SDK platform 37.2. Set `ANDROID_HOME` or point `sdk.dir` in an untracked `local.properties` at your Android SDK.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK uses `org.psst.test` and installs beside the release app. Release APKs for the download page come from `./gradlew assembleRelease`, signed with the Psst release key (see `AGENTS.md`). To prepare the production bundle (`org.psst`), run `./gradlew bundleRelease`. The bundle is written to `app/build/outputs/bundle/release/app-release.aab`; sign it with the Play upload key before uploading. Keep signing keys and credentials outside the repository.

## Implementation notes

- Gradle wrapper Gradle 9.9.2, AGP 9.5.1, Kotlin 2.4.21, Compose BOM 2026.11.01.
- Room stores alarms and skip rules; DataStore stores global defaults.
- Exact alarms use `USE_EXACT_ALARM` on Android 13+ and `SCHEDULE_EXACT_ALARM` on older supported versions, with an inexact fallback when permission is denied.
- SAF document selection persists read permission with `takePersistableUriPermission`; no broad media-storage permission is requested.
- Copied sound files live in app-private storage and are cleaned up when no alarm references them.
- Launcher and notification icons come from `design/psst_svg_pack/*.svg`.

See `PLAN.md` for the full design and `LICENSE` for Apache-2.0 terms.
