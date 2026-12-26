package app.dexpointer.logic

import kotlin.math.hypot

/**
 * Smooths the drawn cursor toward the latest trackpad target.
 * A short prediction leads the finger while samples are still arriving,
 * then the drawn point settles on the target once movement stops.
 */
class CursorMotion(
    private val follow: Float = 0.42f,
    private val predictMs: Float = 12f,
    private val settlePx: Float = 0.6f,
) {
    private var target = CursorPoint(0f, 0f)
    private var drawn = CursorPoint(0f, 0f)
    private var velocityX = 0f
    private var velocityY = 0f
    private var lastTargetMs = 0L
    private var primed = false

    fun snap(point: CursorPoint, nowMs: Long) {
        target = point
        drawn = point
        velocityX = 0f
        velocityY = 0f
        lastTargetMs = nowMs
        primed = true
    }

    fun setTarget(point: CursorPoint, nowMs: Long) {
        if (!primed) {
            snap(point, nowMs)
            return
        }
        val dt = (nowMs - lastTargetMs).coerceAtLeast(1L).toFloat()
        val jump = hypot((point.x - target.x).toDouble(), (point.y - target.y).toDouble()).toFloat()
        if (jump > 180f) {
            snap(point, nowMs)
            return
        }
        velocityX = (point.x - target.x) / dt
        velocityY = (point.y - target.y) / dt
        target = point
        lastTargetMs = nowMs
    }

    fun sample(nowMs: Long, bounds: DisplayBounds): CursorPoint {
        if (!primed) return bounds.clamp(target)
        val age = (nowMs - lastTargetMs).coerceAtLeast(0L).toFloat()
        val lead = if (age <= 32f) predictMs else 0f
        val goal = bounds.clamp(
            CursorPoint(
                x = target.x + velocityX * lead,
                y = target.y + velocityY * lead,
            ),
        )
        val next = CursorPoint(
            x = drawn.x + (goal.x - drawn.x) * follow,
            y = drawn.y + (goal.y - drawn.y) * follow,
        )
        drawn = if (hypot((goal.x - next.x).toDouble(), (goal.y - next.y).toDouble()) <= settlePx) {
            goal
        } else {
            next
        }
        if (age > 48f) {
            velocityX = 0f
            velocityY = 0f
        }
        return drawn
    }

    fun drawnPoint(): CursorPoint = drawn

    fun settled(bounds: DisplayBounds): Boolean {
        val goal = bounds.clamp(target)
        return hypot((goal.x - drawn.x).toDouble(), (goal.y - drawn.y).toDouble()) <= settlePx
    }
}
