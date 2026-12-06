package io.github.fractalxg.caderno

import kotlin.math.abs
import kotlin.math.round

internal fun alignHandwriting(strokes: List<PenStroke>, lineSpacing: Float): List<PenStroke> {
    if (strokes.isEmpty() || lineSpacing <= 0f) return strokes
    val points = strokes.flatMap { it.points }
    if (points.size < 3) return strokes
    val top = points.minOf { it.y }
    val bottom = points.maxOf { it.y }
    val height = bottom - top
    if (height < lineSpacing * 0.12f || height > lineSpacing * 0.92f) return strokes

    val bodies = strokes.filter { stroke ->
        stroke.points.isNotEmpty() && stroke.points.maxOf { it.y } - stroke.points.minOf { it.y } >= height * 0.40f
    }
    val basePoints = bodies.map { stroke ->
        stroke.points.maxBy { it.y }
    }
    if (basePoints.isEmpty()) return strokes
    val baseline = basePoints.map { it.y }.median()
    val target = round(baseline / lineSpacing).coerceAtLeast(1f) * lineSpacing
    val shift = (target - baseline).coerceIn(-lineSpacing * 0.26f, lineSpacing * 0.26f)

    // Use multiple comparable lower edges to estimate baseline slope, without moving letters individually.
    val slopes = mutableListOf<Float>()
    for (i in basePoints.indices) {
        for (j in i + 1 until basePoints.size) {
            val dx = basePoints[j].x - basePoints[i].x
            val dy = basePoints[j].y - basePoints[i].y
            if (abs(dx) >= lineSpacing * 0.48f && abs(dy) <= lineSpacing * 0.22f) slopes.add(dy / dx)
        }
    }
    val tilt = if (slopes.size >= 2) slopes.median().coerceIn(-0.17f, 0.17f) else 0f
    val center = basePoints.map { it.x }.median()
    val slants = bodies.flatMap { stroke ->
        val start = stroke.points.first()
        val end = stroke.points.last()
        val dy = end.y - start.y
        val dx = end.x - start.x
        if (abs(dy) >= height * 0.40f && abs(dx / dy) < 0.48f) listOf(dx / dy) else emptyList()
    }
    val slant = if (slants.size >= 3) (slants.median() * 0.6f).coerceIn(-0.2f, 0.2f) else 0f

    return strokes.map { stroke ->
        if (stroke.points.isEmpty()) return@map stroke
        val average = stroke.points.map { it.pressure }.average().toFloat()
        stroke.copy(
            points = stroke.points.map { point ->
                point.copy(x = point.x - slant * (point.y - baseline),
                    y = point.y + shift - tilt * (point.x - center),
                    pressure = point.pressure + (average - point.pressure) * 0.45f)
            },
            smoothing = maxOf(stroke.smoothing, 1.25f)
        )
    }
}

private fun List<Float>.median(): Float {
    val sorted = sorted()
    return (sorted[(size - 1) / 2] + sorted[size / 2]) / 2f
}
internal fun sameWritingGroup(previous: PenStroke, next: PenStroke, lineSpacing: Float): Boolean {
    val a = previous.points
    val b = next.points
    if (a.isEmpty() || b.isEmpty() || b.first().time - a.last().time > 760L) return false
    val gapX = maxOf(a.minOf { it.x } - b.maxOf { it.x }, b.minOf { it.x } - a.maxOf { it.x }, 0f)
    val combinedHeight = maxOf(a.maxOf { it.y }, b.maxOf { it.y }) -
        minOf(a.minOf { it.y }, b.minOf { it.y })
    return gapX <= lineSpacing * 0.56f && combinedHeight <= lineSpacing * 0.92f
}
