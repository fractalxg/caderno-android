package io.github.fractalxg.caderno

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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class AppPalette(val title: String, val accent: Color, val tint: Color, val background: Color, val isDark: Boolean = false, val ocean: Boolean = false) {
    LAVENDER("Nebulosa", Color(0xFF564467), Color(0xFFE1D5F0), Color(0xFFF3F0F6)),
    COBALT("Terra em órbita", Color(0xFF24568D), Color(0xFFCDE7F1), Color(0xFFF1F7FC)),
    PEONY("Aurora", Color(0xFF26675A), Color(0xFFD9D6F3), Color(0xFFF2FAF4)),
    GRAPHITE("Lua", Color(0xFF3F4A54), Color(0xFFD8E0E8), Color(0xFFF2F4F6)),
    APRICOT("Marte", Color(0xFF854323), Color(0xFFFFD9C4), Color(0xFFFFF4ED)),
    OCEAN("Maré", Color(0xFF24566B), Color(0xFFCBE8F4), Color(0xFFF0F6F8), ocean = true),
    FOREST("Erva-marinha", Color(0xFF345A40), Color(0xFFD6E9D7), Color(0xFFF1F6F0), ocean = true),
    TERRACOTTA("Coral", Color(0xFF813E30), Color(0xFFF5D9CD), Color(0xFFFFF5EF), ocean = true),
    JUNIPER("Laguna", Color(0xFF22605E), Color(0xFFCCEBE5), Color(0xFFEEF8F5), ocean = true),
    HONEY("Areia", Color(0xFF6F5011), Color(0xFFF5E3A9), Color(0xFFFFF9E9), ocean = true),
    MIDNIGHT("Via Láctea", Color(0xFFACC7FF), Color(0xFF23385C), Color(0xFF101827), true),
    PLUM("Pulsar", Color(0xFFE0B9F4), Color(0xFF4D3058), Color(0xFF201525), true),
    EMBER("Supernova", Color(0xFFFFB59F), Color(0xFF563229), Color(0xFF271917), true),
    ONYX("Eclipse", Color(0xFFD1D8DF), Color(0xFF3A424D), Color(0xFF181B20), true),
    INDIGO("Saturno", Color(0xFFF1D398), Color(0xFF50402F), Color(0xFF241E26), true),
    PINE("Floresta de algas", Color(0xFFA6D8B1), Color(0xFF244737), Color(0xFF101F19), true, ocean = true),
    AUBERGINE("Anêmona", Color(0xFFE4B4DF), Color(0xFF54314E), Color(0xFF271626), true, ocean = true),
    DEEP_TEAL("Abismo", Color(0xFFA5BDF2), Color(0xFF20365A), Color(0xFF0B1428), true, ocean = true),
    WINE("Recife ao anoitecer", Color(0xFFFFAE91), Color(0xFF244F57), Color(0xFF11282E), true, ocean = true),
    BRONZE("Costa noturna", Color(0xFFF6CA82), Color(0xFF514025), Color(0xFF241C13), true, ocean = true);

    val inspiration: String get() = when (this) {
        LAVENDER -> "Nuvens violetas e poeira estelar"
        COBALT -> "Oceanos azuis e nuvens vistas do espaço"
        PEONY -> "Verde do oxigênio e violeta do nitrogênio"
        GRAPHITE -> "Cinza mineral do solo lunar"
        APRICOT -> "Poeira avermelhada rica em óxidos de ferro"
        MIDNIGHT -> "Faixa azulada de estrelas sobre o céu escuro"
        PLUM -> "Pulsos violeta sobre fundo quase negro"
        EMBER -> "Brilho quente de uma explosão estelar"
        ONYX -> "Halo claro ao redor de um disco escuro"
        INDIGO -> "Anéis dourados sobre um céu escuro"
        OCEAN -> "Azul de águas rasas iluminadas"
        FOREST -> "Verde das pradarias submersas"
        TERRACOTTA -> "Rosa e laranja dos corais"
        JUNIPER -> "Verde-água de uma lagoa costeira"
        HONEY -> "Dourado da areia na beira d’água"
        PINE -> "Verdes densos de um bosque de algas"
        AUBERGINE -> "Tentáculos violetas sobre rocha escura"
        DEEP_TEAL -> "Azul profundo da zona sem luz solar"
        WINE -> "Coral quente sob água azul-petróleo"
        BRONZE -> "Luz âmbar refletida na costa à noite"
    }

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
    onSoundChange: (Boolean) -> Unit,
    eraserSoundEnabled: Boolean, onEraserSoundChange: (Boolean) -> Unit, pageCurlEnabled: Boolean, onPageCurlChange: (Boolean) -> Unit,
    onUpdates: () -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurações") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ocean in listOf(false, true)) {
                        Text(if (ocean) "Mar" else "Espaço", Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.titleMedium)
                        for (palette in AppPalette.entries.filter { it.ocean == ocean }.sortedBy { it.isDark }) {
                            PaletteCard(palette, palette == selected, onSelect = { onSelect(palette) },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        confirmButton = {
            Box(Modifier.fillMaxWidth()) {
                TextButton(onClick = onUpdates, modifier = Modifier.align(Alignment.Center)) { Text("Atualizações") }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterEnd)) { Text("Concluir") }
            }
        }
    )
}

@Composable
private fun PaletteCard(palette: AppPalette, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val colors = remember(palette) { palette.colors() }
    val theme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape)
        .background(if (selected) theme.secondaryContainer else theme.surfaceContainerHigh)
        .border(if (selected) 2.dp else 1.dp, if (selected) theme.primary else theme.outlineVariant, shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.width(58.dp).height(35.dp).clip(RoundedCornerShape(7.dp))
            .border(1.dp, theme.outlineVariant, RoundedCornerShape(7.dp))) {
            for (color in listOf(colors.background, colors.primaryContainer, colors.primary)) {
                Box(Modifier.weight(1f).fillMaxHeight().background(color))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(palette.title, style = MaterialTheme.typography.titleSmall)
            Text(palette.inspiration, color = theme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (selected) RadioButton(selected = true, onClick = null, modifier = Modifier.size(20.dp))
    }
}
