package io.github.fractalxg.caderno

import android.graphics.Bitmap
import android.graphics.LinearGradient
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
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

/** Large jumps use a bounded number of evenly spaced turns, while short jumps show every sheet. */
internal fun pageTurnRoute(from: Int, to: Int): List<Int> {
    val distance = abs(to - from)
    if (distance == 0) return listOf(from)
    val stages = minOf(distance, 6)
    return (0..stages).map { stage ->
        from + ((to - from).toDouble() * stage / stages).roundToInt()
    }
}

internal data class ScriptedCurl(
    val route: List<Int>, val pages: Map<Int, Bitmap>, val progress: State<Float>, val distance: Int
)

internal suspend fun renderCurlPages(
    context: android.content.Context, note: Note, indices: List<Int>, viewport: IntSize, density: Float
): Map<Int, Bitmap> = withContext(Dispatchers.Default) {
    val brush = InkBrush()
    val width = viewport.width.toFloat()
    val aspect = width / viewport.height
    val textureSize = minOf(1200, maxOf(viewport.width, viewport.height))
    buildMap {
        for (index in indices) {
            ensureActive()
            runCatching {
                renderNotePage(context, note, index, brush, width, previewPixels = textureSize,
                    pageAspectOverride = aspect, densityOverride = density)
            }.getOrNull()?.let { put(index, it) }
        }
    }
}

private data class CurlTextureKey(
    val strokes: List<PenStroke>, val source: PageSource?, val paper: PagePaper,
    val viewport: IntSize, val density: Float
)

private data class CachedCurlPage(val key: CurlTextureKey, val texture: Bitmap)

@Composable
internal fun PageCurlOverlay(
    note: Note, pager: PagerState, viewport: IntSize, density: Float, touch: PageCurlTouch,
    scripted: ScriptedCurl?, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val current = pager.settledPage
    val keys = remember(current, note.pages, note.sources, note.pagePapers, note.paperType, note.paperSpacing, viewport, density) {
        if (viewport.width < 1 || viewport.height < 1) emptyMap()
        else ((current - 1).coerceAtLeast(0)..(current + 1).coerceAtMost(note.pages.size)).associateWith { index ->
            CurlTextureKey(note.pages.getOrNull(index).orEmpty(), note.sources[index], note.paperFor(index), viewport, density)
        }
    }
    val textures by produceState<Map<Int, CachedCurlPage>>(emptyMap(), keys) {
        val retained = value.filter { (index, entry) -> entry.key == keys[index] }
        val missing = keys.keys - retained.keys
        if (missing.isEmpty()) {
            value = retained
        } else {
            if (value.isNotEmpty() && missing.size == 1 && current in missing) delay(140)
            val drawn = renderCurlPages(context, note, missing.toList(), viewport, density)
                .mapValues { (index, bitmap) -> CachedCurlPage(keys.getValue(index), bitmap) }
            value = retained + drawn
        }
    }
    val mesh = remember { CurlMesh() }
    Canvas(modifier) {
        val from: Int
        val to: Int
        val progress: Float
        if (scripted != null) {
            val position = scripted.progress.value
            val stage = floor(position).toInt().coerceIn(0, scripted.route.lastIndex - 1)
            from = scripted.route[stage]
            to = scripted.route[stage + 1]
            progress = (position - stage).coerceIn(0f, 1f)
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
            mesh.draw(native, front, next, size.width, size.height, progress,
                forward = from < to, anchor = if (scripted == null) touch.startY else 0.7f,
                drag = if (scripted == null) touch.dragY else -0.045f, stack = (scripted?.distance ?: 1) > 1)
        }
    }
}

private class CurlMesh {
    private val columns = 40
    private val rows = 14
    private val points = FloatArray((columns + 1) * (rows + 1) * 2)
    private val colors = IntArray(points.size / 2)
    private val paper = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = RectF()
    private val freeEdge = android.graphics.Path()
    private val corners = android.graphics.Path()

