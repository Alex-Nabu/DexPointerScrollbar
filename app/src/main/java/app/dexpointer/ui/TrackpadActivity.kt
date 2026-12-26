package app.dexpointer.ui

import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.service.PointerRuntime

class TrackpadActivity : AppCompatActivity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: SettingsStore
    private lateinit var trackpad: TrackpadView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_trackpad)
        EdgeToEdge.apply(this, findViewById(R.id.trackpadRoot))
        store = SettingsStore(this)
        trackpad = findViewById(R.id.trackpadView)
        trackpad.bind(store.load())
        store.register(this)

        findViewById<Button>(R.id.btnBack).setOnClickListener { runDisplayAction { it.globalBack() } }
        findViewById<Button>(R.id.btnHome).setOnClickListener { runDisplayAction { it.globalHome() } }
        findViewById<Button>(R.id.btnRecents).setOnClickListener { runDisplayAction { it.globalRecents() } }
        findViewById<Button>(R.id.btnNotifications).setOnClickListener {
            runDisplayAction { it.globalNotifications() }
        }
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        store.unregister(this)
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        runOnUiThread {
            trackpad.bind(store.load())
            refreshStatus()
        }
    }

    private fun runDisplayAction(action: (app.dexpointer.service.PointerAccessibilityService) -> Boolean) {
        val service = PointerRuntime.service
        if (service == null) {
            refreshStatus()
            return
        }
        val delivered = action(service)
        if (!delivered) {
            findViewById<TextView>(R.id.trackpadStatus).text =
                getString(R.string.trackpad_action_failed, service.currentDisplayName())
        } else {
            refreshStatus()
        }
    }

    private fun refreshStatus() {
        val status = findViewById<TextView>(R.id.trackpadStatus)
        val service = PointerRuntime.service
        status.text = if (service == null) {
            getString(R.string.status_service_off)
        } else {
            getString(R.string.trackpad_status, service.currentDisplayName())
        }
    }
}
