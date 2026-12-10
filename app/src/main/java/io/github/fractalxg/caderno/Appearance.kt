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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign

internal enum class AppPalette(val title: String, val accent: Color, val tint: Color, val background: Color, val isDark: Boolean = false, val ocean: Boolean = false) {
    LAVENDER("Nebulosa", Color(0xFF564467), Color(0xFFE1D5F0), Color(0xFFF3F0F6)),
    COBALT("Órbita", Color(0xFF304F9E), Color(0xFFDCE3FF), Color(0xFFF2F5FF)),
    PEONY("Aurora", Color(0xFF853D64), Color(0xFFFAD8E8), Color(0xFFFFF3F8)),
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
    INDIGO("Saturno", Color(0xFFC3BFFF), Color(0xFF3F3769), Color(0xFF1D1934), true),
    PINE("Floresta de algas", Color(0xFFA6D8B1), Color(0xFF244737), Color(0xFF101F19), true, ocean = true),
    AUBERGINE("Anêmona", Color(0xFFE4B4DF), Color(0xFF54314E), Color(0xFF271626), true, ocean = true),
    DEEP_TEAL("Abismo", Color(0xFF8ED9E2), Color(0xFF164650), Color(0xFF0B2026), true, ocean = true),
    WINE("Recife", Color(0xFFFFADB8), Color(0xFF5C2837), Color(0xFF29151C), true, ocean = true),
    BRONZE("Costa noturna", Color(0xFFF6CA82), Color(0xFF514025), Color(0xFF241C13), true, ocean = true);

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
    var showDark by rememberSaveable { mutableStateOf(selected.isDark) }
    var showOcean by rememberSaveable { mutableStateOf(selected.ocean) }
    val visiblePalettes = remember(showDark, showOcean) { AppPalette.entries.filter { it.isDark == showDark && it.ocean == showOcean } }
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
                Text("Paletas", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showDark, onClick = { showDark = false }, label = { Text("Claras") })
                    FilterChip(selected = showDark, onClick = { showDark = true }, label = { Text("Escuras") })
                }
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showOcean, onClick = { showOcean = false }, label = { Text("Espaço") })
                    FilterChip(selected = showOcean, onClick = { showOcean = true }, label = { Text("Mar") })
                }
                Column(Modifier.selectableGroup().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in visiblePalettes.chunked(2)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (palette in row) {
                                PaletteCard(palette, palette == selected, onSelect = { onSelect(palette) },
                                    modifier = Modifier.weight(1f))
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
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
    Column(
        modifier.clip(shape)
            .background(if (selected) theme.secondaryContainer else theme.surfaceContainerHigh)
            .border(if (selected) 2.dp else 1.dp, if (selected) theme.primary else theme.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(9.dp)).background(colors.background)) {
            Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth().height(22.dp).background(colors.primaryContainer, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth(0.55f).height(3.dp).background(colors.onPrimaryContainer, CircleShape))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(15.dp).background(colors.surfaceContainer, RoundedCornerShape(5.dp)))
                    Box(Modifier.weight(0.55f).height(15.dp).background(colors.primary, RoundedCornerShape(5.dp)))
                }
            }
            if (selected) {
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(19.dp).background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text("✓", color = colors.onPrimary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text(palette.title, Modifier.padding(top = 6.dp, bottom = 3.dp),
            color = if (selected) theme.onSecondaryContainer else theme.onSurface,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    }
}