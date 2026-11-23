package dev.jmc.chargecontrol.backend

import kotlin.math.abs

/** The charge limits the app offers. Any other value is shown as the nearest of these. */
object ChargeLimits {
    val VALUES: List<Int> = listOf(80, 85, 90, 95)
    const val DEFAULT = 90

    fun nearest(value: Int): Int = VALUES.minBy { abs(it - value) }

    fun next(value: Int): Int = VALUES[(VALUES.indexOf(nearest(value)) + 1) % VALUES.size]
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

/**
 * Reads and rewrites the `charge-limit` module's config file (`KEY=value` lines).
 *
 * Reading follows the module's `service.sh`: a key counts only as `KEY=<digits>` with optional
 * whitespace around the key, the `=` and the value; the last occurrence wins; anything else is
 * ignored and a missing key means the default.
 */
object ConfigFile {
    const val KEY_ENABLED = "ENABLED"
    const val KEY_LIMIT = "LIMIT"
    const val KEY_RESUME = "RESUME"

    /** The module clamps LIMIT to this range before using it. */
    private val MODULE_LIMIT_RANGE = 80..95
    private val OWN_KEYS = setOf(KEY_ENABLED, KEY_LIMIT, KEY_RESUME)
    private val ANY_KEY = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=""")

    /** The digits of the last `KEY=<digits>` line, or null. */
    fun rawValue(text: String, key: String): String? {
        val line = Regex("""^\s*${Regex.escape(key)}\s*=\s*([0-9]+)\s*$""")
        return text.lineSequence().mapNotNull { line.find(it)?.groupValues?.get(1) }.lastOrNull()
    }

    /** The config in effect for [text] (null = no file), with the limit snapped to [ChargeLimits]. */
    fun parse(text: String?): ChargeConfig {
        if (text == null) return ChargeConfig.DEFAULT
        // service.sh: `[ "$enabled" = 0 ] || enabled=1`, a string comparison.
        val enabled = rawValue(text, KEY_ENABLED) != "0"
        val limit = rawValue(text, KEY_LIMIT)
            ?.let { clamp(it, MODULE_LIMIT_RANGE) }
            ?.let(ChargeLimits::nearest)
            ?: ChargeLimits.DEFAULT
        return ChargeConfig(enabled, limit)
    }

    /**
     * The new file content for [config], keeping every line of [existing] that does not set one of
     * our keys. An explicit RESUME is kept while it stays below the new limit; otherwise it is
     * dropped and the module falls back to LIMIT-5.
     */
    fun render(existing: String?, config: ChargeConfig): String {
        val old = existing.orEmpty()
        val resume = rawValue(old, KEY_RESUME)
            ?.let { clamp(it, 0..config.limit) }
            ?.takeIf { it < config.limit }
        val kept = old.lineSequence()
            .filter { line -> ANY_KEY.find(line)?.groupValues?.get(1) !in OWN_KEYS }
            .filter { it.isNotBlank() && it != HEREDOC_END }
            .toList()
        val lines = kept + buildList {
            add("$KEY_ENABLED=${if (config.enabled) 1 else 0}")
            add("$KEY_LIMIT=${config.limit}")
            if (resume != null) add("$KEY_RESUME=$resume")
        }
        return lines.joinToString(separator = "\n", postfix = "\n")
    }

    /** [digits] as a number within [range]; digit strings too long for an Int count as huge. */
    private fun clamp(digits: String, range: IntRange): Int =
        (digits.toIntOrNull() ?: Int.MAX_VALUE).coerceIn(range)

    /** Terminator of the shell here-document the file is written through. */
    internal const val HEREDOC_END = "__CHARGE_CONTROL_EOF__"
}
