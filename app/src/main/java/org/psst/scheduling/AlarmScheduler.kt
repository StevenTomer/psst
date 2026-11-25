package org.psst.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.flow.first
import org.psst.data.SettingsRepository
import org.psst.data.SkipData
import org.psst.data.AlarmRepository
import org.psst.data.SoundLibrary
import org.psst.domain.Alarm
import org.psst.domain.nextOccurrence
import org.psst.ui.MainActivity
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmScheduler(
    private val context: Context,
    private val repository: AlarmRepository,
    private val settings: SettingsRepository,
    private val soundLibrary: SoundLibrary,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun scheduleAll() {
        val alarms = repository.alarms.first()
        alarms.forEach { schedule(it) }
    }

    suspend fun schedule(alarm: Alarm) {
        if (!alarm.enabled) {
            cancel(alarm.id)
            return
        }
        val data = repository.skipData.first()
        val now = LocalDateTime.now()
        val trigger = nextOccurrence(alarm, now) { date -> repository.skipDecision(alarm, date, data).skipped }
        if (trigger == null) {
            cancel(alarm.id)
            return
        }
        scheduleFor(alarm, trigger)
    }

    suspend fun scheduleFor(alarm: Alarm, trigger: LocalDateTime) {
        val time = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pendingIntent = pendingIntent(alarm.id)
        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canScheduleExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                alarm.id.toInt() + 100000,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(time, showIntent), pendingIntent)
                return
            } catch (_: SecurityException) {
                // Exact-alarm access can change between the permission check and scheduling.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pendingIntent)
    }

    suspend fun scheduleAfterSkip(alarmId: Long) {
        val alarm = repository.getAlarm(alarmId) ?: return
        schedule(alarm)
    }

    fun cancel(alarmId: Long) {
        alarmManager.cancel(pendingIntent(alarmId))
    }

    fun canScheduleExactAlarms(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    private fun pendingIntent(alarmId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_ALARM = "org.psst.action.ALARM"
        const val EXTRA_ALARM_ID = "org.psst.extra.ALARM_ID"
    }
}

internal fun skipDataOrEmpty(data: SkipData?) = data ?: SkipData()
