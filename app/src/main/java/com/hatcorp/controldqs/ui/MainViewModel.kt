package com.hatcorp.controldqs.ui

import android.app.Application
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hatcorp.controldqs.engine.CtrldEngine
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.prefs.EngineLogReader
import com.hatcorp.controldqs.settings.AppSettings
import com.hatcorp.controldqs.settings.SettingsRepository
import com.hatcorp.controldqs.setup.ResolverInput
import com.hatcorp.controldqs.vpn.DnsVpnService
import com.hatcorp.controldqs.vpn.PinPrompt
import com.hatcorp.controldqs.vpn.VpnStatus
import com.hatcorp.controldqs.vpn.VpnStatusStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UiState(
    val resolverError: ResolverError? = null,
    /** True while the system "Allow VPN connection?" dialog should be shown. */
    val needsVpnPermission: Boolean = false,
    val permissionDenied: Boolean = false,
    /** True when the user chose "Change settings" while connected. */
    val editing: Boolean = false,
)

enum class ResolverError { Empty, Invalid }

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)

    /** Text typed into the Resolver ID field. */
    val resolverField = TextFieldState()

    /** Text typed into the client name field. Starts as the saved name, else the TV's device name. */
    val clientField = TextFieldState()

    /** Text typed into the deactivation PIN field. */
    val pinField = TextFieldState()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val vpnStatus: StateFlow<VpnStatus> = VpnStatusStore.status
    val pinPrompt: StateFlow<PinPrompt?> = VpnStatusStore.pinPrompt
    val savedSettings: StateFlow<AppSettings> =
        settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private var pendingConfig: CtrldEngine.Config? = null

    init {
        viewModelScope.launch {
            // Fill the form with what was saved last time.
            val saved = settings.current()
            resolverField.setTextAndPlaceCursorAtEnd(saved.resolverId.orEmpty())
            clientField.setTextAndPlaceCursorAtEnd(
                saved.clientName ?: ResolverInput.sanitiseClientName(defaultDeviceName(application)),
            )

            // Pasting a DoH link fills in the client name it carries, if none is typed.
            launch {
                snapshotFlow { resolverField.text.toString() }.collect { text ->
                    val linkClient = ResolverInput.parse(text)?.clientName
                    if (linkClient != null && clientField.text.isBlank()) {
                        clientField.setTextAndPlaceCursorAtEnd(linkClient)
                    }
                }
            }
            // Editing either field clears an old validation error.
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
                val config = CtrldEngine.Config(result.resolverId, result.clientName, savedSettings.value.protocol)
                viewModelScope.launch {
                    settings.saveConnection(config)
                    settings.setWantsConnected(true)
                }
                _state.update { it.copy(editing = false) }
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

    fun onDisconnect() = sendDisconnect(pin = 0L)

    fun onPinSubmit() {
        val pin = pinField.text.toString().filter(Char::isDigit).toLongOrNull() ?: return
        pinField.clearText()
        sendDisconnect(pin)
    }

    fun onPinDismiss() {
        pinField.clearText()
        VpnStatusStore.dismissPinPrompt()
    }

    /** Saves the protocol and, if the VPN is up, reconnects with it. */
    fun onProtocolChange(protocol: UpstreamProtocol) {
        viewModelScope.launch {
            settings.setProtocol(protocol)
            val status = vpnStatus.value
            if (status is VpnStatus.Connected || status is VpnStatus.Connecting) {
                settings.current().toEngineConfig()?.let(::startVpn)
            }
        }
    }

    fun onStartOnBootChange(value: Boolean) {
        viewModelScope.launch { settings.setStartOnBoot(value) }
    }

    private val _engineLog = MutableStateFlow<List<String>?>(null)
    val engineLog: StateFlow<List<String>?> = _engineLog.asStateFlow()

    fun loadEngineLog() {
        viewModelScope.launch {
            _engineLog.value = withContext(Dispatchers.IO) {
                EngineLogReader.tail(File(getApplication<Application>().noBackupFilesDir, "ctrld/${CtrldEngine.LOG_FILE}"))
            }
        }
    }

    fun onEditSettings() = _state.update { it.copy(editing = true) }

    fun onCancelEdit() = _state.update { it.copy(editing = false, resolverError = null) }

    private fun sendDisconnect(pin: Long) {
        val app = getApplication<Application>()
        app.startService(DnsVpnService.disconnectIntent(app, pin))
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
