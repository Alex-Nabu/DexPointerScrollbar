package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class MetaArrowChordTest {
    @Test
    fun cmdLeftSendsMetaThenLeftArrow() {
        assertEquals(
            listOf(
                MetaKeyEventSpec(MetaArrowChord.ACTION_DOWN, MetaArrowChord.KEYCODE_META_LEFT, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_DOWN, MetaArrowChord.KEYCODE_DPAD_LEFT, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_UP, MetaArrowChord.KEYCODE_DPAD_LEFT, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_UP, MetaArrowChord.KEYCODE_META_LEFT, 0),
            ),
            MetaArrowChord.cmdLeft(),
        )
    }

    @Test
    fun cmdDownSendsMetaThenDownArrow() {
        assertEquals(
            listOf(
                MetaKeyEventSpec(MetaArrowChord.ACTION_DOWN, MetaArrowChord.KEYCODE_META_LEFT, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_DOWN, MetaArrowChord.KEYCODE_DPAD_DOWN, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_UP, MetaArrowChord.KEYCODE_DPAD_DOWN, MetaArrowChord.META_LEFT_ON),
                MetaKeyEventSpec(MetaArrowChord.ACTION_UP, MetaArrowChord.KEYCODE_META_LEFT, 0),
            ),
            MetaArrowChord.cmdDown(),
        )
    }
}
