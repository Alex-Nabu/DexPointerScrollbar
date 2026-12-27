package app.dexpointer.service

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.DisplayPreference
import app.dexpointer.logic.DisplaySizeCandidate
import app.dexpointer.logic.DisplaySizePicker
import app.dexpointer.logic.DisplaySnapshot
import app.dexpointer.logic.DisplayTarget

class DisplayTracker(
    private val context: Context,
    private val onDisplaysChanged: () -> Unit,
) : DisplayManager.DisplayListener {
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val windowContexts = mutableMapOf<Int, Context>()
    private var lastSignature = ""

    fun start() {
        displayManager.registerDisplayListener(this, null)
        lastSignature = signature()
    }

    fun stop() {
        displayManager.unregisterDisplayListener(this)
        windowContexts.clear()
    }

    fun snapshots(): List<DisplaySnapshot> {
        return displayManager.displays.map { display ->
            val size = realSize(display)
            DisplaySnapshot(
                id = display.displayId,
                isDefault = display.displayId == Display.DEFAULT_DISPLAY,
                isPresentation = display.flags and Display.FLAG_PRESENTATION != 0,
                isOn = display.state != Display.STATE_OFF,
                width = size.first,
                height = size.second,
                densityDpi = densityDpi(display),
                name = display.name ?: "Display ${display.displayId}",
            )
        }
    }

    fun choose(preference: DisplayPreference): DisplaySnapshot? {
        return DisplayTarget.choose(snapshots(), preference)
    }

    fun display(id: Int): Display? = displayManager.getDisplay(id)

    fun boundsFor(display: Display): DisplayBounds {
        val size = realSize(display)
        return DisplayBounds(size.first.toFloat().coerceAtLeast(1f), size.second.toFloat().coerceAtLeast(1f))
    }

    fun densityDpi(display: Display): Int {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return metrics.densityDpi
    }

    override fun onDisplayAdded(displayId: Int) {
        windowContexts.remove(displayId)
        notifyIfDisplaySetChanged()
    }

    override fun onDisplayRemoved(displayId: Int) {
        windowContexts.remove(displayId)
        notifyIfDisplaySetChanged()
    }

    override fun onDisplayChanged(displayId: Int) {
        windowContexts.remove(displayId)
        notifyIfDisplaySetChanged()
    }

    private fun notifyIfDisplaySetChanged() {
        val next = signature()
        if (next == lastSignature) return
        lastSignature = next
        onDisplaysChanged()
    }

    private fun signature(): String {
        return snapshots().joinToString(separator = "|") { snapshot ->
            "${snapshot.id}:${snapshot.width}x${snapshot.height}:${snapshot.isOn}:${snapshot.isPresentation}"
        }
    }

    private fun realSize(display: Display): Pair<Int, Int> {
        val phone = phoneSize()
        val chosen = DisplaySizePicker.choose(
            candidates = sizeCandidates(display),
            phoneSize = phone,
            externalDisplay = display.displayId != Display.DEFAULT_DISPLAY,
        )
        if (chosen != null) return chosen.width to chosen.height
        return 1 to 1
    }

    private fun sizeCandidates(display: Display): List<DisplaySizeCandidate> {
        val candidates = mutableListOf<DisplaySizeCandidate>()
        windowMetricsSize(display)?.let { candidates += DisplaySizeCandidate(it.first, it.second, "window") }
        realMetricsSize(display)?.let { candidates += DisplaySizeCandidate(it.first, it.second, "real") }
        modeSize(display)?.let { candidates += it }
        return candidates
    }

    private fun phoneSize(): DisplaySizeCandidate? {
        val phone = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val metrics = realMetricsSize(phone) ?: return null
        return DisplaySizeCandidate(metrics.first, metrics.second, "phone")
    }

    private fun windowMetricsSize(display: Display): Pair<Int, Int>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            val windowContext = windowContexts.getOrPut(display.displayId) {
                // A plain service or display context can report the phone size for a
                // DeX display. A window context is tied to the display being measured.
                context.createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
            }
            val bounds = windowContext.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) bounds.width() to bounds.height() else null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun realMetricsSize(display: Display): Pair<Int, Int>? {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
            metrics.widthPixels to metrics.heightPixels
        } else {
            null
        }
    }

    private fun modeSize(display: Display): DisplaySizeCandidate? {
        val mode = display.mode ?: return null
        val turns = when (display.rotation) {
            Surface.ROTATION_90 -> 1
            Surface.ROTATION_180 -> 2
            Surface.ROTATION_270 -> 3
            else -> 0
        }
        val size = DisplaySizePicker.rotatedModeSize(mode.physicalWidth, mode.physicalHeight, turns)
        return size.takeIf { it.isValid }
    }
}
