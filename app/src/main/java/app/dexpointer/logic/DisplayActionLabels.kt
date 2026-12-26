package app.dexpointer.logic

enum class DisplayAction {
    BACK,
    HOME,
    RECENTS,
    CLOSE,
    ALL_APPS,
}

/**
 * Matches DeX taskbar and system labels for the trackpad buttons.
 * Application content is ignored unless the node sits in the system bar band.
 */
object DisplayActionLabels {
    fun matches(action: DisplayAction, text: String?, contentDescription: String?, viewId: String?): Boolean {
        val haystack = listOfNotNull(text, contentDescription, viewId)
            .joinToString(" ")
            .lowercase()
        if (haystack.isBlank()) return false
        return phrases(action).any { phrase -> haystack.contains(phrase) }
    }

    fun inSystemBand(action: DisplayAction, top: Int, bottom: Int, displayHeight: Int): Boolean {
        if (displayHeight <= 0) return false
        val band = (displayHeight * 0.16f).toInt().coerceAtLeast(48)
        return when (action) {
            DisplayAction.CLOSE -> top <= band
            else -> bottom >= displayHeight - band
        }
    }

    private fun phrases(action: DisplayAction): List<String> = when (action) {
        DisplayAction.BACK -> listOf("navigate up", "go back", "뒤로가기", "뒤로", "back")
        DisplayAction.HOME -> listOf("home", "홈")
        DisplayAction.RECENTS -> listOf("recent apps", "view recent apps", "recents", "overview", "최근 앱", "최근")
        DisplayAction.CLOSE -> listOf("close window", "close app", "close", "닫기", "close_window")
        DisplayAction.ALL_APPS -> listOf("all apps", "app drawer", "apps", "앱스", "앱")
    }
}
