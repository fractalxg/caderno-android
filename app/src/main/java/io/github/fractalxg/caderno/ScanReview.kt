package io.github.fractalxg.caderno

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ScanReviewDialog(
    pages: List<String>, importer: SourceImporter, busy: Boolean,
    onAdd: () -> Unit, onDiscard: () -> Unit, onAdvance: () -> Unit
) {
    val list = rememberLazyListState()
    LaunchedEffect(pages.size) {
        if (pages.size > 1) list.scrollToItem(pages.lastIndex)
    }
    Dialog(onDismissRequest = { if (!busy) onDiscard() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 820.dp).fillMaxWidth(0.96f).fillMaxHeight(0.82f),
            color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxSize().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Revisar escaneamento", style = MaterialTheme.typography.titleLarge)
                val count = pages.size
                Text(if (count == 1) "1 página" else "$count páginas",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val pageHeight = maxHeight.coerceAtMost(360.dp)
                    val pageWidth = (maxWidth - 142.dp).coerceIn(100.dp, 255.dp)
                    LazyRow(
                        state = list, modifier = Modifier.fillMaxWidth().height(pageHeight),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        itemsIndexed(pages, key = { _, page -> page }) { index, page ->
                            ScannedPagePreview(page, index, importer, Modifier.width(pageWidth).fillMaxHeight())
                        }
                        item(key = "nova-pagina") {
                            FilledTonalButton(enabled = !busy, onClick = onAdd,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(painterResource(R.drawable.ic_add_source), contentDescription = null)
                                    Text("Nova página", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(enabled = !busy, onClick = onDiscard) { Text("Descartar") }
                    Button(enabled = !busy, onClick = onAdvance) { Text("Avançar") }
                }
            }
        }
    }
}

@Composable
private fun ScannedPagePreview(page: String, index: Int, importer: SourceImporter, modifier: Modifier) {
    val image by produceState<Result<ImageBitmap>?>(null, page, importer) {
        value = withContext(Dispatchers.IO) { runCatching { importer.readScanPreview(page).asImageBitmap() } }
    }
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val preview = image?.getOrNull()
                when {
                    preview != null -> Image(preview, "Prévia da página ${index + 1}", Modifier.fillMaxSize())
                    image?.isFailure == true -> Text("Prévia indisponível")
                    else -> CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
            Text("Página ${index + 1}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}
