package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.abs

internal class PageTurnSound(context: Context) : AutoCloseable {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private fun player(context: Context) = MediaPlayer.create(context, R.raw.paper_riffle, attributes,
        AudioManager.AUDIO_SESSION_ID_GENERATE)
    private val gesture = player(context)
    private val scripted = player(context)
    private val poll = Runnable { updateGesture() }
    private val endScript = Runnable { scripted?.let(::silence) }
    private var closed = false
    private var dragging = false
    private var seeking = false
    private var progress = 0f
    private var velocity = 0f
    private var playbackSpeed = 1f
    private var lastMotion = 0L

    init {
        gesture?.setOnSeekCompleteListener {
            seeking = false
            if (dragging) updateGesture()
        }
    }

    fun riffle(durationMs: Int) {
        if (closed) return
        stop()
        if (muted()) return
        val clip = scripted ?: return
        clip.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
        clip.setVolume(0.9f, 0.9f)
        setSpeed(clip, (clip.duration.toFloat() / durationMs).coerceIn(0.5f, 3f))
        if (!clip.isPlaying) clip.start()
        handler.postDelayed(endScript, durationMs.toLong())
    }

    fun move(position: Float, restart: Boolean = false) {
        if (closed || position <= 0f || muted()) return
        val clip = gesture ?: return
        val now = SystemClock.uptimeMillis()
        if (!dragging || restart) {
            handler.removeCallbacks(endScript)
            endScript.run()
            silence(clip)
            dragging = true
            progress = 0f
            velocity = 0f
            playbackSpeed = 1f
            seeking = clip.currentPosition != 0
            if (seeking) clip.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
            lastMotion = now - 16L
        }
        val elapsed = (now - lastMotion).coerceIn(8L, 55L)
        val rate = (position - progress).coerceAtLeast(0f) / elapsed
        velocity = if (velocity == 0f) rate else velocity * 0.55f + rate * 0.45f
        progress = position.coerceIn(0f, 1f)
        lastMotion = now
        updateGesture()
    }

    fun pauseDrag() {
        lastMotion = 0L
        updateGesture()
    }

    private fun updateGesture() {
        handler.removeCallbacks(poll)
        val clip = gesture ?: return
        if (closed || seeking) return
        val limit = dragAudioLimit(clip.duration, progress)
        if (!dragging || muted() || SystemClock.uptimeMillis() - lastMotion >= 36 || clip.currentPosition >= limit) {
            silence(clip)
            return
        }
        val speed = (velocity * clip.duration).coerceIn(0.5f, 3f)
        clip.setVolume(0.9f, 0.9f)
        if (!clip.isPlaying || abs(speed - playbackSpeed) > 0.16f) {
            setSpeed(clip, speed)
            playbackSpeed = speed
        }
        if (!clip.isPlaying) clip.start()
        val remaining = ((limit - clip.currentPosition) / playbackSpeed).toLong()
        handler.postDelayed(poll, remaining.coerceIn(2L, 8L))
    }

    private fun setSpeed(clip: MediaPlayer, speed: Float) {
        runCatching { clip.playbackParams = clip.playbackParams.setSpeed(speed).setPitch(1f) }
    }

    private fun muted() = audio.isStreamMute(AudioManager.STREAM_MUSIC) ||
        audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    fun stop() {
        if (closed) return
        handler.removeCallbacks(poll)
        handler.removeCallbacks(endScript)
        dragging = false
        progress = 0f
        velocity = 0f
        lastMotion = 0L
        gesture?.let(::silence)
        scripted?.let(::silence)
    }

    private fun silence(clip: MediaPlayer) {
        clip.setVolume(0f, 0f)
        if (clip.isPlaying) clip.pause()
    }

    override fun close() {
        if (closed) return
        stop()
        closed = true
        gesture?.release()
        scripted?.release()
    }
}

internal fun dragAudioLimit(duration: Int, progress: Float): Int =
    (duration * progress.coerceIn(0f, 1f)).toInt()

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