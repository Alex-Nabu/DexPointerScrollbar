package app.dexpointer.logic

/**
 * Scores an accessibility label for method G. Only a control that can leave
 * immersive mode or restore the caption is a match. Close, minimize, and a
 * plain Immersive entry are ignored so the experiment does not click unrelated
 * nodes.
 */
object WindowBarCaption {
    fun score(text: String?, contentDescription: String?): Int {
        val label = listOfNotNull(text, contentDescription)
            .joinToString(" ")
            .lowercase()
        if (label.isBlank()) return 0
        if (label.contains("close") || label.contains("minimize")) return 0
        return when {
            label.contains("exit immersive") || label.contains("leave immersive") -> 4
            label.contains("restore") -> 3
            label.contains("exit full") || label.contains("show caption") ||
                label.contains("window bar") || label.contains("show title") -> 2
            else -> 0
        }
    }
}
