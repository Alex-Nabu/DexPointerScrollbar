package app.dexpointer.logic

/**
 * On-screen keyboard hits for a slightly long key press.
 *
 * A drag injects ACTION_DOWN, MOVE, and UP. KeyboardView can treat that move
 * as a swipe and send the key, then send it again on UP. A press that starts
 * on the keyboard stays a single tap at the original key.
 */
object KeyboardTarget {
    const val TYPE_INPUT_METHOD = 2

    fun isKeyboardWindow(windowType: Int, packageName: String?): Boolean {
        if (windowType == TYPE_INPUT_METHOD) return true
        val pkg = packageName.orEmpty()
        return pkg.contains("inputmethod", ignoreCase = true) ||
            pkg.contains("honeyboard", ignoreCase = true)
    }

    fun contains(
        windowType: Int,
        packageName: String?,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        x: Float,
        y: Float,
    ): Boolean {
        if (!isKeyboardWindow(windowType, packageName)) return false
        if (right <= left || bottom <= top) return false
        return x >= left && x < right && y >= top && y < bottom
    }

    fun suppressDrag(keyboardUnderCursor: Boolean): Boolean = keyboardUnderCursor
}
