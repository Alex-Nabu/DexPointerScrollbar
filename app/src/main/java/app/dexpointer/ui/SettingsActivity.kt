package app.dexpointer.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.dexpointer.R
import app.dexpointer.data.SettingsStore
import app.dexpointer.logic.CursorStyle
import app.dexpointer.logic.DisplayPreference
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.QuickAction
import app.dexpointer.logic.ScrollSpeed
import app.dexpointer.logic.SidebarSide
import app.dexpointer.logic.TouchpadGestureRecognizer
import app.dexpointer.logic.WindowBarMethod
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {
    private lateinit var store: SettingsStore
    private var bindingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        EdgeToEdge.apply(this, findViewById(R.id.settingsRoot))
        store = SettingsStore(this)
        bind(store.load())
    }

    private fun bind(settings: PointerSettings) {
        bindingUi = true
        seek(R.id.seekCursorSize, progressOf(settings.cursorSizeDp, PointerSettings.MIN_CURSOR_DP, PointerSettings.MAX_CURSOR_DP))
        seek(R.id.seekSpeed, progressOf(settings.cursorSpeed, PointerSettings.MIN_SPEED, PointerSettings.MAX_SPEED))
        seek(R.id.seekAccel, progressOf(settings.cursorAcceleration, PointerSettings.MIN_ACCEL, PointerSettings.MAX_ACCEL))
        seek(R.id.seekSidebarWidth, progressOf(settings.sidebarWidthDp, PointerSettings.MIN_SIDEBAR_DP, PointerSettings.MAX_SIDEBAR_DP))
        seek(R.id.seekSidebarOpacity, (settings.sidebarOpacity * 100).toInt())
        seek(R.id.seekHaptic, (settings.hapticIntensity * 100).toInt())
        seek(R.id.seekAutoHide, (settings.autoHideMs / 1000L).toInt())
        seek(R.id.seekWheelScroll, progressOf(settings.wheelScrollSpeed, ScrollSpeed.MIN, ScrollSpeed.MAX))
        seek(R.id.seekTrackpadScroll, progressOf(settings.trackpadScrollSpeed, ScrollSpeed.MIN, ScrollSpeed.MAX))
        seek(
            R.id.seekDragHold,
            progressOf(
                settings.dragHoldMs.toFloat(),
                TouchpadGestureRecognizer.MIN_DRAG_HOLD_MS.toFloat(),
                TouchpadGestureRecognizer.MAX_DRAG_HOLD_MS.toFloat(),
            ),
        )
        seek(
            R.id.seekRightClickHold,
            progressOf(
                settings.rightClickHoldMs.toFloat(),
                TouchpadGestureRecognizer.MIN_RIGHT_CLICK_HOLD_MS.toFloat(),
                TouchpadGestureRecognizer.MAX_RIGHT_CLICK_HOLD_MS.toFloat(),
            ),
        )
        findViewById<MaterialSwitch>(R.id.switchHaptics).isChecked = settings.hapticsEnabled
        findViewById<MaterialSwitch>(R.id.switchNaturalScroll).isChecked = settings.naturalScroll
        findViewById<MaterialSwitch>(R.id.switchInvertedScroll).isChecked = settings.invertedScroll
        findViewById<MaterialSwitch>(R.id.switchMotionTrail).isChecked = settings.motionTrail
        findViewById<MaterialSwitch>(R.id.switchPhoneKeyboard).isChecked = settings.phoneKeyboard
        findViewById<MaterialSwitch>(R.id.switchShowWindowBarAtTopEdge).isChecked = settings.showWindowBarAtTopEdge
        findViewById<RadioGroup>(R.id.pointerStyleGroup).check(
            if (settings.cursorStyle == CursorStyle.DOT) R.id.styleDot else R.id.styleArrow,
        )
        findViewById<RadioGroup>(R.id.sidebarSideGroup).check(
            if (settings.sidebarSide == SidebarSide.LEFT) R.id.sideLeft else R.id.sideRight,
        )
        findViewById<RadioGroup>(R.id.displayGroup).check(
            when (settings.displayPreference) {
                DisplayPreference.PHONE -> R.id.displayPhone
                DisplayPreference.EXTERNAL -> R.id.displayExternal
                DisplayPreference.AUTO -> R.id.displayAuto
            },
        )
        val colorIndex = PointerSettings.CURSOR_COLORS.indexOf(settings.cursorColor).coerceAtLeast(0)
        seek(R.id.seekColor, colorIndex)
        bindSlots(settings)
        bindWindowBarMethod(settings)
        updateLabels(settings)
        bindingUi = false

        listen(R.id.seekCursorSize) { saveFromUi() }
        listen(R.id.seekSpeed) { saveFromUi() }
        listen(R.id.seekAccel) { saveFromUi() }
        listen(R.id.seekSidebarWidth) { saveFromUi() }
        listen(R.id.seekSidebarOpacity) { saveFromUi() }
        listen(R.id.seekHaptic) { saveFromUi() }
        listen(R.id.seekAutoHide) { saveFromUi() }
        listen(R.id.seekWheelScroll) { saveFromUi() }
        listen(R.id.seekTrackpadScroll) { saveFromUi() }
        listen(R.id.seekDragHold) { saveFromUi() }
        listen(R.id.seekRightClickHold) { saveFromUi() }
        listen(R.id.seekColor) { saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchHaptics).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchNaturalScroll).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchInvertedScroll).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchMotionTrail).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchPhoneKeyboard).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<MaterialSwitch>(R.id.switchShowWindowBarAtTopEdge).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<RadioGroup>(R.id.sidebarSideGroup).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<RadioGroup>(R.id.pointerStyleGroup).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<RadioGroup>(R.id.displayGroup).setOnCheckedChangeListener { _, _ -> saveFromUi() }
        findViewById<Spinner>(R.id.windowBarMethod).onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, rowId: Long) {
                saveFromUi()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
        slotIds().forEach { id ->
            findViewById<Spinner>(id).onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, rowId: Long) {
                    saveFromUi()
                }
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            }
        }
    }

    private fun bindSlots(settings: PointerSettings) {
        val labels = QuickAction.entries.map { actionLabel(it) }
        slotIds().forEachIndexed { index, id ->
            val spinner = findViewById<Spinner>(id)
            if (spinner.adapter == null) {
                spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            }
            spinner.setSelection(QuickAction.entries.indexOf(settings.buttonSlots[index]).coerceAtLeast(0))
        }
    }

    private fun bindWindowBarMethod(settings: PointerSettings) {
        val spinner = findViewById<Spinner>(R.id.windowBarMethod)
        if (spinner.adapter == null) {
            spinner.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                WindowBarMethod.entries.map { it.pickerLabel() },
            )
        }
        spinner.setSelection(WindowBarMethod.entries.indexOf(settings.windowBarMethod).coerceAtLeast(0))
    }

    private fun slotIds(): IntArray = intArrayOf(R.id.slot0Action, R.id.slot1Action, R.id.slot2Action, R.id.slot3Action)

    private fun actionLabel(action: QuickAction): String = getString(
        when (action) {
            QuickAction.CLOSE -> R.string.action_close
            QuickAction.HOME -> R.string.action_home
            QuickAction.BACK -> R.string.action_back
            QuickAction.RECENTS -> R.string.action_recents
            QuickAction.ZOOM_IN -> R.string.action_zoom_in
            QuickAction.ZOOM_OUT -> R.string.action_zoom_out
            QuickAction.NOTIFICATIONS -> R.string.action_notifications
            QuickAction.SCREENSHOT -> R.string.action_screenshot
            QuickAction.SCROLL_TOP -> R.string.action_scroll_top
            QuickAction.MIDDLE_CLICK -> R.string.action_middle_click
            QuickAction.COPY -> R.string.action_copy
            QuickAction.PASTE -> R.string.action_paste
            QuickAction.SELECT_ALL -> R.string.action_select_all
            QuickAction.LOCK_SCREEN -> R.string.action_lock_screen
            QuickAction.TOGGLE_PHONE_KEYBOARD -> R.string.action_toggle_phone_keyboard
            QuickAction.SHOW_WINDOW_BAR -> R.string.action_show_window_bar
        },
    )

    private fun selectedSlots(): List<QuickAction> {
        return slotIds().map { id ->
            QuickAction.entries[findViewById<Spinner>(id).selectedItemPosition.coerceIn(0, QuickAction.entries.lastIndex)]
        }
    }

    private fun saveFromUi() {
        if (bindingUi) return
        val current = store.load()
        val colorIndex = findViewById<SeekBar>(R.id.seekColor).progress
            .coerceIn(0, PointerSettings.CURSOR_COLORS.lastIndex)
        val next = current.copy(
            cursorSizeDp = valueOf(R.id.seekCursorSize, PointerSettings.MIN_CURSOR_DP, PointerSettings.MAX_CURSOR_DP),
            cursorColor = PointerSettings.CURSOR_COLORS[colorIndex],
            cursorSpeed = valueOf(R.id.seekSpeed, PointerSettings.MIN_SPEED, PointerSettings.MAX_SPEED),
            cursorAcceleration = valueOf(R.id.seekAccel, PointerSettings.MIN_ACCEL, PointerSettings.MAX_ACCEL),
            sidebarWidthDp = valueOf(R.id.seekSidebarWidth, PointerSettings.MIN_SIDEBAR_DP, PointerSettings.MAX_SIDEBAR_DP),
            sidebarOpacity = findViewById<SeekBar>(R.id.seekSidebarOpacity).progress / 100f,
            hapticIntensity = findViewById<SeekBar>(R.id.seekHaptic).progress / 100f,
            autoHideMs = findViewById<SeekBar>(R.id.seekAutoHide).progress * 1000L,
            hapticsEnabled = findViewById<MaterialSwitch>(R.id.switchHaptics).isChecked,
            naturalScroll = findViewById<MaterialSwitch>(R.id.switchNaturalScroll).isChecked,
            invertedScroll = findViewById<MaterialSwitch>(R.id.switchInvertedScroll).isChecked,
            motionTrail = findViewById<MaterialSwitch>(R.id.switchMotionTrail).isChecked,
            phoneKeyboard = findViewById<MaterialSwitch>(R.id.switchPhoneKeyboard).isChecked,
            showWindowBarAtTopEdge = findViewById<MaterialSwitch>(R.id.switchShowWindowBarAtTopEdge).isChecked,
            windowBarMethod = WindowBarMethod.entries[
                findViewById<Spinner>(R.id.windowBarMethod).selectedItemPosition
                    .coerceIn(0, WindowBarMethod.entries.lastIndex)
            ],
            cursorStyle = if (findViewById<RadioGroup>(R.id.pointerStyleGroup).checkedRadioButtonId == R.id.styleDot) {
                CursorStyle.DOT
            } else {
                CursorStyle.ARROW
            },
            wheelScrollSpeed = valueOf(R.id.seekWheelScroll, ScrollSpeed.MIN, ScrollSpeed.MAX),
            trackpadScrollSpeed = valueOf(R.id.seekTrackpadScroll, ScrollSpeed.MIN, ScrollSpeed.MAX),
            dragHoldMs = valueOf(
                R.id.seekDragHold,
                TouchpadGestureRecognizer.MIN_DRAG_HOLD_MS.toFloat(),
                TouchpadGestureRecognizer.MAX_DRAG_HOLD_MS.toFloat(),
            ).toLong(),
            rightClickHoldMs = valueOf(
                R.id.seekRightClickHold,
                TouchpadGestureRecognizer.MIN_RIGHT_CLICK_HOLD_MS.toFloat(),
                TouchpadGestureRecognizer.MAX_RIGHT_CLICK_HOLD_MS.toFloat(),
            ).toLong(),
            sidebarSide = if (findViewById<RadioGroup>(R.id.sidebarSideGroup).checkedRadioButtonId == R.id.sideLeft) {
                SidebarSide.LEFT
            } else {
                SidebarSide.RIGHT
            },
            displayPreference = when (findViewById<RadioGroup>(R.id.displayGroup).checkedRadioButtonId) {
                R.id.displayPhone -> DisplayPreference.PHONE
                R.id.displayExternal -> DisplayPreference.EXTERNAL
                else -> DisplayPreference.AUTO
            },
            buttonSlots = selectedSlots(),
        )
        store.save(next)
        updateLabels(next.sanitized())
    }

    private fun updateLabels(settings: PointerSettings) {
        findViewById<TextView>(R.id.labelCursorSize).text =
            getString(R.string.setting_cursor_size, settings.cursorSizeDp.toInt())
        findViewById<TextView>(R.id.labelSpeed).text =
            getString(R.string.setting_speed, settings.cursorSpeed)
        findViewById<TextView>(R.id.labelAccel).text =
            getString(R.string.setting_accel, settings.cursorAcceleration)
        findViewById<TextView>(R.id.labelSidebarWidth).text =
            getString(R.string.setting_sidebar_width, settings.sidebarWidthDp.toInt())
        findViewById<TextView>(R.id.labelSidebarOpacity).text =
            getString(R.string.setting_sidebar_opacity, (settings.sidebarOpacity * 100).toInt())
        findViewById<TextView>(R.id.labelHaptic).text =
            getString(R.string.setting_haptic, (settings.hapticIntensity * 100).toInt())
        findViewById<TextView>(R.id.labelWheelScroll).text =
            getString(R.string.setting_wheel_scroll, settings.wheelScrollSpeed)
        findViewById<TextView>(R.id.labelTrackpadScroll).text =
            getString(R.string.setting_trackpad_scroll, settings.trackpadScrollSpeed)
        findViewById<TextView>(R.id.labelDragHold).text =
            getString(R.string.setting_drag_hold, settings.dragHoldMs)
        findViewById<TextView>(R.id.labelRightClickHold).text =
            getString(R.string.setting_right_click_hold, settings.rightClickHoldMs)
        findViewById<TextView>(R.id.labelAutoHide).text =
            if (settings.autoHideMs == 0L) getString(R.string.setting_auto_hide_off)
            else getString(R.string.setting_auto_hide, settings.autoHideMs / 1000L)
    }

    private fun seek(id: Int, progress: Int) {
        findViewById<SeekBar>(id).progress = progress
    }

    private fun listen(id: Int, onChange: () -> Unit) {
        findViewById<SeekBar>(id).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) onChange()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun progressOf(value: Float, min: Float, max: Float): Int {
        return (((value - min) / (max - min)) * 100f).toInt().coerceIn(0, 100)
    }

    private fun valueOf(id: Int, min: Float, max: Float): Float {
        val progress = findViewById<SeekBar>(id).progress / 100f
        return min + (max - min) * progress
    }
}
