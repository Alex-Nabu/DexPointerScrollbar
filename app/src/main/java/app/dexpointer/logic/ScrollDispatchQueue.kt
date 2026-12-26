package app.dexpointer.logic

/**
 * Holds scroll travel while one injected scroll gesture is still running,
 * so a continuous wheel drag is not dropped between strokes.
 */
class ScrollDispatchQueue {
    private var busy = false
    private var pendingX = 0f
    private var pendingY = 0f

    fun offer(dx: Float, dy: Float): Pair<Float, Float>? {
        pendingX += dx
        pendingY += dy
        return takeIfReady()
    }

    fun complete(): Pair<Float, Float>? {
        busy = false
        return takeIfReady()
    }

    fun release(dx: Float, dy: Float): Pair<Float, Float>? {
        busy = false
        pendingX += dx
        pendingY += dy
        return takeIfReady()
    }

    fun reset() {
        busy = false
        pendingX = 0f
        pendingY = 0f
    }

    private fun takeIfReady(): Pair<Float, Float>? {
        if (busy) return null
        if (kotlin.math.hypot(pendingX.toDouble(), pendingY.toDouble()) < 1.0) {
            pendingX = 0f
            pendingY = 0f
            return null
        }
        val next = pendingX to pendingY
        pendingX = 0f
        pendingY = 0f
        busy = true
        return next
    }
}
