package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal class PageCurlTouch {
    var startY by mutableFloatStateOf(0.5f)
    var dragY by mutableFloatStateOf(0f)
}

internal fun Modifier.observeCurlTouch(touch: PageCurlTouch): Modifier = pointerInput(touch) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.type != PointerType.Touch || size.height == 0) return@awaitEachGesture
        touch.startY = (down.position.y / size.height).coerceIn(0f, 1f)
        touch.dragY = 0f
        do {
            val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            touch.dragY = ((finger.position.y - down.position.y) / size.height).coerceIn(-0.35f, 0.35f)
        } while (finger.pressed)
    }
}

internal fun editorPageCount(savedPages: Int, perSpread: Int): Int {
    val withSparePages = savedPages + 2
    return ((withSparePages + perSpread - 1) / perSpread) * perSpread
}

internal data class ScriptedCurl(
    val from: Int, val to: Int, val pages: Map<Int, Bitmap>, val progress: State<Float>,
    val route: List<Int> = listOf(from, to)
)

internal suspend fun renderCurlPages(
    context: android.content.Context, note: Note, indices: List<Int>, viewport: IntSize, density: Float,
    perSpread: Int
): Map<Int, Bitmap> = withContext(Dispatchers.Default) {
    val brush = InkBrush()
    val sheetWidth = viewport.width.toFloat() / perSpread
    val aspect = sheetWidth / viewport.height
    val downscale = minOf(1f, 1450f / maxOf(viewport.width, viewport.height))
    val textureWidth = (viewport.width * downscale).toInt().coerceAtLeast(perSpread)
    val textureHeight = (viewport.height * downscale).toInt().coerceAtLeast(1)
    val textureSize = maxOf(textureWidth / perSpread, textureHeight)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    buildMap {
        for (spread in indices) {
            ensureActive()
            runCatching {
                if (perSpread == 1) {
                    renderNotePage(context, note, spread, brush, sheetWidth, previewPixels = textureSize,
                        pageAspectOverride = aspect, densityOverride = density)
                } else {
                    Bitmap.createBitmap(textureWidth, textureHeight, Bitmap.Config.ARGB_8888).also { combined ->
                        val canvas = android.graphics.Canvas(combined)
                        for (slot in 0 until perSpread) {
                            val index = spread * perSpread + slot
                            val image = renderNotePage(context, note, index, brush, sheetWidth,
                                previewPixels = textureSize, pageAspectOverride = aspect, densityOverride = density)
                            val left = slot * textureWidth.toFloat() / perSpread
                            val right = (slot + 1) * textureWidth.toFloat() / perSpread
                            canvas.drawBitmap(image, null, RectF(left, 0f, right, textureHeight.toFloat()), paint)
                            image.recycle()
                        }
                    }
                }
            }.getOrNull()?.let { put(spread, it) }
        }
    }
}

private data class CurlSheet(val strokes: List<PenStroke>, val source: PageSource?, val paper: PagePaper)

private data class CurlTextureKey(val sheets: List<CurlSheet>, val viewport: IntSize, val density: Float,
                                 val showStickers: Boolean)

private data class CachedCurlPage(val key: CurlTextureKey, val texture: Bitmap)

