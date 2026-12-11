package io.github.fractalxg.caderno

private const val sourceMargin = 0.025f

internal const val maxSourcesPerPage = 12

/** Horizontal and vertical position within the available space after sizing. */
internal data class SourcePosition(val horizontal: Float, val vertical: Float) : java.io.Serializable

/** Coordinates are normalized by the width of a sheet. */
internal data class SourceFrame(val left: Float, val top: Float, val width: Float, val height: Float)

internal fun sourceFrame(source: PageSource, imageAspect: Float, sheetHeight: Float): SourceFrame {
    if (source.fixedPaper && source.position == null) return SourceFrame(0f, 0f, 1f, sheetHeight)
    val margin = minOf(sourceMargin, sheetHeight / 4f)
    val usable = minOf(1f - 2f * margin, (sheetHeight - 2f * margin) * imageAspect)
    val width = usable * source.layoutScale
    val height = width / imageAspect
    val position = source.position
    val left = if (position == null) (1f - width) / 2f
        else margin + (1f - 2f * margin - width).coerceAtLeast(0f) * position.horizontal
    val top = if (position == null) margin
        else margin + (sheetHeight - 2f * margin - height).coerceAtLeast(0f) * position.vertical
    return SourceFrame(left, top, width, height)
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