package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickActionTest {
    @Test
    fun defaultSlotsAreCloseHomeBackRecents() {
        assertEquals(
            listOf(QuickAction.CLOSE, QuickAction.HOME, QuickAction.BACK, QuickAction.RECENTS),
            QuickAction.DEFAULT_SLOTS,
        )
        assertEquals(QuickAction.DEFAULT_SLOTS, PointerSettings().buttonSlots)
        assertTrue(QuickAction.entries.contains(QuickAction.SHOW_WINDOW_BAR))
        assertFalse(QuickAction.DEFAULT_SLOTS.contains(QuickAction.SHOW_WINDOW_BAR))
        assertEquals("Bar", QuickAction.SHOW_WINDOW_BAR.shortLabel())
    }

    @Test
    fun savedWindowBarSlotsStayAssigned() {
        val decoded = SettingsCodec.decode(
            mapOf(
                SettingsCodec.KEY_BUTTON_SLOT_0 to QuickAction.SHOW_WINDOW_BAR.name,
                SettingsCodec.KEY_BUTTON_SLOT_1 to QuickAction.SHOW_WINDOW_BAR.name,
                SettingsCodec.KEY_BUTTON_SLOT_2 to QuickAction.COPY.name,
                SettingsCodec.KEY_BUTTON_SLOT_3 to QuickAction.SHOW_WINDOW_BAR.name,
            ),
        )
        assertEquals(
            listOf(
                QuickAction.SHOW_WINDOW_BAR,
                QuickAction.SHOW_WINDOW_BAR,
                QuickAction.COPY,
                QuickAction.SHOW_WINDOW_BAR,
            ),
            decoded.buttonSlots,
        )
    }

    @Test
    fun codecRoundTripsCustomSlotsAndFallsBackWhenUnknown() {
        val original = PointerSettings(
            buttonSlots = listOf(
                QuickAction.ZOOM_IN,
                QuickAction.ZOOM_OUT,
                QuickAction.COPY,
                QuickAction.PASTE,
            ),
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(original))
        assertEquals(original.buttonSlots, decoded.buttonSlots)

        val fallback = SettingsCodec.decode(
            mapOf(
                SettingsCodec.KEY_BUTTON_SLOT_0 to "NOT_AN_ACTION",
                SettingsCodec.KEY_BUTTON_SLOT_3 to QuickAction.SCREENSHOT.name,
            ),
        )
        assertEquals(QuickAction.CLOSE, fallback.buttonSlots[0])
        assertEquals(QuickAction.SCREENSHOT, fallback.buttonSlots[3])
    }
}
