package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.sqrt

internal class EraserMotionSound(context: Context) : AutoCloseable {
    private val handler = Handler(Looper.getMainLooper())
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        .build()
    private val ready = mutableSetOf<Int>()
    private val glide: Int
    private val scrub: Int
    private val gesture = EraserSoundGesture()
    private var closed = false
    private var stream = 0
    private var lastPlay = 0L
    private var lastScrub: Long? = null
    private val idle = Runnable { silence() }

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        glide = pool.load(context, R.raw.eraser_glide, 1)
        scrub = pool.load(context, R.raw.eraser_scrub, 1)
    }

    fun motion(dx: Float, dy: Float, elapsedMs: Long) {
        if (closed) return
        val movement = gesture.move(dx, dy, elapsedMs) ?: return
        val now = SystemClock.uptimeMillis()
        if (movement.reversed) lastScrub = now

        val scrubbing = lastScrub?.let { now - it < 220 } == true
        val sample = if (scrubbing) scrub else glide
        val speed = movement.speed
        val rate = (0.78f + speed * 0.38f).coerceIn(0.8f, 1.5f)
        val volume = (0.23f + speed * 0.16f).coerceIn(0.25f, 0.58f)
        val interval = if (scrubbing) 95L else 135L
        if (movement.reversed || stream == 0 || now - lastPlay >= interval) {
            if (sample in ready) {
                silence()
                stream = pool.play(sample, volume, volume, 1, 0, rate)
                if (stream != 0) lastPlay = now
            }
        } else {
            pool.setRate(stream, rate)
            pool.setVolume(stream, volume, volume)
        }

        handler.removeCallbacks(idle)
        handler.postDelayed(idle, 72L)
    }

    private fun silence() {
        if (stream != 0) pool.stop(stream)
        stream = 0
    }

    fun stop() {
        if (closed) return
        handler.removeCallbacks(idle)
        silence()
        gesture.reset()
        lastPlay = 0L
        lastScrub = null
    }

    override fun close() {
        if (closed) return
        stop()
        closed = true
        pool.setOnLoadCompleteListener(null)
        pool.release()
    }
}

internal class EraserSoundGesture {
    data class Movement(val speed: Float, val reversed: Boolean)

    private var pendingX = 0f
    private var pendingY = 0f
    private var pendingTime = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var legDistance = 0f

    fun move(dx: Float, dy: Float, elapsedMs: Long): Movement? {
        if (dx == 0f && dy == 0f) return null
        pendingX += dx
        pendingY += dy
        pendingTime += elapsedMs.coerceAtLeast(1)
        val distance = sqrt(pendingX * pendingX + pendingY * pendingY)
        if (distance < 0.6f) return null

        val x = pendingX / distance
        val y = pendingY / distance
        val reversed = legDistance >= 1.5f && x * lastX + y * lastY < -0.4f
        legDistance = if (reversed) distance else (legDistance + distance).coerceAtMost(36f)
        lastX = x
        lastY = y
        val speed = (distance / pendingTime.coerceAtLeast(2)).coerceIn(0.05f, 3f)
        pendingX = 0f
        pendingY = 0f
        pendingTime = 0L
        return Movement(speed, reversed)
    }

    fun reset() {
        pendingX = 0f
        pendingY = 0f
        pendingTime = 0L
        lastX = 0f
        lastY = 0f
        legDistance = 0f
    }
}
internal class EraserAudioInput {
    data class Delta(val dx: Float, val dy: Float, val elapsedMs: Long)

    private var x = 0f
    private var y = 0f
    private var time = 0L
    private var moving = false

    fun begin(x: Float, y: Float, time: Long) {
        this.x = x
        this.y = y
        this.time = time
        moving = false
    }

    fun move(x: Float, y: Float, time: Long): Delta? {
        val dx = x - this.x
        val dy = y - this.y
        // Reject digitizer jitter by measuring net travel from contact or the last audible sample.
        val threshold = if (moving && time - this.time <= 72L) 1.1f else 2.4f
        if (dx * dx + dy * dy < threshold * threshold) return null
        val delta = Delta(dx, dy, time - this.time)
        this.x = x
        this.y = y
        this.time = time
        moving = true
        return delta
    }
}