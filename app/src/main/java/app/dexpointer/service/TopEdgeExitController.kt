package app.dexpointer.service

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Display
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.TopEdgeDwell

/**
 * On a DeX display, a still one-second park at the top edge exits fullscreen
 * by clicking the active app's taskbar icon.
 */
class TopEdgeExitController(
    private val handler: Handler,
    private val taskbarExit: TaskbarExit,
    private val onTriggered: () -> Unit,
) {
    private val dwell = TopEdgeDwell()
    private var pendingCursor = CursorPoint(0f, 0f)
    private var pendingBounds = DisplayBounds(1f, 1f)
    private var pendingDisplayId = Display.DEFAULT_DISPLAY
    private var pendingBlocked = false

    private val dwellCheck = Runnable {
        onCursor(pendingCursor, pendingBounds, pendingDisplayId, pendingBlocked)
    }

    fun reset() {
        handler.removeCallbacks(dwellCheck)
        dwell.reset()
        taskbarExit.reset()
    }

    fun interrupt() {
        dwell.interrupt(SystemClock.uptimeMillis())
        handler.removeCallbacks(dwellCheck)
        if (dwell.awaitingDwell()) {
            handler.postDelayed(dwellCheck, dwell.remainingMs(SystemClock.uptimeMillis()).coerceAtLeast(1L))
        }
    }

    fun cancel() {
        handler.removeCallbacks(dwellCheck)
        dwell.reset()
        taskbarExit.reset()
    }

    fun onCursor(
        cursor: CursorPoint,
        bounds: DisplayBounds,
        displayId: Int,
        blocked: Boolean,
    ) {
        pendingCursor = cursor
        pendingBounds = bounds
        pendingDisplayId = displayId
        pendingBlocked = blocked
        val external = displayId != Display.DEFAULT_DISPLAY
        val now = SystemClock.uptimeMillis()
        val fired = dwell.onCursor(
            x = cursor.x,
            y = cursor.y,
            nowMs = now,
            enabled = external && !blocked,
        )
        if (!external || blocked || cursor.y > TopEdgeDwell.TOP_PX) {
            handler.removeCallbacks(dwellCheck)
        } else if (dwell.awaitingDwell()) {
            handler.removeCallbacks(dwellCheck)
            handler.postDelayed(dwellCheck, dwell.remainingMs(now).coerceAtLeast(1L))
        } else {
            handler.removeCallbacks(dwellCheck)
        }
        if (!fired) return
        Log.i(TaskbarExit.TAG, "top-edge dwell fired on display $displayId at y=${cursor.y}")
        if (taskbarExit.taskbarVisible(displayId, bounds.height)) {
            Log.i(TaskbarExit.TAG, "taskbar already visible; top-edge dwell ignored")
            return
        }
        onTriggered()
        taskbarExit.exitFullscreen(displayId, bounds.width, bounds.height)
    }
}
