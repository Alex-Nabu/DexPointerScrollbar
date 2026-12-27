package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopEdgeDwellTest {
    @Test
    fun firesOnceAfterAStillSecondOnTheTopEdge() {
        val dwell = TopEdgeDwell(dwellMs = 1_000L, cooldownMs = 2_000L)
        assertFalse(dwell.onCursor(x = 40f, y = 1f, nowMs = 0L, enabled = true))
        assertFalse(dwell.onCursor(x = 40f, y = 1f, nowMs = 200L, enabled = true))
        assertFalse(dwell.onCursor(x = 40f, y = 1f, nowMs = 999L, enabled = true))
        assertTrue(dwell.onCursor(x = 40f, y = 1f, nowMs = 1_000L, enabled = true))
        assertFalse(dwell.onCursor(x = 40f, y = 0f, nowMs = 1_400L, enabled = true))
        assertFalse(dwell.onCursor(x = 40f, y = 0f, nowMs = 3_200L, enabled = true))
    }

    @Test
    fun horizontalMovementAlongTheTopEdgeRestartsTheWait() {
        val dwell = TopEdgeDwell(dwellMs = 1_000L, cooldownMs = 2_000L)
        assertFalse(dwell.onCursor(x = 40f, y = 0f, nowMs = 0L, enabled = true))
        assertFalse(dwell.onCursor(x = 40f, y = 0f, nowMs = 800L, enabled = true))
        assertFalse(dwell.onCursor(x = 80f, y = 0f, nowMs = 900L, enabled = true))
        assertFalse(dwell.onCursor(x = 80f, y = 0f, nowMs = 1_800L, enabled = true))
        assertTrue(dwell.onCursor(x = 80f, y = 0f, nowMs = 1_900L, enabled = true))
    }

    @Test
    fun clickOrScrollRestartsTheStillWait() {
        val dwell = TopEdgeDwell(dwellMs = 1_000L, cooldownMs = 2_000L)
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 0L, enabled = true))
        dwell.interrupt(nowMs = 700L)
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 1_600L, enabled = true))
        assertTrue(dwell.onCursor(x = 10f, y = 0f, nowMs = 1_700L, enabled = true))
    }

    @Test
    fun rearmsOnlyAfterLeavingPastSixtyPixels() {
        val dwell = TopEdgeDwell(dwellMs = 1_000L, cooldownMs = 2_000L)
        dwell.onCursor(x = 10f, y = 0f, nowMs = 0L, enabled = true)
        assertTrue(dwell.onCursor(x = 10f, y = 0f, nowMs = 1_000L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 40f, nowMs = 1_100L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 1_200L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 2_200L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 80f, nowMs = 2_300L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 2_400L, enabled = true))
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 3_000L, enabled = true))
        assertTrue(dwell.onCursor(x = 10f, y = 0f, nowMs = 3_400L, enabled = true))
    }

    @Test
    fun phoneOrDragDoesNotFire() {
        val dwell = TopEdgeDwell()
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 0L, enabled = false))
        assertFalse(dwell.onCursor(x = 10f, y = 0f, nowMs = 1_000L, enabled = false))
    }
}
