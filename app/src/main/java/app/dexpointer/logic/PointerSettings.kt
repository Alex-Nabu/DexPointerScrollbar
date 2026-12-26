package app.dexpointer.logic

enum class SidebarSide {
    LEFT,
    RIGHT,
}

enum class DisplayPreference {
    AUTO,
    PHONE,
    EXTERNAL,
}

data class PointerSettings(
    val cursorSizeDp: Float = 24f,
    val cursorColor: Int = DEFAULT_CURSOR_COLOR,
    val cursorSpeed: Float = 1.35f,
    val cursorAcceleration: Float = 1.25f,
    val sidebarSide: SidebarSide = SidebarSide.RIGHT,
    val sidebarWidthDp: Float = 28f,
    val sidebarOpacity: Float = 0.55f,
    val hapticsEnabled: Boolean = true,
    val hapticIntensity: Float = 0.7f,
    val autoHideMs: Long = 0L,
    val pointerVisible: Boolean = true,
    val displayPreference: DisplayPreference = DisplayPreference.AUTO,
    val naturalScroll: Boolean = true,
    val invertedScroll: Boolean = true,
    val wheelScrollSpeed: Float = ScrollSpeed.DEFAULT,
    val trackpadScrollSpeed: Float = ScrollSpeed.DEFAULT,
    val dragHoldMs: Long = TouchpadGestureRecognizer.DEFAULT_DRAG_HOLD_MS,
    val rightClickHoldMs: Long = TouchpadGestureRecognizer.DEFAULT_RIGHT_CLICK_HOLD_MS,
    val cursorStyle: CursorStyle = CursorStyle.ARROW,
    val motionTrail: Boolean = false,
    val phoneKeyboard: Boolean = false,
    val showWindowBarAtTopEdge: Boolean = false,
    val windowBarMethod: WindowBarMethod = WindowBarMethod.DEFAULT,
    val buttonSlots: List<QuickAction> = QuickAction.DEFAULT_SLOTS,
) {
    fun sanitized(): PointerSettings = copy(
        cursorSizeDp = cursorSizeDp.coerceIn(MIN_CURSOR_DP, MAX_CURSOR_DP),
        cursorSpeed = cursorSpeed.coerceIn(MIN_SPEED, MAX_SPEED),
        cursorAcceleration = cursorAcceleration.coerceIn(MIN_ACCEL, MAX_ACCEL),
        sidebarWidthDp = sidebarWidthDp.coerceIn(MIN_SIDEBAR_DP, MAX_SIDEBAR_DP),
        sidebarOpacity = sidebarOpacity.coerceIn(MIN_OPACITY, MAX_OPACITY),
        hapticIntensity = hapticIntensity.coerceIn(0f, 1f),
        autoHideMs = autoHideMs.coerceIn(0L, MAX_AUTO_HIDE_MS),
        wheelScrollSpeed = wheelScrollSpeed.coerceIn(ScrollSpeed.MIN, ScrollSpeed.MAX),
        trackpadScrollSpeed = trackpadScrollSpeed.coerceIn(ScrollSpeed.MIN, ScrollSpeed.MAX),
        dragHoldMs = dragHoldMs.coerceIn(
            TouchpadGestureRecognizer.MIN_DRAG_HOLD_MS,
            TouchpadGestureRecognizer.MAX_DRAG_HOLD_MS,
        ),
        rightClickHoldMs = rightClickHoldMs.coerceIn(
            TouchpadGestureRecognizer.MIN_RIGHT_CLICK_HOLD_MS,
            TouchpadGestureRecognizer.MAX_RIGHT_CLICK_HOLD_MS,
        ),
        buttonSlots = sanitizeSlots(buttonSlots),
    ).let { clean ->
        val minimumRightClick = clean.dragHoldMs + TouchpadGestureRecognizer.MIN_HOLD_GAP_MS
        if (clean.rightClickHoldMs >= minimumRightClick) {
            clean
        } else {
            clean.copy(
                rightClickHoldMs = minimumRightClick.coerceAtMost(TouchpadGestureRecognizer.MAX_RIGHT_CLICK_HOLD_MS),
            )
        }
    }

    companion object {
        fun sanitizeSlots(slots: List<QuickAction>): List<QuickAction> {
            return List(QuickAction.DEFAULT_SLOTS.size) { index ->
                slots.getOrNull(index) ?: QuickAction.DEFAULT_SLOTS[index]
            }
        }

        const val DEFAULT_CURSOR_COLOR: Int = 0xFF111111.toInt()
        const val DEFAULT_CURSOR_OUTLINE: Int = 0xFFFFFFFF.toInt()
        const val LEGACY_DEFAULT_CURSOR_COLOR: Int = 0xFFFFFFFF.toInt()
        const val MIN_CURSOR_DP = 16f
        const val MAX_CURSOR_DP = 64f
        const val MIN_SPEED = 0.4f
        const val MAX_SPEED = 3.5f
        const val MIN_ACCEL = 1f
        const val MAX_ACCEL = 2.5f
        const val MIN_SIDEBAR_DP = 16f
        const val MAX_SIDEBAR_DP = 56f
        const val MIN_OPACITY = 0.15f
        const val MAX_OPACITY = 1f
        const val MAX_AUTO_HIDE_MS = 30_000L

        val CURSOR_COLORS: IntArray = intArrayOf(
            0xFF111111.toInt(),
            0xFFFFFFFF.toInt(),
            0xFF4FC3F7.toInt(),
            0xFFFFC107.toInt(),
            0xFFEF5350.toInt(),
            0xFF66BB6A.toInt(),
        )
    }
}
