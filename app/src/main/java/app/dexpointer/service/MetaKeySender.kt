package app.dexpointer.service

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import app.dexpointer.logic.MetaArrowChord
import app.dexpointer.logic.MetaKeyEventSpec
import app.dexpointer.logic.QuickAction

/**
 * Experimental Meta/Cmd + arrow sender.
 *
 * Uses the accessibility input-method connection, which delivers keys to the
 * focused editor rather than to WindowManager's global shortcut path.
 */
class MetaKeySender(
    private val service: AccessibilityService,
) {
    private var loggedSystemActions = false

    fun logSystemActionsOnce() {
        if (loggedSystemActions) return
        loggedSystemActions = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.i(TAG, "systemActions unavailable sdk=${Build.VERSION.SDK_INT}")
            return
        }
        val actions = service.systemActions
        Log.i(TAG, "systemActions count=${actions.size}")
        for (action in actions) {
            Log.i(TAG, "systemAction id=${action.id} label=${action.label}")
        }
    }

    fun send(action: QuickAction): Boolean {
        logSystemActionsOnce()
        val chord = when (action) {
            QuickAction.CMD_LEFT -> MetaArrowChord.cmdLeft()
            QuickAction.CMD_DOWN -> MetaArrowChord.cmdDown()
            else -> return false
        }
        val label = action.name
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Log.i(TAG, "$label inputMethod=false currentInputConnection=false sdk=${Build.VERSION.SDK_INT}")
            return false
        }
        val inputMethod = service.inputMethod
        val connection = inputMethod?.currentInputConnection
        Log.i(
            TAG,
            "$label inputMethod=${inputMethod != null} currentInputConnection=${connection != null}",
        )
        if (connection == null) return false
        val eventTime = SystemClock.uptimeMillis()
        for (spec in chord) {
            val event = keyEvent(spec, eventTime)
            Log.i(
                TAG,
                "$label send ${actionName(spec.action)} keyCode=${spec.keyCode} " +
                    "metaState=${spec.metaState} flags=${event.flags} source=${event.source}",
            )
            connection.sendKeyEvent(event)
        }
        return true
    }

    private fun keyEvent(spec: MetaKeyEventSpec, eventTime: Long): KeyEvent {
        return KeyEvent(
            eventTime,
            eventTime,
            spec.action,
            spec.keyCode,
            0,
            spec.metaState,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            0,
            InputDevice.SOURCE_KEYBOARD,
        )
    }

    private fun actionName(action: Int): String = when (action) {
        MetaArrowChord.ACTION_DOWN -> "DOWN"
        MetaArrowChord.ACTION_UP -> "UP"
        else -> action.toString()
    }

    companion object {
        const val TAG = "DexPointerKey"
    }
}
