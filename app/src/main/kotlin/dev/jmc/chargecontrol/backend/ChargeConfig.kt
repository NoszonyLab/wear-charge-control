package dev.jmc.chargecontrol.backend

import kotlin.math.abs

/** The charge limits the app offers. Any other value is shown as the nearest of these. */
object ChargeLimits {
    val VALUES: List<Int> = listOf(80, 85, 90, 95)
    const val DEFAULT = 90

    fun nearest(value: Int): Int = VALUES.minBy { abs(it - value) }
}

/** What the user controls: whether the cap is on and where it stops charging. */
data class ChargeConfig(val enabled: Boolean, val limit: Int) {
    init {
        require(limit in ChargeLimits.VALUES) { "limit $limit is not one of ${ChargeLimits.VALUES}" }
    }

    companion object {
        val DEFAULT = ChargeConfig(enabled = true, limit = ChargeLimits.DEFAULT)
    }
}

/** Where the app keeps the user's setting; the kernel forgets its own at every reboot. */
interface ConfigStore {
    fun load(): ChargeConfig
    fun save(config: ChargeConfig)
}
