package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.roundToInt

internal val defaultDocumentCorners = listOf(
    Offset(0.04f, 0.04f), Offset(0.96f, 0.04f), Offset(0.96f, 0.96f), Offset(0.04f, 0.96f)
)

internal fun validDocumentCorners(corners: List<Offset>): Boolean =
    corners.size == 4 && corners.indices.all { index ->
        val a = corners[index]
        val b = corners[(index + 1) % 4]
        val c = corners[(index + 2) % 4]
        val edge = b - a
        val next = c - b
        edge.x * next.y - edge.y * next.x > 0.002f
    }

internal fun flattenDocument(photo: Bitmap, corners: List<Offset>): Bitmap {
    require(validDocumentCorners(corners))
    val points = corners.map { Offset(it.x * photo.width, it.y * photo.height) }
    val width = maxOf((points[1] - points[0]).getDistance(), (points[2] - points[3]).getDistance())
    val height = maxOf((points[3] - points[0]).getDistance(), (points[2] - points[1]).getDistance())
    val w = width.roundToInt().coerceAtLeast(1)
    val h = height.roundToInt().coerceAtLeast(1)
    val source = points.flatMap { listOf(it.x, it.y) }.toFloatArray()
    val destination = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
    val matrix = Matrix()
    check(matrix.setPolyToPoly(source, 0, destination, 0, 4))
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { result ->
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(photo, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        result.setHasAlpha(false)
    }
}

internal fun detectDocumentCorners(photo: Bitmap): List<Offset>? {
    val scale = 200f / maxOf(photo.width, photo.height)
    val width = (photo.width * scale).roundToInt().coerceAtLeast(1)
    val height = (photo.height * scale).roundToInt().coerceAtLeast(1)
    val sample = Bitmap.createScaledBitmap(photo, width, height, true)
    val colors = IntArray(width * height)
    sample.getPixels(colors, 0, width, 0, 0, width, height)
    if (sample !== photo) sample.recycle()
    val luminance = IntArray(colors.size) { index ->
        val color = colors[index]
        (Color.red(color) * 54 + Color.green(color) * 183 + Color.blue(color) * 19) shr 8
    }
    return detectDocumentCorners(luminance, width, height)
}

internal fun detectDocumentCorners(luminance: IntArray, width: Int, height: Int): List<Offset>? {
    val threshold = maxOf(112, otsuThreshold(luminance) + 1)
    val visited = BooleanArray(luminance.size)
    val queue = IntArray(luminance.size)
    var bestSize = 0
    var best: List<Offset>? = null

    for (start in luminance.indices) {
        if (visited[start] || luminance[start] < threshold) continue
        var read = 0
        var end = 1
        queue[0] = start
        visited[start] = true
        fun enqueue(pixel: Int) {
            if (!visited[pixel] && luminance[pixel] >= threshold) {
                visited[pixel] = true
                queue[end++] = pixel
            }
        }
        while (read < end) {
            val pixel = queue[read++]
            val x = pixel % width
            val y = pixel / width
            if (x > 0) enqueue(pixel - 1)
            if (x + 1 < width) enqueue(pixel + 1)
            if (y > 0) enqueue(pixel - width)
            if (y + 1 < height) enqueue(pixel + width)
        }
        if (end <= bestSize || end < luminance.size / 10 || end > luminance.size * 0.94f) continue
        val extremes = IntArray(4) { start }
        val distances = FloatArray(4) { Float.NEGATIVE_INFINITY }
        var borderPixels = 0
        for (i in 0 until end) {
            val pixel = queue[i]
            val x = pixel % width
            val y = pixel / width
            if (x == 0 || y == 0 || x == width - 1 || y == height - 1) borderPixels++
            val nx = x.toFloat() / width
            val ny = y.toFloat() / height
            val scores = floatArrayOf(-nx - ny, nx - ny, nx + ny, -nx + ny)
            for (corner in scores.indices) {
                if (scores[corner] > distances[corner]) {
                    distances[corner] = scores[corner]
                    extremes[corner] = pixel
                }
            }
        }
        if (borderPixels > width + height) continue
        val corners = extremes.map { Offset((it % width + 0.5f) / width, (it / width + 0.5f) / height) }
        if (!validDocumentCorners(corners)) continue
        val area = abs(corners.indices.sumOf { index ->
            val a = corners[index]
            val b = corners[(index + 1) % 4]
            (a.x * b.y - a.y * b.x).toDouble()
        }) / 2.0
        if (area < 0.13 || end.toDouble() / luminance.size / area < 0.55) continue
        bestSize = end
        best = corners
    }
    return best
}

private fun otsuThreshold(values: IntArray): Int {
    val histogram = IntArray(256)
    values.forEach { histogram[it]++ }
    val total = values.sum().toDouble()
    var count = 0
    var weighted = 0.0
    var best = 0.0
    var threshold = 0
    for (value in histogram.indices) {
        count += histogram[value]
        weighted += value.toDouble() * histogram[value]
        if (count == 0 || count == values.size) continue
        val difference = weighted / count - (total - weighted) / (values.size - count)
        val variance = count.toDouble() * (values.size - count) * difference * difference
        if (variance > best) {
            best = variance
            threshold = value
        }
    }
    return threshold
}