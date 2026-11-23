package dev.jmc.chargecontrol.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: ChargeViewModel by viewModels()

    /** Battery broadcasts arrive on every capacity or charger change, so the screen needs no polling. */
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = viewModel.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val ui by viewModel.ui.collectAsStateWithLifecycle()
            ChargeScreen(
                ui = ui,
                onEnabledChange = viewModel::setEnabled,
                onLimitChange = viewModel::setLimit,
                onRetry = viewModel::refresh,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // ACTION_BATTERY_CHANGED is sticky: registering delivers the current state, which triggers the first read.
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onPause() {
        unregisterReceiver(batteryReceiver)
        super.onPause()
    }
}
