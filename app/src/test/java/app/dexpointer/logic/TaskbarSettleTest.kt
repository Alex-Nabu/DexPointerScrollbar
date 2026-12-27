package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskbarSettleTest {
    @Test
    fun rejectsTheMidSlideTaskbarThatIsStillBelowTheScreen() {
        assertFalse(TaskbarSettle.isSettled(top = 1078, bottom = 1134, displayHeight = 1080))
        assertFalse(TaskbarSettle.isSettled(top = 1070, bottom = 1126, displayHeight = 1080))
    }

    @Test
    fun acceptsTheTaskbarOnceItIsOnScreen() {
        assertTrue(TaskbarSettle.isSettled(top = 1024, bottom = 1080, displayHeight = 1080))
        assertTrue(TaskbarSettle.isSettled(top = 1024, bottom = 1084, displayHeight = 1080))
        assertFalse(TaskbarSettle.isSettled(top = 1024, bottom = 1085, displayHeight = 1080))
        assertFalse(TaskbarSettle.isSettled(top = 1060, bottom = 1080, displayHeight = 1080))
    }

    @Test
    fun clicksAfterTheSettleDelayWhenTheBoundsNeverFinishMoving() {
        assertFalse(TaskbarSettle.readyToClick(settled = false, appearedAtMs = null, nowMs = 200L))
        assertFalse(TaskbarSettle.readyToClick(settled = false, appearedAtMs = 100L, nowMs = 209L))
        assertTrue(TaskbarSettle.readyToClick(settled = false, appearedAtMs = 100L, nowMs = 210L))
        assertTrue(TaskbarSettle.readyToClick(settled = true, appearedAtMs = 100L, nowMs = 100L))
    }
}
