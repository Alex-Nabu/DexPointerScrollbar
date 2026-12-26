package app.dexpointer.logic

enum class ScreenEdge {
    TOP,
    BOTTOM,
}

/**
 * Detects a parked cursor on the bottom edge of a DeX display, and optionally
 * on the top edge.
 *
 * The bottom edge asks for the taskbar. The top edge can ask for the window
 * bar, but only when the caller enables that path. Top dwell is longer so a
 * pass across the edge does not fire it.
 */
class EdgeRevealTracker(
    private val edgePx: Float = EDGE_PX,
    private val dwellMs: Long = DWELL_MS,
    private val topDwellMs: Long = WindowBarSwipe.TOP_DWELL_MS,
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

    fun dwellMsFor(edge: ScreenEdge): Long {
        return if (edge == ScreenEdge.TOP) topDwellMs else dwellMs
    }

    fun edgeAt(y: Float, height: Float, includeTop: Boolean = false): ScreenEdge? {
        if (height <= 1f) return null
        return when {
            includeTop && y <= 0f -> ScreenEdge.TOP
            y >= height - 1f - edgePx -> ScreenEdge.BOTTOM
            else -> null
        }
    }

    /**
     * Returns the edge once per entry, after the cursor has stayed in the edge
     * band for that edge's dwell. Leaving the band arms the next entry.
     */
    fun onCursor(
        y: Float,
        height: Float,
        nowMs: Long,
        enabled: Boolean,
        includeTop: Boolean = false,
    ): ScreenEdge? {
        if (!enabled) {
            reset()
            return null
        }
        val edge = edgeAt(y, height, includeTop)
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
        if (nowMs - enteredAtMs < dwellMsFor(edge)) return null
        firedEdge = edge
        return edge
    }

    companion object {
        const val EDGE_PX = 3f
        const val DWELL_MS = 280L
    }
}
