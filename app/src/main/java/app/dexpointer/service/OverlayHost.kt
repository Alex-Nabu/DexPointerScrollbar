package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Choreographer
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import app.dexpointer.logic.CursorMotion
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.PointerSettings

class OverlayHost(
    private val service: AccessibilityService,
) {
    private var windowManager: WindowManager? = null
    private var root: FrameLayout? = null
    private var cursorView: CursorView? = null
    private var trailView: TrailView? = null
    private var rootParams: WindowManager.LayoutParams? = null
    private var attachedDisplayId: Int = Display.INVALID_DISPLAY
    private var density = 1f
    private var cursorSize = 24
    private var bounds = DisplayBounds(1f, 1f)
    private var lastCursor = CursorPoint(0f, 0f)
    private var visible = true
    private var drawnX = Float.NaN
    private var drawnY = Float.NaN
    private val motion = CursorMotion()
    private val choreographer = Choreographer.getInstance()
    private var framesRunning = false

    val displayId: Int get() = attachedDisplayId

    fun isAttached(): Boolean = root != null && windowManager != null

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!framesRunning) return
            if (!visible) {
                framesRunning = false
                return
            }
            val drawn = motion.sample(android.os.SystemClock.uptimeMillis(), bounds)
            placeCursor(drawn)
            trailView?.add(drawn)
            if (motion.settled(bounds)) {
                framesRunning = false
                trailView?.stop()
            } else {
                choreographer.postFrameCallback(this)
            }
        }
    }

    fun attach(display: Display, settings: PointerSettings, cursor: CursorPoint, displayBounds: DisplayBounds) {
        detach()
        val displayContext = service.createDisplayContext(display)
        val wm = displayContext.getSystemService(WindowManager::class.java)
        density = displayContext.resources.displayMetrics.density
        windowManager = wm
        attachedDisplayId = display.displayId
        bounds = displayBounds
        cursorSize = (settings.cursorSizeDp * density).toInt().coerceAtLeast(16)
        lastCursor = cursor
        motion.snap(cursor, android.os.SystemClock.uptimeMillis())
        drawnX = Float.NaN
        drawnY = Float.NaN

        val trail = TrailView(displayContext).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setTrailEnabled(settings.motionTrail)
            setColor(settings.cursorColor)
        }
        val pointerView = CursorView(displayContext).apply {
            setCursorColor(settings.cursorColor)
            setCursorStyle(settings.cursorStyle)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = FrameLayout.LayoutParams(cursorSize, cursorSize)
        }
        val container = FrameLayout(displayContext).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(trail, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(pointerView)
        }
        val params = overlayParams(displayBounds)
        root = container
        cursorView = pointerView
        trailView = trail
        rootParams = params
        applyRefreshRate(params, display)
        addSafely(wm, container, params)
        placeCursor(cursor)
        setVisible(settings.pointerVisible)
    }

    fun setPointerKind(kind: PointerKind) {
        val view = cursorView ?: return
        if (view.pointerKind() == kind) return
        view.setPointerKind(kind)
        placeCursor(motion.drawnPoint())
    }

    fun moveCursor(point: CursorPoint) {
        lastCursor = point
        motion.setTarget(point, android.os.SystemClock.uptimeMillis())
        if (visible) requestFrames()
    }

    fun setPressed(pressed: Boolean) {
        cursorView?.setPressedState(pressed)
    }

    fun setVisible(visible: Boolean) {
        if (this.visible == visible && root?.visibility == if (visible) View.VISIBLE else View.INVISIBLE) {
            if (visible) root?.alpha = 1f
            return
        }
        this.visible = visible
        val container = root ?: return
        container.animate().cancel()
        if (visible) {
            container.visibility = View.VISIBLE
            container.alpha = 0f
            container.animate().alpha(1f).setDuration(FADE_MS).start()
            placeCursor(motion.drawnPoint())
        } else {
            framesRunning = false
            choreographer.removeFrameCallback(frameCallback)
            trailView?.clear()
            container.animate().alpha(0f).setDuration(FADE_MS).withEndAction {
                if (!this.visible) {
                    container.visibility = View.INVISIBLE
                }
            }.start()
        }
    }

    fun applySettings(settings: PointerSettings) {
        cursorView?.setCursorColor(settings.cursorColor)
        cursorView?.setCursorStyle(settings.cursorStyle)
        trailView?.setColor(settings.cursorColor)
        trailView?.setTrailEnabled(settings.motionTrail)
        val nextSize = (settings.cursorSizeDp * density).toInt().coerceAtLeast(16)
        if (nextSize != cursorSize) {
            cursorSize = nextSize
            cursorView?.layoutParams = FrameLayout.LayoutParams(cursorSize, cursorSize)
            drawnX = Float.NaN
            drawnY = Float.NaN
            placeCursor(motion.drawnPoint())
        }
        setVisible(settings.pointerVisible)
    }

    fun detach() {
        framesRunning = false
        choreographer.removeFrameCallback(frameCallback)
        root?.animate()?.cancel()
        val wm = windowManager
        root?.let { view -> runCatching { wm?.removeViewImmediate(view) } }
        root = null
        cursorView = null
        trailView = null
        rootParams = null
        windowManager = null
        attachedDisplayId = Display.INVALID_DISPLAY
        visible = true
    }

    private fun requestFrames() {
        if (framesRunning || root == null || !visible) return
        framesRunning = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun placeCursor(point: CursorPoint) {
        val view = cursorView ?: return
        val hx = view.hotspotXFraction()
        val hy = view.hotspotYFraction()
        val x = point.x - cursorSize * hx
        val y = point.y - cursorSize * hy
        if (x == drawnX && y == drawnY) return
        drawnX = x
        drawnY = y
        view.translationX = x
        view.translationY = y
    }

    private fun addSafely(wm: WindowManager, view: View, params: WindowManager.LayoutParams) {
        try {
            wm.addView(view, params)
        } catch (error: RuntimeException) {
            Log.e(TAG, "Unable to add overlay on display $attachedDisplayId", error)
        }
    }

    private fun overlayParams(displayBounds: DisplayBounds): WindowManager.LayoutParams {
        // Full-screen and not touchable, so the cursor window never owns the
        // top or bottom edge strip that DeX uses to reveal the caption or taskbar.
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        return WindowManager.LayoutParams(
            displayBounds.width.toInt().coerceAtLeast(1),
            displayBounds.height.toInt().coerceAtLeast(1),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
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

    private fun applyRefreshRate(params: WindowManager.LayoutParams, display: Display) {
        val current = display.mode ?: return
        val best = display.supportedModes
            .filter { mode ->
                mode.physicalWidth == current.physicalWidth && mode.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: current
        params.preferredDisplayModeId = best.modeId
        params.preferredRefreshRate = best.refreshRate
    }

    companion object {
        private const val TAG = "DexPointerOverlay"
        private const val FADE_MS = 160L
    }
}
