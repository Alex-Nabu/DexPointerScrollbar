package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayActionLabelsTest {
    @Test
    fun matchesDexTaskbarLabels() {
        assertTrue(DisplayActionLabels.matches(DisplayAction.BACK, null, "Back", null))
        assertTrue(DisplayActionLabels.matches(DisplayAction.HOME, "Home", null, null))
        assertTrue(DisplayActionLabels.matches(DisplayAction.RECENTS, null, "Recent apps", null))
        assertTrue(DisplayActionLabels.matches(DisplayAction.CLOSE, null, "Close", null))
        assertTrue(DisplayActionLabels.matches(DisplayAction.BACK, null, null, "com.android.systemui:id/back"))
        assertTrue(DisplayActionLabels.matches(DisplayAction.CLOSE, null, null, "close_window"))
    }

    @Test
    fun systemBandKeepsAppContentFromMatchingTheTaskbar() {
        assertTrue(DisplayActionLabels.inSystemBand(DisplayAction.HOME, 1000, 1060, 1080))
        assertFalse(DisplayActionLabels.inSystemBand(DisplayAction.HOME, 200, 260, 1080))
        assertTrue(DisplayActionLabels.inSystemBand(DisplayAction.CLOSE, 8, 40, 1080))
        assertFalse(DisplayActionLabels.inSystemBand(DisplayAction.CLOSE, 400, 460, 1080))
    }
}
