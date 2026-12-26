package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragProfileTest {
    @Test
    fun firefoxUsesALongerHoldAndSlowerFirstMoveWithoutRepress() {
        val firefox = DragProfile.forPackage("org.mozilla.firefox")
        assertEquals(DragProfile.FIREFOX, firefox)
        assertTrue(firefox.initialHoldMs > DragProfile.STANDARD.initialHoldMs)
        assertTrue(firefox.firstMoveMs > DragProfile.STANDARD.firstMoveMs)
        assertFalse(firefox.allowRepress)
        assertTrue(firefox.initialHoldMs < DragProfile.LONG_PRESS_MENU_MS)
    }

    @Test
    fun otherAppsKeepTheStandardDragTiming() {
        assertEquals(DragProfile.STANDARD, DragProfile.forPackage("com.android.chrome"))
        assertEquals(DragProfile.STANDARD, DragProfile.forPackage(null))
        assertTrue(DragProfile.STANDARD.allowRepress)
    }
}
