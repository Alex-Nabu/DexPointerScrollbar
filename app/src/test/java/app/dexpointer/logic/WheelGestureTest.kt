package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WheelGestureTest {
    private fun wheel() = WheelGesture(scrollSlopPx = 6f, cursorSlopPx = 18f)

    @Test
    fun holdThenVerticalDragScrollsBothDirections() {
        val gesture = wheel()
        gesture.onDown(300f, 400f)
        val held = gesture.onMove(301f, 402f)
        assertEquals(WheelPhase.HOLDING, held.phase)

        val down = gesture.onMove(302f, 430f)
        assertEquals(WheelPhase.SCROLLING, down.phase)
        assertTrue(down.scrollDy > 0f)

        val up = gesture.onMove(304f, 390f)
        assertEquals(WheelPhase.SCROLLING, up.phase)
        assertTrue(up.scrollDy < 0f)
        assertEquals(WheelPhase.SCROLLING, gesture.onUp())
    }

    @Test
    fun tapOnWheelDoesNothing() {
        val gesture = wheel()
        gesture.onDown(300f, 400f)
        val move = gesture.onMove(301f, 401f)
        assertEquals(0f, move.scrollDy, 0.01f)
        assertEquals(WheelPhase.HOLDING, gesture.onUp())
    }

    @Test
    fun sidewaysDragBeforeScrollMovesCursor() {
        val gesture = wheel()
        gesture.onDown(300f, 400f)
        val move = gesture.onMove(340f, 404f)
        assertEquals(WheelPhase.CURSOR, move.phase)
        assertTrue(move.cursorDx > 0f)
    }

    @Test
    fun queuedScrollKeepsTravelWhileBusy() {
        val queue = ScrollDispatchQueue()
        val first = queue.offer(0f, 20f)
        assertEquals(20f, first?.second)
        assertEquals(null, queue.offer(0f, 12f))
        assertEquals(null, queue.offer(0f, -4f))
        val next = queue.complete()
        assertEquals(8f, next?.second)
    }
}
