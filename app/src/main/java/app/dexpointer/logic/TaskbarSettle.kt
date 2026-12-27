package app.dexpointer.logic

/**
 * Decides when a revealed DeX taskbar has finished sliding onto the display.
 *
 * The window can appear while it is still mostly off-screen. On a 1080 px
 * display that looks like `bounds.top = 1078` and `bounds.bottom = 1134`.
 * Clicks wait until the strip is on-screen, or until a short settle delay
 * after it first appears if the bounds never finish moving.
 */
object TaskbarSettle {
    const val POLL_MS = 35L
    const val TIMEOUT_MS = 600L
    const val SETTLE_DELAY_MS = 110L

    fun isSettled(top: Int, bottom: Int, displayHeight: Int): Boolean {
        if (displayHeight <= 0) return false
        return bottom <= displayHeight + 4 && top < displayHeight - 20
    }

    fun readyToClick(settled: Boolean, appearedAtMs: Long?, nowMs: Long): Boolean {
        if (settled) return true
        if (appearedAtMs == null) return false
        return nowMs - appearedAtMs >= SETTLE_DELAY_MS
    }
}
