package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.TaskbarIcon
import app.dexpointer.logic.TaskbarIconMatcher
import app.dexpointer.logic.TaskbarSettle

/**
 * Leaves DeX fullscreen by clicking the active app's taskbar icon.
 *
 * When the taskbar is already visible, the icon is clicked twice about 40 ms
 * apart: the first click minimizes the app, and the second restores it out of
 * fullscreen. When immersive fullscreen has hidden the taskbar, a short
 * off-center bottom swipe reveals it. The click waits until the taskbar has
 * finished sliding on-screen, then clicks the icon once.
 * The visible cursor stays where the user left it.
 */
class TaskbarExit(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
    private val handler: Handler,
) {
    private var attempt = 0

    fun reset() {
        attempt += 1
        handler.removeCallbacksAndMessages(TOKEN)
    }

    fun exitFullscreen(displayId: Int, displayWidth: Float, displayHeight: Float) {
        reset()
        val token = attempt
        val windows = windowsOn(displayId)
        val active = activeApp(windows)
        val title = active?.title?.toString()
        val packageName = active?.root?.packageName?.toString()
        val appLabel = packageName?.let(::applicationLabel)
        val labels = TaskbarIconMatcher.labels(title, packageName, appLabel)
        Log.i(TAG, "active title=$title package=$packageName label=$appLabel display=$displayId")

        if (findTaskbar(windows, displayHeight.toInt()) != null) {
            Log.i(TAG, "taskbar already visible; reveal skipped; 2 clicks")
            clickActiveIcon(displayId, displayHeight.toInt(), labels, token, clickTwice = true)
            return
        }

        Log.i(TAG, "taskbar hidden on display $displayId; revealing with bottom swipe; 1 click")
        val revealStartedAt = SystemClock.uptimeMillis()
        gestures.revealHiddenTaskbarSwipe(displayId, displayWidth, displayHeight)
        pollForTaskbar(displayId, displayHeight.toInt(), labels, token, revealStartedAt, appearedAt = null)
    }

    private fun pollForTaskbar(
        displayId: Int,
        displayHeight: Int,
        labels: List<String>,
        token: Int,
        revealStartedAt: Long,
        appearedAt: Long?,
    ) {
        if (token != attempt) return
        val now = SystemClock.uptimeMillis()
        val elapsed = now - revealStartedAt
        val taskbar = findTaskbar(windowsOn(displayId), displayHeight)
        if (taskbar != null) {
            val bounds = boundsOf(taskbar)
            val firstSeenAt = appearedAt ?: now
            if (appearedAt == null) {
                Log.i(TAG, "taskbar appeared after ${elapsed}ms bounds=$bounds")
            }
            val settled = TaskbarSettle.isSettled(bounds.top, bounds.bottom, displayHeight)
            if (TaskbarSettle.readyToClick(settled, firstSeenAt, now)) {
                val reason = if (settled) "settled" else "settle delay"
                Log.i(TAG, "taskbar $reason after ${elapsed}ms bounds=$bounds")
                clickActiveIcon(displayId, displayHeight, labels, token, clickTwice = false)
                return
            }
            Log.i(TAG, "taskbar still sliding after ${elapsed}ms bounds=$bounds")
        } else if (appearedAt == null && elapsed >= TaskbarSettle.TIMEOUT_MS) {
            Log.i(TAG, "taskbar did not appear within ${elapsed}ms")
            return
        } else if (appearedAt != null && elapsed >= TaskbarSettle.TIMEOUT_MS + TaskbarSettle.SETTLE_DELAY_MS) {
            Log.i(TAG, "taskbar did not settle within ${elapsed}ms")
            clickActiveIcon(displayId, displayHeight, labels, token, clickTwice = false)
            return
        }
        handler.postAtTime(
            {
                pollForTaskbar(
                    displayId,
                    displayHeight,
                    labels,
                    token,
                    revealStartedAt,
                    appearedAt ?: if (taskbar != null) now else null,
                )
            },
            TOKEN,
            SystemClock.uptimeMillis() + TaskbarSettle.POLL_MS,
        )
    }

    private fun clickActiveIcon(
        displayId: Int,
        displayHeight: Int,
        labels: List<String>,
        token: Int,
        clickTwice: Boolean,
    ) {
        if (token != attempt) return
        val taskbar = findTaskbar(windowsOn(displayId), displayHeight)
        val root = taskbar?.root
        if (taskbar == null || root == null) {
            Log.i(TAG, "taskbar window not found on display $displayId")
            return
        }
        Log.i(TAG, "taskbar window found bounds=${boundsOf(taskbar)} package=${root.packageName}")
        Log.i(TAG, "click 1 taskbar bounds=${boundsOf(taskbar)}")
        val nodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, nodes, depth = 0)
        nodes.forEachIndexed { index, node ->
            Log.i(
                TAG,
                "taskbar node[$index] text=${node.text} desc=${node.contentDescription} " +
                    "state=${stateOf(node)} selected=${node.isSelected} clickable=${node.isClickable}",
            )
        }
        val chosen = TaskbarIconMatcher.choose(nodes.map(::iconOf), labels)
        if (chosen == null) {
            Log.i(TAG, "no taskbar icon matched labels=$labels")
            return
        }
        val target = nodes[chosen]
        val saved = Rect()
        target.getBoundsInScreen(saved)
        Log.i(
            TAG,
            "clicking taskbar node text=${target.text} desc=${target.contentDescription} bounds=$saved",
        )
        val firstAt = SystemClock.uptimeMillis()
        val first = click(target, displayId, saved)
        Log.i(TAG, "first click at ${firstAt} outcome=$first")
        if (!clickTwice) {
            Log.i(TAG, "1 click (fullscreen)")
            return
        }
        handler.postAtTime(
            {
                if (token != attempt) return@postAtTime
                val secondAt = SystemClock.uptimeMillis()
                val second = secondClick(displayId, displayHeight, labels, saved)
                Log.i(TAG, "second click at ${secondAt} outcome=$second delay=${secondAt - firstAt}ms")
                Log.i(TAG, "2 clicks (taskbar already visible)")
            },
            TOKEN,
            SystemClock.uptimeMillis() + SECOND_CLICK_DELAY_MS,
        )
    }

    private fun secondClick(
        displayId: Int,
        displayHeight: Int,
        labels: List<String>,
        saved: Rect,
    ): Boolean {
        val taskbar = findTaskbar(windowsOn(displayId), displayHeight)
        val root = taskbar?.root
        if (root != null) {
            val nodes = ArrayList<AccessibilityNodeInfo>()
            collect(root, nodes, depth = 0)
            val chosen = TaskbarIconMatcher.choose(nodes.map(::iconOf), labels)
            if (chosen != null) {
                val node = nodes[chosen]
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                if (!bounds.isEmpty) {
                    gestures.tap(bounds.exactCenterX(), bounds.exactCenterY(), displayId)
                    return true
                }
            }
        }
        if (saved.isEmpty) return false
        Log.i(TAG, "second click falling back to saved coordinates $saved")
        gestures.tap(saved.exactCenterX(), saved.exactCenterY(), displayId)
        return true
    }

    private fun click(node: AccessibilityNodeInfo, displayId: Int, bounds: Rect): Boolean {
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        if (bounds.isEmpty) return false
        gestures.tap(bounds.exactCenterX(), bounds.exactCenterY(), displayId)
        return true
    }

    private fun activeApp(windows: List<AccessibilityWindowInfo>): AccessibilityWindowInfo? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        return apps.firstOrNull { it.isFocused } ?: apps.firstOrNull { it.isActive } ?: apps.firstOrNull()
    }

    private fun findTaskbar(windows: List<AccessibilityWindowInfo>, displayHeight: Int): AccessibilityWindowInfo? {
        val system = windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        return system.firstOrNull { window ->
            val bounds = Rect()
            window.getBoundsInScreen(bounds)
            TaskbarIconMatcher.isTaskbarWindow(
                systemWindow = true,
                bottom = bounds.bottom,
                height = bounds.height(),
                displayHeight = displayHeight,
                rootPackage = window.root?.packageName?.toString(),
            ) && bounds.bottom >= displayHeight - 8 && bounds.height() in 24..160
        } ?: system.firstOrNull { window ->
            window.root?.packageName?.toString() == TaskbarIconMatcher.LAUNCHER_PACKAGE
        }
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (depth > 24) return
        out += node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out, depth + 1)
        }
    }

    private fun iconOf(node: AccessibilityNodeInfo): TaskbarIcon {
        val clickable = node.isClickable ||
            node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
        return TaskbarIcon(
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            stateDescription = stateOf(node),
            selected = node.isSelected,
            clickable = clickable,
        )
    }

    private fun stateOf(node: AccessibilityNodeInfo): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return node.stateDescription?.toString()
    }

    private fun applicationLabel(packageName: String): String? {
        return try {
            val info = service.packageManager.getApplicationInfo(packageName, 0)
            service.packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            Log.i(TAG, "launcher label unavailable for $packageName")
            null
        }
    }

    private fun boundsOf(window: AccessibilityWindowInfo): Rect {
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        return bounds
    }

    private fun windowsOn(displayId: Int): List<AccessibilityWindowInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.windowsOnAllDisplays.get(displayId).orEmpty()
        } else {
            service.windows.orEmpty()
        }
    }

    companion object {
        const val TAG = "DexPointerTop"
        private val TOKEN = Any()
        private const val SECOND_CLICK_DELAY_MS = 40L
    }
}
