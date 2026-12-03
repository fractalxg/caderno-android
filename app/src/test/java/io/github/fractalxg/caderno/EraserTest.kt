package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class EraserTest {
    @Test
    fun fastSwipeErasesStrokeAtCrossing() {
        val crossing = stroke(point(0.1f, 0.5f), point(0.9f, 0.5f))
        val untouched = stroke(point(0.1f, 0.2f), point(0.2f, 0.2f))

        val remaining = eraseStrokes(
            listOf(crossing, untouched),
            listOf(point(0.5f, 0.1f), point(0.5f, 0.9f)),
            0.02f
        )

        assertEquals(listOf(untouched), remaining)
    }

    @Test
    fun tapErasesDotWithinRadius() {
        val dot = stroke(point(0.51f, 0.5f))
        assertEquals(emptyList<PenStroke>(), eraseStrokes(listOf(dot), listOf(point(0.5f, 0.5f)), 0.02f))
    }

    @Test
    fun tapNearMiddleOfSegmentErasesStroke() {
        val line = stroke(point(0.1f, 0.5f), point(0.9f, 0.5f))
        assertEquals(emptyList<PenStroke>(), eraseStrokes(listOf(line), listOf(point(0.5f, 0.51f)), 0.02f))
    }

    @Test
    fun missPreservesOriginalPage() {
        val page = listOf(stroke(point(0.2f, 0.2f), point(0.8f, 0.8f)))
        assertSame(page, eraseStrokes(page, listOf(point(0.3f, 0.7f)), 0.02f))
    }

    private fun point(x: Float, y: Float) = InkPoint(x, y, 0, 0.5f)

    private fun stroke(vararg points: InkPoint) = PenStroke(points.toList(), 2.6f)
}
