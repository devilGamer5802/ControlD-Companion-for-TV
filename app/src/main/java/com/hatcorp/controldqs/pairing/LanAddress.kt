package com.hatcorp.controldqs.pairing

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address

/** The TV's IPv4 address on its Wi-Fi or Ethernet network, or null if it isn't on one. */
object LanAddress {
    fun ipv4(context: Context): Inet4Address? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return null
        // This app is excluded from its own VPN, so its active network is the real one.
        val network = connectivity.activeNetwork ?: return null
        return connectivity.getLinkProperties(network)
            ?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
    }
}
