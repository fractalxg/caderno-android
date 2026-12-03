package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

internal fun eraseStrokes(
    strokes: List<PenStroke>,
    gesture: List<InkPoint>,
    radius: Float
): List<PenStroke> {
    if (strokes.isEmpty() || gesture.isEmpty()) return strokes
    val path = gesture.toSegments()
    val area = Rect(
        gesture.minOf { it.x } - radius, gesture.minOf { it.y } - radius,
        gesture.maxOf { it.x } + radius, gesture.maxOf { it.y } + radius
    )
    val remaining = strokes.filterNot { stroke ->
        val points = stroke.points
        points.isNotEmpty() &&
            points.minOf { it.x } <= area.right && points.maxOf { it.x } >= area.left &&
            points.minOf { it.y } <= area.bottom && points.maxOf { it.y } >= area.top &&
            points.toSegments().any { ink -> path.any { eraser -> eraser.touches(ink, radius) } }
    }
    return if (remaining.size == strokes.size) strokes else remaining
}

private fun List<InkPoint>.toSegments(): List<Segment> =
    if (size == 1) listOf(Segment(first().position(), first().position()))
    else List(size - 1) { Segment(this[it].position(), this[it + 1].position()) }

private fun InkPoint.position() = Offset(x, y)

private class Segment(val start: Offset, val end: Offset) {
    private val left = minOf(start.x, end.x)
    private val right = maxOf(start.x, end.x)
    private val top = minOf(start.y, end.y)
    private val bottom = maxOf(start.y, end.y)
    private val direction = end - start

    fun touches(other: Segment, radius: Float): Boolean {
        if (left - radius > other.right || right + radius < other.left ||
            top - radius > other.bottom || bottom + radius < other.top
        ) return false
        if (side(other.start) * side(other.end) < 0f &&
            other.side(start) * other.side(end) < 0f
        ) return true

        val squared = radius * radius
        return distanceSquared(other.start) <= squared || distanceSquared(other.end) <= squared ||
            other.distanceSquared(start) <= squared || other.distanceSquared(end) <= squared
    }

    private fun side(point: Offset): Float =
        direction.x * (point.y - start.y) - direction.y * (point.x - start.x)

    private fun distanceSquared(point: Offset): Float {
        val lengthSquared = direction.getDistanceSquared()
        if (lengthSquared == 0f) return (point - start).getDistanceSquared()
        val relative = point - start
        val projection = ((relative.x * direction.x + relative.y * direction.y) / lengthSquared)
            .coerceIn(0f, 1f)
        return (relative - direction * projection).getDistanceSquared()
    }
}
