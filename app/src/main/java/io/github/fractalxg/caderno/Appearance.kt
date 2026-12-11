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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class AppPalette(val title: String, val accent: Color, val tint: Color, val background: Color, val isDark: Boolean = false, val ocean: Boolean = false) {
    LAVENDER("Nebulosa", Color(0xFF6750A4), Color(0xFFE5D9FC), Color(0xFFF8F3FF)),
    COBALT("Terra em órbita", Color(0xFF255D99), Color(0xFFC5E4FA), Color(0xFFECF7FF)),
    PEONY("Aurora", Color(0xFF246B53), Color(0xFFD5E3C2), Color(0xFFF2FAE9)),
    GRAPHITE("Lua", Color(0xFF4C545D), Color(0xFFD9DFE3), Color(0xFFF1F4F5)),
    APRICOT("Marte", Color(0xFF9B432D), Color(0xFFF8C8B3), Color(0xFFFFF2EA)),
    OCEAN("Maré", Color(0xFF007E92), Color(0xFFBAF0F3), Color(0xFFE9FAFB), ocean = true),
    FOREST("Erva-marinha", Color(0xFF516A25), Color(0xFFDCE8AE), Color(0xFFF5F8E7), ocean = true),
    TERRACOTTA("Coral", Color(0xFFAD3154), Color(0xFFFCCBDA), Color(0xFFFFF0F4), ocean = true),
    JUNIPER("Laguna", Color(0xFF00735E), Color(0xFFB4E9CE), Color(0xFFEAFBF3), ocean = true),
    HONEY("Areia", Color(0xFF846000), Color(0xFFFFE3A0), Color(0xFFFFF9E9), ocean = true),
    MIDNIGHT("Via Láctea", Color(0xFF9CAEFF), Color(0xFF2B356C), Color(0xFF121633), true),
    PLUM("Pulsar", Color(0xFFCE94FA), Color(0xFF4D2266), Color(0xFF231234), true),
    EMBER("Supernova", Color(0xFFFF9678), Color(0xFF6A2623), Color(0xFF351618), true),
    ONYX("Eclipse", Color(0xFFF0F2FF), Color(0xFF323746), Color(0xFF161820), true),
    INDIGO("Saturno", Color(0xFFFFE0A9), Color(0xFF513842), Color(0xFF27202D), true),
    PINE("Floresta de algas", Color(0xFF9CDA86), Color(0xFF264D26), Color(0xFF102415), true, ocean = true),
    AUBERGINE("Anêmona", Color(0xFFFFA1CB), Color(0xFF5F264A), Color(0xFF35152B), true, ocean = true),
    DEEP_TEAL("Abismo", Color(0xFF67C6FF), Color(0xFF123E63), Color(0xFF091B30), true, ocean = true),
    WINE("Recife ao anoitecer", Color(0xFFFFA495), Color(0xFF245A58), Color(0xFF092F2D), true, ocean = true),
    BRONZE("Costa noturna", Color(0xFF7FE3D4), Color(0xFF234B55), Color(0xFF12272E), true, ocean = true);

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
            for (finish in CoverFinish.entries) {
                val color = finish.color(palette)
                Box(Modifier.weight(1f).fillMaxHeight().background(color))
            }
        }
        Text(palette.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        if (selected) RadioButton(selected = true, onClick = null, modifier = Modifier.size(20.dp))
    }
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
