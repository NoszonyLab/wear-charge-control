package dev.jmc.chargecontrol.backend

/**
 * Drives the charge limit of the watch kernel (patch 0008 of gw4-oneui6-downgrade):
 * `batt_full_capacity` (50..99 = stop charging there, 0 or 100 = no limit) and
 * `batt_full_capacity_hyst` (1..20: resume at limit minus this). Both are root-only and reset to
 * 100 and 2 at every boot, so the setting lives in a [ConfigStore] and is written again at boot.
 */
class KernelSysfsBackend(
    private val store: ConfigStore,
    private val run: suspend (String) -> RootShell.Outcome = { RootShell.run(it) },
) : ChargeLimitBackend {

    override suspend fun read(): BackendResult<ChargeState> = probe(READ_SCRIPT, store.load())

    override suspend fun update(transform: (ChargeConfig) -> ChargeConfig): BackendResult<ChargeState> {
        val config = transform(store.load())
        // The new state is read in the same su call, right after the write.
        val result = probe(writeScript(config) + READ_SCRIPT, config)
        if (result is BackendResult.Ok) {
            if (!result.value.applied) return BackendResult.Failed("the kernel did not take the limit")
            store.save(config)
        }
        return result
    }

    private suspend fun probe(script: String, config: ChargeConfig): BackendResult<ChargeState> =
        when (val outcome = run(script)) {
            RootShell.Outcome.NoRoot -> BackendResult.NoRoot
            is RootShell.Outcome.Done -> parseProbe(outcome.stdout, config)
                ?.let { BackendResult.Ok(it) }
                ?: BackendResult.NotInstalled
        }

    companion object {
        const val BATTERY = "/sys/class/power_supply/battery"
        const val FULL_CAPACITY = "$BATTERY/batt_full_capacity"
        const val FULL_CAPACITY_HYST = "$BATTERY/batt_full_capacity_hyst"

        /** Charging resumes at limit minus 5, as with the old Magisk module. */
        const val HYSTERESIS = 5
        /** `batt_full_capacity` value for "no limit". */
        const val NO_LIMIT = 100

        /** What `batt_full_capacity` has to hold for [config]. */
        fun kernelLimit(config: ChargeConfig): Int = if (config.enabled) config.limit else NO_LIMIT

        /** Whether the kernel's values match [config]; 0 means no limit to the kernel too. */
        fun matches(config: ChargeConfig, fullCapacity: Int?, hysteresis: Int?): Boolean =
            if (config.enabled) fullCapacity == config.limit && hysteresis == HYSTERESIS
            else fullCapacity == NO_LIMIT || fullCapacity == 0

        internal fun writeScript(config: ChargeConfig): String =
            "echo $HYSTERESIS > $FULL_CAPACITY_HYST\necho ${kernelLimit(config)} > $FULL_CAPACITY\n"

        private val READ_SCRIPT = """
            B=$BATTERY
            if [ -e "${'$'}B/batt_full_capacity" ]; then
              echo "full_capacity=${'$'}(cat ${'$'}B/batt_full_capacity)"
              echo "hyst=${'$'}(cat ${'$'}B/batt_full_capacity_hyst)"
            fi
            echo "capacity=${'$'}(cat ${'$'}B/capacity 2>/dev/null)"
            echo "status=${'$'}(cat ${'$'}B/status 2>/dev/null)"
            echo "misc=${'$'}(cat ${'$'}B/batt_misc_event 2>/dev/null)"
            p=0
            for s in ac usb wireless; do
              [ "${'$'}(cat /sys/class/power_supply/${'$'}s/online 2>/dev/null)" = 1 ] && p=1
            done
            echo "plugged=${'$'}p"
        """.trimIndent()

        /** Parses the read script's output; null when the kernel has no `batt_full_capacity`. */
        internal fun parseProbe(stdout: String, config: ChargeConfig): ChargeState? {
            val values = stdout.lines()
                .mapNotNull { it.split('=', limit = 2).takeIf { kv -> kv.size == 2 } }
                .associate { (k, v) -> k.trim() to v.trim() }
            if ("full_capacity" !in values) return null
            return ChargeState(
                config = config,
                applied = matches(config, values["full_capacity"]?.toIntOrNull(), values["hyst"]?.toIntOrNull()),
                battery = BatteryInfo(
                    capacity = values["capacity"]?.toIntOrNull(),
                    status = values["status"]?.ifEmpty { null },
                    miscEvent = values["misc"]?.toLongOrNull(),
                    plugged = values["plugged"] == "1",
                ),
            )
        }
    }
}