    fun draw(
        canvas: android.graphics.Canvas, front: Bitmap, next: Bitmap, width: Float, height: Float,
        progress: Float, forward: Boolean, anchor: Float, drag: Float, stack: Boolean
    ) {
        val frame = canvas.save()
        corners.rewind()
        val radiusPx = minOf(width, height) * 0.022f
        corners.addRoundRect(0f, 0f, width, height, radiusPx, radiusPx, android.graphics.Path.Direction.CW)
        canvas.clipPath(corners)
        face.set(0f, 0f, width, height)
        paper.alpha = 255
        canvas.drawBitmap(next, null, face, paper)
        val bend = sin(PI * progress).toFloat().coerceAtLeast(0f)
        val radius = 0.016f + 0.115f * bend
        val hinge = 1f - progress * 1.23f
        val direction = if (forward) 1f else -1f
        val slant = ((0.5f - anchor) * 0.16f - drag * 0.42f) * bend
        val creaseX = (if (forward) hinge else 1f - hinge).coerceIn(0f, 1f) * width
        val shadowWidth = width * (0.045f + 0.095f * bend)
        shadow.shader = LinearGradient(creaseX, 0f, creaseX + direction * shadowWidth, 0f,
            android.graphics.Color.argb((98 * bend).roundToInt(), 0, 0, 0), android.graphics.Color.TRANSPARENT,
            Shader.TileMode.CLAMP)
        canvas.drawRect(minOf(creaseX, creaseX + direction * shadowWidth), 0f,
            maxOf(creaseX, creaseX + direction * shadowWidth), height, shadow)
        shadow.shader = null

        if (stack) {
            shadow.color = android.graphics.Color.argb((92 * bend).roundToInt(), 70, 57, 43)
            shadow.strokeWidth = 1.5f
            for (sheet in 1..3) {
                val edge = creaseX + direction * width * (0.007f * sheet + 0.008f) * bend
                canvas.drawLine(edge, height * 0.01f, edge + slant * width, height * 0.99f, shadow)
            }
        }

        for (row in 0..rows) {
            val y = row.toFloat() / rows
            val fold = hinge + (y - anchor) * slant
            for (column in 0..columns) {
                val original = column.toFloat() / columns
                val x = if (forward) original else 1f - original
                val distance = (x - fold).coerceAtLeast(0f)
                val angle = (distance / radius).coerceAtMost(PI.toFloat())
                val depth = radius * (1f - cos(angle))
                val projectedX = if (x <= fold) x
                    else fold + radius * sin(angle) - (distance - radius * PI.toFloat()).coerceAtLeast(0f)
                val vx = if (forward) projectedX else 1f - projectedX
                val vy = y + depth * ((y - anchor) * 0.21f + drag * 0.7f)
                val i = row * (columns + 1) + column
                points[2 * i] = vx * width
                points[2 * i + 1] = vy * height
                val shade = (255f - 56f * sin(angle) - 37f * (1f - cos(angle)) / 2f).roundToInt()
                colors[i] = android.graphics.Color.rgb(shade, shade, shade)
            }
        }
        val fade = ((1f - progress) / 0.13f).coerceIn(0f, 1f)
        paper.alpha = (255 * fade).roundToInt()
        canvas.drawBitmapMesh(front, columns, rows, points, 0, colors, 0, paper)

        val edgeColumn = if (forward) columns else 0
        freeEdge.rewind()
        for (row in 0..rows) {
            val i = 2 * (row * (columns + 1) + edgeColumn)
            if (row == 0) freeEdge.moveTo(points[i], points[i + 1]) else freeEdge.lineTo(points[i], points[i + 1])
        }
        shadow.style = Paint.Style.STROKE
        shadow.strokeWidth = 1.8f
        shadow.color = android.graphics.Color.argb((150 * bend * fade).roundToInt(), 250, 243, 222)
        canvas.drawPath(freeEdge, shadow)
        shadow.style = Paint.Style.FILL
        canvas.restoreToCount(frame)
    }
}

@Composable
internal fun PageNavigationDialog(
    current: Int, count: Int, step: Int, onApply: (page: Int, step: Int) -> Unit, onDismiss: () -> Unit
) {
    var destination by remember { mutableStateOf((current + 1).toString()) }
    var quantity by remember { mutableStateOf(step.coerceIn(1, count).toString()) }
    val page = destination.toIntOrNull()?.takeIf { it in 1..count }
    val newStep = quantity.toIntOrNull()?.takeIf { it in 1..count }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Navegar pelas páginas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(destination, { destination = it }, Modifier.fillMaxWidth(),
                    label = { Text("Ir para a página") }, supportingText = { Text("De 1 a $count") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = destination.isNotBlank() && page == null)
                OutlinedTextField(quantity, { quantity = it }, Modifier.fillMaxWidth(),
                    label = { Text("Páginas por vez") }, supportingText = { Text("Para os botões Anterior e Próxima") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = quantity.isNotBlank() && newStep == null)
            }
        },
        confirmButton = {
            TextButton(enabled = page != null && newStep != null, onClick = {
                if (page != null && newStep != null) onApply(page - 1, newStep)
            }) { Text("Aplicar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
