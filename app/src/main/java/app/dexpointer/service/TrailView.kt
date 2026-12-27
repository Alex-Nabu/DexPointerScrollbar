package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import app.dexpointer.logic.CursorPoint

/**
 * Short fading trail behind the cursor. Optional, and off by default.
 */
class TrailView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF111111.toInt()
    }
    private val points = ArrayDeque<CursorPoint>()
    private var enabled = false

    fun setTrailEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) points.clear()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(
                if (enabled) RenderEffect.createBlurEffect(6f, 6f, Shader.TileMode.DECAL) else null,
            )
        }
        invalidate()
    }

    fun setColor(color: Int) {
        paint.color = color
        invalidate()
    }

    fun add(point: CursorPoint) {
        if (!enabled) return
        points.addLast(point)
        while (points.size > MAX_POINTS) points.removeFirst()
        invalidate()
    }

    fun clear() {
        if (points.isEmpty()) return
        points.clear()
        invalidate()
    }

    fun stop() {
        if (!enabled || points.isEmpty()) return
        points.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!enabled || points.size < 2) return
        val last = points.size - 1
        points.forEachIndexed { index, point ->
            val t = (index + 1).toFloat() / (last + 1).toFloat()
            paint.alpha = (28 + 90 * t).toInt().coerceIn(0, 140)
            canvas.drawCircle(point.x, point.y, 3.5f + 5f * t, paint)
        }
        paint.alpha = 255
    }

    companion object {
        private const val MAX_POINTS = 8
    }
}
