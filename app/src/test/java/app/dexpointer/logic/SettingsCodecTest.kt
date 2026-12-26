package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCodecTest {
    @Test
    fun defaultsUseDexCursorAndRightScrollWheel() {
        val defaults = PointerSettings()
        assertEquals(SidebarSide.RIGHT, defaults.sidebarSide)
        assertEquals(PointerSettings.DEFAULT_CURSOR_COLOR, defaults.cursorColor)
        assertEquals(0xFF111111.toInt(), defaults.cursorColor)
        assertEquals(24f, defaults.cursorSizeDp, 0.01f)
        assertEquals(CursorStyle.ARROW, defaults.cursorStyle)
        assertFalse(defaults.motionTrail)
        assertFalse(defaults.phoneKeyboard)
        assertTrue(defaults.topEdgeExitFullscreen)
        assertTrue(defaults.hapticsEnabled)
        assertTrue(defaults.invertedScroll)
    }

    @Test
    fun missingInvertedScrollMigratesExistingInstallsToOn() {
        val decoded = SettingsCodec.decode(
            mapOf(SettingsCodec.KEY_NATURAL_SCROLL to "false"),
        )
        assertTrue(decoded.invertedScroll)
        assertFalse(decoded.naturalScroll)
        val turnedOff = SettingsCodec.decode(
            mapOf(SettingsCodec.KEY_INVERTED_SCROLL to "false"),
        )
        assertFalse(turnedOff.invertedScroll)
    }

    @Test
    fun missingTopEdgeSettingDefaultsToOn() {
        val decoded = SettingsCodec.decode(emptyMap())
        assertTrue(decoded.topEdgeExitFullscreen)
        val turnedOff = SettingsCodec.decode(
            mapOf(SettingsCodec.KEY_TOP_EDGE_EXIT_FULLSCREEN to "false"),
        )
        assertFalse(turnedOff.topEdgeExitFullscreen)
    }

    @Test
    fun roundTripPreservesValues() {
        val original = PointerSettings(
            cursorSizeDp = 32f,
            cursorColor = 0xFFEF5350.toInt(),
            cursorSpeed = 2.1f,
            cursorAcceleration = 1.8f,
            sidebarSide = SidebarSide.LEFT,
            sidebarWidthDp = 36f,
            sidebarOpacity = 0.4f,
            hapticsEnabled = false,
            hapticIntensity = 0.3f,
            autoHideMs = 5000L,
            pointerVisible = false,
            displayPreference = DisplayPreference.EXTERNAL,
            naturalScroll = false,
            invertedScroll = false,
            wheelScrollSpeed = 1.6f,
            trackpadScrollSpeed = 0.8f,
            dragHoldMs = 280L,
            rightClickHoldMs = 1100L,
            cursorStyle = CursorStyle.DOT,
            motionTrail = true,
            phoneKeyboard = true,
            topEdgeExitFullscreen = false,
            buttonSlots = listOf(
                QuickAction.ZOOM_OUT,
                QuickAction.NOTIFICATIONS,
                QuickAction.COPY,
                QuickAction.LOCK_SCREEN,
            ),
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(original))
        assertEquals(original.sanitized(), decoded)
    }

    @Test
    fun decodeClampsOutOfRangeAndUnknownEnums() {
        val decoded = SettingsCodec.decode(
            mapOf(
                SettingsCodec.KEY_CURSOR_SIZE to "400",
                SettingsCodec.KEY_CURSOR_SPEED to "0.01",
                SettingsCodec.KEY_SIDEBAR_SIDE to "TOP",
                SettingsCodec.KEY_HAPTIC_INTENSITY to "4",
                SettingsCodec.KEY_AUTO_HIDE to "-20",
                SettingsCodec.KEY_DISPLAY_PREF to "MIRROR",
            ),
        )
        assertEquals(PointerSettings.MAX_CURSOR_DP, decoded.cursorSizeDp, 0.01f)
        assertEquals(PointerSettings.MIN_SPEED, decoded.cursorSpeed, 0.01f)
        assertEquals(SidebarSide.RIGHT, decoded.sidebarSide)
        assertEquals(1f, decoded.hapticIntensity, 0.01f)
        assertEquals(0L, decoded.autoHideMs)
        assertEquals(DisplayPreference.AUTO, decoded.displayPreference)
        assertFalse(decoded.sidebarSide == SidebarSide.LEFT)
    }

    @Test
    fun rightClickHoldStaysLongerThanDragHold() {
        val decoded = SettingsCodec.decode(
            mapOf(
                SettingsCodec.KEY_DRAG_HOLD to "500",
                SettingsCodec.KEY_RIGHT_CLICK_HOLD to "520",
            ),
        )
        assertEquals(500L, decoded.dragHoldMs)
        assertTrue(decoded.rightClickHoldMs >= decoded.dragHoldMs + TouchpadGestureRecognizer.MIN_HOLD_GAP_MS)
    }

    @Test
    fun legacyWhiteDefaultMigratesToBlackDexCursor() {
        val decoded = SettingsCodec.decode(
            mapOf(SettingsCodec.KEY_CURSOR_COLOR to PointerSettings.LEGACY_DEFAULT_CURSOR_COLOR.toString()),
        )
        assertEquals(PointerSettings.DEFAULT_CURSOR_COLOR, decoded.cursorColor)
    }
}
