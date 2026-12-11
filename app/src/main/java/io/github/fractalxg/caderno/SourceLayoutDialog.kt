package io.github.fractalxg.caderno

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.atan2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SourceLayoutDialog(
    note: Note, page: Int, incoming: List<PageSource>, onApply: (List<PageSource>) -> Unit,
    onNewPages: () -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val existing = remember(note.sources[page]) { note.sources[page]?.parts().orEmpty() }
    val fits = incoming.size + existing.size <= maxSourcesPerPage
    var newSheets by remember(page, incoming) { mutableStateOf(!fits) }
    var placements by remember(existing, incoming) {
        mutableStateOf(if (fits) sourceLayout(existing, incoming) else emptyList())
    }
    var selected by remember(page, incoming) { mutableStateOf(incoming.firstOrNull()?.file ?: existing.lastOrNull()?.file) }
    val files = remember(existing, incoming) { (existing + incoming).map(PageSource::file).distinct() }
    val images by produceState<Map<String, Bitmap>>(emptyMap(), files, note.id, newSheets) {
        value = if (newSheets) emptyMap() else withContext(Dispatchers.IO) {
            val folder = sourceDirectory(context, note.id)
            files.take(maxSourcesPerPage).mapNotNull { file ->
                decodeSource(File(folder, file).path, 560)?.let { file to it }
            }.toMap()
        }
    }
    fun reorder(by: Int) {
        val index = placements.indexOfFirst { it.file == selected }
        if (index < 0 || index + by !in placements.indices) return
        placements = placements.toMutableList().apply { add(index + by, removeAt(index)) }
    }

    AlertDialog(onDismissRequest = onDismiss, title = {
        Text(if (incoming.isEmpty()) "Organizar trechos" else "Posicionar trechos")
    }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (incoming.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !newSheets, enabled = fits, onClick = { newSheets = false },
                        label = { Text("Página ${page + 1}") })
                    FilterChip(selected = newSheets, onClick = { newSheets = true }, label = { Text("Novas folhas") })
                }
            }
            if (newSheets) {
                Text(if (!fits) "Esta folha aceita até $maxSourcesPerPage trechos. Insira este lote em novas folhas."
                    else "Cada trecho será inserido em uma folha separada.")
            } else {
                SourceBoard(note, page, placements, images, selected, { selected = it }) { updated ->
                    placements = placements.map { if (it.file == updated.file) updated else it }
                }
                if (placements.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    placements.forEachIndexed { index, source ->
                        FilterChip(selected = selected == source.file, onClick = { selected = source.file },
                            label = { Text("Trecho ${index + 1}") })
                    }
                }
                val index = placements.indexOfFirst { it.file == selected }
                val source = placements.getOrNull(index)
                if (source != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(source.displayTitle, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        val degrees = ((kotlin.math.round(source.rotation).toInt() % 360) + 360) % 360
                        val orientation = when (degrees) {
                            0 -> "De pé"
                            90, 270 -> "Deitada"
                            180 -> "De pé, invertida"
                            else -> null
                        }
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(if (orientation == null) "$degrees°" else "$degrees° · $orientation",
                                Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LayerButton(-1, "Mover uma camada para baixo", index > 0) { reorder(-1) }
                        LayerButton(1, "Mover uma camada para cima", index < placements.lastIndex) { reorder(1) }
                        LayerButton(0, "Girar 90 graus", true) {
                            val aspect = aspectOf(source, images)
                            val height = 1f / PaperAspectRatio
                            val frame = sourceFrame(source, aspect, height)
                            placements = placements.toMutableList().apply {
                                set(index, placeSource(source, aspect, height, frame.center, frame.width, source.rotation + 90f))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            placements = placements.filterNot { it.file == source.file }
                            selected = placements.getOrNull(index.coerceAtMost(placements.lastIndex))?.file
                        }) {
                            Icon(painterResource(R.drawable.ic_delete_note), "Excluir trecho selecionado")
                        }
                    }
                    Text("Arraste o trecho. Puxe os cantos para redimensionar. Ao girar pela alça redonda, o trecho encaixa a cada 90°.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }, confirmButton = {
        TextButton(onClick = { if (newSheets) onNewPages() else onApply(placements) },
            enabled = newSheets || placements.isNotEmpty() || incoming.isEmpty()) {
            Text(if (incoming.isEmpty()) "Salvar" else "Inserir")
        }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
private fun LayerButton(direction: Int, label: String, enabled: Boolean, action: () -> Unit) {
    IconButton(enabled = enabled, onClick = action,
        modifier = Modifier.semantics { contentDescription = label }) {
        val tint = LocalContentColor.current
        Canvas(Modifier.size(24.dp)) {
            val step = size.width / 24
            fun point(x: Int, y: Int) = Offset(x * step, y * step)
            fun line(x: Int, y: Int, toX: Int, toY: Int) =
                drawLine(tint, point(x,y), point(toX,toY), step * 1.7f, StrokeCap.Round)
            if (direction == 0) {
                drawArc(tint, -90f, 285f, false, topLeft = point(5,5),
                    size = Size(step * 14, step * 14), style = Stroke(step * 1.7f, cap = StrokeCap.Round))
                line(12, 5, 15, 3)
                line(12, 5, 15, 8)
            } else {
                line(3, 8, 8, 5)
                line(8, 5, 13, 8)
                line(13, 8, 8, 11)
                line(8, 11, 3, 8)
                line(3, 12, 8, 15)
                line(8, 15, 13, 12)
                line(3, 16, 8, 19)
                line(8, 19, 13, 16)
                val tip = if (direction > 0) 6 else 18
                val wing = tip + direction * 3
                line(18, 6, 18, 18)
                line(18, tip, 15, wing)
                line(18, tip, 21, wing)
            }
        }
    }
}

private fun rotationSnap(angle: Float, held: Float?): Float? {
    if (held != null && kotlin.math.abs(angle - held) <= 9f) return held
    val cardinal = kotlin.math.round(angle / 90f) * 90f
    return cardinal.takeIf { kotlin.math.abs(angle - it) <= 5f }
}

private fun aspectOf(source: PageSource, images: Map<String, Bitmap>): Float =
    source.aspect ?: images[source.file]?.let { it.width.toFloat() / it.height } ?: PaperAspectRatio

private fun rotationHandle(frame: SourceFrame, degrees: Float, height: Float): Offset {
    val distance = frame.height / 2f + 0.073f
    return listOf(Offset(0f, -distance), Offset(0f, distance),
        Offset(frame.width / 2 + 0.073f, 0f), Offset(-frame.width / 2 - 0.073f, 0f))
        .map { frame.center + it.turned(degrees) }
        .firstOrNull { it.x in 0.035f..0.965f && it.y in 0.035f..(height - 0.035f) }
        ?: (frame.center + Offset(0f, -frame.height * 0.33f).turned(degrees))
}

private data class SourceDrag(val source: PageSource, val frame: SourceFrame, val aspect: Float,
                              val start: Offset, val corner: Int = -1, val rotating: Boolean = false)

@Composable
private fun SourceBoard(
    note: Note, page: Int, placements: List<PageSource>, images: Map<String, Bitmap>, selected: String?,
    onSelect: (String?) -> Unit, onChange: (PageSource) -> Unit
) {
    val current by rememberUpdatedState(placements)
    val currentImages by rememberUpdatedState(images)
    val selection by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val change by rememberUpdatedState(onChange)
    val paper = note.paperFor(page)
    val layer = remember { SourceLayer() }
    val brush = remember { InkBrush() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val outline = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(8.dp)
    val sheetHeight = 1f / PaperAspectRatio

    Canvas(Modifier.fillMaxWidth().aspectRatio(PaperAspectRatio)
        .clip(shape).border(1.dp, PaperBorderColor, shape)
        .pointerInput(Unit) {
            detectTapGestures { touch ->
                val point = touch / size.width.toFloat()
                val hit = current.lastOrNull { source ->
                    sourceFrame(source, aspectOf(source, currentImages), sheetHeight).contains(point, source.rotation)
                }
                select(hit?.file)
            }
        }
        .pointerInput(Unit) {
            var drag: SourceDrag? = null
            var total = Offset.Zero
            var snap: Float? = null
            detectDragGestures(onDragStart = { touch ->
                total = Offset.Zero
                snap = null
                val point = touch / size.width.toFloat()
                val radius = 18.dp.toPx() / size.width
                val active = current.firstOrNull { it.file == selection }
                val handle = active?.let { source ->
                    val aspect = aspectOf(source, currentImages)
                    val frame = sourceFrame(source, aspect, sheetHeight)
                    val corner = frame.corners(source.rotation).indexOfFirst { (it - point).getDistance() <= radius }
                    val spinning = (rotationHandle(frame, source.rotation, sheetHeight) - point).getDistance() <= radius
                    if (spinning || corner >= 0) SourceDrag(source, frame, aspect, point, corner, spinning) else null
                }
                drag = handle ?: current.lastOrNull { source ->
                    sourceFrame(source, aspectOf(source, currentImages), sheetHeight).contains(point, source.rotation)
                }?.let { source ->
                    val aspect = aspectOf(source, currentImages)
                    SourceDrag(source, sourceFrame(source, aspect, sheetHeight), aspect, point)
                }
                drag?.let { select(it.source.file) }
            }, onDragEnd = { drag = null }, onDragCancel = { drag = null }) { event, delta ->
                val action = drag ?: return@detectDragGestures
                event.consume()
                total += delta / size.width.toFloat()
                val point = action.start + total
                val source = action.source
                val frame = action.frame
                val updated = when {
                    action.rotating -> {
                        fun angle(offset: Offset) = Math.toDegrees(atan2(offset.y, offset.x).toDouble()).toFloat()
                        val degrees = source.rotation + angle(point - frame.center) - angle(action.start - frame.center)
                        val next = rotationSnap(degrees, snap)
                        if (next != null && next != snap) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        snap = next
                        placeSource(source, action.aspect, sheetHeight, frame.center, frame.width, next ?: degrees)
                    }
                    action.corner >= 0 -> {
                        val corners = frame.corners(source.rotation)
                        val anchor = corners[(action.corner + 2) % 4]
                        val diagonal = corners[action.corner] - anchor
                        val projection = (total.x * diagonal.x + total.y * diagonal.y) / diagonal.getDistanceSquared()
                        val width = (frame.width * (1f + projection)).coerceAtLeast(0.01f)
                        val resized = placeSource(source, action.aspect, sheetHeight, frame.center, width, source.rotation)
                        val actual = sourceFrame(resized, action.aspect, sheetHeight).width / frame.width
                        placeSource(resized, action.aspect, sheetHeight, anchor + diagonal * actual / 2f, width, source.rotation)
                    }
                    else -> placeSource(source, action.aspect, sheetHeight, frame.center + total, frame.width, source.rotation)
                }
                change(updated)
            }
        }) {
        drawRect(paper.type.color)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.drawPath(paperGuidePath(paper.type, paper.spacing.forType(paper.type),
                size.width, size.height, size.width, density), paperGuidePaint(paper.type))
            layer.draw(native, placements, images, size.width, size.height)
            val ink = note.pages.getOrNull(page).orEmpty()
            val highlights = native.saveLayer(0f, 0f, size.width, size.height, null)
            ink.filter { it.kind == BrushKind.HIGHLIGHTER }.forEach { brush.drawStroke(native, it, size.width, density) }
            native.restoreToCount(highlights)
            ink.filter { it.kind != BrushKind.HIGHLIGHTER }.forEach { brush.drawStroke(native, it, size.width, density) }
        }
        val active = placements.firstOrNull { it.file == selected } ?: return@Canvas
        val frame = sourceFrame(active, aspectOf(active, images), sheetHeight)
        val corners = frame.corners(active.rotation).map { it * size.width }
        val handle = rotationHandle(frame, active.rotation, sheetHeight) * size.width
        val border = Path().apply {
            moveTo(corners.first().x, corners.first().y)
            corners.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(border, Color.White, style = Stroke(4.dp.toPx()))
        drawPath(border, outline, style = Stroke(2.dp.toPx()))
        drawLine(outline, frame.center * size.width, handle, 1.dp.toPx())
        for (corner in corners) {
            drawCircle(Color.White, 6.dp.toPx(), corner)
            drawCircle(outline, 4.dp.toPx(), corner)
        }
        drawCircle(Color.White, 9.dp.toPx(), handle)
        drawCircle(outline, 6.dp.toPx(), handle, style = Stroke(2.dp.toPx()))
    }
}