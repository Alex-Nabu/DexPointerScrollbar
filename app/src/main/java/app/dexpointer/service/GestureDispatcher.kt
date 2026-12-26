package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.ContinuedDrag
import app.dexpointer.logic.CursorHint
import app.dexpointer.logic.CursorHints
import app.dexpointer.logic.DragMoveCoalescer
import app.dexpointer.logic.GestureGate
import app.dexpointer.logic.WindowBarCaption
import app.dexpointer.logic.WindowBarMethod
import app.dexpointer.logic.WindowBarStroke
import app.dexpointer.logic.WindowBarSwipe
import app.dexpointer.logic.WindowFrame
import kotlin.math.hypot

class GestureDispatcher(private val service: AccessibilityService) {
    private val handler = Handler(service.mainLooper)
    private val gate = GestureGate()
    private val drag = ContinuedDrag()
    private var dragStroke: GestureDescription.StrokeDescription? = null
    private var dragX = 0f
    private var dragY = 0f
    private var dragDisplayId = 0
    private var lastDragTime = 0L
    private var dragToken = 0
    private var lifting = false
    private var lastAccepted = true
    private var scrollToken = 0
    private val scrollQueue = app.dexpointer.logic.ScrollDispatchQueue()
    private var scrollX = 0f
    private var scrollY = 0f
    private var scrollDisplayId = 0
    private var scrollBoundsWidth = 1f
    private var scrollBoundsHeight = 1f
    private var rejectedInARow = 0
    private val dragMoves = DragMoveCoalescer()
    private var dragSegmentToken = 0
    private var endAfterSegment = false
    private var endX = 0f
    private var endY = 0f
    private var pendingWindowBarSwipe: Runnable? = null
    private var windowBarToken = 0
    private var windowBarLogged = false
    private var windowBarTimeout: Runnable? = null
    private var windowBarGeneration = 0
    private var windowBarStroke: GestureDescription.StrokeDescription? = null
    private val windowBarQueue = ArrayDeque<WindowBarStroke>()
    private var windowBarMethod = WindowBarMethod.A
    private var windowBarDisplayId = 0
    private var windowBarStartX = 0f
    private var windowBarStartY = 0f
    private var windowBarEndX = 0f
    private var windowBarEndY = 0f

    var onNeedsRecovery: (() -> Unit)? = null

    fun cursorHintAt(x: Float, y: Float, displayId: Int, displayWidth: Float, displayHeight: Float): CursorHint {
        return try {
            val frames = applicationFrames(displayId)
            val resize = CursorHints.resizeAt(x, y, frames, displayWidth, displayHeight)
            val root = windowRoot(displayId)
            val leaf = root?.let { deepestNodeAt(it, x.toInt(), y.toInt()) }
            val text = leaf != null && CursorHints.isText(
                editable = leaf.isEditable,
                className = leaf.className?.toString(),
                roleDescription = null,
            )
            val clickable = isInteractiveAt(x, y, displayId)
            CursorHints.choose(resize, text, clickable)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Cursor hint failed", error)
            CursorHint.ARROW
        }
    }

    fun isInteractiveAt(x: Float, y: Float, displayId: Int): Boolean {
        return try {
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
            app.dexpointer.logic.HoverTarget.shouldShowHand(chain)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Hover check failed", error)
            false
        }
    }

    fun tap(x: Float, y: Float, displayId: Int) {
        recoverIfStuck()
        val path = Path().apply { moveTo(x, y) }
        dispatch(path, TAP_MS, displayId)
    }

    fun doubleTap(x: Float, y: Float, displayId: Int) {
        tap(x, y, displayId)
        handler.postDelayed({ tap(x, y, displayId) }, 90L)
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
        dispatch(path, LONG_PRESS_MS, displayId)
        return false
    }

    fun isDragging(): Boolean = drag.active

    fun startDrag(x: Float, y: Float, displayId: Int) {
        if (drag.active || dragStroke != null || endAfterSegment) reset("restart drag")
        recoverIfStuck()
        clearDrag()
        dragMoves.reset()
        endAfterSegment = false
        dragSegmentToken = 0
        dragX = x
        dragY = y
        dragDisplayId = displayId
        lastDragTime = SystemClock.uptimeMillis()
        pressDrag(x, y)
    }

    fun dragTo(x: Float, y: Float) {
        if (!drag.active || endAfterSegment) return
        if (!dragMoves.offer(x, y)) return
        dispatchLatestDrag(x, y)
    }

