package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplaySizePickerTest {
    @Test
    fun externalDisplayIgnoresPhonePanelSize() {
        val phone = DisplaySizeCandidate(1080, 2340, "phone")
        val chosen = DisplaySizePicker.choose(
            candidates = listOf(
                DisplaySizeCandidate(1080, 2340, "window-wrong"),
                DisplaySizeCandidate(1920, 1080, "real"),
            ),
            phoneSize = phone,
            externalDisplay = true,
        )
        assertEquals(1920, chosen?.width)
        assertEquals(1080, chosen?.height)
    }

    @Test
    fun rotatedModeSwapsAxes() {
        val size = DisplaySizePicker.rotatedModeSize(1080, 1920, rotationQuarterTurns = 1)
        assertEquals(1920, size.width)
        assertEquals(1080, size.height)
    }
}