@Composable
internal fun PageCurlOverlay(
    note: Note, pager: PagerState, viewport: IntSize, density: Float, touch: PageCurlTouch,
    scripted: ScriptedCurl?, perSpread: Int, showStickers: Boolean, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val current = pager.settledPage
    val keys = remember(current, note.pages, note.sources, note.pagePapers, note.paperType, note.paperSpacing, viewport, density, perSpread, showStickers) {
        if (viewport.width < 1 || viewport.height < 1) emptyMap()
        else ((current - 1).coerceAtLeast(0)..(current + 1).coerceAtMost(pager.pageCount - 1)).associateWith { spread ->
            val sheets = List(perSpread) { slot ->
                val index = spread * perSpread + slot
                CurlSheet(note.pages.getOrNull(index).orEmpty(), note.sources[index], note.paperFor(index))
            }
            CurlTextureKey(sheets, viewport, density, showStickers)
        }
    }
    val textures by produceState<Map<Int, CachedCurlPage>>(emptyMap(), keys) {
        val retained = value.filter { (index, entry) -> entry.key == keys[index] }
        val missing = keys.keys - retained.keys
        if (missing.isEmpty()) {
            value = retained
        } else {
            if (value.isNotEmpty() && missing.size == 1 && current in missing) delay(140)
            val drawn = renderCurlPages(context, note, missing.toList(), viewport, density, perSpread)
                .mapValues { (index, bitmap) -> CachedCurlPage(keys.getValue(index), bitmap) }
            value = retained + drawn
        }
    }
    val fold = remember { PageFold() }
    val backdrop = note.coverColor
    Canvas(modifier) {
        val from: Int
        val to: Int
        val progress: Float
        if (scripted != null) {
            val segments = scripted.route.lastIndex
            val position = scripted.progress.value * segments
            val step = position.toInt().coerceIn(0, segments - 1)
            from = scripted.route[step]
            to = scripted.route[step + 1]
            progress = position - step
        } else {
            from = pager.settledPage
            val displacement = pager.currentPage - from + pager.currentPageOffsetFraction
            to = from + if (displacement < 0) -1 else 1
            progress = abs(displacement).coerceIn(0f, 1f)
        }
        if (progress <= 0.004f && scripted == null) return@Canvas
        val front = (scripted?.pages?.get(from) ?: textures[from]?.takeIf { it.key == keys[from] }?.texture)
            ?: return@Canvas
        val next = (scripted?.pages?.get(to) ?: textures[to]?.takeIf { it.key == keys[to] }?.texture)
            ?: return@Canvas
        drawContext.canvas.nativeCanvas.let { native ->
            fold.draw(native, front, next, size.width, size.height, progress,
                forward = from < to, anchor = if (scripted == null) touch.startY else 0.7f,
                drag = if (scripted == null) touch.dragY else -0.045f, spread = perSpread == 2, backdrop = backdrop, cornerRadius = PaperCornerRadius.toPx(),
                borderWidth = 1.dp.toPx(), bindingWidth = if (perSpread == 2) 14.dp.toPx() else 0f)
        }
    }
}

internal data class FoldAxis(val middle: Offset, val normal: Offset) {
    fun distance(point: Offset): Float =
        (point.x - middle.x) * normal.x + (point.y - middle.y) * normal.y

    fun reflect(point: Offset): Offset = point - normal * (2f * distance(point))

    fun clip(polygon: List<Offset>, moving: Boolean): List<Offset> = buildList {
        for (index in polygon.indices) {
            val previous = polygon[(index + polygon.size - 1) % polygon.size]
            val current = polygon[index]
            val a = distance(previous)
            val b = distance(current)
            val wasInside = if (moving) a >= 0f else a <= 0f
            val isInside = if (moving) b >= 0f else b <= 0f
            if (wasInside != isInside) add(previous + (current - previous) * (a / (a - b)))
            if (isInside) add(current)
        }
    }
}

private val paperFibers = kotlin.random.Random(84).let { random ->
    List(460) { Offset(random.nextFloat(), random.nextFloat()) }
}

