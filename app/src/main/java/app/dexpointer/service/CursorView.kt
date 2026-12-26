package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import app.dexpointer.logic.PointerSettings

enum class PointerKind {
    ARROW,
    HAND,
}

/**
 * Original pointer art modeled on the current DeX mouse cursor:
 * black arrow or hand, white outline, hotspot at the tip.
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
    private var kind = PointerKind.ARROW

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

    fun setPointerKind(kind: PointerKind) {
        if (this.kind == kind) return
        this.kind = kind
        invalidate()
    }

    fun pointerKind(): PointerKind = kind

    fun hotspotXFraction(): Float = if (kind == PointerKind.HAND) HAND_HOTSPOT_X else ARROW_HOTSPOT_X
    fun hotspotYFraction(): Float = if (kind == PointerKind.HAND) HAND_HOTSPOT_Y else ARROW_HOTSPOT_Y

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        stroke.strokeWidth = (w * 0.07f).coerceIn(1.6f, 3.4f)
        path.reset()
        if (kind == PointerKind.HAND) {
            drawHand(w, h)
        } else {
            drawArrow(w, h)
        }
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
        if (pressed) {
            stroke.alpha = 180
            canvas.drawCircle(w * hotspotXFraction(), h * hotspotYFraction(), w * 0.08f, stroke)
            stroke.alpha = 255
        }
    }

    private fun drawArrow(w: Float, h: Float) {
        path.moveTo(w * 0.08f, h * 0.05f)
        path.lineTo(w * 0.08f, h * 0.78f)
        path.lineTo(w * 0.28f, h * 0.60f)
        path.lineTo(w * 0.42f, h * 0.92f)
        path.lineTo(w * 0.54f, h * 0.86f)
        path.lineTo(w * 0.39f, h * 0.55f)
        path.lineTo(w * 0.68f, h * 0.55f)
        path.close()
    }

    private fun drawHand(w: Float, h: Float) {
        // Pointing finger, with the fingertip at the hotspot.
        path.moveTo(w * 0.46f, h * 0.06f)
        path.cubicTo(w * 0.46f, h * 0.02f, w * 0.58f, h * 0.02f, w * 0.58f, h * 0.08f)
        path.lineTo(w * 0.58f, h * 0.40f)
        path.lineTo(w * 0.66f, h * 0.40f)
        path.lineTo(w * 0.66f, h * 0.20f)
        path.cubicTo(w * 0.66f, h * 0.14f, w * 0.78f, h * 0.14f, w * 0.78f, h * 0.22f)
        path.lineTo(w * 0.78f, h * 0.44f)
        path.lineTo(w * 0.86f, h * 0.46f)
        path.lineTo(w * 0.86f, h * 0.30f)
        path.cubicTo(w * 0.86f, h * 0.24f, w * 0.96f, h * 0.24f, w * 0.96f, h * 0.32f)
        path.lineTo(w * 0.94f, h * 0.62f)
        path.cubicTo(w * 0.98f, h * 0.70f, w * 0.96f, h * 0.82f, w * 0.86f, h * 0.92f)
        path.lineTo(w * 0.42f, h * 0.94f)
        path.cubicTo(w * 0.28f, h * 0.94f, w * 0.20f, h * 0.84f, w * 0.18f, h * 0.72f)
        path.lineTo(w * 0.12f, h * 0.56f)
        path.cubicTo(w * 0.08f, h * 0.48f, w * 0.16f, h * 0.42f, w * 0.24f, h * 0.48f)
        path.lineTo(w * 0.34f, h * 0.58f)
        path.lineTo(w * 0.34f, h * 0.16f)
        path.cubicTo(w * 0.34f, h * 0.08f, w * 0.46f, h * 0.08f, w * 0.46f, h * 0.06f)
        path.close()
    }

    private fun contrastingOutline(color: Int): Int {
        val luminance = 0.299 * ((color shr 16) and 0xFF) +
            0.587 * ((color shr 8) and 0xFF) +
            0.114 * (color and 0xFF)
        return if (luminance > 160) PointerSettings.DEFAULT_CURSOR_COLOR else PointerSettings.DEFAULT_CURSOR_OUTLINE
    }

    companion object {
        const val ARROW_HOTSPOT_X = 0.08f
        const val ARROW_HOTSPOT_Y = 0.05f
        const val HAND_HOTSPOT_X = 0.52f
        const val HAND_HOTSPOT_Y = 0.06f
    }
}
