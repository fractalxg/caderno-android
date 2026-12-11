package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BitmapFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.BlurMaskFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Path
import android.view.MotionEvent
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val PaperAspectRatio = 0.68f
internal val PaperCornerRadius = 22.dp
internal val PaperBorderColor = Color(0xFFDAD5C7)

internal val InkBlack = Color(0xFF232321)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Paper(
    paperType: PaperType,
    noteId: String,
    source: PageSource?,
    spacing: Float,
    strokes: List<PenStroke>,
    weight: Float,
    kind: BrushKind,
    inkColor: Int,
    highlighterIntensity: Float,
    focusedHighlight: HighlightExcerpt?,
    eraserSelected: Boolean,
    onStroke: (PenStroke) -> Unit,
    onErase: (List<Offset>, Float, Float) -> Unit,
    onRubMotion: (Float, Float, Long) -> Unit,
    onRubEnd: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onActivate: () -> Unit = {},
    showStickers: Boolean = true,
    animateStickers: Boolean = false
) {
    val shape = RoundedCornerShape(PaperCornerRadius)
    val context = LocalContext.current
    val placements = remember(source) { source?.parts().orEmpty() }
    val sourceFiles = remember(placements) { placements.map(PageSource::file).distinct() }
    val sourceLayer = remember { SourceLayer() }
    val backgrounds by produceState<Map<String, Bitmap>>(emptyMap(), sourceFiles, noteId) {
        value = withContext(Dispatchers.IO) {
            val folder = sourceDirectory(context, noteId)
            sourceFiles.mapNotNull { file -> decodeSource(File(folder, file).path,
                if (sourceFiles.size > 1) 850 else 1550)?.let { file to it } }.toMap()
        }
    }
    val stickerProgress = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(animateStickers, sourceFiles, backgrounds.keys) {
        if (animateStickers && sourceFiles.isNotEmpty() && backgrounds.keys.containsAll(sourceFiles)) {
            stickerProgress.snapTo(0f)
            stickerProgress.animateTo(1f, androidx.compose.animation.core.tween(850,
                easing = androidx.compose.animation.core.FastOutSlowInEasing))
        } else stickerProgress.snapTo(1f)
    }
    val active = remember { mutableStateListOf<InkPoint>() }
    var erasing by remember { mutableStateOf(false) }
    var pointer by remember { mutableIntStateOf(-1) }
    var width by remember { mutableIntStateOf(1) }
    val minimumDistance = with(LocalDensity.current) { 0.5.dp.toPx() }
    val paperDensity = LocalDensity.current.density
    val eraserRadius = with(LocalDensity.current) { RubRadiusDp.dp.toPx() }
    var holdAnchor by remember { mutableStateOf<Offset?>(null) }
    var shapePreview by remember { mutableStateOf<List<InkPoint>?>(null) }
    val rub = remember { EraserGesture() }
    val rubAudioInput = remember { EraserAudioInput() }
    val rubStep = RubStepDp * paperDensity / width
    var rubVersion by remember { mutableIntStateOf(0) }
    val brush = remember { InkBrush() }
    val cache = remember { InkCache(brush) }
    val highlights = remember { InkCache(brush) }
    val (markerStrokes, regularStrokes) = remember(strokes) { strokes.partition { it.kind == BrushKind.HIGHLIGHTER } }
    val glow = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(focusedHighlight) {
        if (focusedHighlight != null) {
            glow.snapTo(1f)
            glow.animateTo(0f, androidx.compose.animation.core.tween(1800))
        }
    }
    val rubPaint = remember(eraserRadius) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 0f, eraserRadius,
                android.graphics.Color.argb((RubStrength * 255).roundToInt(), 0, 0, 0),
                android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
    }
    val disallow = remember { RequestDisallowInterceptTouchEvent() }

    LaunchedEffect(holdAnchor, pointer) {
        if (holdAnchor == null || pointer == -1) return@LaunchedEffect
        delay(420)
        if (!erasing && pointer != -1 && shapePreview == null) {
            shapePreview = quickShape(active.toList(), paperDensity / width)
        }
    }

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
        val point = InkPoint(x / width, y / width, time, nextPressure)
        active.add(point)
        if (!erasing && !terminal) {
            val position = Offset(point.x, point.y)
            val anchor = holdAnchor
            if (anchor == null || (position - anchor).getDistance() > 2.2f * paperDensity / width) {
                holdAnchor = position
            }
        }
        if (erasing && rub.add(Offset(point.x, point.y), rubStep)) rubVersion++
    }

    Canvas(
        modifier.clip(shape).background(paperType.color)
            .paperGuides(paperType, spacing)
            .border(1.dp, PaperBorderColor, shape)
            .onSizeChanged {
                val newWidth = it.width.coerceAtLeast(1)
                if (width != newWidth) {
                    active.clear()
                    shapePreview = null
                    holdAnchor = null
                    rub.clear()
                    if (erasing) onRubEnd()
                    pointer = -1
                    width = newWidth
                }
            }
            .semantics { contentDescription = source?.title ?: "Área de escrita à mão" }
            .pointerInteropFilter(disallow) { event ->
                val index = event.actionIndex
                if (event.actionMasked == MotionEvent.ACTION_DOWN &&
                    (!enabled || !event.isPen(index))
                ) return@pointerInteropFilter false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        if (pointer == -1 && event.isPen(index)) {
                            onActivate()
                            active.clear()
                            shapePreview = null
                            holdAnchor = null
                            rub.clear()
                            erasing = eraserSelected || event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
                            pointer = event.getPointerId(index)
                            append(event, index)
                            if (erasing) {
                                val start = active.first()
                                rubAudioInput.begin(start.x * width / paperDensity,
                                    start.y * width / paperDensity, start.time)
                            }
                            disallow(true)
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val current = event.findPointerIndex(pointer)
                        if (current >= 0 && shapePreview == null) {
                            repeat(event.historySize) { append(event, current, it) }
                            append(event, current)
                            if (erasing) {
                                val point = active.last()
                                rubAudioInput.move(point.x * width / paperDensity,
                                    point.y * width / paperDensity, point.time)?.let {
                                    onRubMotion(it.dx, it.dy, it.elapsedMs)
                                }
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                        if (event.getPointerId(index) == pointer) {
                            if (enabled && event.flags and MotionEvent.FLAG_CANCELED == 0) {
                                append(event, index, terminal = true)
                                val points = active.toList()
                                if (erasing) {
                                    if (rub.stamps.isNotEmpty()) onErase(rub.stamps.toList(), eraserRadius / width, paperDensity / width)
                                } else {
                                    val geometry = shapePreview
                                    onStroke(PenStroke(geometry ?: points, weight, kind, inkColor,
                                        smoothing = if (geometry == null) 1f else 0f, intensity = highlighterIntensity,
                                        markedAt = if (kind == BrushKind.HIGHLIGHTER) System.currentTimeMillis() else 0L))
                                }
                            }
                            active.clear()
                            rub.clear()
                            if (erasing) onRubEnd()
                            pointer = -1
                            disallow(false)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        active.clear()
                        shapePreview = null
                        holdAnchor = null
                        rub.clear()
                        if (erasing) onRubEnd()
                        pointer = -1
                        disallow(false)
                        true
                    }
                    else -> true
                }
            }
    ) {
        val pixelSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { canvas ->
            sourceLayer.draw(canvas.nativeCanvas, placements, backgrounds, size.width, size.height,
                decorate = showStickers, settle = stickerProgress.value)
        }
        val image = cache.update(regularStrokes, pixelSize, density)
        val marked = highlights.update(markerStrokes, pixelSize, density)
        val geometry = shapePreview
        val drawing = geometry ?: active
        val activeHighlight = !erasing && kind == BrushKind.HIGHLIGHTER && drawing.isNotEmpty()
        val eraserPoint = if (erasing) active.lastOrNull() else null
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val rubbing = eraserPoint != null && rubVersion > 0 && rub.stamps.isNotEmpty()
            val inkLayer = if (rubbing) native.saveLayer(0f, 0f, size.width, size.height, null) else -1
            val markerLayer = if (activeHighlight) native.saveLayer(0f, 0f, size.width, size.height, null) else -1
            marked?.let { drawImage(it, dstSize = pixelSize, filterQuality = FilterQuality.High) }
            if (activeHighlight) {
                brush.draw(native, drawing, size.width, density, weight, kind, inkColor,
                    smoothing = if (geometry == null) 1f else 0f, intensity = highlighterIntensity)
                native.restoreToCount(markerLayer)
            }
            image?.let { drawImage(it, dstSize = pixelSize, filterQuality = FilterQuality.High) }
            if (rubbing) {
                for (stamp in rub.stamps) {
                    native.save()
                    native.translate(stamp.x * size.width, stamp.y * size.width)
                    native.drawCircle(0f, 0f, eraserRadius, rubPaint)
                    native.restore()
                }
                native.restoreToCount(inkLayer)
            } else if (eraserPoint == null && !activeHighlight) {
                brush.draw(native, drawing, size.width, density, weight, kind, inkColor,
                    smoothing = if (geometry == null) 1f else 0f)
            }
        }
        if (eraserPoint != null) {
            drawCircle(InkBlack, eraserRadius, Offset(eraserPoint.x * size.width, eraserPoint.y * size.width),
                style = Stroke(1.dp.toPx()))
        }
        if (focusedHighlight != null && glow.value > 0f) {
            drawRect(Color.Black.copy(alpha = 0.19f * glow.value))
            drawIntoCanvas { canvas ->
                brush.drawHighlightGlow(canvas.nativeCanvas, focusedHighlight.strokes,
                    size.width, size.height, density, glow.value)
            }
        }
    }
}

