package app.dexpointer.service

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Display
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.EdgeRevealTracker
import app.dexpointer.logic.ScreenEdge
import app.dexpointer.logic.WindowBarMethod

/**
 * Reveals a hidden DeX taskbar when the overlay cursor parks on the bottom edge.
 *
 * When the top-edge setting is on, a cursor parked at y = 0 on an external
 * display runs the same single window-bar swipe as the assignable button.
 * That top path is skipped unless the focused window fills the display.
 */
class EdgeRevealController(
    private val handler: Handler,
    private val injector: MouseHoverInjector,
    private val gestures: GestureDispatcher,
    private val topEdgeEnabled: () -> Boolean,
    private val windowFillsDisplay: (displayId: Int, width: Float, height: Float) -> Boolean,
    private val windowBarMethod: () -> WindowBarMethod,
) {
    private val tracker = EdgeRevealTracker()
    private var hoverEdge: ScreenEdge? = null
    private var hoverDisplayId = Display.INVALID_DISPLAY
    private var hoverPoint = CursorPoint(0f, 0f)
    private var pendingCursor = CursorPoint(0f, 0f)
    private var pendingBounds = DisplayBounds(1f, 1f)
    private var pendingDisplayId = Display.DEFAULT_DISPLAY
    private var pendingDragging = false

    private val dwellCheck = Runnable {
        onCursor(pendingCursor, pendingBounds, pendingDisplayId, pendingDragging)
    }

    private val hoverPulse = object : Runnable {
        override fun run() {
            val edge = hoverEdge ?: return
            if (!injector.hoverMove(hoverDisplayId, hoverPoint.x, hoverPoint.y)) {
                hoverEdge = null
                return
            }
            handler.postDelayed(this, HOVER_PULSE_MS)
        }
    }

    fun reset() {
        handler.removeCallbacks(dwellCheck)
        tracker.reset()
        stopHover()
    }

    fun onCursor(
        cursor: CursorPoint,
        bounds: DisplayBounds,
        displayId: Int,
        dragging: Boolean,
    ) {
        pendingCursor = cursor
        pendingBounds = bounds
        pendingDisplayId = displayId
        pendingDragging = dragging
        val external = displayId != Display.DEFAULT_DISPLAY
        val includeTop = external && !dragging && topEdgeEnabled()
        val edge = tracker.onCursor(
            y = cursor.y,
            height = bounds.height,
            nowMs = SystemClock.uptimeMillis(),
            enabled = external && !dragging,
            includeTop = includeTop,
        )
        val parked = tracker.edgeAt(cursor.y, bounds.height, includeTop)
        if (!external || parked == null || dragging) {
            handler.removeCallbacks(dwellCheck)
            stopHover()
        } else if (tracker.awaitingDwell()) {
            handler.removeCallbacks(dwellCheck)
            handler.postDelayed(dwellCheck, tracker.dwellMsFor(parked))
        } else {
            handler.removeCallbacks(dwellCheck)
        }
        if (edge == null) return
        if (edge == ScreenEdge.TOP) {
            revealTop(cursor, bounds, displayId)
            return
        }
        reveal(cursor, bounds, displayId)
    }

    private fun revealTop(cursor: CursorPoint, bounds: DisplayBounds, displayId: Int) {
        if (!windowFillsDisplay(displayId, bounds.width, bounds.height)) return
        gestures.showWindowBarSwipe(
            displayId,
            bounds.width,
            bounds.height,
            cursor.x,
            windowBarMethod(),
        )
    }

    private fun reveal(cursor: CursorPoint, bounds: DisplayBounds, displayId: Int) {
        val y = bounds.height - 1f
        val x = cursor.x.coerceIn(0f, bounds.width - 1f)
        if (injector.hoverEnter(displayId, x, y) && injector.hoverMove(displayId, x, y)) {
            hoverEdge = ScreenEdge.BOTTOM
            hoverDisplayId = displayId
            hoverPoint = CursorPoint(x, y)
            handler.removeCallbacks(hoverPulse)
            handler.postDelayed(hoverPulse, HOVER_PULSE_MS)
            Log.i(TAG, "Injected mouse hover at the bottom edge on display $displayId")
            return
        }
        gestures.edgeSwipe(
            top = false,
            displayId = displayId,
            width = bounds.width,
            height = bounds.height,
            anchorX = x,
        )
        Log.i(
            TAG,
            "Mouse hover unavailable (${injector.lastFailure}); bottom edge swipe on display $displayId",
        )
    }

    private fun stopHover() {
        if (hoverEdge == null) return
        handler.removeCallbacks(hoverPulse)
        injector.hoverExit(hoverDisplayId, hoverPoint.x, hoverPoint.y)
        hoverEdge = null
    }

    companion object {
        private const val TAG = "DexPointerEdge"
        private const val HOVER_PULSE_MS = 50L
    }
}
