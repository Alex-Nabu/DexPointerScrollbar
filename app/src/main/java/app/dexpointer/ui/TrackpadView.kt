package app.dexpointer.ui

import android.content.Context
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
import app.dexpointer.service.PointerRuntime
import app.dexpointer.service.SidebarStripView
import kotlin.math.abs

class TrackpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var recognizer = TouchpadGestureRecognizer(slop)
    private var sidebar: SidebarStripView? = null
    private var sidebarSide = SidebarSide.RIGHT
    private var sidebarWidthPx = 0
    private var wheelTracking = false
    private var wheelScrolling = false
    private var wheelStartX = 0f
    private var wheelStartY = 0f
    private var wheelLastY = 0f
    private val longPressRunnable = Runnable {
        val actions = recognizer.onLongPressTimeout(android.os.SystemClock.uptimeMillis())
        PointerRuntime.service?.handlePadActions(actions)
    }

    fun bind(settings: PointerSettings) {
        sidebar?.let { removeView(it) }
        sidebarSide = settings.sidebarSide
        val density = resources.displayMetrics.density
        val strip = SidebarStripView(
            context = context,
            onScroll = { },
            onHaptic = { },
        ).apply {
            configure(
                opacity = settings.sidebarOpacity,
                hapticIntensity = settings.hapticIntensity,
                hapticsEnabled = settings.hapticsEnabled,
                density = density,
            )
            // The trackpad owns every touch so a finger that reaches the edge
            // can keep moving the cursor. The strip is only the wheel drawing.
            isClickable = false
            isFocusable = false
        }
        sidebarWidthPx = (settings.sidebarWidthDp * density).toInt().coerceAtLeast(16)
        val params = LayoutParams(sidebarWidthPx, LayoutParams.MATCH_PARENT).apply {
            gravity = if (settings.sidebarSide == SidebarSide.LEFT) {
                android.view.Gravity.START
            } else {
                android.view.Gravity.END
            }
        }
        addView(strip, params)
        sidebar = strip
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && inSidebar(event.x)) {
            wheelTracking = true
            wheelScrolling = false
            wheelStartX = event.x
            wheelStartY = event.y
            wheelLastY = event.y
            return true
        }
        if (wheelTracking) {
            return handleWheel(event)
        }
        return handlePad(event)
    }

    private fun handleWheel(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - wheelStartX
                val dy = event.y - wheelStartY
                if (!wheelScrolling && abs(dy) > slop && abs(dy) >= abs(dx)) {
                    wheelScrolling = true
                }
                if (!wheelScrolling && abs(dx) > slop && abs(dx) > abs(dy)) {
                    // A sideways drag that started on the wheel still moves the cursor.
                    wheelTracking = false
                    val down = MotionEvent.obtain(event)
                    down.action = MotionEvent.ACTION_DOWN
                    handlePad(down)
                    down.recycle()
                    return handlePad(event)
                }
                if (wheelScrolling) {
                    val step = event.y - wheelLastY
                    wheelLastY = event.y
                    PointerRuntime.service?.scrollFromSidebar(ScrollMapping.wheelDelta(step), step)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A tap on the wheel does nothing.
                wheelTracking = false
                wheelScrolling = false
                return true
            }
        }
        return true
    }

    private fun handlePad(event: MotionEvent): Boolean {
        val sample = sampleFrom(event)
        val actions = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(longPressRunnable)
                handler.postDelayed(longPressRunnable, recognizer.longPressDelayMs())
                recognizer.onDown(sample)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                handler.removeCallbacks(longPressRunnable)
                recognizer.onPointerDown(sample)
            }
            MotionEvent.ACTION_MOVE -> recognizer.onMove(sample)
            MotionEvent.ACTION_POINTER_UP -> recognizer.onPointerUp(sample)
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                recognizer.onUp(sample)
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                recognizer.onCancel()
            }
            else -> emptyList()
        }
        if (actions.isNotEmpty()) {
            PointerRuntime.service?.handlePadActions(actions)
        }
        return true
    }

    private fun inSidebar(x: Float): Boolean {
        return if (sidebarSide == SidebarSide.LEFT) x <= sidebarWidthPx else x >= width - sidebarWidthPx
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
