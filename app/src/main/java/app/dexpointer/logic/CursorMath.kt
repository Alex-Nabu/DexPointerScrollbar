package app.dexpointer.logic

import kotlin.math.hypot

data class CursorPoint(val x: Float, val y: Float)

data class DisplayBounds(val width: Float, val height: Float) {
    init {
        require(width > 0f && height > 0f) { "Display bounds must be positive" }
    }

    fun clamp(point: CursorPoint): CursorPoint = CursorPoint(
        x = point.x.coerceIn(0f, width - 1f),
        y = point.y.coerceIn(0f, height - 1f),
    )

    fun center(): CursorPoint = CursorPoint(width / 2f, height / 2f)
}

object CursorMath {
    /**
     * Applies a relative trackpad delta with speed and a mild acceleration curve.
     * Acceleration grows with finger travel so slow moves stay precise.
     */
    fun move(
        position: CursorPoint,
        dx: Float,
        dy: Float,
        speed: Float,
        acceleration: Float,
        bounds: DisplayBounds,
    ): CursorPoint {
        val travel = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val accel = acceleration.coerceAtLeast(1f)
        val gain = speed.coerceAtLeast(0.1f) * (1f + (accel - 1f) * (travel / (travel + 18f)))
        return bounds.clamp(
            CursorPoint(
                x = position.x + dx * gain,
                y = position.y + dy * gain,
            ),
        )
    }

    fun rescale(
        position: CursorPoint,
        oldBounds: DisplayBounds,
        newBounds: DisplayBounds,
    ): CursorPoint {
        if (oldBounds.width <= 0f || oldBounds.height <= 0f) return newBounds.clamp(position)
        return newBounds.clamp(
            CursorPoint(
                x = position.x / oldBounds.width * newBounds.width,
                y = position.y / oldBounds.height * newBounds.height,
            ),
        )
    }
}
