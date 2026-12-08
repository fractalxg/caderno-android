package io.github.fractalxg.caderno

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun DeletePagesDialog(note: Note, initialPage: Int, onDelete: (Set<Int>) -> Unit, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(setOf(initialPage).filter { it in note.pages.indices }.toSet()) }
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(if (selected.size == 1) "Excluir página?" else "Excluir ${selected.size} páginas?") },
            text = { Text("As fontes e anotações das páginas selecionadas serão apagadas.") },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Voltar") } },
            confirmButton = { TextButton(onClick = { onDelete(selected) }) { Text("Excluir") } }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Excluir páginas") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    for (index in note.pages.indices) {
                        val checked = index in selected
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selected = if (checked) selected - index else selected + index
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                            Column {
                                Text("Página ${index + 1}")
                                val description = note.sources[index]?.displayTitle
                                    ?: if (note.pages[index].isEmpty()) "Em branco" else "Anotações"
                                Text(description, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
            confirmButton = {
                TextButton(onClick = { confirming = true }, enabled = selected.isNotEmpty()) { Text("Revisar exclusão") }
            }
        )
    }
}