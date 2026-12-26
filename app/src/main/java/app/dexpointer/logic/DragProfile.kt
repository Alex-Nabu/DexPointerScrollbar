package app.dexpointer.logic

/**
 * Timing for one injected click-and-drag.
 *
 * Firefox on Android runs GeckoView, which treats touch differently from most
 * apps. A very short press followed by an immediate move is easy to lose, and
 * a new pointer-down in the middle of the stroke can open the long-press menu
 * and cancel the drag. Firefox therefore gets a longer still hold, a slower
 * first move, and no mid-stroke re-press. The hold stays below the usual
 * long-press threshold so the context menu does not open.
 */
data class DragProfile(
    val initialHoldMs: Long,
    val firstMoveMs: Long,
    val segmentMs: Long,
    val allowRepress: Boolean,
) {
    companion object {
        const val LONG_PRESS_MENU_MS = 400L

        val STANDARD = DragProfile(
            initialHoldMs = 16L,
            firstMoveMs = 48L,
            segmentMs = 48L,
            allowRepress = true,
        )

        val FIREFOX = DragProfile(
            initialHoldMs = 160L,
            firstMoveMs = 240L,
            segmentMs = 64L,
            allowRepress = false,
        )

        fun forPackage(packageName: String?): DragProfile {
            val name = packageName.orEmpty()
            return if (isFirefox(name)) FIREFOX else STANDARD
        }

        fun isFirefox(packageName: String): Boolean {
            return packageName == "org.mozilla.firefox" ||
                packageName.startsWith("org.mozilla.firefox") ||
                packageName.startsWith("org.mozilla.fenix") ||
                packageName == "org.mozilla.focus" ||
                packageName == "org.mozilla.klar" ||
                packageName.contains("geckoview")
        }
    }
}
