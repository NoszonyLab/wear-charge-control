package dev.jmc.chargecontrol.backend

import android.content.Context

/**
 * The setting in device-protected storage, so the boot receiver can read it before the user
 * unlocks the watch (LOCKED_BOOT_COMPLETED).
 */
class PrefsConfigStore(context: Context) : ConfigStore {
    private val prefs = context.applicationContext.createDeviceProtectedStorageContext()
        .getSharedPreferences("charge_limit", Context.MODE_PRIVATE)

    override fun load(): ChargeConfig = ChargeConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, ChargeConfig.DEFAULT.enabled),
        limit = ChargeLimits.nearest(prefs.getInt(KEY_LIMIT, ChargeConfig.DEFAULT.limit)),
    )

    override fun save(config: ChargeConfig) {
        prefs.edit().putBoolean(KEY_ENABLED, config.enabled).putInt(KEY_LIMIT, config.limit).commit()
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_LIMIT = "limit"
    }
}
