package dev.jmc.chargecontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextToggleButton
import dev.jmc.chargecontrol.R
import dev.jmc.chargecontrol.backend.ChargeLimits
import dev.jmc.chargecontrol.backend.ChargeState

@Composable
fun ChargeScreen(
    ui: UiState,
    onEnabledChange: (Boolean) -> Unit,
    onLimitChange: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    MaterialTheme {
        AppScaffold {
            val listState = rememberScalingLazyListState()
            ScreenScaffold(scrollState = listState) { contentPadding ->
                ScalingLazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item { ListHeader { Text(stringResource(R.string.title)) } }
                    when (ui) {
                        UiState.Loading -> item { CircularProgressIndicator() }
                        is UiState.Ready -> readyItems(ui, onEnabledChange, onLimitChange)
                        UiState.NoRoot -> problemItems(R.string.error_no_root, onRetry)
                        UiState.NotInstalled -> problemItems(R.string.error_not_installed, onRetry)
                        is UiState.Error -> problemItems(R.string.error_generic, onRetry, ui.message)
                    }
                }
            }
        }
    }
}

private fun ScalingLazyListScope.readyItems(
    ui: UiState.Ready,
    onEnabledChange: (Boolean) -> Unit,
    onLimitChange: (Int) -> Unit,
) {
    val state = ui.state
    item { BatteryLine(state) }
    state.moduleProblem()?.let { problem ->
        item { CenteredText(stringResource(problem), color = MaterialTheme.colorScheme.error) }
    }
    item {
        SwitchButton(
            checked = state.config.enabled,
            onCheckedChange = onEnabledChange,
            enabled = !ui.busy,
            label = { Text(stringResource(R.string.limit_switch)) },
            secondaryLabel = {
                Text(
                    if (state.config.enabled) stringResource(R.string.limit_on, state.config.limit)
                    else stringResource(R.string.limit_off),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item { CenteredText(stringResource(R.string.limit_choice)) }
    item {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ChargeLimits.VALUES.forEach { value ->
                TextToggleButton(
                    checked = state.config.limit == value,
                    onCheckedChange = { if (it) onLimitChange(value) },
                    enabled = !ui.busy,
                    modifier = Modifier.size(LIMIT_BUTTON_SIZE),
                ) {
                    Text(value.toString())
                }
            }
        }
    }
}

private fun ScalingLazyListScope.problemItems(message: Int, onRetry: () -> Unit, detail: String? = null) {
    item { CenteredText(stringResource(message)) }
    if (detail != null) item { CenteredText(detail, color = MaterialTheme.colorScheme.error) }
    item {
        Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

/** Four buttons have to fit in one row on a 450 px round screen. */
private val LIMIT_BUTTON_SIZE = 40.dp

@Composable
private fun BatteryLine(state: ChargeState) {
    val capacity = state.battery.capacity?.let { "$it%" } ?: "?"
    Text(
        text = stringResource(R.string.battery_line, capacity, stringResource(state.chargingLabel())),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CenteredText(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}
