package io.github.fractalxg.caderno

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class PaperType(val title: String, val description: String, val icon: Int, val color: Color) {
    BLANK("Sulfite", "Folha branca sem guias", R.drawable.ic_paper_blank, Color(0xFFFFFFFF)),
    LINED("Com linhas", "Pauta para anotações", R.drawable.ic_paper_lined, Color(0xFFFAF8EF)),
    DOTTED("Pontilhado", "Guias para diagramas e listas", R.drawable.ic_paper_dotted, Color(0xFFFAF8EF))
}

@Composable
internal fun PaperDialog(selected: PaperType?, onSelect: (PaperType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selected == null) "Nova nota" else "Tipo de papel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (type in PaperType.entries) {
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            .selectable(type == selected, role = Role.RadioButton, onClick = { onSelect(type) })
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(painterResource(type.icon), contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(type.title, style = MaterialTheme.typography.titleSmall)
                            Text(type.description, style = MaterialTheme.typography.bodySmall)
                        }
                        if (type == selected) RadioButton(true, onClick = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
