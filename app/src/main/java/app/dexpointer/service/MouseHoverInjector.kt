package app.dexpointer.service

import android.content.Context
import android.hardware.input.InputManager
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent

/**
 * Best-effort mouse hover injection.
 *
 * Maximized DeX caption reveal and hidden-taskbar reveal listen for
 * ACTION_HOVER_MOVE from SOURCE_MOUSE. A normal app does not hold
 * INJECT_EVENTS, and injectInputEvent is not a public SDK method, so this
 * path is probed at runtime and treated as unavailable when it fails.
 */
class MouseHoverInjector(context: Context) {
    private val inputManager = context.getSystemService(InputManager::class.java)
    private var unavailable = false
    private var downTime = 0L

    val lastFailure: String?
        get() = failure

    private var failure: String? = null

    fun hoverMove(displayId: Int, x: Float, y: Float): Boolean {
        return inject(displayId, MotionEvent.ACTION_HOVER_MOVE, x, y)
    }

    fun hoverEnter(displayId: Int, x: Float, y: Float): Boolean {
        downTime = SystemClock.uptimeMillis()
        return inject(displayId, MotionEvent.ACTION_HOVER_ENTER, x, y)
    }

    fun hoverExit(displayId: Int, x: Float, y: Float): Boolean {
        return inject(displayId, MotionEvent.ACTION_HOVER_EXIT, x, y)
    }

    /**
     * Best-effort middle click. Public accessibility gestures cannot send
     * BUTTON_TERTIARY, so this uses the same runtime mouse injection as hover.
     */
    fun middleClick(displayId: Int, x: Float, y: Float): Boolean {
        val down = injectButton(displayId, MotionEvent.ACTION_DOWN, x, y, MotionEvent.BUTTON_TERTIARY)
        val up = injectButton(displayId, MotionEvent.ACTION_UP, x, y, 0)
        return down && up
    }

    private fun inject(displayId: Int, action: Int, x: Float, y: Float): Boolean {
        if (unavailable) return false
        val now = SystemClock.uptimeMillis()
        if (downTime == 0L) downTime = now
        val event = mouseEvent(action, x, y, now) ?: return markUnavailable("mouse event")
        return try {
            setDisplayId(event, displayId)
            val method = InputManager::class.java.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType,
            )
            val injected = method.invoke(inputManager, event, 0) as? Boolean ?: false
            if (!injected) markUnavailable("injectInputEvent returned false")
            injected
        } catch (error: Throwable) {
            markUnavailable(error.javaClass.simpleName + ": " + (error.cause?.message ?: error.message))
        } finally {
            event.recycle()
        }
    }

    private fun injectButton(displayId: Int, action: Int, x: Float, y: Float, button: Int): Boolean {
        if (unavailable) return false
        val now = SystemClock.uptimeMillis()
        if (downTime == 0L) downTime = now
        val event = mouseEvent(action, x, y, now, button) ?: return markUnavailable("mouse event")
        return try {
            setDisplayId(event, displayId)
            val method = InputManager::class.java.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType,
            )
            val injected = method.invoke(inputManager, event, 0) as? Boolean ?: false
            if (!injected) markUnavailable("injectInputEvent returned false")
            injected
        } catch (error: Throwable) {
            markUnavailable(error.javaClass.simpleName + ": " + (error.cause?.message ?: error.message))
        } finally {
            event.recycle()
        }
    }

    private fun mouseEvent(action: Int, x: Float, y: Float, now: Long, button: Int = 0): MotionEvent? {
        return try {
            val props = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_MOUSE
            }
            val coords = MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
            }
            MotionEvent.obtain(
                downTime,
                now,
                action,
                1,
                arrayOf(props),
                arrayOf(coords),
                0,
                button,
                1f,
                1f,
                0,
                0,
                InputDevice.SOURCE_MOUSE,
                0,
            )
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to build mouse hover event", error)
            null
        }
    }

    private fun setDisplayId(event: MotionEvent, displayId: Int) {
        runCatching {
            MotionEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
                .invoke(event, displayId)
        }
    }

    private fun markUnavailable(reason: String): Boolean {
        unavailable = true
        failure = reason
        Log.i(TAG, "Mouse hover injection unavailable: $reason")
        return false
    }

    companion object {
        private const val TAG = "DexPointerHover"
    }
}
