package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import app.dexpointer.data.SettingsStore
import app.dexpointer.haptics.HapticPlayer
import app.dexpointer.logic.CursorMath
import app.dexpointer.logic.CursorPoint
import app.dexpointer.logic.DisplayAction
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.PadAction
import app.dexpointer.logic.PadActionType
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.ScrollHapticMapper
import app.dexpointer.logic.ScrollMapping

class PointerAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: SettingsStore
    private lateinit var haptics: HapticPlayer
    private lateinit var gestures: GestureDispatcher
    private lateinit var overlays: OverlayHost
    private lateinit var displays: DisplayTracker
    private lateinit var displayActions: DisplayActions
    private lateinit var edgeReveal: EdgeRevealController
    private val handler = Handler(Looper.getMainLooper())

    private var settings = PointerSettings()
    private var bounds = DisplayBounds(1080f, 1920f)
    private var cursor = CursorPoint(540f, 960f)
    private var targetDisplayId = Display.DEFAULT_DISPLAY
    private var targetDisplayName = "Phone"
    private var dragging = false
    private var scrollMapper = ScrollHapticMapper(28f, 0.7f, true)
    private val hideRunnable = Runnable { overlays.setVisible(false) }

    companion object {
        private const val HOVER_DEBOUNCE_MS = 90L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = SettingsStore(this)
        haptics = HapticPlayer(this)
        gestures = GestureDispatcher(this)
        overlays = OverlayHost(this)
        displays = DisplayTracker(this) { handler.post { rebindDisplay(keepCursor = true) } }
        displayActions = DisplayActions(this, gestures)
        edgeReveal = EdgeRevealController(handler, MouseHoverInjector(this), gestures)
        settings = store.load()
        store.register(this)
        displays.start()
        PointerRuntime.service = this
        rebindDisplay(keepCursor = false)
        startInForeground()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // The pointer does not inspect window content except when delivering a right click.
    }

    override fun onInterrupt() {
        // Nothing to interrupt; gestures are user-driven.
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::edgeReveal.isInitialized) edgeReveal.reset()
        if (::displays.isInitialized) displays.stop()
        if (::store.isInitialized) store.unregister(this)
        if (::overlays.isInitialized) overlays.detach()
        if (PointerRuntime.service === this) PointerRuntime.service = null
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        handler.post {
            val previous = settings
            settings = store.load()
            scrollMapper = ScrollHapticMapper(28f, settings.hapticIntensity, settings.hapticsEnabled)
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

    fun isPointerVisible(): Boolean = settings.pointerVisible

    fun currentDisplayName(): String = targetDisplayName

    fun togglePointerVisible() {
        settings = store.update { it.copy(pointerVisible = !it.pointerVisible) }
        overlays.setVisible(settings.pointerVisible)
        refreshNotification()
    }

    fun setPointerVisible(visible: Boolean) {
        settings = store.update { it.copy(pointerVisible = visible) }
        overlays.setVisible(visible)
        refreshNotification()
    }

    fun handlePadActions(actions: List<PadAction>) {
        actions.forEach(::handlePadAction)
    }

    fun globalBack() = runDisplayAction(DisplayAction.BACK)
    fun globalHome() = runDisplayAction(DisplayAction.HOME)
    fun globalRecents() = runDisplayAction(DisplayAction.RECENTS)
    fun globalNotifications() = runDisplayAction(DisplayAction.NOTIFICATIONS)

    fun scrollFromSidebar(delta: Float, fingerDelta: Float = delta) {
        val scaled = app.dexpointer.logic.ScrollSpeed.apply(delta, settings.wheelScrollSpeed)
        scrollBy(0f, scaled, fromSidebar = true, hapticDelta = fingerDelta)
    }

    fun globalAllApps() = runDisplayAction(DisplayAction.ALL_APPS)

    private fun runDisplayAction(action: DisplayAction): Boolean {
        return displayActions.perform(action, targetDisplayId, bounds.width, bounds.height)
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
                if (settings.hapticsEnabled) haptics.playClick()
            }
            PadActionType.RIGHT_CLICK -> rightClick()
            PadActionType.DRAG_READY -> {
                if (settings.hapticsEnabled) haptics.playDragReady()
            }
            PadActionType.DRAG_START -> startDrag()
            PadActionType.DRAG_MOVE -> dragBy(action.dx, action.dy)
            PadActionType.DRAG_END -> endDrag()
            PadActionType.SCROLL -> {
                val dx = ScrollMapping.contentDelta(action.dx, settings.naturalScroll)
                val dy = ScrollMapping.contentDelta(action.dy, settings.naturalScroll)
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
        if (settings.hapticsEnabled) haptics.playClick()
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
        if (dragging) return@Runnable
        val interactive = gestures.isInteractiveAt(cursor.x, cursor.y, targetDisplayId)
        overlays.setPointerKind(if (interactive) PointerKind.HAND else PointerKind.ARROW)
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
        edgeReveal.reset()
        overlays.attach(display, settings, cursor, bounds)
        refreshNotification()
        scheduleAutoHide()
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
}
