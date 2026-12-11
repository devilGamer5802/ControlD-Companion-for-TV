package com.hatcorp.controldqs.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.HandlerThread

/**
 * Decides when ctrld needs a restart because the TV's network changed: Wi-Fi to Ethernet, a new
 * Wi-Fi network, or the same one coming back after a drop. ctrld's open DoH3 (QUIC) connections
 * don't survive that, and its bootstrap and LAN address need refreshing.
 *
 * Pure logic, so it can be unit-tested; [NetworkWatcher] feeds it Android's callbacks.
 */
class NetworkChangeTracker {
    /** The network ctrld was (re)started on; null until the first callback. */
    private var engineNetwork: Long? = null
    private var lostSinceStart = false
    private var seenFirst = false

    /** A network became the default. Returns true if ctrld should restart. */
    @Synchronized
    fun onAvailable(network: Long): Boolean {
        if (!seenFirst) {
            // The first callback just reports the network we connected on.
            seenFirst = true
            engineNetwork = network
            return false
        }
        return network != engineNetwork || lostSinceStart
    }

    /** The default network went away. */
    @Synchronized
    fun onLost(network: Long) {
        if (network == engineNetwork) lostSinceStart = true
    }

    /** ctrld was restarted while [network] was the default. */
    @Synchronized
    fun onEngineRestarted(network: Long) {
        engineNetwork = network
        lostSinceStart = false
    }
}

/**
 * Watches this app's default network. The app is excluded from its own VPN, so that's the TV's real
 * Wi-Fi or Ethernet. Calls [onChange] (on its own thread) a moment after the network settles.
 */
class NetworkWatcher(
    context: Context,
    private val onChange: (network: Network) -> Unit,
) : AutoCloseable {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val tracker = NetworkChangeTracker()
    private val thread = HandlerThread("network-watch").apply { start() }
    private val handler = Handler(thread.looper)
    private var pending: Runnable? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (tracker.onAvailable(network.networkHandle)) schedule(network)
        }

        override fun onLost(network: Network) {
            tracker.onLost(network.networkHandle)
        }
    }

    init {
        connectivity.registerDefaultNetworkCallback(callback, handler)
    }

    /** Wait for the network to settle (DHCP, captive checks); a newer change replaces this one. */
    private fun schedule(network: Network) {
        pending?.let(handler::removeCallbacks)
        pending = Runnable {
            pending = null
            tracker.onEngineRestarted(network.networkHandle)
            onChange(network)
        }.also { handler.postDelayed(it, SETTLE_MS) }
    }

    override fun close() {
        runCatching { connectivity.unregisterNetworkCallback(callback) }
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
    }

    private companion object {
        const val SETTLE_MS = 2_000L
    }
}
