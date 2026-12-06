package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageTurnMotionTest {
    @Test
    fun measuresMovementAcrossThePagerMidpoint() {
        val motion = PageTurnMotion(0)
        motion.update(0, 0.45f, true, 0)
        val next = motion.update(1, -0.45f, true, 0) as PageTurnMotion.Update.Motion
        assertEquals(0.10f, next.distance, 0.001f)
        assertNull(motion.update(1, -0.45f, true, 0))
        assertEquals(PageTurnMotion.Update.Complete, motion.update(1, 0f, false, 1))
        assertNull(motion.update(1, 0f, false, 1))
    }

    @Test
    fun dragBackToTheOriginalPageCancelsTheSound() {
        val motion = PageTurnMotion(1)
        motion.update(1, -0.35f, true, 1)
        motion.update(1, -0.1f, true, 1)
        assertEquals(PageTurnMotion.Update.Cancel, motion.update(1, 0f, false, 1))
    }

    @Test
    fun aFastTurnCanSettleInOneFrame() {
        assertEquals(PageTurnMotion.Update.Complete, PageTurnMotion(0).update(1, 0f, false, 1))
    }
}
