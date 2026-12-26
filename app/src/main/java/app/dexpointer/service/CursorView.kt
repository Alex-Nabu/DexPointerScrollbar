package app.dexpointer.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import app.dexpointer.logic.CursorStyle
import app.dexpointer.logic.PointerSettings

enum class PointerKind {
    ARROW,
    HAND,
    TEXT,
    RESIZE_EW,
    RESIZE_NS,
    RESIZE_NWSE,
    RESIZE_NESW,
}

/**
 * Two pointer styles:
 * - ARROW: thick tailless arrow head, black with a white outline by default.
 * - DOT: circle with a soft shadow. Hover grows the ring.
 * Over links and clickable items the arrow becomes a pointing hand, and the
 * dot grows a second ring.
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
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x66000000
    }
    private val path = Path()
    private var pressed = false
    private var kind = PointerKind.ARROW
    private var style = CursorStyle.ARROW
    private var hovering = false

    fun setCursorColor(color: Int) {
        fill.color = color
        stroke.color = if (color == PointerSettings.DEFAULT_CURSOR_COLOR) {
            PointerSettings.DEFAULT_CURSOR_OUTLINE
        } else {
            contrastingOutline(color)
        }
        invalidate()
    }

    fun setCursorStyle(style: CursorStyle) {
        if (this.style == style) return
        this.style = style
        invalidate()
    }

    fun cursorStyle(): CursorStyle = style

    fun setPressedState(pressed: Boolean) {
        this.pressed = pressed
        invalidate()
    }

    fun setPointerKind(kind: PointerKind) {
        val nextHover = kind == PointerKind.HAND
        if (this.kind == kind && hovering == nextHover) return
        this.kind = kind
        hovering = nextHover
        invalidate()
    }

    fun pointerKind(): PointerKind = kind

    fun hotspotXFraction(): Float = when {
        kind.isCentered() -> DOT_HOTSPOT
        style == CursorStyle.DOT -> DOT_HOTSPOT
        kind == PointerKind.HAND -> HAND_HOTSPOT_X
        else -> ARROW_HOTSPOT_X
    }

    fun hotspotYFraction(): Float = when {
        kind.isCentered() -> DOT_HOTSPOT
        style == CursorStyle.DOT -> DOT_HOTSPOT
        kind == PointerKind.HAND -> HAND_HOTSPOT_Y
        else -> ARROW_HOTSPOT_Y
    }

    private fun PointerKind.isCentered(): Boolean {
        return this == PointerKind.TEXT ||
            this == PointerKind.RESIZE_EW ||
            this == PointerKind.RESIZE_NS ||
            this == PointerKind.RESIZE_NWSE ||
            this == PointerKind.RESIZE_NESW
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        stroke.strokeWidth = (w * 0.08f).coerceIn(1.8f, 4.2f)
        if (kind == PointerKind.TEXT || kind.name.startsWith("RESIZE")) {
            drawHint(canvas, w, h)
        } else if (style == CursorStyle.DOT) {
            drawDot(canvas, w, h)
        } else if (kind == PointerKind.HAND) {
            path.reset()
            drawHand(w, h)
            canvas.drawPath(path, fill)
            canvas.drawPath(path, stroke)
        } else {
            path.reset()
            drawArrowHead(w, h)
            canvas.drawPath(path, fill)
            canvas.drawPath(path, stroke)
        }
        if (pressed) {
            stroke.alpha = 180
            canvas.drawCircle(w * hotspotXFraction(), h * hotspotYFraction(), w * 0.08f, stroke)
            stroke.alpha = 255
        }
    }

    private fun drawArrowHead(w: Float, h: Float) {
        // Chunky arrow head with no stem. Tip is the hotspot.
        path.moveTo(w * 0.10f, h * 0.08f)
        path.lineTo(w * 0.10f, h * 0.78f)
        path.lineTo(w * 0.34f, h * 0.58f)
        path.lineTo(w * 0.78f, h * 0.78f)
        path.close()
    }

    private fun drawDot(canvas: Canvas, w: Float, h: Float) {
        val cx = w * DOT_HOTSPOT
        val cy = h * DOT_HOTSPOT
        val radius = if (hovering) w * 0.30f else w * 0.22f
        canvas.drawCircle(cx + w * 0.04f, cy + h * 0.05f, radius, shadow)
        canvas.drawCircle(cx, cy, radius, fill)
        canvas.drawCircle(cx, cy, radius, stroke)
        if (hovering) {
            canvas.drawCircle(cx, cy, radius + w * 0.08f, stroke)
        }
    }

    private fun drawHand(w: Float, h: Float) {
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

    private fun drawHint(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val reach = w * if (style == CursorStyle.DOT) 0.34f else 0.40f
        stroke.strokeWidth = (w * 0.09f).coerceIn(2f, 4.6f)
        when (kind) {
            PointerKind.TEXT -> {
                drawBeam(canvas, cx, cy - reach, cx, cy + reach)
                drawBeam(canvas, cx - reach * 0.45f, cy - reach, cx + reach * 0.45f, cy - reach)
                drawBeam(canvas, cx - reach * 0.45f, cy + reach, cx + reach * 0.45f, cy + reach)
            }
            PointerKind.RESIZE_EW -> drawDoubleArrow(canvas, cx - reach, cy, cx + reach, cy)
            PointerKind.RESIZE_NS -> drawDoubleArrow(canvas, cx, cy - reach, cx, cy + reach)
            PointerKind.RESIZE_NWSE -> drawDoubleArrow(canvas, cx - reach, cy - reach, cx + reach, cy + reach)
            PointerKind.RESIZE_NESW -> drawDoubleArrow(canvas, cx + reach, cy - reach, cx - reach, cy + reach)
            else -> Unit
        }
        if (style == CursorStyle.DOT) {
            canvas.drawCircle(cx, cy, w * 0.08f, fill)
        }
    }

    private fun drawDoubleArrow(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        drawBeam(canvas, x1, y1, x2, y2)
        val dx = x2 - x1
        val dy = y2 - y1
        val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / len
        val uy = dy / len
        val head = len * 0.28f
        drawArrowHeadAt(canvas, x1, y1, -ux, -uy, head)
        drawArrowHeadAt(canvas, x2, y2, ux, uy, head)
    }

    private fun drawArrowHeadAt(canvas: Canvas, x: Float, y: Float, ux: Float, uy: Float, head: Float) {
        val px = -uy
        val py = ux
        path.reset()
        path.moveTo(x, y)
        path.lineTo(x - ux * head + px * head * 0.55f, y - uy * head + py * head * 0.55f)
        path.lineTo(x - ux * head - px * head * 0.55f, y - uy * head - py * head * 0.55f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }

    private fun drawBeam(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        canvas.drawLine(x1, y1, x2, y2, stroke)
        val inner = stroke.strokeWidth
        stroke.strokeWidth = (inner * 0.45f).coerceAtLeast(1.2f)
        val previous = stroke.color
        stroke.color = fill.color
        canvas.drawLine(x1, y1, x2, y2, stroke)
        stroke.color = previous
        stroke.strokeWidth = inner
    }

    private fun contrastingOutline(color: Int): Int {
        val luminance = 0.299 * ((color shr 16) and 0xFF) +
            0.587 * ((color shr 8) and 0xFF) +
            0.114 * (color and 0xFF)
        return if (luminance > 160) PointerSettings.DEFAULT_CURSOR_COLOR else PointerSettings.DEFAULT_CURSOR_OUTLINE
    }

    companion object {
        const val ARROW_HOTSPOT_X = 0.10f
        const val ARROW_HOTSPOT_Y = 0.08f
        const val DOT_HOTSPOT = 0.50f
        const val HAND_HOTSPOT_X = 0.52f
        const val HAND_HOTSPOT_Y = 0.06f
    }
}
