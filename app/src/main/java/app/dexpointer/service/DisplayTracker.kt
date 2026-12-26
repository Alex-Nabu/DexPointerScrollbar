package app.dexpointer.service

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import app.dexpointer.logic.DisplayBounds
import app.dexpointer.logic.DisplayPreference
import app.dexpointer.logic.DisplaySnapshot
import app.dexpointer.logic.DisplayTarget

class DisplayTracker(
    private val context: Context,
    private val onDisplaysChanged: () -> Unit,
) : DisplayManager.DisplayListener {
    private val displayManager = context.getSystemService(DisplayManager::class.java)

    fun start() {
        displayManager.registerDisplayListener(this, null)
    }

    fun stop() {
        displayManager.unregisterDisplayListener(this)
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

    override fun onDisplayAdded(displayId: Int) = onDisplaysChanged()
    override fun onDisplayRemoved(displayId: Int) = onDisplaysChanged()
    override fun onDisplayChanged(displayId: Int) = onDisplaysChanged()

    private fun realSize(display: Display): Pair<Int, Int> {
        val displayContext = context.createDisplayContext(display)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = displayContext.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
    }
}
