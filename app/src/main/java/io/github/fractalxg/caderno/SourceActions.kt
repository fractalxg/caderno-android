package io.github.fractalxg.caderno

import android.annotation.SuppressLint
import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

@Composable
internal fun SourceActions(noteId: String, open: Boolean, onDismiss: () -> Unit, onImport: (List<PageSource>) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val importer = remember(context, noteId) { SourceImporter(context.applicationContext, noteId) }
    val scope = rememberCoroutineScope()
    val latestImport by rememberUpdatedState(onImport)
    var web by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pickedDocument by rememberSaveable { mutableStateOf<String?>(null) }
    var pdfInfo by remember { mutableStateOf<PdfInfo?>(null) }
    var preparingScanner by remember { mutableStateOf(false) }
    var scannerUnavailable by remember { mutableStateOf(false) }
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    var scanPages by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var scannerActive by rememberSaveable { mutableStateOf(false) }
    var stagingScans by remember { mutableStateOf(false) }
    var reviewCamera by rememberSaveable { mutableStateOf<String?>(null) }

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

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraOpen = true
        else message = "Permita o acesso à câmera para tirar uma foto."
    }
    fun openCamera() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraOpen = true
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }
    val owner = activity as? LifecycleOwner
    if (owner != null && cameraOpen) {
        RearCameraDialog(owner, onCaptured = { name ->
            cameraOpen = false
            reviewCamera = name
        }, onDismiss = { cameraOpen = false })
    }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        scannerActive = false
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            if (pages.isEmpty()) message = "O scanner não retornou páginas."
            else {
                stagingScans = true
                scope.launch {
                    try {
                        val files = importer.stageScans(pages.map { it.imageUri })
                        scanPages = ArrayList(scanPages + files)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        message = "Não foi possível preparar as páginas escaneadas."
                    } finally {
                        stagingScans = false
                    }
                }
            }
        } else if (result.data?.hasExtra(ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true) {
            scannerUnavailable = true
        }
    }
    fun openScanner() {
        val host = activity
        if (host == null || preparingScanner || scannerActive || stagingScans) return
        preparingScanner = true
        scope.launch {
            try {
                val options = GmsDocumentScannerOptions.Builder()
                    .setGalleryImportAllowed(true)
                    .setPageLimit(if (scanPages.isEmpty()) 12 else 1)
                    .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                    .build()
                val scanner = GmsDocumentScanning.getClient(options)
                val request = suspendCancellableCoroutine<IntentSenderRequest> { continuation ->
                    scanner.getStartScanIntent(host)
                        .addOnSuccessListener { sender ->
                            if (continuation.isActive) continuation.resume(IntentSenderRequest.Builder(sender).build())
                        }
                        .addOnFailureListener { failure ->
                            if (continuation.isActive) continuation.resumeWithException(failure)
                        }
                        .addOnCanceledListener { continuation.cancel() }
                }
                scannerActive = true
                scanLauncher.launch(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                scannerActive = false
                scannerUnavailable = true
            } finally {
                preparingScanner = false
            }
        }
    }

    if (scanPages.isNotEmpty()) {
        ScanReviewDialog(scanPages, importer, busy || preparingScanner || scannerActive || stagingScans,
            onAdd = ::openScanner,
            onDiscard = {
                val discarded = scanPages
                scanPages = arrayListOf()
                scope.launch(Dispatchers.IO) { importer.discardScans(discarded) }
            },
            onAdvance = {
                val selected = scanPages
                save {
                    val imported = importer.importScannedPages(selected)
                    scanPages = arrayListOf()
                    scope.launch(Dispatchers.IO) { importer.discardScans(selected) }
                    imported
                }
            })
    }
    reviewCamera?.let { name ->
        PhotoReviewDialog(name, importer, onImport = {
            reviewCamera = null
            save {
                try {
                    importer.importPhoto(cameraUri(context, name))
                } finally {
                    cameraFile(context, name).delete()
                }
            }
        }, onDismiss = {
            reviewCamera = null
            cameraFile(context, name).delete()
        })
    }

    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pickedDocument = uri.toString()
    }
    LaunchedEffect(pickedDocument) {
        val uri = pickedDocument?.let(Uri::parse) ?: return@LaunchedEffect
        pdfInfo = null
        busy = true
        try {
            val info = importer.inspectPdf(uri)
            if (info == null) {
                latestImport(importer.import(uri))
                pickedDocument = null
            } else {
                pdfInfo = info
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            pickedDocument = null
            message = (failure as? IOException)?.message ?: "Não foi possível importar esta fonte."
        } finally {
            busy = false
        }
    }
    pdfInfo?.let { info ->
        PdfPagesDialog(info, onSelect = { pages ->
            val uri = pickedDocument?.let(Uri::parse)
            pdfInfo = null
            pickedDocument = null
            if (uri != null) save { importer.import(uri, pages) }
        }, onDismiss = { pdfInfo = null; pickedDocument = null })
    }
    if (open) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(painterResource(R.drawable.ic_add_source), contentDescription = null) },
            title = { Text("Adicionar fonte") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        onDismiss()
                        document.launch(arrayOf("image/*"))
                    }, modifier = Modifier.fillMaxWidth()) { SourceOption(R.drawable.ic_source_image, "Imagem") }
                    OutlinedButton(onClick = {
                        onDismiss()
                        openScanner()
                    }, modifier = Modifier.fillMaxWidth()) { SourceOption(R.drawable.ic_source_scan, "Escanear documento") }
                    OutlinedButton(onClick = {
                        onDismiss()
                        openCamera()
                    }, modifier = Modifier.fillMaxWidth()) { SourceOption(R.drawable.ic_source_camera, "Tirar uma foto") }
                    OutlinedButton(onClick = {
                        onDismiss()
                        document.launch(arrayOf("application/pdf", "text/*", "application/csv"))
                    }, modifier = Modifier.fillMaxWidth()) { SourceOption(R.drawable.ic_source_file, "Arquivo PDF ou texto") }
                    OutlinedButton(onClick = { onDismiss(); web = true },
                        modifier = Modifier.fillMaxWidth()) { SourceOption(R.drawable.ic_source_web, "Página web") }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
        )
    }
    if (web) {
        var pending by rememberSaveable(noteId) { mutableStateOf(arrayListOf<PageSource>()) }
        var discard by remember { mutableStateOf(false) }
        WebSourceDialog(
            onDismiss = { if (pending.isEmpty()) web = false else discard = true },
            count = pending.size,
            onConfirm = {
                web = false
                latestImport(pending)
            },
            onCapture = { bitmap, title ->
                val captured = importer.capture(bitmap, title)
                pending = ArrayList(pending + captured)
            }
        )
        if (discard) {
            AlertDialog(onDismissRequest = { discard = false },
                title = { Text("Descartar os trechos capturados?") },
                confirmButton = {
                    TextButton(onClick = {
                        web = false
                        val files = pending
                        scope.launch(Dispatchers.IO) {
                            val directory = sourceDirectory(context, noteId)
                            files.forEach { java.io.File(directory, it.file).delete() }
                        }
                    }) { Text("Descartar") }
                },
                dismissButton = {
                    TextButton(onClick = { discard = false }) { Text("Continuar") }
                })
        }
    }
    if ((preparingScanner || stagingScans) && scanPages.isEmpty()) {
        AlertDialog(onDismissRequest = {}, title = { Text("Preparando scanner") },
            text = { Column {
                Text(if (stagingScans) "Preparando as páginas para revisão." else "Na primeira vez, o Google Play Services pode baixar o scanner.")
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            } }, confirmButton = {})
    }
    if (scannerUnavailable) {
        AlertDialog(onDismissRequest = { scannerUnavailable = false }, title = { Text("Scanner indisponível") },
            text = { Text("Não foi possível abrir o scanner do Google Play Services. Tente novamente.") },
            confirmButton = { TextButton(onClick = { scannerUnavailable = false }) { Text("Fechar") } })
    }
    if (busy && scanPages.isEmpty()) {
        AlertDialog(onDismissRequest = {}, title = { Text("Importando fonte") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
    }
    if (message != null) {
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Falha na importação") },
            text = { Text(message.orEmpty()) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("Entendi") } })
    }
}

