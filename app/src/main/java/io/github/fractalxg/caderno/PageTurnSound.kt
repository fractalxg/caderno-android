package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

internal class PageTurnSound(context: Context) : AutoCloseable {
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        .build()
    private val ready = mutableListOf<Int>()
    private var previous = 0

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) ready.add(id)
        }
        for (resource in intArrayOf(R.raw.paper_turn_1, R.raw.paper_turn_2, R.raw.paper_turn_3, R.raw.paper_turn_4)) {
            pool.load(context, resource, 1)
        }
    }

    fun play(forward: Boolean) {
        if (ready.isEmpty()) return
        val choices = ready.filter { it != previous }.ifEmpty { ready }
        val sound = choices.random()
        val pitch = if (forward) 0.99f else 0.94f
        pool.play(sound, 0.45f, 0.45f, 1, 0, pitch + Random.nextFloat() * 0.10f)
        previous = sound
    }

    override fun close() {
        pool.setOnLoadCompleteListener(null)
        pool.release()
    }
}
