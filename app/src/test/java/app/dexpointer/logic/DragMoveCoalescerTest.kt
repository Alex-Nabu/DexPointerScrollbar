package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragMoveCoalescerTest {
    @Test
    fun burstOfMovesKeepsOnlyTheLatestPoint() {
        val coalescer = DragMoveCoalescer()
        coalescer.start(0f, 0f)
        assertFalse(coalescer.offer(4f, 1f))
        assertFalse(coalescer.offer(12f, 3f))
        assertFalse(coalescer.offer(40f, 9f))
        assertTrue(coalescer.inFlight)

        val next = coalescer.complete()
        assertEquals(40f to 9f, next)
        assertFalse(coalescer.inFlight)
        assertNull(coalescer.complete())
    }

    @Test
    fun verticalReversalKeepsOnlyTheLatestReversedPoint() {
        val coalescer = DragMoveCoalescer()
        coalescer.start(40f, 200f)
        assertFalse(coalescer.offer(40f, 160f))
        assertFalse(coalescer.offer(40f, 120f))
        assertFalse(coalescer.offer(40f, 150f))
        assertFalse(coalescer.offer(40f, 190f))
        assertEquals(40f to 190f, coalescer.complete())
        assertTrue(coalescer.offer(40f, 230f))
    }

    @Test
    fun idleOfferDispatchesImmediatelyAndDoesNotReplayOldPoints() {
        val coalescer = DragMoveCoalescer()
        coalescer.start(10f, 10f)
        assertNull(coalescer.complete())
        assertTrue(coalescer.offer(18f, 14f))
        coalescer.dispatched(18f, 14f)
        assertFalse(coalescer.offer(18f, 14f))
        assertNull(coalescer.complete())
    }
}
