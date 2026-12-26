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
import app.dexpointer.logic.SidebarSide

class OverlayHost(
    private val service: AccessibilityService,
    private val onSidebarScroll: (Float) -> Unit,
    private val onSidebarHaptic: (Float) -> Unit,
) {
    private var windowManager: WindowManager? = null
    private var cursorView: CursorView? = null
    private var sidebarView: SidebarStripView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var sidebarParams: WindowManager.LayoutParams? = null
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
        val cursorLp = overlayParams(cursorSize, cursorSize, touchable = false).apply {
            gravity = Gravity.TOP or Gravity.START
            placeAtHotspot(this, cursor, cursorSize)
        }
        val sidebarWidth = (settings.sidebarWidthDp * density).toInt().coerceAtLeast(16)
        val sidebar = SidebarStripView(displayContext, onSidebarScroll, onSidebarHaptic).apply {
            configure(
                opacity = settings.sidebarOpacity,
                hapticIntensity = settings.hapticIntensity,
                hapticsEnabled = settings.hapticsEnabled,
                density = density,
            )
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        // The wheel is visual on the pointer display. It must not take touches,
        // or injected clicks and the cursor itself get stuck on the right edge.
        val sidebarLp = overlayParams(sidebarWidth, WindowManager.LayoutParams.MATCH_PARENT, touchable = false).apply {
            gravity = Gravity.TOP or if (settings.sidebarSide == SidebarSide.LEFT) Gravity.START else Gravity.END
            y = 0
        }
        addSafely(wm, sidebar, sidebarLp)
        sidebarView = sidebar
        sidebarParams = sidebarLp

        // Add the cursor last so it stays above the edge wheel.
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
        val visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        cursorView?.visibility = visibility
        sidebarView?.visibility = visibility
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
        sidebarView?.configure(
            opacity = settings.sidebarOpacity,
            hapticIntensity = settings.hapticIntensity,
            hapticsEnabled = settings.hapticsEnabled,
            density = density,
        )
        val sidebarWidth = (settings.sidebarWidthDp * density).toInt().coerceAtLeast(16)
        sidebarParams?.let { params ->
            params.width = sidebarWidth
            params.gravity = Gravity.TOP or if (settings.sidebarSide == SidebarSide.LEFT) Gravity.START else Gravity.END
            sidebarView?.let { runCatching { wm.updateViewLayout(it, params) } }
        }
        setVisible(settings.pointerVisible)
    }

    fun detach() {
        val wm = windowManager
        cursorView?.let { view -> runCatching { wm?.removeViewImmediate(view) } }
        sidebarView?.let { view -> runCatching { wm?.removeViewImmediate(view) } }
        cursorView = null
        sidebarView = null
        cursorParams = null
        sidebarParams = null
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

    private fun overlayParams(width: Int, height: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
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
