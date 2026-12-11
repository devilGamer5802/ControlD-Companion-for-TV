package com.hatcorp.controldqs.setup

import android.app.Application
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hatcorp.controldqs.engine.CtrldEngine
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.vpn.DnsVpnService
import com.hatcorp.controldqs.vpn.VpnStatus
import com.hatcorp.controldqs.vpn.VpnStatusStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val resolverError: ResolverError? = null,
    /** True while the system "Allow VPN connection?" dialog should be shown. */
    val needsVpnPermission: Boolean = false,
    val permissionDenied: Boolean = false,
)

enum class ResolverError { Empty, Invalid }

class SetupViewModel(application: Application) : AndroidViewModel(application) {

    /** Text typed into the Resolver ID field. */
    val resolverField = TextFieldState()

    /** Text typed into the client name field; starts as the TV's own device name. */
    val clientField = TextFieldState(ResolverInput.sanitiseClientName(defaultDeviceName(application)))

    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    /** Live VPN status from the service. */
    val vpnStatus: StateFlow<VpnStatus> = VpnStatusStore.status

    /** Protocol picker arrives in chapter 06; DoH3 matches the official app's default. */
    private val protocol = UpstreamProtocol.DOH3

    private var pendingConfig: CtrldEngine.Config? = null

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
        // Editing either field clears an old validation error.
        viewModelScope.launch {
            merge(
                snapshotFlow { resolverField.text.toString() }.drop(1),
                snapshotFlow { clientField.text.toString() }.drop(1),
            ).collect { _state.update { it.copy(resolverError = null, permissionDenied = false) } }
        }
    }

    fun onConfigure() {
        when (val result = ResolverInput.validate(resolverField.text.toString(), clientField.text.toString())) {
            ResolverInput.Result.Empty -> _state.update { it.copy(resolverError = ResolverError.Empty) }
            ResolverInput.Result.InvalidResolverId -> _state.update { it.copy(resolverError = ResolverError.Invalid) }
            is ResolverInput.Result.Valid -> {
                // Show the cleaned-up values the app will actually use.
                resolverField.setTextAndPlaceCursorAtEnd(result.resolverId)
                clientField.setTextAndPlaceCursorAtEnd(result.clientName.orEmpty())
                val config = CtrldEngine.Config(result.resolverId, result.clientName, protocol)
                if (VpnService.prepare(getApplication()) == null) {
                    startVpn(config)
                } else {
                    pendingConfig = config
                    _state.update { it.copy(needsVpnPermission = true, permissionDenied = false) }
                }
            }
        }
    }

    /** Called with the answer to the system VPN consent dialog. */
    fun onVpnPermissionResult(granted: Boolean) {
        val config = pendingConfig
        pendingConfig = null
        _state.update { it.copy(needsVpnPermission = false, permissionDenied = !granted) }
        if (granted && config != null) startVpn(config)
    }

    fun onDisconnect() {
        getApplication<Application>().startService(DnsVpnService.disconnectIntent(getApplication()))
    }

    private fun startVpn(config: CtrldEngine.Config) {
        val app = getApplication<Application>()
        ContextCompat.startForegroundService(app, DnsVpnService.connectIntent(app, config))
    }

    private companion object {
        /** The name the user gave the TV in Settings > Device Preferences > About, falling back to the model. */
        fun defaultDeviceName(app: Application): String =
            Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: Build.MODEL.orEmpty()
    }
}
