package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class QuickActionTest {
    @Test
    fun defaultSlotsAreCloseHomeBackRecents() {
        assertEquals(
            listOf(QuickAction.CLOSE, QuickAction.HOME, QuickAction.BACK, QuickAction.RECENTS),
            QuickAction.DEFAULT_SLOTS,
        )
        assertEquals(QuickAction.DEFAULT_SLOTS, PointerSettings().buttonSlots)
        assertFalse(QuickAction.entries.any { it.name == QuickAction.REMOVED_SHOW_WINDOW_BAR })
        assertFalse(QuickAction.DEFAULT_SLOTS.contains(QuickAction.CMD_LEFT))
        assertFalse(QuickAction.DEFAULT_SLOTS.contains(QuickAction.CMD_DOWN))
        assertEquals("Cmd←", QuickAction.CMD_LEFT.shortLabel())
        assertEquals("Cmd↓", QuickAction.CMD_DOWN.shortLabel())
    }

    @Test
    fun cmdArrowSlotsRoundTripThroughTheCodec() {
        val original = PointerSettings(
            buttonSlots = listOf(
                QuickAction.CMD_LEFT,
                QuickAction.CMD_DOWN,
                QuickAction.BACK,
                QuickAction.RECENTS,
            ),
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(original))
        assertEquals(original.buttonSlots, decoded.buttonSlots)
    }

    @Test
    fun removedWindowBarSlotsMigrateToTheSlotDefault() {
        val decoded = SettingsCodec.decode(
            mapOf(
                SettingsCodec.KEY_BUTTON_SLOT_0 to QuickAction.REMOVED_SHOW_WINDOW_BAR,
                SettingsCodec.KEY_BUTTON_SLOT_1 to QuickAction.REMOVED_SHOW_WINDOW_BAR,
                SettingsCodec.KEY_BUTTON_SLOT_2 to QuickAction.COPY.name,
                SettingsCodec.KEY_BUTTON_SLOT_3 to QuickAction.REMOVED_SHOW_WINDOW_BAR,
            ),
        )
        assertEquals(
            listOf(QuickAction.CLOSE, QuickAction.HOME, QuickAction.COPY, QuickAction.RECENTS),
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
