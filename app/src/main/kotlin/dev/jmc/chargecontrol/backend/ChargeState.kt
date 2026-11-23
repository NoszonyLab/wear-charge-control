package dev.jmc.chargecontrol.backend

/** One line of the module's `/dev/charge-limit/status`. */
data class ModuleStatus(
    val running: Boolean,
    val enabled: Boolean?,
    val limit: Int?,
    val resume: Int?,
    val slate: Int?,
) {
    companion object {
        /** Parses `enabled=1 limit=90 resume=85 slate=1` or `stopped slate=0`; null for blank input. */
        fun parse(line: String?): ModuleStatus? {
            val tokens = line?.trim()?.split(Regex("""\s+"""))?.filter { it.isNotEmpty() }
            if (tokens.isNullOrEmpty()) return null
            val values = tokens.mapNotNull { token ->
                token.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
            }.toMap()
            return ModuleStatus(
                running = "stopped" !in tokens,
                enabled = values["enabled"]?.let { it == "1" },
                limit = values["limit"]?.toIntOrNull(),
                resume = values["resume"]?.toIntOrNull(),
                slate = values["slate"]?.toIntOrNull(),
            )
        }
    }
}

/** Battery driver state from sysfs. */
data class BatteryInfo(
    val capacity: Int?,
    val status: String?,
    val slate: Int?,
    /** A charger (AC, USB or wireless) is connected. */
    val plugged: Boolean,
) {
    /** Slate mode on with a charger connected: the limit is holding charging back. */
    val paused: Boolean get() = slate == 1 && plugged
}

data class ChargeState(
    /** The config file as the app shows it (limit snapped to one of [ChargeLimits.VALUES]). */
    val config: ChargeConfig,
    /** False when the module is disabled or marked for removal in Magisk: no limit applies. */
    val moduleActive: Boolean,
    /** Null when the status file is missing (the module's loop never ran). */
    val status: ModuleStatus?,
    val battery: BatteryInfo,
)

sealed interface BackendResult<out T> {
    data class Ok<T>(val value: T) : BackendResult<T>
    /** `su` is missing or the request was denied. */
    data object NoRoot : BackendResult<Nothing>
    /** The backend this app drives is not on the device. */
    data object NotInstalled : BackendResult<Nothing>
    data class Failed(val message: String) : BackendResult<Nothing>
}

/**
 * Where the charge limit lives. Today only the `charge-limit` Magisk module; a kernel backend
 * (sysfs `batt_full_capacity`) can implement the same interface later.
 */
interface ChargeLimitBackend {
    suspend fun read(): BackendResult<ChargeState>

    /**
     * Applies [transform] to the current config and stores it. Returns the state read before the
     * write with the new config in it; the module's status line may still show the old values.
     */
    suspend fun update(transform: (ChargeConfig) -> ChargeConfig): BackendResult<ChargeState>
}
