package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcePlacementTest {
    @Test fun tallAndWideImportsKeepTheirAspectAndFitTheSameSheet() {
        val height = 1f / PaperAspectRatio
        for (aspect in listOf(0.43f, 1.83f)) {
            val frame = sourceFrame(PageSource("test.jpg", "Imagem"), aspect, height)
            assertEquals(aspect, frame.width / frame.height, 0.0001f)
            assertTrue(frame.left > 0f && frame.top > 0f)
            assertTrue(frame.top + frame.height < height)
        }
    }

    @Test fun migrationKeepsMarkingsInPlaceWithinAnImportedPicture() {
        val source = PageSource("test.jpg", "Imagem", aspect = 0.5f)
        val point = InkPoint(0.75f, 1.5f, 0L, 1f)
        val strokes = listOf(PenStroke(listOf(point), 3f))
        val (converted, ink) = migrateSourcePlacement(source, strokes)
        val frame = sourceFrame(converted, 0.5f, 1f / PaperAspectRatio)
        val revised = ink.single().points.single()
        assertEquals(0.75f, (revised.x - frame.left) / frame.width, 0.0001f)
        assertEquals(0.75f, (revised.y - frame.top) / frame.height, 0.0001f)
    }

    @Test fun fullSizeWebCapturesRetainTheirExistingInk() {
        val source = PageSource("test.jpg", "Página web", aspect = PaperAspectRatio, fixedPaper = true)
        val strokes = listOf(PenStroke(listOf(InkPoint(0.5f, 1f, 0L, 1f)), 3f))
        val (same, ink) = migrateSourcePlacement(source, strokes)
        assertSame(source, same)
        assertSame(strokes, ink)
    }
}
