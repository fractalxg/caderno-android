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
    private var closed = false
    private var rewinding = false
    private var finishing = false
    private var progress = 0f
    private var lastMotion = 0L
    private val tick = Runnable { syncPlayback() }
    private val rifflePlayer = MediaPlayer.create(context, R.raw.paper_riffle, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE)
    private val endRiffle = Runnable {
        if (!closed) runCatching { rifflePlayer?.let { player -> if (player.isPlaying) player.pause() } }
    }

    fun riffle(durationMs: Int) {
        if (closed) return
        stop()
        if (isMuted()) return
        val player = rifflePlayer ?: return
        runCatching {
            player.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
            player.setVolume(0.9f, 0.9f)
            player.playbackParams = player.playbackParams.setSpeed(
                (player.duration.toFloat() / durationMs).coerceIn(0.8f, 2.8f))
            if (!player.isPlaying) player.start()
            handler.postDelayed(endRiffle, durationMs.toLong() + 40)
        }
    }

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

    fun move(pageProgress: Float, restart: Boolean = false) {
        if (closed || pageProgress < 0.002f || isMuted()) return
        if (active == null || finishing || restart) begin()
        if (active == null) return

        progress = pageProgress.coerceIn(0f, 1f)
        lastMotion = SystemClock.uptimeMillis()
        syncPlayback()
    }

    fun pauseDrag() {
        if (closed || finishing) return
        lastMotion = 0L
        syncPlayback()
    }

    fun finish() {
        if (closed) return
        if (isMuted()) {
            stop()
            return
        }
        if (active == null || finishing) begin()
        finishing = true
        syncPlayback()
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
            player.setVolume(0.92f, 0.92f)
            if (!player.isPlaying) player.start()
            return
        }

        val moving = SystemClock.uptimeMillis() - lastMotion < 72
        val duration = player.duration
        val limit = dragAudioLimit(duration, progress)
        val shouldPlay = moving && player.currentPosition < limit
        if (shouldPlay) {
            if (!player.isPlaying) {
                player.setVolume(0.92f, 0.92f)
                player.start()
            }
            handler.postDelayed(tick, 12)
        } else {
            silence(player)
        }
    }

    private fun isMuted(): Boolean = audio.isStreamMute(AudioManager.STREAM_MUSIC) ||
        audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    fun stop() {
        if (closed) return
        handler.removeCallbacks(endRiffle)
        endRiffle.run()
        handler.removeCallbacks(tick)
        active?.let(::silence)
        active = null
        rewinding = false
        finishing = false
        progress = 0f
        lastMotion = 0L
    }

    private fun silence(player: MediaPlayer) {
        player.setVolume(0f, 0f)
        if (player.isPlaying) player.pause()
    }

    override fun close() {
        if (closed) return
        stop()
        closed = true
        rifflePlayer?.release()
        clips.forEach { it.release() }
        clips.clear()
    }
}

// Keep at least the last third inaudible until another page settles.
internal fun dragAudioLimit(duration: Int, progress: Float): Int =
    minOf((duration * progress.coerceIn(0f, 1f) * 0.62f).toInt() + 18, duration * 2 / 3)

internal class PageTurnMotion(initialPage: Int) {
    private var settled = initialPage
    private var position = initialPage.toFloat()
    private var tracking = false
    private var direction = 0
    private var legStart = initialPage.toFloat()

    fun update(
        page: Int, offset: Float, scrolling: Boolean, settledPage: Int, dragging: Boolean = scrolling
    ): Update? {
        if (!scrolling) {
            val result = when {
                settledPage != settled -> Update.Complete
                tracking -> Update.Cancel
                else -> null
            }
            settled = settledPage
            position = settledPage.toFloat()
            tracking = false
            direction = 0
            legStart = position
            return result
        }
        val current = page + offset
        val delta = current - position
        if (abs(delta) < 0.002f) return null
        val nextDirection = if (delta > 0) 1 else -1
        val reversed = direction != 0 && nextDirection != direction
        val receding = abs(current - settled) < abs(position - settled)
        if (receding && !dragging) {
            position = current
            return Update.Retreat
        }
        if (reversed && abs(delta) < 0.012f) return null

        if (reversed) legStart = position
        direction = nextDirection
        position = current
        tracking = true
        return Update.Motion(abs(current - legStart), restart = reversed)
    }

    sealed interface Update {
        data class Motion(val progress: Float, val restart: Boolean = false) : Update
        data object Retreat : Update
        data object Complete : Update
        data object Cancel : Update
    }
}