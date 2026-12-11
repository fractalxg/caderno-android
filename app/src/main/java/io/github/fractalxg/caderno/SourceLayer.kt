package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

internal fun decodeSource(file: String, maxEdge: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
    val decoded = BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val edge = maxOf(decoded.width, decoded.height)
    if (edge <= maxEdge) return decoded
    val factor = maxEdge.toFloat() / edge
    return Bitmap.createScaledBitmap(decoded, (decoded.width * factor).toInt().coerceAtLeast(1),
        (decoded.height * factor).toInt().coerceAtLeast(1), true).also { if (it !== decoded) decoded.recycle() }
}

internal class SourceLayer {
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frame = RectF()

    fun draw(canvas: Canvas, parts: List<PageSource>, images: Map<String, Bitmap>, width: Float,
             height: Float, withShadow: Boolean = true) {
        if (width <= 0f || height <= 0f) return
        for (source in parts) {
            val image = images[source.file] ?: continue
            val normalized = sourceFrame(source, source.aspect ?: (image.width.toFloat() / image.height), height / width)
            frame.set(normalized.left * width, normalized.top * width,
                (normalized.left + normalized.width) * width, (normalized.top + normalized.height) * width)
            val saved = canvas.save()
            canvas.rotate(source.rotation, frame.centerX(), frame.centerY())
            if (withShadow && (!source.fixedPaper || source.position != null)) {
                val radius = width * 0.007f
                for (layer in 3 downTo 1) {
                    val spread = radius * layer / 4f
                    shadowPaint.color = (8 + (4 - layer) * 4) shl 24
                    canvas.drawRoundRect(frame.left - spread + width * 0.004f,
                        frame.top - spread + width * 0.007f, frame.right + spread + width * 0.004f,
                        frame.bottom + spread + width * 0.007f, radius, radius, shadowPaint)
                }
            }
            canvas.drawBitmap(image, null, frame, imagePaint)
            canvas.restoreToCount(saved)
        }
    }
}
