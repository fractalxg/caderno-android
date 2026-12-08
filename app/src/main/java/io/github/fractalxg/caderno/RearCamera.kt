package io.github.fractalxg.caderno

import android.os.SystemClock
import android.util.Rational
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
internal fun RearCameraDialog(
    owner: LifecycleOwner, scanning: Boolean, onCaptured: (String) -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val latestCapture by rememberUpdatedState(onCaptured)
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var corners by remember { mutableStateOf<List<Offset>?>(null) }
    var snapping by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var active by remember { mutableStateOf(false) }

    fun takePhoto() {
        val camera = capture ?: return
        if (snapping) return
        snapping = true
        error = null
        val name = "foto-${UUID.randomUUID()}.jpg"
        val file = cameraFile(context, name)
        camera.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                if (active) latestCapture(name) else file.delete()
            }
            override fun onError(failure: ImageCaptureException) {
                file.delete()
                snapping = false
                error = "Não foi possível salvar a foto. Tente novamente."
            }
        })
    }
    val latestTakePhoto by rememberUpdatedState(::takePhoto)

    DisposableEffect(owner, viewSize, scanning) {
        if (viewSize.width == 0 || viewSize.height == 0) return@DisposableEffect onDispose {}
        active = true
        capture = null
        corners = null
        var alive = true
        val future = ProcessCameraProvider.getInstance(context)
        val analysisThread = Executors.newSingleThreadExecutor()
        val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
        val preview = Preview.Builder().setTargetRotation(rotation).build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        val photo = ImageCapture.Builder().setTargetRotation(rotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
        val analysis = if (scanning) ImageAnalysis.Builder().setTargetRotation(rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build() else null
        var provider: ProcessCameraProvider? = null
        var lastSample = 0L
        var stableSince = 0L
        var anchor: List<Offset>? = null
        analysis?.setAnalyzer(analysisThread) { image ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (now - lastSample >= 125) {
                    lastSample = now
                    val detected = image.documentCorners()?.takeIf { points ->
                        points.all { it.x in 0.012f..0.988f && it.y in 0.012f..0.988f }
                    }
                    val reference = anchor
                    if (detected == null || reference == null ||
                        detected.indices.any { (detected[it] - reference[it]).getDistance() > 0.027f }) {
                        anchor = detected
                        stableSince = now
                    }
                    val stable = detected != null && now - stableSince >= 900
                    executor.execute {
                        if (alive && !snapping) {
                            corners = detected
                            if (stable) latestTakePhoto()
                        }
                    }
                }
            } finally {
                image.close()
            }
        }
        future.addListener({
            if (alive) {
                try {
                    val available = future.get()
                    provider = available
                    val viewport = ViewPort.Builder(Rational(viewSize.width, viewSize.height), rotation).build()
                    val group = UseCaseGroup.Builder().setViewPort(viewport).addUseCase(preview).addUseCase(photo)
                    analysis?.let { group.addUseCase(it) }
                    available.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group.build())
                    capture = photo
                } catch (_: Exception) {
                    error = "Não foi possível abrir a câmera traseira."
                }
            }
        }, executor)
        onDispose {
            alive = false
            active = false
            analysis?.clearAnalyzer()
            provider?.let { if (analysis == null) it.unbind(preview, photo) else it.unbind(preview, photo, analysis) }
            analysisThread.shutdown()
        }
    }

    Dialog(onDismissRequest = { if (!snapping) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.91f), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (scanning) "Escanear documento" else "Tirar uma foto", style = MaterialTheme.typography.titleLarge)
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black).onSizeChanged { viewSize = it }) {
                    AndroidView(factory = { previewView }, modifier = Modifier.matchParentSize())
                    val polygon = corners
                    if (polygon != null) Canvas(Modifier.matchParentSize()) {
                        val points = polygon.map { Offset(it.x * size.width, it.y * size.height) }
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        drawPath(path, Color(0x3213E6B9))
                        drawPath(path, Color(0xFF13E6B9), style = Stroke(3.dp.toPx()))
                    }
                }
                if (scanning || error != null) Text(error ?: if (corners == null) "Enquadre toda a folha."
                    else "Mantenha a folha parada para capturar.", style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = !snapping, onClick = onDismiss) { Text("Cancelar") }
                    Button(enabled = capture != null && !snapping, onClick = ::takePhoto) {
                        Text(if (snapping) "Capturando…" else "Capturar")
                    }
                }
            }
        }
    }
}

private fun ImageProxy.documentCorners(): List<Offset>? {
    val plane = planes.first()
    val crop = cropRect
    val rotation = imageInfo.rotationDegrees
    val swapped = rotation == 90 || rotation == 270
    val orientedWidth = if (swapped) crop.height() else crop.width()
    val orientedHeight = if (swapped) crop.width() else crop.height()
    val scale = 200f / maxOf(orientedWidth, orientedHeight).coerceAtLeast(1)
    val width = (orientedWidth * scale).roundToInt().coerceAtLeast(1)
    val height = (orientedHeight * scale).roundToInt().coerceAtLeast(1)
    val luminance = IntArray(width * height)
    val buffer = plane.buffer
    for (y in 0 until height) {
        for (x in 0 until width) {
            val px = x * orientedWidth / width
            val py = y * orientedHeight / height
            val sourceX = when (rotation) {
                90 -> py
                180 -> crop.width() - 1 - px
                270 -> crop.width() - 1 - py
                else -> px
            }
            val sourceY = when (rotation) {
                90 -> crop.height() - 1 - px
                180 -> crop.height() - 1 - py
                270 -> px
                else -> py
            }
            val index = (crop.top + sourceY) * plane.rowStride + (crop.left + sourceX) * plane.pixelStride
            luminance[y * width + x] = buffer.get(index).toInt() and 255
        }
    }
    return detectDocumentCorners(luminance, width, height)
}
