package com.example.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.ir.ButtonSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile firing the active remote's Power command directly
 * from the notification shade.
 */
class PulseIrTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            updateTile()
        }
        val appCtx = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            PulseIrWidgetProvider.transmitSectionForActiveRemote(appCtx, ButtonSection.POWER)
            qsTile?.apply {
                state = Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }
}
