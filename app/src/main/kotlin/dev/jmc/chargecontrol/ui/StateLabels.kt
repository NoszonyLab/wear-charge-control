package dev.jmc.chargecontrol.ui

import androidx.annotation.StringRes
import dev.jmc.chargecontrol.R
import dev.jmc.chargecontrol.backend.ChargeState

/** What the battery is doing right now, as one short label. */
@StringRes
fun ChargeState.chargingLabel(): Int = when {
    battery.paused -> R.string.state_paused
    battery.status == "Charging" -> R.string.state_charging
    battery.status == "Full" -> R.string.state_full
    battery.plugged -> R.string.state_plugged
    else -> R.string.state_not_charging
}

/** Why the setting is not in effect, or null when it is. */
@StringRes
fun ChargeState.problem(): Int? = if (applied) null else R.string.problem_not_applied