    fun endDrag(x: Float, y: Float) {
        handler.removeCallbacks(dragKeepAlive)
        endX = x
        endY = y
        if (dragMoves.inFlight && dragStroke != null) {
            endAfterSegment = true
            return
        }
        liftDrag(x, y)
    }

    fun holdDrag() {
        if (!drag.active || endAfterSegment || dragMoves.inFlight) return
        if (drag.needsRestart || dragStroke == null) {
            pressDrag(dragX, dragY)
            return
        }
        continueDrag(dragX, dragY, willContinue = true)
    }

    private fun dispatchLatestDrag(x: Float, y: Float) {
        if (drag.needsRestart || dragStroke == null) {
            pressDrag(x, y)
            return
        }
        continueDrag(x, y, willContinue = true)
    }

    private val segmentWatchdog = Runnable {
        if (dragSegmentToken == 0 || !dragMoves.inFlight) return@Runnable
        onDragSegmentFinished(dragSegmentToken)
    }

    private fun armSegmentWatchdog() {
        handler.removeCallbacks(segmentWatchdog)
        handler.postDelayed(segmentWatchdog, DRAG_SEGMENT_MS + SEGMENT_SLACK_MS)
    }

    private fun onDragSegmentFinished(token: Int) {
        if (token != dragSegmentToken) return
        handler.removeCallbacks(segmentWatchdog)
        dragSegmentToken = 0
        val next = dragMoves.complete()
        if (endAfterSegment) {
            endAfterSegment = false
            liftDrag(endX, endY)
            return
        }
        if (!drag.active) return
        if (drag.needsRestart || dragStroke == null) {
            val point = next ?: (dragX to dragY)
            pressDrag(point.first, point.second)
            return
        }
        if (next != null) continueDrag(next.first, next.second, willContinue = true)
    }

    private fun liftDrag(x: Float, y: Float) {
        val stroke = dragStroke
        val wasActive = drag.active || stroke != null
        drag.end()
        dragMoves.reset()
        clearDrag()
        if (!wasActive || stroke == null) return
        try {
            val path = Path().apply {
                moveTo(dragX, dragY)
                lineTo(x, y)
            }
            val end = stroke.continueStroke(path, 0, DRAG_SEGMENT_MS, false)
            dragX = x
            dragY = y
            dispatchStroke(end, dragDisplayId, TAP_TIMEOUT_MS)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Drag end failed", error)
            reset("drag end")
        }
    }

    fun scroll(x: Float, y: Float, dx: Float, dy: Float, displayId: Int, boundsWidth: Float, boundsHeight: Float) {
        recoverIfStuck()
        scrollX = x
        scrollY = y
        scrollDisplayId = displayId
        scrollBoundsWidth = boundsWidth
        scrollBoundsHeight = boundsHeight
        val next = scrollQueue.offer(dx, dy) ?: return
        dispatchScroll(next.first, next.second)
    }

    fun zoom(x: Float, y: Float, scale: Float, displayId: Int, boundsWidth: Float, boundsHeight: Float) {
        if (scale <= 0f || scale == 1f) return
        recoverIfStuck()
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
        dispatchBuilt(builder, displayId, ZOOM_MS + CALLBACK_SLACK_MS)
    }

    /**
     * Runs the selected window-bar experiment on [displayId]. Any pending
     * gesture is finished first. Dispatch state is reset when the attempt
     * completes or is cancelled.
     */
    fun showWindowBarSwipe(
        displayId: Int,
        width: Float,
        height: Float,
        cursorX: Float,
        method: WindowBarMethod,
    ): Boolean {
        if (width < 16f || height < 16f) return false
        val hadPendingStroke = drag.active || endAfterSegment || dragStroke != null || gate.inFlight()
        reset("window bar")
        if (method == WindowBarMethod.G) {
            return clickCaptionControl(displayId)
        }
        val strokes = WindowBarSwipe.strokes(method, width, height, cursorX)
        if (strokes.isEmpty()) return false
        val dispatchSwipe = Runnable {
            pendingWindowBarSwipe = null
            dispatchWindowBarSwipe(displayId, method, strokes)
        }
        pendingWindowBarSwipe = dispatchSwipe
        if (hadPendingStroke) {
            handler.postDelayed(dispatchSwipe, WINDOW_BAR_SETTLE_MS)
        } else {
            dispatchSwipe.run()
        }
        return true
    }

