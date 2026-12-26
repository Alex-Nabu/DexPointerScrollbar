package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.QuickAction
import app.dexpointer.logic.WindowBarMethod
import java.util.concurrent.Executors

/**
 * Runs a configurable trackpad button on the display the cursor is on.
 * Actions that the public accessibility APIs cannot target at DeX fail safely.
 */
class QuickActions(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
    private val displayActions: DisplayActions,
    private val mouse: MouseHoverInjector,
) {
    private val screenshotExecutor = Executors.newSingleThreadExecutor()

    fun perform(
        action: QuickAction,
        displayId: Int,
        cursorX: Float,
        cursorY: Float,
        displayWidth: Float,
        displayHeight: Float,
        togglePhoneKeyboard: () -> Unit,
        windowBarMethod: WindowBarMethod,
    ): Boolean {
        return try {
            when (action) {
                QuickAction.BACK -> displayActions.perform(DisplayAction.BACK, displayId, displayWidth, displayHeight)
                QuickAction.HOME -> displayActions.perform(DisplayAction.HOME, displayId, displayWidth, displayHeight)
                QuickAction.RECENTS -> displayActions.perform(DisplayAction.RECENTS, displayId, displayWidth, displayHeight)
                QuickAction.CLOSE -> displayActions.perform(DisplayAction.CLOSE, displayId, displayWidth, displayHeight)
                QuickAction.ZOOM_IN -> {
                    gestures.zoom(cursorX, cursorY, 1.25f, displayId, displayWidth, displayHeight)
                    true
                }
                QuickAction.ZOOM_OUT -> {
                    gestures.zoom(cursorX, cursorY, 0.8f, displayId, displayWidth, displayHeight)
                    true
                }
                QuickAction.NOTIFICATIONS -> notifications(displayId, displayWidth, displayHeight)
                QuickAction.SCREENSHOT -> screenshot(displayId)
                QuickAction.SCROLL_TOP -> scrollToTop(displayId, cursorX, cursorY, displayWidth, displayHeight)
                QuickAction.MIDDLE_CLICK -> middleClick(displayId, cursorX, cursorY)
                QuickAction.COPY -> editAction(displayId, AccessibilityNodeInfo.ACTION_COPY)
                QuickAction.PASTE -> editAction(displayId, AccessibilityNodeInfo.ACTION_PASTE)
                QuickAction.SELECT_ALL -> selectAll(displayId)
                QuickAction.LOCK_SCREEN -> {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                }
                QuickAction.TOGGLE_PHONE_KEYBOARD -> {
                    togglePhoneKeyboard()
                    true
                }
                QuickAction.SHOW_WINDOW_BAR -> gestures.showWindowBarSwipe(
                    displayId,
                    displayWidth,
                    displayHeight,
                    cursorX,
                    windowBarMethod,
                )
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Quick action $action failed on display $displayId", error)
            gestures.reset("quick action")
            false
        }
    }

    private fun notifications(displayId: Int, width: Float, height: Float): Boolean {
        if (displayId == Display.DEFAULT_DISPLAY) {
            return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
        }
        gestures.edgeSwipe(top = true, displayId = displayId, width = width, height = height, anchorX = width / 2f)
        return true
    }

    private fun screenshot(displayId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return displayId == Display.DEFAULT_DISPLAY &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
        service.takeScreenshot(
            displayId,
            screenshotExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val saved = runCatching { saveScreenshot(screenshot) }.getOrDefault(false)
                    screenshot.hardwareBuffer.close()
                    if (!saved) Log.w(TAG, "Screenshot captured but not saved")
                }

                override fun onFailure(errorCode: Int) {
                    Log.w(TAG, "Screenshot failed on display $displayId: $errorCode")
                    if (displayId == Display.DEFAULT_DISPLAY &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ) {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                    }
                }
            },
        )
        return true
    }

    private fun saveScreenshot(screenshot: ScreenshotResult): Boolean {
        val hardware = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace) ?: return false
        val bitmap = hardware.copy(Bitmap.Config.ARGB_8888, false) ?: return false
        val name = "dex-pointer-${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DeX Pointer")
            }
        }
        val uri = service.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        service.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        return true
    }

    private fun scrollToTop(
        displayId: Int,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ): Boolean {
        val node = nodeAt(displayId, x, y)
        var current = node
        while (current != null) {
            if (current.isScrollable) {
                var moved = false
                repeat(12) {
                    if (current?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true) {
                        moved = true
                    }
                }
                if (moved) return true
            }
            current = current.parent
        }
        gestures.scroll(x, y, 0f, -height.coerceAtLeast(240f), displayId, width, height)
        return true
    }

    private fun middleClick(displayId: Int, x: Float, y: Float): Boolean {
        if (mouse.middleClick(displayId, x, y)) return true
        val node = nodeAt(displayId, x, y) ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isLongClickable && current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                return true
            }
            current = current.parent
        }
        return false
    }

    private fun editAction(displayId: Int, action: Int): Boolean {
        val focused = focusedNode(displayId) ?: return false
        if (focused.performAction(action)) return true
        var parent = focused.parent
        var hops = 0
        while (parent != null && hops < 4) {
            if (parent.performAction(action)) return true
            parent = parent.parent
            hops++
        }
        return false
    }

    private fun selectAll(displayId: Int): Boolean {
        val focused = focusedNode(displayId) ?: return false
        val length = focused.text?.length ?: return false
        val args = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, length)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)
    }

    private fun focusedNode(displayId: Int): AccessibilityNodeInfo? {
        val windows = windowsOn(displayId)
        val root = windows.firstOrNull { it.isFocused }?.root
            ?: windows.firstOrNull { it.isActive }?.root
            ?: windows.firstOrNull()?.root
        return root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: root
    }

    private fun nodeAt(displayId: Int, x: Float, y: Float): AccessibilityNodeInfo? {
        val root = windowsOn(displayId)
            .filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            .let { windows ->
                windows.firstOrNull { it.isFocused } ?: windows.firstOrNull { it.isActive } ?: windows.firstOrNull()
            }?.root ?: return null
        return deepest(root, x.toInt(), y.toInt())
    }

    private fun deepest(node: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            val child = node.getChild(i) ?: continue
            val hit = deepest(child, x, y)
            if (hit != null) return hit
        }
        return node
    }

    private fun windowsOn(displayId: Int): List<AccessibilityWindowInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
    }

    companion object {
        private const val TAG = "DexPointerQuick"
    }
}
