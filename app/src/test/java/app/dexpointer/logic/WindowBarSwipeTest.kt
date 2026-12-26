package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowBarSwipeTest {
    @Test
    fun swipeEndsAtTheMeasuredDepthOnA1080pDisplay() {
        assertEquals(960f, WindowBarSwipe.startX(1920f), 0.01f)
        assertEquals(600f, WindowBarSwipe.endY(1080f), 0.01f)
        assertEquals(444f, WindowBarSwipe.endY(800f), 0.01f)
        assertEquals(600L, WindowBarSwipe.DURATION_MS)
        assertEquals(500L, WindowBarSwipe.TOP_DWELL_MS)
        assertTrue(WindowBarSwipe.CALLBACK_TIMEOUT_MS > WindowBarSwipe.DURATION_MS)
        assertTrue(WindowBarSwipe.CALLBACK_TIMEOUT_MS > 900L)
    }

    @Test
    fun onlyAWindowAnchoredToTheDisplayCountsAsFillingIt() {
        assertTrue(WindowBarSwipe.windowFillsDisplay(0f, 0f, 1920f, 1080f, 1920f, 1080f))
        assertTrue(WindowBarSwipe.windowFillsDisplay(0f, 24f, 1920f, 1000f, 1920f, 1080f))
        assertFalse(WindowBarSwipe.windowFillsDisplay(200f, 120f, 1400f, 900f, 1920f, 1080f))
        assertFalse(WindowBarSwipe.windowFillsDisplay(0f, 0f, 800f, 600f, 1920f, 1080f))
    }
}
