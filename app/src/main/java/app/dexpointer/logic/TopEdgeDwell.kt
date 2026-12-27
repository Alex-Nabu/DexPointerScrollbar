package app.dexpointer.logic

/**
 * Fires once when the cursor stays still on the very top edge of a DeX display.
 *
 * The timer starts when the cursor parks at the top edge. Any later movement,
 * including a slide along that edge, restarts the wait. After a fire, the
 * trigger stays disarmed until the cursor moves down past [rearmPx]. A cooldown
 * keeps a held top-edge position from repeating.
 */
class TopEdgeDwell(
    private val topPx: Float = TOP_PX,
    private val rearmPx: Float = REARM_PX,
    private val dwellMs: Long = DWELL_MS,
    private val cooldownMs: Long = COOLDOWN_MS,
) {
    private var armed = true
    private var dwelling = false
    private var enteredAtMs = 0L
    private var parkedX = 0f
    private var parkedY = 0f
    private var lastFiredAtMs = NEVER

    fun reset() {
        armed = true
        dwelling = false
        enteredAtMs = 0L
    }

    fun interrupt(nowMs: Long) {
        if (!dwelling) return
        enteredAtMs = nowMs
    }

    fun awaitingDwell(): Boolean = dwelling && armed

    fun remainingMs(nowMs: Long): Long {
        if (!awaitingDwell()) return 0L
        return (dwellMs - (nowMs - enteredAtMs)).coerceAtLeast(0L)
    }

    fun onCursor(x: Float, y: Float, nowMs: Long, enabled: Boolean): Boolean {
        if (!enabled) {
            dwelling = false
            return false
        }
        if (y > rearmPx) {
            armed = true
            dwelling = false
            return false
        }
        if (y > topPx) {
            dwelling = false
            return false
        }
        if (!armed) return false
        if (!dwelling) {
            dwelling = true
            enteredAtMs = nowMs
            parkedX = x
            parkedY = y
            return false
        }
        if (x != parkedX || y != parkedY) {
            enteredAtMs = nowMs
            parkedX = x
            parkedY = y
            return false
        }
        if (nowMs - enteredAtMs < dwellMs) return false
        if (lastFiredAtMs != NEVER && nowMs - lastFiredAtMs < cooldownMs) return false
        armed = false
        dwelling = false
        lastFiredAtMs = nowMs
        return true
    }

    companion object {
        const val TOP_PX = 2f
        const val REARM_PX = 60f
        const val DWELL_MS = 1_000L
        const val COOLDOWN_MS = 2_000L
        private const val NEVER = Long.MIN_VALUE / 4
    }
}
