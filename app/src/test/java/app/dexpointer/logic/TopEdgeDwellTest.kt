package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopEdgeDwellTest {
    @Test
    fun firesOnceAfterDwellOnTheTopEdge() {
        val dwell = TopEdgeDwell(dwellMs = 300L, cooldownMs = 2_000L)
        assertFalse(dwell.onCursor(y = 1f, nowMs = 0L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 200L, enabled = true))
        assertTrue(dwell.onCursor(y = 0f, nowMs = 300L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 800L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 3_000L, enabled = true))
    }

    @Test
    fun rearmsOnlyAfterLeavingPastSixtyPixels() {
        val dwell = TopEdgeDwell(dwellMs = 300L, cooldownMs = 2_000L)
        dwell.onCursor(y = 0f, nowMs = 0L, enabled = true)
        assertTrue(dwell.onCursor(y = 0f, nowMs = 300L, enabled = true))
        assertFalse(dwell.onCursor(y = 40f, nowMs = 400L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 500L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 900L, enabled = true))
        assertFalse(dwell.onCursor(y = 80f, nowMs = 1_000L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 1_100L, enabled = true))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 1_400L, enabled = true))
        assertTrue(dwell.onCursor(y = 0f, nowMs = 2_400L, enabled = true))
    }

    @Test
    fun phoneOrDragDoesNotFire() {
        val dwell = TopEdgeDwell()
        assertFalse(dwell.onCursor(y = 0f, nowMs = 0L, enabled = false))
        assertFalse(dwell.onCursor(y = 0f, nowMs = 1_000L, enabled = false))
    }
}
