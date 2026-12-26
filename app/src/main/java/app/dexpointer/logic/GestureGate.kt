package app.dexpointer.logic

/**
 * Tracks one in-flight injected gesture.
 *
 * A callback from an older gesture must not clear a newer one. A gesture that
 * never reports completion is treated as stuck after [timeoutMs] so later
 * clicks are not blocked by local state.
 */
class GestureGate {
    private var generation = 0
    private var active = 0
    private var startedAtMs = 0L

    fun begin(nowMs: Long): Int {
        generation += 1
        active = generation
        startedAtMs = nowMs
        return active
    }

    fun finish(token: Int): Boolean {
        if (token != active) return false
        active = 0
        startedAtMs = 0L
        return true
    }

    fun isStuck(nowMs: Long, timeoutMs: Long): Boolean {
        return active != 0 && nowMs - startedAtMs >= timeoutMs
    }

    fun reset() {
        active = 0
        startedAtMs = 0L
    }

    fun inFlight(): Boolean = active != 0

    fun activeToken(): Int = active
}
