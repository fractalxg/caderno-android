package io.github.fractalxg.caderno

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val spectrum = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
private val presets = listOf(
    "Preto" to 0xFF232321.toInt(), "Vermelho" to 0xFFD6293E.toInt(), "Amarelo" to 0xFFF8C01F.toInt(),
    "Verde" to 0xFF198A58.toInt(), "Azul" to 0xFF245DCC.toInt(), "Roxo" to 0xFF813AB2.toInt()
)

@Composable
internal fun InkColorDialog(kind: BrushKind, initial: Int, onApply: (Int) -> Unit, onDismiss: () -> Unit) {
    val initialHsv = remember(initial) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2]) }
    val color = Color.hsv(hue, saturation, brightness)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cor · " + kind.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                ColorWheel(hue, saturation, brightness) { angle, intensity ->
                    hue = angle
                    saturation = intensity
                    if (brightness < 0.3f) brightness = 0.78f
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(color, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .semantics { contentDescription = "Prévia da cor" })
                    Column(Modifier.weight(1f)) {
                        Text("Luminosidade", style = MaterialTheme.typography.labelMedium)
                        Slider(brightness, { brightness = it }, modifier = Modifier.semantics {
                            contentDescription = "Luminosidade"
                        })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for ((name, value) in presets) {
                        val swatch = Color(value)
                        Box(Modifier.size(34.dp).clickable {
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(value, hsv)
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                        }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(24.dp).background(swatch, CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(color.toArgb()) }) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ColorWheel(hue: Float, saturation: Float, brightness: Float, onPick: (Float, Float) -> Unit) {
    val select by rememberUpdatedState(onPick)
    Canvas(
        Modifier.size(208.dp).semantics { contentDescription = "Roda de cores" }.pointerInput(Unit) {
            fun pick(point: Offset) {
                val origin = Offset(size.width / 2f, size.height / 2f)
                val delta = point - origin
                val radius = minOf(size.width, size.height) / 2f - 8.dp.toPx()
                if (radius <= 0f) return
                val angle = ((atan2(delta.y, delta.x) * 180f / PI.toFloat()) + 360f) % 360f
                select(angle, (delta.getDistance() / radius).coerceIn(0f, 1f))
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                pick(down.position)
                down.consume()
                do {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    pick(pointer.position)
                    pointer.consume()
                } while (pointer.pressed)
            }
        }
    ) {
        val radius = minOf(size.width, size.height) / 2f - 8.dp.toPx()
        if (radius <= 0f) return@Canvas
        drawCircle(Brush.sweepGradient(spectrum, center), radius, center)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, radius),
            radius, center)
        drawCircle(Color.Black.copy(alpha = 1f - brightness), radius, center)
        val angle = hue * PI.toFloat() / 180f
        val marker = center + Offset(cos(angle), sin(angle)) * (radius * saturation)
        drawCircle(Color.White, 7.dp.toPx(), marker, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black, 8.dp.toPx(), marker, style = Stroke(1.dp.toPx()))
    }
}
