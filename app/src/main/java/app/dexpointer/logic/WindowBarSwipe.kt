package app.dexpointer.logic

import kotlin.math.round

/**
 * One piece of a window-bar gesture. A hold keeps the same point. Continued
 * strokes set [willContinue] so the next piece can keep the pointer down.
 */
data class WindowBarStroke(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long,
    val willContinue: Boolean,
)

/**
 * Geometry for the window-bar experiment. Method A matches the adb swipe that
 * revealed the bar on a 1920x1080 display: from y = 0 down to y = 600 over 600 ms.
 */
object WindowBarSwipe {
    const val DURATION_MS = 600L
    const val TOP_DWELL_MS = 500L
    const val HOLD_MS = 400L
    const val SLOW_DURATION_MS = 1_000L
    const val SEGMENTED_DURATION_MS = 1_500L
    const val SEGMENT_MS = 16L
    const val AOSP_SWIPE_MS = 320L
    /** Longer than the longest experiment stroke and the 900 ms dispatch timeout. */
    const val CALLBACK_TIMEOUT_MS = 3_000L
    private const val REFERENCE_HEIGHT = 1080f
    private const val REFERENCE_END_Y = 600f
    private const val REFERENCE_SLOW_END_Y = 700f
    private const val REFERENCE_AOSP_END_Y = 160f

    fun startX(displayWidth: Float): Float = displayWidth / 2f

    fun endY(displayHeight: Float): Float = scaledY(displayHeight, REFERENCE_END_Y)

    fun slowEndY(displayHeight: Float): Float = scaledY(displayHeight, REFERENCE_SLOW_END_Y)

    fun aospEndY(displayHeight: Float): Float = scaledY(displayHeight, REFERENCE_AOSP_END_Y)

    fun strokes(
        method: WindowBarMethod,
        displayWidth: Float,
        displayHeight: Float,
        cursorX: Float,
    ): List<WindowBarStroke> {
        if (displayWidth < 16f || displayHeight < 16f) return emptyList()
        val centerX = startX(displayWidth)
        val cursorStartX = cursorX.coerceIn(0f, displayWidth - 1f)
        return when (method) {
            WindowBarMethod.A -> listOf(swipe(centerX, 0f, endY(displayHeight), DURATION_MS))
            WindowBarMethod.B -> holdThenDrag(centerX, endY(displayHeight))
            WindowBarMethod.C -> listOf(swipe(centerX, 1f, slowEndY(displayHeight), SLOW_DURATION_MS))
            WindowBarMethod.D -> listOf(swipe(cursorStartX, 0f, endY(displayHeight), DURATION_MS))
            WindowBarMethod.E -> segmentedDrag(centerX, endY(displayHeight))
            WindowBarMethod.F -> listOf(swipe(centerX, 0f, aospEndY(displayHeight), AOSP_SWIPE_MS))
            WindowBarMethod.G -> emptyList()
        }
    }

    fun durationMs(strokes: List<WindowBarStroke>): Long = strokes.sumOf { it.durationMs }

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

    private fun scaledY(displayHeight: Float, referenceY: Float): Float {
        if (displayHeight <= 1f) return 0f
        return round(referenceY * displayHeight / REFERENCE_HEIGHT)
            .coerceIn(1f, displayHeight - 1f)
    }

    private fun swipe(x: Float, startY: Float, endY: Float, durationMs: Long): WindowBarStroke {
        return WindowBarStroke(x, startY, x, endY, durationMs, willContinue = false)
    }

    private fun holdThenDrag(x: Float, endY: Float): List<WindowBarStroke> {
        return listOf(
            WindowBarStroke(x, 0f, x, 0f, HOLD_MS, willContinue = true),
            WindowBarStroke(x, 0f, x, endY, DURATION_MS, willContinue = false),
        )
    }

    private fun segmentedDrag(x: Float, endY: Float): List<WindowBarStroke> {
        val steps = (SEGMENTED_DURATION_MS / SEGMENT_MS).toInt().coerceAtLeast(1)
        return List(steps) { index ->
            val startY = endY * index / steps
            val nextY = endY * (index + 1) / steps
            val duration = if (index == steps - 1) {
                SEGMENTED_DURATION_MS - SEGMENT_MS * (steps - 1)
            } else {
                SEGMENT_MS
            }
            WindowBarStroke(
                startX = x,
                startY = if (index == 0) 0f else startY,
                endX = x,
                endY = nextY,
                durationMs = duration,
                willContinue = index != steps - 1,
            )
        }
    }
}
