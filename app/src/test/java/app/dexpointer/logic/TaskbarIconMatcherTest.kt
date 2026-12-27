package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskbarIconMatcherTest {
    @Test
    fun recognizesTheDexTaskbarStrip() {
        assertTrue(
            TaskbarIconMatcher.isTaskbarWindow(
                systemWindow = true,
                bottom = 1080,
                height = 56,
                displayHeight = 1080,
                rootPackage = TaskbarIconMatcher.LAUNCHER_PACKAGE,
            ),
        )
        assertFalse(
            TaskbarIconMatcher.isTaskbarWindow(
                systemWindow = false,
                bottom = 1080,
                height = 56,
                displayHeight = 1080,
                rootPackage = TaskbarIconMatcher.LAUNCHER_PACKAGE,
            ),
        )
    }

    @Test
    fun prefersTheClickableIconWhoseNameMatchesTheActiveApp() {
        val icons = listOf(
            TaskbarIcon("Chrome", null, null, selected = false, clickable = true),
            TaskbarIcon(null, "YouTube", null, selected = true, clickable = true),
            TaskbarIcon("YouTube", null, null, selected = false, clickable = false),
        )
        val labels = TaskbarIconMatcher.labels("YouTube", "com.google.android.youtube", "YouTube")
        assertEquals(1, TaskbarIconMatcher.choose(icons, labels))
    }

    @Test
    fun fallsBackToTheSelectedIconWhenNoNameMatches() {
        val icons = listOf(
            TaskbarIcon("Chrome", null, null, selected = false, clickable = true),
            TaskbarIcon("Files", null, "Selected", selected = false, clickable = true),
        )
        assertEquals(1, TaskbarIconMatcher.choose(icons, listOf("YouTube")))
        assertNull(TaskbarIconMatcher.choose(icons.take(1), listOf("YouTube")))
    }
}
