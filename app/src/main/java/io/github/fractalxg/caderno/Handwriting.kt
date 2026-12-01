package io.github.fractalxg.caderno

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class Handwriting : AutoCloseable {
    private val model = DigitalInkRecognitionModel.builder(
        requireNotNull(DigitalInkRecognitionModelIdentifier.fromLanguageTag("pt-BR"))
    ).build()
    private val client = DigitalInkRecognition.getClient(
        DigitalInkRecognizerOptions.builder(model).build()
    )

    suspend fun prepare(onDownload: () -> Unit) {
        val manager = RemoteModelManager.getInstance()
        if (manager.isModelDownloaded(model).resultOrThrow() == true) return
        onDownload()
        manager.download(model, DownloadConditions.Builder().build()).resultOrThrow()
    }

    suspend fun recognize(strokes: List<PenStroke>): String? {
        val ink = Ink.builder()
        strokes.forEach { stroke ->
            val input = Ink.Stroke.builder()
            stroke.points.forEach { input.addPoint(Ink.Point.create(it.x * 1000, it.y * 1000, it.time)) }
            ink.addStroke(input.build())
        }
        return client.recognize(ink.build()).resultOrThrow()?.candidates?.firstOrNull()?.text
    }

    override fun close() = client.close()
}

private suspend fun <T> Task<T>.resultOrThrow(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener {
        when {
            it.isCanceled -> continuation.cancel()
            it.isSuccessful -> continuation.resume(it.result)
            else -> continuation.resumeWithException(it.exception ?: IllegalStateException())
        }
    }
}
