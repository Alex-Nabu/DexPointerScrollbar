package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuedDragTest {
    @Test
    fun longContinuedDragStaysActiveAcrossManySeconds() {
        val drag = ContinuedDrag()
        drag.start(nowMs = 1_000L, token = 1)
        var token = 1
        var now = 1_000L
        // A held drag that keeps receiving continuations for 12 seconds.
        repeat(40) {
            now += 300L
            token += 1
            drag.beginContinuation()
            drag.continued(now, token)
            assertFalse(drag.onStrokeCancelled(token - 1))
            assertTrue(drag.active)
            assertFalse(drag.needsRestart)
            assertFalse(drag.shouldRecoverAsStuck(now, timeoutMs = 900L))
        }
        assertEquals(41, drag.segments)
        assertTrue(drag.heldForMs(now) >= 12_000L)
        assertTrue(drag.active)
        drag.end()
        assertFalse(drag.active)
    }

    @Test
    fun stillHoldPastTheClickTimeoutDoesNotEndTheDrag() {
        val drag = ContinuedDrag()
        drag.start(nowMs = 0L, token = 7)
        val later = 5_000L
        assertTrue(drag.active)
        assertFalse(drag.shouldRecoverAsStuck(later, timeoutMs = 900L))
        assertTrue(drag.heldForMs(later) >= 5_000L)
        // Finger is still down, so a keepalive continuation can extend the hold.
        drag.beginContinuation()
        drag.continued(later, token = 8)
        assertTrue(drag.active)
        assertEquals(2, drag.segments)
    }

    @Test
    fun cancelledContinuedStrokeRestartsInsteadOfEndingTheDrag() {
        val drag = ContinuedDrag()
        drag.start(nowMs = 0L, token = 3)
        drag.beginContinuation()
        drag.continued(nowMs = 40L, token = 4)
        assertFalse(drag.onStrokeCancelled(token = 4))
        assertTrue(drag.active)
        assertTrue(drag.needsRestart)
        drag.beginContinuation()
        drag.continued(nowMs = 80L, token = 5)
        assertTrue(drag.active)
        assertFalse(drag.needsRestart)
    }

    @Test
    fun cancelDuringContinuationDispatchDoesNotDropTheNewStroke() {
        val drag = ContinuedDrag()
        drag.start(nowMs = 0L, token = 1)
        drag.beginContinuation()
        assertFalse(drag.onStrokeCancelled(token = 1))
        assertTrue(drag.active)
        assertFalse(drag.needsRestart)
        drag.continued(nowMs = 16L, token = 2)
        assertEquals(2, drag.currentToken)
        assertTrue(drag.active)
    }
}
