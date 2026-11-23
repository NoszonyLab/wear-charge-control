package dev.jmc.chargecontrol.backend

/**
 * Drives the `charge-limit` Magisk module: its config file in `/data/adb/charge-limit/` and its
 * status line in `/dev/charge-limit/status`. See the module's README for the file formats.
 */
class MagiskModuleBackend(
    private val run: suspend (String) -> RootShell.Outcome = { RootShell.run(it) },
) : ChargeLimitBackend {

    override suspend fun read(): BackendResult<ChargeState> =
        when (val probe = probe()) {
            is Probe.Ok -> BackendResult.Ok(probe.state)
            is Probe.Error -> probe.result
        }

    override suspend fun update(transform: (ChargeConfig) -> ChargeConfig): BackendResult<ChargeState> {
        val probe = probe()
        if (probe is Probe.Error) return probe.result
        probe as Probe.Ok
        val config = transform(probe.state.config)
        val content = ConfigFile.render(probe.configText, config)
        return when (val outcome = run(writeScript(content))) {
            RootShell.Outcome.NoRoot -> BackendResult.NoRoot
            is RootShell.Outcome.Done ->
                if (outcome.stdout.lines().contains(WRITTEN)) BackendResult.Ok(probe.state.copy(config = config))
                else BackendResult.Failed(outcome.stderr.trim().ifEmpty { "write failed (${outcome.exitCode})" })
        }
    }

    private sealed interface Probe {
        data class Ok(val state: ChargeState, val configText: String?) : Probe
        data class Error(val result: BackendResult<Nothing>) : Probe
    }

    private suspend fun probe(): Probe =
        when (val outcome = run(READ_SCRIPT)) {
            RootShell.Outcome.NoRoot -> Probe.Error(BackendResult.NoRoot)
            is RootShell.Outcome.Done -> parseProbe(outcome.stdout)
                ?.let { (state, text) -> Probe.Ok(state, text) }
                ?: Probe.Error(BackendResult.NotInstalled)
        }

    companion object {
        const val MODULE_DIR = "/data/adb/modules/charge-limit"
        const val CONFIG_DIR = "/data/adb/charge-limit"
        const val CONFIG = "$CONFIG_DIR/config"
        const val STATUS = "/dev/charge-limit/status"
        const val BATTERY = "/sys/class/power_supply/battery"

        private const val SECTION = "@@charge-control:"
        private const val WRITTEN = "${SECTION}written"

        private val READ_SCRIPT = """
            M=$MODULE_DIR
            if [ -d "${'$'}M" ]; then
              echo ${SECTION}module
              [ -e "${'$'}M/disable" ] && echo disable
              [ -e "${'$'}M/remove" ] && echo remove
            fi
            if [ -f $CONFIG ]; then
              echo ${SECTION}config
              cat $CONFIG
              echo
            fi
            echo ${SECTION}status
            cat $STATUS 2>/dev/null
            echo ${SECTION}battery
            echo "capacity=${'$'}(cat $BATTERY/capacity 2>/dev/null)"
            echo "status=${'$'}(cat $BATTERY/status 2>/dev/null)"
            echo "slate=${'$'}(cat $BATTERY/batt_slate_mode 2>/dev/null)"
            p=0
            for s in ac usb wireless; do
              [ "${'$'}(cat /sys/class/power_supply/${'$'}s/online 2>/dev/null)" = 1 ] && p=1
            done
            echo "plugged=${'$'}p"
        """.trimIndent()

        /** Temp file in the same directory, then a rename, so the module never reads a half file. */
        internal fun writeScript(content: String): String = buildString {
            append("D=$CONFIG_DIR\n")
            append("T=\"\$D/.config.charge-control.\$\$\"\n")
            append("mkdir -p \"\$D\" || exit 1\n")
            append("cat > \"\$T\" <<'${ConfigFile.HEREDOC_END}'\n")
            append(content)
            if (!content.endsWith("\n")) append("\n")
            append("${ConfigFile.HEREDOC_END}\n")
            append("chmod 0644 \"\$T\" && mv -f \"\$T\" $CONFIG && echo $WRITTEN || rm -f \"\$T\"\n")
        }

        /** Parses the read script's output; null when the module is not installed. */
        internal fun parseProbe(stdout: String): Pair<ChargeState, String?>? {
            val sections = mutableMapOf<String, MutableList<String>>()
            var current: MutableList<String>? = null
            for (line in stdout.lines()) {
                if (line.startsWith(SECTION)) {
                    current = sections.getOrPut(line.removePrefix(SECTION)) { mutableListOf() }
                } else {
                    current?.add(line)
                }
            }
            val module = sections["module"] ?: return null
            val configText = sections["config"]?.joinToString("\n")?.removeSuffix("\n")
            val battery = sections["battery"].orEmpty()
                .mapNotNull { it.split('=', limit = 2).takeIf { kv -> kv.size == 2 } }
                .associate { (k, v) -> k to v.trim() }
            val state = ChargeState(
                config = ConfigFile.parse(configText),
                moduleActive = "disable" !in module && "remove" !in module,
                status = ModuleStatus.parse(sections["status"]?.firstOrNull { it.isNotBlank() }),
                battery = BatteryInfo(
                    capacity = battery["capacity"]?.toIntOrNull(),
                    status = battery["status"]?.ifEmpty { null },
                    slate = battery["slate"]?.toIntOrNull(),
                    plugged = battery["plugged"] == "1",
                ),
            )
            return state to configText
        }
    }
}
