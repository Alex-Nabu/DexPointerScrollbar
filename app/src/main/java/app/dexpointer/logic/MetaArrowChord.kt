package app.dexpointer.logic

/**
 * Hardware-style Meta/Cmd + arrow chords for the experimental DeX window shortcuts.
 *
 * Values match [android.view.KeyEvent] so the service can build events without
 * pulling Android types into this logic.
 */
data class MetaKeyEventSpec(
    val action: Int,
    val keyCode: Int,
    val metaState: Int,
)

object MetaArrowChord {
    const val ACTION_DOWN = 0
    const val ACTION_UP = 1
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_META_LEFT = 117
    const val META_META_ON = 0x00010000
    const val META_META_LEFT_ON = 0x00020000
    const val META_LEFT_ON = META_META_ON or META_META_LEFT_ON

    fun cmdLeft(): List<MetaKeyEventSpec> = chord(KEYCODE_DPAD_LEFT)

    fun cmdDown(): List<MetaKeyEventSpec> = chord(KEYCODE_DPAD_DOWN)

    private fun chord(arrowKeyCode: Int): List<MetaKeyEventSpec> = listOf(
        MetaKeyEventSpec(ACTION_DOWN, KEYCODE_META_LEFT, META_LEFT_ON),
        MetaKeyEventSpec(ACTION_DOWN, arrowKeyCode, META_LEFT_ON),
        MetaKeyEventSpec(ACTION_UP, arrowKeyCode, META_LEFT_ON),
        MetaKeyEventSpec(ACTION_UP, KEYCODE_META_LEFT, 0),
    )
}
