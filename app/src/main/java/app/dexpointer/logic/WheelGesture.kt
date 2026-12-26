package app.dexpointer.logic

import kotlin.math.abs

enum class WheelPhase {
    IDLE,
    HOLDING,
    SCROLLING,
    CURSOR,
}

data class WheelMove(
    val phase: WheelPhase,
    val scrollDy: Float = 0f,
    val cursorDx: Float = 0f,
    val cursorDy: Float = 0f,
)

/**
 * Phone-side scroll wheel. A finger that lands on the wheel can pause, then
 * slide up or down and keep scrolling in either direction. A tap does nothing.
 * A clearly sideways drag that never started scrolling moves the cursor.
 */
class WheelGesture(
    private val scrollSlopPx: Float,
    private val cursorSlopPx: Float,
) {
    var phase: WheelPhase = WheelPhase.IDLE
        private set

    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f

    fun onDown(x: Float, y: Float) {
        phase = WheelPhase.HOLDING
        startX = x
        startY = y
        lastX = x
        lastY = y
    }

    fun onMove(x: Float, y: Float): WheelMove {
        if (phase == WheelPhase.IDLE) return WheelMove(WheelPhase.IDLE)
        val dx = x - lastX
        val dy = y - lastY
        val fromStartX = x - startX
        val fromStartY = y - startY
        lastX = x
        lastY = y
        when (phase) {
            WheelPhase.HOLDING -> {
                val vertical = abs(fromStartY)
                val horizontal = abs(fromStartX)
                if (vertical >= scrollSlopPx && vertical >= horizontal * 0.55f) {
                    phase = WheelPhase.SCROLLING
                    return WheelMove(phase, scrollDy = fromStartY)
                }
                if (horizontal >= cursorSlopPx && horizontal > vertical * 1.35f) {
                    phase = WheelPhase.CURSOR
                    return WheelMove(phase, cursorDx = fromStartX, cursorDy = fromStartY)
                }
                return WheelMove(phase)
            }
            WheelPhase.SCROLLING -> return WheelMove(phase, scrollDy = dy)
            WheelPhase.CURSOR -> return WheelMove(phase, cursorDx = dx, cursorDy = dy)
            WheelPhase.IDLE -> return WheelMove(phase)
        }
    }

    fun onUp(): WheelPhase {
        val ended = phase
        phase = WheelPhase.IDLE
        return ended
    }

    fun onCancel(): WheelPhase = onUp()
}
