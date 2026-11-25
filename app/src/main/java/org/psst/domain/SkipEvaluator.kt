package org.psst.domain

import java.time.LocalDate

fun ruleMatches(rule: SkipRule, date: LocalDate): Boolean = when (rule.type) {
    RuleType.FIXED_DATE -> rule.month == date.monthValue && rule.day == date.dayOfMonth
    RuleType.NTH_WEEKDAY -> {
        val nth = (date.dayOfMonth - 1) / 7 + 1
        rule.month == date.monthValue &&
            rule.weekday == date.dayOfWeek.value &&
            rule.nth == nth
    }
}

fun ruleDescription(rule: SkipRule): String = when (rule.type) {
    RuleType.FIXED_DATE -> "${rule.label}: every ${rule.month}/${rule.day}"
    RuleType.NTH_WEEKDAY -> "${rule.label}: ${rule.nth}${ordinal(rule.nth ?: 1)} ${weekdayName(rule.weekday ?: 1)} of month ${rule.month ?: 1}"
}

private fun ordinal(value: Int): String = when {
    value % 100 in 11..13 -> "th"
    value % 10 == 1 -> "st"
    value % 10 == 2 -> "nd"
    value % 10 == 3 -> "rd"
    else -> "th"
}

private fun weekdayName(value: Int): String = when (value) {
    1 -> "Monday"
    2 -> "Tuesday"
    3 -> "Wednesday"
    4 -> "Thursday"
    5 -> "Friday"
    6 -> "Saturday"
    7 -> "Sunday"
    else -> "day"
}

fun evaluateSkip(
    alarm: Alarm,
    date: LocalDate,
    globalRules: List<SkipRule>,
    alarmRules: List<SkipRule>,
    skipDates: List<SkipDate>,
    quickSkips: List<QuickSkip>,
): SkipDecision {
    val epochDay = date.toEpochDay()
    if (quickSkips.any { it.alarmId == alarm.id && it.epochDay == epochDay }) {
        return SkipDecision(true, "Skipped for this date")
    }
    skipDates.firstOrNull { (it.alarmId == null || it.alarmId == alarm.id) && it.epochDay == epochDay }?.let {
        return SkipDecision(true, "One-off skip date")
    }
    if (alarm.respectGlobalRules) {
        globalRules.firstOrNull { ruleMatches(it, date) }?.let {
            return SkipDecision(true, ruleDescription(it))
        }
    }
    alarmRules.firstOrNull { ruleMatches(it, date) }?.let {
        return SkipDecision(true, ruleDescription(it))
    }
    return SkipDecision(false)
}
