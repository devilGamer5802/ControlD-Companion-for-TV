package com.hatcorp.controldqs.setup

import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val resolverError: ResolverError? = null,
    /** Set once the form validates; chapter 05 turns this into a real VPN connection. */
    val readyConfig: ReadyConfig? = null,
)

enum class ResolverError { Empty, Invalid }

data class ReadyConfig(val resolverId: String, val clientName: String?)

class SetupViewModel(application: Application) : AndroidViewModel(application) {

    /** Text typed into the Resolver ID field. */
    val resolverField = TextFieldState()

    /** Text typed into the client name field; starts as the TV's own device name. */
    val clientField = TextFieldState(ResolverInput.sanitiseClientName(defaultDeviceName(application)))

    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    init {
        // Pasting a DoH link fills in the client name it carries, if the user hasn't typed one.
        viewModelScope.launch {
            snapshotFlow { resolverField.text.toString() }.collect { text ->
                val linkClient = ResolverInput.parse(text)?.clientName
                if (linkClient != null && clientField.text.isBlank()) {
                    clientField.setTextAndPlaceCursorAtEnd(linkClient)
                }
            }
        }
        // Editing either field clears the old error / success message.
        viewModelScope.launch {
            merge(
                snapshotFlow { resolverField.text.toString() }.drop(1),
                snapshotFlow { clientField.text.toString() }.drop(1),
            ).collect {
                _state.update { current ->
                    val ready = current.readyConfig
                    val unchanged = ready != null &&
                        resolverField.text.toString() == ready.resolverId &&
                        clientField.text.toString() == ready.clientName.orEmpty()
                    if (unchanged) current else SetupUiState()
                }
            }
        }
    }

    fun onConfigure() {
        when (val result = ResolverInput.validate(resolverField.text.toString(), clientField.text.toString())) {
            ResolverInput.Result.Empty -> _state.update { it.copy(resolverError = ResolverError.Empty, readyConfig = null) }
            ResolverInput.Result.InvalidResolverId -> _state.update { it.copy(resolverError = ResolverError.Invalid, readyConfig = null) }
            is ResolverInput.Result.Valid -> {
                // Show the cleaned-up values the app will actually use.
                resolverField.setTextAndPlaceCursorAtEnd(result.resolverId)
                clientField.setTextAndPlaceCursorAtEnd(result.clientName.orEmpty())
                _state.value = SetupUiState(readyConfig = ReadyConfig(result.resolverId, result.clientName))
            }
        }
    }

    private companion object {
        /** The name the user gave the TV in Settings > Device Preferences > About, falling back to the model. */
        fun defaultDeviceName(app: Application): String =
            Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: Build.MODEL.orEmpty()
    }
}
