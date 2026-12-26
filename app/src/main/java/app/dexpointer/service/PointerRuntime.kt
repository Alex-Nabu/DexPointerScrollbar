package app.dexpointer.service

object PointerRuntime {
    @Volatile
    var service: PointerAccessibilityService? = null

    fun isConnected(): Boolean = service != null
}
