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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun cameraFile(context: Context, name: String): File =
    File(File(context.cacheDir, "camera-captures").apply { mkdirs() }, name)

internal fun cameraUri(context: Context, name: String): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.updates", cameraFile(context, name))

private enum class PhotoReviewMode { PHOTO, SCANNED, CORNERS }
private data class ScanPreview(val corners: List<Offset>, val image: Result<Bitmap>)

@Composable
internal fun PhotoReviewDialog(
    name: String, importer: SourceImporter, autoScan: Boolean = false, onImport: (List<Offset>?) -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var mode by rememberSaveable(name) { mutableStateOf(if (autoScan) PhotoReviewMode.SCANNED else PhotoReviewMode.PHOTO) }
    var savedCorners by rememberSaveable(name) { mutableStateOf<FloatArray?>(null) }
    val photo by produceState<Result<Bitmap>?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { importer.readPhoto(cameraUri(context, name)) } }
    }
    val bitmap = photo?.getOrNull()
    val corners = remember(savedCorners) {
        savedCorners?.toList()?.chunked(2)?.map { Offset(it[0], it[1]) }
    }
    val corrected by produceState<ScanPreview?>(null, bitmap, mode, savedCorners) {
        value = null
        if (bitmap != null && mode == PhotoReviewMode.SCANNED) {
            val result = withContext(Dispatchers.Default) {
                (corners ?: detectDocumentCorners(bitmap))?.let { detected ->
                    ScanPreview(detected, runCatching { flattenDocument(bitmap, detected) })
                }
            }
            if (result == null) mode = PhotoReviewMode.CORNERS else value = result
        }
    }
    val shown = if (mode == PhotoReviewMode.SCANNED) corrected?.image?.getOrNull() else bitmap
    val preview = remember(shown) { shown?.asImageBitmap() }

    val largePreview = mode != PhotoReviewMode.PHOTO
    val maxPreviewHeight = if (largePreview) (LocalConfiguration.current.screenHeightDp * 0.69f).dp else 360.dp
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = if (largePreview) Modifier.fillMaxWidth(0.96f) else Modifier,
        properties = DialogProperties(usePlatformDefaultWidth = !largePreview),
        title = { Text(when (mode) {
            PhotoReviewMode.PHOTO -> "Revisar foto"
            PhotoReviewMode.SCANNED -> "Documento escaneado"
            PhotoReviewMode.CORNERS -> "Ajustar cantos"
        }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    photo?.isFailure == true -> Text("Não foi possível abrir a foto.")
                    corrected?.image?.isFailure == true && mode == PhotoReviewMode.SCANNED ->
                        Text("Não foi possível corrigir a perspectiva. Ajuste os cantos e tente de novo.")
                    shown == null || preview == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> {
                        if (mode == PhotoReviewMode.CORNERS) {
                            Text(if (corners == null) "As bordas não foram encontradas. Arraste os quatro pontos até os cantos do papel."
                                else "Arraste os quatro pontos até os cantos do papel.")
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = maxPreviewHeight)) {
                            val aspect = shown.width.toFloat() / shown.height
                            val fitWidth = minOf(maxWidth, maxHeight * aspect)
                            Box(Modifier.width(fitWidth).aspectRatio(aspect)
                                .align(androidx.compose.ui.Alignment.Center)) {
                                Image(preview, if (mode == PhotoReviewMode.SCANNED) "Documento corrigido" else "Foto capturada",
                                    Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                                if (mode == PhotoReviewMode.CORNERS) {
                                    DocumentHandles(corners ?: defaultDocumentCorners) { points ->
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
            when (mode) {
                PhotoReviewMode.PHOTO -> TextButton(enabled = bitmap != null,
                    onClick = { mode = PhotoReviewMode.SCANNED }) { Text("Escanear") }
                PhotoReviewMode.SCANNED -> TextButton(enabled = shown != null && corrected != null,
                    onClick = { corrected?.let { onImport(it.corners) } }) { Text("Adicionar escaneado") }
                PhotoReviewMode.CORNERS -> TextButton(
                    enabled = bitmap != null && validDocumentCorners(corners ?: defaultDocumentCorners),
                    onClick = {
                        if (corners == null) savedCorners = defaultDocumentCorners.flatMap { listOf(it.x, it.y) }.toFloatArray()
                        mode = PhotoReviewMode.SCANNED
                    }) { Text("Prévia") }
            }
        },
        dismissButton = {
            when (mode) {
                PhotoReviewMode.PHOTO -> {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    TextButton(enabled = bitmap != null, onClick = { onImport(null) }) { Text("Usar foto") }
                }
                PhotoReviewMode.SCANNED -> {
                    TextButton(onClick = { mode = PhotoReviewMode.PHOTO }) { Text("Voltar") }
                    TextButton(enabled = corrected != null, onClick = {
                        corrected?.let { savedCorners = it.corners.flatMap { corner -> listOf(corner.x, corner.y) }.toFloatArray() }
                        mode = PhotoReviewMode.CORNERS
                    }) { Text("Ajustar cantos") }
                }
                PhotoReviewMode.CORNERS ->
                    TextButton(onClick = { mode = PhotoReviewMode.PHOTO }) { Text("Voltar") }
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