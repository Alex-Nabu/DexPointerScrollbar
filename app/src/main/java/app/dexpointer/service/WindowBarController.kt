package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.WindowBar

/**
 * Leaves DeX fullscreen or brings the window caption back.
 *
 * Strategies, in order:
 * 1. Click an exposed exit, restore, or maximize/restore caption control.
 * 2. Ask caption nodes to expand or show themselves.
 * 3. Long-click the maximize control and click Restore or Exit in that menu.
 * 4. Swipe down from the top edge to reveal the DeX caption.
 * 5. Swipe farther down from y = 0 to reveal immersive system bars, then click again.
 * 6. For the button only, send Back on the cursor display.
 *
 * Mouse hover injection is not used. A normal install cannot send SOURCE_MOUSE.
 */
class WindowBarController(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
    private val handler: Handler,
    private val displayBack: (displayId: Int, width: Float, height: Float) -> Boolean,
) {
    private var generation = 0

    fun windowFillsDisplay(displayId: Int, displayWidth: Float, displayHeight: Float): Boolean {
        val window = targetApplicationWindow(displayId) ?: return false
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        return WindowBar.windowFillsDisplay(
            left = bounds.left.toFloat(),
            top = bounds.top.toFloat(),
            right = bounds.right.toFloat(),
            bottom = bounds.bottom.toFloat(),
            displayWidth = displayWidth,
            displayHeight = displayHeight,
        )
    }

    fun exitFullscreen(
        displayId: Int,
        displayWidth: Float,
        displayHeight: Float,
        allowBack: Boolean,
        reason: String,
        anchorX: Float = displayWidth / 2f,
    ): Boolean {
        return try {
            generation += 1
            val token = generation
            dump(displayId, displayWidth, displayHeight, reason)
            val fills = windowFillsDisplay(displayId, displayWidth, displayHeight)
            Log.i(TAG, "Exit fullscreen on display $displayId fills=$fills allowBack=$allowBack reason=$reason")
            if (clickBestExit(displayId, fills, "initial click")) return true
            if (revealCaptionNodes(displayId)) {
                Log.i(TAG, "Caption node accepted expand or show-on-screen")
            }
            if (fills && longClickMaximize(displayId)) {
                handler.postDelayed({
                    if (token != generation) return@postDelayed
                    dump(displayId, displayWidth, displayHeight, "after maximize long-click")
                    if (clickBestExit(displayId, fills, "menu click")) return@postDelayed
                    startRevealSwipes(token, displayId, displayWidth, displayHeight, allowBack, fills, anchorX)
                }, MENU_WAIT_MS)
                return true
            }
            startRevealSwipes(token, displayId, displayWidth, displayHeight, allowBack, fills, anchorX)
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Exit fullscreen failed on display $displayId", error)
            gestures.reset("window bar")
            false
        }
    }

    private fun startRevealSwipes(
        token: Int,
        displayId: Int,
        displayWidth: Float,
        displayHeight: Float,
        allowBack: Boolean,
        fills: Boolean,
        anchorX: Float,
    ) {
        Log.i(TAG, "Caption swipe from the top edge on display $displayId")
        gestures.topCaptionSwipe(displayId, displayWidth, displayHeight, anchorX)
        handler.postDelayed({
            if (token != generation) return@postDelayed
            dump(displayId, displayWidth, displayHeight, "after caption swipe")
            val stillFills = windowFillsDisplay(displayId, displayWidth, displayHeight)
            if (clickBestExit(displayId, stillFills || fills, "click after caption swipe")) return@postDelayed
            Log.i(TAG, "Immersive swipe from y=0 on display $displayId")
            gestures.immersiveBarSwipe(displayId, displayWidth, displayHeight, anchorX)
            handler.postDelayed({
                if (token != generation) return@postDelayed
                dump(displayId, displayWidth, displayHeight, "after immersive swipe")
                val fillsNow = windowFillsDisplay(displayId, displayWidth, displayHeight)
                if (clickBestExit(displayId, fillsNow || fills, "click after immersive swipe")) return@postDelayed
                if (allowBack && (fillsNow || fills)) {
                    val backed = displayBack(displayId, displayWidth, displayHeight)
                    Log.i(TAG, "Back fallback on display $displayId delivered=$backed")
                } else {
                    Log.i(TAG, "No caption control after reveal swipes on display $displayId")
                }
            }, REVEAL_WAIT_MS)
        }, REVEAL_WAIT_MS)
    }

    private fun clickBestExit(displayId: Int, windowFillsDisplay: Boolean, step: String): Boolean {
        val hit = findBestExit(displayId, windowFillsDisplay) ?: run {
            Log.i(TAG, "$step found no exit control on display $displayId")
            return false
        }
        val clicked = click(hit.node, displayId)
        Log.i(
            TAG,
            "$step priority=${hit.priority} clicked=$clicked text=${hit.node.text} " +
                "desc=${hit.node.contentDescription} id=${hit.node.viewIdResourceName}",
        )
        return clicked
    }

    private fun findBestExit(displayId: Int, windowFillsDisplay: Boolean): CaptionHit? {
        var best: CaptionHit? = null
        for (window in orderedWindows(displayId)) {
            val root = window.root ?: continue
            val hit = findBestNode(root, windowFillsDisplay, depth = 0)
            if (hit != null && (best == null || hit.priority > best.priority)) {
                best = hit
            }
        }
        return best
    }

    private fun findBestNode(
        node: AccessibilityNodeInfo,
        windowFillsDisplay: Boolean,
        depth: Int,
    ): CaptionHit? {
        if (depth > 28) return null
        var best: CaptionHit? = null
        val priority = WindowBar.exitPriority(
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName,
            windowFillsDisplay,
        )
        if (priority > 0) {
            val clickable = clickableTarget(node)
            if (clickable != null) best = CaptionHit(clickable, priority)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val hit = findBestNode(child, windowFillsDisplay, depth + 1) ?: continue
            if (best == null || hit.priority > best.priority) best = hit
        }
        return best
    }

    private fun revealCaptionNodes(displayId: Int): Boolean {
        var revealed = false
        for (window in orderedWindows(displayId)) {
            val root = window.root ?: continue
            if (revealInTree(root, depth = 0)) revealed = true
        }
        return revealed
    }

    private fun revealInTree(node: AccessibilityNodeInfo, depth: Int): Boolean {
        if (depth > 28) return false
        var revealed = false
        if (WindowBar.isCaptionChrome(
                node.text?.toString(),
                node.contentDescription?.toString(),
                node.viewIdResourceName,
            )
        ) {
            if (node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_EXPAND } &&
                node.performAction(AccessibilityNodeInfo.ACTION_EXPAND)
            ) {
                revealed = true
            }
            val show = AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN
            if (node.actionList.any { it.id == show.id } && node.performAction(show.id)) {
                revealed = true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (revealInTree(child, depth + 1)) revealed = true
        }
        return revealed
    }

    private fun longClickMaximize(displayId: Int): Boolean {
        val node = findMaximizeNode(displayId) ?: return false
        val target = clickableTarget(node) ?: node
        val longClicked = target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        Log.i(
            TAG,
            "Maximize long-click delivered=$longClicked id=${target.viewIdResourceName} " +
                "desc=${target.contentDescription}",
        )
        return longClicked
    }

    private fun findMaximizeNode(displayId: Int): AccessibilityNodeInfo? {
        for (window in orderedWindows(displayId)) {
            val root = window.root ?: continue
            val hit = findMaximizeInTree(root, depth = 0)
            if (hit != null) return hit
        }
        return null
    }

    private fun findMaximizeInTree(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 28) return null
        if (WindowBar.isMaximizeButton(
                node.text?.toString(),
                node.contentDescription?.toString(),
                node.viewIdResourceName,
            ) && !WindowBar.isClose(
                node.text?.toString(),
                node.contentDescription?.toString(),
                node.viewIdResourceName,
            )
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val hit = findMaximizeInTree(child, depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun clickableTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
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

    private fun dump(displayId: Int, displayWidth: Float, displayHeight: Float, reason: String) {
        val windows = windowsOn(displayId)
        Log.i(
            TAG,
            "Dump $reason display=$displayId size=${displayWidth.toInt()}x${displayHeight.toInt()} " +
                "windows=${windows.size}",
        )
        windows.forEachIndexed { index, window ->
            val bounds = Rect()
            window.getBoundsInScreen(bounds)
            Log.i(
                TAG,
                "Window[$index] type=${windowType(window.type)} focused=${window.isFocused} " +
                    "active=${window.isActive} bounds=$bounds title=${window.title} root=${window.root != null}",
            )
            val root = window.root ?: return@forEachIndexed
            dumpInteresting(root, depth = 0, logged = intArrayOf(0))
        }
    }

    private fun dumpInteresting(node: AccessibilityNodeInfo, depth: Int, logged: IntArray) {
        if (depth > 28 || logged[0] >= MAX_DUMP_NODES) return
        val text = node.text?.toString()
        val description = node.contentDescription?.toString()
        val viewId = node.viewIdResourceName
        if (WindowBar.isCaptionChrome(text, description, viewId) ||
            WindowBar.isClose(text, description, viewId) ||
            WindowBar.isMaximizeButton(text, description, viewId)
        ) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val actions = node.actionList.joinToString(",") { it.id.toString() }
            Log.i(
                TAG,
                "Node text=$text desc=$description id=$viewId clickable=${node.isClickable} " +
                    "bounds=$bounds actions=$actions",
            )
            logged[0] += 1
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            dumpInteresting(child, depth + 1, logged)
        }
    }

    private fun targetApplicationWindow(displayId: Int): AccessibilityWindowInfo? {
        val windows = windowsOn(displayId)
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        return windows.firstOrNull { it.isFocused }
            ?: windows.firstOrNull { it.isActive }
            ?: windows.firstOrNull()
    }

    private fun orderedWindows(displayId: Int): List<AccessibilityWindowInfo> {
        return windowsOn(displayId)
            .filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            .sortedByDescending { window ->
                when {
                    isWindowControl(window) -> 3
                    window.type == AccessibilityWindowInfo.TYPE_SYSTEM -> 2
                    window.isFocused || window.isActive -> 1
                    else -> 0
                }
            }
    }

    private fun isWindowControl(window: AccessibilityWindowInfo): Boolean {
        return Build.VERSION.SDK_INT >= 36 &&
            window.type == AccessibilityWindowInfo.TYPE_WINDOW_CONTROL
    }

    private fun windowType(type: Int): String = when (type) {
        AccessibilityWindowInfo.TYPE_APPLICATION -> "application"
        AccessibilityWindowInfo.TYPE_SYSTEM -> "system"
        AccessibilityWindowInfo.TYPE_INPUT_METHOD -> "ime"
        AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY -> "overlay"
        else -> if (Build.VERSION.SDK_INT >= 36 && type == AccessibilityWindowInfo.TYPE_WINDOW_CONTROL) {
            "window_control"
        } else {
            type.toString()
        }
    }

    private fun windowsOn(displayId: Int): List<AccessibilityWindowInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
    }

    private data class CaptionHit(
        val node: AccessibilityNodeInfo,
        val priority: Int,
    )

    companion object {
        const val TAG = "DexPointerWin"
        private const val MENU_WAIT_MS = 350L
        private const val REVEAL_WAIT_MS = 420L
        private const val MAX_DUMP_NODES = 40
    }
}