private fun MotionEvent.isPen(index: Int): Boolean =
    getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS || getToolType(index) == MotionEvent.TOOL_TYPE_ERASER

internal class InkBrush {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        color = InkBlack.toArgb()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val graphite by lazy {
        val tileSize = 32
        val tile = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
        val random = kotlin.random.Random(343)
        val pixels = IntArray(tileSize * tileSize) {
            android.graphics.Color.argb(random.nextInt(172, 238), 56, 53, 49)
        }
        tile.setPixels(pixels, 0, tileSize, 0, 0, tileSize, tileSize)
        BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private var graphiteColor: Int? = null
    private var graphiteFilter: PorterDuffColorFilter? = null
    private val replaceColor = PorterDuffXfermode(PorterDuff.Mode.SRC)
    fun drawHighlightGlow(canvas: NativeCanvas, strokes: List<PenStroke>, width: Float, height: Float,
                          density: Float, pulse: Float) {
        val aura = canvas.saveLayer(0f, 0f, width, height, null)
        for (band in 6 downTo 1) {
            val alpha = (0.015f + (6 - band) * 0.033f) * pulse
            for (stroke in strokes) {
                draw(canvas, stroke.points, width, density, stroke.weight + band * 1.9f, stroke.kind,
                    0xFFFFC944.toInt(), intensity = alpha)
            }
        }
        for (stroke in strokes) {
            val inner = androidx.compose.ui.graphics.lerp(Color(stroke.color), Color(0xFFFFF199), 0.54f)
            draw(canvas, stroke.points, width, density, stroke.weight, stroke.kind,
                inner.toArgb(), intensity = 0.68f * pulse)
        }
        canvas.restoreToCount(aura)
    }

