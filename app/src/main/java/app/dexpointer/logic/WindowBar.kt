package app.dexpointer.logic

/**
 * Labels and ids for DeX and desktop-mode caption controls.
 *
 * One UI 8 DeX hides the caption in immersive fullscreen. A real mouse reveals
 * it by hovering the top edge. This app cannot inject that hover, so the exit
 * path looks for caption nodes first and only then asks the display to show
 * transient bars.
 */
object WindowBar {
    fun isExitFullscreen(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, EXIT_FULLSCREEN)
    }

    fun isRestore(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, RESTORE)
    }

    fun isMaximize(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, MAXIMIZE)
    }

    fun isMaximizeButton(text: String?, description: String?, viewId: String?): Boolean {
        val id = viewId.orEmpty().lowercase()
        if (id.contains("maximize_menu") && !id.contains("size_toggle")) return false
        return id.contains("maximize_window") ||
            id.contains("maximize_menu_size_toggle") ||
            isMaximize(text, description, viewId) ||
            isRestore(text, description, viewId)
    }

    fun isCaptionMenu(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, MENU)
    }

    fun isCaptionChrome(text: String?, description: String?, viewId: String?): Boolean {
        return isExitFullscreen(text, description, viewId) ||
            isRestore(text, description, viewId) ||
            isMaximize(text, description, viewId) ||
            isCaptionMenu(text, description, viewId) ||
            matches(text, description, viewId, CAPTION)
    }

    fun isClose(text: String?, description: String?, viewId: String?): Boolean {
        return matches(text, description, viewId, CLOSE)
    }

    /**
     * Higher is a better control for leaving fullscreen or showing the caption.
     * Close is never chosen. A bare Maximize label is useful only while the
     * window already fills the display, because that button is then Restore.
     */
    fun exitPriority(
        text: String?,
        description: String?,
        viewId: String?,
        windowFillsDisplay: Boolean,
    ): Int {
        if (isClose(text, description, viewId)) return 0
        if (isExitFullscreen(text, description, viewId)) return 50
        if (isRestore(text, description, viewId)) return 40
        if (windowFillsDisplay && isMaximizeButton(text, description, viewId)) return 30
        if (isCaptionMenu(text, description, viewId)) return 20
        return 0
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

    /**
     * True when the window covers the display closely enough to treat it as
     * maximized or immersive. The taskbar or a hidden caption can leave a
     * strip, so the window does not have to match the display exactly.
     */
    fun windowFillsDisplay(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        displayWidth: Float,
        displayHeight: Float,
    ): Boolean {
        if (displayWidth <= 1f || displayHeight <= 1f) return false
        val width = right - left
        val height = bottom - top
        if (!windowLooksMaximized(width, height, displayWidth, displayHeight)) return false
        return left <= displayWidth * 0.08f && top <= displayHeight * 0.12f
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

    private val EXIT_FULLSCREEN = listOf(
        "exit full screen",
        "exit fullscreen",
        "exit immersive",
        "leave immersive",
        "leave full screen",
        "leave fullscreen",
        "전체 화면 종료",
        "전체화면 종료",
        "몰입형 종료",
    )

    private val RESTORE = listOf(
        "restore down",
        "restore window",
        "restore",
        "unmaximize",
        "이전 크기로",
        "복원",
        "maximize_menu_size_toggle",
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
        "maximize menu",
        "창 메뉴",
        "maximize_menu",
    )

    private val CAPTION = listOf(
        "decor_caption",
        "caption_bar",
        "caption",
        "app_header",
        "minimize_window",
    )

    private val CLOSE = listOf(
        "close window",
        "close app",
        "close_window",
        "닫기",
    )
}
