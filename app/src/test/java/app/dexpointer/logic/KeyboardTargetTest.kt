package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTargetTest {
    @Test
    fun inputMethodWindowUnderTheCursorSuppressesDrag() {
        assertTrue(
            KeyboardTarget.contains(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                packageName = "com.samsung.android.honeyboard",
                left = 0,
                top = 700,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
            ),
        )
        assertTrue(KeyboardTarget.suppressDrag(keyboardUnderCursor = true))
    }

    @Test
    fun samsungKeyboardPackageSuppressesDragEvenIfWindowTypeIsApplication() {
        assertTrue(
            KeyboardTarget.contains(
                windowType = 1,
                packageName = "com.samsung.android.honeyboard",
                left = 0,
                top = 700,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
            ),
        )
    }

    @Test
    fun appWindowDoesNotSuppressDrag() {
        assertFalse(
            KeyboardTarget.contains(
                windowType = 1,
                packageName = "org.mozilla.firefox",
                left = 0,
                top = 0,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
            ),
        )
        assertFalse(KeyboardTarget.suppressDrag(keyboardUnderCursor = false))
    }
}
