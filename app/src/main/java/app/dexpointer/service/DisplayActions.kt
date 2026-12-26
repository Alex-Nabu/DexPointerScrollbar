package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.DisplayActionLabels
import app.dexpointer.logic.WindowBar

/**
 * Sends Back, Home, Recents, Close, and Apps to the display the cursor is on.
 * [AccessibilityService.performGlobalAction] has no display id and always hits
 * the phone, so an external DeX display uses that display's own controls and
 * display-targeted gestures.
 */
class DisplayActions(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
    private val handler: Handler,
) {
    lateinit var windowBar: WindowBarController

    fun perform(action: DisplayAction, displayId: Int, displayWidth: Float, displayHeight: Float): Boolean {
        return try {
            performUnsafe(action, displayId, displayWidth, displayHeight)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Display action $action failed on display $displayId", error)
            gestures.reset("display action")
            false
        }
    }

    private fun performUnsafe(
        action: DisplayAction,
        displayId: Int,
        displayWidth: Float,
        displayHeight: Float,
    ): Boolean {
        if (displayId == Display.DEFAULT_DISPLAY) {
            return performOnPhone(action)
        }
        if (action == DisplayAction.CLOSE) {
            return closeTopWindow(displayId, displayHeight.toInt())
        }
        if (clickSystemControl(action, displayId, displayHeight.toInt())) return true
        if (action == DisplayAction.HOME && launchHome(displayId)) return true
        if (action == DisplayAction.BACK) {
            gestures.backSwipe(displayId, displayWidth, displayHeight)
            return true
        }
        if (action == DisplayAction.RECENTS) {
            gestures.edgeSwipe(
                top = false,
                displayId = displayId,
                width = displayWidth,
                height = displayHeight,
                anchorX = displayWidth / 2f,
            )
            handler.postDelayed({
                val clicked = runCatching {
                    clickSystemControl(DisplayAction.RECENTS, displayId, displayHeight.toInt())
                }.getOrDefault(false)
                if (!clicked) gestures.recentsSwipe(displayId, displayWidth, displayHeight)
            }, 450L)
            return true
        }
        Log.i(TAG, "No DeX control found for $action on display $displayId")
        return false
    }

    private fun performOnPhone(action: DisplayAction): Boolean {
        if (action == DisplayAction.CLOSE) {
            return closeTopWindow(Display.DEFAULT_DISPLAY, 0)
        }
        val global = when (action) {
            DisplayAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            DisplayAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            DisplayAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            DisplayAction.ALL_APPS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS
                } else {
                    AccessibilityService.GLOBAL_ACTION_RECENTS
                }
            }
            DisplayAction.CLOSE -> return false
        }
        return service.performGlobalAction(global)
    }

    private fun closeTopWindow(displayId: Int, displayHeight: Int): Boolean {
        val windows = windowsOn(displayId)
            .filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
        val target = windows.firstOrNull { it.isFocused && it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            ?: windows.firstOrNull { it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            ?: windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            ?: windows.firstOrNull { it.isFocused }
        val root = target?.root ?: return false
        val close = findClose(root, displayHeight, depth = 0) ?: return dismiss(root)
        return click(close, displayId)
    }

    private fun findClose(node: AccessibilityNodeInfo, displayHeight: Int, depth: Int): AccessibilityNodeInfo? {
        if (depth > 24) return null
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val labelMatch = DisplayActionLabels.matches(
            DisplayAction.CLOSE,
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName,
        )
        val inCaption = displayHeight <= 0 || bounds.top <= (displayHeight * 0.18f).toInt().coerceAtLeast(64)
        if (labelMatch && inCaption && (node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK })) {
            return node
        }
        for (i in node.childCount - 1 downTo 0) {
            val child = node.getChild(i) ?: continue
            val found = findClose(child, displayHeight, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun dismiss(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.actionList.any { it.id == AccessibilityNodeInfo.ACTION_DISMISS } &&
                current.performAction(AccessibilityNodeInfo.ACTION_DISMISS)
            ) {
                return true
            }
            current = current.parent
        }
        return false
    }

    /**
     * Leaves fullscreen or shows the window bar. The button may use Back as a
     * last fallback. The top-edge trigger calls [WindowBarController] directly
     * and does not send Back.
     */
    fun showWindowBar(displayId: Int, displayWidth: Float, displayHeight: Float): Boolean {
        return windowBar.exitFullscreen(
            displayId = displayId,
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            allowBack = true,
            reason = "button",
        )
    }

    fun expandCaption(displayId: Int): Boolean {
        return try {
            val windows = windowsOn(displayId)
            val caption = findCaption(windows) { text, description, viewId ->
                WindowBar.isCaptionChrome(text, description, viewId)
            } ?: return false
            if (caption.performAction(AccessibilityNodeInfo.ACTION_EXPAND)) return true
            caption.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Caption expand failed on display $displayId", error)
            false
        }
    }

    private fun findCaption(
        windows: List<AccessibilityWindowInfo>,
        match: (String?, String?, String?) -> Boolean,
    ): AccessibilityNodeInfo? {
        val ordered = windows.sortedByDescending { window ->
            window.type == AccessibilityWindowInfo.TYPE_WINDOW_CONTROL ||
                window.type == AccessibilityWindowInfo.TYPE_SYSTEM
        }
        for (window in ordered) {
            val root = window.root ?: continue
            val hit = findCaptionNode(root, match, depth = 0)
            if (hit != null) return hit
        }
        return null
    }

    private fun findCaptionNode(
        node: AccessibilityNodeInfo,
        match: (String?, String?, String?) -> Boolean,
        depth: Int,
    ): AccessibilityNodeInfo? {
        if (depth > 24) return null
        if (match(node.text?.toString(), node.contentDescription?.toString(), node.viewIdResourceName)) {
            if (node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) {
                return node
            }
            var parent = node.parent
            var hops = 0
            while (parent != null && hops < 4) {
                if (parent.isClickable || parent.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) {
                    return parent
                }
                parent = parent.parent
                hops++
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findCaptionNode(child, match, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun clickSystemControl(action: DisplayAction, displayId: Int, displayHeight: Int): Boolean {
        val windows = windowsOn(displayId)
        val ordered = windows
            .filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            .sortedByDescending { window ->
                window.type == AccessibilityWindowInfo.TYPE_SYSTEM
            }
        for (window in ordered) {
            val root = window.root ?: continue
            val systemWindow = window.type == AccessibilityWindowInfo.TYPE_SYSTEM
            val hit = findMatch(root, action, displayHeight, systemWindow, depth = 0)
            if (hit != null && click(hit, displayId)) return true
        }
        return false
    }

    private fun findMatch(
        node: AccessibilityNodeInfo,
        action: DisplayAction,
        displayHeight: Int,
        systemWindow: Boolean,
        depth: Int,
    ): AccessibilityNodeInfo? {
        if (depth > 24) return null
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val labelMatch = DisplayActionLabels.matches(
            action,
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName,
        )
        if (labelMatch && (systemWindow || DisplayActionLabels.inSystemBand(action, bounds.top, bounds.bottom, displayHeight))) {
            if (node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) {
                return node
            }
            var parent = node.parent
            var hops = 0
            while (parent != null && hops < 4) {
                if (parent.isClickable || parent.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) {
                    return parent
                }
                parent = parent.parent
                hops++
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findMatch(child, action, displayHeight, systemWindow, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo, displayId: Int): Boolean {
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        gestures.tap(bounds.exactCenterX(), bounds.exactCenterY(), displayId)
        return true
    }

    private fun launchHome(displayId: Int): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                options.launchDisplayId = displayId
            }
            service.startActivity(intent, options.toBundle())
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Home launch failed on display $displayId", error)
            false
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
        private const val TAG = "DexPointerActions"
    }
}
