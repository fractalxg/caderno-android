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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class AppPalette(val title: String, val accent: Color, val tint: Color, val background: Color) {
    LAVENDER("Lavanda", Color(0xFF564467), Color(0xFFE1D5F0), Color(0xFFF3F0F6)),
    OCEAN("Oceano", Color(0xFF24566B), Color(0xFFCBE8F4), Color(0xFFF0F6F8)),
    FOREST("Floresta", Color(0xFF345A40), Color(0xFFD6E9D7), Color(0xFFF1F6F0)),
    TERRACOTTA("Terracota", Color(0xFF813E30), Color(0xFFF5D9CD), Color(0xFFFFF5EF)),
    GRAPHITE("Grafite", Color(0xFF3F4A54), Color(0xFFD8E0E8), Color(0xFFF2F4F6));

    fun colors(): ColorScheme {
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
internal fun AppearanceDialog(selected: AppPalette, onSelect: (AppPalette) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aparência") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                for (palette in AppPalette.entries) {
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
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Concluir") } }
    )
}
