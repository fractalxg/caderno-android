package io.github.fractalxg.caderno

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.ui.graphics.toArgb
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class NoteExportFormat(val title: String, val extension: String, val mime: String) {
    PDF("PDF", "pdf", "application/pdf"),
    PNG("PNG", "png", "image/png"),
    JPEG("JPG", "jpg", "image/jpeg");

    fun outputExtension(pageCount: Int) = if (isArchive(pageCount)) "zip" else extension
    fun outputMime(pageCount: Int) = if (isArchive(pageCount)) "application/zip" else mime
    private fun isArchive(pageCount: Int) = this != PDF && pageCount > 1
}

internal suspend fun exportNote(context: Context, note: Note, format: NoteExportFormat, uri: Uri) =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            checkNotNull(resolver.openOutputStream(uri, "w")).buffered().use { output ->
                val brush = InkBrush()
                val pages = note.pages.indices
                when {
                    format == NoteExportFormat.PDF -> writeNotePdf(context, note, brush, output)
                    pages.count() == 1 -> writeNoteImage(context, note, 0, brush, format, output)
                    else -> ZipOutputStream(output).use { zip ->
                        for (index in pages) {
                            ensureActive()
                            val number = (index + 1).toString().padStart(note.pages.size.toString().length, '0')
                            zip.putNextEntry(ZipEntry("pagina-$number.${format.extension}"))
                            writeNoteImage(context, note, index, brush, format, zip)
                            zip.closeEntry()
                        }
                    }
                }
            }
        } catch (failure: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw failure
        }
    }

private suspend fun writeNotePdf(context: Context, note: Note, brush: InkBrush, output: OutputStream) {
    val pdf = PdfDocument()
    try {
        for (index in note.pages.indices) {
            currentCoroutineContext().ensureActive()
            val bitmap = renderNotePage(context, note, index, brush)
            val width = 595
            val height = (width.toFloat() * bitmap.height / bitmap.width).roundToInt()
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, index + 1).create())
            try {
                page.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    Paint(Paint.FILTER_BITMAP_FLAG))
            } finally {
                pdf.finishPage(page)
            }
        }
        pdf.writeTo(output)
    } finally {
        pdf.close()
    }
}

private fun writeNoteImage(
    context: Context, note: Note, index: Int, brush: InkBrush, format: NoteExportFormat, output: OutputStream
) {
    val bitmap = renderNotePage(context, note, index, brush)
    try {
        val compression = if (format == NoteExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        check(bitmap.compress(compression, 94, output))
    } finally {
        bitmap.recycle()
    }
}

internal fun renderNotePage(
    context: Context, note: Note, index: Int, brush: InkBrush,
    width: Float = 1440f, excerpt: HighlightExcerpt? = null,
    contentOnly: Boolean = false, previewPixels: Int? = null,
    pageAspectOverride: Float? = null, densityOverride: Float? = null
): Bitmap {
    val density = densityOverride ?: width / 680f
    val paper = note.paperFor(index)
    val strokes = note.pages.getOrNull(index).orEmpty()
    val source = note.sources[index]
    val background = source?.let {
        checkNotNull(BitmapFactory.decodeFile(File(sourceDirectory(context, note.id), it.file).path))
    }
    try {
        val sourceAspect = source?.aspect ?: background?.let { it.width.toFloat() / it.height }
        val aspect = pageAspectOverride ?: if (source?.fixedPaper == true) PaperAspectRatio else fittedPageAspect(sourceAspect, strokes)
        val height = (width / aspect).roundToInt()
        val region = excerpt?.bounds(width, height.toFloat(), density, if (contentOnly) 3f else 12f)
            ?: RectF(0f, 0f, width, height.toFloat())
        val scaleToPreview = previewPixels?.let { it / maxOf(region.width(), region.height()) } ?: 1f
        val bitmap = Bitmap.createBitmap((region.width() * scaleToPreview).roundToInt().coerceAtLeast(1),
            (region.height() * scaleToPreview).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scaleToPreview, scaleToPreview)
        canvas.translate(-region.left, -region.top)
        if (!contentOnly) canvas.drawColor(if (source == null) paper.type.color.toArgb() else Color.WHITE)
        if (background != null) {
            val scale = minOf(width / background.width, height.toFloat() / background.height)
            val imageWidth = if (source?.fixedPaper == true) width else background.width * scale
            val imageHeight = if (source?.fixedPaper == true) height.toFloat() else background.height * scale
            val left = (width - imageWidth) / 2f
            canvas.drawBitmap(background, null, RectF(left, 0f, left + imageWidth, imageHeight),
                Paint(Paint.FILTER_BITMAP_FLAG))
        } else if (!contentOnly) {
            val guides = paperGuidePath(paper.type, paper.spacing.forType(paper.type),
                width, height.toFloat(), width, density)
            canvas.drawPath(guides, paperGuidePaint(paper.type))
        }
        val (markers, writing) = strokes.partition { it.kind == BrushKind.HIGHLIGHTER }
        if (!contentOnly && markers.isNotEmpty()) {
            val layer = canvas.saveLayer(region, null)
            markers.forEach { brush.drawStroke(canvas, it, width, density) }
            canvas.restoreToCount(layer)
        }
        writing.forEach { brush.drawStroke(canvas, it, width, density) }
        return bitmap
    } finally {
        background?.recycle()
    }
}