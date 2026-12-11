package io.github.fractalxg.caderno

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class PageSource(
    val file: String, val title: String, val aspect: Float? = null, val fixedPaper: Boolean = false,
    val layoutScale: Float = 1f,
    val position: SourcePosition? = null,
    val additional: List<PageSource> = emptyList(),
    val rotation: Float = 0f
) : java.io.Serializable {
    fun parts(): List<PageSource> = listOf(copy(additional = emptyList())) + additional

    val displayTitle: String
        get() {
            val extension = title.substringBefore(" · ").substringAfterLast('.', "").lowercase()
            return when {
                title == "Foto" -> "Foto capturada"
                fixedPaper && !title.startsWith("Página web") -> "Página web · $title"
                extension in listOf("png", "jpg", "jpeg", "webp", "heic", "heif", "gif", "bmp", "avif") ->
                    "Imagem importada · $title"
                extension in listOf("pdf", "txt", "md", "csv") -> "Arquivo importado · $title"
                else -> title
            }
        }
}

internal fun sourceDirectory(context: Context, noteId: String) =
    File(File(context.filesDir, "source-pages"), noteId)

internal const val maxPdfPages = 60
private const val maxFullPdfBytes = 80L * 1024 * 1024

internal data class PdfInfo(val title: String, val count: Int, val bytes: Long) {
    val canImportAll get() = count in 1..maxPdfPages && bytes <= maxFullPdfBytes
}

internal class SourceImporter(private val context: Context, noteId: String) {
    private val resolver = context.contentResolver
    private val directory = sourceDirectory(context, noteId)

    suspend fun import(uri: Uri, selectedPages: List<Int>? = null): List<PageSource> = batch { output ->
        val name = displayName(uri)
        val mime = resolver.getType(uri).orEmpty()
        when {
            mime.startsWith("image/") -> {
                val bitmap = image(uri) ?: throw IOException("Não foi possível abrir a imagem.")
                output.add(save(bitmap, "Imagem importada · $name"))
            }
            mime == "application/pdf" || name.endsWith(".pdf", true) -> pdf(uri, name, selectedPages, output)
            mime.startsWith("text/") || listOf(".txt", ".md", ".csv").any { name.endsWith(it, true) } ->
                text(uri, name, output)
            else -> throw IOException("Escolha uma imagem, um PDF ou um arquivo de texto.")
        }
    }

    suspend fun capture(bitmap: Bitmap, title: String): List<PageSource> =
        batch { it.add(save(bitmap, if (title == "Página web") title else "Página web · $title").copy(fixedPaper = true)) }

    fun readPhoto(uri: Uri, maxSide: Int = 1800): Bitmap =
        image(uri, maxSide) ?: throw IOException("Não foi possível abrir a foto.")

    suspend fun importPhoto(uri: Uri): List<PageSource> = batch { output ->
        output.add(save(readPhoto(uri), "Foto capturada"))
    }

    private fun stagedScan(name: String): File = File(File(context.cacheDir, "scan-review"), name)

    suspend fun stageScans(uris: List<Uri>): List<String> {
        val staged = mutableListOf<String>()
        try {
            return withContext(Dispatchers.IO) {
                for (uri in uris) {
                    currentCoroutineContext().ensureActive()
                    val name = UUID.randomUUID().toString() + ".jpg"
                    val target = stagedScan(name)
                    target.parentFile?.mkdirs()
                    staged.add(name)
                    val input = resolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o escaneamento.")
                    input.use { source -> target.outputStream().use { source.copyTo(it) } }
                }
                staged.toList()
            }
        } catch (failure: Exception) {
            discardScans(staged)
            throw failure
        }
    }

    fun readScanPreview(name: String): Bitmap = readPhoto(Uri.fromFile(stagedScan(name)), maxSide = 540)

    fun discardScans(names: List<String>) {
        names.forEach { stagedScan(it).delete() }
    }

    suspend fun importScannedPages(pages: List<String>): List<PageSource> = batch { output ->
        pages.forEachIndexed { index, name ->
            currentCoroutineContext().ensureActive()
            val title = if (pages.size == 1) "Documento escaneado" else "Documento escaneado · ${index + 1}/${pages.size}"
            output.add(save(readPhoto(Uri.fromFile(stagedScan(name))), title))
        }
    }

    private suspend fun batch(block: suspend (MutableList<PageSource>) -> Unit): List<PageSource> {
        val created = mutableListOf<PageSource>()
        try {
            return withContext(Dispatchers.IO) {
                block(created)
                if (created.isEmpty()) throw IOException("A fonte não contém páginas.")
                created.toList()
            }
        } catch (failure: Exception) {
            created.forEach { File(directory, it.file).delete() }
            throw failure
        }
    }

    private fun displayName(uri: Uri): String =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.take(120) ?: "Fonte importada"

    private fun image(uri: Uri, maxSide: Int = 1800): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val scale = minOf(1f, maxSide.toFloat() / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > maxSide) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    suspend fun inspectPdf(uri: Uri): PdfInfo? = withContext(Dispatchers.IO) {
        val title = displayName(uri)
        if (resolver.getType(uri) != "application/pdf" && !title.endsWith(".pdf", true)) return@withContext null
        withPdf(uri) { pdf, bytes -> PdfInfo(title, pdf.pageCount, bytes) }
    }

