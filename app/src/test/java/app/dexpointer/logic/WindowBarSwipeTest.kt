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
        assertEquals(700f, WindowBarSwipe.slowEndY(1080f), 0.01f)
        assertEquals(600L, WindowBarSwipe.DURATION_MS)
        assertEquals(500L, WindowBarSwipe.TOP_DWELL_MS)
        assertTrue(WindowBarSwipe.CALLBACK_TIMEOUT_MS > WindowBarSwipe.SEGMENTED_DURATION_MS)
        assertTrue(WindowBarSwipe.CALLBACK_TIMEOUT_MS > 900L)
        assertTrue(WindowBarSwipe.AOSP_SWIPE_MS < 500L)
    }

    @Test
    fun experimentMethodsKeepTheRequestedShape() {
        val a = WindowBarSwipe.strokes(WindowBarMethod.A, 1920f, 1080f, 100f).single()
        assertEquals(960f, a.startX, 0.01f)
        assertEquals(0f, a.startY, 0.01f)
        assertEquals(600f, a.endY, 0.01f)
        assertEquals(600L, a.durationMs)

        val b = WindowBarSwipe.strokes(WindowBarMethod.B, 1920f, 1080f, 100f)
        assertEquals(2, b.size)
        assertEquals(400L, b[0].durationMs)
        assertTrue(b[0].willContinue)
        assertEquals(0f, b[0].endY, 0.01f)
        assertEquals(600f, b[1].endY, 0.01f)
        assertFalse(b[1].willContinue)

        val c = WindowBarSwipe.strokes(WindowBarMethod.C, 1920f, 1080f, 100f).single()
        assertEquals(1f, c.startY, 0.01f)
        assertEquals(700f, c.endY, 0.01f)
        assertEquals(1000L, c.durationMs)

        val d = WindowBarSwipe.strokes(WindowBarMethod.D, 1920f, 1080f, 240f).single()
        assertEquals(240f, d.startX, 0.01f)
        assertEquals(0f, d.startY, 0.01f)

        val e = WindowBarSwipe.strokes(WindowBarMethod.E, 1920f, 1080f, 100f)
        assertTrue(e.size > 10)
        assertEquals(0f, e.first().startY, 0.01f)
        assertEquals(600f, e.last().endY, 0.01f)
        assertEquals(1500L, WindowBarSwipe.durationMs(e))
        assertTrue(e.dropLast(1).all { it.willContinue && it.durationMs == 16L })
        assertFalse(e.last().willContinue)

        val f = WindowBarSwipe.strokes(WindowBarMethod.F, 1920f, 1080f, 100f).single()
        assertEquals(0f, f.startY, 0.01f)
        assertEquals(160f, f.endY, 0.01f)
        assertEquals(320L, f.durationMs)

        assertTrue(WindowBarSwipe.strokes(WindowBarMethod.G, 1920f, 1080f, 100f).isEmpty())
        assertEquals(WindowBarMethod.A, WindowBarMethod.parse(null))
        assertEquals(WindowBarMethod.A, PointerSettings().windowBarMethod)
    }

    @Test
    fun captionMatcherIgnoresCloseAndPlainImmersive() {
        assertEquals(3, WindowBarCaption.score("Restore", null))
        assertEquals(4, WindowBarCaption.score(null, "Exit immersive"))
        assertEquals(0, WindowBarCaption.score("Close", null))
        assertEquals(0, WindowBarCaption.score("Immersive", null))
        assertEquals(0, WindowBarCaption.score("Maximize", null))
    }

    @Test
    fun onlyAWindowAnchoredToTheDisplayCountsAsFillingIt() {
        assertTrue(WindowBarSwipe.windowFillsDisplay(0f, 0f, 1920f, 1080f, 1920f, 1080f))
        assertTrue(WindowBarSwipe.windowFillsDisplay(0f, 24f, 1920f, 1000f, 1920f, 1080f))
        assertFalse(WindowBarSwipe.windowFillsDisplay(200f, 120f, 1400f, 900f, 1920f, 1080f))
        assertFalse(WindowBarSwipe.windowFillsDisplay(0f, 0f, 800f, 600f, 1920f, 1080f))
    }
}
