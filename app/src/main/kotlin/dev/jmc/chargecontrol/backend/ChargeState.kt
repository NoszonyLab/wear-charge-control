package dev.jmc.chargecontrol.backend

/** Battery driver state from sysfs. */
data class BatteryInfo(
    val capacity: Int?,
    val status: String?,
    /** `batt_misc_event`, a bit field of the Samsung battery driver. */
    val miscEvent: Long?,
    /** A charger (AC, USB or wireless) is connected. */
    val plugged: Boolean,
) {
    /** The kernel's charge limit is holding charging back. */
    val paused: Boolean get() = miscEvent != null && miscEvent and MISC_FULL_CAPACITY != 0L

    companion object {
        /** Set in `batt_misc_event` while `batt_full_capacity` holds charging. */
        const val MISC_FULL_CAPACITY = 0x01000000L
    }
}

data class ChargeState(
    /** The user's setting, as the app stores it. */
    val config: ChargeConfig,
    /** False when the kernel's limit differs from [config], e.g. after a reboot before it was applied. */
    val applied: Boolean,
    val battery: BatteryInfo,
)

sealed interface BackendResult<out T> {
    data class Ok<T>(val value: T) : BackendResult<T>
    /** `su` is missing or the request was denied. */
    data object NoRoot : BackendResult<Nothing>
    /** The device has no charge limit this backend can drive. */
    data object NotInstalled : BackendResult<Nothing>
    data class Failed(val message: String) : BackendResult<Nothing>
}

/**
 * Where the charge limit lives. Today the kernel's `batt_full_capacity`; another mechanism can
 * implement the same interface.
 */
interface ChargeLimitBackend {
    suspend fun read(): BackendResult<ChargeState>

    /** Applies [transform] to the stored setting, writes it to the device and returns the new state. */
    suspend fun update(transform: (ChargeConfig) -> ChargeConfig): BackendResult<ChargeState>

    /** Writes the stored setting to the device again (at boot the kernel starts without a limit). */
    suspend fun apply(): BackendResult<ChargeState> = update { it }
}
