package dev.jmc.chargecontrol.tile

import dev.jmc.chargecontrol.backend.ChargeConfig
import dev.jmc.chargecontrol.backend.ChargeLimits

/**
 * Clickable ids of the Wear OS Tile.
 *
 * The tile host keeps sending the last clicked id in later tile requests that were not caused by a
 * click (seen on One UI 6 Watch), so a plain "toggle" id would flip the cap again on every refresh.
 * Each rendering therefore stamps its ids with a fresh nonce, and an id is acted on only once.
 */
object TileClicks {
    private const val TOGGLE = "toggle"
    private const val LIMIT = "limit_"
    private const val SEPARATOR = '@'

    fun toggleId(nonce: String) = "$TOGGLE$SEPARATOR$nonce"

    fun limitId(limit: Int, nonce: String) = "$LIMIT$limit$SEPARATOR$nonce"

    /** A new nonce for one rendering of the tile. */
    fun newNonce(nowMillis: Long = System.currentTimeMillis()): String = nowMillis.toString(Character.MAX_RADIX)

    /** The config change an id stands for, or null for an empty, unknown or already handled id. */
    fun actionFor(id: String, lastHandled: String?): ((ChargeConfig) -> ChargeConfig)? {
        if (id.isEmpty() || id == lastHandled || SEPARATOR !in id) return null
        val action = id.substringBefore(SEPARATOR)
        return when {
            action == TOGGLE -> { config -> config.copy(enabled = !config.enabled) }
            action.startsWith(LIMIT) -> action.removePrefix(LIMIT).toIntOrNull()
                ?.takeIf { it in ChargeLimits.VALUES }
                ?.let { limit -> { config -> config.copy(limit = limit) } }
            else -> null
        }
    }
}