    fun draw(target: NativeCanvas, points: List<InkPoint>, scale: Float, density: Float,
             weight: Float, kind: BrushKind, color: Int, opacity: Float = 1f, smoothing: Float = 1f, intensity: Float = 0.37f) {
        if (points.isEmpty()) return
        val baseWidth = weight * density
        val first = sample(points, 0, scale, density, smoothing)
        val flat = kind == BrushKind.HIGHLIGHTER
        paint.color = color
        paint.xfermode = if (flat) replaceColor else null
        paint.maskFilter = if (opacity < 1f) BlurMaskFilter(0.8f * density, BlurMaskFilter.Blur.NORMAL) else null
        val pencil = kind == BrushKind.PENCIL
        paint.shader = if (pencil) graphite else null
        if (pencil && graphiteColor != color) {
            graphiteColor = color
            graphiteFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        paint.colorFilter = if (pencil) graphiteFilter else null
        paint.strokeCap = if (flat) Paint.Cap.SQUARE else Paint.Cap.ROUND
        val flatAlpha = (255f * intensity * opacity).roundToInt()
        paint.alpha = if (flat) flatAlpha else (alpha(kind, first.pressure) * opacity).roundToInt()
        val radius = kind.diameter(baseWidth, first.pressure) / 2f
        paint.style = Paint.Style.FILL
        if (flat) {
            val last = points.last()
            if (points.all { it.x == last.x && it.y == last.y }) {
                target.drawRect(first.x - radius, first.y - radius, first.x + radius, first.y + radius, paint)
                return
            }
        } else {
            target.drawCircle(first.x, first.y, radius, paint)
        }
        if (points.size == 1) return

        paint.style = Paint.Style.STROKE
        var previous = first
        var current = sample(points, 1, scale, density, smoothing)
        var start = Offset(first.x, first.y)
        path.rewind()
        path.moveTo(start.x, start.y)
        for (index in 1 until points.lastIndex) {
            val next = sample(points, index + 1, scale, density, smoothing)
            val before = join(current, previous, 3f * density * smoothing)
            val after = join(current, next, 3f * density * smoothing)

            if (!flat) {
                path.rewind()
                path.moveTo(start.x, start.y)
            }
            path.lineTo(before.x, before.y)
            path.quadTo(current.x, current.y, after.x, after.y)
            if (!flat) {
                val pressure = (previous.pressure + 2f * current.pressure + next.pressure) / 4f
                paint.strokeWidth = kind.diameter(baseWidth, pressure)
                paint.alpha = (alpha(kind, pressure) * opacity).roundToInt()
                target.drawPath(path, paint)
            }
            start = after
            previous = current
            current = next
        }
        val pressure = (previous.pressure + current.pressure) / 2f
        paint.strokeWidth = kind.diameter(baseWidth, pressure)
        paint.alpha = if (flat) flatAlpha else (alpha(kind, pressure) * opacity).roundToInt()
        if (flat) {
            path.lineTo(current.x, current.y)
            target.drawPath(path, paint)
        } else {
            target.drawLine(start.x, start.y, current.x, current.y, paint)
        }
    }

    private fun alpha(kind: BrushKind, pressure: Float): Int = when (kind) {
        BrushKind.PENCIL -> (115f + 140f * pressure).roundToInt()
        BrushKind.PEN -> 255
        BrushKind.HIGHLIGHTER -> 94
    }

    private fun sample(points: List<InkPoint>, index: Int, scale: Float, density: Float, smoothing: Float): BrushPoint {
        val raw = points[index]
        val x = raw.x * scale
        val y = raw.y * scale
        if (index == 0 || index == points.lastIndex) return BrushPoint(x, y, raw.pressure)
        val before = points[index - 1]
        val after = points[index + 1]
        val dx = ((before.x + after.x) * scale - 2f * x) * (0.22f * smoothing)
        val dy = ((before.y + after.y) * scale - 2f * y) * (0.22f * smoothing)
        val distance = sqrt(dx * dx + dy * dy)
        // Keep corners, accents and stroke endings close to the recorded handwriting.
        val maximum = 1.25f * density * smoothing
        val fraction = if (distance > maximum) maximum / distance else 1f
        return BrushPoint(x + dx * fraction, y + dy * fraction,
            (before.pressure + 2f * raw.pressure + after.pressure) / 4f)
    }

    private fun join(from: BrushPoint, to: BrushPoint, radius: Float): Offset {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val distance = sqrt(dx * dx + dy * dy)
        val fraction = if (distance > 2f * radius) radius / distance else 0.5f
        return Offset(from.x + dx * fraction, from.y + dy * fraction)
    }

    private data class BrushPoint(val x: Float, val y: Float, val pressure: Float)
}

private class InkCache(private val brush: InkBrush) {
    private var pixelSize = IntSize.Zero
    private var density = 0f
    private var previous: List<PenStroke> = emptyList()
    private var bitmap: Bitmap? = null
    private var image: ImageBitmap? = null
    private var canvas: NativeCanvas? = null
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
            val scale = minOf(1.5f, 2200f / maxOf(size.width, size.height))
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
                val stroke = strokes[index]
                brush.drawStroke(target, stroke, size.width.toFloat(), density)
            }
            previous = strokes
        }
        return image
    }
}
internal fun InkBrush.drawStroke(target: NativeCanvas, stroke: PenStroke, width: Float, density: Float) {
    draw(target, stroke.points, width, density, stroke.weight, stroke.kind, stroke.color,
        stroke.opacity, stroke.smoothing, stroke.intensity)
}

