package org.psst.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.psst.R
import org.psst.appContainer
import org.psst.audio.AlarmAudioPlayer
import org.psst.audio.SpokenAlarmPlayer
import org.psst.domain.Alarm
import org.psst.domain.NoDeviceBehavior
import org.psst.domain.displayLabel
import org.psst.domain.formatTime
import org.psst.domain.Settings
import org.psst.domain.SoundKind
import org.psst.ui.RingingActivity
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmRingingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var alarm: Alarm? = null
    private var alarmId: Long = -1
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioPlayer: AlarmAudioPlayer? = null
    private var spokenPlayer: SpokenAlarmPlayer? = null
    private var vibrator: Vibrator? = null
    private var stopRunnable: Runnable? = null
    private var rescheduleOnDestroy = true
    private var didRing = false
    private var vibratingOnly = false

    override fun onCreate() {
        super.onCreate()
        vibrator = ContextCompat.getSystemService(this, Vibrator::class.java)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getLongExtra(EXTRA_ALARM_ID, -1)
                if (id <= 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                stopPlaybackOnly()
                didRing = false
                vibratingOnly = false
                alarmId = id
                rescheduleOnDestroy = true
                scope.launch { startAlarm(id) }
            }
            ACTION_DISMISS -> {
                rescheduleOnDestroy = true
                stopRinging()
            }
            ACTION_SNOOZE -> {
                if (intent.getLongExtra(EXTRA_ALARM_ID, -1) != alarmId || alarmId <= 0 || !rescheduleOnDestroy) return START_NOT_STICKY
                val customMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 0).takeIf { it > 0 }
                rescheduleOnDestroy = false
                stopPlaybackOnly()
                scope.launch { snooze(customMinutes) }
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        RingingState.stop()
        releaseWakeLock()
        handler.removeCallbacksAndMessages(null)
        if (rescheduleOnDestroy && alarmId > 0) {
            val id = alarmId
            val delivered = alarm?.takeIf { it.id == id }
            val completed = delivered?.takeIf { didRing }
            scope.launch(Dispatchers.IO) {
                if (completed?.repeatDays == 0) appContainer.repository.finishOneTime(completed)
                else if (delivered?.snoozedUntilMillis?.let { it <= System.currentTimeMillis() } == true) appContainer.repository.setSnooze(id, null)
                appContainer.scheduler.scheduleAfterSkip(id)
            }
        }
        super.onDestroy()
    }

    private suspend fun startAlarm(id: Long) {
        val container = appContainer
        val current = withContext(Dispatchers.IO) { container.repository.getAlarm(id) }?.takeIf { it.enabled } ?: run {
            stopSelf()
            return
        }
        alarm = current
        createChannel()
        startForegroundNotification(current)
        acquireWakeLock()
        val settings = withContext(Dispatchers.IO) { container.settings.settings.first() }
        if (alarmId != id) return
        if (current.noDeviceBehavior == NoDeviceBehavior.SKIP && !container.audioDeviceMonitor.isSatisfied(current.devicePolicy)) {
            withContext(Dispatchers.IO) { container.repository.recordMissingDevice(id, System.currentTimeMillis()) }
            if (alarmId == id) stopRinging()
            return
        }
        startForegroundNotification(current, current.snoozeSeconds ?: settings.snoozeSeconds)
        RingingState.start(id)
        runCatching { RingingActivity.start(this, id) }
        stopRunnable = Runnable { stopRinging() }.also { handler.postDelayed(it, current.ringDurationSeconds * 1000L) }
        registerDevice(current, settings)
    }

    private fun registerDevice(current: Alarm, settings: Settings) {
        appContainer.audioDeviceMonitor.register(current.devicePolicy) { satisfied ->
            handler.post {
                if (RingingState.activeAlarmId.value != current.id || vibratingOnly) return@post
                if (satisfied || current.noDeviceBehavior == NoDeviceBehavior.SPEAKER) {
                    if (audioPlayer == null && spokenPlayer == null) {
                        startSound(current, settings)
                    }
                } else {
                    routeFailed(current, settings)
                }
            }
        }
    }

    private fun startSound(current: Alarm, settings: Settings) {
        val container = appContainer
        val output = container.audioDeviceMonitor.matchingOutput(current.devicePolicy)
        if (output == null && current.devicePolicy != org.psst.domain.DevicePolicy.NONE && current.noDeviceBehavior != NoDeviceBehavior.SPEAKER) {
            routeFailed(current, settings)
            return
        }
        val failure: () -> Unit = { if (output != null) routeFailed(current, settings) else stopRinging() }
        val audible: () -> Unit = {
            if (!didRing) {
                didRing = true
                startVibration(current)
                if (current.lastMissingDeviceAtMillis != null) scope.launch(Dispatchers.IO) { container.repository.recordMissingDevice(current.id, null) }
            }
        }
        audioPlayer = AlarmAudioPlayer(this, current.gradualVolume)
        spokenPlayer = SpokenAlarmPlayer(this, container.soundLibrary, audioPlayer!!)
        val sound = current.sound
        if (sound.kind == SoundKind.SPOKEN) {
            spokenPlayer?.start(
                message = current.spokenMessage.ifBlank { current.displayLabel },
                repeatMode = current.spokenRepeatMode,
                gapSeconds = current.spokenGapSeconds,
                chimeEnabled = current.chimeEnabled,
                output = output, onFailure = failure, onAudible = audible,
            )
        } else {
            val uri = container.soundLibrary.uriFor(sound)
            val playable = if (uri != null && container.soundLibrary.isAvailable(sound)) uri
                else container.soundLibrary.uriFor(settings.defaultSound) ?: container.soundLibrary.uriFor(org.psst.domain.SoundSpec())
            if (playable != null) audioPlayer?.play(playable, output = output, onFailure = failure, onAudible = audible)
            else failure()
        }
    }

    private fun routeFailed(current: Alarm, settings: Settings) {
        if (RingingState.activeAlarmId.value != current.id) return
        if (current.noDeviceBehavior == NoDeviceBehavior.VIBRATE) {
            if (vibratingOnly) return
            vibratingOnly = true
            stopAudio()
            appContainer.audioDeviceMonitor.unregister()
            didRing = startVibration(current, force = true) || didRing
            startForegroundNotification(current, current.snoozeSeconds ?: settings.snoozeSeconds)
            if (current.lastMissingDeviceAtMillis != null) scope.launch(Dispatchers.IO) {
                appContainer.repository.recordMissingDevice(current.id, null)
            }
            return
        }
        stopPlaybackOnly()
        scope.launch {
            withContext(Dispatchers.IO) { appContainer.repository.recordMissingDevice(current.id, System.currentTimeMillis()) }
            if (alarmId == current.id) stopRinging()
        }
    }

    private fun startVibration(current: Alarm, force: Boolean = false): Boolean {
        if (!force && !current.vibrationEnabled) return false
        val available = vibrator?.takeIf { it.hasVibrator() } ?: return false
        available.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500, 700), 0),
            android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
        return true
    }

    private suspend fun snooze(customMinutes: Int?) {
        val current = alarm ?: run {
            stopRinging()
            return
        }
        val container = appContainer
        val seconds = customMinutes?.toLong()?.times(60) ?: (current.snoozeSeconds ?: withContext(Dispatchers.IO) {
            container.settings.settings.first().snoozeSeconds
        }).toLong()
        withContext(Dispatchers.IO) {
            val next = LocalDateTime.now().plusSeconds(seconds).withNano(0)
            container.repository.setSnooze(current.id, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            container.scheduler.scheduleFor(current, next)
        }
        stopRinging()
    }

    private fun stopRinging() {
        RingingState.stop()
        stopSelf()
    }

    private fun stopPlaybackOnly() {
        stopRunnable?.let { handler.removeCallbacks(it) }
        stopRunnable = null
        stopAudio()
        vibrator?.cancel()
        appContainer.audioDeviceMonitor.unregister()
    }

    private fun stopAudio() {
        spokenPlayer?.stop()
        spokenPlayer = null
        audioPlayer?.stop()
        audioPlayer = null
    }

    private fun acquireWakeLock() {
        val manager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "org.psst:alarm").apply {
            acquire(10 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Psst alarms"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundNotification(current: Alarm, snoozeSeconds: Int? = null) {
        val contentIntent = PendingIntent.getActivity(
            this,
            current.id.toInt(),
            Intent(this, RingingActivity::class.java).putExtra(EXTRA_ALARM_ID, current.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val customSnooze = PendingIntent.getActivity(
            this, current.id.toInt(),
            Intent(this, RingingActivity::class.java).setAction(RingingActivity.ACTION_CUSTOM_SNOOZE)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_ALARM_ID, current.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_psst)
            .setContentTitle(if (vibratingOnly) "${current.displayLabel} · Vibrate only" else "${current.displayLabel} is ringing")
            .setContentText("Tap to stop · ${formatTime(current.hour, current.minute)}")
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            // A colorized foreground-service notification is ranked above ordinary notifications in the shade.
            .setColor(ALARM_COLOR)
            .setColorized(true)
            .apply {
                // Only once the alarm is actually ringing (not while checking a SKIP alarm's device):
                // shows as a pinned heads-up when unlocked and opens the ringing screen when locked.
                if (snoozeSeconds != null) setFullScreenIntent(contentIntent, true)
            }
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop alarm", servicePendingIntent(ACTION_DISMISS, current.id))
            .addAction(android.R.drawable.ic_media_pause, snoozeLabel(snoozeSeconds), servicePendingIntent(ACTION_SNOOZE, current.id))
            .addAction(android.R.drawable.ic_menu_edit, "Snooze for…", customSnooze)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun servicePendingIntent(action: String, alarmId: Long): PendingIntent {
        val intent = Intent(this, AlarmRingingService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_START = "org.psst.action.START_ALARM"
        const val ACTION_DISMISS = "org.psst.action.DISMISS"
        const val ACTION_SNOOZE = "org.psst.action.SNOOZE"
        fun snoozeLabel(seconds: Int?): String = seconds?.let { "Snooze ${it / 60} min" } ?: "Snooze"
        const val EXTRA_ALARM_ID = "org.psst.extra.ALARM_ID"
        const val EXTRA_SNOOZE_MINUTES = "org.psst.extra.SNOOZE_MINUTES"
        private const val CHANNEL_ID = "psst_alarm_controls"
        private const val NOTIFICATION_ID = 20261124
        private const val ALARM_COLOR = 0xFF07577C.toInt()

        fun start(context: Context, alarmId: Long) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ALARM_ID, alarmId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context, alarmId: Long) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_DISMISS
                putExtra(EXTRA_ALARM_ID, alarmId)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
