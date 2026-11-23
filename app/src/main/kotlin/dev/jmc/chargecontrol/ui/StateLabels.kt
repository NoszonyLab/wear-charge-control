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

/** Why the configured limit does not apply, or null when it does (or is switched off on purpose). */
@StringRes
fun ChargeState.moduleProblem(): Int? = when {
    !moduleActive -> R.string.problem_module_disabled
    status == null || !status.running -> R.string.problem_module_stopped
    else -> null
}
