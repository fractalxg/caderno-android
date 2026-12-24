package io.github.fractalxg.caderno

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverStyleTest {
    @Test
    fun savedColorsIdentifyEveryCoverAndFinish() {
        for (style in CoverStyle.entries) {
            for (finish in CoverFinish.entries) {
                val saved = finish.color(style).toArgb()
                assertEquals(style to finish, findCoverFinish(saved))
            }
        }
    }

    @Test
    fun oldCoversKeepTheirPatterns() {
        assertEquals(CoverStyle.LAVENDER to CoverFinish.ACCENT, findCoverFinish(0xFF593782.toInt()))
        assertEquals(CoverStyle.BRONZE to CoverFinish.ACCENT, findCoverFinish(0xFF86E3CF.toInt()))
    }
}
