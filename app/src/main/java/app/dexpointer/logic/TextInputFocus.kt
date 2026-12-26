package app.dexpointer.logic

object TextInputFocus {
    fun isTextInput(editable: Boolean, className: String?): Boolean {
        if (editable) return true
        val name = className.orEmpty()
        return name.contains("EditText", ignoreCase = true) ||
            name.contains("TextField", ignoreCase = true) ||
            name.contains("AutoComplete", ignoreCase = true)
    }
}
