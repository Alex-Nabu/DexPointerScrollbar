package app.dexpointer.logic

/**
 * Experiment variants for revealing the hidden DeX window bar.
 * The Show window bar button and the top-edge dwell both use the selected method.
 */
enum class WindowBarMethod {
    A,
    B,
    C,
    D,
    E,
    F,
    G,
    ;

    fun pickerLabel(): String = when (this) {
        A -> "A: Slow swipe from top center"
        B -> "B: Hold, then drag"
        C -> "C: Start at y=1, slower drag"
        D -> "D: Slow swipe at cursor x"
        E -> "E: Very slow segmented drag"
        F -> "F: Swipe under 500 ms"
        G -> "G: Accessibility caption action"
    }

    companion object {
        val DEFAULT = A

        fun parse(raw: String?): WindowBarMethod {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == raw } ?: DEFAULT
        }
    }
}
