package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMotionTest {
    private val bounds = DisplayBounds(1920f, 1080f)

    @Test
    fun drawnCursorMovesTowardTheTargetAndSettles() {
        val motion = CursorMotion(follow = 0.5f, predictMs = 0f, settlePx = 0.5f)
        motion.snap(CursorPoint(100f, 100f), 0L)
        motion.setTarget(CursorPoint(140f, 100f), 16L)
        val mid = motion.sample(16L, bounds)
        assertTrue(mid.x > 100f)
        assertTrue(mid.x < 140f)
        var settled = mid
        repeat(12) { step ->
            settled = motion.sample(32L + step * 16L, bounds)
        }
        assertEquals(140f, settled.x, 0.6f)
        assertEquals(100f, settled.y, 0.6f)
    }

    @Test
    fun largeJumpSnapsInsteadOfSlidingAcrossTheDisplay() {
        val motion = CursorMotion()
        motion.snap(CursorPoint(10f, 10f), 0L)
        motion.setTarget(CursorPoint(900f, 700f), 16L)
        assertEquals(900f, motion.drawnPoint().x, 0.01f)
        assertEquals(700f, motion.drawnPoint().y, 0.01f)
    }
}
