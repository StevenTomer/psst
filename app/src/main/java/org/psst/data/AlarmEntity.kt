package org.psst.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import org.psst.domain.Alarm
import org.psst.domain.DevicePolicy
import org.psst.domain.NoDeviceBehavior
import org.psst.domain.SoundKind
import org.psst.domain.SoundSpec
import org.psst.domain.SpokenRepeatMode
import org.psst.domain.StorageMode

inline fun <reified T : Enum<T>> String.asEnum(default: T): T =
    enumValues<T>().firstOrNull { it.name == this } ?: default

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val hour: Int,
    val minute: Int,
    val repeatDays: Int,
    val enabled: Boolean,
    val devicePolicy: String,
    val noDeviceBehavior: String,
    val soundKind: String,
    val soundRef: String,
    val soundLabel: String,
    val soundStorageMode: String,
    val soundSourceUri: String?,
    val ringDurationSeconds: Int,
    val snoozeSeconds: Int?,
    val spokenMessage: String,
    val spokenRepeatMode: String,
    val spokenGapSeconds: Int,
    val chimeEnabled: Boolean,
    val vibrationEnabled: Boolean,
    @ColumnInfo(defaultValue = "0") val gradualVolume: Boolean = false,
    val respectGlobalRules: Boolean,
    val oneTimeEpochDay: Long? = null,
    val lastMissingDeviceAtMillis: Long? = null,
    @ColumnInfo(defaultValue = "0") val finished: Boolean = false,
    val snoozedUntilMillis: Long? = null,
)

fun AlarmEntity.toDomain(): Alarm = Alarm(
    id = id,
    label = label,
    hour = hour,
    minute = minute,
    repeatDays = repeatDays,
    enabled = enabled,
    devicePolicy = devicePolicy.asEnum(DevicePolicy.ANY_PERSONAL),
    noDeviceBehavior = noDeviceBehavior.asEnum(NoDeviceBehavior.SKIP),
    sound = SoundSpec(
        kind = soundKind.asEnum(SoundKind.BUNDLED),
        ref = soundRef,
        label = soundLabel,
        storageMode = soundStorageMode.asEnum(StorageMode.COPY),
        sourceUri = soundSourceUri,
    ),
    ringDurationSeconds = ringDurationSeconds,
    snoozeSeconds = snoozeSeconds,
    spokenMessage = spokenMessage,
    spokenRepeatMode = spokenRepeatMode.asEnum(SpokenRepeatMode.ONCE),
    spokenGapSeconds = spokenGapSeconds,
    chimeEnabled = chimeEnabled,
    vibrationEnabled = vibrationEnabled,
    gradualVolume = gradualVolume,
    respectGlobalRules = respectGlobalRules,
    oneTimeDate = oneTimeEpochDay?.let(java.time.LocalDate::ofEpochDay),
    lastMissingDeviceAtMillis = lastMissingDeviceAtMillis,
    finished = finished,
    snoozedUntilMillis = snoozedUntilMillis,
)

fun Alarm.toEntity(): AlarmEntity = AlarmEntity(
    id = id,
    label = label,
    hour = hour,
    minute = minute,
    repeatDays = repeatDays,
    enabled = enabled,
    devicePolicy = devicePolicy.name,
    noDeviceBehavior = noDeviceBehavior.name,
    soundKind = sound.kind.name,
    soundRef = sound.ref,
    soundLabel = sound.label,
    soundStorageMode = sound.storageMode.name,
    soundSourceUri = sound.sourceUri,
    ringDurationSeconds = ringDurationSeconds,
    snoozeSeconds = snoozeSeconds,
    spokenMessage = spokenMessage,
    spokenRepeatMode = spokenRepeatMode.name,
    spokenGapSeconds = spokenGapSeconds,
    chimeEnabled = chimeEnabled,
    vibrationEnabled = vibrationEnabled,
    gradualVolume = gradualVolume,
    respectGlobalRules = respectGlobalRules,
    oneTimeEpochDay = oneTimeDate?.toEpochDay(),
    lastMissingDeviceAtMillis = lastMissingDeviceAtMillis,
    finished = finished,
    snoozedUntilMillis = snoozedUntilMillis,
)
