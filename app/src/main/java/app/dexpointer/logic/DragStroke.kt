package app.dexpointer.logic

/**
 * Pixel points for one continued drag stroke.
 *
 * Android's gesture injector rounds every path point with [Math.round] and
 * cancels a continuation whose start does not exactly match the previous
 * stroke's rounded end. Snapping here keeps a reverse segment attached to the
 * same pixel the last segment finished on.
 */
object DragStroke {
    fun snap(value: Float): Float = Math.round(value).toFloat()

    fun point(x: Float, y: Float): Pair<Float, Float> = snap(x) to snap(y)

    /**
     * The point to dispatch when a continued segment finishes.
     * A missing or same-pixel move becomes a stationary hold at [fromX], [fromY]
     * so a turnaround pause still continues the held stroke.
     */
    fun nextPoint(
        fromX: Float,
        fromY: Float,
        pendingX: Float?,
        pendingY: Float?,
    ): Pair<Float, Float> {
        val startX = snap(fromX)
        val startY = snap(fromY)
        if (pendingX == null || pendingY == null) return startX to startY
        val endX = snap(pendingX)
        val endY = snap(pendingY)
        if (endX == startX && endY == startY) return startX to startY
        return endX to endY
    }
}
