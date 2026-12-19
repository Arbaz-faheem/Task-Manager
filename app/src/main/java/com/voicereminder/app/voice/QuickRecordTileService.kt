package com.voicereminder.app.voice

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile so users can trigger offline voice capture directly from the lock screen
 * or notification shade without unlocking into the app.
 */
class QuickRecordTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Voice Task"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        OffScreenRecordingService.start(this)
    }
}
