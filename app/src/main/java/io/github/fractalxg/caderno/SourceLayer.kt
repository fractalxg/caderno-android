package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun android.content.Context.stickersVisible(): Boolean {
    val preferences = getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
    return preferences.getBoolean("stickers_visible", preferences.getBoolean("stickers_animated", true))
}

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
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val star = Path()
    private val tape = Path()
    private val fold = Path()

    fun draw(canvas: Canvas, parts: List<PageSource>, images: Map<String, Bitmap>, width: Float,
             height: Float, decorate: Boolean = true, settle: Float = 1f) {
        if (parts.isEmpty() || width <= 0f || height <= 0f) return
        val frames = parts.mapNotNull { source ->
            val image = images[source.file] ?: return@mapNotNull null
            val normalized = sourceFrame(source, image.width.toFloat() / image.height, height / width)
            val frame = RectF(normalized.left * width, normalized.top * width,
                (normalized.left + normalized.width) * width, (normalized.top + normalized.height) * width)
            if (decorate && source.position != null) {
                paint.color = 0x22000000
                canvas.drawRoundRect(frame.left + width * 0.005f, frame.top + width * 0.007f,
                    frame.right + width * 0.005f, frame.bottom + width * 0.007f, width * 0.005f, width * 0.005f, paint)
            }
            canvas.drawBitmap(image, null, frame, imagePaint)
            frame
        }
        if (!decorate || frames.isEmpty()) return

        val random = Random(parts.first().file.hashCode())
        val occupied = frames.toMutableList()
        val colors = intArrayOf(0xFFFFCF79.toInt(), 0xFFFF9DA9.toInt(), 0xFF9CCDDC.toInt(), 0xFFB7CCA0.toInt())
        val styles = (0..4).shuffled(random).take(3)
        repeat(3) { index ->
            val radius = width * (0.022f + random.nextFloat() * 0.013f)
            val candidate = (0 until 28).firstNotNullOfOrNull { attempt ->
                val frame = frames[(index + attempt) % frames.size]
                val shift = radius * (1.52f + random.nextFloat() * 0.35f)
                val x: Float
                val y: Float
                if (attempt < 16) when ((attempt + index) % 4) {
                    0 -> { x = frame.left + frame.width() * random.nextFloat(); y = frame.top - shift }
                    1 -> { x = frame.right + shift; y = frame.top + frame.height() * random.nextFloat() }
                    2 -> { x = frame.left + frame.width() * random.nextFloat(); y = frame.bottom + shift }
                    else -> { x = frame.left - shift; y = frame.top + frame.height() * random.nextFloat() }
                } else {
                    x = width * (0.06f + random.nextFloat() * 0.88f)
                    y = height * (0.06f + random.nextFloat() * 0.88f)
                }
                val box = RectF(x - radius * 1.31f, y - radius * 1.31f, x + radius * 1.31f, y + radius * 1.31f)
                box.takeIf { it.left >= width * 0.02f && it.top >= width * 0.02f &&
                    it.right <= width * 0.98f && it.bottom <= height - width * 0.02f &&
                    occupied.none { frameBounds -> RectF.intersects(frameBounds, box) } }
            } ?: return@repeat
            occupied += candidate
            val progress = ((settle - index * 0.12f) / (1f - index * 0.12f)).coerceIn(0f, 1f)
            val save = canvas.save()
            canvas.translate(candidate.centerX() + (1f - progress) * width * 0.063f,
                candidate.centerY() - (1f - progress) * width * 0.090f)
            canvas.rotate(random.nextInt(-32, 33) + (1f - progress) * 48f)
            canvas.scale(1f + (1f - progress) * 0.28f, 0.48f + progress * 0.52f)
            val tint = colors[random.nextInt(colors.size)]
            val shape = styles[index]
            paint.color = 0x13000000
            canvas.drawOval(-radius, -0.7f * radius, radius * 1.23f, radius * 1.26f, paint)
            paint.color = 0x25000000
            canvas.drawOval(-0.86f * radius, -radius * 0.76f, radius * 1.03f, radius * 1.08f, paint)
            paint.color = tint
            when (shape) {
                0 -> {
                    star.rewind()
                    for (point in 0 until 10) {
                        val angle = point * PI / 5 - PI / 2
                        val length = radius * if (point % 2 == 0) 1.05f else 0.52f
                        val x = cos(angle).toFloat() * length
                        val y = sin(angle).toFloat() * length
                        if (point == 0) star.moveTo(x, y) else star.lineTo(x, y)
                    }
                    star.close()
                    canvas.drawPath(star, paint)
                }
                1, 2, 3 -> drawTape(canvas, radius, tint, shape, progress, random.nextFloat())
                else -> {
                    canvas.drawCircle(0f, 0f, radius, paint)
                    paint.color = Color.WHITE
                    canvas.drawCircle(-radius * 0.24f, -radius * 0.24f, radius * 0.30f, paint)
                    paint.color = 0x63FFFFFF
                    canvas.drawCircle(radius * 0.34f, radius * 0.30f, radius * 0.12f, paint)
                }
            }
            canvas.restoreToCount(save)
        }
    }

    private fun drawTape(canvas: Canvas, r: Float, tint: Int, kind: Int, settle: Float, variation: Float) {
        val h = r * (0.26f + variation * 0.16f)
        tape.rewind()
        tape.moveTo(-r, -h)
        tape.lineTo(r, -h)
        for (i in 1..5) tape.lineTo(r - (i % 2) * r * 0.09f, -h + i * h * 0.4f)
        tape.lineTo(-r, h)
        for (i in 1..5) tape.lineTo(-r + (i % 2) * r * 0.09f, h - i * h * 0.4f)
        tape.close()
        val base = when (kind) {
            1 -> 0x60DDE7D1
            2 -> if (variation < 0.5f) 0xFFA5A9B0.toInt() else 0xFF6D777F.toInt()
            else -> (tint and 0x00FFFFFF) or 0xCD000000.toInt()
        }
        paint.color = base
        canvas.drawPath(tape, paint)
        val layer = canvas.save()
        canvas.clipPath(tape)
        if (kind == 2) {
            paint.strokeWidth = r * 0.025f
            for (i in -8..8) {
                paint.color = 0x24717B86
                val x = i * r * 0.133f
                canvas.drawLine(x, -h, x, h, paint)
            }
            for (i in -3..3) {
                paint.color = 0x32F4F8FF
                val y = i * h / 4f
                canvas.drawLine(-r, y, r, y, paint)
            }
        }
        if (kind == 3) {
            paint.color = 0x83FFF7EE.toInt()
            for (i in -3..3) {
                val x = i * r * 0.25f
                if (variation > 0.48f) canvas.drawCircle(x, h * (i % 2) * 0.45f, r * 0.067f, paint)
                else {
                    paint.strokeWidth = r * 0.065f
                    canvas.drawLine(x - r * 0.18f, h, x + r * 0.18f, -h, paint)
                }
            }
        }
        val shine = r * (-1.35f + settle * 2.1f)
        paint.shader = LinearGradient(shine - r * 0.22f, -h, shine + r * 0.30f, h,
            intArrayOf(0x00FFFFFF, if (kind == 1) 0xA9FFFFFF.toInt() else 0x69FFFFFF, 0x00FFFFFF),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(tape, paint)
        paint.shader = null
        canvas.restoreToCount(layer)
        val direction = if (variation > 0.5f) 1f else -1f
        val corner = r * direction
        val crease = r * (0.15f + (1f - settle) * 0.38f + variation * 0.09f)
        fold.rewind()
        fold.moveTo(corner - direction * crease, -h)
        fold.lineTo(corner, -h + crease * 0.69f)
        fold.lineTo(corner - direction * crease * 0.48f, -h + crease * 0.30f)
        fold.close()
        paint.shader = LinearGradient(corner, -h, corner - direction * crease, -h + crease,
            0xC1FFFFFF.toInt(), 0x5570624F, Shader.TileMode.CLAMP)
        canvas.drawPath(fold, paint)
        paint.shader = null
    }
}
