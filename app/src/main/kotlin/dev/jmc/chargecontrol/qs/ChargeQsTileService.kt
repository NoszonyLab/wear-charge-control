package dev.jmc.chargecontrol.qs

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.jmc.chargecontrol.ChargeControl
import dev.jmc.chargecontrol.R
import dev.jmc.chargecontrol.backend.BackendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick-settings toggle for the cap: active = limit on. */
class ChargeQsTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val backend by lazy { ChargeControl.backend(this) }

    override fun onStartListening() {
        scope.launch { render() }
    }

    override fun onClick() {
        scope.launch {
            qsTile?.apply { state = Tile.STATE_UNAVAILABLE; updateTile() }
            if (backend.update { it.copy(enabled = !it.enabled) } is BackendResult.Ok) {
                ChargeControl.refreshSurfaces(this@ChargeQsTileService)
            }
            render()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun render() {
        val result = backend.read()
        val tile = qsTile ?: return
        when (result) {
            is BackendResult.Ok -> {
                val config = result.value.config
                tile.state = if (config.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = getString(R.string.qs_label)
                tile.subtitle = if (config.enabled) getString(R.string.qs_on, config.limit) else getString(R.string.qs_off)
            }
            else -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.label = getString(R.string.qs_label)
                tile.subtitle = getString(
                    if (result is BackendResult.NoRoot) R.string.error_no_root_short else R.string.error_not_installed_short,
                )
            }
        }
        tile.updateTile()
    }
}
