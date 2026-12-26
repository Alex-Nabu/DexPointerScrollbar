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
        assertTrue(DisplayActionLabels.matches(DisplayAction.NOTIFICATIONS, null, "Notifications", null))
        assertTrue(DisplayActionLabels.matches(DisplayAction.BACK, null, null, "com.android.systemui:id/back"))
    }

    @Test
    fun systemBandKeepsAppContentFromMatchingTheTaskbar() {
        assertTrue(DisplayActionLabels.inSystemBand(DisplayAction.HOME, 1000, 1060, 1080))
        assertFalse(DisplayActionLabels.inSystemBand(DisplayAction.HOME, 200, 260, 1080))
        assertTrue(DisplayActionLabels.inSystemBand(DisplayAction.NOTIFICATIONS, 8, 40, 1080))
        assertFalse(DisplayActionLabels.inSystemBand(DisplayAction.NOTIFICATIONS, 400, 460, 1080))
    }
}
