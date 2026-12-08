package io.github.fractalxg.caderno

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    name: String, importer: SourceImporter, onImport: () -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val result by produceState<Result<ImageBitmap>?>(null, name) {
        value = withContext(Dispatchers.IO) {
            runCatching { importer.readPhoto(cameraUri(context, name)).asImageBitmap() }
        }
    }
    val image = result?.getOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revisar foto") },
        text = {
            when {
                image != null -> Image(image, "Foto capturada", Modifier.fillMaxWidth().heightIn(max = 420.dp))
                result?.isFailure == true -> Text("Não foi possível abrir a foto.")
                else -> LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = image != null, onClick = onImport) { Text("Usar foto") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
