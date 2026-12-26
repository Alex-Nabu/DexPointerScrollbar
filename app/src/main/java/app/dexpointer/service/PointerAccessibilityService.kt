package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.Rect
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.haptics.HapticPlayer
import app.dexpointer.logic.CursorHint
import app.dexpointer.logic.CursorMath
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.QuickAction
import app.dexpointer.logic.PadAction
import app.dexpointer.logic.PadActionType
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.ScrollHapticMapper
import app.dexpointer.logic.ScrollMapping
import app.dexpointer.logic.TextInputFocus
import app.dexpointer.logic.WindowBarSwipe

class PointerAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: SettingsStore
    private lateinit var haptics: HapticPlayer
    private lateinit var gestures: GestureDispatcher
    private lateinit var overlays: OverlayHost
    private lateinit var displays: DisplayTracker
    private lateinit var displayActions: DisplayActions
    private lateinit var quickActions: QuickActions
    private lateinit var edgeReveal: EdgeRevealController
    private lateinit var mouseHover: MouseHoverInjector
    private val textBridge = PhoneTextBridge()
    private val handler = Handler(Looper.getMainLooper())

    private var settings = PointerSettings()
    private var bounds = DisplayBounds(1080f, 1920f)
    private var cursor = CursorPoint(540f, 960f)
    private var targetDisplayId = Display.DEFAULT_DISPLAY
    private var targetDisplayName = "Phone"
    private var dragging = false
    private var scrollMapper = ScrollHapticMapper(28f, 0.7f, true)
    private val hideRunnable = Runnable { runSafely("hide") { overlays.setVisible(false) } }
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
        displays = DisplayTracker(this) { handler.post { runSafely("display change") { rebindDisplay(keepCursor = true) } } }
        displayActions = DisplayActions(this, gestures, handler)
        mouseHover = MouseHoverInjector(this)
        quickActions = QuickActions(this, gestures, displayActions, mouseHover)
        edgeReveal = EdgeRevealController(
            handler,
            mouseHover,
            gestures,
            topEdgeEnabled = { settings.showWindowBarAtTopEdge },
            windowFillsDisplay = { displayId, width, height ->
                focusedWindowFillsDisplay(displayId, width, height)
            },
            windowBarMethod = { settings.windowBarMethod },
        )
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
            gestures.reset("interrupt")
            dragging = false
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::edgeReveal.isInitialized) edgeReveal.reset()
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
                if (previous.showWindowBarAtTopEdge != settings.showWindowBarAtTopEdge) {
                    edgeReveal.reset()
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
            if (action == QuickAction.SHOW_WINDOW_BAR && dragging) endDrag()
            gestures.recoverIfStuck()
            val delivered = quickActions.perform(
                action = action,
                displayId = targetDisplayId,
                cursorX = cursor.x,
                cursorY = cursor.y,
                displayWidth = bounds.width,
                displayHeight = bounds.height,
                togglePhoneKeyboard = { togglePhoneKeyboard() },
                windowBarMethod = settings.windowBarMethod,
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

    private fun focusedWindowFillsDisplay(displayId: Int, width: Float, height: Float): Boolean {
        return try {
            val windows: List<AccessibilityWindowInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowsOnAllDisplays.get(displayId).orEmpty()
            } else {
                windows.orEmpty()
            }
            val focused = windows.firstOrNull { window ->
                window.isFocused && window.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
            } ?: windows.firstOrNull { window ->
                window.isActive && window.type == AccessibilityWindowInfo.TYPE_APPLICATION
            } ?: return false
            val bounds = Rect()
            focused.getBoundsInScreen(bounds)
            if (bounds.isEmpty) return false
            WindowBarSwipe.windowFillsDisplay(
                left = bounds.left.toFloat(),
                top = bounds.top.toFloat(),
                right = bounds.right.toFloat(),
                bottom = bounds.bottom.toFloat(),
                displayWidth = width,
                displayHeight = height,
            )
        } catch (error: RuntimeException) {
            android.util.Log.w("DexPointerService", "Window fill check failed on display $displayId", error)
            false
        }
    }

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
            PadActionType.LEFT_CLICK -> click()
            PadActionType.DOUBLE_CLICK -> {
                gestures.tap(cursor.x, cursor.y, targetDisplayId)
                if (settings.hapticsEnabled) haptics.playClick(intensity = settings.hapticIntensity)
            }
            PadActionType.RIGHT_CLICK -> rightClick()
            PadActionType.DRAG_READY -> {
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
        edgeReveal.onCursor(cursor, bounds, targetDisplayId, dragging)
    }

    private fun click() {
        gestures.tap(cursor.x, cursor.y, targetDisplayId)
        if (settings.hapticsEnabled) haptics.playClick(intensity = settings.hapticIntensity)
    }

    private fun rightClick() {
        gestures.rightClick(cursor.x, cursor.y, targetDisplayId)
        if (settings.hapticsEnabled) haptics.playRightClick()
    }

    private fun startDrag() {
        dragging = true
        overlays.setPressed(true)
        gestures.startDrag(cursor.x, cursor.y, targetDisplayId)
    }

    private fun dragBy(dx: Float, dy: Float) {
        moveBy(dx, dy)
        if (dragging) gestures.dragTo(cursor.x, cursor.y)
    }

    private fun endDrag() {
        if (!dragging) return
        dragging = false
        overlays.setPressed(false)
        gestures.endDrag(cursor.x, cursor.y)
    }

    private fun scrollBy(dx: Float, dy: Float, fromSidebar: Boolean, hapticDelta: Float = dy) {
        noteActivity()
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
            overlays.setPointerKind(
                pointerKind(
                    gestures.cursorHintAt(cursor.x, cursor.y, targetDisplayId, bounds.width, bounds.height),
                ),
            )
        }
    }

    private fun rebindDisplay(keepCursor: Boolean) {
        settings = store.load()
        val chosen = displays.choose(settings.displayPreference) ?: return
        val display = displays.display(chosen.id) ?: return
        val newBounds = displays.boundsFor(display)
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
        edgeReveal.reset()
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
