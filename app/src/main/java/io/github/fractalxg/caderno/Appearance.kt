package io.github.fractalxg.caderno

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal val notebookColors = darkColorScheme(
    primary = Color(0xFF8DF2CE), onPrimary = Color(0xFF082B23),
    primaryContainer = Color(0xFF173F38), onPrimaryContainer = Color(0xFFBDFFE7),
    secondary = Color(0xFF98BBFF), onSecondary = Color(0xFF092950),
    secondaryContainer = Color(0xFF233751), onSecondaryContainer = Color(0xFFDCE9FF),
    tertiary = Color(0xFF88A8F6), onTertiary = Color(0xFF102747),
    background = Color(0xFF101419), onBackground = Color(0xFFF2F6FA),
    surface = Color(0xFF101419), onSurface = Color(0xFFF2F6FA),
    surfaceContainerLowest = Color(0xFF0B0F13), surfaceContainerLow = Color(0xFF181E25),
    surfaceContainer = Color(0xFF1E252E), surfaceContainerHigh = Color(0xFF242D37),
    surfaceContainerHighest = Color(0xFF303A46), surfaceVariant = Color(0xFF303A46),
    onSurfaceVariant = Color(0xFFBAC6D3), outline = Color(0xFF8595A5),
    outlineVariant = Color(0xFF384553), surfaceTint = Color(0xFF8DF2CE)
)

@Composable
internal fun AppearanceDialog(
    soundEnabled: Boolean,
    onSoundChange: (Boolean) -> Unit,
    ambientEnabled: Boolean, onAmbientChange: (Boolean) -> Unit,
    ambientTrack: AmbientTrack, onAmbientTrackChange: (AmbientTrack) -> Unit,
    eraserSoundEnabled: Boolean, onEraserSoundChange: (Boolean) -> Unit, pageCurlEnabled: Boolean, onPageCurlChange: (Boolean) -> Unit,
    onUpdates: () -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurações") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Ambiente", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Som ambiente", Modifier.weight(1f))
                    Switch(checked = ambientEnabled, onCheckedChange = onAmbientChange)
                }
                Column(Modifier.selectableGroup().padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AmbientTrack.entries.forEach { track ->
                        AmbientOption(track, ambientTrack == track, ambientEnabled) { onAmbientTrackChange(track) }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Papel e escrita", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Som de página", Modifier.weight(1f))
                    Switch(checked = soundEnabled, onCheckedChange = onSoundChange)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Som da borracha", Modifier.weight(1f))
                    Switch(checked = eraserSoundEnabled, onCheckedChange = onEraserSoundChange)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Animação de virar página", Modifier.weight(1f))
                    Switch(checked = pageCurlEnabled, onCheckedChange = onPageCurlChange)
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Concluir") } },
        dismissButton = { TextButton(onClick = onUpdates) { Text("Atualizações") } }
    )
}

@Composable
private fun AmbientOption(track: AmbientTrack, selected: Boolean, soundEnabled: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(shape)
        .background(if (selected) colors.secondaryContainer else colors.surfaceContainerLow)
        .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
        .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(34.dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) {
            AmbientGlyph(track, colors.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(track.label, style = MaterialTheme.typography.labelLarge)
            if (selected) Text(if (soundEnabled) "Som selecionado" else "Selecionado · som desligado",
                style = MaterialTheme.typography.labelSmall, color = colors.onSecondaryContainer)
        }
        RadioButton(selected = selected, onClick = null, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AmbientGlyph(track: AmbientTrack, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24f
        val symbol = Path().apply {
            when (track) {
                AmbientTrack.SEA -> for (y in listOf(7f, 12f, 17f)) {
                    moveTo(2 * u, y * u)
                    for (x in listOf(2f, 9f, 16f)) {
                        cubicTo((x + 2) * u, (y - 3) * u, (x + 4) * u, (y + 3) * u, (x + 7) * u, y * u)
                    }
                }
                AmbientTrack.RAIN -> {
                    moveTo(5 * u, 13 * u)
                    cubicTo(u, 13 * u, u, 6 * u, 7 * u, 6 * u)
                    cubicTo(8 * u, 2 * u, 16 * u, 2 * u, 17 * u, 7 * u)
                    cubicTo(24 * u, 7 * u, 24 * u, 13 * u, 18 * u, 13 * u)
                    lineTo(5 * u, 13 * u)
                    for (x in listOf(7f, 12f, 17f)) {
                        moveTo(x * u, 16 * u)
                        lineTo((x - 2) * u, 20 * u)
                    }
                }
                AmbientTrack.WIND -> {
                    moveTo(2 * u, 8 * u)
                    lineTo(14 * u, 8 * u)
                    cubicTo(20 * u, 8 * u, 19 * u, 1 * u, 15 * u, 4 * u)
                    moveTo(2 * u, 12 * u)
                    lineTo(20 * u, 12 * u)
                    cubicTo(24 * u, 12 * u, 24 * u, 7 * u, 21 * u, 8 * u)
                    moveTo(5 * u, 16 * u)
                    lineTo(16 * u, 16 * u)
                    cubicTo(21 * u, 16 * u, 20 * u, 23 * u, 16 * u, 20 * u)
                }
            }
        }
        drawPath(symbol, tint, style = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
