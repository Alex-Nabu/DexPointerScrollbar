package app.dexpointer.logic

/**
 * Encodes [PointerSettings] as a flat string map so persistence and unit tests
 * share the same validation rules.
 */
object SettingsCodec {
    const val KEY_CURSOR_SIZE = "cursor_size_dp"
    const val KEY_CURSOR_COLOR = "cursor_color"
    const val KEY_CURSOR_SPEED = "cursor_speed"
    const val KEY_CURSOR_ACCEL = "cursor_acceleration"
    const val KEY_SIDEBAR_SIDE = "sidebar_side"
    const val KEY_SIDEBAR_WIDTH = "sidebar_width_dp"
    const val KEY_SIDEBAR_OPACITY = "sidebar_opacity"
    const val KEY_HAPTICS = "haptics_enabled"
    const val KEY_HAPTIC_INTENSITY = "haptic_intensity"
    const val KEY_AUTO_HIDE = "auto_hide_ms"
    const val KEY_POINTER_VISIBLE = "pointer_visible"
    const val KEY_DISPLAY_PREF = "display_preference"
    const val KEY_NATURAL_SCROLL = "natural_scroll"
    const val KEY_INVERTED_SCROLL = "inverted_scroll"
    const val KEY_WHEEL_SCROLL_SPEED = "wheel_scroll_speed"
    const val KEY_TRACKPAD_SCROLL_SPEED = "trackpad_scroll_speed"
    const val KEY_DRAG_HOLD = "drag_hold_ms"
    const val KEY_RIGHT_CLICK_HOLD = "right_click_hold_ms"
    const val KEY_CURSOR_STYLE = "cursor_style_version"
    const val KEY_POINTER_STYLE = "pointer_style"
    const val KEY_MOTION_TRAIL = "motion_trail"
    const val KEY_PHONE_KEYBOARD = "phone_keyboard"
    const val KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE = "show_window_bar_at_top_edge"
    const val KEY_WINDOW_BAR_METHOD = "window_bar_method"
    const val KEY_BUTTON_SLOT_0 = "button_slot_0"
    const val KEY_BUTTON_SLOT_1 = "button_slot_1"
    const val KEY_BUTTON_SLOT_2 = "button_slot_2"
    const val KEY_BUTTON_SLOT_3 = "button_slot_3"

    fun encode(settings: PointerSettings): Map<String, String> {
        val clean = settings.sanitized()
        return mapOf(
            KEY_CURSOR_SIZE to clean.cursorSizeDp.toString(),
            KEY_CURSOR_COLOR to clean.cursorColor.toString(),
            KEY_CURSOR_SPEED to clean.cursorSpeed.toString(),
            KEY_CURSOR_ACCEL to clean.cursorAcceleration.toString(),
            KEY_SIDEBAR_SIDE to clean.sidebarSide.name,
            KEY_SIDEBAR_WIDTH to clean.sidebarWidthDp.toString(),
            KEY_SIDEBAR_OPACITY to clean.sidebarOpacity.toString(),
            KEY_HAPTICS to clean.hapticsEnabled.toString(),
            KEY_HAPTIC_INTENSITY to clean.hapticIntensity.toString(),
            KEY_AUTO_HIDE to clean.autoHideMs.toString(),
            KEY_POINTER_VISIBLE to clean.pointerVisible.toString(),
            KEY_DISPLAY_PREF to clean.displayPreference.name,
            KEY_NATURAL_SCROLL to clean.naturalScroll.toString(),
            KEY_INVERTED_SCROLL to clean.invertedScroll.toString(),
            KEY_WHEEL_SCROLL_SPEED to clean.wheelScrollSpeed.toString(),
            KEY_TRACKPAD_SCROLL_SPEED to clean.trackpadScrollSpeed.toString(),
            KEY_DRAG_HOLD to clean.dragHoldMs.toString(),
            KEY_RIGHT_CLICK_HOLD to clean.rightClickHoldMs.toString(),
            KEY_CURSOR_STYLE to CURSOR_STYLE_VERSION,
            KEY_POINTER_STYLE to clean.cursorStyle.name,
            KEY_MOTION_TRAIL to clean.motionTrail.toString(),
            KEY_PHONE_KEYBOARD to clean.phoneKeyboard.toString(),
            KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE to clean.showWindowBarAtTopEdge.toString(),
            KEY_WINDOW_BAR_METHOD to clean.windowBarMethod.name,
            KEY_BUTTON_SLOT_0 to clean.buttonSlots[0].name,
            KEY_BUTTON_SLOT_1 to clean.buttonSlots[1].name,
            KEY_BUTTON_SLOT_2 to clean.buttonSlots[2].name,
            KEY_BUTTON_SLOT_3 to clean.buttonSlots[3].name,
        )
    }

