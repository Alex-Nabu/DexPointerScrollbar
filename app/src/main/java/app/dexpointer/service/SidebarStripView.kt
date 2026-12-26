package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import app.dexpointer.logic.ScrollHapticMapper
import app.dexpointer.logic.ScrollMapping

/**
 * Edge scroll wheel. Dragging scrolls; a tap does nothing.
 */
class SidebarStripView(
    context: Context,
    private val onScroll: (Float) -> Unit,
    private val onHaptic: (Float) -> Unit,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val groove = RectF()
    private var lastY = 0f
    private var dragging = false
    private var mapper = ScrollHapticMapper(28f, 0.7f, true)
    private var opacity = 0.55f

    fun configure(opacity: Float, hapticIntensity: Float, hapticsEnabled: Boolean, density: Float) {
        this.opacity = opacity.coerceIn(0.15f, 1f)
        mapper = ScrollHapticMapper(22f * density, hapticIntensity, hapticsEnabled)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = width * 0.28f
        groove.set(inset, height * 0.08f, width - inset, height * 0.92f)
        paint.color = 0xFF101418.toInt()
        paint.alpha = (opacity * 180).toInt().coerceIn(30, 220)
        canvas.drawRoundRect(groove, width.toFloat(), width.toFloat(), paint)
        paint.color = 0xFFE8EEF2.toInt()
        paint.alpha = (opacity * 220).toInt().coerceIn(40, 255)
        val cx = width / 2f
        var y = height * 0.18f
        while (y < height * 0.84f) {
            canvas.drawCircle(cx, y, width * 0.08f, paint)
            y += height * 0.07f
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastY = event.y
                dragging = false
                mapper.reset()
                parent.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - lastY
                lastY = event.y
                if (!dragging && kotlin.math.abs(event.y - event.rawY) >= 0f) {
                    // rawY is unused; movement threshold is applied below.
                }
                if (kotlin.math.abs(dy) > 0.5f) {
                    dragging = true
                    onScroll(ScrollMapping.wheelDelta(dy))
                    val ticks = mapper.consume(dy)
                    if (ticks.isNotEmpty()) onHaptic(ticks.last().intensity)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A tap on the wheel does nothing.
                dragging = false
                mapper.reset()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
