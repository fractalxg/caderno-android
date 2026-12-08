package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentScanTest {
    @Test
    fun acceptsObliquePaper() {
        assertTrue(validDocumentCorners(listOf(Offset(0.2f, 0.12f), Offset(0.83f, 0.21f),
            Offset(0.9f, 0.85f), Offset(0.1f, 0.78f))))
    }

    @Test
    fun rejectsIntersectingOrCollapsedCorners() {
        val (a, b, c, d) = defaultDocumentCorners
        assertFalse(validDocumentCorners(listOf(a, c, b, d)))
        assertFalse(validDocumentCorners(listOf(a, b, b, d)))
    }
}
