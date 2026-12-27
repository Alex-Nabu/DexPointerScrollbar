package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragStrokeTest {
    @Test
    fun reverseContinuationStartsOnThePreviousRoundedEnd() {
        val upEnd = DragStroke.point(540.4f, 412.6f)
        val downTarget = DragStroke.point(540.4f, 468.2f)
        val next = DragStroke.nextPoint(upEnd.first, upEnd.second, downTarget.first, downTarget.second)
        assertEquals(540f, upEnd.first, 0f)
        assertEquals(413f, upEnd.second, 0f)
        assertEquals(upEnd.first, DragStroke.snap(upEnd.first), 0f)
        assertEquals(upEnd.second, DragStroke.snap(upEnd.second), 0f)
        assertEquals(540f to 468f, next)
        assertTrue(next.second > upEnd.second)
    }

    @Test
    fun turnaroundPauseHoldsTheSamePixelInsteadOfDroppingTheStroke() {
        val held = DragStroke.nextPoint(320.2f, 500.7f, pendingX = null, pendingY = null)
        assertEquals(320f to 501f, held)
        val samePixel = DragStroke.nextPoint(320f, 501f, pendingX = 320.3f, pendingY = 500.8f)
        assertEquals(held, samePixel)
    }

    @Test
    fun verticalReversalKeepsAContinuedPointAfterTheTurn() {
        var x = 200f
        var y = 640f
        val dispatched = ArrayList<Pair<Float, Float>>()
        fun segment(pendingX: Float?, pendingY: Float?) {
            val next = DragStroke.nextPoint(x, y, pendingX, pendingY)
            dispatched += next
            x = next.first
            y = next.second
        }
        segment(200f, 600f)
        segment(200f, 560f)
        segment(null, null)
        segment(200f, 590f)
        segment(200f, 630f)
        assertEquals(
            listOf(200f to 600f, 200f to 560f, 200f to 560f, 200f to 590f, 200f to 630f),
            dispatched,
        )
        assertTrue(dispatched[3].second > dispatched[2].second)
        assertTrue(dispatched[4].second > dispatched[3].second)
    }

    @Test
    fun samePixelHoldIsNotAContinuedMove() {
        assertFalse(DragStroke.moves(320.2f, 500.7f, 320.4f, 500.6f))
        assertTrue(DragStroke.moves(320f, 501f, 320f, 540f))
    }
}
