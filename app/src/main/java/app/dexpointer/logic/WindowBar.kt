package app.dexpointer.logic

/**
 * Labels and ids for a DeX caption control that can show the window bar.
 *
 * Hovering the top edge is what reveals a maximized caption. A normal app
 * cannot inject that mouse hover. The reliable public fallback is to click
 * the caption's Maximize or Restore control, which toggles the window and
 * leaves the caption visible, or to open the caption menu when that control
 * is in the accessibility tree.
 */
object WindowBar {
    fun isRestore(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, RESTORE)
    }

    fun isMaximize(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, MAXIMIZE)
    }

    fun isCaptionMenu(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, MENU)
    }

    fun isCaptionChrome(text: String?, description: String?, viewId: String?): Boolean {
        return isRestore(text, description, viewId) ||
            isMaximize(text, description, viewId) ||
            isCaptionMenu(text, description, viewId) ||
            matches(text, description, viewId, CAPTION)
    }

    fun windowLooksMaximized(
        windowWidth: Float,
        windowHeight: Float,
        displayWidth: Float,
        displayHeight: Float,
    ): Boolean {
        if (displayWidth <= 1f || displayHeight <= 1f) return false
        return windowWidth >= displayWidth * 0.92f && windowHeight >= displayHeight * 0.82f
    }

    private fun matches(
        text: String?,
        description: String?,
        viewId: String?,
        phrases: List<String>,
    ): Boolean {
        val haystack = listOfNotNull(text, description, viewId).joinToString(" ").lowercase()
        if (haystack.isBlank()) return false
        return phrases.any { haystack.contains(it) }
    }

    private val RESTORE = listOf(
        "restore down",
        "restore window",
        "restore",
        "unmaximize",
        "exit full screen",
        "exit fullscreen",
        "이전 크기로",
    )

    private val MAXIMIZE = listOf(
        "maximize window",
        "maximize",
        "maximise",
        "최대화",
        "maximize_window",
    )

    private val MENU = listOf(
        "window menu",
        "window options",
        "more options",
        "caption menu",
        "창 메뉴",
    )

    private val CAPTION = listOf(
        "decor_caption",
        "caption_bar",
        "caption",
        "app_header",
    )
}
