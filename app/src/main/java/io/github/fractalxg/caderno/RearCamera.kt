package io.github.fractalxg.caderno

import android.util.Rational
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@Composable
internal fun RearCameraDialog(
    owner: LifecycleOwner, onCaptured: (String) -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val latestCapture by rememberUpdatedState(onCaptured)
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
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

    DisposableEffect(owner, viewSize) {
        if (viewSize.width == 0 || viewSize.height == 0) return@DisposableEffect onDispose {}
        active = true
        capture = null
        var alive = true
        val future = ProcessCameraProvider.getInstance(context)
        val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
        val preview = Preview.Builder().setTargetRotation(rotation).build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        val photo = ImageCapture.Builder().setTargetRotation(rotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
        var provider: ProcessCameraProvider? = null
        future.addListener({
            if (alive) {
                try {
                    val available = future.get()
                    provider = available
                    val viewport = ViewPort.Builder(Rational(viewSize.width, viewSize.height), rotation).build()
                    val group = UseCaseGroup.Builder().setViewPort(viewport).addUseCase(preview).addUseCase(photo)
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
            provider?.unbind(preview, photo)
        }
    }

    Dialog(onDismissRequest = { if (!snapping) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.91f), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tirar uma foto", style = MaterialTheme.typography.titleLarge)
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black).onSizeChanged { viewSize = it }) {
                    AndroidView(factory = { previewView }, modifier = Modifier.matchParentSize())
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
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
