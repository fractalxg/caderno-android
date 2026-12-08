package io.github.fractalxg.caderno

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun TrashDialog(notes: List<Note>, onRestore: (Note) -> Unit, onEmpty: () -> Unit, onDismiss: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text("Esvaziar lixeira?") },
            text = { Text("As notas na lixeira e suas fontes serão excluídas permanentemente.") },
            confirmButton = { TextButton(onClick = { onEmpty(); confirming = false }) { Text("Esvaziar") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancelar") } })
    } else {
        AlertDialog(onDismissRequest = onDismiss, title = { Text("Lixeira") },
            text = {
                if (notes.isEmpty()) {
                    Text("A lixeira está vazia.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(notes, key = Note::id) { note ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(note.displayTitle, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = { onRestore(note) }) { Text("Restaurar") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
            dismissButton = {
                if (notes.isNotEmpty()) TextButton(onClick = { confirming = true }) { Text("Esvaziar lixeira") }
            })
    }
}
