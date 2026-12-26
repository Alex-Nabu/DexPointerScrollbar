package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CursorHintTest {
    private val freeform = WindowFrame(80f, 60f, 900f, 700f, focused = true)

    @Test
    fun freeformEdgesPickResizeCursors() {
        assertEquals(
            CursorHint.RESIZE_EW,
            CursorHints.resizeAt(80f, 300f, listOf(freeform), 1200f, 800f),
        )
        assertEquals(
            CursorHint.RESIZE_NS,
            CursorHints.resizeAt(400f, 60f, listOf(freeform), 1200f, 800f),
        )
        assertEquals(
            CursorHint.RESIZE_NWSE,
            CursorHints.resizeAt(80f, 60f, listOf(freeform), 1200f, 800f),
        )
        assertEquals(
            CursorHint.RESIZE_NESW,
            CursorHints.resizeAt(900f, 60f, listOf(freeform), 1200f, 800f),
        )
        assertNull(CursorHints.resizeAt(400f, 300f, listOf(freeform), 1200f, 800f))
    }

    @Test
    fun maximizedWindowDoesNotShowResizeOnTheDisplayEdge() {
        val maximized = WindowFrame(0f, 0f, 1200f, 800f, focused = true)
        assertNull(CursorHints.resizeAt(2f, 400f, listOf(maximized), 1200f, 800f))
    }

    @Test
    fun textAndClickableChooseIBeamThenHand() {
        assertEquals(CursorHint.TEXT, CursorHints.choose(null, text = true, clickable = true))
        assertEquals(CursorHint.HAND, CursorHints.choose(null, text = false, clickable = true))
        assertEquals(
            CursorHint.RESIZE_EW,
            CursorHints.choose(CursorHint.RESIZE_EW, text = true, clickable = true),
        )
        assertEquals(CursorHint.ARROW, CursorHints.choose(null, text = false, clickable = false))
    }
}
