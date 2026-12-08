package io.github.fractalxg.caderno

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun cameraFile(context: Context, name: String): File =
    File(File(context.cacheDir, "camera-captures").apply { mkdirs() }, name)

internal fun cameraUri(context: Context, name: String): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.updates", cameraFile(context, name))

@Composable
internal fun PhotoReviewDialog(
    name: String, importer: SourceImporter, onImport: (List<Offset>?) -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var scanning by rememberSaveable(name) { mutableStateOf(false) }
    var savedCorners by rememberSaveable(name) { mutableStateOf<FloatArray?>(null) }
    val photo by produceState<Result<Bitmap>?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { importer.readPhoto(cameraUri(context, name)) } }
    }
    val bitmap = photo?.getOrNull()
    val recommendedCorners by produceState<List<Offset>?>(null, bitmap, scanning) {
        if (bitmap != null && scanning) {
            value = withContext(Dispatchers.Default) { detectDocumentCorners(bitmap) }
        }
    }
    val corners = savedCorners?.toList()?.chunked(2)?.map { Offset(it[0], it[1]) }
        ?: recommendedCorners.orEmpty()
    val preview = remember(bitmap) { bitmap?.asImageBitmap() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (scanning) "Escanear documento" else "Revisar foto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    photo?.isFailure == true -> Text("Não foi possível abrir a foto.")
                    bitmap == null || preview == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> {
                        if (scanning) {
                            Text("Arraste os quatro pontos até as bordas do papel. A área marcada será endireitada.")
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                            val aspect = bitmap.width.toFloat() / bitmap.height
                            val fitWidth = minOf(maxWidth, maxHeight * aspect)
                            Box(Modifier.width(fitWidth).aspectRatio(aspect)
                                .align(androidx.compose.ui.Alignment.Center)) {
                                Image(preview, "Foto capturada", Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                                if (scanning && corners.size == 4) {
                                    DocumentHandles(corners) { points ->
                                        savedCorners = points.flatMap { listOf(it.x, it.y) }.toFloatArray()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (scanning) {
                TextButton(enabled = bitmap != null && validDocumentCorners(corners),
                    onClick = { onImport(corners) }) { Text("Adicionar escaneado") }
            } else {
                TextButton(enabled = bitmap != null, onClick = { scanning = true }) { Text("Escanear") }
            }
        },
        dismissButton = {
            if (!scanning) {
                TextButton(onClick = onDismiss) { Text("Cancelar") }
                TextButton(enabled = bitmap != null, onClick = { onImport(null) }) { Text("Usar foto") }
            } else {
                TextButton(onClick = { scanning = false }) { Text("Voltar") }
            }
        }
    )
}

@Composable
private fun BoxScope.DocumentHandles(corners: List<Offset>, onChange: (List<Offset>) -> Unit) {
    val latestCorners by rememberUpdatedState(corners)
    val latestChange by rememberUpdatedState(onChange)
    Canvas(Modifier.matchParentSize().pointerInput(Unit) {
        var selected = -1
        detectDragGestures(
            onDragStart = { start ->
                val nearest = latestCorners.indices.minBy { index ->
                    val point = latestCorners[index]
                    (start - Offset(point.x * size.width, point.y * size.height)).getDistance()
                }
                val point = latestCorners[nearest]
                selected = if ((start - Offset(point.x * size.width, point.y * size.height)).getDistance() <= 40.dp.toPx()) nearest else -1
            }
        ) { change, _ ->
            if (selected >= 0) {
                change.consume()
                val point = Offset((change.position.x / size.width).coerceIn(0f, 1f),
                    (change.position.y / size.height).coerceIn(0f, 1f))
                latestChange(latestCorners.toMutableList().apply { set(selected, point) })
            }
        }
    }) {
        val quad = corners.map { Offset(it.x * size.width, it.y * size.height) }
        val path = Path().apply {
            moveTo(quad.first().x, quad.first().y)
            quad.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        val color = if (validDocumentCorners(corners)) Color(0xFF14F3C9) else Color(0xFFFF745D)
        drawPath(path, Color.Black, style = Stroke(4.dp.toPx()))
        drawPath(path, color, style = Stroke(2.dp.toPx()))
        quad.forEach {
            drawCircle(Color.Black, 9.dp.toPx(), it)
            drawCircle(color, 6.dp.toPx(), it)
        }
    }
}
