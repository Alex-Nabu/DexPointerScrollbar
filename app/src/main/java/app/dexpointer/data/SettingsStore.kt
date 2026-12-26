package app.dexpointer.data

import android.content.Context
import android.content.SharedPreferences
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.QuickAction
import app.dexpointer.logic.SettingsCodec

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): PointerSettings {
        migrateInvertedScroll()
        migrateRemovedWindowBar()
        val values = SettingsCodec.encode(PointerSettings()).keys.associateWith { key ->
            if (prefs.contains(key)) prefs.getString(key, null) else null
        }
        return SettingsCodec.decode(values)
    }

    private fun migrateInvertedScroll() {
        if (prefs.contains(SettingsCodec.KEY_INVERTED_SCROLL)) return
        // Older installs never stored this key. The new default is on.
        prefs.edit().putString(SettingsCodec.KEY_INVERTED_SCROLL, "true").apply()
    }

    private fun migrateRemovedWindowBar() {
        val editor = prefs.edit()
        var changed = false
        if (prefs.contains(KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE)) {
            editor.remove(KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE)
            changed = true
        }
        if (prefs.contains(KEY_WINDOW_BAR_METHOD)) {
            editor.remove(KEY_WINDOW_BAR_METHOD)
            changed = true
        }
        val slots = listOf(
            SettingsCodec.KEY_BUTTON_SLOT_0 to QuickAction.DEFAULT_SLOTS[0],
            SettingsCodec.KEY_BUTTON_SLOT_1 to QuickAction.DEFAULT_SLOTS[1],
            SettingsCodec.KEY_BUTTON_SLOT_2 to QuickAction.DEFAULT_SLOTS[2],
            SettingsCodec.KEY_BUTTON_SLOT_3 to QuickAction.DEFAULT_SLOTS[3],
        )
        for ((key, fallback) in slots) {
            if (prefs.getString(key, null) == QuickAction.REMOVED_SHOW_WINDOW_BAR) {
                editor.putString(key, fallback.name)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    fun save(settings: PointerSettings) {
        val editor = prefs.edit()
        SettingsCodec.encode(settings).forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }

    fun update(transform: (PointerSettings) -> PointerSettings): PointerSettings {
        val next = transform(load()).sanitized()
        save(next)
        return next
    }

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS = "dex_pointer_settings"
        private const val KEY_SHOW_WINDOW_BAR_AT_TOP_EDGE = "show_window_bar_at_top_edge"
        private const val KEY_WINDOW_BAR_METHOD = "window_bar_method"
    }
}
