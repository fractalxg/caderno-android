package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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

    @Test
    fun deletingSeparatePagesKeepsSourcesWithTheirOwnInk() {
        val a = PenStroke(listOf(InkPoint(0.1f, 0.3f, 0L, 0.5f)), 2f)
        val b = PenStroke(listOf(InkPoint(0.2f, 0.6f, 0L, 0.5f)), 2f)
        val note = Note().withSources(listOf(image, pdf, PageSource("site.jpg", "Site")))
            .withPage(1, listOf(a)).withPage(2, listOf(b))
        val updated = note.withoutPages(setOf(0, 2))
        assertEquals(1, updated.pages.size)
        assertSame(a, updated.pages[0].single())
        assertEquals(mapOf(0 to pdf), updated.sources)
    }

    @Test
    fun deletingEveryPageLeavesAnEmptyNote() {
        val note = Note().withSources(listOf(image)).withoutPages(setOf(0))
        assertEquals(1, note.pages.size)
        assertEquals(0, note.filledPageCount)
    }

    @Test
    fun pagePaperPersistsIndependentlyAndFollowsThePageAfterDeletion() {
        val blank = PagePaper(PaperType.BLANK, PaperSpacing())
        val dotted = PagePaper(PaperType.DOTTED, PaperSpacing(dots = 1.3f))
        val note = Note().withPaper(0, blank).withPaper(1, dotted)

        assertEquals(2, note.pages.size)
        assertEquals(blank, note.paperFor(0))
        assertEquals(dotted, note.paperFor(1))
        assertEquals(PaperType.LINED, note.paperFor(2).type)
        assertEquals(2, note.withSources(listOf(image)).sources.keys.single())
        assertEquals(dotted, note.withoutPages(setOf(0)).paperFor(0))
    }

    @Test
    fun importedAspectFitsTheImageAndPreservesExistingInkBelowIt() {
        assertEquals(0.9f, fittedPageAspect(0.9f, emptyList()), 0.001f)
        val stroke = PenStroke(listOf(InkPoint(0.2f, 1.3f, 0L, 0.5f)), 2f)
        assertEquals(1f / 1.335f, fittedPageAspect(0.9f, listOf(stroke)), 0.001f)
        assertEquals(PaperAspectRatio, fittedPageAspect(null, emptyList()), 0f)
    }

    @Test
    fun multipleSourcesStayWithTheSameSheetAfterRestoringFromTrash() {
        val placements = sourceLayout(listOf(image), listOf(pdf))
        val note = Note().withSourceLayout(0, placements)
        assertEquals(1, note.filledPageCount)
        assertEquals(placements, note.sources.getValue(0).parts())
        val trashed = note.trashPages(setOf(0), 123L)
        val restored = trashed.restorePage(trashed.deletedPages.single().id)
        assertEquals(placements, restored.sources.getValue(0).parts())
    }

    @Test
    fun maximumResizeKeepsWideAndTallSourcesInsideThePage() {
        val height = 1f / PaperAspectRatio
        for (aspect in listOf(0.18f, 1f, 6f)) {
            val source = image.copy(aspect = aspect, fixedPaper = true, position = SourcePosition(1f, 1f))
            val frame = sourceFrame(source, aspect, height)
            assertTrue(frame.left >= 0f && frame.top >= 0f)
            assertTrue(frame.left + frame.width <= 1f && frame.top + frame.height <= height)
        }
    }

    @Test
    fun rotatingAndDraggingAtMaximumSizeKeepsEveryCornerInsideTheSheet() {
        val height = 1f / PaperAspectRatio
        for (aspect in listOf(0.24f, 1f, 5.5f)) {
            for (degrees in listOf(-169f, -92f, -29f, 29f, 87f, 160f)) {
                val transformed = placeSource(image, aspect, height,
                    androidx.compose.ui.geometry.Offset(3f, -2f), 3f, degrees)
                assertTrue(sourceFrame(transformed, aspect, height).corners(transformed.rotation).all {
                    it.x in 0.024f..0.976f && it.y in 0.024f..(height - 0.024f)
                })
            }
        }
    }

    @Test
    fun removingTheLastSourcePreservesTheHandwrittenPage() {
        val ink = PenStroke(listOf(InkPoint(0.2f, 0.2f, 0L, 0.5f)), 2f)
        val note = Note().withSources(listOf(image)).withPage(0, listOf(ink))
        val updated = note.withSourceLayout(0, emptyList())
        assertTrue(updated.sources.isEmpty())
        assertSame(ink, updated.pages.single().single())
    }
}