    private suspend fun pdf(uri: Uri, title: String, selected: List<Int>?, result: MutableList<PageSource>) {
        withPdf(uri) { pdf, bytes ->
            val info = PdfInfo(title, pdf.pageCount, bytes)
            if ((selected == null || selected.size == pdf.pageCount) && !info.canImportAll) {
                throw IOException("O PDF completo ultrapassa 60 páginas ou 80 MB. Selecione páginas específicas ou cancele.")
            }
            val pages = selected ?: (0 until pdf.pageCount).toList()
            require(pages.size in 1..maxPdfPages && pages.all { it in 0 until pdf.pageCount })
            for (index in pages) {
                currentCoroutineContext().ensureActive()
                result.add(pdf.openPage(index).use { page ->
                    val scale = 1600f / maxOf(page.width, page.height)
                    val bitmap = Bitmap.createBitmap((page.width * scale).roundToInt().coerceAtLeast(1),
                        (page.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap.setHasAlpha(false)
                        save(bitmap, "Arquivo importado · $title · ${index + 1}/${pdf.pageCount}")
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                })
            }
        }
    }

    private suspend fun <T> withPdf(uri: Uri, block: suspend (PdfRenderer, Long) -> T): T {
        val descriptor = resolver.openFileDescriptor(uri, "r") ?: throw IOException("Não foi possível abrir o PDF.")
        val bytes = descriptor.statSize.takeIf { it >= 0L } ?: resolver.query(
            uri, arrayOf(OpenableColumns.SIZE), null, null, null
        )?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L } ?: -1L
        val direct = try {
            PdfRenderer(descriptor)
        } catch (_: IllegalArgumentException) {
            descriptor.close()
            null
        } catch (failure: Exception) {
            descriptor.close()
            throw IOException("Não foi possível abrir o PDF. Verifique se está protegido por senha.", failure)
        }
        if (direct != null) return direct.use { block(it, bytes) }

        val temp = File.createTempFile("caderno-source-", ".pdf", context.cacheDir)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o PDF.")
            val buffer = ByteArray(65536)
            input.use { source ->
                temp.outputStream().use { target ->
                    var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 256L * 1024 * 1024) {
                            throw IOException("O provedor entrega esse PDF como fluxo. Abra uma cópia local do arquivo para selecionar páginas.")
                        }
                        target.write(buffer, 0, count)
                    }
                }
            }
            val local = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try {
                PdfRenderer(local)
            } catch (failure: Exception) {
                local.close()
                throw IOException("Não foi possível abrir o PDF. Verifique se está protegido por senha.", failure)
            }
            return renderer.use { block(it, temp.length()) }
        } finally {
            temp.delete()
        }
    }

    private suspend fun text(uri: Uri, title: String, result: MutableList<PageSource>) {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo.")
        val chars = CharArray(90_001)
        val count = stream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readBlock(chars) }
        if (count >= chars.size) throw IOException("O arquivo ultrapassa 90 mil caracteres.")
        if (count <= 0) throw IOException("O arquivo de texto está vazio.")
        val content = String(chars, 0, count).removePrefix("\uFEFF")
        val width = 960
        val height = 1400
        val margin = 52
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(31, 30, 29)
            textSize = 26f
        }
        val layout = StaticLayout.Builder.obtain(content, 0, content.length, paint, width - margin * 2)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build()
        var first = 0
        while (first < layout.lineCount) {
            currentCoroutineContext().ensureActive()
            val top = layout.getLineTop(first)
            var end = first + 1
            while (end < layout.lineCount && layout.getLineBottom(end) - top <= height - margin * 2) end++
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.clipRect(margin, margin, width - margin, margin + layout.getLineBottom(end - 1) - top)
            canvas.translate(margin.toFloat(), (margin - top).toFloat())
            layout.draw(canvas)
            bitmap.setHasAlpha(false)
            result.add(save(bitmap, "Arquivo importado · $title · ${result.size + 1}"))
            first = end
        }
    }

    private fun save(bitmap: Bitmap, title: String): PageSource {
        val file = File(directory, UUID.randomUUID().toString() + ".jpg")
        try {
            directory.mkdirs()
            file.outputStream().use {
                val flattened = if (bitmap.hasAlpha()) {
                    Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.RGB_565).also { opaque ->
                        Canvas(opaque).apply {
                            drawColor(Color.WHITE)
                            drawBitmap(bitmap, 0f, 0f, null)
                        }
                    }
                } else bitmap
                try {
                    if (!flattened.compress(Bitmap.CompressFormat.JPEG, 91, it)) {
                        throw IOException("Não foi possível salvar a página.")
                    }
                } finally {
                    if (flattened !== bitmap) flattened.recycle()
                }
            }
            return PageSource(file.name, title, bitmap.width.toFloat() / bitmap.height)
        } catch (failure: Exception) {
            file.delete()
            throw failure
        } finally {
            bitmap.recycle()
        }
    }
}

private fun java.io.Reader.readBlock(buffer: CharArray): Int {
    var size = 0
    while (size < buffer.size) {
        val count = read(buffer, size, buffer.size - size)
        if (count < 0) break
        size += count
    }
    return size
}