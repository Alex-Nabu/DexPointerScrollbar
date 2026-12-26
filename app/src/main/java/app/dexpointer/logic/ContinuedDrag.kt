package app.dexpointer.logic

/**
 * Local state for one click-and-drag made of continued gesture strokes.
 *
 * A continued stroke can report cancellation when the next continuation is
 * dispatched, or when the platform drops that segment. That callback must not
 * end a drag the finger is still holding. The 900 ms click-recovery timeout
 * also must not end it: a drag can stay down for many seconds, including while
 * the finger is still.
 */
class ContinuedDrag {
    var active: Boolean = false
        private set
    var segments: Int = 0
        private set
    var startedAtMs: Long = 0L
        private set
    var lastContinuedAtMs: Long = 0L
        private set
    var currentToken: Int = 0
        private set
    var needsRestart: Boolean = false
        private set

    private var continuationInFlight = false

    fun start(nowMs: Long, token: Int) {
        active = true
        segments = 1
        startedAtMs = nowMs
        lastContinuedAtMs = nowMs
        currentToken = token
        needsRestart = false
        continuationInFlight = false
    }

    fun beginContinuation() {
        continuationInFlight = true
    }

    fun continued(nowMs: Long, token: Int) {
        if (!active) return
        segments += 1
        lastContinuedAtMs = nowMs
        currentToken = token
        needsRestart = false
        continuationInFlight = false
    }

    fun continuationFailed() {
        continuationInFlight = false
        if (active) needsRestart = true
    }

    /**
     * Returns whether this callback should abandon the drag.
     * A held drag is never abandoned here. If the cancelled stroke is the
     * current one, the next move or keepalive restarts the pointer-down.
     */
    fun onStrokeCancelled(token: Int): Boolean {
        if (!active) return false
        if (continuationInFlight) return false
        if (token == currentToken) needsRestart = true
        return false
    }

    fun shouldRecoverAsStuck(nowMs: Long, timeoutMs: Long): Boolean {
        if (active) return false
        return false
    }

    fun heldForMs(nowMs: Long): Long {
        if (!active) return 0L
        return (nowMs - startedAtMs).coerceAtLeast(0L)
    }

    fun end() {
        active = false
        currentToken = 0
        needsRestart = false
        continuationInFlight = false
    }
}
