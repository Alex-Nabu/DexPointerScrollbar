package app.dexpointer.logic

enum class ScreenEdge {
    TOP,
    BOTTOM,
}

/**
 * Detects a parked cursor on the top or bottom edge of a DeX display.
 *
 * Maximized DeX windows hide the caption until the status bar is shown.
 * AOSP reveals that bar after a mouse hover at y == 0, and reveals a hidden
 * taskbar after a hover at the bottom edge. This tracker only decides when
 * the cursor has stayed on that edge long enough to ask for the same reveal.
 * True immersive windows are left alone by the caller when the caption is
 * already gone for a different reason; the tracker itself only looks at
 * display edges.
 */
class EdgeRevealTracker(
    private val edgePx: Float = EDGE_PX,
    private val dwellMs: Long = DWELL_MS,
) {
    private var armedEdge: ScreenEdge? = null
    private var enteredAtMs: Long = 0L
    private var firedEdge: ScreenEdge? = null

    fun reset() {
        armedEdge = null
        enteredAtMs = 0L
        firedEdge = null
    }

    fun awaitingDwell(): Boolean = armedEdge != null && firedEdge == null

    fun edgeAt(y: Float, height: Float): ScreenEdge? {
        if (height <= 1f) return null
        return when {
            y <= edgePx -> ScreenEdge.TOP
            y >= height - 1f - edgePx -> ScreenEdge.BOTTOM
            else -> null
        }
    }

    /**
     * Returns the edge to reveal once per entry, after the cursor has stayed
     * in the edge band for [dwellMs]. Leaving the band arms the next entry.
     */
    fun onCursor(y: Float, height: Float, nowMs: Long, enabled: Boolean): ScreenEdge? {
        if (!enabled) {
            reset()
            return null
        }
        val edge = edgeAt(y, height)
        if (edge == null) {
            armedEdge = null
            firedEdge = null
            return null
        }
        if (armedEdge != edge) {
            armedEdge = edge
            enteredAtMs = nowMs
            firedEdge = null
            return null
        }
        if (firedEdge == edge) return null
        if (nowMs - enteredAtMs < dwellMs) return null
        firedEdge = edge
        return edge
    }

    companion object {
        const val EDGE_PX = 3f
        const val DWELL_MS = 280L
    }
}