    fun decode(values: Map<String, String?>): PointerSettings {
        val defaults = PointerSettings()
        return PointerSettings(
            cursorSizeDp = values[KEY_CURSOR_SIZE].toFloatOr(defaults.cursorSizeDp),
            cursorColor = migratedCursorColor(values),
            cursorSpeed = values[KEY_CURSOR_SPEED].toFloatOr(defaults.cursorSpeed),
            cursorAcceleration = values[KEY_CURSOR_ACCEL].toFloatOr(defaults.cursorAcceleration),
            sidebarSide = values[KEY_SIDEBAR_SIDE].toEnumOr(defaults.sidebarSide),
            sidebarWidthDp = values[KEY_SIDEBAR_WIDTH].toFloatOr(defaults.sidebarWidthDp),
            sidebarOpacity = values[KEY_SIDEBAR_OPACITY].toFloatOr(defaults.sidebarOpacity),
            hapticsEnabled = values[KEY_HAPTICS].toBooleanOr(defaults.hapticsEnabled),
            hapticIntensity = values[KEY_HAPTIC_INTENSITY].toFloatOr(defaults.hapticIntensity),
            autoHideMs = values[KEY_AUTO_HIDE].toLongOr(defaults.autoHideMs),
            pointerVisible = values[KEY_POINTER_VISIBLE].toBooleanOr(defaults.pointerVisible),
            displayPreference = values[KEY_DISPLAY_PREF].toEnumOr(defaults.displayPreference),
            naturalScroll = values[KEY_NATURAL_SCROLL].toBooleanOr(defaults.naturalScroll),
            // Existing installs have no inverted-scroll key. Move them to the new default, on.
            invertedScroll = values[KEY_INVERTED_SCROLL].toBooleanOr(defaults.invertedScroll),
            wheelScrollSpeed = values[KEY_WHEEL_SCROLL_SPEED].toFloatOr(defaults.wheelScrollSpeed),
            trackpadScrollSpeed = values[KEY_TRACKPAD_SCROLL_SPEED].toFloatOr(defaults.trackpadScrollSpeed),
            dragHoldMs = values[KEY_DRAG_HOLD].toLongOr(defaults.dragHoldMs),
            rightClickHoldMs = values[KEY_RIGHT_CLICK_HOLD].toLongOr(defaults.rightClickHoldMs),
            cursorStyle = values[KEY_POINTER_STYLE].toEnumOr(defaults.cursorStyle),
            motionTrail = values[KEY_MOTION_TRAIL].toBooleanOr(defaults.motionTrail),
            phoneKeyboard = values[KEY_PHONE_KEYBOARD].toBooleanOr(defaults.phoneKeyboard),
            showWindowBarAtTopEdge = values[KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE].toBooleanOr(defaults.showWindowBarAtTopEdge),
            windowBarMethod = WindowBarMethod.parse(values[KEY_WINDOW_BAR_METHOD]),
            buttonSlots = listOf(
                QuickAction.parse(values[KEY_BUTTON_SLOT_0], QuickAction.DEFAULT_SLOTS[0]),
                QuickAction.parse(values[KEY_BUTTON_SLOT_1], QuickAction.DEFAULT_SLOTS[1]),
                QuickAction.parse(values[KEY_BUTTON_SLOT_2], QuickAction.DEFAULT_SLOTS[2]),
                QuickAction.parse(values[KEY_BUTTON_SLOT_3], QuickAction.DEFAULT_SLOTS[3]),
            ),
        ).sanitized()
    }

    private fun migratedCursorColor(values: Map<String, String?>): Int {
        val stored = values[KEY_CURSOR_COLOR].toIntOr(PointerSettings.DEFAULT_CURSOR_COLOR)
        val style = values[KEY_CURSOR_STYLE]
        // The first build defaulted to a white arrow. Move that old default to
        // the current DeX-style black arrow, and leave any other chosen color alone.
        if (style != CURSOR_STYLE_VERSION && stored == PointerSettings.LEGACY_DEFAULT_CURSOR_COLOR) {
            return PointerSettings.DEFAULT_CURSOR_COLOR
        }
        return stored
    }

    const val CURSOR_STYLE_VERSION = "2"

    private fun String?.toFloatOr(fallback: Float): Float = this?.toFloatOrNull() ?: fallback
    private fun String?.toIntOr(fallback: Int): Int = this?.toIntOrNull() ?: fallback
    private fun String?.toLongOr(fallback: Long): Long = this?.toLongOrNull() ?: fallback
    private fun String?.toBooleanOr(fallback: Boolean): Boolean = when (this) {
        "true" -> true
        "false" -> false
        else -> fallback
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOr(fallback: T): T {
        if (this == null) return fallback
        return enumValues<T>().firstOrNull { it.name == this } ?: fallback
    }
}
