package io.github.fractalxg.caderno

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal enum class PaperType(val title: String, val description: String, val icon: Int, val color: Color) {
    BLANK("Sulfite", "Folha branca sem guias", R.drawable.ic_paper_blank, Color(0xFFFFFFFF)),
    LINED("Com linhas", "Pauta para anotações", R.drawable.ic_paper_lined, Color(0xFFFAF8EF)),
    GRID("Quadriculado", "Grade para desenhos e medidas", R.drawable.ic_paper_grid, Color(0xFFFAF8EF)),
    DOTTED("Pontilhado", "Guias para diagramas e listas", R.drawable.ic_paper_dotted, Color(0xFFFAF8EF))
}

internal val paperSpacingRange = 0.6f..1.6f

internal data class PaperSpacing(val lines: Float = 1f, val dots: Float = 1f) {
    fun forType(type: PaperType): Float = when (type) {
        PaperType.LINED, PaperType.GRID -> lines
        PaperType.DOTTED -> dots
        PaperType.BLANK -> 1f
    }
}

@Composable
internal fun PaperDialog(
    selected: PaperType?, spacing: PaperSpacing = PaperSpacing(),
    onApply: (PaperType, PaperSpacing) -> Unit, onDismiss: () -> Unit,
    onAddSource: ((PaperType, PaperSpacing) -> Unit)? = null, pageNumber: Int? = null,
    coverPreview: (@Composable (PaperType) -> Unit)? = null
) {
    var type by rememberSaveable { mutableStateOf(selected ?: PaperType.LINED) }
    var lines by rememberSaveable { mutableFloatStateOf(spacing.lines) }
    var dots by rememberSaveable { mutableFloatStateOf(spacing.dots) }
    val drafted = PaperSpacing(lines, dots)
    val referenceWidth = (LocalConfiguration.current.screenWidthDp.coerceAtMost(840) - 16)
        .coerceAtLeast(1).dp

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selected == null) "Nova nota" else pageNumber?.let { "Papel da página $it" } ?: "Tipo de papel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (option in PaperType.entries) {
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                .clip(shape)
                                .background(if (option == type) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .selectable(option == type, role = Role.RadioButton, onClick = { type = option })
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(painterResource(option.icon), contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(option.title, style = MaterialTheme.typography.titleSmall)
                                Text(option.description, style = MaterialTheme.typography.bodySmall)
                            }
                            RadioButton(option == type, onClick = null)
                        }
                    }
                }
                if (type != PaperType.BLANK) {
                    val spacingLabel = if (type == PaperType.DOTTED) "Distância entre pontos" else "Distância entre linhas"
                    Text("$spacingLabel · ${(drafted.forType(type) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = drafted.forType(type),
                        onValueChange = { if (type == PaperType.DOTTED) dots = it else lines = it },
                        valueRange = paperSpacingRange, steps = 9,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = spacingLabel }
                    )
                }
                Text("Prévia", style = MaterialTheme.typography.labelLarge)
                val previewShape = RoundedCornerShape(12.dp)
                Box(Modifier.fillMaxWidth().height(100.dp).clip(previewShape).background(type.color)
                    .paperGuides(type, drafted.forType(type), referenceWidth)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, previewShape)
                    .semantics { contentDescription = "Prévia do papel " + type.title })
                if (onAddSource != null) {
                    OutlinedButton(onClick = { onAddSource(type, drafted) },
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_add_source), contentDescription = null,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Adicionar fonte")
                    }
                    Text("Imagens, documentos e páginas web", style = MaterialTheme.typography.bodySmall)
                }
                coverPreview?.invoke(type)
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(type, drafted) }) {
                Text(if (selected == null) "Criar nota" else "Aplicar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}