package app.dexpointer

import android.app.Application
import app.dexpointer.service.PointerNotification
import com.google.android.material.color.DynamicColors

class DexPointerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
        PointerNotification.ensureChannel(this)
    }
}
