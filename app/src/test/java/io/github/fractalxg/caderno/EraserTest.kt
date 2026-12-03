package io.github.fractalxg.caderno

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EraserTest {
    @Test
    fun tappingWithoutMotionDoesNotErase() {
        val gesture = EraserGesture()
        gesture.add(Offset(0.5f, 0.5f), 0.01f)
        gesture.add(Offset(0.5f, 0.5f), 0.01f)
        val page = listOf(stroke(0.5f))
        assertTrue(gesture.stamps.isEmpty())
        assertSame(page, rubStrokes(page, gesture.stamps, 0.08f, 0.005f))
    }

    @Test
    fun firstRubFadesButRepeatedRubsRemoveInk() {
        val position = Offset(0.5f, 0.5f)
        val page = listOf(stroke(0.5f))
        val faded = rubStrokes(page, listOf(position), 0.08f, 0.005f)
        assertTrue(faded.single().opacity in 0.1f..0.9f)
        val removed = rubStrokes(faded, List(12) { position }, 0.08f, 0.005f)
        assertTrue(removed.isEmpty())
    }

    @Test
    fun localFrictionPreservesBothEndsAndBrushProperties() {
        val line = PenStroke(listOf(point(0.1f), point(0.9f)), 3f, BrushKind.PENCIL, 0xFF234567.toInt())
        val page = listOf(line, stroke(0.9f))
        val result = rubStrokes(page, List(12) { Offset(0.5f, 0.5f) }, 0.07f, 0.004f)
        assertEquals(0.1f, result.first().points.first().x, 0f)
        assertEquals(0.9f, result[result.lastIndex - 1].points.last().x, 0f)
        assertTrue(result.any { it.opacity in 0.1f..0.9f })
        assertEquals(line.color, result.first().color)
        assertEquals(line.kind, result.first().kind)
        assertSame(page.last(), result.last())
    }

    @Test
    fun stampsAreSpacedByDistanceAcrossInputEvents() {
        val gesture = EraserGesture()
        for (index in 0..12) gesture.add(Offset(index * 0.025f, 0f), 0.1f)
        assertEquals(3, gesture.stamps.size)
        assertEquals(0.2f, gesture.stamps[1].x, 0.0001f)
    }

    private fun point(x: Float) = InkPoint(x, 0.5f, 0, 0.5f)
    private fun stroke(x: Float) = PenStroke(listOf(point(x)), 2.6f)
}
