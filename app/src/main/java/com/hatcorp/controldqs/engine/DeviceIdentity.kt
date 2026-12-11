package com.hatcorp.controldqs.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap

/**
 * What ctrld asks the app about this TV (it shows up in the Control D dashboard).
 *
 * ctrld calls these from its own Go threads, so they only read state that a network callback keeps
 * up to date. The callback watches the TV's real networks (Wi-Fi / Ethernet), never our own VPN.
 * Call [close] when done.
 */
class DeviceIdentity(context: Context, private val hostname: String) : AutoCloseable {

    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val links = ConcurrentHashMap<Network, LinkProperties>()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            links[network] = linkProperties
        }

        override fun onLost(network: Network) {
            links.remove(network)
        }
    }

    init {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        connectivity.registerNetworkCallback(request, callback)
    }

    fun hostname(): String = hostname

    /** IPv4 address of the TV on its real network, or "" if offline. */
    fun lanIp(): String = links.values
        .flatMap { it.linkAddresses }
        .map { it.address }
        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        ?.hostAddress
        .orEmpty()

    /**
     * Android 10+ hides the real MAC address from apps, and older versions return a fixed fake one,
     * so we don't report one at all.
     */
    fun macAddress(): String = ""

    override fun close() {
        runCatching { connectivity.unregisterNetworkCallback(callback) }
        links.clear()
    }
}
