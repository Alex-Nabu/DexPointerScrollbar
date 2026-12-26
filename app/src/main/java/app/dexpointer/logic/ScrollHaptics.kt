package app.dexpointer.logic

import kotlin.math.abs

data class HapticTick(
    val intensity: Float,
)

/**
 * Turns accumulated scroll distance into discrete haptic ticks.
 * Larger travel produces more ticks; intensity follows the user setting.
 */
class ScrollHapticMapper(
    private val tickDistancePx: Float,
    intensity: Float,
    private val enabled: Boolean,
) {
    private val intensity = intensity.coerceIn(0f, 1f)
    private var remainder = 0f

    fun consume(deltaPx: Float): List<HapticTick> {
        if (!enabled || intensity <= 0f || tickDistancePx <= 0f) {
            remainder = 0f
            return emptyList()
        }
        remainder += abs(deltaPx)
        if (remainder < tickDistancePx) return emptyList()
        val ticks = ArrayList<HapticTick>()
        while (remainder >= tickDistancePx) {
            remainder -= tickDistancePx
            ticks += HapticTick(intensity)
        }
        return ticks
    }

    fun reset() {
        remainder = 0f
    }

    fun pendingDistance(): Float = remainder
}

object ScrollMapping {
    /**
     * Converts a sidebar or two-finger drag into a content scroll delta.
     * Natural scroll keeps content moving with the finger. A mouse-wheel style
     * sidebar treats a downward drag as scrolling the page downward.
     */
    fun contentDelta(fingerDelta: Float, natural: Boolean): Float {
        return if (natural) fingerDelta else -fingerDelta
    }

    fun wheelDelta(sidebarDragDownPositive: Float): Float {
        // Dragging the strip downward is the same direction as rolling a wheel down:
        // the page content moves up so later content comes into view.
        return -sidebarDragDownPositive
    }

    /** Reverses a scroll delta when inverted scroll is on. */
    fun invert(delta: Float, inverted: Boolean): Float {
        return if (inverted) -delta else delta
    }
}
