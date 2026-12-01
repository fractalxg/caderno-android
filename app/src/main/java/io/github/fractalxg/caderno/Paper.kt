package io.github.fractalxg.caderno

import android.view.MotionEvent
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
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    val active = remember { mutableStateListOf<InkPoint>() }
    var pointer by remember { mutableIntStateOf(-1) }
    var width by remember { mutableIntStateOf(1) }
    val disallow = remember { RequestDisallowInterceptTouchEvent() }

    fun append(event: MotionEvent, index: Int, history: Int? = null) {
        val x = history?.let { event.getHistoricalX(index, it) } ?: event.getX(index)
        val y = history?.let { event.getHistoricalY(index, it) } ?: event.getY(index)
        val time = history?.let(event::getHistoricalEventTime) ?: event.eventTime
        val pressure = if (event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS) {
            (history?.let { event.getHistoricalPressure(index, it) }
                ?: event.getPressure(index)).coerceIn(0f, 1f)
        } else 0.58f
        if (pressure == 0f && active.isNotEmpty()) {
            active.add(InkPoint(x / width, y / width, time, active.last().pressure))
        } else {
            active.add(InkPoint(x / width, y / width, time, pressure))
        }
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
                            if (event.flags and MotionEvent.FLAG_CANCELED == 0) {
                                append(event, index)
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
        strokes.forEach { drawPen(it.points, it.weight) }
        drawPen(active, weight)
    }
}

private fun DrawScope.drawPen(points: List<InkPoint>, weight: Float) {
    if (points.isEmpty()) return
    fun location(point: InkPoint) = Offset(point.x * size.width, point.y * size.width)
    fun width(point: InkPoint) = weight.dp.toPx() * (0.55f + 0.8f * point.pressure)

    val first = points.first()
    drawCircle(InkBlack, width(first) / 2f, location(first))
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        drawLine(InkBlack, location(a), location(b), (width(a) + width(b)) / 2f, StrokeCap.Round)
    }
}
