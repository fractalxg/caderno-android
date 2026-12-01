package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val PaperWhite = Color(0xFFFAF8EF)
private val InkBlack = Color(0xFF232321)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Paper(
    strokes: List<PenStroke>,
    weight: Float,
    stylusOnly: Boolean,
    onStroke: (PenStroke) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(22.dp)
    val active = remember { mutableStateListOf<InkPoint>() }
    var pointer by remember { mutableIntStateOf(-1) }
    var width by remember { mutableIntStateOf(1) }
    val minimumDistance = with(LocalDensity.current) { 0.5.dp.toPx() }
    val cache = remember { InkCache() }
    val disallow = remember { RequestDisallowInterceptTouchEvent() }

    fun append(event: MotionEvent, index: Int, history: Int? = null, terminal: Boolean = false) {
        val x = history?.let { event.getHistoricalX(index, it) } ?: event.getX(index)
        val y = history?.let { event.getHistoricalY(index, it) } ?: event.getY(index)
        val time = history?.let(event::getHistoricalEventTime) ?: event.eventTime
        val pressure = if (event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS) {
            (history?.let { event.getHistoricalPressure(index, it) }
                ?: event.getPressure(index)).coerceIn(0f, 1f)
        } else 0.58f
        val previous = active.lastOrNull()
        val nextPressure = if (terminal && pressure == 0f) previous?.pressure ?: pressure else pressure
        if (!terminal && previous != null && time - previous.time in 0..8 &&
            abs(nextPressure - previous.pressure) < 0.03f
        ) {
            val dx = x - previous.x * width
            val dy = y - previous.y * width
            if (dx * dx + dy * dy < minimumDistance * minimumDistance) return
        }
        active.add(InkPoint(x / width, y / width, time, nextPressure))
    }

    Canvas(
        modifier.aspectRatio(0.86f).clip(shape).background(PaperWhite)
            .border(1.dp, Color(0xFFDAD5C7), shape)
            .onSizeChanged {
                val newWidth = it.width.coerceAtLeast(1)
                if (width != newWidth) {
                    active.clear()
                    pointer = -1
                    width = newWidth
                }
            }
            .semantics { contentDescription = "Área de escrita à mão" }
            .pointerInteropFilter(disallow) { event ->
                val index = event.actionIndex
                if (event.actionMasked == MotionEvent.ACTION_DOWN &&
                    (!enabled || (stylusOnly && event.getToolType(index) != MotionEvent.TOOL_TYPE_STYLUS))
                ) return@pointerInteropFilter false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        val pen = event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS
                        if ((pointer == -1 && (pen || !stylusOnly)) ||
                            (pen && event.findPointerIndex(pointer).let {
                                it >= 0 && event.getToolType(it) != MotionEvent.TOOL_TYPE_STYLUS
                            })) {
                            active.clear()
                            pointer = event.getPointerId(index)
                            append(event, index)
                            disallow(true)
                        }
                        // Keep listening so a pen may take over from a resting finger.
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val current = event.findPointerIndex(pointer)
                        if (current >= 0) {
                            repeat(event.historySize) { append(event, current, it) }
                            append(event, current)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                        if (event.getPointerId(index) == pointer) {
                            if (enabled && event.flags and MotionEvent.FLAG_CANCELED == 0) {
                                append(event, index, terminal = true)
                                onStroke(PenStroke(active.toList(), weight))
                            }
                            active.clear()
                            pointer = -1
                            disallow(false)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        active.clear()
                        pointer = -1
                        disallow(false)
                        true
                    }
                    else -> true
                }
            }
    ) {
        val spacing = size.width / 14f
        for (line in 1..15) {
            val y = line * spacing
            drawLine(Color(0xFFE8E3D7), Offset(13.dp.toPx(), y),
                Offset(size.width - 13.dp.toPx(), y), 1.dp.toPx())
        }
        val pixelSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        cache.update(strokes, pixelSize, density)?.let { drawImage(it, dstSize = pixelSize) }
        drawPen(active, weight)
    }
}

private fun DrawScope.drawPen(points: List<InkPoint>, weight: Float) {
    if (points.isEmpty()) return
    fun location(point: InkPoint) = Offset(point.x * size.width, point.y * size.width)
    fun width(point: InkPoint) = weight.dp.toPx() * pressureMultiplier(point)

    val first = points.first()
    drawCircle(InkBlack, width(first) / 2f, location(first))
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        drawLine(InkBlack, location(a), location(b), (width(a) + width(b)) / 2f, StrokeCap.Round)
    }
}

private fun pressureMultiplier(point: InkPoint) = 0.55f + 0.8f * point.pressure

private class InkCache {
    private var pixelSize = IntSize.Zero
    private var density = 0f
    private var previous: List<PenStroke> = emptyList()
    private var bitmap: Bitmap? = null
    private var image: ImageBitmap? = null
    private var canvas: NativeCanvas? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = InkBlack.toArgb()
        strokeCap = Paint.Cap.ROUND
    }

    fun update(strokes: List<PenStroke>, size: IntSize, density: Float): ImageBitmap? {
        if (strokes.isEmpty() || size.width < 1 || size.height < 1) {
            previous = emptyList()
            bitmap = null
            image = null
            canvas = null
            return null
        }

        if (bitmap == null || pixelSize != size || this.density != density) {
            // Bound the backing bitmap on high-density screens.
            val scale = minOf(1f, 1400f / maxOf(size.width, size.height))
            val raster = Bitmap.createBitmap(
                (size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            bitmap = raster
            image = raster.asImageBitmap()
            canvas = NativeCanvas(raster).apply {
                this.scale(raster.width.toFloat() / size.width, raster.height.toFloat() / size.height)
            }
            pixelSize = size
            this.density = density
            previous = emptyList()
        }

        if (previous !== strokes) {
            val appendOnly = previous.size <= strokes.size &&
                previous.indices.all { previous[it] === strokes[it] }
            if (!appendOnly) bitmap?.eraseColor(android.graphics.Color.TRANSPARENT)
            val target = checkNotNull(canvas)
            for (index in (if (appendOnly) previous.size else 0) until strokes.size) {
                drawStroke(target, strokes[index])
            }
            previous = strokes
        }
        return image
    }

    private fun drawStroke(target: NativeCanvas, stroke: PenStroke) {
        val first = stroke.points.firstOrNull() ?: return
        val scale = pixelSize.width.toFloat()
        val weight = stroke.weight * density
        target.drawCircle(first.x * scale, first.y * scale, weight * pressureMultiplier(first) / 2, paint)
        for (index in 1 until stroke.points.size) {
            val a = stroke.points[index - 1]
            val b = stroke.points[index]
            paint.strokeWidth = weight * (pressureMultiplier(a) + pressureMultiplier(b)) / 2
            target.drawLine(a.x * scale, a.y * scale, b.x * scale, b.y * scale, paint)
        }
    }
}
