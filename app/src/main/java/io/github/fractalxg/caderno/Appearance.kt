package io.github.fractalxg.caderno

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class AppPalette(val title: String, val accent: Color, val tint: Color, val background: Color, val isDark: Boolean = false) {
    LAVENDER("Lavanda", Color(0xFF564467), Color(0xFFE1D5F0), Color(0xFFF3F0F6)),
    OCEAN("Oceano", Color(0xFF24566B), Color(0xFFCBE8F4), Color(0xFFF0F6F8)),
    FOREST("Floresta", Color(0xFF345A40), Color(0xFFD6E9D7), Color(0xFFF1F6F0)),
    TERRACOTTA("Terracota", Color(0xFF813E30), Color(0xFFF5D9CD), Color(0xFFFFF5EF)),
    GRAPHITE("Grafite", Color(0xFF3F4A54), Color(0xFFD8E0E8), Color(0xFFF2F4F6)),
    MIDNIGHT("Meia-noite", Color(0xFFACC7FF), Color(0xFF23385C), Color(0xFF101827), true),
    PLUM("Ameixa escura", Color(0xFFE0B9F4), Color(0xFF4D3058), Color(0xFF201525), true),
    PINE("Pinheiro escuro", Color(0xFFA6D8B1), Color(0xFF244737), Color(0xFF101F19), true),
    EMBER("Brasa", Color(0xFFFFB59F), Color(0xFF563229), Color(0xFF271917), true),
    ONYX("Ônix", Color(0xFFD1D8DF), Color(0xFF3A424D), Color(0xFF181B20), true);

    fun colors(): ColorScheme {
        if (isDark) {
            val foreground = lerp(accent, Color.White, 0.76f)
            return darkColorScheme(
                primary = accent, onPrimary = lerp(background, Color.Black, 0.34f),
                primaryContainer = tint, onPrimaryContainer = foreground,
                secondaryContainer = lerp(background, tint, 0.82f), onSecondaryContainer = foreground,
                surface = background, onSurface = foreground, background = background, onBackground = foreground,
                surfaceContainer = lerp(background, tint, 0.34f),
                surfaceContainerLow = lerp(background, tint, 0.22f),
                surfaceContainerHigh = lerp(background, tint, 0.49f),
                surfaceVariant = lerp(background, tint, 0.68f), onSurfaceVariant = foreground,
                outline = lerp(accent, background, 0.40f)
            )
        }
        val dark = lerp(accent, Color.Black, 0.58f)
        return lightColorScheme(
            primary = accent, onPrimary = Color.White,
            primaryContainer = tint, onPrimaryContainer = dark,
            secondaryContainer = lerp(tint, Color.White, 0.22f), onSecondaryContainer = dark,
            surface = background, onSurface = dark, background = background, onBackground = dark,
            surfaceContainer = lerp(background, tint, 0.42f),
            surfaceContainerLow = lerp(background, Color.White, 0.66f),
            surfaceContainerHigh = lerp(background, tint, 0.65f),
            surfaceVariant = lerp(background, tint, 0.72f), onSurfaceVariant = dark,
            outline = lerp(accent, background, 0.35f)
        )
    }
}

@Composable
internal fun AppearanceDialog(
    selected: AppPalette, onSelect: (AppPalette) -> Unit, soundEnabled: Boolean,
    onSoundChange: (Boolean) -> Unit, onTestSound: () -> PageTurnSound.Playback,
    eraserSoundEnabled: Boolean, onEraserSoundChange: (Boolean) -> Unit, onDismiss: () -> Unit
) {
    var soundMessage by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aparência") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Som de página", Modifier.weight(1f))
                    Switch(checked = soundEnabled, onCheckedChange = {
                        soundMessage = ""
                        onSoundChange(it)
                    })
                }
                TextButton(enabled = soundEnabled, onClick = {
                    soundMessage = when (onTestSound()) {
                        PageTurnSound.Playback.STARTED -> "Use o volume de mídia para ajustar o som."
                        PageTurnSound.Playback.LOADING -> "Preparando o som de teste…"
                        PageTurnSound.Playback.MUTED -> "Aumente o volume de mídia e teste de novo."
                        PageTurnSound.Playback.FAILED -> "O som não pôde ser reproduzido. Tente novamente."
                    }
                }) { Text("Testar som") }
                if (soundMessage.isNotEmpty()) {
                    Text(soundMessage, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Som da borracha", Modifier.weight(1f))
                    Switch(checked = eraserSoundEnabled, onCheckedChange = onEraserSoundChange)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Column(Modifier.selectableGroup()) {
                    for (palette in AppPalette.entries) {
                        if (palette == AppPalette.entries.first() || palette == AppPalette.MIDNIGHT) {
                            Text(if (palette.isDark) "Temas escuros" else "Temas claros",
                                Modifier.padding(top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.titleSmall)
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(palette == selected, role = Role.RadioButton, onClick = { onSelect(palette) })
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = palette == selected, onClick = null)
                            Text(palette.title, Modifier.weight(1f))
                            Box(Modifier.size(20.dp).background(palette.accent, CircleShape))
                            Box(Modifier.size(20.dp).background(palette.tint, CircleShape)
                                .border(1.dp, palette.accent, CircleShape))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Concluir") } }
    )
}