@Composable
private fun WebSourceDialog(
    onDismiss: () -> Unit, count: Int, onConfirm: () -> Unit,
    onCapture: suspend (Bitmap, String) -> Unit
) {
    var address by rememberSaveable { mutableStateOf("") }
    var openedAddress by rememberSaveable { mutableStateOf<String?>(null) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val store = remember(context) { WebSourceHistory(context.applicationContext) }
    var history by remember(store) { mutableStateOf(store.load()) }
    val suggestions = history.filter { entry ->
        val words = address.webSearchKey().split(' ').filter(String::isNotBlank)
        val search = (entry.title + " " + entry.url).webSearchKey()
        words.all(search::contains)
    }.take(5)
    val url = openedAddress
    if (url == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(painterResource(R.drawable.ic_source_web), contentDescription = null) },
            title = { Text("Abrir página web") },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; invalid = false },
                    label = { Text("Endereço do site") },
                    placeholder = { Text("https://exemplo.com") },
                    supportingText = { if (invalid) Text("Digite um domínio HTTPS ou escolha um site do histórico.") },
                    singleLine = true,
                    isError = invalid,
                    modifier = Modifier.fillMaxWidth()
                )
                if (suggestions.isNotEmpty()) {
                    Text(if (address.isBlank()) "Visitados recentemente" else "Sugestões",
                        Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
                    for (entry in suggestions) {
                        TextButton(onClick = {
                            address = entry.url
                            invalid = false
                            openedAddress = entry.url
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(entry.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(entry.url, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                }
            },
            confirmButton = {
                TextButton(enabled = address.isNotBlank(), onClick = {
                    val raw = address.trim()
                    val candidate = if (raw.contains("://")) raw else "https://$raw"
                    val hostMatch = suggestions.firstOrNull { entry ->
                        Uri.parse(entry.url).host?.removePrefix("www.").equals(raw.removePrefix("www."), ignoreCase = true)
                    }
                    val partialMatch = suggestions.singleOrNull()?.takeIf { entry ->
                        !raw.contains("://") &&
                            entry.url.substringAfter("://").startsWith(raw, ignoreCase = true)
                    }
                    val target = hostMatch?.url ?: partialMatch?.url
                        ?: candidate.takeIf { Uri.parse(it).isValidWebAddress() }
                        ?: suggestions.singleOrNull()?.url
                    if (target == null) invalid = true else openedAddress = target
                }) { Text("Abrir") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
        )
    } else {
        WebSourcePreview(url, onAddress = { openedAddress = null }, onDismiss = onDismiss,
            onVisit = { visited ->
                history = (listOf(visited) + history.filterNot { it.url == visited.url }).take(32)
                store.save(history)
            }, count = count, onConfirm = onConfirm, onCapture = onCapture)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebSourcePreview(
    url: String, onAddress: () -> Unit, onDismiss: () -> Unit, onVisit: (WebVisit) -> Unit,
    count: Int, onConfirm: () -> Unit, onCapture: suspend (Bitmap, String) -> Unit
) {
    var loading by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var browser by remember { mutableStateOf<WebView?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val latestVisit by rememberUpdatedState(onVisit)
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = { if (!capturing) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.88f)
        ) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(onClick = onAddress, enabled = !capturing) { Text("Editar endereço") }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(enabled = loaded && !capturing, onClick = { browser?.zoomOut() },
                        contentPadding = PaddingValues(horizontal = 12.dp)) { Text("−") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(enabled = loaded && !capturing, onClick = { browser?.zoomIn() },
                        contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+") }
                }
                if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                else Text(when (count) {
                    0 -> "Role ou dê zoom para enquadrar o trecho."
                    1 -> "1 trecho capturado. Capture outro ou confirme."
                    else -> "$count trechos capturados. Capture outro ou confirme."
                },
                    style = MaterialTheme.typography.bodySmall)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                    AndroidView(
                        modifier = Modifier.align(Alignment.Center).aspectRatio(PaperAspectRatio).clipToBounds(),
                        factory = { context ->
                            WebView(context).apply {
                                settings.useWideViewPort = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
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
                                        view.adjustColmiGallery()
                                        if (loaded && view.url == url) {
                                            val title = view.title?.takeIf(String::isNotBlank)
                                                ?: Uri.parse(url).host ?: url
                                            latestVisit(WebVisit(url, title.take(120)))
                                        }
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
                                addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                                    if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                                        adjustColmiGallery()
                                    }
                                }
                                browser = this
                                loadUrl(url)
                            }
                        },
                        onRelease = { view ->
                            view.stopLoading()
                            view.destroy()
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss, enabled = !capturing) { Text("Cancelar") }
                    FilledTonalButton(enabled = loaded && !capturing,
                        contentPadding = PaddingValues(horizontal = 12.dp), onClick = {
                        val view = browser ?: return@FilledTonalButton
                        val window = dialogWindow ?: run {
                            error = "Não foi possível acessar a prévia da página."
                            return@FilledTonalButton
                        }
                        capturing = true
                        error = null
                        scope.launch {
                            try {
                                val bitmap = captureVisibleWebPage(window, view)
                                if (bitmap == null) {
                                    error = "A captura ficou em branco. Role até o conteúdo e tente de novo."
                                } else {
                                    val title = view.title?.takeIf(String::isNotBlank)
                                        ?: Uri.parse(view.url.orEmpty()).host ?: "Página web"
                                    onCapture(bitmap, title.take(120))
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = (failure as? IOException)?.message ?: "Não foi possível capturar o trecho."
                            } finally {
                                capturing = false
                            }
                        }
                    }) { Text(if (capturing) "Capturando…" else "Capturar") }
                    Button(enabled = count > 0 && !capturing, onClick = onConfirm,
                        contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Confirmar") }
                }
            }
        }
    }
}

private fun Uri.isWebSource(): Boolean =
    scheme.equals("https", ignoreCase = true) && !host.isNullOrBlank() && userInfo == null
private suspend fun captureVisibleWebPage(window: Window, view: WebView): Bitmap? {
    withTimeoutOrNull(2500) {
        suspendCancellableCoroutine<Unit> { continuation ->
            view.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            })
        }
    } ?: return null

    // PixelCopy reads the compositor's latest window frame, so wait for the ready WebView to draw.
    view.invalidate()
    repeat(2) { withFrameNanos { } }
    repeat(2) {
        val bitmap = copyWebViewPixels(window, view)
        if (bitmap != null) {
            if (bitmap.hasVisibleContent()) return bitmap
            bitmap.recycle()
        }
        withFrameNanos { }
    }
    return null
}

private suspend fun copyWebViewPixels(window: Window, view: WebView): Bitmap? {
    if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return null
    val location = IntArray(2)
    view.getLocationInWindow(location)
    val bounds = Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    val scale = minOf(1f, 1800f / maxOf(bounds.width(), bounds.height()))
    val bitmap = Bitmap.createBitmap((bounds.width() * scale).roundToInt().coerceAtLeast(1),
        (bounds.height() * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)

    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(window, bounds, bitmap, { result ->
                if (continuation.isActive && result == PixelCopy.SUCCESS) {
                    bitmap.setHasAlpha(false)
                    continuation.resume(bitmap)
                } else {
                    bitmap.recycle()
                    if (continuation.isActive) continuation.resume(null)
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
            continuation.resume(null)
        }
    }
}

private fun Bitmap.hasVisibleContent(): Boolean {
    val sample = Bitmap.createScaledBitmap(this, minOf(width, 112), minOf(height, 112), false)
    val pixels = IntArray(sample.width * sample.height)
    sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
    if (sample !== this) sample.recycle()
    val base = pixels.first()
    return pixels.any { color ->
        kotlin.math.abs(android.graphics.Color.red(color) - android.graphics.Color.red(base)) > 16 ||
            kotlin.math.abs(android.graphics.Color.green(color) - android.graphics.Color.green(base)) > 16 ||
            kotlin.math.abs(android.graphics.Color.blue(color) - android.graphics.Color.blue(base)) > 16
    }
}
@Composable
private fun RowScope.SourceOption(icon: Int, label: String) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(12.dp))
    Text(label, Modifier.weight(1f))
}
private fun WebView.adjustColmiGallery() {
    val address = Uri.parse(url.orEmpty())
    if (address.host != "fractalxg.github.io" ||
        !address.path.orEmpty().startsWith("/colmi-r12-android/") ||
        width < 1 || height < 1
    ) return

    // Use the measured WebView height for the gallery's native HTML dialog.
    val aspect = height.toDouble() / width
    evaluateJavascript(
        """
        (() => {
          if (!document.getElementById('large-shot') || !document.head) return;
          const viewport = Math.floor(document.documentElement.clientWidth * $aspect);
          if (viewport < 100) return;
          const available = Math.floor(viewport * 0.94);
          let style = document.getElementById('caderno-gallery-viewport');
          if (!style) {
            style = document.createElement('style');
            style.id = 'caderno-gallery-viewport';
            document.head.append(style);
          }
          style.textContent =
            '#large-shot[open]{width:min(92vw,760px);max-width:92vw;' +
            'height:auto;max-height:' + available + 'px !important;overflow:auto;}' +
            '#large-shot[open] img{display:block;width:auto;height:auto;max-width:100%;' +
            'max-height:' + Math.max(80, available - 72) + 'px !important;' +
            'object-fit:contain;margin-inline:auto;}';
        })();
        """.trimIndent(), null
    )
}
private data class WebVisit(val url: String, val title: String)

private class WebSourceHistory(context: Context) {
    private val preferences = context.getSharedPreferences("web_sources", Context.MODE_PRIVATE)

    fun load(): List<WebVisit> = runCatching {
        val saved = JSONArray(preferences.getString("history", "[]"))
        List(saved.length()) { index ->
            val item = saved.getJSONObject(index)
            WebVisit(item.getString("url"), item.getString("title"))
        }.filter { Uri.parse(it.url).isValidWebAddress() }.take(32)
    }.getOrDefault(emptyList())

    fun save(entries: List<WebVisit>) {
        val saved = JSONArray()
        entries.forEach { saved.put(JSONObject().put("url", it.url).put("title", it.title)) }
        preferences.edit().putString("history", saved.toString()).apply()
    }
}

private fun Uri.isValidWebAddress(): Boolean =
    isWebSource() && host.orEmpty().matches(Regex("[\\p{L}0-9-]+(?:\\.[\\p{L}0-9-]+)+"))

private fun String.webSearchKey(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")