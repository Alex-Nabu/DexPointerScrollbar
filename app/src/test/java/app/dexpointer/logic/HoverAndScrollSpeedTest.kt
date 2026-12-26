package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoverAndScrollSpeedTest {
    @Test
    fun handShowsForClickableParentOrLinkRole() {
        val text = HoverNode(clickable = false, hasClickAction = false, className = "android.widget.TextView", roleDescription = null)
        val link = HoverNode(clickable = false, hasClickAction = false, className = "android.view.View", roleDescription = "link")
        val buttonParent = HoverNode(clickable = true, hasClickAction = true, className = "android.widget.Button", roleDescription = null)
        assertTrue(HoverTarget.shouldShowHand(listOf(text, buttonParent)))
        assertTrue(HoverTarget.shouldShowHand(listOf(link)))
        assertFalse(HoverTarget.shouldShowHand(listOf(text)))
    }

    @Test
    fun scrollSpeedScalesContentButNotHapticTravel() {
        assertEquals(30f, ScrollSpeed.apply(15f, 2f), 0.001f)
        assertEquals(15f, ScrollSpeed.hapticDistance(15f), 0.001f)
        assertEquals(ScrollSpeed.MAX, ScrollSpeed.apply(1f, 9f), 0.001f)
    }
}
