package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlTest {
    @Test fun shortJumpShowsEverySheetInBothDirections() {
        assertEquals(listOf(1, 2, 3, 4), pageTurnRoute(1, 4))
        assertEquals(listOf(4, 3, 2, 1), pageTurnRoute(4, 1))
        assertEquals(listOf(4), pageTurnRoute(4, 4))
    }

    @Test fun longJumpKeepsEndpointsAndLimitsAnimatedSheets() {
        val route = pageTurnRoute(32, 3)
        assertEquals(32, route.first())
        assertEquals(3, route.last())
        assertEquals(7, route.size)
        assertTrue(route.zipWithNext().all { (previous, next) -> previous > next })
    }
}
