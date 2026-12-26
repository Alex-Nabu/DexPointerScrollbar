package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EdgeRevealTest {
    @Test
    fun topEdgeFiresOnceAfterTheLongerDwell() {
        val tracker = EdgeRevealTracker(edgePx = 3f, dwellMs = 280L, topDwellMs = 400L)
        assertNull(tracker.onCursor(y = 1f, height = 1080f, nowMs = 0L, enabled = true, includeTop = true))
        assertNull(tracker.onCursor(y = 0f, height = 1080f, nowMs = 280L, enabled = true, includeTop = true))
        assertEquals(
            ScreenEdge.TOP,
            tracker.onCursor(y = 0f, height = 1080f, nowMs = 400L, enabled = true, includeTop = true),
        )
        assertNull(tracker.onCursor(y = 0f, height = 1080f, nowMs = 900L, enabled = true, includeTop = true))
    }

    @Test
    fun topEdgeStaysQuietWhenTopTrackingIsOff() {
        val tracker = EdgeRevealTracker(edgePx = 3f, dwellMs = 280L, topDwellMs = 400L)
        assertNull(tracker.onCursor(y = 0f, height = 1080f, nowMs = 0L, enabled = true, includeTop = false))
        assertNull(tracker.onCursor(y = 0f, height = 1080f, nowMs = 800L, enabled = true, includeTop = false))
    }

    @Test
    fun bottomEdgeFiresOnceAfterDwell() {
        val tracker = EdgeRevealTracker(edgePx = 3f, dwellMs = 100L)
        tracker.onCursor(y = 1079f, height = 1080f, nowMs = 0L, enabled = true)
        assertEquals(ScreenEdge.BOTTOM, tracker.onCursor(y = 1079f, height = 1080f, nowMs = 100L, enabled = true))
        assertNull(tracker.onCursor(y = 1079f, height = 1080f, nowMs = 400L, enabled = true))
    }

    @Test
    fun leavingTheEdgeArmsTheNextReveal() {
        val tracker = EdgeRevealTracker(edgePx = 3f, dwellMs = 100L)
        tracker.onCursor(y = 1079f, height = 1080f, nowMs = 0L, enabled = true)
        assertEquals(ScreenEdge.BOTTOM, tracker.onCursor(y = 1079f, height = 1080f, nowMs = 100L, enabled = true))
        assertNull(tracker.onCursor(y = 900f, height = 1080f, nowMs = 140L, enabled = true))
        tracker.onCursor(y = 1078f, height = 1080f, nowMs = 200L, enabled = true)
        assertEquals(ScreenEdge.BOTTOM, tracker.onCursor(y = 1078f, height = 1080f, nowMs = 300L, enabled = true))
    }

    @Test
    fun phoneDisplayDoesNotArmReveal() {
        val tracker = EdgeRevealTracker()
        assertNull(tracker.onCursor(y = 1079f, height = 1080f, nowMs = 0L, enabled = false))
        assertNull(tracker.onCursor(y = 1079f, height = 1080f, nowMs = 1000L, enabled = false))
    }
}
