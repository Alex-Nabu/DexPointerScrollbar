package app.dexpointer.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.dexpointer.R
import app.dexpointer.data.SettingsStore

class PointerTileService : TileService() {
    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        val service = PointerRuntime.service
        if (service != null) {
            service.togglePointerVisible()
        } else {
            val store = SettingsStore(this)
            store.update { it.copy(pointerVisible = !it.pointerVisible) }
        }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val visible = PointerRuntime.service?.isPointerVisible()
            ?: SettingsStore(this).load().pointerVisible
        tile.state = if (visible) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            tile.subtitle = getString(if (visible) R.string.pointer_on else R.string.pointer_off)
        }
        tile.updateTile()
    }
}
