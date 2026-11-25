package org.psst

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.psst.domain.Alarm
import org.psst.domain.DAY_MASKS
import org.psst.domain.WEEKEND_MASK
import org.psst.domain.repeatLabel
import org.psst.domain.nextOccurrence
import org.psst.domain.armOneTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmTimeCalculatorTest {
    @Test
    fun weekendAlarmRunsOnSaturdayAndSundayThenSkipsToNextSaturday() {
        val alarm = Alarm(hour = 7, repeatDays = WEEKEND_MASK)
        val saturday = LocalDateTime.of(2026, 11, 28, 7, 0)
        val sunday = saturday.plusDays(1)
        assertEquals("Weekends", repeatLabel(alarm.repeatDays))
        assertEquals(saturday, nextOccurrence(alarm, saturday.minusDays(1)))
        assertEquals(sunday, nextOccurrence(alarm, saturday))
        assertEquals(saturday.plusWeeks(1), nextOccurrence(alarm, sunday))
    }
    @Test
    fun nextOccurrenceCanBeToday() {
        val alarm = Alarm(hour = 7, minute = 30, repeatDays = DAY_MASKS[DayOfWeek.TUESDAY]!!)
        val result = nextOccurrence(alarm, LocalDateTime.of(2026, 11, 24, 6, 0))
        assertEquals(LocalDateTime.of(2026, 11, 24, 7, 30), result)
    }

    @Test
    fun nextOccurrenceMovesToNextMatchingDay() {
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = DAY_MASKS[DayOfWeek.THURSDAY]!!)
        val result = nextOccurrence(alarm, LocalDateTime.of(2026, 11, 24, 6, 0))
        assertEquals(LocalDateTime.of(2026, 11, 26, 7, 0), result)
    }

    @Test
    fun skippedDayIsAdvancedToNextAllowedDay() {
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = DAY_MASKS.values.sum())
        val result = nextOccurrence(alarm, LocalDateTime.of(2026, 11, 24, 6, 0)) { date -> date == LocalDate.of(2026, 11, 24) }
        assertEquals(LocalDateTime.of(2026, 11, 25, 7, 0), result)
    }

    @Test
    fun oneTimeAlarmInThePastReturnsNull() {
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = 0)
        val result = nextOccurrence(alarm, LocalDateTime.of(2026, 11, 24, 8, 0))
        assertNull(result)
    }

    @Test
    fun oneTimeAlarmSavedAfterItsTimeStaysOnTomorrowAcrossReschedules() {
        val saved = Alarm(hour = 7).armOneTime(LocalDateTime.of(2026, 11, 24, 8, 0))
        val due = LocalDateTime.of(2026, 11, 25, 7, 0)
        assertEquals(due, nextOccurrence(saved, due.minusHours(12)))
        assertEquals(due, nextOccurrence(saved, due.minusMinutes(1)))
        assertNull(nextOccurrence(saved, due.plusDays(1).minusMinutes(1)))
    }

    @Test
    fun oneTimeAlarmSkippedOnTargetDateDoesNotRollOver() {
        val now = LocalDateTime.of(2026, 11, 24, 8, 0)
        val saved = Alarm(hour = 7).armOneTime(now)
        assertNull(nextOccurrence(saved, now) { it == LocalDate.of(2026, 11, 25) })
    }

    @Test
    fun snoozedOneTimeAlarmStaysScheduledUntilItFinishes() {
        val due = LocalDateTime.of(2026, 11, 24, 7, 0)
        val original = Alarm(hour = 7).armOneTime(due.minusHours(1))
        val snooze = due.plusMinutes(10)
        val epoch = snooze.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val deferred = original.copy(snoozedUntilMillis = epoch)
        assertEquals(snooze, nextOccurrence(deferred, due.plusMinutes(1)))
        assertNull(nextOccurrence(deferred.copy(enabled = false, finished = true), due.plusMinutes(1)))
        val rearmed = deferred.copy(enabled = true, finished = true).armOneTime(snooze.plusMinutes(1))
        assertEquals(due.plusDays(1), nextOccurrence(rearmed, snooze.plusMinutes(1)))
    }
}
