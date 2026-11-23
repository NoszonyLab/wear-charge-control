package dev.jmc.chargecontrol

import android.content.ComponentName
import android.content.Context
import dev.jmc.chargecontrol.backend.ChargeLimitBackend
import dev.jmc.chargecontrol.backend.MagiskModuleBackend
import dev.jmc.chargecontrol.qs.ChargeQsTileService
import dev.jmc.chargecontrol.tile.ChargeTileService
import androidx.wear.tiles.TileService as WearTileService
import android.service.quicksettings.TileService as QsTileService

object ChargeControl {
    val backend: ChargeLimitBackend = MagiskModuleBackend()

    /** Asks the Wear OS Tile and the quick-settings tile to re-read the state. */
    fun refreshSurfaces(context: Context) {
        // The updater binds to the tile host; with a service's context the binding leaks when the service stops.
        WearTileService.getUpdater(context.applicationContext).requestUpdate(ChargeTileService::class.java)
        refreshQsTile(context)
    }

    fun refreshQsTile(context: Context) {
        runCatching {
            QsTileService.requestListeningState(context, ComponentName(context, ChargeQsTileService::class.java))
        }
    }
}
