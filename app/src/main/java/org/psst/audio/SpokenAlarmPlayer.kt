package org.psst.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.psst.data.SoundLibrary
import org.psst.domain.SoundSpec
import org.psst.domain.SpokenRepeatMode
import java.io.File
import java.util.Locale

class SpokenAlarmPlayer(
    private val context: Context,
    private val soundLibrary: SoundLibrary,
    private val player: AlarmAudioPlayer,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var file: File? = null
    private var generation = 0

    fun start(message: String, repeatMode: SpokenRepeatMode, gapSeconds: Int, chimeEnabled: Boolean,
        output: AudioDeviceInfo? = null, onFailure: () -> Unit = {}, onAudible: () -> Unit = {}, onComplete: () -> Unit = {}) {
        stop()
        val token = generation
        val target = runCatching { File.createTempFile("psst-speech-", ".wav", context.cacheDir) }.getOrElse { onFailure(); return }
        file = target
        fun playSpeech() {
            if (generation != token) return
            player.play(Uri.fromFile(target), loop = false, output = output, onFailure = onFailure,
                onAudible = onAudible, onComplete = {
                    if (repeatMode == SpokenRepeatMode.UNTIL_DISMISSED) handler.postDelayed({ playSpeech() }, gapSeconds.coerceAtLeast(0) * 1_000L)
                    else onComplete()
                })
        }
        engine = TextToSpeech(context) { status ->
            handler.post {
                if (generation != token) return@post
                val tts = engine
                if (tts == null || status != TextToSpeech.SUCCESS) { onFailure(); return@post }
                tts.language = Locale.getDefault()
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            if (generation != token) return@post
                            val chime = if (chimeEnabled) soundLibrary.uriFor(SoundSpec(ref = "psst_soft_chime")) else null
                            if (chime == null) playSpeech() else player.play(chime, loop = false, output = output,
                                onFailure = onFailure, onComplete = { playSpeech() }, onAudible = onAudible)
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { handler.post { if (generation == token) onFailure() } }
                })
                if (tts.synthesizeToFile(message, null, target, "psst-speech") != TextToSpeech.SUCCESS) onFailure()
            }
        }
    }

    fun stop() {
        generation++
        handler.removeCallbacksAndMessages(null)
        engine?.shutdown()
        engine = null
        player.stop()
        file?.delete()
        file = null
    }
}
