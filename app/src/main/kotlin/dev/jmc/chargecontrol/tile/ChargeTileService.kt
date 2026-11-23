package dev.jmc.chargecontrol.tile

import android.content.ComponentName
import android.util.Log
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.material3.ButtonDefaults.filledButtonColors
import androidx.wear.protolayout.material3.ButtonDefaults.filledTonalButtonColors
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.buttonGroup
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textButton
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.loadAction
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.tile
import androidx.wear.tiles.timeline
import androidx.wear.tiles.timelineEntry
import dev.jmc.chargecontrol.ChargeControl
import dev.jmc.chargecontrol.R
import dev.jmc.chargecontrol.backend.BackendResult
import dev.jmc.chargecontrol.backend.ChargeLimits
import dev.jmc.chargecontrol.backend.ChargeState
import dev.jmc.chargecontrol.ui.MainActivity
import dev.jmc.chargecontrol.ui.chargingLabel

/**
 * Wear OS Tile: the four limits as buttons and the cap switch on the edge button. Clicks are
 * load actions, so the tile itself writes the config (through `su`) and renders the result.
 */
class ChargeTileService : Material3TileService() {
    private val backend by lazy { ChargeControl.backend(this) }

    override suspend fun MaterialScope.tileResponse(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        val clicked = requestParams.currentState.lastClickableId
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val transform = TileClicks.actionFor(clicked, prefs.getString(KEY_HANDLED_CLICK, null))
        val result = if (transform != null) {
            // Stored before the write: missing a click beats flipping the cap twice.
            prefs.edit().putString(KEY_HANDLED_CLICK, clicked).commit()
            Log.d(TAG, "click $clicked")
            backend.update(transform).also {
                // This response renders the new state itself, so only the quick-settings tile needs a nudge.
                if (it is BackendResult.Ok) ChargeControl.refreshQsTile(this@ChargeTileService)
            }
        } else {
            backend.read()
        }
        val nonce = TileClicks.newNonce()
        val layout = when (result) {
            is BackendResult.Ok -> stateLayout(result.value, nonce)
            BackendResult.NoRoot -> problemLayout(R.string.error_no_root_short)
            BackendResult.NotInstalled -> problemLayout(R.string.error_not_installed_short)
            is BackendResult.Failed -> problemLayout(R.string.error_generic)
        }
        return tile(timeline = timeline(timelineEntry(layout)))
    }

    private fun MaterialScope.stateLayout(state: ChargeState, nonce: String): LayoutElement {
        val config = state.config
        val capacity = state.battery.capacity?.let { "$it%" } ?: "?"
        return primaryLayout(
            titleSlot = { text(getString(R.string.tile_title).layoutString) },
            mainSlot = {
                LayoutElementBuilders.Column.Builder()
                    .setWidth(expand())
                    .setHeight(wrap())
                    .addContent(
                        text(
                            getString(R.string.battery_line, capacity, getString(state.chargingLabel())).layoutString,
                            typography = Typography.BODY_MEDIUM,
                        ),
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
                    .addContent(
                        buttonGroup(height = dp(LIMIT_BUTTON_HEIGHT)) {
                            ChargeLimits.VALUES.forEach { value ->
                                buttonGroupItem {
                                    textButton(
                                        onClick = clickable(loadAction(), TileClicks.limitId(value, nonce)),
                                        labelContent = { text(value.toString().layoutString) },
                                        // Equal shares of the row; the default fixed size leaves no room for the fourth.
                                        width = expand(),
                                        height = expand(),
                                        colors = if (config.limit == value) filledButtonColors() else filledTonalButtonColors(),
                                    )
                                }
                            }
                        },
                    )
                    .build()
            },
            bottomSlot = {
                textEdgeButton(
                    onClick = clickable(loadAction(), TileClicks.toggleId(nonce)),
                    colors = if (config.enabled) filledButtonColors() else filledTonalButtonColors(),
                    labelContent = {
                        text(
                            (if (config.enabled) getString(R.string.tile_on, config.limit)
                            else getString(R.string.tile_off)).layoutString,
                        )
                    },
                )
            },
        )
    }

    private fun MaterialScope.problemLayout(message: Int): LayoutElement = primaryLayout(
        titleSlot = { text(getString(R.string.tile_title).layoutString) },
        mainSlot = { text(getString(message).layoutString, maxLines = 3) },
        bottomSlot = {
            textEdgeButton(
                onClick = clickable(
                    ActionBuilders.launchAction(ComponentName(this@ChargeTileService, MainActivity::class.java)),
                    ID_OPEN,
                ),
                labelContent = { text(getString(R.string.tile_open).layoutString) },
            )
        },
    )

    private companion object {
        const val TAG = "ChargeTile"
        const val PREFS = "tile"
        const val KEY_HANDLED_CLICK = "handled_click"
        const val ID_OPEN = "open"
        const val LIMIT_BUTTON_HEIGHT = 56f
    }
}
