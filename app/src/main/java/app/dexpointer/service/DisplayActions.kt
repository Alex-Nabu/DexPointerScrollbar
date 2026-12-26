package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.DisplayActionLabels

/**
 * Sends Back, Home, Recents, Notifications, and Apps to the display the
 * cursor is on. [AccessibilityService.performGlobalAction] has no display id
 * and always hits the phone, so an external DeX display is handled by
 * clicking that display's system controls, with a display-targeted Home
 * launch when the taskbar node is missing.
 */
class DisplayActions(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
) {
    fun perform(action: DisplayAction, displayId: Int, displayWidth: Float, displayHeight: Float): Boolean {
        if (displayId == Display.DEFAULT_DISPLAY) {
            return performOnPhone(action)
        }
        if (clickSystemControl(action, displayId, displayHeight.toInt())) return true
        if (action == DisplayAction.HOME && launchHome(displayId)) return true
        if (action == DisplayAction.NOTIFICATIONS) {
            gestures.edgeSwipe(
                top = true,
                displayId = displayId,
                width = displayWidth,
                height = displayHeight,
                anchorX = displayWidth / 2f,
            )
            return true
        }
        Log.i(TAG, "No DeX control found for $action on display $displayId")
        return false
    }

    private fun performOnPhone(action: DisplayAction): Boolean {
        val global = when (action) {
            DisplayAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            DisplayAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            DisplayAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            DisplayAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            DisplayAction.ALL_APPS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS
                } else {
                    AccessibilityService.GLOBAL_ACTION_RECENTS
                }
            }
        }
        return service.performGlobalAction(global)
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
