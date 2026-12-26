package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.math.hypot

class GestureDispatcher(private val service: AccessibilityService) {
    private var dragStroke: GestureDescription.StrokeDescription? = null
    private var dragX = 0f
    private var dragY = 0f
    private var dragDisplayId = 0
    private var lastDragTime = 0L
    private val scrollQueue = app.dexpointer.logic.ScrollDispatchQueue()
    private var scrollX = 0f
    private var scrollY = 0f
    private var scrollDisplayId = 0
    private var scrollBoundsWidth = 1f
    private var scrollBoundsHeight = 1f

    fun isInteractiveAt(x: Float, y: Float, displayId: Int): Boolean {
        val root = windowRoot(displayId) ?: return false
        val leaf = deepestNodeAt(root, x.toInt(), y.toInt()) ?: return false
        val chain = ArrayList<app.dexpointer.logic.HoverNode>()
        var current: AccessibilityNodeInfo? = leaf
        var depth = 0
        while (current != null && depth < 6) {
            val hasClick = current.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
            chain += app.dexpointer.logic.HoverNode(
                clickable = current.isClickable,
                hasClickAction = hasClick,
                className = current.className?.toString(),
                roleDescription = null,
            )
            current = current.parent
            depth++
        }
        return app.dexpointer.logic.HoverTarget.shouldShowHand(chain)
    }

    fun tap(x: Float, y: Float, displayId: Int) {
        val path = Path().apply { moveTo(x, y) }
        dispatch(path, TAP_MS, displayId, null)
    }

    fun doubleTap(x: Float, y: Float, displayId: Int) {
        tap(x, y, displayId)
        android.os.Handler(service.mainLooper).postDelayed({ tap(x, y, displayId) }, 90L)
    }

    /**
     * Right click. A normal app cannot inject a mouse BUTTON_SECONDARY event.
     * The closest public equivalents are a long-click on the node under the
     * cursor, then a long-press gesture, which is also how DeX delivers many
     * secondary clicks.
     */
    fun rightClick(x: Float, y: Float, displayId: Int): Boolean {
        if (performLongClickAt(x, y, displayId)) return true
        val path = Path().apply { moveTo(x, y) }
        dispatch(path, LONG_PRESS_MS, displayId, null)
        return false
    }

