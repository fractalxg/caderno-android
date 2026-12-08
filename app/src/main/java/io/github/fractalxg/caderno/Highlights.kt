package io.github.fractalxg.caderno

import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class HighlightExcerpt(val page: Int, val index: Int, val stroke: PenStroke) {
    fun bounds(width: Float, height: Float, density: Float): RectF {
        val points = stroke.points
        val padding = stroke.weight * density / 2f + 12f * density
        val left = (points.minOf { it.x } * width - padding).coerceIn(0f, width - 1f)
        val top = (points.minOf { it.y } * width - padding).coerceIn(0f, height - 1f)
        val right = (points.maxOf { it.x } * width + padding).coerceIn(left + 1f, width)
        val bottom = (points.maxOf { it.y } * width + padding).coerceIn(top + 1f, height)
        return RectF(left, top, right, bottom)
    }
}

@Composable
internal fun HighlightsDialog(note: Note, onSelect: (HighlightExcerpt) -> Unit, onDismiss: () -> Unit) {
    val excerpts = remember(note.pages) {
        note.pages.flatMapIndexed { page, strokes ->
            strokes.mapIndexedNotNull { index, stroke ->
                if (stroke.kind == BrushKind.HIGHLIGHTER && stroke.points.isNotEmpty()) {
                    HighlightExcerpt(page, index, stroke)
                } else null
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trechos grifados") },
        text = {
            if (excerpts.isEmpty()) {
                Text("Use o marca-texto para adicionar trechos à lista.")
            } else {
                LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(excerpts, key = { "${it.page}:${it.index}" }) { excerpt ->
                        HighlightPreview(note, excerpt) { onSelect(excerpt) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}

@Composable
private fun HighlightPreview(note: Note, excerpt: HighlightExcerpt, onSelect: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, note, excerpt) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                renderNotePage(context, note, excerpt.page, InkBrush(), 680f, excerpt).asImageBitmap()
            }.getOrNull()
        }
    }
    Surface(Modifier.fillMaxWidth().clickable(onClick = onSelect), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Página ${excerpt.page + 1} · Grifo ${excerpt.index + 1}", style = MaterialTheme.typography.labelLarge)
            preview?.let {
                Image(it, contentDescription = "Prévia do trecho grifado",
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp, max = 130.dp))
            }
        }
    }
}
