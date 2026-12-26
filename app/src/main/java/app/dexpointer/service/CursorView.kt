package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import app.dexpointer.logic.PointerSettings

/**
 * Original arrow pointer modeled on the usual desktop/DeX cursor:
 * filled arrow, contrasting outline, tip as the hotspot.
 */
class CursorView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = PointerSettings.DEFAULT_CURSOR_COLOR
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = PointerSettings.DEFAULT_CURSOR_OUTLINE
    }
    private val path = Path()
    private var pressed = false

    fun setCursorColor(color: Int) {
        fill.color = color
        stroke.color = if (color == PointerSettings.DEFAULT_CURSOR_COLOR) {
            PointerSettings.DEFAULT_CURSOR_OUTLINE
        } else {
            contrastingOutline(color)
        }
        invalidate()
    }

    fun setPressedState(pressed: Boolean) {
        this.pressed = pressed
        invalidate()
    }

    /** Tip of the arrow, in view pixels. The overlay window is shifted so this point is the click hotspot. */
    fun hotspotX(): Float = width * HOTSPOT_X_FRACTION
    fun hotspotY(): Float = height * HOTSPOT_Y_FRACTION

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        stroke.strokeWidth = (w * 0.07f).coerceIn(1.6f, 3.4f)
        path.reset()
        // Tip at the hotspot, then the classic arrow body and tail.
        path.moveTo(w * 0.08f, h * 0.05f)
        path.lineTo(w * 0.08f, h * 0.78f)
        path.lineTo(w * 0.28f, h * 0.60f)
        path.lineTo(w * 0.42f, h * 0.92f)
        path.lineTo(w * 0.54f, h * 0.86f)
        path.lineTo(w * 0.39f, h * 0.55f)
        path.lineTo(w * 0.68f, h * 0.55f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
        if (pressed) {
            stroke.alpha = 180
            canvas.drawCircle(w * 0.16f, h * 0.16f, w * 0.08f, stroke)
            stroke.alpha = 255
        }
    }

    private fun contrastingOutline(color: Int): Int {
        val luminance = 0.299 * ((color shr 16) and 0xFF) +
            0.587 * ((color shr 8) and 0xFF) +
            0.114 * (color and 0xFF)
        return if (luminance > 160) PointerSettings.DEFAULT_CURSOR_OUTLINE else 0xFFFFFFFF.toInt()
    }

    companion object {
        const val HOTSPOT_X_FRACTION = 0.08f
        const val HOTSPOT_Y_FRACTION = 0.05f
    }
}
