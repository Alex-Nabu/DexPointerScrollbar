package app.dexpointer.data

import android.content.Context
import android.content.SharedPreferences
import app.dexpointer.logic.PointerSettings
import app.dexpointer.logic.SettingsCodec

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): PointerSettings {
        migrateInvertedScroll()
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
    }
}
