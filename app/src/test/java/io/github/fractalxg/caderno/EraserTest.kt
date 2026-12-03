package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class EraserTest {
    @Test
    fun fastSwipeSplitsStrokeAtCrossing() {
        val crossing = stroke(point(0.1f, 0.5f), point(0.9f, 0.5f)).copy(kind = BrushKind.PENCIL)
        val untouched = stroke(point(0.1f, 0.2f), point(0.2f, 0.2f))

        val remaining = eraseStrokes(
            listOf(crossing, untouched),
            listOf(point(0.5f, 0.1f), point(0.5f, 0.9f)),
            0.02f
        )

        assertEquals(3, remaining.size)
        assertEquals(0.48f, remaining[0].points.last().x, 0.001f)
        assertEquals(0.52f, remaining[1].points.first().x, 0.001f)
        assertEquals(BrushKind.PENCIL, remaining[1].kind)
        assertSame(untouched, remaining[2])
    }

    @Test
    fun tapErasesDotWithinRadius() {
        val dot = stroke(point(0.51f, 0.5f))
        assertEquals(emptyList<PenStroke>(), eraseStrokes(listOf(dot), listOf(point(0.5f, 0.5f)), 0.02f))
    }

    @Test
    fun tapNearMiddleRemovesOnlySmallPart() {
        val line = stroke(point(0.1f, 0.5f), point(0.9f, 0.5f))
        val parts = eraseStrokes(listOf(line), listOf(point(0.5f, 0.51f)), 0.02f)
        assertEquals(2, parts.size)
        assertEquals(0.1f, parts.first().points.first().x, 0f)
        assertEquals(0.4827f, parts.first().points.last().x, 0.001f)
        assertEquals(0.5173f, parts.last().points.first().x, 0.001f)
        assertEquals(0.9f, parts.last().points.last().x, 0f)
    }

    @Test
    fun gapOverSeveralSamplesKeepsBothSides() {
        val line = stroke(point(0.1f, 0.5f), point(0.45f, 0.5f), point(0.55f, 0.5f), point(0.9f, 0.5f))
        val parts = eraseStrokes(listOf(line), listOf(point(0.5f, 0.5f)), 0.1f)
        assertEquals(2, parts.size)
        assertEquals(0.4f, parts.first().points.last().x, 0.001f)
        assertEquals(0.6f, parts.last().points.first().x, 0.001f)
    }

    @Test
    fun missPreservesOriginalPage() {
        val page = listOf(stroke(point(0.2f, 0.2f), point(0.8f, 0.8f)))
        assertSame(page, eraseStrokes(page, listOf(point(0.3f, 0.7f)), 0.02f))
    }

    private fun point(x: Float, y: Float) = InkPoint(x, y, 0, 0.5f)

    private fun stroke(vararg points: InkPoint) = PenStroke(points.toList(), 2.6f)
}
