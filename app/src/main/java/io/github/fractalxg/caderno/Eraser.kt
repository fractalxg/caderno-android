package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

internal fun eraseStrokes(
    strokes: List<PenStroke>,
    gesture: List<InkPoint>,
    radius: Float,
    dpInPaper: Float = 0f
): List<PenStroke> {
    if (strokes.isEmpty() || gesture.isEmpty()) return strokes
    val path = List(maxOf(1, gesture.lastIndex)) { index ->
        Sweep(gesture[index].position(), gesture[minOf(index + 1, gesture.lastIndex)].position())
    }
    val result = strokes.flatMap { stroke ->
        val margin = stroke.kind.diameter(stroke.weight, 1f) * dpInPaper / 2f
        splitStroke(stroke, path, radius + margin)
    }
    return if (result.size == strokes.size && result.indices.all { result[it] === strokes[it] }) strokes else result
}

private fun splitStroke(stroke: PenStroke, path: List<Sweep>, radius: Float): List<PenStroke> {
    val points = stroke.points
    if (points.isEmpty()) return listOf(stroke)
    if (points.size == 1) {
        val dot = points.first().position()
        return if (path.any { it.ranges(dot, dot, radius).isNotEmpty() }) emptyList() else listOf(stroke)
    }

    val fragments = mutableListOf<PenStroke>()
    var current = mutableListOf(points.first())
    var changed = false
    for (index in 1 until points.size) {
        val start = points[index - 1]
        val end = points[index]
        val erased = path.flatMap { it.ranges(start.position(), end.position(), radius) }
            .sortedBy { it.start }
        if (erased.isEmpty()) {
            current.add(end)
            continue
        }
        changed = true
        var cursor = 0f
        for (gap in erased) {
            if (gap.endInclusive <= cursor && gap.start < cursor) continue
            if (gap.start > cursor) {
                if (current.isEmpty()) current.add(start.interpolate(end, cursor))
                current.add(start.interpolate(end, gap.start))
            } else if (cursor == 0f) {
                // A gap starting at the sample also removes that sample.
                if (current.size == 1) current.clear()
            }
            if (current.isNotEmpty()) {
                fragments.add(stroke.copy(points = current))
                current = mutableListOf()
            }
            cursor = maxOf(cursor, gap.endInclusive)
        }
        if (cursor < 1f) {
            current.add(start.interpolate(end, cursor))
            current.add(end)
        }
    }
    if (!changed) return listOf(stroke)
    if (current.isNotEmpty()) fragments.add(stroke.copy(points = current))
    return fragments
}

private class Sweep(private val a: Offset, private val b: Offset) {
    fun ranges(from: Offset, to: Offset, radius: Float): List<ClosedFloatingPointRange<Float>> {
        if (maxOf(from.x, to.x) < minOf(a.x, b.x) - radius ||
            minOf(from.x, to.x) > maxOf(a.x, b.x) + radius ||
            maxOf(from.y, to.y) < minOf(a.y, b.y) - radius ||
            minOf(from.y, to.y) > maxOf(a.y, b.y) + radius
        ) return emptyList()

        val direction = to - from
        val axis = b - a
        val length = axis.getDistance()
        if (length == 0f) return listOfNotNull(circle(from - a, direction, radius))

        // A swept circular eraser consists of two end circles and the strip between them.
        val along = axis / length
        val across = Offset(-along.y, along.x)
        val relative = from - a
        val strip = intersect(
            band(relative.dot(along), direction.dot(along), 0f, length),
            band(relative.dot(across), direction.dot(across), -radius, radius)
        )
        return listOfNotNull(circle(relative, direction, radius), strip, circle(from - b, direction, radius))
    }
}

private val segmentRange = 0f..1f

private fun band(
    origin: Float, direction: Float, low: Float, high: Float
): ClosedFloatingPointRange<Float>? {
    if (direction == 0f) return segmentRange.takeIf { origin in low..high }
    val a = (low - origin) / direction
    val b = (high - origin) / direction
    return intersect(segmentRange, minOf(a, b)..maxOf(a, b))
}

private fun circle(
    origin: Offset, direction: Offset, radius: Float
): ClosedFloatingPointRange<Float>? {
    val a = direction.getDistanceSquared()
    val c = origin.getDistanceSquared() - radius * radius
    if (a == 0f) return segmentRange.takeIf { c <= 0f }
    val b = origin.dot(direction)
    val delta = b * b - a * c
    if (delta < 0f) return null
    val root = sqrt(delta)
    return intersect(segmentRange, ((-b - root) / a)..((-b + root) / a))
}

private fun intersect(
    a: ClosedFloatingPointRange<Float>?, b: ClosedFloatingPointRange<Float>?
): ClosedFloatingPointRange<Float>? {
    if (a == null || b == null) return null
    return (maxOf(a.start, b.start)..minOf(a.endInclusive, b.endInclusive)).takeUnless { it.isEmpty() }
}

private fun Offset.dot(other: Offset) = x * other.x + y * other.y

private fun InkPoint.position() = Offset(x, y)

private fun InkPoint.interpolate(other: InkPoint, fraction: Float) = InkPoint(
    x + (other.x - x) * fraction,
    y + (other.y - y) * fraction,
    time + ((other.time - time) * fraction).toLong(),
    pressure + (other.pressure - pressure) * fraction
)
