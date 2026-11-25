package org.psst.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.psst.domain.DevicePolicy
import org.psst.domain.NoDeviceBehavior
import org.psst.domain.Settings
import org.psst.domain.SoundKind
import org.psst.domain.SoundSpec
import org.psst.domain.SpokenRepeatMode
import org.psst.domain.StorageMode
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "psst_settings")

private object Keys {
    val soundKind = stringPreferencesKey("sound_kind")
    val soundRef = stringPreferencesKey("sound_ref")
    val soundLabel = stringPreferencesKey("sound_label")
    val soundStorageMode = stringPreferencesKey("sound_storage_mode")
    val soundSourceUri = stringPreferencesKey("sound_source_uri")
    val devicePolicy = stringPreferencesKey("device_policy")
    val noDeviceBehavior = stringPreferencesKey("no_device_behavior")
    val ringDuration = intPreferencesKey("ring_duration_seconds")
    val snoozeSeconds = intPreferencesKey("snooze_seconds")
    val spokenGap = intPreferencesKey("spoken_gap_seconds")
    val spokenRepeat = stringPreferencesKey("spoken_repeat_mode")
    val chimeEnabled = booleanPreferencesKey("chime_enabled")
    val vibrationEnabled = booleanPreferencesKey("vibration_enabled")
    val gradualVolume = booleanPreferencesKey("gradual_volume")
    val defaultsMigrated = booleanPreferencesKey("no_device_behavior_defaults_migrated")
}

class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    val settings: Flow<Settings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toSettings() }

    suspend fun update(transform: (Settings) -> Settings) {
        dataStore.updateData { preferences ->
            val current = preferences.toSettings()
            preferences.toPrefs(transform(current))
        }
    }

    suspend fun migrateDefaults() {
        dataStore.updateData { preferences ->
            if (preferences[Keys.defaultsMigrated] == true) {
                preferences
            } else {
                val current = preferences.toSettings()
                preferences.toMutablePreferences().apply {
                    if (current.noDeviceBehavior == NoDeviceBehavior.SPEAKER) {
                        this[Keys.noDeviceBehavior] = NoDeviceBehavior.SKIP.name
                    }
                    this[Keys.defaultsMigrated] = true
                }.toPreferences()
            }
        }
    }

    private fun Preferences.toSettings(): Settings = Settings(
        defaultSound = SoundSpec(
            kind = this[Keys.soundKind].orEmpty().ifEmpty { SoundKind.BUNDLED.name }.asEnum(SoundKind.BUNDLED),
            ref = this[Keys.soundRef] ?: "psst_chime",
            label = this[Keys.soundLabel] ?: "Psst chime",
            storageMode = this[Keys.soundStorageMode].orEmpty().ifEmpty { StorageMode.COPY.name }.asEnum(StorageMode.COPY),
            sourceUri = this[Keys.soundSourceUri],
        ),
        devicePolicy = this[Keys.devicePolicy].orEmpty().ifEmpty { DevicePolicy.ANY_PERSONAL.name }.asEnum(DevicePolicy.ANY_PERSONAL),
        noDeviceBehavior = this[Keys.noDeviceBehavior].orEmpty().ifEmpty { NoDeviceBehavior.SKIP.name }.asEnum(NoDeviceBehavior.SKIP),
        ringDurationSeconds = this[Keys.ringDuration] ?: 120,
        snoozeSeconds = this[Keys.snoozeSeconds] ?: 600,
        spokenGapSeconds = this[Keys.spokenGap] ?: 3,
        spokenRepeatMode = this[Keys.spokenRepeat].orEmpty().ifEmpty { SpokenRepeatMode.ONCE.name }.asEnum(SpokenRepeatMode.ONCE),
        chimeEnabled = this[Keys.chimeEnabled] ?: true,
        vibrationEnabled = this[Keys.vibrationEnabled] ?: true,
        gradualVolume = this[Keys.gradualVolume] ?: false,
    )

    private fun Preferences.toPrefs(settings: Settings): Preferences = toMutablePreferences().apply {
        this[Keys.soundKind] = settings.defaultSound.kind.name
        this[Keys.soundRef] = settings.defaultSound.ref
        this[Keys.soundLabel] = settings.defaultSound.label
        this[Keys.soundStorageMode] = settings.defaultSound.storageMode.name
        if (settings.defaultSound.sourceUri == null) remove(Keys.soundSourceUri) else this[Keys.soundSourceUri] = settings.defaultSound.sourceUri
        this[Keys.devicePolicy] = settings.devicePolicy.name
        this[Keys.noDeviceBehavior] = settings.noDeviceBehavior.name
        this[Keys.ringDuration] = settings.ringDurationSeconds
        this[Keys.snoozeSeconds] = settings.snoozeSeconds
        this[Keys.spokenGap] = settings.spokenGapSeconds
        this[Keys.spokenRepeat] = settings.spokenRepeatMode.name
        this[Keys.chimeEnabled] = settings.chimeEnabled
        this[Keys.vibrationEnabled] = settings.vibrationEnabled
        this[Keys.gradualVolume] = settings.gradualVolume
        this[Keys.defaultsMigrated] = true
    }.toPreferences()
}
