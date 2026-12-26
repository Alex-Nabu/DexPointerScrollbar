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
import app.dexpointer.logic.SidebarSide
import app.dexpointer.logic.TouchpadGestureRecognizer
import app.dexpointer.service.PointerRuntime
import app.dexpointer.service.SidebarStripView

class TrackpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var recognizer = TouchpadGestureRecognizer(slop)
    private var sidebar: SidebarStripView? = null
    private val longPressRunnable = Runnable {
        val actions = recognizer.onLongPressTimeout(android.os.SystemClock.uptimeMillis())
        PointerRuntime.service?.handlePadActions(actions)
    }

    fun bind(settings: PointerSettings) {
        sidebar?.let { removeView(it) }
        val density = resources.displayMetrics.density
        val strip = SidebarStripView(
            context = context,
            onScroll = { delta -> PointerRuntime.service?.scrollFromSidebar(delta) },
            onHaptic = { },
        ).apply {
            configure(
                opacity = settings.sidebarOpacity,
                hapticIntensity = settings.hapticIntensity,
                hapticsEnabled = settings.hapticsEnabled,
                density = density,
            )
        }
        val width = (settings.sidebarWidthDp * density).toInt().coerceAtLeast(16)
        val params = LayoutParams(width, LayoutParams.MATCH_PARENT).apply {
            gravity = if (settings.sidebarSide == SidebarSide.LEFT) {
                android.view.Gravity.START
            } else {
                android.view.Gravity.END
            }
        }
        addView(strip, params)
        sidebar = strip
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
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
