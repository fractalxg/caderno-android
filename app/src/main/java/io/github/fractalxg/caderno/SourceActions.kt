package io.github.fractalxg.caderno

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun SourceActions(noteId: String, open: Boolean, onDismiss: () -> Unit, onImport: (List<PageSource>) -> Unit) {
    val context = LocalContext.current
    val importer = remember(context, noteId) { SourceImporter(context.applicationContext, noteId) }
    val scope = rememberCoroutineScope()
    val latestImport by rememberUpdatedState(onImport)
    var web by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun save(work: suspend () -> List<PageSource>) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                latestImport(work())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = (failure as? IOException)?.message ?: "Não foi possível importar esta fonte."
            } finally {
                busy = false
            }
        }
    }

    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) save { importer.import(uri) }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Adicionar fonte") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        onDismiss()
                        document.launch(arrayOf("image/*"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Imagem") }
                    OutlinedButton(onClick = {
                        onDismiss()
                        document.launch(arrayOf("application/pdf", "text/*", "application/csv"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Arquivo PDF ou texto") }
                    OutlinedButton(onClick = { onDismiss(); web = true },
                        modifier = Modifier.fillMaxWidth()) { Text("Página web") }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
        )
    }
    if (web) {
        WebSourceDialog(onDismiss = { web = false }, onCapture = { bitmap, title ->
            web = false
            save { importer.capture(bitmap, title) }
        })
    }
    if (busy) {
        AlertDialog(onDismissRequest = {}, title = { Text("Importando fonte") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
    }
    if (message != null) {
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Falha na importação") },
            text = { Text(message.orEmpty()) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("Entendi") } })
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebSourceDialog(onDismiss: () -> Unit, onCapture: (Bitmap, String) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var browser by remember { mutableStateOf<WebView?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.88f)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Página web", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = address, onValueChange = { address = it }, label = { Text("Endereço HTTPS") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Button(onClick = {
                    val raw = address.trim()
                    val candidate = if (raw.contains("://")) raw else "https://$raw"
                    val uri = Uri.parse(candidate)
                    if (!uri.isWebSource()) {
                        error = "Digite um endereço HTTPS válido."
                    } else {
                        error = null
                        loaded = false
                        loading = true
                        browser?.loadUrl(candidate)
                    }
                }, enabled = address.isNotBlank() && browser != null) { Text("Abrir") }

                if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                else Text("Role até o trecho que quiser colocar na nota.",
                    style = MaterialTheme.typography.bodySmall)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                    !request.url.isWebSource()

                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    loaded = false
                                    loading = true
                                    error = null
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    loaded = error == null && Uri.parse(url).isWebSource()
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                                    if (request.isForMainFrame) {
                                        loaded = false
                                        loading = false
                                        error = "Não foi possível abrir a página."
                                    }
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest,
                                                                 response: WebResourceResponse) {
                                    if (request.isForMainFrame) {
                                        loaded = false
                                        loading = false
                                        error = "A página retornou um erro (${response.statusCode})."
                                    }
                                }
                            }
                            browser = this
                        }
                    },
                    onRelease = { view ->
                        view.stopLoading()
                        view.destroy()
                    }
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    TextButton(enabled = loaded, onClick = {
                        val view = browser ?: return@TextButton
                        if (view.width < 1 || view.height < 1) return@TextButton
                        val scale = minOf(1f, 1800f / maxOf(view.width, view.height))
                        val bitmap = Bitmap.createBitmap((view.width * scale).roundToInt().coerceAtLeast(1),
                            (view.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(android.graphics.Color.WHITE)
                        canvas.scale(scale, scale)
                        canvas.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat())
                        view.draw(canvas)
                        val title = view.title?.takeIf(String::isNotBlank)
                            ?: Uri.parse(view.url.orEmpty()).host ?: "Página web"
                        onCapture(bitmap, title.take(120))
                    }) { Text("Inserir trecho") }
                }
            }
        }
    }
}

private fun Uri.isWebSource(): Boolean =
    scheme.equals("https", ignoreCase = true) && !host.isNullOrBlank() && userInfo == null
