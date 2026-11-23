package dev.jmc.chargecontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jmc.chargecontrol.ChargeControl
import dev.jmc.chargecontrol.backend.BackendResult
import dev.jmc.chargecontrol.backend.ChargeConfig
import dev.jmc.chargecontrol.backend.ChargeState
import kotlinx.coroutines.Job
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
    private val backend = ChargeControl.backend(app)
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
        // Show the new choice at once; the state read after the write confirms it.
        _ui.value = current.copy(state = current.state.copy(config = transform(current.state.config)), busy = true)
        viewModelScope.launch {
            when (val result = backend.update(transform)) {
                is BackendResult.Ok -> {
                    ChargeControl.refreshSurfaces(getApplication())
                    // The driver's charging state follows in its next monitor run; the battery broadcast then refreshes.
                    _ui.value = UiState.Ready(result.value)
                }
                else -> _ui.value = result.toUi()
            }
        }
    }

    private suspend fun load() {
        var result = backend.read()
        // The kernel forgets the limit at every reboot; if the boot receiver did not get to it, do it now.
        if (result is BackendResult.Ok && !result.value.applied) result = backend.apply()
        _ui.value = when (result) {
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
}
