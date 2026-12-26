package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureGateTest {
    @Test
    fun lateCallbackDoesNotClearANewerGesture() {
        val gate = GestureGate()
        val first = gate.begin(0L)
        val second = gate.begin(20L)
        assertFalse(gate.finish(first))
        assertTrue(gate.inFlight())
        assertTrue(gate.finish(second))
        assertFalse(gate.inFlight())
    }

    @Test
    fun unfinishedGestureBecomesStuckAfterTimeout() {
        val gate = GestureGate()
        gate.begin(100L)
        assertFalse(gate.isStuck(300L, 400L))
        assertTrue(gate.isStuck(500L, 400L))
        gate.reset()
        assertFalse(gate.inFlight())
        assertFalse(gate.isStuck(900L, 400L))
    }
}
