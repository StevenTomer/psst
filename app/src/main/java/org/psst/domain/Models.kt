package org.psst.domain

enum class DevicePolicy { WIRED_ONLY, BLUETOOTH_ONLY, ANY_PERSONAL, NONE }

enum class NoDeviceBehavior { SPEAKER, VIBRATE, SKIP }

enum class SoundKind { BUNDLED, SYSTEM, USER_FILE, SPOKEN }

enum class StorageMode { COPY, LINK }

enum class SpokenRepeatMode { ONCE, UNTIL_DISMISSED }

enum class RuleType { NTH_WEEKDAY, FIXED_DATE }

data class SoundSpec(
    val kind: SoundKind = SoundKind.BUNDLED,
    val ref: String = "psst_chime",
    val label: String = "Psst chime",
    val storageMode: StorageMode = StorageMode.COPY,
    val sourceUri: String? = null,
)

data class Alarm(
    val id: Long = 0,
    val label: String = "",
    val hour: Int = 7,
    val minute: Int = 0,
    val repeatDays: Int = 0,
    val enabled: Boolean = true,
    val devicePolicy: DevicePolicy = DevicePolicy.ANY_PERSONAL,
    val noDeviceBehavior: NoDeviceBehavior = NoDeviceBehavior.SKIP,
    val sound: SoundSpec = SoundSpec(),
    val ringDurationSeconds: Int = 120,
    val snoozeSeconds: Int? = null,
    val spokenMessage: String = "",
    val spokenRepeatMode: SpokenRepeatMode = SpokenRepeatMode.ONCE,
    val spokenGapSeconds: Int = 3,
    val chimeEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val gradualVolume: Boolean = false,
    val respectGlobalRules: Boolean = true,
    val oneTimeDate: java.time.LocalDate? = null,
    val lastMissingDeviceAtMillis: Long? = null,
    val finished: Boolean = false,
    val snoozedUntilMillis: Long? = null,
)

val Alarm.displayLabel: String get() = label.ifBlank { "Alarm" }

fun formatTime(hour: Int, minute: Int): String {
    val suffix = if (hour < 12) "AM" else "PM"
    val displayHour = when (hour % 12) {
        0 -> 12
        else -> hour % 12
    }
    return "%d:%02d %s".format(displayHour, minute, suffix)
}

data class SkipRule(
    val id: Long = 0,
    val alarmId: Long? = null,
    val type: RuleType = RuleType.NTH_WEEKDAY,
    val label: String = "Skip rule",
    val nth: Int? = null,
    val weekday: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
)

data class SkipDate(
    val id: Long = 0,
    val alarmId: Long? = null,
    val epochDay: Long = 0,
)

data class QuickSkip(
    val alarmId: Long = 0,
    val epochDay: Long = 0,
)

data class Settings(
    val defaultSound: SoundSpec = SoundSpec(),
    val devicePolicy: DevicePolicy = DevicePolicy.ANY_PERSONAL,
    val noDeviceBehavior: NoDeviceBehavior = NoDeviceBehavior.SKIP,
    val ringDurationSeconds: Int = 120,
    val snoozeSeconds: Int = 600,
    val spokenGapSeconds: Int = 3,
    val spokenRepeatMode: SpokenRepeatMode = SpokenRepeatMode.ONCE,
    val chimeEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val gradualVolume: Boolean = false,
)

data class SkipDecision(
    val skipped: Boolean,
    val reason: String? = null,
)
