package io.github.fractalxg.caderno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTurnMotionTest {
    @Test
    fun measuresMovementAcrossThePagerMidpoint() {
        val motion = PageTurnMotion(0)
        motion.update(0, 0.45f, true, 0)
        val next = motion.update(1, -0.45f, true, 0) as PageTurnMotion.Update.Motion
        assertEquals(0.55f, next.progress, 0.001f)
        assertNull(motion.update(1, -0.45f, true, 0))
        assertEquals(PageTurnMotion.Update.Complete, motion.update(1, 0f, false, 1))
        assertNull(motion.update(1, 0f, false, 1))
    }

    @Test
    fun dragBackToTheOriginalPageCancelsTheSound() {
        val motion = PageTurnMotion(1)
        motion.update(1, -0.35f, true, 1)
        assertEquals(PageTurnMotion.Update.Retreat, motion.update(1, -0.1f, true, 1, dragging = false))
        assertEquals(PageTurnMotion.Update.Cancel, motion.update(1, 0f, false, 1))
    }

    @Test
    fun shortDragsOnlyUnlockTheStartOfTheSound() {
        val motion = PageTurnMotion(0)
        val start = motion.update(0, 0.12f, true, 0) as PageTurnMotion.Update.Motion
        assertEquals(40, dragAudioLimit(340, start.progress))
        val returning = motion.update(0, 0.06f, true, 0) as PageTurnMotion.Update.Motion
        assertTrue(returning.restart)
        assertEquals(0.06f, returning.progress, 0.001f)
        val repeated = motion.update(0, 0.12f, true, 0) as PageTurnMotion.Update.Motion
        assertTrue(repeated.restart)
        assertEquals(0.06f, repeated.progress, 0.001f)
        assertEquals(PageTurnMotion.Update.Cancel, motion.update(0, 0f, false, 0))
    }

    @Test
    fun audioEndsAtTheSameFractionAsTheGesture() {
        assertEquals(170, dragAudioLimit(340, 0.5f))
        assertEquals(0, dragAudioLimit(340, 0f))
        assertEquals(340, dragAudioLimit(340, 1f))
    }

    @Test
    fun aFastTurnCanSettleInOneFrame() {
        assertEquals(PageTurnMotion.Update.Complete, PageTurnMotion(0).update(1, 0f, false, 1))
    }
}