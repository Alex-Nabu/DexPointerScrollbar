package app.dexpointer.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.service.PointerRuntime

class MainActivity : AppCompatActivity() {
    private lateinit var store: SettingsStore
    private lateinit var status: TextView
    private lateinit var restrictedHint: TextView

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        EdgeToEdge.apply(this, findViewById(R.id.mainRoot))
        store = SettingsStore(this)
        status = findViewById(R.id.statusText)
        restrictedHint = findViewById(R.id.restrictedHint)

        findViewById<Button>(R.id.openAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.openAppInfo).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(
                    android.net.Uri.parse("package:$packageName"),
                ),
            )
        }
        findViewById<Button>(R.id.openTrackpad).setOnClickListener {
            startActivity(Intent(this, TrackpadActivity::class.java))
        }
        findViewById<Button>(R.id.openSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.togglePointer).setOnClickListener {
            val service = PointerRuntime.service
            if (service != null) {
                service.togglePointerVisible()
            } else {
                store.update { it.copy(pointerVisible = !it.pointerVisible) }
            }
            refresh()
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        openTrackpadIfRequested(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTrackpadIfRequested(intent)
    }

    private fun openTrackpadIfRequested(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_TRACKPAD, false) != true) return
        intent.removeExtra(EXTRA_OPEN_TRACKPAD)
        startActivity(Intent(this, TrackpadActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val enabled = PointerRuntime.isConnected() || isAccessibilityEnabled()
        val visible = PointerRuntime.service?.isPointerVisible() ?: store.load().pointerVisible
        val display = PointerRuntime.service?.currentDisplayName()
        status.text = when {
            !enabled -> getString(R.string.status_service_off)
            display != null -> getString(R.string.status_service_on_display, display)
            else -> getString(R.string.status_service_on)
        }
        restrictedHint.text = getString(R.string.restricted_settings_hint)
        findViewById<Button>(R.id.togglePointer).text =
            getString(if (visible) R.string.hide_pointer else R.string.show_pointer)
        findViewById<Button>(R.id.openTrackpad).isEnabled = enabled
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${app.dexpointer.service.PointerAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    companion object {
        const val EXTRA_OPEN_TRACKPAD = "open_trackpad"
    }
}
