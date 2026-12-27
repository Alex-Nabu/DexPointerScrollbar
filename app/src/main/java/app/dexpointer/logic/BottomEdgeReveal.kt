package app.dexpointer.logic

/**
 * Arms a bottom-edge taskbar reveal on a DeX display.
 *
 * The trigger fires when the cursor reaches the bottom edge, then stays
 * disarmed until the cursor moves back up. A cooldown keeps it from looping.
 */
class BottomEdgeReveal(
    private val edgePx: Float = EDGE_PX,
    private val rearmPx: Float = REARM_PX,
    private val cooldownMs: Long = COOLDOWN_MS,
) {
    private var armed = true
    private var lastFiredAtMs = NEVER

    fun reset() {
        armed = true
    }

    fun onCursor(y: Float, height: Float, nowMs: Long, enabled: Boolean): Boolean {
        if (!enabled || height <= 1f) return false
        if (y < height - rearmPx) {
            armed = true
            return false
        }
        if (y < height - edgePx) return false
        if (!armed) return false
        if (lastFiredAtMs != NEVER && nowMs - lastFiredAtMs < cooldownMs) return false
        armed = false
        lastFiredAtMs = nowMs
        return true
    }

    companion object {
        const val EDGE_PX = 2f
        const val REARM_PX = 80f
        const val COOLDOWN_MS = 1_500L
        private const val NEVER = Long.MIN_VALUE / 4
    }
}
