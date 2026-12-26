package app.dexpointer.logic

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
        assertFalse(WindowBar.isMaximize("Close", "Close window", "close_window"))
    }

    @Test
    fun nearlyFullWindowCountsAsMaximized() {
        assertTrue(WindowBar.windowLooksMaximized(1180f, 760f, 1200f, 800f))
        assertFalse(WindowBar.windowLooksMaximized(700f, 500f, 1200f, 800f))
    }
}
