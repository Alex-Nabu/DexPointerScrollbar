package app.dexpointer.logic

object ScrollSpeed {
    fun apply(delta: Float, speed: Float): Float = delta * speed.coerceIn(MIN, MAX)

    /**
     * Haptic ticks follow finger travel, not the scaled scroll distance,
     * so a faster wheel does not buzz on every pixel.
     */
    fun hapticDistance(fingerDelta: Float): Float = fingerDelta

    const val MIN = 0.35f
    const val MAX = 3.0f
    const val DEFAULT = 1.0f
}
