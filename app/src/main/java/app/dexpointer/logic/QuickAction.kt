package app.dexpointer.logic

/**
 * Actions a trackpad button slot can run.
 *
 * Defaults, left to right: Close app, Home, Back, Recents.
 */
enum class QuickAction {
    CLOSE,
    HOME,
    BACK,
    RECENTS,
    ZOOM_IN,
    ZOOM_OUT,
    NOTIFICATIONS,
    SCREENSHOT,
    SCROLL_TOP,
    MIDDLE_CLICK,
    COPY,
    PASTE,
    SELECT_ALL,
    LOCK_SCREEN,
    TOGGLE_PHONE_KEYBOARD,
    CMD_LEFT,
    CMD_DOWN,
    ;

    fun shortLabel(): String = when (this) {
        CLOSE -> "Close"
        HOME -> "Home"
        BACK -> "Back"
        RECENTS -> "Recents"
        ZOOM_IN -> "Zoom +"
        ZOOM_OUT -> "Zoom −"
        NOTIFICATIONS -> "Notify"
        SCREENSHOT -> "Shot"
        SCROLL_TOP -> "Top"
        MIDDLE_CLICK -> "Middle"
        COPY -> "Copy"
        PASTE -> "Paste"
        SELECT_ALL -> "All"
        LOCK_SCREEN -> "Lock"
        TOGGLE_PHONE_KEYBOARD -> "Keys"
        CMD_LEFT -> "Cmd←"
        CMD_DOWN -> "Cmd↓"
    }

    companion object {
        val DEFAULT_SLOTS: List<QuickAction> = listOf(CLOSE, HOME, BACK, RECENTS)

        const val REMOVED_SHOW_WINDOW_BAR = "SHOW_WINDOW_BAR"

        /**
         * Saved slots may still name the removed fullscreen-exit action.
         * Those slots return to that position's default action.
         */
        fun parse(raw: String?, fallback: QuickAction): QuickAction {
            if (raw.isNullOrBlank()) return fallback
            if (raw == REMOVED_SHOW_WINDOW_BAR) return fallback
            return entries.firstOrNull { it.name == raw } ?: fallback
        }
    }
}
