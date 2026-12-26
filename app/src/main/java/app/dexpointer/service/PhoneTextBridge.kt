package app.dexpointer.service

import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Keeps the DeX text field that currently has input focus, and writes phone
 * typing into it with ACTION_SET_TEXT.
 */
class PhoneTextBridge {
    private var target: AccessibilityNodeInfo? = null

    fun remember(node: AccessibilityNodeInfo?) {
        recycle(target)
        target = node
    }

    fun clear() {
        recycle(target)
        target = null
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo?) {
        try {
            node?.recycle()
        } catch (_: RuntimeException) {
            // The copy may already have been recycled by the framework.
        }
    }

    fun currentText(): String = target?.text?.toString().orEmpty()

    fun hasTarget(): Boolean = target != null

    fun replaceText(text: String): Boolean {
        val node = target ?: return false
        return try {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not write phone text into the focused field", error)
            false
        }
    }

    companion object {
        private const val TAG = "DexPointerText"
    }
}
