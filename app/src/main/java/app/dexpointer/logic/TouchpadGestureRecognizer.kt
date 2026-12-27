package app.dexpointer.logic

import kotlin.math.abs
import kotlin.math.hypot

enum class PadActionType {
    MOVE,
    LEFT_CLICK,
    DOUBLE_CLICK,
    RIGHT_CLICK,
    DRAG_READY,
    DRAG_START,
    DRAG_MOVE,
    DRAG_END,
    SCROLL,
    ZOOM,
    BACK,
    HOME,
    RECENTS,
    APP_SWITCH,
    ALL_APPS,
}

data class PadAction(
    val type: PadActionType,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scale: Float = 1f,
)

data class PadSample(
    val pointerCount: Int,
    val x: Float,
    val y: Float,
    val span: Float,
    val timeMs: Long,
)

/**
 * Recognizes Samsung DeX-style touchpad gestures.
 *
 * One finger:
 * - move: cursor
 * - tap: left click
 * - double tap: double click
 * - hold until [dragHoldMs]: drag mode, then a move click-and-drags
 * - keep holding still until [rightClickHoldMs]: right click
 * - hold then drag, or tap then drag: click-and-drag
 * - over the on-screen keyboard, drag arming stays off so a press still
 *   moves the cursor and a release is one click
 *
 * Two fingers:
 * - tap: right click
 * - drag: scroll
 * - pinch: zoom
 *
 * Three fingers:
 * - tap: back
 * - swipe up: recents
 * - swipe down: home
 * - swipe left or right: app switch
 *
 * Four fingers:
 * - tap: all apps
 */
