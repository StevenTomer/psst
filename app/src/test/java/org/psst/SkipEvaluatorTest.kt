package org.psst

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.psst.domain.Alarm
import org.psst.domain.QuickSkip
import org.psst.domain.RuleType
import org.psst.domain.SkipDate
import org.psst.domain.SkipRule
import org.psst.domain.evaluateSkip
import java.time.LocalDate

class SkipEvaluatorTest {
    private val alarm = Alarm(id = 1, label = "Turkey")

    @Test
    fun nthWeekdayMatchesThanksgiving() {
        val rule = SkipRule(type = RuleType.NTH_WEEKDAY, month = 11, nth = 4, weekday = 4, label = "Thanksgiving")
        val result = evaluateSkip(alarm, LocalDate.of(2026, 11, 26), listOf(rule), emptyList(), emptyList(), emptyList())
        assertTrue(result.skipped)
        assertTrue(result.reason?.contains("Thanksgiving") == true)
    }

    @Test
    fun fixedDateMatchesBirthday() {
        val rule = SkipRule(type = RuleType.FIXED_DATE, month = 12, day = 25, label = "Christmas")
        val result = evaluateSkip(alarm, LocalDate.of(2026, 12, 25), listOf(rule), emptyList(), emptyList(), emptyList())
        assertTrue(result.skipped)
    }

    @Test
    fun quickSkipAppliesOnlyToItsAlarmAndDate() {
        val date = LocalDate.of(2026, 11, 24)
        val skips = listOf(QuickSkip(1, date.toEpochDay()))
        assertTrue(evaluateSkip(alarm, date, emptyList(), emptyList(), emptyList(), skips).skipped)
        assertFalse(evaluateSkip(alarm.copy(id = 2), date, emptyList(), emptyList(), emptyList(), skips).skipped)
        assertFalse(evaluateSkip(alarm, date.plusDays(1), emptyList(), emptyList(), emptyList(), skips).skipped)
    }

    @Test
    fun globalOneOffDateCanSkipEveryAlarm() {
        val date = LocalDate.of(2026, 11, 24)
        val dates = listOf(SkipDate(id = 1, alarmId = null, epochDay = date.toEpochDay()))
        assertTrue(evaluateSkip(alarm, date, emptyList(), emptyList(), dates, emptyList()).skipped)
    }

    @Test
    fun alarmCanOptOutOfGlobalRules() {
        val rule = SkipRule(alarmId = null, type = RuleType.FIXED_DATE, month = 11, day = 24, label = "Global")
        val optOut = alarm.copy(respectGlobalRules = false)
        assertFalse(evaluateSkip(optOut, LocalDate.of(2026, 11, 24), listOf(rule), emptyList(), emptyList(), emptyList()).skipped)
    }

    @Test
    fun localRuleStillAppliesAfterGlobalOptOut() {
        val rule = SkipRule(alarmId = 1, type = RuleType.FIXED_DATE, month = 11, day = 24, label = "Local")
        val optOut = alarm.copy(respectGlobalRules = false)
        assertTrue(evaluateSkip(optOut, LocalDate.of(2026, 11, 24), emptyList(), listOf(rule), emptyList(), emptyList()).skipped)
    }
}
