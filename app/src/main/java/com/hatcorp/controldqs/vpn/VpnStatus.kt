package com.hatcorp.controldqs.vpn

import com.hatcorp.controldqs.engine.UpstreamProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

sealed interface VpnStatus {
    data object Disconnected : VpnStatus
    data class Connecting(val resolverId: String) : VpnStatus
    data class Connected(
        val resolverId: String,
        val clientName: String?,
        val protocol: UpstreamProtocol,
        val sinceMillis: Long,
        /** The TV's network changed and ctrld is reconnecting. DNS waits (it doesn't leak) meanwhile. */
        val reconnecting: Boolean = false,
    ) : VpnStatus
    data class Failed(val reason: FailureReason, val detail: String? = null) : VpnStatus
}

enum class FailureReason {
    /** The user didn't allow the VPN, or another VPN app took over. */
    PermissionRevoked,

    /** ctrld didn't start answering queries in time (bad Resolver ID, offline, blocked network...). */
    ResolverUnreachable,

    /** Control D didn't accept the Resolver ID (it doesn't exist, or the device was deleted). */
    ResolverRejected,

    /** ctrld stopped by itself. */
    EngineStopped,

    /** Android refused to create the VPN interface. */
    TunFailed,
}

/**
 * Shown when the Control D device has a deactivation PIN and Disconnect was pressed.
 * [wrongPin] is true after a PIN was tried and rejected.
 */
data class PinPrompt(val wrongPin: Boolean)

/** In-process status of the VPN, shared by the service and the UI. */
object VpnStatusStore {
    private val _status = MutableStateFlow<VpnStatus>(VpnStatus.Disconnected)
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    private val _pinPrompt = MutableStateFlow<PinPrompt?>(null)
    val pinPrompt: StateFlow<PinPrompt?> = _pinPrompt.asStateFlow()

    fun dismissPinPrompt() {
        _pinPrompt.value = null
    }

    internal fun requestPin(wrongPin: Boolean) {
        _pinPrompt.value = PinPrompt(wrongPin)
    }

    /** DNS queries forwarded since the VPN last connected. */
    val queryCount = AtomicLong(0)

    internal fun set(value: VpnStatus) {
        _status.value = value
    }

    internal fun setReconnecting(value: Boolean) {
        val current = _status.value
        if (current is VpnStatus.Connected && current.reconnecting != value) {
            _status.value = current.copy(reconnecting = value)
        }
    }
}
