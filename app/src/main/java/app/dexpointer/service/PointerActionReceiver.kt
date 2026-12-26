package app.dexpointer.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PointerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            PointerNotification.ACTION_TOGGLE -> PointerRuntime.service?.togglePointerVisible()
            PointerNotification.ACTION_SHOW_TRACKPAD -> {
                val launch = Intent(context, app.dexpointer.ui.TrackpadActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
            }
        }
    }
}
