package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMathTest {
    private val bounds = DisplayBounds(1000f, 800f)

    @Test
    fun moveAppliesSpeedAndStaysInsideBounds() {
        val moved = CursorMath.move(
            position = CursorPoint(100f, 100f),
            dx = 10f,
            dy = -4f,
            speed = 2f,
            acceleration = 1f,
            bounds = bounds,
        )
        assertEquals(120f, moved.x, 0.01f)
        assertEquals(92f, moved.y, 0.01f)
    }

    @Test
    fun moveClampsToDisplayEdges() {
        val moved = CursorMath.move(
            position = CursorPoint(990f, 4f),
            dx = 40f,
            dy = -20f,
            speed = 1f,
            acceleration = 1f,
            bounds = bounds,
        )
        assertEquals(999f, moved.x, 0.01f)
        assertEquals(0f, moved.y, 0.01f)
    }

    @Test
    fun accelerationIncreasesGainForLongerTravel() {
        val slow = CursorMath.move(CursorPoint(0f, 0f), 4f, 0f, 1f, 2f, bounds)
        val fast = CursorMath.move(CursorPoint(0f, 0f), 40f, 0f, 1f, 2f, bounds)
        val slowGain = slow.x / 4f
        val fastGain = fast.x / 40f
        assertTrue(fastGain > slowGain)
    }

    @Test
    fun rescaleKeepsRelativePositionAcrossDensityOrOrientationChange() {
        val rescaled = CursorMath.rescale(
            position = CursorPoint(250f, 400f),
            oldBounds = DisplayBounds(1000f, 800f),
            newBounds = DisplayBounds(2000f, 1200f),
        )
        assertEquals(500f, rescaled.x, 0.01f)
        assertEquals(600f, rescaled.y, 0.01f)
    }
}
