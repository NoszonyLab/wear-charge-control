package dev.jmc.chargecontrol

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The kernel starts every boot without a limit, so the stored setting is written again as early
 * as possible: at LOCKED_BOOT_COMPLETED (the setting is in device-protected storage) and once more
 * at BOOT_COMPLETED in case the first attempt came too early for su.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = ChargeControl.backend(context).apply()
                Log.i(TAG, "${intent.action}: $result")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ChargeBoot"
    }
}
