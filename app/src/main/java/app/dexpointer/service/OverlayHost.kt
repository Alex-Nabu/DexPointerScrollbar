package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.PointerSettings

class OverlayHost(
    private val service: AccessibilityService,
) {
    private var windowManager: WindowManager? = null
    private var cursorView: CursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var attachedDisplayId: Int = Display.INVALID_DISPLAY
    private var density = 1f
    private var lastCursor = CursorPoint(0f, 0f)

    val displayId: Int get() = attachedDisplayId

    fun attach(display: Display, settings: PointerSettings, cursor: CursorPoint) {
        detach()
        val displayContext = service.createDisplayContext(display)
        val wm = displayContext.getSystemService(WindowManager::class.java)
        density = displayContext.resources.displayMetrics.density
        windowManager = wm
        attachedDisplayId = display.displayId

        val cursorSize = (settings.cursorSizeDp * density).toInt().coerceAtLeast(16)
        val pointerView = CursorView(displayContext).apply {
            setCursorColor(settings.cursorColor)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        lastCursor = cursor
        val cursorLp = overlayParams(cursorSize, cursorSize).apply {
            gravity = Gravity.TOP or Gravity.START
            placeAtHotspot(this, cursor, cursorSize)
        }
        addSafely(wm, pointerView, cursorLp)
        cursorView = pointerView
        cursorParams = cursorLp
        setVisible(settings.pointerVisible)
    }

    fun setPointerKind(kind: PointerKind) {
        val view = cursorView ?: return
        if (view.pointerKind() == kind) return
        view.setPointerKind(kind)
        moveCursor(lastCursor)
    }

    fun moveCursor(point: CursorPoint) {
        val view = cursorView ?: return
        val params = cursorParams ?: return
        val wm = windowManager ?: return
        lastCursor = point
        placeAtHotspot(params, point, params.width)
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "Cursor move failed", it) }
    }

    fun setPressed(pressed: Boolean) {
        cursorView?.setPressedState(pressed)
    }

    fun setVisible(visible: Boolean) {
        cursorView?.visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
    }

    fun applySettings(settings: PointerSettings) {
        cursorView?.setCursorColor(settings.cursorColor)
        val wm = windowManager ?: return
        val cursorSize = (settings.cursorSizeDp * density).toInt().coerceAtLeast(16)
        cursorParams?.let { params ->
            params.width = cursorSize
            params.height = cursorSize
            placeAtHotspot(params, lastCursor, cursorSize)
            cursorView?.let { runCatching { wm.updateViewLayout(it, params) } }
        }
        setVisible(settings.pointerVisible)
    }

    fun detach() {
        val wm = windowManager
        cursorView?.let { view -> runCatching { wm?.removeViewImmediate(view) } }
        cursorView = null
        cursorParams = null
        windowManager = null
        attachedDisplayId = Display.INVALID_DISPLAY
    }

    private fun placeAtHotspot(params: WindowManager.LayoutParams, point: CursorPoint, size: Int) {
        val view = cursorView
        val hx = view?.hotspotXFraction() ?: CursorView.ARROW_HOTSPOT_X
        val hy = view?.hotspotYFraction() ?: CursorView.ARROW_HOTSPOT_Y
        params.x = (point.x - size * hx).toInt()
        params.y = (point.y - size * hy).toInt()
    }

    private fun addSafely(wm: WindowManager, view: android.view.View, params: WindowManager.LayoutParams) {
        try {
            wm.addView(view, params)
        } catch (error: RuntimeException) {
            Log.e(TAG, "Unable to add overlay on display $attachedDisplayId", error)
        }
    }

    private fun overlayParams(width: Int, height: Int): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setFitInsetsTypes(0)
            }
            title = "DeX Pointer"
        }
    }

    companion object {
        private const val TAG = "DexPointerOverlay"
    }
}
