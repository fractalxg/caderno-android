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
    private var stream = 0
    private var lastPlay = Long.MIN_VALUE / 2
    private var lastScrub = Long.MIN_VALUE / 2
    private var lastX = 0f
    private var lastY = 0f
    private var travel = 0f
    private val idle = Runnable { stop() }

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        glide = pool.load(context, R.raw.eraser_glide, 1)
        scrub = pool.load(context, R.raw.eraser_scrub, 1)
    }

    fun motion(dx: Float, dy: Float, elapsedMs: Long) {
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < 0.55f) return
        val now = SystemClock.uptimeMillis()
        val x = dx / distance
        val y = dy / distance
        val reversed = travel >= 4f && x * lastX + y * lastY < -0.36f
        travel = if (reversed) distance else (travel + distance).coerceAtMost(36f)
        if (reversed) lastScrub = now
        lastX = x
        lastY = y

        val scrubbing = now - lastScrub < 240
        val sample = if (scrubbing) scrub else glide
        val speed = (distance / elapsedMs.coerceAtLeast(2)).coerceIn(0.05f, 3f)
        val rate = (0.78f + speed * 0.38f).coerceIn(0.8f, 1.5f)
        val volume = (0.23f + speed * 0.16f).coerceIn(0.25f, 0.58f)
        val interval = if (scrubbing) 90L else 135L
        if (sample in ready && (now - lastPlay >= interval || (reversed && now - lastPlay >= 62L))) {
            stream = pool.play(sample, volume, volume, 1, 0, rate)
            if (stream != 0) lastPlay = now
        } else if (stream != 0) {
            pool.setRate(stream, rate)
            pool.setVolume(stream, volume, volume)
        }
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, 120)
    }

    fun stop() {
        handler.removeCallbacks(idle)
        if (stream != 0) pool.stop(stream)
        stream = 0
        lastPlay = Long.MIN_VALUE / 2
        lastScrub = Long.MIN_VALUE / 2
        lastX = 0f
        lastY = 0f
        travel = 0f
    }

    override fun close() {
        stop()
        pool.setOnLoadCompleteListener(null)
        pool.release()
    }
}
