package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightGroupingTest {
    @Test
    fun nearbyFragmentsOnOneLineProduceOneExcerptWithLatestDate() {
        val fragments = listOf(mark(0.08f, 0.12f, 0.10f, 1L), mark(0.132f, 0.18f, 0.108f, 3L),
            mark(0.19f, 0.26f, 0.105f, 2L))
        val excerpt = groupedHighlights(1, fragments).single()
        assertEquals(1, excerpt.page)
        assertEquals(fragments, excerpt.strokes)
        assertEquals(3L, excerpt.markedAt)
    }

    @Test
    fun paragraphsWithBlankSpaceAndSideBySideBlocksStaySeparate() {
        val fragments = listOf(mark(0.08f, 0.24f, 0.10f), mark(0.08f, 0.24f, 0.198f),
            mark(0.42f, 0.55f, 0.10f), mark(0.10f, 0.13f, 0.10f).copy(kind = BrushKind.PEN))
        assertEquals(listOf(0, 1, 2), groupedHighlights(0, fragments).map { it.index })
    }

    @Test
    fun adjacentWrappedLinesWithDifferentLengthsFormOneExcerpt() {
        val fragments = listOf(mark(0.04f, 0.97f, 0.29f), mark(0.03f, 0.77f, 0.332f),
            mark(0.03f, 0.58f, 0.375f), mark(0.04f, 0.71f, 0.49f))
        val groups = groupedHighlights(0, fragments)

        assertEquals(listOf(fragments.take(3), fragments.drop(3)), groups.map { it.strokes })
    }

    @Test
    fun consecutiveLinesWithoutHorizontalOverlapStaySeparate() {
        val fragments = listOf(mark(0.05f, 0.35f, 0.21f), mark(0.38f, 0.71f, 0.253f))
        assertEquals(2, groupedHighlights(0, fragments).size)
    }

    private fun mark(left: Float, right: Float, y: Float, timestamp: Long = 0L) =
        PenStroke(listOf(InkPoint(left, y, 0L, 0.5f), InkPoint(right, y, 0L, 0.5f)),
            weight = 15f, kind = BrushKind.HIGHLIGHTER, markedAt = timestamp)
}