package app.dexpointer.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextInputFocusTest {
    @Test
    fun editableFieldsAndEditTextsCountAsTextInput() {
        assertTrue(TextInputFocus.isTextInput(true, "android.view.View"))
        assertTrue(TextInputFocus.isTextInput(false, "android.widget.EditText"))
        assertFalse(TextInputFocus.isTextInput(false, "android.widget.Button"))
    }
}
