package app.dexpointer.ui

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import app.dexpointer.logic.PadSample
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.ScrollMapping
import app.dexpointer.logic.SidebarSide
import app.dexpointer.logic.TouchpadGestureRecognizer
import app.dexpointer.logic.WheelGesture
import app.dexpointer.logic.WheelPhase
import app.dexpointer.service.PointerRuntime
import app.dexpointer.service.SidebarStripView

class TrackpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var recognizer = TouchpadGestureRecognizer(slop)
    private var wheel = WheelGesture(scrollSlopPx = slop * 0.45f, cursorSlopPx = slop * 1.6f)
    private var sidebar: SidebarStripView? = null
    private var sidebarSide = SidebarSide.RIGHT
    private var sidebarWidthPx = 0
    private var wheelActive = false
    private val dragReadyRunnable = Runnable {
        PointerRuntime.service?.let { service ->
            recognizer.setDragArmEnabled(service.dragArmEnabled())
            val actions = recognizer.onHoldTick(android.os.SystemClock.uptimeMillis())
            service.handlePadActions(actions)
        }
    }
    private val rightClickRunnable = Runnable {
        PointerRuntime.service?.let { service ->
            recognizer.setDragArmEnabled(service.dragArmEnabled())
            val actions = recognizer.onHoldTick(android.os.SystemClock.uptimeMillis())
            service.handlePadActions(actions)
        }
    }

    fun bind(settings: PointerSettings) {
        recognizer = TouchpadGestureRecognizer(
            touchSlopPx = slop,
            dragHoldMs = settings.dragHoldMs,
            rightClickHoldMs = settings.rightClickHoldMs,
        )
        sidebar?.let { removeView(it) }
        sidebarSide = settings.sidebarSide
        val density = resources.displayMetrics.density
        val strip = SidebarStripView(context).apply {
            configure(settings.sidebarOpacity)
            isClickable = false
            isFocusable = false
        }
        sidebarWidthPx = (settings.sidebarWidthDp * density).toInt().coerceAtLeast(28)
        val params = LayoutParams(sidebarWidthPx, LayoutParams.MATCH_PARENT).apply {
            gravity = if (settings.sidebarSide == SidebarSide.LEFT) {
                android.view.Gravity.START
            } else {
                android.view.Gravity.END
            }
        }
        addView(strip, params)
        sidebar = strip
        updateGestureExclusion()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateGestureExclusion()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && inSidebar(event.x)) {
            wheelActive = true
            wheel.onDown(event.x, event.y)
            sidebar?.setActive(true)
            return true
        }
        if (wheelActive) {
            return handleWheel(event)
        }
        return handlePad(event)
    }

    private fun handleWheel(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val move = wheel.onMove(event.x, event.y)
                when (move.phase) {
                    WheelPhase.SCROLLING -> {
                        if (move.scrollDy != 0f) {
                            PointerRuntime.service?.scrollFromSidebar(
                                ScrollMapping.wheelDelta(move.scrollDy),
                                move.scrollDy,
                            )
                        }
                    }
                    WheelPhase.CURSOR -> {
                        PointerRuntime.service?.handlePadActions(
                            listOf(
                                app.dexpointer.logic.PadAction(
                                    app.dexpointer.logic.PadActionType.MOVE,
                                    move.cursorDx,
                                    move.cursorDy,
                                ),
                            ),
                        )
                    }
                    else -> Unit
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                wheel.onUp()
                wheelActive = false
                sidebar?.setActive(false)
                return true
            }
        }
        return true
    }

    private fun handlePad(event: MotionEvent): Boolean {
        val sample = sampleFrom(event)
        PointerRuntime.service?.let { service ->
            recognizer.setDragArmEnabled(service.dragArmEnabled())
        }
        val actions = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scheduleHolds()
                recognizer.onDown(sample)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelHolds()
                recognizer.onPointerDown(sample)
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = recognizer.onMove(sample)
                if (moved.any { it.type == app.dexpointer.logic.PadActionType.MOVE || it.type == app.dexpointer.logic.PadActionType.DRAG_START }) {
                    cancelHolds()
                }
                moved
            }
            MotionEvent.ACTION_POINTER_UP -> recognizer.onPointerUp(sample)
            MotionEvent.ACTION_UP -> {
                cancelHolds()
                recognizer.onUp(sample)
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelHolds()
                recognizer.onCancel()
            }
            else -> emptyList()
        }
        if (actions.isNotEmpty()) {
            PointerRuntime.service?.handlePadActions(actions)
        }
        return true
    }

    private fun scheduleHolds() {
        cancelHolds()
        handler.postDelayed(dragReadyRunnable, recognizer.dragHoldDelayMs())
        handler.postDelayed(rightClickRunnable, recognizer.rightClickDelayMs())
    }

    private fun cancelHolds() {
        handler.removeCallbacks(dragReadyRunnable)
        handler.removeCallbacks(rightClickRunnable)
    }

    private fun inSidebar(x: Float): Boolean {
        return if (sidebarSide == SidebarSide.LEFT) x <= sidebarWidthPx else x >= width - sidebarWidthPx
    }

    private fun updateGestureExclusion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || width == 0 || height == 0) return
        val rect = if (sidebarSide == SidebarSide.LEFT) {
            Rect(0, 0, sidebarWidthPx, height)
        } else {
            Rect(width - sidebarWidthPx, 0, width, height)
        }
        systemGestureExclusionRects = listOf(rect)
    }

    private fun sampleFrom(event: MotionEvent): PadSample {
        var sumX = 0f
        var sumY = 0f
        val count = event.pointerCount
        for (i in 0 until count) {
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val span = if (count >= 2) {
            val dx = event.getX(0) - event.getX(1)
            val dy = event.getY(0) - event.getY(1)
            kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        } else {
            0f
        }
        return PadSample(
            pointerCount = count,
            x = sumX / count,
            y = sumY / count,
            span = span,
            timeMs = event.eventTime,
        )
    }
}
