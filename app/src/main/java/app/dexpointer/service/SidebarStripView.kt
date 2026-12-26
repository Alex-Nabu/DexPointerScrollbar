package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Visual scroll wheel on the phone trackpad. Touches are handled by the trackpad.
 */
class SidebarStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val groove = RectF()
    private var opacity = 0.7f
    private var active = false

    fun configure(opacity: Float) {
        this.opacity = opacity.coerceIn(0.15f, 1f)
        invalidate()
    }

    fun setActive(active: Boolean) {
        if (this.active == active) return
        this.active = active
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = width * 0.32f
        groove.set(inset, height * 0.06f, width - inset, height * 0.94f)
        val grooveColor = resolveColor(com.google.android.material.R.attr.colorPrimaryContainer, 0xFFD0E4F0.toInt())
        val markColor = resolveColor(com.google.android.material.R.attr.colorPrimary, 0xFF1B6B93.toInt())
        paint.color = grooveColor
        paint.alpha = ((if (active) 1f else opacity) * 220).toInt().coerceIn(40, 255)
        canvas.drawRoundRect(groove, width.toFloat(), width.toFloat(), paint)
        paint.color = markColor
        paint.alpha = ((if (active) 1f else opacity) * 255).toInt().coerceIn(50, 255)
        val cx = width / 2f
        var y = height * 0.14f
        val radius = width * 0.07f
        while (y < height * 0.88f) {
            canvas.drawCircle(cx, y, radius, paint)
            y += height * 0.06f
        }
    }

    private fun resolveColor(attr: Int, fallback: Int): Int {
        val value = android.util.TypedValue()
        return if (context.theme.resolveAttribute(attr, value, true)) value.data else fallback
    }
}
