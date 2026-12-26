package app.dexpointer.service

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Display
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.EdgeRevealTracker
import app.dexpointer.logic.ScreenEdge

/**
 * Reveals the auto-hidden caption on a maximized DeX window, and a hidden
 * taskbar, when the overlay cursor parks on the top or bottom edge.
 *
 * The caption on a maximized window follows status-bar visibility. AOSP shows
 * that bar after a SOURCE_MOUSE hover at y == 0. This controller first tries
 * to inject that hover. If injection is blocked, it sends a short
 * display-targeted edge swipe, which is the public touch equivalent of the
 * same transient-bar request. The overlay itself stays not touchable so it
 * does not cover those edge zones.
 */
class EdgeRevealController(
    private val handler: Handler,
    private val injector: MouseHoverInjector,
    private val gestures: GestureDispatcher,
    private val expandCaption: (Int) -> Boolean = { false },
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
            val y = if (edge == ScreenEdge.TOP) 0f else hoverPoint.y
            if (!injector.hoverMove(hoverDisplayId, hoverPoint.x, y)) {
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
        val edge = tracker.onCursor(
            y = cursor.y,
            height = bounds.height,
            nowMs = SystemClock.uptimeMillis(),
            enabled = external && !dragging,
        )
        val parked = tracker.edgeAt(cursor.y, bounds.height)
        if (!external || parked == null || dragging) {
            handler.removeCallbacks(dwellCheck)
            stopHover()
        } else if (tracker.awaitingDwell()) {
            handler.removeCallbacks(dwellCheck)
            handler.postDelayed(dwellCheck, EdgeRevealTracker.DWELL_MS)
        } else {
            handler.removeCallbacks(dwellCheck)
        }
        if (edge == null) return
        reveal(edge, cursor, bounds, displayId)
    }

    private fun reveal(edge: ScreenEdge, cursor: CursorPoint, bounds: DisplayBounds, displayId: Int) {
        val y = if (edge == ScreenEdge.TOP) 0f else bounds.height - 1f
        val x = cursor.x.coerceIn(0f, bounds.width - 1f)
        if (injector.hoverEnter(displayId, x, y) && injector.hoverMove(displayId, x, y)) {
            hoverEdge = edge
            hoverDisplayId = displayId
            hoverPoint = CursorPoint(x, y)
            handler.removeCallbacks(hoverPulse)
            handler.postDelayed(hoverPulse, HOVER_PULSE_MS)
            Log.i(TAG, "Injected mouse hover at $edge on display $displayId")
            return
        }
        if (expandCaption(displayId)) {
            Log.i(TAG, "Expanded a caption node at $edge on display $displayId")
            return
        }
        gestures.slowEdgeDrag(
            top = edge == ScreenEdge.TOP,
            displayId = displayId,
            width = bounds.width,
            height = bounds.height,
            anchorX = x,
        )
        Log.i(
            TAG,
            "Mouse hover unavailable (${injector.lastFailure}); slow edge drag at $edge on display $displayId",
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
