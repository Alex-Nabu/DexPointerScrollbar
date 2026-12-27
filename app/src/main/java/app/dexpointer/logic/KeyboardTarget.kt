package app.dexpointer.logic

/**
 * Hit test for the on-screen keyboard.
 *
 * Only a visible `TYPE_INPUT_METHOD` window counts. Empty windows are ignored.
 * A window that covers the whole display is not treated as the key area; the
 * visible content bounds are used when they are smaller than the display.
 */
object KeyboardTarget {
    const val TYPE_INPUT_METHOD = 2

    data class Bounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        fun isEmpty(): Boolean = right <= left || bottom <= top

        fun coversDisplay(displayWidth: Float, displayHeight: Float): Boolean {
            if (isEmpty() || displayWidth <= 1f || displayHeight <= 1f) return false
            return (right - left) >= displayWidth - 2f && (bottom - top) >= displayHeight - 2f
        }

        fun contains(x: Float, y: Float): Boolean {
            return x >= left && x < right && y >= top && y < bottom
        }
    }

    fun visibleImeBounds(
        windowType: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        displayWidth: Float,
        displayHeight: Float,
        contentLeft: Int? = null,
        contentTop: Int? = null,
        contentRight: Int? = null,
        contentBottom: Int? = null,
    ): Bounds? {
        if (windowType != TYPE_INPUT_METHOD) return null
        if (displayWidth <= 1f || displayHeight <= 1f) return null
        val window = Bounds(left, top, right, bottom)
        if (window.isEmpty()) return null
        if (bottom <= 0 || top >= displayHeight || right <= 0 || left >= displayWidth) return null
        if (!window.coversDisplay(displayWidth, displayHeight)) return window
        if (contentLeft == null || contentTop == null || contentRight == null || contentBottom == null) {
            return null
        }
        val content = Bounds(contentLeft, contentTop, contentRight, contentBottom)
        if (content.isEmpty() || content.coversDisplay(displayWidth, displayHeight)) return null
        if (content.bottom <= 0 || content.top >= displayHeight || content.right <= 0 || content.left >= displayWidth) {
            return null
        }
        return content
    }

    fun isPointInImeWindow(
        windowType: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        x: Float,
        y: Float,
        displayWidth: Float,
        displayHeight: Float,
        contentLeft: Int? = null,
        contentTop: Int? = null,
        contentRight: Int? = null,
        contentBottom: Int? = null,
    ): Boolean {
        val visible = visibleImeBounds(
            windowType = windowType,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            contentLeft = contentLeft,
            contentTop = contentTop,
            contentRight = contentRight,
            contentBottom = contentBottom,
        ) ?: return false
        return visible.contains(x, y)
    }

    fun dragArmEnabled(imeUnderCursor: Boolean): Boolean = !imeUnderCursor
}
