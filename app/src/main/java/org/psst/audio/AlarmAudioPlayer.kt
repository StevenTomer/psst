package org.psst.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioRouting
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

class AlarmAudioPlayer(private val context: Context, private val gradualVolume: Boolean = false) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var routingListener: AudioRouting.OnRoutingChangedListener? = null
    private var rampStartedAt: Long? = null

    private fun playbackVolume(): Float {
        if (!gradualVolume) return 1f
        val now = SystemClock.elapsedRealtime()
        val started = rampStartedAt ?: now.also { rampStartedAt = it }
        return 0.1f + 0.9f * ((now - started) / 30_000f).coerceIn(0f, 1f)
    }

    fun play(
        uri: Uri, loop: Boolean = true, output: AudioDeviceInfo? = null,
        onFailure: () -> Unit = {}, onComplete: () -> Unit = {}, onAudible: () -> Unit = {},
    ) {
        stop()
        // Older Android cannot verify MediaPlayer's route. Do not start private playback blindly.
        if (output != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onFailure()
            return
        }
        val next = MediaPlayer()
        player = next
        fun fail() {
            if (player !== next) return
            stop()
            onFailure()
        }
        try {
            next.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(if (output == null) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            next.setDataSource(context, uri)
            next.setOnErrorListener { _, _, _ -> fail(); true }
            next.setOnCompletionListener {
                if (player === next) { stop(); onComplete() }
            }
            next.setOnPreparedListener {
                if (player !== next) return@setOnPreparedListener
                next.isLooping = loop
                fun poll(check: () -> Boolean) {
                    handler.postDelayed(object : Runnable {
                        override fun run() {
                            if (player === next && check() && player === next) handler.postDelayed(this, 100)
                        }
                    }, 100)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && output != null) {
                    if (!next.setPreferredDevice(output)) { fail(); return@setOnPreparedListener }
                    next.setVolume(0f, 0f)
                    val began = SystemClock.elapsedRealtime()
                    var audible = false
                    fun verify() {
                        if (player !== next) return
                        val routed = if (Build.VERSION.SDK_INT >= 36) next.routedDevices else listOfNotNull(next.routedDevice)
                        val matches = routed.isNotEmpty() && routed.all { it.id == output.id }
                        val volume = if (matches) playbackVolume() else 0f
                        next.setVolume(volume, volume)
                        if (matches && !audible) { audible = true; onAudible() }
                        else if (!matches && (audible || SystemClock.elapsedRealtime() - began >= 5_000)) fail()
                    }
                    routingListener = AudioRouting.OnRoutingChangedListener { verify() }
                    next.addOnRoutingChangedListener(requireNotNull(routingListener), handler)
                    next.start()
                    poll { verify(); true }
                } else {
                    val volume = playbackVolume()
                    next.setVolume(volume, volume)
                    next.start()
                    onAudible()
                    if (gradualVolume) poll {
                        val gain = playbackVolume()
                        next.setVolume(gain, gain)
                        gain < 1f
                    }
                }
            }
            next.prepareAsync()
        } catch (_: Exception) { fail() }
    }

    fun playPreview(uri: Uri, output: AudioDeviceInfo? = null, onFailure: () -> Unit = {}, onComplete: () -> Unit = {}) =
        play(uri, loop = false, output = output, onFailure = onFailure, onComplete = onComplete)

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val current = player
        player = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) routingListener?.let { current?.removeOnRoutingChangedListener(it) }
        routingListener = null
        current?.release()
    }
}
