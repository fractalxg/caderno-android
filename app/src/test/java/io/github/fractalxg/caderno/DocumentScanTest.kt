package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentScanTest {
    @Test
    fun acceptsObliquePaper() {
        assertTrue(validDocumentCorners(listOf(Offset(0.2f, 0.12f), Offset(0.83f, 0.21f),
            Offset(0.9f, 0.85f), Offset(0.1f, 0.78f))))
    }

    @Test
    fun detectsBrightDocumentAndRejectsAUniformBackground() {
        val size = 100
        val pixels = IntArray(size * size) { index ->
            if (index % size in 18..80 && index / size in 14..88) 220 else 55
        }
        val corners = checkNotNull(detectDocumentCorners(pixels, size, size))
        assertEquals(0.185f, corners[0].x, 0.01f)
        assertEquals(0.885f, corners[2].y, 0.01f)
        assertNull(detectDocumentCorners(IntArray(size * size) { 220 }, size, size))
    }

    @Test
    fun rejectsIntersectingOrCollapsedCorners() {
        val (a, b, c, d) = defaultDocumentCorners
        assertFalse(validDocumentCorners(listOf(a, c, b, d)))
        assertFalse(validDocumentCorners(listOf(a, b, b, d)))
    }
}