class TouchpadGestureRecognizer(
    private val touchSlopPx: Float,
    private val tapTimeoutMs: Long = 220L,
    private val doubleTapTimeoutMs: Long = 300L,
    private val dragHoldMs: Long = DEFAULT_DRAG_HOLD_MS,
    private val rightClickHoldMs: Long = DEFAULT_RIGHT_CLICK_HOLD_MS,
    private val multiTapTimeoutMs: Long = 280L,
) {
    private enum class Mode {
        IDLE,
        ONE_PENDING,
        ONE_MOVING,
        DRAG_ARMED,
        DRAGGING,
        RIGHT_CLICKED,
        MULTI,
    }

    private var mode = Mode.IDLE
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f
    private var maxPointers = 0
    private var multiMoved = false
    private var multiStartX = 0f
    private var multiStartY = 0f
    private var lastTapUpTime = Long.MIN_VALUE / 4
    private var tapDragArmed = false
    private var dragReadySent = false
    private var dragArmEnabled = true

    fun setDragArmEnabled(enabled: Boolean) {
        dragArmEnabled = enabled
    }

    fun onDown(sample: PadSample): List<PadAction> {
        mode = Mode.ONE_PENDING
        downTime = sample.timeMs
        downX = sample.x
        downY = sample.y
        lastX = sample.x
        lastY = sample.y
        lastSpan = sample.span
        maxPointers = 1
        multiMoved = false
        dragReadySent = false
        tapDragArmed = sample.timeMs - lastTapUpTime <= doubleTapTimeoutMs
        return emptyList()
    }

    fun onPointerDown(sample: PadSample): List<PadAction> {
        val actions = mutableListOf<PadAction>()
        if (mode == Mode.DRAGGING) {
            actions += PadAction(PadActionType.DRAG_END)
        }
        mode = Mode.MULTI
        maxPointers = maxOf(maxPointers, sample.pointerCount)
        multiStartX = sample.x
        multiStartY = sample.y
        lastX = sample.x
        lastY = sample.y
        lastSpan = sample.span
        multiMoved = false
        tapDragArmed = false
        dragReadySent = false
        if (downTime == 0L) downTime = sample.timeMs
        return actions
    }

    fun onMove(sample: PadSample): List<PadAction> {
        if (mode == Mode.IDLE || mode == Mode.RIGHT_CLICKED) return emptyList()
        maxPointers = maxOf(maxPointers, sample.pointerCount)
        if (sample.pointerCount >= 2 || mode == Mode.MULTI) {
            return onMultiMove(sample)
        }
        val dx = sample.x - lastX
        val dy = sample.y - lastY
        val fromDown = hypot((sample.x - downX).toDouble(), (sample.y - downY).toDouble()).toFloat()
        lastX = sample.x
        lastY = sample.y
        val held = sample.timeMs - downTime
        return when (mode) {
            Mode.ONE_PENDING -> {
                if (fromDown <= touchSlopPx) {
                    armIfReady(held)
                } else if (dragArmEnabled && (tapDragArmed || held >= dragHoldMs)) {
                    startDrag(dx, dy, announceReady = !dragReadySent && !tapDragArmed)
                } else {
                    mode = Mode.ONE_MOVING
                    listOf(PadAction(PadActionType.MOVE, dx, dy))
                }
            }
            Mode.DRAG_ARMED -> {
                if (fromDown <= touchSlopPx) {
                    emptyList()
                } else if (!dragArmEnabled) {
                    mode = Mode.ONE_MOVING
                    listOf(PadAction(PadActionType.MOVE, dx, dy))
                } else {
                    startDrag(dx, dy, announceReady = false)
                }
            }
            Mode.ONE_MOVING -> listOf(PadAction(PadActionType.MOVE, dx, dy))
            Mode.DRAGGING -> listOf(PadAction(PadActionType.DRAG_MOVE, dx, dy))
            else -> emptyList()
        }
    }

    fun onHoldTick(nowMs: Long): List<PadAction> {
        if (mode != Mode.ONE_PENDING && mode != Mode.DRAG_ARMED) return emptyList()
        val held = nowMs - downTime
        if (held >= rightClickHoldMs) {
            mode = Mode.RIGHT_CLICKED
            tapDragArmed = false
            return listOf(PadAction(PadActionType.RIGHT_CLICK))
        }
        return armIfReady(held)
    }

    fun onPointerUp(sample: PadSample): List<PadAction> {
        if (mode == Mode.MULTI) {
            lastX = sample.x
            lastY = sample.y
            lastSpan = sample.span
        }
        return emptyList()
    }

    fun onUp(sample: PadSample): List<PadAction> {
        val actions = mutableListOf<PadAction>()
        when (mode) {
            Mode.DRAGGING -> actions += PadAction(PadActionType.DRAG_END)
            Mode.ONE_PENDING, Mode.DRAG_ARMED -> {
                val duration = sample.timeMs - downTime
                val moved = hypot((sample.x - downX).toDouble(), (sample.y - downY).toDouble()).toFloat()
                // Drag-arm only means a later move may click-and-drag. A release
                // that never left touch slop is still one tap, including a key
                // press that lasted a little past the drag-arm hold.
                if (moved <= touchSlopPx && duration < rightClickHoldMs) {
                    if (sample.timeMs - lastTapUpTime <= doubleTapTimeoutMs) {
                        actions += PadAction(PadActionType.DOUBLE_CLICK)
                    } else {
                        actions += PadAction(PadActionType.LEFT_CLICK)
                    }
                    lastTapUpTime = sample.timeMs
                }
            }
            Mode.MULTI -> actions += finishMulti(sample)
            else -> Unit
        }
        resetGesture()
        return actions
    }

    fun onCancel(): List<PadAction> {
        val actions = if (mode == Mode.DRAGGING) {
            listOf(PadAction(PadActionType.DRAG_END))
        } else {
            emptyList()
        }
        resetGesture()
        return actions
    }

    fun dragHoldDelayMs(): Long = dragHoldMs

    fun rightClickDelayMs(): Long = rightClickHoldMs

    private fun armIfReady(held: Long): List<PadAction> {
        if (!dragArmEnabled) return emptyList()
        if (mode != Mode.ONE_PENDING || tapDragArmed || dragReadySent || held < dragHoldMs) {
            return emptyList()
        }
        mode = Mode.DRAG_ARMED
        dragReadySent = true
        return listOf(PadAction(PadActionType.DRAG_READY))
    }

    private fun startDrag(dx: Float, dy: Float, announceReady: Boolean): List<PadAction> {
        mode = Mode.DRAGGING
        dragReadySent = true
        val actions = mutableListOf<PadAction>()
        if (announceReady) actions += PadAction(PadActionType.DRAG_READY)
        actions += PadAction(PadActionType.DRAG_START)
        actions += PadAction(PadActionType.DRAG_MOVE, dx, dy)
        return actions
    }

    private fun onMultiMove(sample: PadSample): List<PadAction> {
        mode = Mode.MULTI
        val dx = sample.x - lastX
        val dy = sample.y - lastY
        val spanDelta = sample.span - lastSpan
        val travel = hypot((sample.x - multiStartX).toDouble(), (sample.y - multiStartY).toDouble()).toFloat()
        lastX = sample.x
        lastY = sample.y
        val previousSpan = lastSpan
        lastSpan = sample.span
        if (travel > touchSlopPx || abs(spanDelta) > touchSlopPx) {
            multiMoved = true
        }
        if (!multiMoved) return emptyList()
        if (maxPointers >= 3) return emptyList()
        val pinchDominant = previousSpan > 0f && abs(spanDelta) > hypot(dx.toDouble(), dy.toDouble()).toFloat() * 1.15f
        return if (pinchDominant && sample.span > 0f && previousSpan > 0f) {
            listOf(PadAction(PadActionType.ZOOM, scale = sample.span / previousSpan))
        } else {
            listOf(PadAction(PadActionType.SCROLL, dx, dy))
        }
    }

    private fun finishMulti(sample: PadSample): List<PadAction> {
        val duration = sample.timeMs - downTime
        val dx = sample.x - multiStartX
        val dy = sample.y - multiStartY
        val travel = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (!multiMoved && travel <= touchSlopPx * 1.5f && duration <= multiTapTimeoutMs) {
            return when (maxPointers) {
                2 -> listOf(PadAction(PadActionType.RIGHT_CLICK))
                3 -> listOf(PadAction(PadActionType.BACK))
                else -> listOf(PadAction(PadActionType.ALL_APPS))
            }
        }
        if (maxPointers >= 3 && travel > touchSlopPx * 3f) {
            return if (abs(dy) >= abs(dx)) {
                if (dy < 0f) listOf(PadAction(PadActionType.RECENTS))
                else listOf(PadAction(PadActionType.HOME))
            } else {
                listOf(PadAction(PadActionType.APP_SWITCH, dx = dx, dy = dy))
            }
        }
        return emptyList()
    }

    private fun resetGesture() {
        mode = Mode.IDLE
        maxPointers = 0
        multiMoved = false
        tapDragArmed = false
        dragReadySent = false
        downTime = 0L
    }

    companion object {
        const val DEFAULT_DRAG_HOLD_MS = 320L
        const val DEFAULT_RIGHT_CLICK_HOLD_MS = 900L
        const val MIN_DRAG_HOLD_MS = 150L
        const val MAX_DRAG_HOLD_MS = 600L
        const val MIN_RIGHT_CLICK_HOLD_MS = 500L
        const val MAX_RIGHT_CLICK_HOLD_MS = 1600L
        const val MIN_HOLD_GAP_MS = 250L
    }
}
