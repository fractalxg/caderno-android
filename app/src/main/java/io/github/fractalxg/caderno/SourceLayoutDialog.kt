package io.github.fractalxg.caderno

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SourceLayoutDialog(
    note: Note, page: Int, incoming: List<PageSource>, showStickers: Boolean,
    onApply: (List<PageSource>) -> Unit,
    onNewPages: () -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val existing = remember(note.sources[page]) { note.sources[page]?.parts().orEmpty() }
    val fits = incoming.size + existing.size <= maxSourcesPerPage
    var target by remember(page, incoming) { mutableStateOf(if (fits) 0 else 1) }
    var placements by remember(existing, incoming) {
        mutableStateOf(if (fits) sourceLayout(existing, incoming) else emptyList())
    }
    var current by remember(page, incoming) { mutableIntStateOf(existing.size.coerceAtMost(placements.lastIndex.coerceAtLeast(0))) }
    val files = remember(existing, incoming) { (existing + incoming).map(PageSource::file).distinct() }
    val images by produceState<Map<String, Bitmap>>(emptyMap(), files, note.id, target) {
        value = if (target != 0) emptyMap() else withContext(Dispatchers.IO) {
            val folder = sourceDirectory(context, note.id)
            files.take(maxSourcesPerPage).mapNotNull { file ->
                decodeSource(File(folder, file).path, 360)?.let { file to it }
            }.toMap()
        }
    }
    val paper = note.paperFor(page)
    val layer = remember { SourceLayer() }
    val brush = remember { InkBrush() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val outline = MaterialTheme.colorScheme.primary
    fun change(update: (PageSource) -> PageSource) {
        placements = placements.toMutableList().apply { set(current, update(get(current))) }
    }

    AlertDialog(onDismissRequest = onDismiss, title = {
        Text(if (incoming.isEmpty()) "Organizar trechos" else "Posicionar trechos")
    }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (incoming.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = target == 0, enabled = fits, onClick = { target = 0 },
                        label = { Text("Página ${page + 1}") })
                    FilterChip(selected = target == 1, onClick = { target = 1 }, label = { Text("Novas folhas") })
                }
            }
            if (target == 1) {
                Text(if (!fits) "Cada folha aceita até $maxSourcesPerPage trechos. Insira este lote em novas folhas."
                    else "Cada trecho será inserido em uma folha separada.")
            } else {
                val source = placements.getOrNull(current)
                if (source != null) {
                    val shape = RoundedCornerShape(8.dp)
                    Canvas(Modifier.fillMaxWidth().heightIn(max = 260.dp).aspectRatio(PaperAspectRatio)
                        .clip(shape).border(1.dp, PaperBorderColor, shape)) {
                        drawRect(paper.type.color)
                        drawIntoCanvas { canvas ->
                            val native = canvas.nativeCanvas
                            native.drawPath(paperGuidePath(paper.type, paper.spacing.forType(paper.type),
                                size.width, size.height, size.width, density), paperGuidePaint(paper.type))
                            layer.draw(native, placements, images, size.width, size.height, decorate = showStickers)
                            note.pages.getOrNull(page).orEmpty().forEach { stroke ->
                                if (stroke.kind != BrushKind.HIGHLIGHTER) brush.drawStroke(native, stroke, size.width, density)
                            }
                        }
                        val image = images[source.file]
                        val aspect = image?.let { it.width.toFloat() / it.height } ?: source.aspect ?: PaperAspectRatio
                        val frame = sourceFrame(source, aspect, size.height / size.width)
                        drawRect(outline, Offset(frame.left * size.width, frame.top * size.width),
                            Size(frame.width * size.width, frame.height * size.width), style = Stroke(2.dp.toPx()))
                    }
                    if (placements.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        placements.indices.forEach { index ->
                            FilterChip(selected = current == index, onClick = { current = index },
                                label = { Text("Trecho ${index + 1}") })
                        }
                    }
                    Text(source.displayTitle, style = MaterialTheme.typography.labelLarge)
                    val pos = source.position ?: SourcePosition(0.5f, 0f)
                    Text("Tamanho · ${(source.layoutScale * 100).roundToInt()}%")
                    Slider(value = source.layoutScale, onValueChange = { scale ->
                        change { it.copy(layoutScale = scale, position = pos) }
                    }, valueRange = 0.10f..1f)
                    Text("Posição horizontal")
                    Slider(value = pos.horizontal, onValueChange = { x -> change { it.copy(position = pos.copy(horizontal = x)) } })
                    Text("Posição vertical")
                    Slider(value = pos.vertical, onValueChange = { y -> change { it.copy(position = pos.copy(vertical = y)) } })
                }
            }
        }
    }, confirmButton = {
        TextButton(onClick = { if (target == 1) onNewPages() else onApply(placements) },
            enabled = target == 1 || placements.isNotEmpty()) { Text(if (incoming.isEmpty()) "Salvar posição" else "Inserir") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
