package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Test

class PageCurlTest {
    @Test fun portraitHasOnePagePerSpread() {
        assertEquals(5, spreadCount(5, 1))
    }

    @Test fun landscapeKeepsLastUnpairedPage() {
        assertEquals(1, spreadCount(1, 2))
        assertEquals(2, spreadCount(4, 2))
        assertEquals(3, spreadCount(5, 2))
    }
}
