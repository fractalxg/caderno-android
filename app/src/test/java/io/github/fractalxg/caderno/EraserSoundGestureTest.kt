package io.github.fractalxg.caderno

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EraserSoundGestureTest {
    @Test
    fun penContactAndJitterRemainSilentUntilActualTravel() {
        val input = EraserAudioInput()
        input.begin(50f, 100f, 0L)
        repeat(15) { frame ->
            val jitter = if (frame % 2 == 0) 0.8f else -0.8f
            assertNull(input.move(50f + jitter, 100f - jitter, (frame + 1) * 16L))
        }
        val drag = input.move(53f, 100f, 256L)!!
        assertTrue(drag.dx >= 2.4f)
        assertNull(input.move(53.3f, 100.2f, 272L))
        assertNull(input.move(53.9f, 100.2f, 380L))
        assertTrue(input.move(50f, 100f, 396L)!!.dx < 0f)
    }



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
