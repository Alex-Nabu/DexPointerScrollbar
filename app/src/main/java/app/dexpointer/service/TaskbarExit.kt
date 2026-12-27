package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.dexpointer.logic.TaskbarIcon
import app.dexpointer.logic.TaskbarIconMatcher

/**
 * Leaves DeX fullscreen by clicking the active app's taskbar icon twice.
 *
 * The first click minimizes the app. The second restores it out of fullscreen.
 * The visible cursor stays where the user left it.
 */
class TaskbarExit(
    private val service: AccessibilityService,
    private val gestures: GestureDispatcher,
    private val handler: Handler,
) {
    fun exitFullscreen(displayId: Int, displayHeight: Float) {
        val windows = windowsOn(displayId)
        val active = activeApp(windows)
        val title = active?.title?.toString()
        val packageName = active?.root?.packageName?.toString()
        val appLabel = packageName?.let(::applicationLabel)
        val labels = TaskbarIconMatcher.labels(title, packageName, appLabel)
        Log.i(TAG, "active title=$title package=$packageName label=$appLabel display=$displayId")

        val taskbar = findTaskbar(windows, displayHeight.toInt())
        if (taskbar == null) {
            Log.i(TAG, "taskbar window not found on display $displayId")
            return
        }
        val root = taskbar.root
        if (root == null) {
            Log.i(TAG, "taskbar window has no root on display $displayId")
            return
        }
        Log.i(TAG, "taskbar window found bounds=${boundsOf(taskbar)} package=${root.packageName}")
        val nodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, nodes, depth = 0)
        nodes.forEachIndexed { index, node ->
            Log.i(
                TAG,
                "taskbar node[$index] text=${node.text} desc=${node.contentDescription} " +
                    "state=${stateOf(node)} selected=${node.isSelected} clickable=${node.isClickable}",
            )
        }
        val icons = nodes.map(::iconOf)
        val chosen = TaskbarIconMatcher.choose(icons, labels)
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
        val first = click(target, displayId, saved)
        Log.i(TAG, "first click outcome=$first")
        handler.postDelayed({
            val second = secondClick(displayId, displayHeight.toInt(), labels, saved)
            Log.i(TAG, "second click outcome=$second")
        }, SECOND_CLICK_DELAY_MS)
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
        private const val SECOND_CLICK_DELAY_MS = 300L
    }
}
