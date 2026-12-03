package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val RubStrength = 0.29f
internal const val RubStepDp = 3.5f
internal const val RubRadiusDp = 12f

internal class EraserGesture {
    val stamps = mutableListOf<Offset>()
    private var previous: Offset? = null
    private var distance = 0f

    fun add(point: Offset, step: Float): Boolean {
        val from = previous
        previous = point
        if (from == null || step <= 0f) return false
        val delta = point - from
        val length = delta.getDistance()
        if (length == 0f) return false

        val originalSize = stamps.size
        var next = step - distance
        while (next <= length) {
            stamps.add(from + delta * (next / length))
            next += step
        }
        distance = step - (next - length)
        return stamps.size != originalSize
    }

    fun clear() {
        stamps.clear()
        previous = null
        distance = 0f
    }
}

internal fun rubStrokes(
    strokes: List<PenStroke>, stamps: List<Offset>, radius: Float, dpInPaper: Float
): List<PenStroke> {
    if (stamps.isEmpty() || strokes.isEmpty()) return strokes
    val minX = stamps.minOf { it.x } - radius
    val maxX = stamps.maxOf { it.x } + radius
    val minY = stamps.minOf { it.y } - radius
    val maxY = stamps.maxOf { it.y } + radius
    val result = strokes.flatMap { stroke ->
        val points = stroke.points
        if (points.isEmpty() || points.minOf { it.x } > maxX || points.maxOf { it.x } < minX ||
            points.minOf { it.y } > maxY || points.maxOf { it.y } < minY
        ) listOf(stroke)
        else rubStroke(stroke, stamps, radius, dpInPaper)
    }
    return if (result.size == strokes.size && result.indices.all { result[it] === strokes[it] }) strokes else result
}

private fun rubStroke(stroke: PenStroke, stamps: List<Offset>, radius: Float, dp: Float): List<PenStroke> {
    fun remaining(point: InkPoint): Float {
        var opacity = stroke.opacity
        val position = Offset(point.x, point.y)
        for (stamp in stamps) {
            val distanceSquared = (stamp - position).getDistanceSquared()
            if (distanceSquared < radius * radius) {
                opacity *= 1f - RubStrength * (1f - sqrt(distanceSquared) / radius)
            }
        }
        if (opacity < 0.13f) return 0f
        return (opacity * 16f).roundToInt() / 16f
    }

    val points = stroke.points
    if (points.size == 1) {
        val opacity = remaining(points.first())
        return when (opacity) {
            stroke.opacity -> listOf(stroke)
            0f -> emptyList()
            else -> listOf(stroke.copy(opacity = opacity))
        }
    }

    val pieces = mutableListOf<PenStroke>()
    var opacity = stroke.opacity
    var changed = false
    var run = mutableListOf(points.first())
    fun finish() {
        if (opacity > 0f && run.size > 1) pieces.add(stroke.copy(points = run, opacity = opacity))
    }

    val spacing = maxOf(dp * 2.5f, radius / 8f)
    for (index in 1 until points.size) {
        val start = points[index - 1]
        val end = points[index]
        val delta = Offset(end.x - start.x, end.y - start.y)
        val count = ceil(delta.getDistance() / spacing).toInt().coerceIn(1, 1000)
        for (part in 0 until count) {
            val midpoint = start.interpolate(end, (part + 0.5f) / count)
            val remaining = remaining(midpoint)
            if (remaining != stroke.opacity) changed = true
            if (remaining != opacity) {
                val boundary = start.interpolate(end, part.toFloat() / count)
                if (run.last() != boundary) run.add(boundary)
                finish()
                run = mutableListOf(boundary)
                opacity = remaining
            }
            if (part == count - 1) run.add(end)
        }
    }
    finish()
    return if (changed) pieces else listOf(stroke)
}

private fun InkPoint.interpolate(other: InkPoint, fraction: Float) = InkPoint(
    x + (other.x - x) * fraction,
    y + (other.y - y) * fraction,
    time + ((other.time - time) * fraction).toLong(),
    pressure + (other.pressure - pressure) * fraction
)
