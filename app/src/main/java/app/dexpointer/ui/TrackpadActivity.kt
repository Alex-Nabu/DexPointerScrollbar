package app.dexpointer.ui

import android.content.SharedPreferences
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.haptics.HapticPlayer
import app.dexpointer.service.PointerRuntime
import app.dexpointer.service.TrackpadBridge

class TrackpadActivity : AppCompatActivity(), SharedPreferences.OnSharedPreferenceChangeListener, TrackpadBridge {
    private lateinit var store: SettingsStore
    private lateinit var trackpad: TrackpadView
    private lateinit var phoneInput: EditText
    private lateinit var haptics: HapticPlayer
    private var applyingRemoteText = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The trackpad window stays focusable so key events cannot ANR with
        // "Application does not have a focused window". FLAG_ALT_FOCUSABLE_IM
        // keeps the input method on the DeX display, so its on-screen keyboard
        // stays up while the phone trackpad is touched. The phone keyboard is
        // enabled only when Settings asks for it and a text field is focused.
        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        setContentView(R.layout.activity_trackpad)
        EdgeToEdge.apply(this, findViewById(R.id.trackpadRoot))
        store = SettingsStore(this)
        haptics = HapticPlayer(this)
        trackpad = findViewById(R.id.trackpadView)
        phoneInput = findViewById(R.id.phoneInput)
        trackpad.bind(store.load())
        store.register(this)
        PointerRuntime.trackpad = this

        bindButtons()
        phoneInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (applyingRemoteText) return
                PointerRuntime.service?.commitPhoneText(s?.toString().orEmpty())
            }
        })
        refreshStatus()
    }

    override fun onPause() {
        PointerRuntime.service?.cancelActiveDrag()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        PointerRuntime.trackpad = this
        applyFocusPolicy(phoneInputVisible = phoneInput.visibility == android.view.View.VISIBLE)
        refreshStatus()
    }

    override fun onDestroy() {
        if (PointerRuntime.trackpad === this) PointerRuntime.trackpad = null
        store.unregister(this)
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        runOnUiThread {
            trackpad.bind(store.load())
            bindButtons()
            if (store.load().phoneKeyboard.not()) onPhoneTextFocus(false, "")
            refreshStatus()
        }
    }

    override fun onPhoneTextFocus(focused: Boolean, text: String) {
        runOnUiThread {
            val allowPhoneKeyboard = store.load().phoneKeyboard && focused
            phoneInput.visibility = if (allowPhoneKeyboard) android.view.View.VISIBLE else android.view.View.GONE
            if (allowPhoneKeyboard) {
                applyingRemoteText = true
                if (phoneInput.text?.toString() != text) phoneInput.setText(text)
                phoneInput.setSelection(phoneInput.text?.length ?: 0)
                applyingRemoteText = false
            }
            applyFocusPolicy(allowPhoneKeyboard)
        }
    }

    private fun applyFocusPolicy(phoneInputVisible: Boolean) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        if (phoneInputVisible) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            phoneInput.requestFocus()
            val imm = getSystemService(InputMethodManager::class.java)
            imm.showSoftInput(phoneInput, InputMethodManager.SHOW_IMPLICIT)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            val imm = getSystemService(InputMethodManager::class.java)
            imm.hideSoftInputFromWindow(phoneInput.windowToken, 0)
        }
    }

    private fun bindButtons() {
        val slots = store.load().buttonSlots
        val ids = intArrayOf(R.id.btnSlot0, R.id.btnSlot1, R.id.btnSlot2, R.id.btnSlot3)
        ids.forEachIndexed { index, id ->
            val action = slots[index]
            findViewById<Button>(id).apply {
                text = action.shortLabel()
                setOnClickListener {
                    playButtonHaptic(this)
                    runDisplayAction { service -> service.runQuickAction(action) }
                }
            }
        }
    }

    private fun playButtonHaptic(view: Button) {
        val settings = store.load()
        if (!settings.hapticsEnabled) return
        haptics.playClick(view, settings.hapticIntensity)
    }

    private fun runDisplayAction(action: (app.dexpointer.service.PointerAccessibilityService) -> Boolean) {
        val service = PointerRuntime.service
        if (service == null) {
            refreshStatus()
            return
        }
        val delivered = try {
            action(service)
        } catch (error: RuntimeException) {
            Toast.makeText(this, getString(R.string.trackpad_action_failed, service.currentDisplayName()), Toast.LENGTH_SHORT).show()
            false
        }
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
