package app.dexpointer.logic

/**
 * Keeps one drag segment in flight and remembers only the latest finger point.
 *
 * Android's gesture injector starts a continued stroke at the previous stroke's
 * scheduled end time. Dispatching every move therefore queues the segments, and
 * the injected pointer falls further behind the finger. This coalescer refuses
 * a new segment while one is in flight, then returns the newest point once.
 */
class DragMoveCoalescer {
    var inFlight: Boolean = false
        private set

    private var sentX = 0f
    private var sentY = 0f
    private var pendingX = 0f
    private var pendingY = 0f
    private var hasPending = false

    fun start(x: Float, y: Float) {
        inFlight = true
        sentX = x
        sentY = y
        pendingX = x
        pendingY = y
        hasPending = false
    }

    /**
     * Records [x], [y]. Returns true when the caller should dispatch that point
     * immediately. While a segment is in flight the point is only stored.
     */
    fun offer(x: Float, y: Float): Boolean {
        pendingX = x
        pendingY = y
        hasPending = x != sentX || y != sentY
        return !inFlight && hasPending
    }

    fun dispatched(x: Float, y: Float) {
        sentX = x
        sentY = y
        inFlight = true
        hasPending = pendingX != sentX || pendingY != sentY
    }

    /** Marks the in-flight segment finished and returns the latest unsent point. */
    fun complete(): Pair<Float, Float>? {
        inFlight = false
        if (!hasPending) return null
        hasPending = false
        if (pendingX == sentX && pendingY == sentY) return null
        return pendingX to pendingY
    }

    fun reset() {
        inFlight = false
        hasPending = false
    }
}
