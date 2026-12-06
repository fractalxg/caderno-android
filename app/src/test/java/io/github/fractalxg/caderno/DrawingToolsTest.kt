package io.github.fractalxg.caderno

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class DrawingToolsTest {
    @Test
    fun closedOvalBecomesAnEllipse() {
        val ink = List(33) { index ->
            val angle = index * PI / 16
            point(0.5f + 0.24f * cos(angle).toFloat(), 0.6f + 0.15f * sin(angle).toFloat())
        }
        val shape = quickShape(ink, 0.0025f)!!
        assertEquals(65, shape.size)
        assertEquals(shape.first().x, shape.last().x, 0.001f)
        assertEquals(shape.first().y, shape.last().y, 0.001f)
    }

    @Test
    fun straightLineAndArrowHaveCleanGeometry() {
        val line = listOf(point(0.1f, 0.5f), point(0.25f, 0.51f), point(0.6f, 0.5f))
        assertEquals(2, quickShape(line, 0.0025f)!!.size)
        val arrow = line + listOf(point(0.48f, 0.42f), point(0.6f, 0.5f), point(0.48f, 0.58f))
        assertEquals(5, quickShape(arrow, 0.0025f)!!.size)
    }

    @Test
    fun rejectsSmallMarksAndIrregularOpenDrawings() {
        assertNull(quickShape(listOf(point(0.1f, 0.1f), point(0.11f, 0.11f), point(0.12f, 0.1f)), 0.0025f))
        assertNull(quickShape(listOf(point(0.1f, 0.1f), point(0.4f, 0.3f), point(0.25f, 0.55f),
            point(0.5f, 0.6f)), 0.0025f))
    }

    private fun point(x: Float, y: Float) = InkPoint(x, y, 0L, 0.5f)
}
