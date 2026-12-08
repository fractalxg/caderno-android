package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlTest {
    @Test fun portraitAndLandscapeReserveBlankPages() {
        assertEquals(6, editorPageCount(4, 1))
        assertEquals(6, editorPageCount(4, 2))
        assertEquals(8, editorPageCount(5, 2))
    }

    @Test fun writingOnSecondBlankSheetPreservesPageNumbers() {
        val note = Note()
        val pen = PenStroke(listOf(InkPoint(0.1f, 0.4f, 0L, 1f)), 3f)
        val result = note.withPage(2, listOf(pen))
        assertEquals(listOf(emptyList(), emptyList(), listOf(pen)), result.pages)
        val paper = PagePaper(PaperType.DOTTED, PaperSpacing())
        val configured = note.withPaper(2, paper)
        assertEquals(paper, configured.paperFor(2))
        assertTrue(configured.pages[1].isEmpty())
    }

    @Test fun diagonalCreaseSplitsAndReflectsOnlyTheLooseCorner() {
        val rectangle = listOf(Offset(0f, 0f), Offset(10f, 0f), Offset(10f, 20f), Offset(0f, 20f))
        val component = kotlin.math.sqrt(0.5f)
        val axis = FoldAxis(Offset(8f, 2f), Offset(component, -component))
        val loose = axis.clip(rectangle, moving = true)
        assertEquals(3, loose.size)
        assertTrue(loose.map(axis::reflect).all { axis.distance(it) < 0.0001f })
        assertEquals(6f, axis.reflect(Offset(10f, 0f)).x, 0.0001f)
    }
}
