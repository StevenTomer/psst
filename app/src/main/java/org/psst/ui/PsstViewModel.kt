package org.psst.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.psst.appContainer
import org.psst.domain.Alarm
import org.psst.domain.QuickSkip
import org.psst.domain.Settings
import org.psst.domain.SkipDate
import org.psst.domain.SkipRule
import org.psst.domain.nextOccurrence
import org.psst.domain.armOneTime
import org.psst.service.AlarmRingingService
import org.psst.service.RingingState
import java.time.LocalDateTime
import java.time.LocalDate

data class PsstUiState(
    val alarms: List<Alarm> = emptyList(),
    val rules: List<SkipRule> = emptyList(),
    val skipDates: List<SkipDate> = emptyList(),
    val quickSkips: List<QuickSkip> = emptyList(),
    val settings: Settings = Settings(),
)

class PsstViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.appContainer

    val state = combine(
        container.repository.alarms,
        container.repository.rules,
        container.repository.skipDates,
        container.repository.quickSkips,
        container.settings.settings,
    ) { alarms, rules, dates, quickSkips, settings ->
        PsstUiState(alarms, rules, dates, quickSkips, settings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PsstUiState())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            container.settings.migrateDefaults()
            container.scheduler.scheduleAll()
        }
    }

    fun stopRinging() {
        val alarmId = RingingState.activeAlarmId.value ?: return
        AlarmRingingService.stop(getApplication(), alarmId)
    }

    fun loadAlarm(id: Long, onLoaded: (Alarm?) -> Unit) {
        viewModelScope.launch {
            val alarm = withContext(Dispatchers.IO) { container.repository.getAlarm(id) }
            onLoaded(alarm)
        }
    }

    fun saveAlarm(alarm: Alarm, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                val armed = alarm.copy(enabled = true).armOneTime(LocalDateTime.now())
                val id = container.repository.save(armed)
                container.scheduler.schedule(armed.copy(id = id))
                container.soundLibrary.deleteUnused(container.repository.alarms.first().map { it.sound } + container.settings.settings.first().defaultSound)
                id
            }
            onSaved(id)
        }
    }

    fun deleteAlarm(alarm: Alarm, onDeleted: (Alarm) -> Unit) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                val current = container.repository.getAlarm(alarm.id) ?: return@withContext null
                container.scheduler.cancel(alarm.id)
                container.repository.delete(current)
                current
            }
            deleted?.let(onDeleted)
        }
    }

    fun restoreAlarm(alarm: Alarm) {
        viewModelScope.launch(Dispatchers.IO) {
            container.repository.restore(alarm)
            container.scheduler.schedule(alarm)
        }
    }

    fun setEnabled(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val current = container.repository.getAlarm(alarm.id) ?: return@withContext
                val updated = current.copy(enabled = enabled).let {
                    if (enabled) it.armOneTime(LocalDateTime.now()) else it.copy(snoozedUntilMillis = null)
                }
                container.repository.save(updated)
                container.scheduler.schedule(updated)
            }
        }
    }

    fun skipNext(alarm: Alarm, date: LocalDate, onSkipped: () -> Unit) {
        viewModelScope.launch {
            val skipped = withContext(Dispatchers.IO) {
                val current = container.repository.getAlarm(alarm.id) ?: return@withContext false
                val data = container.repository.skipData.first()
                val next = nextOccurrence(current, LocalDateTime.now()) { candidate ->
                    container.repository.skipDecision(current, candidate, data).skipped
                }?.toLocalDate()
                if (next != date) return@withContext false
                container.repository.addQuickSkip(alarm.id, date)
                container.scheduler.schedule(current)
                true
            }
            if (skipped) onSkipped()
        }
    }

    fun undoSkip(alarmId: Long, date: LocalDate) {
        viewModelScope.launch(Dispatchers.IO) {
            container.repository.removeQuickSkip(alarmId, date)
            container.scheduler.scheduleAfterSkip(alarmId)
        }
    }

    fun scheduleTestAlarm(onScheduled: (LocalDateTime) -> Unit) {
        viewModelScope.launch {
            val trigger = withContext(Dispatchers.IO) {
                val settings = container.settings.settings.first()
                val now = LocalDateTime.now()
                val target = now.plusMinutes(1).withSecond(0).withNano(0).let {
                    if (it.isBefore(now.plusSeconds(30))) it.plusMinutes(1) else it
                }
                val test = Alarm(
                    label = "Test alarm", hour = target.hour, minute = target.minute,
                    oneTimeDate = target.toLocalDate(), devicePolicy = settings.devicePolicy,
                    noDeviceBehavior = settings.noDeviceBehavior, sound = settings.defaultSound,
                    vibrationEnabled = settings.vibrationEnabled, ringDurationSeconds = 20,
                    gradualVolume = settings.gradualVolume,
                    respectGlobalRules = false, snoozeSeconds = settings.snoozeSeconds,
                    chimeEnabled = settings.chimeEnabled,
                )
                val id = container.repository.save(test)
                container.scheduler.scheduleFor(test.copy(id = id), target)
                target
            }
            onScheduled(trigger)
        }
    }

    fun saveRule(rule: SkipRule) {
        viewModelScope.launch(Dispatchers.IO) {
            container.repository.saveRule(rule)
            container.scheduler.scheduleAll()
        }
    }

    fun deleteRule(rule: SkipRule) {
        viewModelScope.launch(Dispatchers.IO) {
            container.repository.deleteRule(rule)
            container.scheduler.scheduleAll()
        }
    }

    fun addSkipDate(alarmId: Long?, date: java.time.LocalDate) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.repository.addSkipDate(alarmId, date)
                container.scheduler.scheduleAll()
            }
        }
    }

    fun deleteSkipDate(date: SkipDate) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.repository.deleteSkipDate(date)
                container.scheduler.scheduleAll()
            }
        }
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.settings.update(transform) }
        }
    }

    fun rescheduleAll() {
        viewModelScope.launch(Dispatchers.IO) { container.scheduler.scheduleAll() }
    }
}
