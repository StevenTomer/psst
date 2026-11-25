package org.psst.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.psst.domain.QuickSkip
import org.psst.domain.RuleType
import org.psst.domain.SkipDate
import org.psst.domain.SkipRule

@Entity(tableName = "skip_rules")
data class SkipRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmId: Long?,
    val type: String,
    val label: String,
    val nth: Int?,
    val weekday: Int?,
    val month: Int?,
    val day: Int?,
)

fun SkipRuleEntity.toDomain(): SkipRule = SkipRule(
    id = id,
    alarmId = alarmId,
    type = type.asEnum(RuleType.NTH_WEEKDAY),
    label = label,
    nth = nth,
    weekday = weekday,
    month = month,
    day = day,
)

fun SkipRule.toEntity(): SkipRuleEntity = SkipRuleEntity(
    id = id,
    alarmId = alarmId,
    type = type.name,
    label = label,
    nth = nth,
    weekday = weekday,
    month = month,
    day = day,
)

@Entity(tableName = "skip_dates")
data class SkipDateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmId: Long?,
    val epochDay: Long,
)

fun SkipDateEntity.toDomain(): SkipDate = SkipDate(id, alarmId, epochDay)

fun SkipDate.toEntity(): SkipDateEntity = SkipDateEntity(id, alarmId, epochDay)

@Entity(tableName = "quick_skips", primaryKeys = ["alarmId", "epochDay"])
data class QuickSkipEntity(
    val alarmId: Long,
    val epochDay: Long,
)

fun QuickSkipEntity.toDomain(): QuickSkip = QuickSkip(alarmId, epochDay)

fun QuickSkip.toEntity(): QuickSkipEntity = QuickSkipEntity(alarmId, epochDay)
