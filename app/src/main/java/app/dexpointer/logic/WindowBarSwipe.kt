package app.dexpointer.logic

import kotlin.math.round

/**
 * Geometry for the single top-edge swipe that reliably revealed the DeX
 * window bar on a 1920x1080 display: from y = 0 down to y = 600 over 600 ms.
 */
object WindowBarSwipe {
    const val DURATION_MS = 600L
    const val TOP_DWELL_MS = 500L
    /** Longer than the 900 ms dispatch timeout, with room for a late callback. */
    const val CALLBACK_TIMEOUT_MS = 1_800L
    private const val REFERENCE_HEIGHT = 1080f
    private const val REFERENCE_END_Y = 600f

    fun startX(displayWidth: Float): Float = displayWidth / 2f

    fun endY(displayHeight: Float): Float {
        if (displayHeight <= 1f) return 0f
        return round(REFERENCE_END_Y * displayHeight / REFERENCE_HEIGHT)
            .coerceIn(1f, displayHeight - 1f)
    }

    fun windowFillsDisplay(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        displayWidth: Float,
        displayHeight: Float,
    ): Boolean {
        if (displayWidth <= 1f || displayHeight <= 1f) return false
        val width = right - left
        val height = bottom - top
        if (width < displayWidth * 0.92f || height < displayHeight * 0.82f) return false
        return left <= displayWidth * 0.08f && top <= displayHeight * 0.12f
    }
}
