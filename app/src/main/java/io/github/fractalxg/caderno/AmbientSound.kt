package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer

internal class AmbientSound(context: Context) : AutoCloseable {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private var player: MediaPlayer? = null
    private var focused = false
    private var requested = false
    private var foreground = false
    private var ocean: Boolean? = null
    private val normalVolume get() = if (ocean == true) 0.25f else 0.20f
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { event ->
            when (event) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    focused = true
                    player?.setVolume(normalVolume, normalVolume)
                    if (foreground) player?.start()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                    player?.setVolume(normalVolume * 0.23f, normalVolume * 0.23f)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    focused = false
                    pause()
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    focused = false
                    pause()
                }
            }
        }.build()
    private val app = context.applicationContext

    fun select(marine: Boolean?) {
        if (marine == ocean) return
        ocean = marine
        player?.release()
        player = null
        if (marine == null) abandonFocus() else start()
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (value) start() else {
            pause()
            abandonFocus()
        }
    }

    private fun start() {
        val marine = ocean ?: return
        if (!foreground) return
        if (!requested) {
            focused = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            requested = focused
        }
        if (!focused) return
        val playback = player ?: MediaPlayer.create(app, if (marine) R.raw.ambient_ocean else R.raw.ambient_space, attributes,
            AudioManager.AUDIO_SESSION_ID_GENERATE)?.also {
            it.isLooping = true
            it.setVolume(normalVolume, normalVolume)
            player = it
        }
        playback?.start()
    }

    private fun pause() {
        player?.let { if (it.isPlaying) it.pause() }
    }

    private fun abandonFocus() {
        if (requested) audio.abandonAudioFocusRequest(request)
        requested = false
        focused = false
    }

    override fun close() {
        select(null)
        abandonFocus()
    }
}

@androidx.compose.runtime.Composable
internal fun AmbientCredits() {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    androidx.compose.foundation.layout.Row {
        androidx.compose.material3.TextButton(onClick = {
            uri.openUri("https://commons.wikimedia.org/wiki/File:Oceanwavescrushing.ogg")
        }) { androidx.compose.material3.Text("Mar · Luftrum") }
        androidx.compose.material3.TextButton(onClick = {
            uri.openUri("https://space-audio.org/cassini/SKR1/")
        }) { androidx.compose.material3.Text("Espaço · Cassini RPWS") }
    }
}
