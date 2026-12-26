package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollHapticsTest {
    @Test
    fun ticksFireOncePerTickDistance() {
        val mapper = ScrollHapticMapper(tickDistancePx = 20f, intensity = 0.8f, enabled = true)
        assertTrue(mapper.consume(12f).isEmpty())
        val ticks = mapper.consume(30f)
        assertEquals(2, ticks.size)
        assertEquals(0.8f, ticks.first().intensity, 0.001f)
        assertEquals(2f, mapper.pendingDistance(), 0.01f)
    }

    @Test
    fun disabledOrZeroIntensityProducesNoTicks() {
        val off = ScrollHapticMapper(10f, 1f, enabled = false)
        assertTrue(off.consume(100f).isEmpty())
        val silent = ScrollHapticMapper(10f, 0f, enabled = true)
        assertTrue(silent.consume(100f).isEmpty())
    }

    @Test
    fun wheelDragDownScrollsContentDown() {
        assertEquals(-15f, ScrollMapping.wheelDelta(15f), 0.001f)
        assertEquals(12f, ScrollMapping.contentDelta(12f, natural = true), 0.001f)
        assertEquals(-12f, ScrollMapping.contentDelta(12f, natural = false), 0.001f)
    }

    @Test
    fun invertedScrollReversesWheelAndTrackpadDeltas() {
        assertEquals(15f, ScrollMapping.invert(ScrollMapping.wheelDelta(15f), inverted = true), 0.001f)
        assertEquals(-15f, ScrollMapping.invert(ScrollMapping.wheelDelta(15f), inverted = false), 0.001f)
        val trackpad = ScrollMapping.contentDelta(12f, natural = true)
        assertEquals(-12f, ScrollMapping.invert(trackpad, inverted = true), 0.001f)
        assertEquals(12f, ScrollMapping.invert(trackpad, inverted = false), 0.001f)
    }
}
