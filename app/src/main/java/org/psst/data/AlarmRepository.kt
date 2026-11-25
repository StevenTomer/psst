package org.psst.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.psst.domain.Alarm
import org.psst.domain.QuickSkip
import org.psst.domain.SkipDate
import org.psst.domain.SkipDecision
import org.psst.domain.SkipRule
import org.psst.domain.evaluateSkip
import java.time.LocalDate

data class SkipData(
    val rules: List<SkipRule> = emptyList(),
    val dates: List<SkipDate> = emptyList(),
    val quickSkips: List<QuickSkip> = emptyList(),
)

class AlarmRepository(
    private val alarmDao: AlarmDao,
    private val ruleDao: SkipRuleDao,
    private val dateDao: SkipDateDao,
    private val quickSkipDao: QuickSkipDao,
) {
    val alarms: Flow<List<Alarm>> = alarmDao.observeAlarms().map { entities -> entities.map { it.toDomain() } }
    val rules: Flow<List<SkipRule>> = ruleDao.observeRules().map { entities -> entities.map { it.toDomain() } }
    val skipDates: Flow<List<SkipDate>> = dateDao.observeDates().map { entities -> entities.map { it.toDomain() } }
    val quickSkips: Flow<List<QuickSkip>> = quickSkipDao.observeQuickSkips().map { entities -> entities.map { it.toDomain() } }

    val skipData: Flow<SkipData> = combine(rules, skipDates, quickSkips) { ruleList, dates, skips ->
        SkipData(ruleList, dates, skips)
    }

    suspend fun getAlarm(id: Long): Alarm? = alarmDao.get(id)?.toDomain()

    suspend fun recordMissingDevice(id: Long, time: Long?) = alarmDao.setMissingDeviceTime(id, time)

    suspend fun finishOneTime(alarm: Alarm) = alarmDao.finishOneTime(
        alarm.id, alarm.oneTimeDate?.toEpochDay(), alarm.hour, alarm.minute, alarm.snoozedUntilMillis,
    )

    suspend fun setSnooze(id: Long, time: Long?) = alarmDao.setSnooze(id, time)

    suspend fun save(alarm: Alarm): Long {
        val entity = alarm.toEntity()
        return if (alarm.id == 0L) alarmDao.insert(entity) else {
            alarmDao.update(entity)
            alarm.id
        }
    }

    suspend fun delete(alarm: Alarm) = alarmDao.delete(alarm.toEntity())

    suspend fun restore(alarm: Alarm) = alarmDao.insert(alarm.toEntity())

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        val entity = alarmDao.get(id) ?: return
        alarmDao.update(entity.copy(enabled = enabled))
    }

    suspend fun addQuickSkip(alarmId: Long, date: LocalDate) {
        quickSkipDao.insert(QuickSkipEntity(alarmId, date.toEpochDay()))
    }

    suspend fun removeQuickSkip(alarmId: Long, date: LocalDate) = quickSkipDao.delete(alarmId, date.toEpochDay())

    suspend fun saveRule(rule: SkipRule): Long {
        val entity = rule.toEntity()
        return if (rule.id == 0L) ruleDao.insert(entity) else {
            ruleDao.update(entity)
            rule.id
        }
    }

    suspend fun deleteRule(rule: SkipRule) = ruleDao.delete(rule.toEntity())

    suspend fun addSkipDate(alarmId: Long?, date: LocalDate) {
        dateDao.insert(SkipDateEntity(alarmId = alarmId, epochDay = date.toEpochDay()))
    }

    suspend fun deleteSkipDate(date: SkipDate) = dateDao.delete(date.toEntity())

    fun skipDecision(alarm: Alarm, date: LocalDate, data: SkipData): SkipDecision {
        val globalRules = data.rules.filter { it.alarmId == null }
        val alarmRules = data.rules.filter { it.alarmId == alarm.id }
        return evaluateSkip(alarm, date, globalRules, alarmRules, data.dates, data.quickSkips)
    }
}
