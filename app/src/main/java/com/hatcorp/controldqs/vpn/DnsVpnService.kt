package com.hatcorp.controldqs.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.hatcorp.controldqs.MainActivity
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.engine.CtrldEngine
import com.hatcorp.controldqs.engine.DeviceIdentity
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * A DNS-only VPN.
 *
 * 1. Starts ctrld, Control D's DNS proxy, on 127.0.0.1:5354 and waits until it answers.
 * 2. Creates a VPN interface whose only route is a virtual DNS server (x.x.x.2), and makes it
 *    the DNS server for every app. This app is excluded, so ctrld's own DoH/DoH3 traffic goes
 *    out normally.
 * 3. [TunPump] passes each DNS packet to ctrld and writes the answer back.
 *
 * All other traffic (video streams, app downloads...) never enters the VPN.
 *
 * Settings come from the connect intent, or from [SettingsRepository] when Android starts the
 * service by itself (always-on VPN, or a restart after the process was killed).
 */
class DnsVpnService : VpnService() {

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "vpn-control") }
    private val stopping = AtomicBoolean(false)

    /** Set from ctrld's own thread the moment it exits, so a pending readiness wait stops early. */
    private val engineExit = AtomicReference<String?>(null)

    private val settings by lazy { SettingsRepository(this) }

    private var engine: CtrldEngine? = null
    private var identity: DeviceIdentity? = null
    private var tun: ParcelFileDescriptor? = null
    private var pump: TunPump? = null
    private var activeConfig: CtrldEngine.Config? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            val pin = intent.getLongExtra(EXTRA_PIN, 0L)
            worker.execute { disconnect(pin) }
            return START_NOT_STICKY
        }

        // Either an explicit connect from the UI, or Android (re)starting us: use the saved settings.
        startInForeground(getString(R.string.vpn_notification_connecting))
        val explicit = intent?.toConfig()
        worker.execute {
            val config = explicit ?: runBlocking { settings.current().toEngineConfig() }
            if (config == null) {
                Log.w(TAG, "Started without a saved Resolver ID; nothing to do")
                teardown(VpnStatus.Disconnected)
            } else {
                connect(config)
            }
        }
        return START_STICKY
    }

    private fun connect(config: CtrldEngine.Config) {
        if (config == activeConfig && pump != null) {
            // Already connected with these settings; just restore the "connected" notification text.
            updateNotification(connectedText(config))
            return
        }
        teardown(finalStatus = null)
        stopping.set(false)
        engineExit.set(null)
        VpnStatusStore.queryCount.set(0)
        QueryLog.clear()
        VpnStatusStore.dismissPinPrompt()
        VpnStatusStore.set(VpnStatus.Connecting(config.resolverId))

        val hostname = config.clientName ?: deviceName()
        val newIdentity = DeviceIdentity(this, hostname).also { identity = it }
        val newEngine = CtrldEngine(
            homeDir = File(noBackupFilesDir, "ctrld"),
            identity = newIdentity,
            onExit = { reason ->
                engineExit.set(reason.ifBlank { "unknown" })
                // If ctrld dies after we were up, tear down; during start-up connect() handles it.
                if (!stopping.get() && pump != null) {
                    worker.execute { teardown(VpnStatus.Failed(FailureReason.EngineStopped, reason)) }
                }
            },
        ).also { engine = it }

        newEngine.start(config)
        val forwarder = DnsForwarder(InetSocketAddress(CtrldEngine.LISTEN_HOST, CtrldEngine.LISTEN_PORT))
        val ready = forwarder.awaitReady(READY_TIMEOUT_MS) { stopping.get() || engineExit.get() != null }
        if (!ready) {
            val exit = engineExit.get()
            Log.w(TAG, "ctrld not ready (exit=$exit)")
            teardown(
                when {
                    stopping.get() -> VpnStatus.Disconnected
                    // ctrld only exits during start-up when Control D rejected the Resolver ID.
                    exit != null -> VpnStatus.Failed(FailureReason.ResolverRejected, exit)
                    else -> VpnStatus.Failed(FailureReason.ResolverUnreachable)
                },
            )
            return
        }

        val addresses = TunAddressPicker.pick(currentIpv4Networks())
        val newTun = try {
            Builder()
                .setSession(getString(R.string.vpn_session_name))
                .setMtu(1500)
                .addAddress(addresses.interfaceAddress, addresses.prefixLength)
                .addDnsServer(addresses.dnsServer)
                .addRoute(addresses.dnsServer, 32) // the only route: everything else bypasses the VPN
                .addDisallowedApplication(packageName) // ctrld's own traffic must not loop back in
                .setConfigureIntent(openAppIntent())
                .apply { if (Build.VERSION.SDK_INT >= 29) setMetered(false) }
                .establish()
        } catch (e: Exception) {
            Log.e(TAG, "establish() failed", e)
            null
        }
        if (newTun == null) {
            // null means the VPN permission was never granted or has been revoked.
            teardown(VpnStatus.Failed(FailureReason.TunFailed))
            return
        }
        tun = newTun

        pump = TunPump(
            tun = newTun,
            dnsServer = TunAddressPicker.toBytes(addresses.dnsServer),
            forwarder = forwarder,
            onQuery = { VpnStatusStore.queryCount.incrementAndGet() },
        ).also { it.start() }

        activeConfig = config
        VpnStatusStore.set(VpnStatus.Connected(config.resolverId, config.clientName, config.protocol, System.currentTimeMillis()))
        updateNotification(connectedText(config))
        Log.i(TAG, "DNS VPN up: ${addresses.dnsServer} -> ctrld (${config.protocol.ctrldValue})")
    }

    /**
     * User-requested disconnect. If the Control D device has a deactivation PIN, ctrld refuses to
     * stop without it; we stay connected and ask the UI for the PIN.
     */
    private fun disconnect(pin: Long) {
        val current = engine
        if (current != null && current.isRunning) {
            when (current.stop(pin)) {
                CtrldEngine.StopResult.PinRequired -> {
                    Log.i(TAG, "Deactivation PIN required")
                    VpnStatusStore.requestPin(wrongPin = pin != 0L)
                    return
                }
                CtrldEngine.StopResult.Stopped, CtrldEngine.StopResult.NotRunning -> Unit
            }
        }
        VpnStatusStore.dismissPinPrompt()
        runBlocking { settings.setWantsConnected(false) }
        teardown(VpnStatus.Disconnected)
    }

    /** Stops everything. A null [finalStatus] means "about to reconnect", so the service keeps running. */
    private fun teardown(finalStatus: VpnStatus?) {
        stopping.set(true)
        pump?.stop()
        pump = null
        runCatching { tun?.close() }
        tun = null
        engine?.stopForRestart()
        engine = null
        identity?.close()
        identity = null
        activeConfig = null

        if (finalStatus != null) {
            VpnStatusStore.set(finalStatus)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onRevoke() {
        // Another VPN took over, or the user turned us off in system settings.
        worker.execute {
            runBlocking { settings.setWantsConnected(false) }
            teardown(VpnStatus.Failed(FailureReason.PermissionRevoked))
        }
    }

    override fun onDestroy() {
        worker.execute {
            if (pump != null || engine != null) teardown(finalStatus = null)
            if (VpnStatusStore.status.value !is VpnStatus.Failed) VpnStatusStore.set(VpnStatus.Disconnected)
        }
        worker.shutdown()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- notification

    private fun startInForeground(text: String) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(text),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0,
        )
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun connectedText(config: CtrldEngine.Config) =
        getString(R.string.vpn_notification_connected, protocolLabel(config.protocol), config.resolverId)

    private fun buildNotification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.vpn_channel_name), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val disconnect = PendingIntent.getService(
            this, 1, disconnectIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.action_disconnect), disconnect)
            .build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun protocolLabel(protocol: UpstreamProtocol) = getString(
        when (protocol) {
            UpstreamProtocol.DOH -> R.string.protocol_doh
            UpstreamProtocol.DOH3 -> R.string.protocol_doh3
        },
    )

    // ---------------------------------------------------------------- helpers

    private fun deviceName(): String =
        Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
            ?: Build.MODEL.orEmpty()

    /** IPv4 networks currently on the device, so the VPN subnet can avoid them. */
    private fun currentIpv4Networks(): List<Pair<String, Int>> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.interfaceAddresses }
            .filter { it.address is Inet4Address }
            .map { it.address.hostAddress.orEmpty() to it.networkPrefixLength.toInt() }
    }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "DnsVpnService"
        private const val CHANNEL_ID = "vpn_status"
        private const val NOTIFICATION_ID = 1
        private const val READY_TIMEOUT_MS = 30_000L

        private const val ACTION_CONNECT = "com.hatcorp.controldqs.CONNECT"
        private const val ACTION_DISCONNECT = "com.hatcorp.controldqs.DISCONNECT"
        private const val EXTRA_RESOLVER = "resolver_id"
        private const val EXTRA_CLIENT = "client_name"
        private const val EXTRA_PROTOCOL = "protocol"
        private const val EXTRA_PIN = "pin"

        fun connectIntent(context: Context, config: CtrldEngine.Config): Intent =
            Intent(context, DnsVpnService::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_RESOLVER, config.resolverId)
                .putExtra(EXTRA_CLIENT, config.clientName)
                .putExtra(EXTRA_PROTOCOL, config.protocol.name)

        /** Connect using whatever settings are saved (used after reboot / by always-on VPN). */
        fun connectSavedIntent(context: Context): Intent =
            Intent(context, DnsVpnService::class.java).setAction(ACTION_CONNECT)

        fun disconnectIntent(context: Context, pin: Long = 0L): Intent =
            Intent(context, DnsVpnService::class.java).setAction(ACTION_DISCONNECT).putExtra(EXTRA_PIN, pin)

        private fun Intent.toConfig(): CtrldEngine.Config? {
            if (action != ACTION_CONNECT) return null
            val resolver = getStringExtra(EXTRA_RESOLVER)?.takeIf { it.isNotBlank() } ?: return null
            val protocol = getStringExtra(EXTRA_PROTOCOL)
                ?.let { runCatching { UpstreamProtocol.valueOf(it) }.getOrNull() }
                ?: UpstreamProtocol.DOH3
            return CtrldEngine.Config(resolver, getStringExtra(EXTRA_CLIENT), protocol)
        }
    }
}
