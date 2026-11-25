package org.psst.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

val DAY_MASKS: Map<DayOfWeek, Int> = mapOf(
    DayOfWeek.SUNDAY to 1,
    DayOfWeek.MONDAY to 2,
    DayOfWeek.TUESDAY to 4,
    DayOfWeek.WEDNESDAY to 8,
    DayOfWeek.THURSDAY to 16,
    DayOfWeek.FRIDAY to 32,
    DayOfWeek.SATURDAY to 64,
)

val DAY_LABELS: Map<DayOfWeek, String> = mapOf(
    DayOfWeek.SUNDAY to "Sun",
    DayOfWeek.MONDAY to "Mon",
    DayOfWeek.TUESDAY to "Tue",
    DayOfWeek.WEDNESDAY to "Wed",
    DayOfWeek.THURSDAY to "Thu",
    DayOfWeek.FRIDAY to "Fri",
    DayOfWeek.SATURDAY to "Sat",
)

val WEEKEND_MASK = DAY_MASKS.getValue(DayOfWeek.SATURDAY) or DAY_MASKS.getValue(DayOfWeek.SUNDAY)
val DAILY_MASK = DAY_MASKS.values.sum()
val WEEKDAY_MASK = DAILY_MASK xor WEEKEND_MASK

fun repeatLabel(mask: Int): String {
    if (mask == 0) return "One-time"
    if (mask == DAILY_MASK) return "Daily"
    if (mask == WEEKEND_MASK) return "Weekends"
    if (mask == WEEKDAY_MASK) return "Weekdays"
    return DayOfWeek.entries
        .filter { mask and (DAY_MASKS[it] ?: 0) != 0 }
        .joinToString(", ") { DAY_LABELS[it] ?: it.name }
}

fun nextOccurrence(
    alarm: Alarm,
    now: LocalDateTime,
    isSkipped: (LocalDate) -> Boolean = { false },
): LocalDateTime? {
    if (!alarm.enabled) return null
    alarm.snoozedUntilMillis?.let {
        val snooze = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
        if (snooze.isAfter(now)) return snooze
    }
    if (alarm.repeatDays == 0) {
        val date = alarm.oneTimeDate ?: now.toLocalDate()
        return date.atTime(alarm.hour, alarm.minute).takeIf { it.isAfter(now) && !isSkipped(date) }
    }
    for (offset in 0 until 730) {
        val date = now.toLocalDate().plusDays(offset.toLong())
        val candidate = date.atTime(alarm.hour, alarm.minute)
        if (!candidate.isAfter(now)) continue
        if (alarm.repeatDays and (DAY_MASKS[date.dayOfWeek] ?: 0) == 0) continue
        if (isSkipped(date)) continue
        return candidate
    }
    return null
}

fun Alarm.armOneTime(now: LocalDateTime): Alarm {
    if (repeatDays != 0) return copy(oneTimeDate = null, finished = false, snoozedUntilMillis = null)
    val today = now.toLocalDate()
    val date = if (today.atTime(hour, minute).isAfter(now)) today else today.plusDays(1)
    return copy(oneTimeDate = date, finished = false, snoozedUntilMillis = null)
}

fun upcomingDates(alarm: Alarm, from: LocalDate, count: Int, isSkipped: (LocalDate) -> Boolean): List<LocalDate> {
    val result = mutableListOf<LocalDate>()
    var date = from
    while (result.size < count && result.size < 730) {
        if (alarm.repeatDays == 0 && date != from) break
        if (alarm.repeatDays == 0 || alarm.repeatDays and (DAY_MASKS[date.dayOfWeek] ?: 0) != 0) {
            if (!isSkipped(date)) result += date
        }
        date = date.plusDays(1)
    }
    return result
}
