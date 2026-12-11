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
import android.util.Log
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.pairing.LanAddress
import com.hatcorp.controldqs.pairing.PageText
import com.hatcorp.controldqs.pairing.PairingServer
import com.hatcorp.controldqs.pairing.PairingUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
import java.io.IOException

private const val TAG = "MainViewModel"
private const val PAIRING_TIMEOUT_MS = 10 * 60 * 1000L

/** The phone page's words, from string resources so they can be translated with the rest. */
private fun pageText(app: Application) = PageText(
    title = app.getString(R.string.phone_title),
    intro = app.getString(R.string.phone_intro),
    resolverLabel = app.getString(R.string.resolver_id_label),
    resolverHint = app.getString(R.string.phone_resolver_hint),
    clientLabel = app.getString(R.string.client_name_label),
    clientHint = app.getString(R.string.phone_client_hint),
    send = app.getString(R.string.phone_send),
    errorEmpty = app.getString(R.string.resolver_id_error_empty),
    errorInvalid = app.getString(R.string.resolver_id_error_invalid),
    doneTitle = app.getString(R.string.phone_done_title),
    doneBody = app.getString(R.string.phone_done_body),
    expiredTitle = app.getString(R.string.phone_expired_title),
    expiredBody = app.getString(R.string.phone_expired_body),
)

data class UiState(
    val resolverError: ResolverError? = null,
    /** True while the system "Allow VPN connection?" dialog should be shown. */
    val needsVpnPermission: Boolean = false,
    val permissionDenied: Boolean = false,
    /** True when the user chose "Change settings" while connected. */
    val editing: Boolean = false,
    /** True after the fields were filled in from a phone, until the user configures or leaves. */
    val receivedFromPhone: Boolean = false,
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

    // ---------------------------------------------------------------- phone pairing

    private val _pairing = MutableStateFlow<PairingUi?>(null)

    /** State of the "Use your phone" screen, or null when it isn't open. */
    val pairing: StateFlow<PairingUi?> = _pairing.asStateFlow()

    private var pairingServer: PairingServer? = null
    private var pairingExpiry: Job? = null

    /** Opens (or renews) the pairing session: a new code, a new server. */
    fun startPairing() {
        stopPairingServer()
        val app = getApplication<Application>()
        val address = LanAddress.ipv4(app)
        if (address == null) {
            _pairing.value = PairingUi.NoNetwork
            return
        }
        val server = try {
            PairingServer(address, pageText(app), onReceived = { valid ->
                viewModelScope.launch { applyFromPhone(valid) }
            }).start()
        } catch (e: IOException) {
            Log.w(TAG, "pairing server failed", e)
            _pairing.value = PairingUi.NoNetwork
            return
        }
        pairingServer = server
        _pairing.value = PairingUi.Waiting(server.url)
        pairingExpiry = viewModelScope.launch {
            delay(PAIRING_TIMEOUT_MS)
            stopPairingServer()
            if (_pairing.value is PairingUi.Waiting) _pairing.value = PairingUi.Expired
        }
    }

    /** Leaving the screen: the server stops and the code stops working. */
    fun stopPairing() {
        stopPairingServer()
        _pairing.value = null
    }

    private fun stopPairingServer() {
        pairingExpiry?.cancel()
        pairingExpiry = null
        pairingServer?.close()
        pairingServer = null
    }

    private fun applyFromPhone(valid: ResolverInput.Result.Valid) {
        resolverField.setTextAndPlaceCursorAtEnd(valid.resolverId)
        valid.clientName?.let(clientField::setTextAndPlaceCursorAtEnd)
        stopPairingServer()
        _pairing.value = PairingUi.Received
        _state.update { it.copy(resolverError = null, receivedFromPhone = true) }
    }

    override fun onCleared() {
        stopPairingServer()
        super.onCleared()
    }

    fun onConfigure() {
        _state.update { it.copy(receivedFromPhone = false) }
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

    fun onCancelEdit() = _state.update { it.copy(editing = false, resolverError = null, receivedFromPhone = false) }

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
