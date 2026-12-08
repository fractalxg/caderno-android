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

internal fun spreadCount(pages: Int, perSpread: Int): Int = (pages + perSpread - 1) / perSpread

internal data class ScriptedCurl(
    val from: Int, val to: Int, val pages: Map<Int, Bitmap>, val progress: State<Float>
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
                            if (index > note.pages.size) continue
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

private data class CurlTextureKey(val sheets: List<CurlSheet?>, val viewport: IntSize, val density: Float)

private data class CachedCurlPage(val key: CurlTextureKey, val texture: Bitmap)

@Composable
internal fun PageCurlOverlay(
    note: Note, pager: PagerState, viewport: IntSize, density: Float, touch: PageCurlTouch,
    scripted: ScriptedCurl?, perSpread: Int, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val current = pager.settledPage
    val keys = remember(current, note.pages, note.sources, note.pagePapers, note.paperType, note.paperSpacing, viewport, density, perSpread) {
        if (viewport.width < 1 || viewport.height < 1) emptyMap()
        else ((current - 1).coerceAtLeast(0)..(current + 1).coerceAtMost(pager.pageCount - 1)).associateWith { spread ->
            val sheets = List(perSpread) { slot ->
                val index = spread * perSpread + slot
                if (index > note.pages.size) null
                else CurlSheet(note.pages.getOrNull(index).orEmpty(), note.sources[index], note.paperFor(index))
            }
            CurlTextureKey(sheets, viewport, density)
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
    val backdrop = MaterialTheme.colorScheme.background.toArgb()
    Canvas(modifier) {
        val from: Int
        val to: Int
        val progress: Float
        if (scripted != null) {
            from = scripted.from
            to = scripted.to
            progress = scripted.progress.value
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
                drag = if (scripted == null) touch.dragY else -0.045f, spread = perSpread == 2, backdrop = backdrop)
        }
    }
}

/** Front and back are distinct clipped surfaces, so folds cannot overlap their own texture. */
private class PageFold {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = RectF()
    private val crop = android.graphics.Path()
    private val reverse = Matrix()
    private val source = FloatArray(8)
    private val destination = FloatArray(8)

    fun draw(
        canvas: android.graphics.Canvas, front: Bitmap, next: Bitmap, width: Float, height: Float,
        progress: Float, forward: Boolean, anchor: Float, drag: Float, spread: Boolean, backdrop: Int
    ) {
        val frame = canvas.save()
        face.set(0f, 0f, width, height)
        val cornerRadius = minOf(width, height) * 0.021f
        crop.rewind()
        crop.addRoundRect(face, cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
        canvas.clipPath(crop)
        canvas.drawColor(backdrop)
        canvas.drawBitmap(next, null, face, paint)
        if (progress >= 0.999f) {
            canvas.restoreToCount(frame)
            return
        }

        // Work from the spine/left edge toward the free edge, then mirror geometry for a backward turn.
        val direction = if (forward) 1f else -1f
        fun x(value: Float) = if (forward) value else width - value
        val envelope = kotlin.math.sin(Math.PI * progress).toFloat()
        val spine = if (spread) width / 2f else 0f
        val hinge = width - (width - spine) * progress
        val tilt = ((0.5f - anchor) * 0.17f - drag * 0.34f) * envelope * (width - spine)
        val top = (hinge - tilt * anchor).coerceIn(spine, width)
        val bottom = (hinge + tilt * (1f - anchor)).coerceIn(spine, width)
        val dx = bottom - top

        fun reflect(edgeY: Float): Offset {
            val projection = ((width - top) * dx + edgeY * height) / (dx * dx + height * height)
            return Offset(x(2 * (top + projection * dx) - width), 2 * projection * height - edgeY)
        }

        val freeTop = reflect(0f)
        val freeBottom = reflect(height)
        crop.rewind()
        crop.moveTo(x(0f), 0f)
        crop.lineTo(x(top), 0f)
        crop.lineTo(x(bottom), height)
        crop.lineTo(x(0f), height)
        crop.close()
        val frontLayer = canvas.save()
        canvas.clipPath(crop)
        canvas.drawBitmap(front, null, face, paint)
        canvas.restoreToCount(frontLayer)

        val crease = x((top + bottom) / 2f)
        val shadowWidth = maxOf(1f, width * 0.11f * envelope)
        shade.shader = LinearGradient(crease, 0f, crease + direction * shadowWidth, 0f,
            android.graphics.Color.argb((105 * envelope).toInt(), 0, 0, 0),
            android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(minOf(crease, crease + direction * shadowWidth), 0f,
            maxOf(crease, crease + direction * shadowWidth), height, shade)
        shade.shader = null

        crop.rewind()
        crop.moveTo(x(top), 0f)
        crop.lineTo(x(bottom), height)
        crop.lineTo(freeBottom.x, freeBottom.y)
        crop.lineTo(freeTop.x, freeTop.y)
        crop.close()
        val flap = canvas.save()
        canvas.clipPath(crop)
        canvas.drawColor(0xFFF2EEE2.toInt())
        if (spread) {
            // The back of the moving sheet is the new page across the spine.
            val half = next.width / 2f
            val start = if (forward) 0f else half
            val end = start + half
            setCorners(source, Offset(start, 0f), Offset(end, 0f),
                Offset(end, next.height.toFloat()), Offset(start, next.height.toFloat()))
            val creaseTop = Offset(x(top), 0f)
            val creaseBottom = Offset(x(bottom), height)
            if (forward) setCorners(destination, freeTop, creaseTop, creaseBottom, freeBottom)
            else setCorners(destination, creaseTop, freeTop, freeBottom, creaseBottom)
            if (reverse.setPolyToPoly(source, 0, destination, 0, 4)) {
                canvas.drawBitmap(next, reverse, paint)
            }
        }
        val freeX = (freeTop.x + freeBottom.x) / 2f
        if (abs(crease - freeX) > 1f) {
            shade.shader = LinearGradient(freeX, 0f, crease, 0f,
                intArrayOf(0x0A000000, 0x00261B0D, android.graphics.Color.argb((130 * envelope).toInt(), 34, 24, 14)),
                floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width, height, shade)
            shade.shader = null
        }
        canvas.restoreToCount(flap)
        canvas.restoreToCount(frame)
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
            OutlinedTextField(destination, { destination = it }, Modifier.fillMaxWidth(),
                label = { Text("Número da página") }, supportingText = { Text("De 1 a $count") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = destination.isNotBlank() && page == null)
        },
        confirmButton = {
            TextButton(enabled = page != null, onClick = { page?.let { onApply(it - 1) } }) { Text("Ir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
