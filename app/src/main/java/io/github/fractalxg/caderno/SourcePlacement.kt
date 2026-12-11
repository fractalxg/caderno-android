package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val sourceMargin = 0.025f

internal const val maxSourcesPerPage = 12

/** Horizontal and vertical position within the available space after sizing. */
internal data class SourcePosition(val horizontal: Float, val vertical: Float) : java.io.Serializable

/** Coordinates are normalized by the width of a sheet. */
internal data class SourceFrame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val center get() = Offset(left + width / 2, top + height / 2)
    fun localCorners() = listOf(Offset(-width / 2, -height / 2), Offset(width / 2, -height / 2),
        Offset(width / 2, height / 2), Offset(-width / 2, height / 2))
    fun corners(rotation: Float) = localCorners().map { center + it.turned(rotation) }
    fun contains(point: Offset, rotation: Float): Boolean {
        val local = (point - center).turned(-rotation)
        return abs(local.x) <= width / 2 && abs(local.y) <= height / 2
    }
}

internal fun Offset.turned(degrees: Float): Offset {
    val a = Math.toRadians(degrees.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return Offset(x * c - y * s, x * s + y * c)
}

private data class SourceLimits(val width: Float, val margin: Float, val room: Offset, val half: Offset)

private fun sourceLimits(source: PageSource, aspect: Float, sheetHeight: Float): SourceLimits {
    val margin = minOf(sourceMargin, sheetHeight / 4f)
    val free = Offset(1f - 2 * margin, sheetHeight - 2 * margin)
    val vector = Offset(1f, 0f).turned(source.rotation)
    val h = abs(vector.x) + abs(vector.y) / aspect
    val v = abs(vector.y) + abs(vector.x) / aspect
    val max = minOf(free.x / h, free.y / v)
    val width = max * source.layoutScale
    val span = Offset(h * width, v * width)
    return SourceLimits(width, margin, Offset((free.x - span.x).coerceAtLeast(0f),
        (free.y - span.y).coerceAtLeast(0f)), span / 2f)
}

internal fun sourceFrame(source: PageSource, imageAspect: Float, sheetHeight: Float): SourceFrame {
    if (source.fixedPaper && source.position == null) return SourceFrame(0f, 0f, 1f, sheetHeight)
    val limits = sourceLimits(source, imageAspect, sheetHeight)
    val position = source.position ?: SourcePosition(0.5f, 0f)
    val height = limits.width / imageAspect
    val center = Offset(limits.margin + limits.half.x + limits.room.x * position.horizontal,
        limits.margin + limits.half.y + limits.room.y * position.vertical)
    return SourceFrame(center.x - limits.width / 2, center.y - height / 2, limits.width, height)
}

internal fun placeSource(source: PageSource, aspect: Float, sheetHeight: Float, center: Offset,
                         width: Float, degrees: Float): PageSource {
    val base = source.copy(rotation = ((degrees + 180f) % 360f + 360f) % 360f - 180f,
        layoutScale = 1f, position = SourcePosition(0.5f, 0.5f))
    val maximum = sourceLimits(base, aspect, sheetHeight).width
    val sized = base.copy(layoutScale = (width / maximum).coerceIn(0.08f, 1f))
    val limits = sourceLimits(sized, aspect, sheetHeight)
    fun ratio(value: Float, half: Float, distance: Float) =
        if (distance <= 0.00001f) 0.5f else ((value - limits.margin - half) / distance).coerceIn(0f, 1f)
    return sized.copy(position = SourcePosition(ratio(center.x, limits.half.x, limits.room.x),
        ratio(center.y, limits.half.y, limits.room.y)))
}

internal fun migrateSourcePlacement(source: PageSource, strokes: List<PenStroke>): Pair<PageSource, List<PenStroke>> {
    val aspect = source.aspect ?: return source to strokes
    if (source.fixedPaper || strokes.isEmpty()) return source to strokes
    val oldHeight = 1f / fittedPageAspect(aspect, strokes)
    val oldWidth = minOf(1f, oldHeight * aspect)
    val oldLeft = (1f - oldWidth) / 2f

    val sheetHeight = 1f / PaperAspectRatio
    val frame = sourceFrame(source, aspect, sheetHeight)
    val lowestInk = strokes.maxOf { stroke -> stroke.points.maxOfOrNull { it.y } ?: 0f }
    val scale = minOf(1f, frame.width / oldWidth,
        (sheetHeight - 2f * sourceMargin) / (lowestInk + 0.035f).coerceAtLeast(0.035f))
    val adjusted = source.copy(layoutScale = (scale * oldWidth / frame.width).coerceAtMost(1f))
    val newFrame = sourceFrame(adjusted, aspect, sheetHeight)
    val migrated = strokes.map { stroke ->
        stroke.copy(points = stroke.points.map { point ->
            point.copy(x = newFrame.left + (point.x - oldLeft) * scale, y = newFrame.top + point.y * scale)
        }, weight = stroke.weight * scale)
    }
    return adjusted to migrated
}

internal fun stackSources(sources: List<PageSource>): PageSource? =
    sources.firstOrNull()?.copy(additional = sources.drop(1))

internal fun sourceLayout(existing: List<PageSource>, incoming: List<PageSource>): List<PageSource> {
    if (incoming.isEmpty()) return existing
    val combined = existing + incoming
    if (combined.size == 1) return combined.map { source ->
        source.copy(position = source.position ?: SourcePosition(0.5f, 0.5f),
            layoutScale = if (source.position == null) 0.77f else source.layoutScale)
    }
    val columns = if (combined.size <= 6) 2 else 3
    val rows = (combined.size + columns - 1) / columns
    return combined.mapIndexed { index, source ->
        if (index < existing.size && source.position != null) source
        else source.copy(layoutScale = minOf(0.42f, 0.88f / maxOf(columns, rows)),
            position = SourcePosition((index % columns).toFloat() / (columns - 1),
                if (rows == 1) 0.5f else (index / columns).toFloat() / (rows - 1)))
    }
}

// Prior versions fitted imported images to a variable-height sheet.
internal fun fittedPageAspect(sourceAspect: Float?, strokes: List<PenStroke>): Float {
    if (sourceAspect == null || sourceAspect <= 0f || !sourceAspect.isFinite()) return PaperAspectRatio
    val lowestInk = strokes.maxOfOrNull { stroke -> stroke.points.maxOfOrNull { it.y } ?: 0f } ?: 0f
    val height = maxOf(1f / sourceAspect, lowestInk + 0.035f)
    return (1f / height).coerceIn(0.35f, 3f)
}