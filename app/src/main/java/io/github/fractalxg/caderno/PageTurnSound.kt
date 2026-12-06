package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.math.abs

internal class PageTurnSound(context: Context) : AutoCloseable {
    enum class Playback { STARTED, MUTED, FAILED }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val clips = listOf(R.raw.paper_turn_1, R.raw.paper_turn_2, R.raw.paper_turn_3)
        .mapNotNull { MediaPlayer.create(context, it, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE) }
        .toMutableList()
    private var active: MediaPlayer? = null
    private var previous: MediaPlayer? = null
    private var rewinding = false
    private var finishing = false
    private var travel = 0f
    private var lastMotion = 0L
    private val tick = Runnable { syncPlayback() }

    init {
        for (clip in clips) {
            clip.setVolume(0.92f, 0.92f)
            clip.setOnSeekCompleteListener {
                if (active === it) {
                    rewinding = false
                    syncPlayback()
                }
            }
            clip.setOnCompletionListener { if (active === it) stop() }
            clip.setOnErrorListener { player, code, extra ->
                Log.w("Caderno", "Falha no som de página ($code, $extra)")
                if (active === player) {
                    handler.removeCallbacks(tick)
                    active = null
                }
                clips.remove(player)
                if (previous === player) previous = null
                player.release()
                true
            }
        }
    }

    fun move(distance: Float) {
        if (distance < 0.002f || isMuted()) return
        if (active == null || finishing) begin()
        if (active == null) return

        travel = (travel + distance).coerceAtMost(0.92f)
        lastMotion = SystemClock.uptimeMillis()
        syncPlayback()
    }

    fun finish() {
        if (isMuted()) {
            stop()
            return
        }
        if (active == null || finishing) begin()
        finishing = true
        syncPlayback()
    }

    fun test(): Playback {
        if (isMuted()) return Playback.MUTED
        begin()
        if (active == null) return Playback.FAILED
        finishing = true
        syncPlayback()
        return Playback.STARTED
    }

    private fun begin() {
        stop()
        val choices = clips.filter { it !== previous }.ifEmpty { clips }
        val player = choices.randomOrNull() ?: return
        active = player
        previous = player
        rewinding = player.currentPosition != 0
        if (rewinding) player.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
    }

    private fun syncPlayback() {
        handler.removeCallbacks(tick)
        val player = active ?: return
        if (rewinding) return
        if (finishing) {
            if (!player.isPlaying) player.start()
            return
        }

        val moving = SystemClock.uptimeMillis() - lastMotion < 72
        val duration = player.duration
        // Preserve the final part of the recording until the page actually settles.
        val limit = (duration * travel + 30).toInt().coerceAtMost((duration - 38).coerceAtLeast(0))
        val shouldPlay = moving && player.currentPosition < limit
        if (shouldPlay) {
            if (!player.isPlaying) player.start()
            handler.postDelayed(tick, 16)
        } else if (player.isPlaying) {
            player.pause()
        }
    }

    private fun isMuted(): Boolean = audio.isStreamMute(AudioManager.STREAM_MUSIC) ||
        audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    fun stop() {
        handler.removeCallbacks(tick)
        active?.let { if (it.isPlaying) it.pause() }
        active = null
        rewinding = false
        finishing = false
        travel = 0f
        lastMotion = 0L
    }

    override fun close() {
        stop()
        clips.forEach { it.release() }
        clips.clear()
    }
}

internal class PageTurnMotion(initialPage: Int) {
    private var settled = initialPage
    private var position = initialPage.toFloat()
    private var tracking = false

    fun update(page: Int, offset: Float, scrolling: Boolean, settledPage: Int): Update? {
        if (!scrolling) {
            val result = when {
                settledPage != settled -> Update.Complete
                tracking -> Update.Cancel
                else -> null
            }
            settled = settledPage
            position = settledPage.toFloat()
            tracking = false
            return result
        }
        val current = page + offset
        val distance = abs(current - position)
        if (distance < 0.002f) return null
        position = current
        tracking = true
        return Update.Motion(distance)
    }

    sealed interface Update {
        data class Motion(val distance: Float) : Update
        data object Complete : Update
        data object Cancel : Update
    }
}
