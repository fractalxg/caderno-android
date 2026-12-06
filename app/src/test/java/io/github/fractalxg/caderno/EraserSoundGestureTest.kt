package io.github.fractalxg.caderno

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EraserSoundGestureTest {
    @Test
    fun silenceUntilThePenMovesIncludingSlowMovements() {
        val gesture = EraserSoundGesture()
        assertNull(gesture.move(0f, 0f, 100))
        assertNull(gesture.move(0.3f, 0f, 16))
        assertFalse(gesture.move(0.31f, 0f, 16)!!.reversed)
    }

    @Test
    fun eachBackAndForthReversalTriggersAStroke() {
        val gesture = EraserSoundGesture()
        assertFalse(gesture.move(0f, 4f, 16)!!.reversed)
        assertTrue(gesture.move(0f, -4f, 16)!!.reversed)
        assertTrue(gesture.move(0f, 4f, 16)!!.reversed)
        assertTrue(gesture.move(0f, -4f, 16)!!.reversed)
        gesture.reset()
        assertFalse(gesture.move(0f, 4f, 16)!!.reversed)
    }

    @Test
    fun longerMovementInTheSameTimeGetsAHigherPlaybackSpeed() {
        val slow = EraserSoundGesture().move(1f, 0f, 16)!!
        val fast = EraserSoundGesture().move(8f, 0f, 16)!!
        assertTrue(fast.speed > slow.speed)
    }
}
