package app.dexpointer.logic

/**
 * Fullscreen top-edge exit clicks the active taskbar icon once.
 * A taskbar that is already visible is left alone.
 */
object TopEdgeExitPolicy {
    fun clickCount(taskbarAlreadyVisible: Boolean): Int {
        return if (taskbarAlreadyVisible) 0 else 1
    }
}