    fun startDrag(x: Float, y: Float, displayId: Int) {
        dragX = x
        dragY = y
        dragDisplayId = displayId
        lastDragTime = SystemClock.uptimeMillis()
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 1, true)
        dragStroke = stroke
        dispatchStroke(stroke, displayId)
    }

    fun dragTo(x: Float, y: Float) {
        val stroke = dragStroke ?: return
        val path = Path().apply {
            moveTo(dragX, dragY)
            lineTo(x, y)
        }
        val now = SystemClock.uptimeMillis()
        val duration = (now - lastDragTime).coerceAtLeast(1L)
        lastDragTime = now
        dragX = x
        dragY = y
        val next = stroke.continueStroke(path, 0, duration, true)
        dragStroke = next
        dispatchStroke(next, dragDisplayId)
    }

    fun endDrag(x: Float, y: Float) {
        val stroke = dragStroke
        dragStroke = null
        if (stroke == null) return
        val path = Path().apply {
            moveTo(dragX, dragY)
            lineTo(x, y)
        }
        val duration = (SystemClock.uptimeMillis() - lastDragTime).coerceAtLeast(1L)
        val end = stroke.continueStroke(path, 0, duration, false)
        dragX = x
        dragY = y
        dispatchStroke(end, dragDisplayId)
    }

    fun scroll(x: Float, y: Float, dx: Float, dy: Float, displayId: Int, boundsWidth: Float, boundsHeight: Float) {
        scrollX = x
        scrollY = y
        scrollDisplayId = displayId
        scrollBoundsWidth = boundsWidth
        scrollBoundsHeight = boundsHeight
        val next = scrollQueue.offer(dx, dy) ?: return
        dispatchScroll(next.first, next.second)
    }

    private fun dispatchScroll(dx: Float, dy: Float) {
        val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (distance < 1f) {
            scrollQueue.complete()?.let { dispatchScroll(it.first, it.second) }
            return
        }
        val travel = distance.coerceIn(18f, 220f)
        val nx = dx / distance
        val ny = dy / distance
        // Finger/content delta: positive dy means content should move down, so the
        // injected swipe travels downward from the cursor.
        val startX = scrollX.coerceIn(8f, scrollBoundsWidth - 8f)
        val startY = scrollY.coerceIn(8f, scrollBoundsHeight - 8f)
        val endX = (startX + nx * travel).coerceIn(4f, scrollBoundsWidth - 4f)
        val endY = (startY + ny * travel).coerceIn(4f, scrollBoundsHeight - 4f)
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, SCROLL_MS)
        val builder = GestureDescription.Builder().addStroke(stroke)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(scrollDisplayId)
        }
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                scrollQueue.complete()?.let { dispatchScroll(it.first, it.second) }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                scrollQueue.complete()?.let { dispatchScroll(it.first, it.second) }
            }
        }
        val accepted = service.dispatchGesture(builder.build(), callback, null)
        if (!accepted) {
            Log.w(TAG, "Scroll rejected on display $scrollDisplayId")
            android.os.Handler(service.mainLooper).postDelayed({
                scrollQueue.release(dx, dy)?.let { dispatchScroll(it.first, it.second) }
            }, 24L)
        }
    }

    fun zoom(x: Float, y: Float, scale: Float, displayId: Int, boundsWidth: Float, boundsHeight: Float) {
        if (scale <= 0f || scale == 1f) return
        val spread = if (scale > 1f) 36f else -36f
        val leftStart = (x - 40f).coerceIn(8f, boundsWidth - 8f)
        val rightStart = (x + 40f).coerceIn(8f, boundsWidth - 8f)
        val leftEnd = (leftStart - spread).coerceIn(4f, boundsWidth - 4f)
        val rightEnd = (rightStart + spread).coerceIn(4f, boundsWidth - 4f)
        val cy = y.coerceIn(8f, boundsHeight - 8f)
        val left = Path().apply {
            moveTo(leftStart, cy)
            lineTo(leftEnd, cy)
        }
        val right = Path().apply {
            moveTo(rightStart, cy)
            lineTo(rightEnd, cy)
        }
        val builder = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(left, 0, ZOOM_MS))
            .addStroke(GestureDescription.StrokeDescription(right, 0, ZOOM_MS))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(displayId)
        }
        service.dispatchGesture(builder.build(), null, null)
    }

    /**
     * Touch swipe inward from the top or bottom edge of [displayId].
     * Used when mouse hover cannot be injected. On a maximized DeX window this
     * is the public path that can show the transient status bar, and with it
     * the hidden caption. It is a touch gesture, not a hover.
     */
    fun edgeSwipe(top: Boolean, displayId: Int, width: Float, height: Float, anchorX: Float) {
        if (width < 16f || height < 16f) return
        val x = anchorX.coerceIn(8f, width - 8f)
        val startY = if (top) 1f else height - 2f
        val endY = if (top) 84f.coerceAtMost(height - 8f) else (height - 84f).coerceAtLeast(8f)
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        dispatch(path, EDGE_SWIPE_MS, displayId, null)
    }

    fun appSwitch(forward: Boolean, displayId: Int, width: Float, height: Float) {
        val y = height * 0.5f
        val startX = if (forward) width * 0.78f else width * 0.22f
        val endX = if (forward) width * 0.22f else width * 0.78f
        val path = Path().apply {
            moveTo(startX, y)
            lineTo(endX, y)
        }
        dispatch(path, 220L, displayId, null)
    }

    private fun dispatch(path: Path, durationMs: Long, displayId: Int, callback: AccessibilityService.GestureResultCallback?) {
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceAtLeast(1L))
        dispatchStroke(stroke, displayId, callback)
    }

    private fun dispatchStroke(
        stroke: GestureDescription.StrokeDescription,
        displayId: Int,
        callback: AccessibilityService.GestureResultCallback? = null,
    ) {
        val builder = GestureDescription.Builder().addStroke(stroke)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(displayId)
        }
        val accepted = service.dispatchGesture(builder.build(), callback, null)
        if (!accepted) {
            Log.w(TAG, "Gesture rejected on display $displayId")
        }
    }

    private fun performLongClickAt(x: Float, y: Float, displayId: Int): Boolean {
        val root = windowRoot(displayId) ?: return false
        val node = deepestNodeAt(root, x.toInt(), y.toInt()) ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isLongClickable && current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                return true
            }
            current = current.parent
        }
        return false
    }

    private fun windowRoot(displayId: Int): AccessibilityNodeInfo? {
        val windows: List<AccessibilityWindowInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
        val usable = windows.filter { window ->
            window.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
        }
        val focused = usable.firstOrNull { it.isFocused }
            ?: usable.firstOrNull { it.isActive }
            ?: usable.firstOrNull()
        return focused?.root
    }

    private fun deepestNodeAt(node: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            val child = node.getChild(i) ?: continue
            val hit = deepestNodeAt(child, x, y)
            if (hit != null) return hit
        }
        return node
    }

    companion object {
        private const val TAG = "DexPointerGesture"
        private const val TAP_MS = 48L
        private const val LONG_PRESS_MS = 650L
        private const val SCROLL_MS = 56L
        private const val ZOOM_MS = 160L
        private const val EDGE_SWIPE_MS = 140L
    }
}
