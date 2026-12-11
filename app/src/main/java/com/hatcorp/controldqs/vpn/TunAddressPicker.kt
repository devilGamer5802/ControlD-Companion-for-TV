package com.hatcorp.controldqs.vpn

/**
 * Picks a private /24 for the VPN interface that doesn't clash with any network the TV is on.
 *
 * Inside the chosen /24: `.1` is the TV's address on the VPN, `.2` is the virtual DNS server that
 * Android sends every query to. Only that one address is routed into the VPN, so all other
 * traffic keeps using the normal network.
 */
object TunAddressPicker {

    data class TunAddresses(val prefix: String) {
        val interfaceAddress = "$prefix.1"
        val dnsServer = "$prefix.2"
        val prefixLength = 24
    }

    /** Rarely-used private ranges, tried in order. */
    val CANDIDATES = listOf("10.111.222", "172.29.222", "192.168.222", "10.123.45")

    /**
     * @param existing IPv4 networks already on the device, as (address, prefixLength) pairs.
     */
    fun pick(existing: List<Pair<String, Int>>): TunAddresses {
        val chosen = CANDIDATES.firstOrNull { candidate ->
            val candidateNet = toInt("$candidate.0")
            existing.none { (address, prefix) -> overlaps(candidateNet, 24, toInt(address), prefix) }
        } ?: CANDIDATES.first()
        return TunAddresses(chosen)
    }

    internal fun overlaps(a: Int, aPrefix: Int, b: Int, bPrefix: Int): Boolean {
        val prefix = minOf(aPrefix, bPrefix).coerceIn(0, 32)
        val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
        return (a and mask) == (b and mask)
    }

    internal fun toInt(ipv4: String): Int {
        val parts = ipv4.split('.')
        require(parts.size == 4) { "Not an IPv4 address: $ipv4" }
        return parts.fold(0) { acc, part -> (acc shl 8) or (part.toInt() and 0xFF) }
    }

    fun toBytes(ipv4: String): ByteArray = ipv4.split('.').map { it.toInt().toByte() }.toByteArray()
}
