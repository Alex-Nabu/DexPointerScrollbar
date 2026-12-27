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
        assertTrue(TaskbarSettle.isSettled(top = 1024, bottom = 1082, displayHeight = 1080))
        assertFalse(TaskbarSettle.isSettled(top = 1024, bottom = 1083, displayHeight = 1080))
        assertFalse(TaskbarSettle.isSettled(top = 1060, bottom = 1080, displayHeight = 1080))
    }

    @Test
    fun waitsAfterTheTaskbarSettlesBeforeClicking() {
        assertFalse(
            TaskbarSettle.readyToClick(
                settled = true,
                appearedAtMs = 100L,
                settledAtMs = 200L,
                nowMs = 299L,
            ),
        )
        assertTrue(
            TaskbarSettle.readyToClick(
                settled = true,
                appearedAtMs = 100L,
                settledAtMs = 200L,
                nowMs = 300L,
            ),
        )
    }

    @Test
    fun clicksAfterTheMidSlideWaitWhenTheBoundsNeverFinishMoving() {
        assertFalse(
            TaskbarSettle.readyToClick(
                settled = false,
                appearedAtMs = null,
                settledAtMs = null,
                nowMs = 500L,
            ),
        )
        assertFalse(
            TaskbarSettle.readyToClick(
                settled = false,
                appearedAtMs = 100L,
                settledAtMs = null,
                nowMs = 449L,
            ),
        )
        assertTrue(
            TaskbarSettle.readyToClick(
                settled = false,
                appearedAtMs = 100L,
                settledAtMs = null,
                nowMs = 450L,
            ),
        )
    }
}
