package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class TopEdgeExitPolicyTest {
    @Test
    fun fullscreenRevealClicksTheTaskbarIconOnce() {
        assertEquals(1, TopEdgeExitPolicy.clickCount(taskbarAlreadyVisible = false))
    }

    @Test
    fun visibleTaskbarDoesNotClick() {
        assertEquals(0, TopEdgeExitPolicy.clickCount(taskbarAlreadyVisible = true))
    }
}
