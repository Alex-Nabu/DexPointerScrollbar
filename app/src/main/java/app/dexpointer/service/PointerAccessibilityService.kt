package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.haptics.HapticPlayer
import app.dexpointer.logic.CursorHint
import app.dexpointer.logic.CursorMath
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.KeyboardTarget
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.QuickAction
import app.dexpointer.logic.PadAction
import app.dexpointer.logic.PadActionType
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.ScrollHapticMapper
import app.dexpointer.logic.ScrollMapping
import app.dexpointer.logic.TextInputFocus

class PointerAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: SettingsStore
    private lateinit var haptics: HapticPlayer
    private lateinit var gestures: GestureDispatcher
    private lateinit var overlays: OverlayHost
    private lateinit var displays: DisplayTracker
    private lateinit var displayActions: DisplayActions
    private lateinit var quickActions: QuickActions
    private lateinit var topEdgeExit: TopEdgeExitController
    private lateinit var bottomEdgeReveal: BottomEdgeRevealController
    private lateinit var mouseHover: MouseHoverInjector
    private val textBridge = PhoneTextBridge()
    private val handler = Handler(Looper.getMainLooper())

    private var settings = PointerSettings()
    private var bounds = DisplayBounds(1080f, 1920f)
    private var cursor = CursorPoint(540f, 960f)
    private var targetDisplayId = Display.DEFAULT_DISPLAY
    private var targetDisplayName = "Phone"
    private var dragging = false
    private var pressHold = false
    private var scrollMapper = ScrollHapticMapper(28f, 0.7f, true)
    private val hideRunnable = Runnable {
        runSafely("hide") {
            if (dragging) {
                scheduleAutoHide()
                return@runSafely
            }
            overlays.setVisible(false)
        }
    }
    private val watchdog = object : Runnable {
        override fun run() {
            runSafely("watchdog") { checkHealth() }
            handler.postDelayed(this, WATCHDOG_MS)
        }
    }

    companion object {
        private const val HOVER_DEBOUNCE_MS = 90L
        private const val WATCHDOG_MS = 2_000L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = SettingsStore(this)
        haptics = HapticPlayer(this)
        gestures = GestureDispatcher(this)
        gestures.onNeedsRecovery = { handler.post { runSafely("gesture recovery") { recoverPointer() } } }
        overlays = OverlayHost(this)
        displays = DisplayTracker(this) {
            handler.post { runSafely("display change") { rebindDisplay(keepCursor = true, force = false) } }
        }
        displayActions = DisplayActions(this, gestures, handler)
        mouseHover = MouseHoverInjector(this)
        quickActions = QuickActions(this, gestures, displayActions, mouseHover)
        topEdgeExit = TopEdgeExitController(
            handler = handler,
            taskbarExit = TaskbarExit(this, gestures, handler),
            onTriggered = {
                if (settings.hapticsEnabled) haptics.playTopEdge()
            },
        )
        bottomEdgeReveal = BottomEdgeRevealController(this, gestures)
        settings = store.load()
        store.register(this)
        displays.start()
        PointerRuntime.service = this
        rebindDisplay(keepCursor = false)
        startInForeground()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, WATCHDOG_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !settings.phoneKeyboard) return
        runSafely("text focus") { handleTextFocus(event) }
    }

    override fun onInterrupt() {
        runSafely("interrupt") {
            if (dragging) endDrag()
            pressHold = false
            gestures.reset("interrupt")
            dragging = false
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::topEdgeExit.isInitialized) topEdgeExit.reset()
        if (::bottomEdgeReveal.isInitialized) bottomEdgeReveal.reset()
        if (::displays.isInitialized) displays.stop()
        if (::store.isInitialized) store.unregister(this)
        if (::overlays.isInitialized) overlays.detach()
        textBridge.clear()
        if (PointerRuntime.service === this) PointerRuntime.service = null
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        handler.post {
            runSafely("settings") {
                val previous = settings
                settings = store.load()
                scrollMapper = ScrollHapticMapper(28f, settings.hapticIntensity, settings.hapticsEnabled)
                if (!settings.phoneKeyboard) {
                    textBridge.clear()
                    PointerRuntime.trackpad?.onPhoneTextFocus(false, "")
                }
                if (previous.displayPreference != settings.displayPreference ||
                    previous.sidebarSide != settings.sidebarSide
                ) {
                    rebindDisplay(keepCursor = true)
                } else {
                    overlays.applySettings(settings)
                }
                refreshNotification()
                scheduleAutoHide()
            }
        }
    }

    fun isPointerVisible(): Boolean = settings.pointerVisible

    fun currentDisplayName(): String = targetDisplayName

    fun phoneKeyboardEnabled(): Boolean = settings.phoneKeyboard

    fun togglePointerVisible() {
        runSafely("toggle pointer") {
            settings = store.update { it.copy(pointerVisible = !it.pointerVisible) }
            overlays.setVisible(settings.pointerVisible)
            refreshNotification()
        }
    }

    fun setPointerVisible(visible: Boolean) {
        runSafely("set pointer") {
            settings = store.update { it.copy(pointerVisible = visible) }
            overlays.setVisible(visible)
            refreshNotification()
        }
    }

    fun handlePadActions(actions: List<PadAction>) {
        runSafely("trackpad") {
            ensureDisplay()
            gestures.recoverIfStuck()
            actions.forEach(::handlePadAction)
        }
    }

    fun globalBack() = runDisplayAction(DisplayAction.BACK)
    fun globalHome() = runDisplayAction(DisplayAction.HOME)
    fun globalRecents() = runDisplayAction(DisplayAction.RECENTS)
    fun globalClose() = runDisplayAction(DisplayAction.CLOSE)

    fun scrollFromSidebar(delta: Float, fingerDelta: Float = delta) {
        runSafely("wheel") {
            val directed = ScrollMapping.invert(delta, settings.invertedScroll)
            val scaled = app.dexpointer.logic.ScrollSpeed.apply(directed, settings.wheelScrollSpeed)
            scrollBy(0f, scaled, fromSidebar = true, hapticDelta = fingerDelta)
        }
    }

    fun globalAllApps() = runDisplayAction(DisplayAction.ALL_APPS)

    fun runQuickAction(action: QuickAction): Boolean {
        return try {
            ensureDisplay()
            noteActivity()
            gestures.recoverIfStuck()
            val delivered = quickActions.perform(
                action = action,
                displayId = targetDisplayId,
                cursorX = cursor.x,
                cursorY = cursor.y,
                displayWidth = bounds.width,
                displayHeight = bounds.height,
                togglePhoneKeyboard = { togglePhoneKeyboard() },
            )
            if (!delivered) showActionFailed()
            delivered
        } catch (error: RuntimeException) {
            android.util.Log.w("DexPointerService", "Quick action $action failed", error)
            gestures.reset("quick action")
            recoverPointer()
            showActionFailed()
            false
        }
    }

    fun cancelActiveDrag() {
        runSafely("cancel drag") {
            if (dragging) endDrag()
        }
    }

    fun dragArmEnabled(): Boolean = KeyboardTarget.dragArmEnabled(isPointInImeWindow())

    private fun togglePhoneKeyboard() {
        settings = store.update { it.copy(phoneKeyboard = !it.phoneKeyboard) }
        if (!settings.phoneKeyboard) {
            textBridge.clear()
            PointerRuntime.trackpad?.onPhoneTextFocus(false, "")
        }
    }

    fun commitPhoneText(text: String): Boolean {
        return runCatching { textBridge.replaceText(text) }.getOrDefault(false)
    }

    private fun runDisplayAction(action: DisplayAction): Boolean {
        return try {
            ensureDisplay()
            noteActivity()
            gestures.recoverIfStuck()
            val delivered = displayActions.perform(action, targetDisplayId, bounds.width, bounds.height)
            if (!delivered) showActionFailed()
            delivered
        } catch (error: RuntimeException) {
            android.util.Log.w("DexPointerService", "Action $action failed", error)
            gestures.reset("action exception")
            recoverPointer()
            showActionFailed()
            false
        }
    }

    private fun handlePadAction(action: PadAction) {
        noteActivity()
        when (action.type) {
            PadActionType.MOVE -> {
                moveBy(action.dx, action.dy)
                scheduleHoverCheck()
            }
            PadActionType.LEFT_CLICK -> {
                pressHold = false
                click()
            }
            PadActionType.DOUBLE_CLICK -> {
                topEdgeExit.interrupt()
                gestures.tap(cursor.x, cursor.y, targetDisplayId)
                if (settings.hapticsEnabled) haptics.playClick(intensity = settings.hapticIntensity)
            }
            PadActionType.RIGHT_CLICK -> rightClick()
            PadActionType.DRAG_READY -> {
                pressHold = true
                cancelEdgeTriggers()
                if (settings.hapticsEnabled) haptics.playDragReady()
            }
            PadActionType.DRAG_START -> startDrag()
            PadActionType.DRAG_MOVE -> dragBy(action.dx, action.dy)
            PadActionType.DRAG_END -> endDrag()
            PadActionType.SCROLL -> {
                val dx = ScrollMapping.invert(
                    ScrollMapping.contentDelta(action.dx, settings.naturalScroll),
                    settings.invertedScroll,
                )
                val dy = ScrollMapping.invert(
                    ScrollMapping.contentDelta(action.dy, settings.naturalScroll),
                    settings.invertedScroll,
                )
                scrollBy(
                    app.dexpointer.logic.ScrollSpeed.apply(dx, settings.trackpadScrollSpeed),
                    app.dexpointer.logic.ScrollSpeed.apply(dy, settings.trackpadScrollSpeed),
                    fromSidebar = false,
                )
            }
            PadActionType.ZOOM -> gestures.zoom(
                cursor.x,
                cursor.y,
                action.scale,
                targetDisplayId,
                bounds.width,
                bounds.height,
            )
            PadActionType.BACK -> globalBack()
            PadActionType.HOME -> globalHome()
            PadActionType.RECENTS -> globalRecents()
            PadActionType.APP_SWITCH -> gestures.appSwitch(
                forward = action.dx < 0f,
                displayId = targetDisplayId,
                width = bounds.width,
                height = bounds.height,
            )
            PadActionType.ALL_APPS -> globalAllApps()
        }
    }

    private fun moveBy(dx: Float, dy: Float) {
        refreshBoundsIfNeeded()
        cursor = CursorMath.move(
            position = cursor,
            dx = dx,
            dy = dy,
            speed = settings.cursorSpeed,
            acceleration = settings.cursorAcceleration,
            bounds = bounds,
        )
        overlays.moveCursor(cursor)
        val blocked = edgeTriggersBlocked()
        topEdgeExit.onCursor(cursor, bounds, targetDisplayId, blocked)
        bottomEdgeReveal.onCursor(cursor, bounds, targetDisplayId, blocked)
    }

    private fun edgeTriggersBlocked(): Boolean = dragging || pressHold

    private fun cancelEdgeTriggers() {
        if (::topEdgeExit.isInitialized) topEdgeExit.cancel()
        if (::bottomEdgeReveal.isInitialized) bottomEdgeReveal.reset()
    }

    private fun click() {
        topEdgeExit.interrupt()
        gestures.tap(cursor.x, cursor.y, targetDisplayId)
        if (settings.hapticsEnabled) haptics.playClick(intensity = settings.hapticIntensity)
    }

    private fun rightClick() {
        pressHold = false
        topEdgeExit.interrupt()
        gestures.rightClick(cursor.x, cursor.y, targetDisplayId)
        if (settings.hapticsEnabled) haptics.playRightClick()
    }

    private fun startDrag() {
        pressHold = true
        cancelEdgeTriggers()
        overlays.setPressed(true)
        dragging = true
        gestures.startDrag(cursor.x, cursor.y, targetDisplayId)
    }

    private fun dragBy(dx: Float, dy: Float) {
        moveBy(dx, dy)
        if (dragging) gestures.dragTo(cursor.x, cursor.y)
    }

    private fun endDrag() {
        if (!dragging) return
        dragging = false
        pressHold = false
        overlays.setPressed(false)
        gestures.endDrag(cursor.x, cursor.y)
        cancelEdgeTriggers()
    }

    private fun isPointInImeWindow(): Boolean {
        return try {
            val windows = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowsOnAllDisplays.get(targetDisplayId).orEmpty()
            } else {
                windows.orEmpty()
            }
            windows.any { window ->
                if (window.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    return@any false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window.displayId != targetDisplayId) {
                    return@any false
                }
                val bounds = android.graphics.Rect()
                window.getBoundsInScreen(bounds)
                if (bounds.isEmpty) return@any false
                val coversDisplay = bounds.width() >= this.bounds.width - 2f &&
                    bounds.height() >= this.bounds.height - 2f
                val content = if (coversDisplay) imeContentBounds(window.root) else null
                KeyboardTarget.isPointInImeWindow(
                    windowType = window.type,
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom,
                    x = cursor.x,
                    y = cursor.y,
                    displayWidth = this.bounds.width,
                    displayHeight = this.bounds.height,
                    contentLeft = content?.left,
                    contentTop = content?.top,
                    contentRight = content?.right,
                    contentBottom = content?.bottom,
                )
            }
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun imeContentBounds(root: android.view.accessibility.AccessibilityNodeInfo?): android.graphics.Rect? {
        if (root == null) return null
        val union = android.graphics.Rect()
        var found = false
        fun walk(node: android.view.accessibility.AccessibilityNodeInfo, depth: Int) {
            if (depth > 12) return
            val nodeBounds = android.graphics.Rect()
            node.getBoundsInScreen(nodeBounds)
            val coversDisplay = nodeBounds.width() >= bounds.width - 2f &&
                nodeBounds.height() >= bounds.height - 2f
            if (!nodeBounds.isEmpty && node.isVisibleToUser && !coversDisplay) {
                if (!found) {
                    union.set(nodeBounds)
                    found = true
                } else {
                    union.union(nodeBounds)
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                walk(child, depth + 1)
                child.recycle()
            }
        }
        walk(root, 0)
        if (!found || union.isEmpty) return null
        if (union.width() >= bounds.width - 2f && union.height() >= bounds.height - 2f) return null
        return union
    }

    private fun scrollBy(dx: Float, dy: Float, fromSidebar: Boolean, hapticDelta: Float = dy) {
        noteActivity()
        topEdgeExit.interrupt()
        refreshBoundsIfNeeded()
        gestures.scroll(cursor.x, cursor.y, dx, dy, targetDisplayId, bounds.width, bounds.height)
        if (fromSidebar && settings.hapticsEnabled) {
            val ticks = scrollMapper.consume(app.dexpointer.logic.ScrollSpeed.hapticDistance(hapticDelta))
            if (ticks.isNotEmpty()) haptics.playTicks(ticks)
        }
    }

    private fun refreshBoundsIfNeeded() {
        val display = displays.display(targetDisplayId) ?: return
        val latest = displays.boundsFor(display)
        if (latest.width != bounds.width || latest.height != bounds.height) {
            cursor = CursorMath.rescale(cursor, bounds, latest)
            bounds = latest
            overlays.moveCursor(cursor)
        }
    }

    private fun scheduleHoverCheck() {
        handler.removeCallbacks(hoverRunnable)
        handler.postDelayed(hoverRunnable, HOVER_DEBOUNCE_MS)
    }

    private val hoverRunnable = Runnable {
        runSafely("hover") {
            if (dragging) return@runSafely
            if (!settings.pointerVisible) return@runSafely
            overlays.setPointerKind(
                pointerKind(
                    gestures.cursorHintAt(cursor.x, cursor.y, targetDisplayId, bounds.width, bounds.height),
                ),
            )
        }
    }

    private fun rebindDisplay(keepCursor: Boolean, force: Boolean = true) {
        settings = store.load()
        val chosen = displays.choose(settings.displayPreference) ?: return
        val display = displays.display(chosen.id) ?: return
        val newBounds = displays.boundsFor(display)
        if (!force &&
            keepCursor &&
            overlays.isAttached() &&
            overlays.displayId == chosen.id &&
            targetDisplayId == chosen.id &&
            bounds.width == newBounds.width &&
            bounds.height == newBounds.height
        ) {
            return
        }
        cursor = if (keepCursor && bounds.width > 0f) {
            CursorMath.rescale(cursor, bounds, newBounds)
        } else {
            newBounds.center()
        }
        bounds = newBounds
        targetDisplayId = chosen.id
        targetDisplayName = chosen.name.ifBlank { "Display ${chosen.id}" }
        gestures.reset("rebind")
        dragging = false
        pressHold = false
        if (::topEdgeExit.isInitialized) topEdgeExit.reset()
        if (::bottomEdgeReveal.isInitialized) bottomEdgeReveal.reset()
        overlays.attach(display, settings, cursor, bounds)
        refreshNotification()
        scheduleAutoHide()
    }

    private fun ensureDisplay() {
        val live = displays.display(targetDisplayId)
        if (live == null) {
            if (dragging) endDrag()
            rebindDisplay(keepCursor = true)
            return
        }
        // Rebinding resets gesture dispatch. Do that after a drag ends, not
        // while the finger is still holding a continued stroke.
        if (dragging) return
        if (!overlays.isAttached() || overlays.displayId != targetDisplayId) {
            rebindDisplay(keepCursor = true)
        }
    }

    private fun checkHealth() {
        gestures.recoverIfStuck()
        if (dragging) {
            if (displays.display(targetDisplayId) == null) {
                endDrag()
                rebindDisplay(keepCursor = true)
            }
            return
        }
        val chosen = displays.choose(settings.displayPreference)
        if (chosen == null || displays.display(chosen.id) == null) return
        if (!overlays.isAttached() || overlays.displayId != chosen.id || targetDisplayId != chosen.id) {
            rebindDisplay(keepCursor = true)
        }
    }

    private fun recoverPointer() {
        gestures.reset("recover")
        dragging = false
        pressHold = false
        rebindDisplay(keepCursor = true)
    }

    private fun handleTextFocus(event: AccessibilityEvent) {
        val source = event.source
        val focused = source != null &&
            TextInputFocus.isTextInput(source.isEditable, source.className?.toString()) &&
            (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED || source.isFocused)
        if (focused) {
            @Suppress("DEPRECATION")
            textBridge.remember(AccessibilityNodeInfo.obtain(source))
            PointerRuntime.trackpad?.onPhoneTextFocus(true, textBridge.currentText())
        } else if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            textBridge.clear()
            PointerRuntime.trackpad?.onPhoneTextFocus(false, "")
        }
    }

    private fun noteActivity() {
        if (!settings.pointerVisible) return
        overlays.setVisible(true)
        scheduleAutoHide()
    }

    private fun scheduleAutoHide() {
        handler.removeCallbacks(hideRunnable)
        if (settings.autoHideMs > 0L && settings.pointerVisible) {
            handler.postDelayed(hideRunnable, settings.autoHideMs)
        }
    }

    private fun startInForeground() {
        PointerNotification.ensureChannel(this)
        val notification = PointerNotification.build(this, settings.pointerVisible, targetDisplayName)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                PointerNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(PointerNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(android.app.NotificationManager::class.java)
        manager.notify(
            PointerNotification.NOTIFICATION_ID,
            PointerNotification.build(this, settings.pointerVisible, targetDisplayName),
        )
    }

    private fun pointerKind(hint: CursorHint): PointerKind = when (hint) {
        CursorHint.ARROW -> PointerKind.ARROW
        CursorHint.HAND -> PointerKind.HAND
        CursorHint.TEXT -> PointerKind.TEXT
        CursorHint.RESIZE_EW -> PointerKind.RESIZE_EW
        CursorHint.RESIZE_NS -> PointerKind.RESIZE_NS
        CursorHint.RESIZE_NWSE -> PointerKind.RESIZE_NWSE
        CursorHint.RESIZE_NESW -> PointerKind.RESIZE_NESW
    }

    private fun showActionFailed() {
        Toast.makeText(this, getString(R.string.trackpad_action_failed, targetDisplayName), Toast.LENGTH_SHORT).show()
    }

    private fun runSafely(label: String, block: () -> Unit) {
        try {
            block()
        } catch (error: RuntimeException) {
            android.util.Log.w("DexPointerService", "$label failed", error)
            if (!dragging) {
                runCatching { gestures.reset(label) }
                runCatching { recoverPointer() }
            } else {
                runCatching { gestures.holdDrag() }
            }
            runCatching {
                Toast.makeText(this, getString(R.string.pointer_recovered), Toast.LENGTH_SHORT).show()
            }
        }
    }

}