private class PageFold {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = RectF()
    private val crop = android.graphics.Path()
    private val outlines = android.graphics.Path()
    private val flapOutline = android.graphics.Path()
    private val flapMask = android.graphics.Path()
    private val edgeMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PaperBorderColor.toArgb()
        style = Paint.Style.STROKE
    }
    private val reverse = Matrix()
    private var binding: LinearGradient? = null
    private val source = FloatArray(8)
    private val destination = FloatArray(8)

    fun draw(
        canvas: android.graphics.Canvas, front: Bitmap, next: Bitmap, width: Float, height: Float,
        progress: Float, forward: Boolean, anchor: Float, drag: Float, spread: Boolean, backdrop: Int, cornerRadius: Float, borderWidth: Float, bindingWidth: Float
    ) {
        val frame = canvas.save()
        try {
            face.set(0f, 0f, width, height)
            canvas.clipRect(face)
            canvas.drawColor(backdrop)
            val sheetWidth = if (spread) width / 2f else width
            binding = if (bindingWidth > 0f) LinearGradient(
                sheetWidth - bindingWidth / 2, 0f, sheetWidth + bindingWidth / 2, 0f,
                intArrayOf(0x00000000, 0x2E000000, 0x00000000), null, Shader.TileMode.CLAMP)
                else null
            val radius = cornerRadius.coerceAtMost(minOf(sheetWidth, height) / 2f)
            outlines.rewind()
            outlines.addRoundRect(0f, 0f, sheetWidth, height, radius, radius, android.graphics.Path.Direction.CW)
            if (spread) outlines.addRoundRect(sheetWidth, 0f, width, height, radius, radius,
                android.graphics.Path.Direction.CW)
            rim.strokeWidth = borderWidth * 2
            if (progress <= 0.001f || progress >= 0.999f) {
                drawBook(canvas, if (progress < 0.5f) front else next)
                return
            }

            // In portrait, returning unfolds the previous sheet over the current one.
            val returning = !spread && !forward
            val moving = if (returning) next else front
            val revealed = if (returning) front else next
            val curveProgress = if (returning) 1f - progress else progress
            val direction = if (forward || returning) 1f else -1f
            fun project(point: Offset) = if (direction > 0) point else Offset(width - point.x, point.y)
            val spine = if (spread) width / 2f else 0f
            val strength = kotlin.math.sin(Math.PI * curveProgress).toFloat()
            val fromBottom = if (anchor in 0.38f..0.62f) forward else anchor > 0.5f
            val edgeY = if (fromBottom) height else 0f
            val corner = Offset(width, edgeY)
            val lift = (if (fromBottom) -1f else 1f) * (0.22f + 0.08f * strength)
            val pulledCorner = Offset(
                width - 2f * (width - spine) * curveProgress,
                edgeY + height * strength * (lift + drag * 0.66f)
            )
            val directionToCorner = corner - pulledCorner
            val axis = FoldAxis((corner + pulledCorner) * 0.5f,
                directionToCorner / directionToCorner.getDistance().coerceAtLeast(0.001f))
            val book = listOf(Offset(0f, 0f), Offset(width, 0f), Offset(width, height), Offset(0f, height))
            val sheet = listOf(Offset(spine, 0f), Offset(width, 0f), Offset(width, height), Offset(spine, height))
            val loose = axis.clip(sheet, moving = true)
            val extent = loose.maxOfOrNull(axis::distance) ?: 0f

            drawBook(canvas, revealed)
            if (spread) {
                val stationary = canvas.save()
                val middle = width / 2f
                if (forward) canvas.clipRect(0f, 0f, middle, height)
                else canvas.clipRect(middle, 0f, width, height)
                drawBook(canvas, moving)
                canvas.restoreToCount(stationary)
            }
            val fixedLayer = canvas.save()
            makePath(axis.clip(if (spread) sheet else book, moving = false).map(::project))
            canvas.clipPath(crop)
            drawBook(canvas, moving)
            canvas.restoreToCount(fixedLayer)
            if (loose.size < 3 || extent < 0.5f) return

            val shadowLayer = canvas.save()
            makePath(loose.map(::project))
            canvas.clipPath(crop)
            canvas.clipPath(outlines)
            val seam = project(axis.middle)
            val shadowEnd = project(axis.middle + axis.normal * (width * (0.025f + 0.13f * strength)))
            shade.shader = LinearGradient(seam.x, seam.y, shadowEnd.x, shadowEnd.y,
                android.graphics.Color.argb((117 * strength).toInt(), 27, 18, 9),
                android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(face, shade)
            shade.shader = null
            canvas.restoreToCount(shadowLayer)

            val reflected = loose.map { project(axis.reflect(it)) }
            makePath(reflected)
            val verso = if (spread) revealed else moving
            val sideStart = if (spread && direction < 0) verso.width / 2f else 0f
            val sideEnd = if (spread && direction > 0) verso.width / 2f else verso.width.toFloat()
            setCorners(source, Offset(sideStart, 0f), Offset(sideEnd, 0f),
                Offset(sideEnd, verso.height.toFloat()), Offset(sideStart, verso.height.toFloat()))
            val reflectedSheet = sheet.map { project(axis.reflect(it)) }
            if (spread && direction > 0f) {
                setCorners(destination, reflectedSheet[1], reflectedSheet[0], reflectedSheet[3], reflectedSheet[2])
            } else {
                setCorners(destination, reflectedSheet[0], reflectedSheet[1], reflectedSheet[2], reflectedSheet[3])
            }
            if (!reverse.setPolyToPoly(source, 0, destination, 0, 4)) {
                return
            }
            flapOutline.rewind()
            flapOutline.addRoundRect(sideStart, 0f, sideEnd, verso.height.toFloat(),
                radius * (sideEnd - sideStart) / sheetWidth, radius * verso.height / height,
                android.graphics.Path.Direction.CW)
            flapOutline.transform(reverse)
            if (!flapMask.op(crop, flapOutline, android.graphics.Path.Op.INTERSECT)) return
            val flap = canvas.saveLayer(face, null)
            canvas.drawColor(0xFFF4F0E7.toInt())
            canvas.drawBitmap(verso, reverse, paint)
            canvas.drawPath(flapOutline, rim)

            val glossEnd = project(axis.middle - axis.normal * extent)
            fun tone(alpha: Int, color: Int) = (alpha * strength).toInt().shl(24) or color
            shade.shader = LinearGradient(seam.x, seam.y, glossEnd.x, glossEnd.y,
                intArrayOf(tone(104, 0x281B11), tone(34, 0x281B11), tone(161, 0xFFFFFF),
                    tone(30, 0xFFFFFF), tone(14, 0x281B11), tone(54, 0x281B11)),
                floatArrayOf(0f, 0.13f, 0.25f, 0.37f, 0.71f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(face, shade)
            shade.shader = LinearGradient(0f, 0f, width, height,
                intArrayOf(0x226A4922, 0x05B69862, 0x226A4922), null, Shader.TileMode.CLAMP)
            canvas.drawRect(face, shade)
            shade.shader = null
            shade.color = 0x22724D27
            for (fiber in paperFibers) {
                val x = fiber.x * width
                val y = fiber.y * height
                canvas.drawLine(x, y, x + borderWidth * 1.4f, y + borderWidth * 0.35f, shade)
            }
            shade.color = android.graphics.Color.BLACK
            val mask = canvas.saveLayer(face, edgeMask)
            canvas.drawPath(flapMask, paint)
            canvas.restoreToCount(mask)
            canvas.restoreToCount(flap)
        } finally {
            canvas.restoreToCount(frame)
        }
    }

    private fun drawBook(canvas: android.graphics.Canvas, bitmap: Bitmap) {
        val layer = canvas.save()
        canvas.clipPath(outlines)
        canvas.drawBitmap(bitmap, null, face, paint)
        binding?.let {
            shade.shader = it
            canvas.drawRect(face, shade)
            shade.shader = null
        }
        canvas.drawPath(outlines, rim)
        canvas.restoreToCount(layer)
    }

    private fun makePath(points: List<Offset>) {
        crop.rewind()
        if (points.isEmpty()) return
        crop.moveTo(points.first().x, points.first().y)
        for (index in 1 until points.size) crop.lineTo(points[index].x, points[index].y)
        crop.close()
    }

    private fun setCorners(target: FloatArray, a: Offset, b: Offset, c: Offset, d: Offset) {
        target[0] = a.x
        target[1] = a.y
        target[2] = b.x
        target[3] = b.y
        target[4] = c.x
        target[5] = c.y
        target[6] = d.x
        target[7] = d.y
    }
}

@Composable
internal fun PageNavigationDialog(
    current: Int, count: Int, onApply: (Int) -> Unit, onDismiss: () -> Unit
) {
    var destination by remember { mutableStateOf((current + 1).toString()) }
    val page = destination.toIntOrNull()?.takeIf { it in 1..count }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ir para a página") },
        text = {
            androidx.compose.foundation.layout.Column {
                Text("Página atual: ${current + 1} de $count", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(destination, { destination = it }, Modifier.fillMaxWidth(),
                    label = { Text("Página de destino") }, supportingText = { Text("De 1 a $count") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = destination.isNotBlank() && page == null)
            }
        },
        confirmButton = {
            TextButton(enabled = page != null, onClick = { page?.let { onApply(it - 1) } }) { Text("Ir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}