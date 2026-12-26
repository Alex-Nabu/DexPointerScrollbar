package app.dexpointer.logic

enum class ScreenEdge {
    BOTTOM,
}

/**
 * Detects a parked cursor on the bottom edge of a DeX display.
 *
 * A hidden DeX taskbar comes back when the pointer hovers at the bottom edge.
 * The top edge is not tracked: an automatic caption reveal never worked here
 * and the touch fallback moved the window.
 */
class EdgeRevealTracker(
    private val edgePx: Float = EDGE_PX,
    private val dwellMs: Long = DWELL_MS,
) {
    private var armed = false
    private var enteredAtMs: Long = 0L
    private var fired = false

    fun reset() {
        armed = false
        enteredAtMs = 0L
        fired = false
    }

    fun awaitingDwell(): Boolean = armed && !fired

    fun edgeAt(y: Float, height: Float): ScreenEdge? {
        if (height <= 1f) return null
        return if (y >= height - 1f - edgePx) ScreenEdge.BOTTOM else null
    }

    /**
     * Returns the bottom edge once per entry, after the cursor has stayed in
     * the edge band for [dwellMs]. Leaving the band arms the next entry.
     */
    fun onCursor(y: Float, height: Float, nowMs: Long, enabled: Boolean): ScreenEdge? {
        if (!enabled) {
            reset()
            return null
        }
        val edge = edgeAt(y, height)
        if (edge == null) {
            armed = false
            fired = false
            return null
        }
        if (!armed) {
            armed = true
            enteredAtMs = nowMs
            fired = false
            return null
        }
        if (fired) return null
        if (nowMs - enteredAtMs < dwellMs) return null
        fired = true
        return edge
    }

    companion object {
        const val EDGE_PX = 3f
        const val DWELL_MS = 280L
    }
}
