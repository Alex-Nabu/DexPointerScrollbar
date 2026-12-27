package app.dexpointer.logic

/**
 * Decides when a revealed DeX taskbar has finished sliding onto the display.
 *
 * The window can appear while it is still mostly off-screen. On a 1080 px
 * display that looks like `bounds.top = 1078` and `bounds.bottom = 1134`.
 * After the strip is on-screen, the click waits a short extra delay. If the
 * bounds stay mid-slide, the click waits longer after the window first appears.
 */
object TaskbarSettle {
    const val POLL_MS = 35L
    const val TIMEOUT_MS = 600L
    const val POST_SETTLE_MS = 100L
    const val MID_SLIDE_WAIT_MS = 350L

    fun isSettled(top: Int, bottom: Int, displayHeight: Int): Boolean {
        if (displayHeight <= 0) return false
        return bottom <= displayHeight + 2 && top < displayHeight - 20
    }

    fun readyToClick(
        settled: Boolean,
        appearedAtMs: Long?,
        settledAtMs: Long?,
        nowMs: Long,
    ): Boolean {
        if (appearedAtMs == null) return false
        if (settled) {
            val settledAt = settledAtMs ?: return false
            return nowMs - settledAt >= POST_SETTLE_MS
        }
        return nowMs - appearedAtMs >= MID_SLIDE_WAIT_MS
    }
}
