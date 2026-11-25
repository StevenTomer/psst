# Psst implementation plan

## Product

Psst is a standalone, open-source Android alarm app for alarms that should be heard through the user's chosen earphones rather than broadcast to everyone nearby. Alarms have names, configurable device policies, skip rules, spoken messages, and per-alarm timing. The working title is **Psst**; the repository is `StevenTomer/psst`, the application ID is `org.psst`, and the license is Apache-2.0.

## Locked decisions

- Standalone Kotlin/Jetpack Compose/Material 3 project; no existing app is modified.
- `minSdk 26`, `targetSdk 37`, AGP `9.5.1`, Kotlin `2.4.21`, Compose BOM `2026.11.01`.
- Room for structured alarm/rule data; DataStore for global defaults; manual `AppContainer` dependency wiring.
- Named alarms shown in the list, editor, notification, and ringing screen.
- Device policy is configurable per alarm: `WIRED_ONLY`, `BLUETOOTH_ONLY`, `ANY_PERSONAL`, or `NONE`.
- No-device behavior is configurable per alarm: play anyway on the speaker, or skip the alarm.
- Skipping supports a quick "Skip next" action, a manual date picker, and annual exception rules.
- Global and per-alarm skip rules both apply; an alarm can opt out of global rules.
- Annual rules in v0.1: `NTH_WEEKDAY` and `FIXED_DATE`, with labels and a next-three preview.
- Sound types: bundled, system ringtone, user-picked music/audio file, and spoken TTS.
- User-picked audio offers both "copy into app storage" and "link in place", with copy selected by default.
- A home-screen widget is explicitly deferred beyond v0.1.

## Architecture

- `org.psst.PsstApplication` owns an `AppContainer`, which constructs the Room database, settings repository, alarm repository, scheduler, sound library, and audio-device monitor.
- `domain` contains pure models and evaluators: alarm recurrence, skip evaluation, sound specification, device policy, and skip rules.
- `data` contains Room entities/DAOs and DataStore-backed settings.
- `audio` contains the Media3 player abstraction, TTS player, sound resolver, and `AudioDeviceCallback` monitor.
- `scheduling` contains `AlarmManager` scheduling plus boot/time-change receivers.
- `service` contains the foreground ringing service that owns audio, wake lock, auto-stop, snooze, notification actions, and device-change handling.
- `ui` contains Compose screens for the alarm list, alarm editor, rules, global settings, and ringing activity.

## Data model

- `Alarm`: id, label, hour, minute, repeat-day mask, enabled, device policy, no-device behavior, sound specification, ring duration, snooze override, spoken message, spoken repeat mode, spoken gap, chime flag, and `respectGlobalSkipRules`.
- `SkipRule`: id, nullable alarm id, rule type (`NTH_WEEKDAY` or `FIXED_DATE`), nth weekday fields, fixed month/day fields, and label. Null alarm id means a global rule.
- `SkipDate`: id, nullable alarm id, and epoch day. Null alarm id means a global one-off skip date.
- `QuickSkip`: alarm id and epoch day for "Skip next"/"Skip this one".
- `Settings`: default sound, default device policy, default no-device behavior, default ring duration, default snooze, default spoken-repeat settings, and chime default.

## Specific sound/music handling

- The editor opens the Android Storage Access Framework document picker with MIME type `audio/*`.
- The picker requests `FLAG_GRANT_READ_URI_PERMISSION` and `FLAG_GRANT_PERSISTABLE_URI_PERMISSION`; the selected URI permission is persisted with `takePersistableUriPermission`.
- The display name is read from `OpenableColumns.DISPLAY_NAME`.
- The user chooses "Copy for reliability" (default) or "Link in place". Copy mode streams the file into `files/alarm-sounds/<id>.<ext>`; link mode stores only the persisted URI.
- Sound resolution maps bundled refs to `android.resource://`, copied files to app-private `file://` URIs, linked files to persisted SAF URIs, and system sounds to ringtone URIs.
- Missing copied files, revoked permissions, moved documents, and security exceptions fall back to the bundled chime and surface a "Sound unavailable — reselect" message.
- Copied files are removed only when no alarm references them.

## Scheduling and ringing

- `AlarmScheduler` computes the next non-skipped occurrence and schedules it with `AlarmManager.setAlarmClock`; `setAndAllowWhileIdle` is used when exact alarms are unavailable.
- Boot, time-set, timezone-change, and package-replace broadcasts reschedule all enabled alarms.
- Firing an alarm starts `AlarmRingingService` as a foreground service with `mediaPlayback` type, a partial wake lock, an alarm-channel notification, full-screen intent, Dismiss/Snooze/Skip actions, and auto-stop after the configured ring duration.
- Snooze uses the per-alarm override when set, otherwise the global default.
- `AudioDeviceMonitor` checks `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` and registers an `AudioDeviceCallback`. Device changes pause, resume, or stop playback according to the alarm policy and no-device behavior.
- `TextToSpeech` speaks the configured message with `USAGE_ALARM`, repeat mode, gap, `UtteranceProgressListener`, optional chime, and `shutdown()` on stop.

## Permissions

`USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` (capped to SDK 32), `POST_NOTIFICATIONS`, `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `RECEIVE_BOOT_COMPLETED`, `USE_FULL_SCREEN_INTENT`, and `BLUETOOTH_CONNECT`. No broad media-storage permission is requested in v0.1 because SAF document selection is sufficient.

## Verification

- Unit tests cover recurrence calculation, nth-weekday and fixed-date skip rules, quick skips, manual dates, opt-out from global rules, and sound-reference resolution.
- Manual checks cover alarm firing, reboot rescheduling, exact-alarm permission denial, earphone plug/unplug during ringing, TTS repeat/chime, copied-file deletion, linked-file permission revocation, and reboot persistence of SAF grants.
- Build commands: `./gradlew testDebugUnitTest`, `./gradlew lintDebug`, and `./gradlew assembleDebug`.
