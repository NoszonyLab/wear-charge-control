package dev.jmc.chargecontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jmc.chargecontrol.ChargeControl
import dev.jmc.chargecontrol.backend.BackendResult
import dev.jmc.chargecontrol.backend.ChargeConfig
import dev.jmc.chargecontrol.backend.ChargeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UiState {
    data object Loading : UiState
    data class Ready(val state: ChargeState, val busy: Boolean = false) : UiState
    data object NoRoot : UiState
    data object NotInstalled : UiState
    data class Error(val message: String) : UiState
}

class ChargeViewModel(app: Application) : AndroidViewModel(app) {
    private val backend = ChargeControl.backend
    private val _ui = MutableStateFlow<UiState>(UiState.Loading)
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    private var refreshJob: Job? = null

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { load() }
    }

    fun setEnabled(enabled: Boolean) = change { it.copy(enabled = enabled) }

    fun setLimit(limit: Int) = change { it.copy(limit = limit) }

    private fun change(transform: (ChargeConfig) -> ChargeConfig) {
        val current = _ui.value as? UiState.Ready ?: return
        if (current.busy) return
        // Show the new choice at once; the read after the write confirms it.
        _ui.value = current.copy(state = current.state.copy(config = transform(current.state.config)), busy = true)
        viewModelScope.launch {
            when (val result = backend.update(transform)) {
                is BackendResult.Ok -> {
                    ChargeControl.refreshSurfaces(getApplication())
                    // The module re-evaluates on the inotify event; give it a moment before reading its status.
                    delay(STATUS_SETTLE_MS)
                    load()
                }
                else -> _ui.value = result.toUi()
            }
        }
    }

    private suspend fun load() {
        _ui.value = when (val result = backend.read()) {
            is BackendResult.Ok -> UiState.Ready(result.value)
            else -> result.toUi()
        }
    }

    private fun BackendResult<*>.toUi(): UiState = when (this) {
        is BackendResult.Ok<*> -> error("not an error")
        BackendResult.NoRoot -> UiState.NoRoot
        BackendResult.NotInstalled -> UiState.NotInstalled
        is BackendResult.Failed -> UiState.Error(message)
    }

    private companion object {
        const val STATUS_SETTLE_MS = 400L
    }
}
