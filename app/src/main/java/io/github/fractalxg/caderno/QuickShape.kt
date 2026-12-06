package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import kotlin.math.*

internal fun quickShape(points: List<InkPoint>, dp: Float): List<InkPoint>? {
    if (points.size < 3 || dp <= 0f) return null
    val path = points.map { Offset(it.x, it.y) }
    val first = path.first()
    val last = path.last()
    val width = path.maxOf { it.x } - path.minOf { it.x }
    val height = path.maxOf { it.y } - path.minOf { it.y }
    val size = maxOf(width, height)
    if (size < 16f * dp) return null
    val gap = (last - first).getDistance()
    val vertices = simplify(path, maxOf(1.6f * dp, size * 0.065f))

    val geometry = if (gap <= size * 0.24f && minOf(width, height) >= 8f * dp) {
        val closed = simplify(path + first, maxOf(2f * dp, size * 0.095f)).dropLast(1)
        when {
            closed.size == 3 && closed.isConvex() -> closed + closed.first()
            closed.size == 4 && closed.isConvex() -> rectangle(closed)
            else -> ellipse(path, width, height) ?: return null
        }
    } else {
        arrow(vertices, size) ?: if (
            gap >= size * 0.78f && path.maxOf { distanceToSegment(it, first, last) } <= maxOf(dp * 2f, size * 0.076f)
        ) listOf(first, last) else return null
    }

    val pressure = points.map(InkPoint::pressure).average().toFloat()
    val beginning = points.first().time
    val duration = points.last().time - beginning
    return geometry.mapIndexed { index, point ->
        InkPoint(point.x, point.y, beginning + duration * index / geometry.lastIndex, pressure)
    }
}

private fun rectangle(corners: List<Offset>): List<Offset> {
    val a = corners[1] - corners[0]
    val c = corners[2] - corners[3]
    val axis = a + c
    val unit = axis / axis.getDistance().coerceAtLeast(0.00001f)
    val normal = Offset(-unit.y, unit.x)
    val xs = corners.map { it.dot(unit) }
    val ys = corners.map { it.dot(normal) }
    val left = xs.min()
    val right = xs.max()
    val top = ys.min()
    val bottom = ys.max()
    fun at(x: Float, y: Float) = unit * x + normal * y
    return listOf(at(left, top), at(right, top), at(right, bottom), at(left, bottom), at(left, top))
}

private fun ellipse(path: List<Offset>, width: Float, height: Float): List<Offset>? {
    val rx = width / 2f
    val ry = height / 2f
    val center = Offset(path.minOf { it.x } + rx, path.minOf { it.y } + ry)
    val residuals = path.map {
        val x = (it.x - center.x) / rx
        val y = (it.y - center.y) / ry
        abs(sqrt(x * x + y * y) - 1f)
    }
    if (residuals.average() > 0.19 || residuals.count { it > 0.34f } > path.size / 5) return null
    return List(65) { index ->
        val angle = index * (2.0 * PI / 64)
        center + Offset(rx * cos(angle).toFloat(), ry * sin(angle).toFloat())
    }
}

private fun arrow(vertices: List<Offset>, size: Float): List<Offset>? {
    if (vertices.size !in 4..5) return null
    val tail = vertices[0]
    val tip = vertices[1]
    val shaft = tip - tail
    val length = shaft.getDistance()
    if (length < size * 0.7f) return null
    val axis = shaft / length
    val normal = Offset(-axis.y, axis.x)
    val armA = vertices[2] - tip
    val armB = vertices.last() - tip
    if (vertices.size == 5 && (vertices[3] - tip).getDistance() > length * 0.18f) return null
    if (armA.dot(axis) >= -length * 0.05f || armB.dot(axis) >= -length * 0.05f ||
        armA.dot(normal) * armB.dot(normal) >= 0f ||
        maxOf(armA.getDistance(), armB.getDistance()) > length * 0.52f
    ) return null
    val back = ((-armA.dot(axis) - armB.dot(axis)) / 2f).coerceIn(length * 0.12f, length * 0.38f)
    val side = ((abs(armA.dot(normal)) + abs(armB.dot(normal))) / 2f).coerceAtLeast(length * 0.08f)
    return listOf(tail, tip, tip - axis * back + normal * side, tip, tip - axis * back - normal * side)
}

private fun List<Offset>.isConvex(): Boolean {
    val turns = indices.map { index ->
        val a = this[(index + 1) % size] - this[index]
        val b = this[(index + 2) % size] - this[(index + 1) % size]
        a.x * b.y - a.y * b.x
    }
    return turns.all { it > 0f } || turns.all { it < 0f }
}

private fun simplify(points: List<Offset>, tolerance: Float): List<Offset> {
    val keep = BooleanArray(points.size)
    keep[0] = true
    keep[points.lastIndex] = true
    val segments = ArrayDeque<Pair<Int, Int>>()
    segments.addLast(0 to points.lastIndex)
    while (segments.isNotEmpty()) {
        val (from, to) = segments.removeLast()
        var furthest = -1
        var largest = tolerance
        for (i in from + 1 until to) {
            val distance = distanceToSegment(points[i], points[from], points[to])
            if (distance > largest) {
                furthest = i
                largest = distance
            }
        }
        if (furthest >= 0) {
            keep[furthest] = true
            segments.addLast(from to furthest)
            segments.addLast(furthest to to)
        }
    }
    return points.filterIndexed { index, _ -> keep[index] }
}

private fun distanceToSegment(point: Offset, start: Offset, end: Offset): Float {
    val d = end - start
    if (d.getDistanceSquared() == 0f) return (point - start).getDistance()
    val t = ((point - start).dot(d) / d.getDistanceSquared()).coerceIn(0f, 1f)
    return (point - start - d * t).getDistance()
}

private fun Offset.dot(other: Offset): Float = x * other.x + y * other.y
