package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SourcePageTest {
    private val image = PageSource("image.jpg", "Foto")
    private val pdf = PageSource("pdf.jpg", "PDF")

    @Test
    fun firstImportUsesTheEmptySheet() {
        val note = Note().withSources(listOf(image, pdf))
        assertEquals(listOf(emptyList<PenStroke>(), emptyList<PenStroke>()), note.pages)
        assertEquals(mapOf(0 to image, 1 to pdf), note.sources)
        assertEquals(2, note.filledPageCount)
    }

    @Test
    fun newSourcesDoNotDisplaceWrittenPagesOrTheirBackgrounds() {
        val stroke = PenStroke(listOf(InkPoint(0.2f, 0.2f, 0L, 0.5f)), 2f)
        val note = Note().withSources(listOf(image)).withPage(0, listOf(stroke))
        val updated = note.withSources(listOf(pdf))
        assertSame(stroke, updated.pages[0].first())
        assertEquals(image, updated.sources[0])
        assertEquals(pdf, updated.sources[1])
        assertEquals(2, updated.filledPageCount)
    }
}
