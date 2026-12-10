package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer

internal class PaletteMusic(context: Context) : AutoCloseable {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private var player: MediaPlayer? = null
    private var focused = false
    private var requested = false
    private var foreground = false
    private var active: AppPalette? = null
    private val normalVolume = 0.30f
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

    fun select(palette: AppPalette?) {
        if (palette == active) return
        active = palette
        player?.release()
        player = null
        if (palette == null) abandonFocus() else start()
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (value) start() else {
            pause()
            abandonFocus()
        }
    }

    private fun start() {
        val palette = active ?: return
        if (!foreground) return
        if (!requested) {
            focused = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            requested = focused
        }
        if (!focused) return
        val playback = player ?: MediaPlayer.create(app, palette.musicResource, attributes,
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

private val AppPalette.musicResource: Int get() = when (this) {
    AppPalette.LAVENDER -> R.raw.theme_lavender
    AppPalette.COBALT -> R.raw.theme_cobalt
    AppPalette.PEONY -> R.raw.theme_peony
    AppPalette.GRAPHITE -> R.raw.theme_graphite
    AppPalette.APRICOT -> R.raw.theme_apricot
    AppPalette.OCEAN -> R.raw.theme_ocean
    AppPalette.FOREST -> R.raw.theme_forest
    AppPalette.TERRACOTTA -> R.raw.theme_terracotta
    AppPalette.JUNIPER -> R.raw.theme_juniper
    AppPalette.HONEY -> R.raw.theme_honey
    AppPalette.MIDNIGHT -> R.raw.theme_midnight
    AppPalette.PLUM -> R.raw.theme_plum
    AppPalette.EMBER -> R.raw.theme_ember
    AppPalette.ONYX -> R.raw.theme_onyx
    AppPalette.INDIGO -> R.raw.theme_indigo
    AppPalette.PINE -> R.raw.theme_pine
    AppPalette.AUBERGINE -> R.raw.theme_aubergine
    AppPalette.DEEP_TEAL -> R.raw.theme_deep_teal
    AppPalette.WINE -> R.raw.theme_wine
    AppPalette.BRONZE -> R.raw.theme_bronze
}
