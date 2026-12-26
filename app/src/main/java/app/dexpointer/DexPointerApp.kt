package app.dexpointer

import android.app.Application
import app.dexpointer.service.PointerNotification

class DexPointerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PointerNotification.ensureChannel(this)
    }
}
