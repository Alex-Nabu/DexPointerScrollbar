package app.dexpointer.logic

enum class CursorHint {
    ARROW,
    HAND,
    TEXT,
    RESIZE_EW,
    RESIZE_NS,
    RESIZE_NWSE,
    RESIZE_NESW,
}

data class WindowFrame(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val focused: Boolean = false,
)

/**
 * Picks the overlay cursor for the point under the pointer.
 *
 * A freeform window edge wins over content, because that is where DeX shows a
 * resize cursor. Editable text gets an I-beam. Clickable content gets a hand.
 */
object CursorHints {
    const val EDGE_PX = 10f
    const val FREEFORM_INSET_PX = 18f

    fun choose(resize: CursorHint?, text: Boolean, clickable: Boolean): CursorHint {
        if (resize != null) return resize
        if (text) return CursorHint.TEXT
        if (clickable) return CursorHint.HAND
        return CursorHint.ARROW
    }

    fun isText(editable: Boolean, className: String?, roleDescription: String?): Boolean {
        if (TextInputFocus.isTextInput(editable, className)) return true
        val role = roleDescription.orEmpty()
        return role.contains("text field", ignoreCase = true) ||
            role.contains("edit", ignoreCase = true)
    }

    fun isFreeform(frame: WindowFrame, displayWidth: Float, displayHeight: Float): Boolean {
        if (displayWidth <= 1f || displayHeight <= 1f) return false
        return frame.left > FREEFORM_INSET_PX ||
            frame.top > FREEFORM_INSET_PX ||
            frame.right < displayWidth - FREEFORM_INSET_PX ||
            frame.bottom < displayHeight - FREEFORM_INSET_PX
    }

    fun resizeAt(
        x: Float,
        y: Float,
        frames: List<WindowFrame>,
        displayWidth: Float,
        displayHeight: Float,
        edgePx: Float = EDGE_PX,
    ): CursorHint? {
        val ordered = frames.sortedByDescending { it.focused }
        for (frame in ordered) {
            if (!isFreeform(frame, displayWidth, displayHeight)) continue
            val hint = hintFor(x, y, frame, edgePx) ?: continue
            return hint
        }
        return null
    }

    private fun hintFor(x: Float, y: Float, frame: WindowFrame, edgePx: Float): CursorHint? {
        if (x < frame.left - edgePx || x > frame.right + edgePx) return null
        if (y < frame.top - edgePx || y > frame.bottom + edgePx) return null
        val nearLeft = kotlin.math.abs(x - frame.left) <= edgePx
        val nearRight = kotlin.math.abs(x - frame.right) <= edgePx
        val nearTop = kotlin.math.abs(y - frame.top) <= edgePx
        val nearBottom = kotlin.math.abs(y - frame.bottom) <= edgePx
        if (!nearLeft && !nearRight && !nearTop && !nearBottom) return null
        val insideX = x >= frame.left - edgePx && x <= frame.right + edgePx
        val insideY = y >= frame.top - edgePx && y <= frame.bottom + edgePx
        if (!insideX || !insideY) return null
        return when {
            nearLeft && nearTop -> CursorHint.RESIZE_NWSE
            nearRight && nearBottom -> CursorHint.RESIZE_NWSE
            nearRight && nearTop -> CursorHint.RESIZE_NESW
            nearLeft && nearBottom -> CursorHint.RESIZE_NESW
            nearLeft || nearRight -> CursorHint.RESIZE_EW
            else -> CursorHint.RESIZE_NS
        }
    }
}