internal fun Modifier.paperGuides(
    type: PaperType, spacingFactor: Float, referenceWidth: Dp = Dp.Unspecified
): Modifier {
    if (type == PaperType.BLANK) return this
    return drawWithCache {
        val guideWidth = if (referenceWidth == Dp.Unspecified) size.width else referenceWidth.toPx()
        val guides = paperGuidePath(type, spacingFactor, size.width, size.height, guideWidth, density)
        val paint = paperGuidePaint(type)
        onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawPath(guides, paint) } }
    }
}

internal fun paperGuidePaint(type: PaperType) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = if (type != PaperType.DOTTED) 0xFFE8E3D7.toInt() else 0xFFBDB5A4.toInt()
}

internal fun paperGuidePath(
    type: PaperType, factor: Float, width: Float, height: Float, referenceWidth: Float, density: Float
): Path {
    val path = Path()
    if (type == PaperType.BLANK || width <= 0f || referenceWidth <= 0f) return path
    if (type == PaperType.LINED) {
        val spacing = referenceWidth / 14f * factor
        val margin = (13f * density).coerceAtMost(width / 2f)
        for (row in 1..(height / spacing).toInt()) {
            val y = row * spacing
            path.addRect(margin, y, width - margin, y + density, Path.Direction.CW)
        }
    } else if (type == PaperType.GRID) {
        val spacing = referenceWidth / 21f * factor
        val line = 0.8f * density
        for (row in 1..(height / spacing).toInt()) {
            val y = row * spacing
            path.addRect(0f, y, width, y + line, Path.Direction.CW)
        }
        for (column in 1..(width / spacing).toInt()) {
            val x = column * spacing
            path.addRect(x, 0f, x + line, height, Path.Direction.CW)
        }
    } else {
        val spacing = referenceWidth / 21f * factor
        val radius = 0.8f * density
        val columns = ((width / spacing).toInt() - 1).coerceAtLeast(1)
        val left = (width - (columns - 1) * spacing) / 2f
        for (row in 1..(height / spacing).toInt()) {
            for (column in 0 until columns) {
                val x = left + column * spacing
                val y = row * spacing
                path.addCircle(x, y, radius, Path.Direction.CW)
            }
        }
    }
    return path
}