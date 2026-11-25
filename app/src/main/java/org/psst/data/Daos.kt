package org.psst.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute, label")
    fun observeAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun get(id: Long): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AlarmEntity): Long

    @Update
    suspend fun update(entity: AlarmEntity)

    @Query("UPDATE alarms SET lastMissingDeviceAtMillis = :time WHERE id = :id")
    suspend fun setMissingDeviceTime(id: Long, time: Long?)

    @Query("UPDATE alarms SET enabled = 0, finished = 1, snoozedUntilMillis = NULL WHERE id = :id AND enabled = 1 AND repeatDays = 0 AND oneTimeEpochDay IS :date AND hour = :hour AND minute = :minute AND snoozedUntilMillis IS :snooze")
    suspend fun finishOneTime(id: Long, date: Long?, hour: Int, minute: Int, snooze: Long?)

    @Query("UPDATE alarms SET snoozedUntilMillis = :time WHERE id = :id AND enabled = 1")
    suspend fun setSnooze(id: Long, time: Long?)

    @Delete
    suspend fun delete(entity: AlarmEntity)
}

@Dao
interface SkipRuleDao {
    @Query("SELECT * FROM skip_rules ORDER BY label")
    fun observeRules(): Flow<List<SkipRuleEntity>>

    @Query("SELECT * FROM skip_rules WHERE alarmId IS NULL ORDER BY label")
    fun observeGlobalRules(): Flow<List<SkipRuleEntity>>

    @Query("SELECT * FROM skip_rules WHERE alarmId = :alarmId ORDER BY label")
    fun observeRulesForAlarm(alarmId: Long): Flow<List<SkipRuleEntity>>

    @Query("SELECT * FROM skip_rules WHERE id = :id")
    suspend fun get(id: Long): SkipRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SkipRuleEntity): Long

    @Update
    suspend fun update(entity: SkipRuleEntity)

    @Delete
    suspend fun delete(entity: SkipRuleEntity)
}

@Dao
interface SkipDateDao {
    @Query("SELECT * FROM skip_dates ORDER BY epochDay")
    fun observeDates(): Flow<List<SkipDateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SkipDateEntity): Long

    @Delete
    suspend fun delete(entity: SkipDateEntity)
}

@Dao
interface QuickSkipDao {
    @Query("SELECT * FROM quick_skips ORDER BY epochDay")
    fun observeQuickSkips(): Flow<List<QuickSkipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuickSkipEntity)

    @Query("DELETE FROM quick_skips WHERE alarmId = :alarmId AND epochDay = :epochDay")
    suspend fun delete(alarmId: Long, epochDay: Long)
}
