package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTargetTest {
    private val displayWidth = 1920f
    private val displayHeight = 1080f

    @Test
    fun visibleInputMethodBoundsContainTheCursor() {
        assertTrue(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 700,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
        assertFalse(KeyboardTarget.dragArmEnabled(imeUnderCursor = true))
    }

    @Test
    fun pointOutsideTheKeyboardBoundsDoesNotMatch() {
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 700,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 200f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
    }

    @Test
    fun fullscreenInputMethodWindowDoesNotMatchTheWholeScreen() {
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 0,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 200f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 0,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
    }

    @Test
    fun fullscreenInputMethodWindowUsesVisibleContentBounds() {
        assertTrue(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 0,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
                contentLeft = 0,
                contentTop = 700,
                contentRight = 1920,
                contentBottom = 1080,
            ),
        )
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 0,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 200f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
                contentLeft = 0,
                contentTop = 700,
                contentRight = 1920,
                contentBottom = 1080,
            ),
        )
    }

    @Test
    fun emptyOrInvisibleInputMethodWindowDoesNotMatch() {
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = KeyboardTarget.TYPE_INPUT_METHOD,
                left = 0,
                top = 0,
                right = 0,
                bottom = 0,
                x = 400f,
                y = 860f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
    }

    @Test
    fun applicationWindowDoesNotMatchEvenForTheKeyboardPackage() {
        assertFalse(
            KeyboardTarget.isPointInImeWindow(
                windowType = 1,
                left = 0,
                top = 700,
                right = 1920,
                bottom = 1080,
                x = 400f,
                y = 860f,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
            ),
        )
        assertTrue(KeyboardTarget.dragArmEnabled(imeUnderCursor = false))
    }
}
