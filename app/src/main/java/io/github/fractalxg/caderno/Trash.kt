package io.github.fractalxg.caderno

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

internal data class TrashItem(val note: Note, val page: DeletedPage? = null) {
    val id get() = page?.id ?: note.id
    val deletedAt get() = page?.deletedAt ?: note.trashedAt
    val title get() = page?.let { "Página ${it.index + 1} · ${note.displayTitle}" } ?: note.displayTitle
}

@Composable
internal fun TrashDialog(entries: List<TrashItem>, onRestore: (TrashItem) -> Unit, onEmpty: () -> Unit, onDismiss: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    if (confirming) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text("Esvaziar lixeira?") },
            text = { Text("As notas e páginas na lixeira serão excluídas permanentemente.") },
            confirmButton = { TextButton(onClick = { onEmpty(); confirming = false }) { Text("Esvaziar") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancelar") } })
    } else {
        AlertDialog(onDismissRequest = onDismiss, title = { Text("Lixeira") },
            text = {
                if (entries.isEmpty()) Text("A lixeira está vazia.")
                else LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = TrashItem::id) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(formatter.format(Date(item.deletedAt)), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { onRestore(item) }) {
                                Icon(painterResource(R.drawable.ic_restore), null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restaurar")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
            dismissButton = {
                if (entries.isNotEmpty()) TextButton(onClick = { confirming = true }) { Text("Esvaziar lixeira") }
            })
    }
}
