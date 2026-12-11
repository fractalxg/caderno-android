package io.github.fractalxg.caderno

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSwipeEdgeTest {
    @Test
    fun onlyStartsNearTheLeftOrRightEdge() {
        assertTrue(isPageSwipeEdge(22f, 400f, 28f))
        assertTrue(isPageSwipeEdge(385f, 400f, 28f))
        assertFalse(isPageSwipeEdge(200f, 400f, 28f))
    }

    @Test
    fun eachSheetOfASpreadHasAnEdgeNextToTheBinding() {
        assertTrue(isPageSwipeEdge(392f, 400f, 28f))
        assertTrue(isPageSwipeEdge(408f, 400f, 28f))
        assertFalse(isPageSwipeEdge(600f, 400f, 28f))
    }

    @Test
    fun narrowSheetsKeepAnInactiveCenter() {
        assertFalse(isPageSwipeEdge(20f, 40f, 28f))
    }
}
