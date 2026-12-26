package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowBarTest {
    @Test
    fun captionControlsAreRecognizedFromLabelsAndIds() {
        assertTrue(WindowBar.isRestore("Restore", null, "maximize_window"))
        assertTrue(WindowBar.isMaximize(null, "Maximize window", null))
        assertTrue(WindowBar.isCaptionMenu("Window menu", null, null))
        assertTrue(WindowBar.isCaptionChrome(null, null, "com.android.systemui:id/caption"))
        assertTrue(WindowBar.isExitFullscreen(null, "Exit full screen", null))
        assertTrue(WindowBar.isMaximizeButton(null, null, "com.android.systemui:id/maximize_window"))
        assertFalse(WindowBar.isMaximize("Close", "Close window", "close_window"))
        assertTrue(WindowBar.isClose("Close", "Close window", "close_window"))
    }

    @Test
    fun exitPriorityPrefersRestoreAndIgnoresClose() {
        assertEquals(50, WindowBar.exitPriority(null, "Exit immersive", null, windowFillsDisplay = true))
        assertEquals(40, WindowBar.exitPriority("Restore", null, null, windowFillsDisplay = true))
        assertEquals(30, WindowBar.exitPriority(null, null, "maximize_window", windowFillsDisplay = true))
        assertEquals(0, WindowBar.exitPriority(null, null, "maximize_window", windowFillsDisplay = false))
        assertEquals(20, WindowBar.exitPriority(null, null, "maximize_menu", windowFillsDisplay = true))
        assertEquals(0, WindowBar.exitPriority("Close", "Close window", "close_window", windowFillsDisplay = true))
    }

    @Test
    fun nearlyFullWindowCountsAsMaximized() {
        assertTrue(WindowBar.windowLooksMaximized(1180f, 760f, 1200f, 800f))
        assertFalse(WindowBar.windowLooksMaximized(700f, 500f, 1200f, 800f))
    }

    @Test
    fun onlyAWindowAnchoredToTheDisplayCountsAsFillingIt() {
        assertTrue(WindowBar.windowFillsDisplay(0f, 0f, 1920f, 1080f, 1920f, 1080f))
        assertTrue(WindowBar.windowFillsDisplay(0f, 24f, 1920f, 1000f, 1920f, 1080f))
        assertFalse(WindowBar.windowFillsDisplay(200f, 120f, 1400f, 900f, 1920f, 1080f))
        assertFalse(WindowBar.windowFillsDisplay(0f, 0f, 800f, 600f, 1920f, 1080f))
    }
}