    private fun dispatchWindowBarSwipe(
        displayId: Int,
        method: WindowBarMethod,
        strokes: List<WindowBarStroke>,
    ) {
        val first = strokes.first()
        val last = strokes.last()
        windowBarMethod = method
        windowBarDisplayId = displayId
        windowBarStartX = first.startX
        windowBarStartY = first.startY
        windowBarEndX = last.endX
        windowBarEndY = last.endY
        windowBarQueue.clear()
        windowBarQueue.addAll(strokes)
        windowBarStroke = null
        windowBarGeneration += 1
        val generation = windowBarGeneration
        val token = gate.begin(SystemClock.uptimeMillis())
        windowBarToken = token
        windowBarLogged = false
        val timeout = Runnable {
            if (generation == windowBarGeneration) {
                finishWindowBarSwipe(token, "cancelled")
            }
        }
        windowBarTimeout = timeout
        handler.postDelayed(timeout, WindowBarSwipe.CALLBACK_TIMEOUT_MS)
        dispatchNextWindowBarStroke(generation, token)
    }

    private fun dispatchNextWindowBarStroke(generation: Int, token: Int) {
        if (generation != windowBarGeneration || token != windowBarToken) return
        val segment = windowBarQueue.removeFirstOrNull() ?: run {
            finishWindowBarSwipe(token, "completed")
            return
        }
        val path = Path().apply {
            moveTo(segment.startX, segment.startY)
            if (segment.startX != segment.endX || segment.startY != segment.endY) {
                lineTo(segment.endX, segment.endY)
            }
        }
        val stroke = try {
            val previous = windowBarStroke
            if (previous == null) {
                GestureDescription.StrokeDescription(
                    path,
                    0,
                    segment.durationMs.coerceAtLeast(1L),
                    segment.willContinue,
                )
            } else {
                previous.continueStroke(
                    path,
                    0,
                    segment.durationMs.coerceAtLeast(1L),
                    segment.willContinue,
                )
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Window bar stroke failed on display $windowBarDisplayId", error)
            finishWindowBarSwipe(token, "cancelled")
            return
        }
        windowBarStroke = stroke
        val builder = GestureDescription.Builder().addStroke(stroke)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(windowBarDisplayId)
        }
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (generation != windowBarGeneration || token != windowBarToken) return
                if (windowBarQueue.isEmpty()) {
                    finishWindowBarSwipe(token, "completed")
                } else {
                    dispatchNextWindowBarStroke(generation, token)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (generation != windowBarGeneration || token != windowBarToken) return
                finishWindowBarSwipe(token, "cancelled")
            }
        }
        val accepted = try {
            service.dispatchGesture(builder.build(), callback, handler)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Window bar swipe failed on display $windowBarDisplayId", error)
            false
        }
        if (!accepted) {
            finishWindowBarSwipe(token, "cancelled")
        }
    }

    private fun finishWindowBarSwipe(token: Int, result: String) {
        if (token != windowBarToken || windowBarLogged) return
        windowBarLogged = true
        windowBarToken = 0
        windowBarTimeout?.let { handler.removeCallbacks(it) }
        windowBarTimeout = null
        windowBarQueue.clear()
        windowBarStroke = null
        val ownedGate = gate.finish(token)
        Log.i(
            WINDOW_BAR_TAG,
            "method=${windowBarMethod.name} swipe ($windowBarStartX,$windowBarStartY)->($windowBarEndX,$windowBarEndY) displayId=$windowBarDisplayId $result",
        )
        if (ownedGate || !gate.inFlight()) {
            reset("window bar done")
        }
    }

    private fun clickCaptionControl(displayId: Int): Boolean {
        val match = findCaptionControl(displayId)
        if (match == null) {
            Log.i(WINDOW_BAR_TAG, "method=G no caption node displayId=$displayId cancelled")
            return false
        }
        val clicked = match.node.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            clickCaptionParent(match.node)
        val result = if (clicked) "completed" else "cancelled"
        Log.i(
            WINDOW_BAR_TAG,
            "method=G caption ${match.label} displayId=$displayId $result",
        )
        return clicked
    }

    private fun clickCaptionParent(node: AccessibilityNodeInfo): Boolean {
        var current = node.parent
        var hops = 0
        while (current != null && hops < 4) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
            hops++
        }
        return false
    }

    private data class CaptionMatch(val node: AccessibilityNodeInfo, val label: String, val score: Int)

    private fun findCaptionControl(displayId: Int): CaptionMatch? {
        return try {
            val windows: List<AccessibilityWindowInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                service.windowsOnAllDisplays.get(displayId).orEmpty()
            } else {
                service.windows.orEmpty()
            }
            var best: CaptionMatch? = null
            for (window in windows) {
                if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
                val root = window.root ?: continue
                best = betterCaption(best, scanCaption(root))
            }
            best
        } catch (error: RuntimeException) {
            Log.w(TAG, "Caption search failed on display $displayId", error)
            null
        }
    }

    private fun scanCaption(node: AccessibilityNodeInfo): CaptionMatch? {
        var best: CaptionMatch? = null
        val label = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
            .joinToString(" ")
            .trim()
        val score = WindowBarCaption.score(node.text?.toString(), node.contentDescription?.toString())
        if (score > 0) {
            best = CaptionMatch(node, label.ifBlank { "caption" }, score)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            best = betterCaption(best, scanCaption(child))
        }
        return best
    }

    private fun betterCaption(current: CaptionMatch?, candidate: CaptionMatch?): CaptionMatch? {
        if (candidate == null) return current
        if (current == null || candidate.score > current.score) return candidate
        return current
    }

    /**
     * Touch swipe inward from the top or bottom edge of [displayId].
     * The bottom-edge call is the taskbar fallback. Recents also uses a bottom
     * swipe. Notifications still uses the top-edge path.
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
        dispatch(path, EDGE_SWIPE_MS, displayId)
    }

    fun backSwipe(displayId: Int, width: Float, height: Float) {
        if (width < 16f || height < 16f) return
        val y = (height * 0.5f).coerceIn(8f, height - 8f)
        val path = Path().apply {
            moveTo(2f, y)
            lineTo((width * 0.28f).coerceAtLeast(48f), y)
        }
        dispatch(path, 180L, displayId)
    }

    fun recentsSwipe(displayId: Int, width: Float, height: Float) {
        if (width < 16f || height < 16f) return
        val x = (width * 0.5f).coerceIn(8f, width - 8f)
        val path = Path().apply {
            moveTo(x, height - 2f)
            lineTo(x, height * 0.62f)
        }
        dispatch(path, 420L, displayId)
    }

    fun appSwitch(forward: Boolean, displayId: Int, width: Float, height: Float) {
        val y = height * 0.5f
        val startX = if (forward) width * 0.78f else width * 0.22f
        val endX = if (forward) width * 0.22f else width * 0.78f
        val path = Path().apply {
            moveTo(startX, y)
            lineTo(endX, y)
        }
        dispatch(path, 220L, displayId)
    }

    fun recoverIfStuck() {
        // A held drag is supposed to stay down, including across the click
        // timeout and across many seconds with no movement.
        if (drag.active || endAfterSegment) return
        // Experiment strokes can last up to 1500 ms. The 900 ms dispatch
        // timeout must not cancel them; the window-bar callback timeout does.
        if (windowBarToken != 0) return
        if (dragStroke != null || gate.isStuck(SystemClock.uptimeMillis(), STUCK_MS) || scrollStuck()) {
            reset("timeout")
        }
    }

    fun reset(reason: String) {
        Log.w(TAG, "Resetting gesture dispatch: $reason")
        pendingWindowBarSwipe?.let { handler.removeCallbacks(it) }
        pendingWindowBarSwipe = null
        if (windowBarToken != 0 && !windowBarLogged) {
            windowBarLogged = true
            Log.i(
                WINDOW_BAR_TAG,
                "method=${windowBarMethod.name} swipe ($windowBarStartX,$windowBarStartY)->($windowBarEndX,$windowBarEndY) displayId=$windowBarDisplayId cancelled",
            )
        }
        windowBarToken = 0
        windowBarGeneration += 1
        windowBarQueue.clear()
        windowBarStroke = null
        windowBarTimeout?.let { handler.removeCallbacks(it) }
        windowBarTimeout = null
        handler.removeCallbacks(dragKeepAlive)
        handler.removeCallbacks(segmentWatchdog)
        val strokeToLift = if ((drag.active || endAfterSegment || dragStroke != null) && !lifting) dragStroke else null
        endAfterSegment = false
        dragSegmentToken = 0
        dragMoves.reset()
        val liftDisplayId = dragDisplayId
        val liftX = dragX
        val liftY = dragY
        handler.removeCallbacks(timeoutRunnable)
        gate.reset()
        scrollQueue.reset()
        scrollStartedAt = 0L
        scrollToken = 0
        drag.end()
        clearDrag()
        rejectedInARow = 0
        if (strokeToLift != null) liftStroke(strokeToLift, liftDisplayId, liftX, liftY)
    }

    private var scrollStartedAt = 0L

    private fun scrollStuck(): Boolean {
        return scrollStartedAt != 0L && SystemClock.uptimeMillis() - scrollStartedAt >= STUCK_MS
    }

    private val timeoutRunnable = Runnable {
        if (drag.active || endAfterSegment || windowBarToken != 0) return@Runnable
        if (dragStroke != null || gate.isStuck(SystemClock.uptimeMillis(), STUCK_MS) || scrollStuck()) {
            reset("callback timeout")
        }
    }

    private val dragKeepAlive = object : Runnable {
        override fun run() {
            if (!drag.active) return
            holdDrag()
            if (drag.active) handler.postDelayed(this, DRAG_KEEPALIVE_MS)
        }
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
        val token = gate.begin(SystemClock.uptimeMillis())
        scrollToken = token
        scrollStartedAt = SystemClock.uptimeMillis()
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                finishScroll(token)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                finishScroll(token)
            }
        }
        val accepted = dispatchSafely(builder, callback, scrollDisplayId)
        if (!accepted) {
            gate.finish(token)
            scrollToken = 0
            scrollStartedAt = 0L
            Log.w(TAG, "Scroll rejected on display $scrollDisplayId")
            handler.postDelayed({
                scrollQueue.release(dx, dy)?.let { dispatchScroll(it.first, it.second) }
            }, 24L)
        } else {
            armTimeout(SCROLL_MS + CALLBACK_SLACK_MS)
        }
    }

    private fun finishScroll(token: Int) {
        // A later tap may already own the gate. The scroll still has to release
        // its queue, or later scrolls stay blocked after that tap.
        if (token != scrollToken) return
        scrollToken = 0
        gate.finish(token)
        scrollStartedAt = 0L
        scrollQueue.complete()?.let { dispatchScroll(it.first, it.second) }
    }

    private fun dispatch(path: Path, durationMs: Long, displayId: Int) {
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceAtLeast(1L))
        dispatchStroke(stroke, displayId, durationMs + CALLBACK_SLACK_MS)
    }

    private fun dispatchStroke(
        stroke: GestureDescription.StrokeDescription,
        displayId: Int,
        timeoutMs: Long,
    ): Int {
        val builder = GestureDescription.Builder().addStroke(stroke)
        return dispatchBuilt(builder, displayId, timeoutMs)
    }

    private fun dispatchBuilt(
        builder: GestureDescription.Builder,
        displayId: Int,
        timeoutMs: Long,
    ): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(displayId)
        }
        val token = gate.begin(SystemClock.uptimeMillis())
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                gate.finish(token)
                onDragSegmentFinished(token)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                gate.finish(token)
                // A continued drag segment can be reported cancelled when the
                // next continuation is sent, or when that segment is dropped.
                // The finger may still be down, so keep the drag and restart
                // the pointer on the next move instead of ending the drag.
                drag.onStrokeCancelled(token)
                onDragSegmentFinished(token)
            }
        }
        val accepted = dispatchSafely(builder, callback, displayId)
        lastAccepted = accepted
        if (!accepted) {
            gate.finish(token)
            rejectedInARow++
            Log.w(TAG, "Gesture rejected on display $displayId")
            if (rejectedInARow >= 2) {
                reset("repeated rejection")
                onNeedsRecovery?.invoke()
            }
        } else {
            rejectedInARow = 0
            armTimeout(timeoutMs)
        }
        return token
    }

    private fun dispatchSafely(
        builder: GestureDescription.Builder,
        callback: AccessibilityService.GestureResultCallback,
        displayId: Int,
    ): Boolean {
        return try {
            service.dispatchGesture(builder.build(), callback, handler)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Gesture dispatch failed on display $displayId", error)
            reset("dispatch exception")
            onNeedsRecovery?.invoke()
            false
        }
    }

    private fun armTimeout(timeoutMs: Long) {
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, timeoutMs.coerceAtLeast(STUCK_MS))
    }

    private fun pressDrag(x: Float, y: Float) {
        dragX = x
        dragY = y
        lastDragTime = SystemClock.uptimeMillis()
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, DRAG_PRESS_MS, true)
        dragStroke = stroke
        dragToken = dispatchStroke(stroke, dragDisplayId, DRAG_TIMEOUT_MS)
        dragSegmentToken = dragToken
        dragMoves.start(x, y)
        if (lastAccepted) armSegmentWatchdog()
        if (!lastAccepted) {
            drag.continuationFailed()
            dragMoves.reset()
            dragSegmentToken = 0
            clearDrag()
            if (!drag.active) return
        } else if (!drag.active) {
            drag.start(lastDragTime, dragToken)
        } else {
            drag.continued(lastDragTime, dragToken)
        }
        handler.removeCallbacks(dragKeepAlive)
        handler.postDelayed(dragKeepAlive, DRAG_KEEPALIVE_MS)
    }

    private fun continueDrag(x: Float, y: Float, willContinue: Boolean) {
        val stroke = dragStroke ?: run {
            pressDrag(x, y)
            return
        }
        drag.beginContinuation()
        try {
            val path = Path().apply {
                moveTo(dragX, dragY)
                if (x != dragX || y != dragY) lineTo(x, y)
            }
            val now = SystemClock.uptimeMillis()
            lastDragTime = now
            dragX = x
            dragY = y
            val next = stroke.continueStroke(path, 0, DRAG_SEGMENT_MS, willContinue)
            dragStroke = next
            dragToken = dispatchStroke(next, dragDisplayId, DRAG_TIMEOUT_MS)
            dragSegmentToken = dragToken
            dragMoves.dispatched(x, y)
            if (lastAccepted) armSegmentWatchdog()
            if (!lastAccepted) {
                drag.continuationFailed()
                dragMoves.reset()
                dragSegmentToken = 0
                clearDrag()
            } else {
                drag.continued(now, dragToken)
            }
            handler.removeCallbacks(dragKeepAlive)
            handler.postDelayed(dragKeepAlive, DRAG_KEEPALIVE_MS)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Drag move failed", error)
            drag.continuationFailed()
            dragMoves.reset()
            dragSegmentToken = 0
            clearDrag()
        }
    }

    private fun clearDrag() {
        dragStroke = null
        dragToken = 0
    }

    /**
     * Ends a continuing stroke so a cancelled or timed-out drag cannot leave
     * the display with a pointer still down. Later taps are ignored while that
     * injected touch stays down, even though the overlay cursor still moves.
     */
    private fun liftStroke(
        stroke: GestureDescription.StrokeDescription,
        displayId: Int,
        x: Float,
        y: Float,
    ) {
        if (lifting) return
        lifting = true
        try {
            val path = Path().apply {
                moveTo(x, y)
                lineTo(x, y + 1f)
            }
            val end = stroke.continueStroke(path, 0, 16L, false)
            dispatchStroke(end, displayId, TAP_TIMEOUT_MS)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not lift a stuck drag on display $displayId", error)
        } finally {
            lifting = false
        }
    }

    private fun performLongClickAt(x: Float, y: Float, displayId: Int): Boolean {
        return try {
            val root = windowRoot(displayId) ?: return false
            val node = deepestNodeAt(root, x.toInt(), y.toInt()) ?: return false
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isLongClickable && current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                    return true
                }
                current = current.parent
            }
            false
        } catch (error: RuntimeException) {
            Log.w(TAG, "Long click failed", error)
            false
        }
    }

    private fun applicationFrames(displayId: Int): List<WindowFrame> {
        val windows: List<AccessibilityWindowInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
        return windows.mapNotNull { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@mapNotNull null
            val bounds = Rect()
            window.getBoundsInScreen(bounds)
            if (bounds.isEmpty) return@mapNotNull null
            WindowFrame(
                left = bounds.left.toFloat(),
                top = bounds.top.toFloat(),
                right = bounds.right.toFloat(),
                bottom = bounds.bottom.toFloat(),
                focused = window.isFocused || window.isActive,
            )
        }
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
        private const val WINDOW_BAR_TAG = "DexPointerWin"
        private const val WINDOW_BAR_SETTLE_MS = 40L
        private const val TAP_MS = 48L
        private const val LONG_PRESS_MS = 650L
        private const val SCROLL_MS = 56L
        private const val ZOOM_MS = 160L
        private const val EDGE_SWIPE_MS = 140L
        private const val CALLBACK_SLACK_MS = 450L
        private const val TAP_TIMEOUT_MS = 500L
        private const val DRAG_TIMEOUT_MS = 1_200L
        private const val DRAG_PRESS_MS = 16L
        private const val DRAG_SEGMENT_MS = 16L
        private const val SEGMENT_SLACK_MS = 32L
        private const val DRAG_KEEPALIVE_MS = 400L
        private const val STUCK_MS = 900L
    }
}
