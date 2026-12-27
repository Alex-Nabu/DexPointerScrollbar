package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.BottomEdgeReveal
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.TaskbarIconMatcher

/**
 * Reveals a hidden DeX taskbar when the cursor reaches the bottom edge.
 *
 * The swipe stays in the far bottom-right corner, away from Firefox's
 * bottom-left tabs gesture and from the center of a fullscreen video. If the
 * taskbar is already visible, the cursor move does nothing.
 */
class BottomEdgeRevealController(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
) {
    private val trigger = BottomEdgeReveal()

    fun reset() {
        trigger.reset()
    }

    fun onCursor(
        cursor: CursorPoint,
        bounds: DisplayBounds,
        displayId: Int,
        blocked: Boolean,
    ) {
        val external = displayId != Display.DEFAULT_DISPLAY
        val fired = trigger.onCursor(
            y = cursor.y,
            height = bounds.height,
            nowMs = SystemClock.uptimeMillis(),
            enabled = external && !blocked,
        )
        if (!fired) return
        if (taskbarVisible(displayId, bounds.height.toInt())) {
            Log.i(TAG, "bottom edge reached; taskbar already visible on display $displayId")
            return
        }
        gestures.revealHiddenTaskbarSwipe(displayId, bounds.width, bounds.height)
        Log.i(TAG, "bottom edge reveal swipe on display $displayId")
    }

    private fun taskbarVisible(displayId: Int, displayHeight: Int): Boolean {
        val windows = windowsOn(displayId)
        return windows.any { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
            val bounds = Rect()
            window.getBoundsInScreen(bounds)
            val rootPackage = window.root?.packageName?.toString()
            TaskbarIconMatcher.isTaskbarWindow(
                systemWindow = true,
                bottom = bounds.bottom,
                height = bounds.height(),
                displayHeight = displayHeight,
                rootPackage = rootPackage,
            ) && (
                (bounds.bottom >= displayHeight - 8 && bounds.height() in 24..160) ||
                    rootPackage == TaskbarIconMatcher.LAUNCHER_PACKAGE
                )
        }
    }

    private fun windowsOn(displayId: Int): List<AccessibilityWindowInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
    }

    companion object {
        const val TAG = "DexPointerBottom"
    }
}
