package io.github.fractalxg.caderno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.util.Log
import kotlin.random.Random

internal class PageTurnSound(context: Context) : AutoCloseable {
    enum class Playback { STARTED, LOADING, MUTED, FAILED }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        .build()
    private val loading = mutableSetOf<Int>()
    private val ready = mutableListOf<Int>()
    private var queuedDirection: Boolean? = null
    private var previous = 0
    private var stream = 0

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            loading.remove(id)
            if (status == 0) {
                ready.add(id)
                val queued = queuedDirection
                queuedDirection = null
                if (queued != null) play(queued)
            } else {
                Log.w("Caderno", "Falha ao carregar som de página ($status)")
                if (loading.isEmpty()) queuedDirection = null
            }
        }
        for (resource in intArrayOf(R.raw.paper_turn_1, R.raw.paper_turn_2, R.raw.paper_turn_3, R.raw.paper_turn_4)) {
            val id = pool.load(context, resource, 1)
            if (id != 0) loading.add(id)
        }
    }

    fun play(forward: Boolean): Playback {
        if (audio.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        ) return Playback.MUTED

        if (ready.isEmpty()) {
            if (loading.isEmpty()) return Playback.FAILED
            queuedDirection = forward
            return Playback.LOADING
        }

        val choices = ready.filter { it != previous }.ifEmpty { ready }
        val sound = choices.random()
        val pitch = if (forward) 0.99f else 0.94f
        stream = pool.play(sound, 0.92f, 0.92f, 1, 0, pitch + Random.nextFloat() * 0.10f)
        if (stream == 0) {
            Log.w("Caderno", "SoundPool não conseguiu reproduzir o som de página")
            return Playback.FAILED
        }
        previous = sound
        return Playback.STARTED
    }

    fun stop() {
        queuedDirection = null
        if (stream != 0) pool.stop(stream)
        stream = 0
    }

    override fun close() {
        stop()
        pool.setOnLoadCompleteListener(null)
        pool.release()
    }
}
