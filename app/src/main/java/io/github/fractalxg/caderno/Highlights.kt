package io.github.fractalxg.caderno

import android.graphics.RectF
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val maxWordGap = 0.024f

internal data class HighlightExcerpt(
    val page: Int, val index: Int, val strokes: List<PenStroke>
) {
    val markedAt: Long = strokes.maxOf { it.markedAt }
    private val minX = strokes.minOf { stroke -> stroke.points.minOf { it.x } }
    private val maxX = strokes.maxOf { stroke -> stroke.points.maxOf { it.x } }
    private val minY = strokes.minOf { stroke -> stroke.points.minOf { it.y } }
    private val maxY = strokes.maxOf { stroke -> stroke.points.maxOf { it.y } }
    private val weight = strokes.maxOf { it.weight }

    fun bounds(width: Float, height: Float, density: Float, paddingDp: Float = 12f): RectF {
        val padding = weight * density / 2f + paddingDp * density
        val left = (minX * width - padding).coerceIn(0f, width - 1f)
        val top = (minY * width - padding).coerceIn(0f, height - 1f)
        val right = (maxX * width + padding).coerceIn(left + 1f, width)
        val bottom = (maxY * width + padding).coerceIn(top + 1f, height)
        return RectF(left, top, right, bottom)
    }
}

private data class HighlightFragment(val index: Int, val stroke: PenStroke) {
    val left = stroke.points.minOf { it.x }
    val right = stroke.points.maxOf { it.x }
    val top = stroke.points.minOf { it.y }
    val bottom = stroke.points.maxOf { it.y }

    fun closeTo(other: HighlightFragment): Boolean {
        val centerGap = kotlin.math.abs((top + bottom - other.top - other.bottom) / 2f)
        val tolerance = 0.016f + minOf(bottom - top, other.bottom - other.top, 0.025f) * 0.35f
        val horizontalOverlap = minOf(right, other.right) - maxOf(left, other.left)
        val verticalGap = maxOf(top, other.top) - minOf(bottom, other.bottom)
        val shorterWidth = minOf(right - left, other.right - other.left)
        val consecutiveLines = centerGap <= 0.066f && verticalGap <= 0.055f &&
            horizontalOverlap >= maxOf(0.012f, shorterWidth * 0.32f)
        return centerGap <= tolerance || (horizontalOverlap >= 0.01f && verticalGap <= 0f) || consecutiveLines
    }
}

internal fun groupedHighlights(page: Int, strokes: List<PenStroke>): List<HighlightExcerpt> {
    val fragments = strokes.mapIndexedNotNull { index, stroke ->
        if (stroke.kind == BrushKind.HIGHLIGHTER && stroke.points.isNotEmpty()) HighlightFragment(index, stroke)
        else null
    }.sortedBy { it.left }
    val parents = IntArray(fragments.size) { it }
    fun root(index: Int): Int {
        var position = index
        while (parents[position] != position) {
            parents[position] = parents[parents[position]]
            position = parents[position]
        }
        return position
    }
    val nearby = mutableListOf<Int>()
    fragments.forEachIndexed { index, fragment ->
        nearby.removeAll { fragments[it].right + maxWordGap < fragment.left }
        for (candidate in nearby) {
            if (fragment.closeTo(fragments[candidate])) parents[root(index)] = root(candidate)
        }
        nearby.add(index)
    }
    return fragments.indices.groupBy(::root).values.map { group ->
        val members = group.map(fragments::get).sortedBy { it.index }
        HighlightExcerpt(page, members.first().index, members.map { it.stroke })
    }.sortedBy { it.index }
}

private fun highlightTime(markedAt: Long) =
    java.time.Instant.ofEpochMilli(markedAt).atZone(java.time.ZoneId.systemDefault())

private fun Bitmap.containsInkOrImage(): Boolean {
    val row = IntArray(width)
    val required = maxOf(2, (width * height) / 700)
    var content = 0
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (pixel in row) {
            val alpha = pixel ushr 24
            val darkest = minOf(pixel shr 16 and 255, pixel shr 8 and 255, pixel and 255)
            if ((255 - darkest) * alpha > 25 * 255 && ++content >= required) return true
        }
    }
    return false
}

@Composable
internal fun rememberHighlightExcerpts(note: Note): List<HighlightExcerpt>? {
    val context = LocalContext.current
    val excerpts by produceState<List<HighlightExcerpt>?>(null, note.pages, note.sources) {
        if (note.pages.none { page -> page.any { it.kind == BrushKind.HIGHLIGHTER } }) {
            value = emptyList()
            return@produceState
        }
        kotlinx.coroutines.delay(170)
        value = withContext(Dispatchers.IO) {
            val brush = InkBrush()
            note.pages.flatMapIndexed(::groupedHighlights).filter { excerpt ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                runCatching {
                    val crop = renderNotePage(context, note, excerpt.page, brush, 680f, excerpt,
                        contentOnly = true, previewPixels = 240)
                    try { crop.containsInkOrImage() } finally { crop.recycle() }
                }.getOrDefault(false)
            }
        }
    }
    return excerpts
}

@Composable
internal fun HighlightsDialog(note: Note, excerpts: List<HighlightExcerpt>, onSelect: (HighlightExcerpt) -> Unit, onDismiss: () -> Unit) {
    val today = remember { java.time.LocalDate.now() }
    val groups = remember(excerpts) {
        excerpts.sortedByDescending { it.markedAt }.groupBy { excerpt ->
            excerpt.markedAt.takeIf { it > 0 }?.let { highlightTime(it).toLocalDate() }
        }
    }
    var expanded by remember(groups) { mutableStateOf(groups.keys.take(1).toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trechos grifados") },
        text = {
            when {
                groups.isEmpty() -> Text("Nenhum grifo sobre texto, desenho ou imagem.")
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 470.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((day, entries) in groups) {
                        val open = day in expanded
                        val label = when (day) {
                            null -> "Data indisponível"
                            today -> "Hoje"
                            else -> day.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        }
                        item(key = "date:$day") {
                            OutlinedButton(onClick = { expanded = if (open) expanded - day else expanded + day },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(label, Modifier.weight(1f))
                                Text("${entries.size} · ${if (open) "▴" else "▾"}")
                            }
                        }
                        if (open) items(entries, key = { "${it.page}:${it.index}" }) { excerpt ->
                            val time = excerpt.markedAt.takeIf { it > 0 }?.let {
                                highlightTime(it).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                            }
                            HighlightPreview(note, excerpt, time) { onSelect(excerpt) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}

@Composable
private fun HighlightPreview(note: Note, excerpt: HighlightExcerpt, time: String?, onSelect: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, note, excerpt) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                renderNotePage(context, note, excerpt.page, InkBrush(), 680f, excerpt, previewPixels = 1200).asImageBitmap()
            }.getOrNull()
        }
    }
    OutlinedCard(onClick = onSelect, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_paper_lined), null, Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary)
                Text("Página ${excerpt.page + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                time?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
            }
            preview?.let {
                Image(it, contentDescription = "Prévia do trecho grifado",
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .aspectRatio((it.width.toFloat() / it.height).coerceIn(1f, 16f))
                        .clip(RoundedCornerShape(4.dp)),
                    filterQuality = FilterQuality.High)
            }
        }
    }
}