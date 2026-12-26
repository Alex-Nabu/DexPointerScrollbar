package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayTargetTest {
    private val phone = DisplaySnapshot(0, isDefault = true, isPresentation = false, isOn = true, 1080, 2340, 480, "Phone")
    private val dex = DisplaySnapshot(2, isDefault = false, isPresentation = true, isOn = true, 1920, 1080, 240, "DeX")

    @Test
    fun autoPrefersLiveExternalDisplay() {
        val chosen = DisplayTarget.choose(listOf(phone, dex), DisplayPreference.AUTO)
        assertEquals(2, chosen?.id)
    }

    @Test
    fun autoFallsBackToPhoneWhenExternalDisplayIsGone() {
        val chosen = DisplayTarget.choose(listOf(phone), DisplayPreference.AUTO)
        assertEquals(0, chosen?.id)
    }

    @Test
    fun phonePreferenceIgnoresDexDisplay() {
        val chosen = DisplayTarget.choose(listOf(phone, dex), DisplayPreference.PHONE)
        assertEquals(0, chosen?.id)
    }
}
