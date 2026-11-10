package com.scrollrevise.app

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: pull down the notification shade and tap to switch revision mode on/off. */
class RevisionTileService : TileService() {

    private val settings get() = AppGraph.get(this).settings

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        settings.enabled = !settings.enabled
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = settings.enabled
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (on) "On" else "Off"
        }
        tile.updateTile()
    }
}
