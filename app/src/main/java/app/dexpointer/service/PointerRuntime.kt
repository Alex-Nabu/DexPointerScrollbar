package app.dexpointer.service

object PointerRuntime {
    @Volatile
    var service: PointerAccessibilityService? = null

    @Volatile
    var trackpad: TrackpadBridge? = null

    fun isConnected(): Boolean = service != null
}

interface TrackpadBridge {
    fun onPhoneTextFocus(focused: Boolean, text: String)
}
