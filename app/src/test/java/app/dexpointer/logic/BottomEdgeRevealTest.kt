package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomEdgeRevealTest {
    @Test
    fun firesWhenTheCursorReachesTheBottomEdge() {
        val reveal = BottomEdgeReveal(cooldownMs = 1_500L)
        assertFalse(reveal.onCursor(y = 1000f, height = 1080f, nowMs = 0L, enabled = true))
        assertTrue(reveal.onCursor(y = 1078f, height = 1080f, nowMs = 10L, enabled = true))
        assertFalse(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 20L, enabled = true))
    }

    @Test
    fun rearmsOnlyAfterMovingUpAndWaitingForTheCooldown() {
        val reveal = BottomEdgeReveal(cooldownMs = 1_500L)
        assertTrue(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 0L, enabled = true))
        assertFalse(reveal.onCursor(y = 1020f, height = 1080f, nowMs = 100L, enabled = true))
        assertFalse(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 200L, enabled = true))
        assertFalse(reveal.onCursor(y = 990f, height = 1080f, nowMs = 300L, enabled = true))
        assertFalse(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 400L, enabled = true))
        assertFalse(reveal.onCursor(y = 990f, height = 1080f, nowMs = 1_600L, enabled = true))
        assertTrue(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 1_600L, enabled = true))
    }

    @Test
    fun phoneDisplayDoesNotFire() {
        val reveal = BottomEdgeReveal()
        assertFalse(reveal.onCursor(y = 1079f, height = 1080f, nowMs = 0L, enabled = false))
    }
}
