package io.github.fractalxg.caderno

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun parsePdfPages(input: String, count: Int): List<Int>? {
    val pages = sortedSetOf<Int>()
    for (part in input.split(',')) {
        val bounds = part.trim().split('-', '–').map { it.trim().toIntOrNull() ?: return null }
        if (bounds.size !in 1..2) return null
        val start = bounds.first()
        val end = bounds.last()
        if (start !in 1..count || end !in start..count || end - start >= maxPdfPages) return null
        for (page in start..end) {
            pages.add(page - 1)
            if (pages.size > maxPdfPages) return null
        }
    }
    return pages.takeIf { it.isNotEmpty() }?.toList()
}

@Composable
internal fun PdfPagesDialog(info: PdfInfo, onSelect: (List<Int>?) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Selecionar páginas do PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${info.title} · ${info.count} páginas")
                if (info.canImportAll) {
                    OutlinedButton(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Importar PDF completo")
                    }
                } else {
                    Text("O PDF completo excede o limite de 60 páginas ou 80 MB. Selecione páginas específicas ou cancele.",
                        color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(text, { text = it; error = false }, Modifier.fillMaxWidth(),
                    label = { Text("Páginas e intervalos") }, placeholder = { Text("1, 3–5, 8") },
                    singleLine = true, isError = error,
                    supportingText = {
                        Text(if (error) "Informe páginas válidas de 1 a ${info.count}, até 60 por vez."
                            else "Separe páginas e intervalos por vírgula.")
                    })
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = {
                val pages = parsePdfPages(text, info.count)
                if (pages == null || pages.size == info.count && !info.canImportAll) error = true
                else onSelect(pages)
            }) { Text("Importar seleção") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
