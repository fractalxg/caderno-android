package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfPagesTest {
    @Test fun parsesSinglesAndRangesInDocumentOrder() {
        assertEquals(listOf(0, 2, 3, 4, 7), parsePdfPages("8, 3–5, 1, 4", 10))
    }

    @Test fun rejectsInvalidOrOversizedSelections() {
        assertNull(parsePdfPages("0, 5", 5))
        assertNull(parsePdfPages("3-1", 4))
        assertNull(parsePdfPages("1-61", 100))
        assertNull(parsePdfPages("1-40, 45-70", 100))
    }
}
