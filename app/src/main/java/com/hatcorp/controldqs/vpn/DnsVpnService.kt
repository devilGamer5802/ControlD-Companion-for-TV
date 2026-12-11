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
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A DNS-only VPN.
 *
 * 1. Starts ctrld, Control D's DNS proxy, on 127.0.0.1:5354 and waits until it answers.
 * 2. Creates a VPN interface whose only route is a virtual DNS server (x.x.x.2), and makes it
 *    the DNS server for every app. This app is excluded, so ctrld's own DoH/DoH3 traffic goes
 *    out normally.
 * 3. [TunPump] passes each DNS packet to ctrld and writes the encrypted-upstream answer back.
 *
 * All other traffic (video streams, app downloads...) never enters the VPN.
 */
class DnsVpnService : VpnService() {

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "vpn-control") }
    private val stopping = AtomicBoolean(false)

    private var engine: CtrldEngine? = null
    private var identity: DeviceIdentity? = null
    private var tun: ParcelFileDescriptor? = null
    private var pump: TunPump? = null
    private var activeConfig: CtrldEngine.Config? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            worker.execute { teardown(finalStatus = VpnStatus.Disconnected) }
            return START_NOT_STICKY
        }

        val config = intent?.toConfig()
        if (config == null) {
            // Started by the system (e.g. always-on VPN) without settings. Saved settings arrive in chapter 05.
            Log.w(TAG, "No resolver configured; stopping")
            stopSelf()
            return START_NOT_STICKY
        }

        startInForeground(getString(R.string.vpn_notification_connecting))
        worker.execute { connect(config) }
        return START_REDELIVER_INTENT
    }

    private fun connect(config: CtrldEngine.Config) {
        if (config == activeConfig && pump != null) {
            // Already connected with these settings; just restore the "connected" notification text.
            updateNotification(getString(R.string.vpn_notification_connected, protocolLabel(config.protocol), config.resolverId))
            return
        }
        teardown(finalStatus = null)
        stopping.set(false)
        VpnStatusStore.queryCount.set(0)
        VpnStatusStore.set(VpnStatus.Connecting(config.resolverId))

        val hostname = config.clientName ?: deviceName()
        val newIdentity = DeviceIdentity(this, hostname).also { identity = it }
        val newEngine = CtrldEngine(
            homeDir = File(noBackupFilesDir, "ctrld"),
            identity = newIdentity,
            onExit = { reason ->
                if (!stopping.get()) {
                    worker.execute { teardown(VpnStatus.Failed(FailureReason.EngineStopped, reason)) }
                }
            },
        ).also { engine = it }

        newEngine.start(config)
        val forwarder = DnsForwarder(InetSocketAddress(CtrldEngine.LISTEN_HOST, CtrldEngine.LISTEN_PORT))
        if (!forwarder.awaitReady(READY_TIMEOUT_MS) { stopping.get() }) {
            Log.w(TAG, "ctrld did not answer within ${READY_TIMEOUT_MS}ms")
            teardown(VpnStatus.Failed(FailureReason.ResolverUnreachable))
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
            // null means the user hasn't granted VPN permission (or revoked it).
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
        updateNotification(getString(R.string.vpn_notification_connected, protocolLabel(config.protocol), config.resolverId))
        Log.i(TAG, "DNS VPN up: ${addresses.dnsServer} -> ctrld (${config.protocol.ctrldValue})")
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
        worker.execute { teardown(VpnStatus.Failed(FailureReason.PermissionRevoked)) }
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

    private fun buildNotification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.vpn_channel_name), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val disconnect = PendingIntent.getService(
            this, 1, Intent(this, DnsVpnService::class.java).setAction(ACTION_DISCONNECT),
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

        fun connectIntent(context: Context, config: CtrldEngine.Config): Intent =
            Intent(context, DnsVpnService::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_RESOLVER, config.resolverId)
                .putExtra(EXTRA_CLIENT, config.clientName)
                .putExtra(EXTRA_PROTOCOL, config.protocol.name)

        fun disconnectIntent(context: Context): Intent =
            Intent(context, DnsVpnService::class.java).setAction(ACTION_DISCONNECT)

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
