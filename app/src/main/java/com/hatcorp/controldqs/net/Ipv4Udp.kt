package com.hatcorp.controldqs.net

/**
 * Minimal IPv4 + UDP parsing and building, just enough to carry DNS through the VPN.
 *
 * The VPN interface hands us raw IP packets. Anything that is not an unfragmented IPv4 UDP packet
 * is ignored; DNS from Android's resolver always fits that shape.
 */
object Ipv4Udp {

    const val PROTOCOL_UDP = 17
    private const val IPV4_MIN_HEADER = 20
    private const val UDP_HEADER = 8

    /** A UDP datagram pulled out of an IPv4 packet. Addresses are raw 4-byte arrays. */
    class Datagram(
        val sourceAddress: ByteArray,
        val destinationAddress: ByteArray,
        val sourcePort: Int,
        val destinationPort: Int,
        val payload: ByteArray,
    )

    /** Parses [length] bytes of [packet]; returns null for anything that isn't plain IPv4/UDP. */
    fun parse(packet: ByteArray, length: Int = packet.size): Datagram? {
        if (length < IPV4_MIN_HEADER + UDP_HEADER) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < IPV4_MIN_HEADER || length < headerLength + UDP_HEADER) return null

        val totalLength = u16(packet, 2)
        if (totalLength > length || totalLength < headerLength + UDP_HEADER) return null

        // Reject fragments: the "more fragments" flag or a non-zero fragment offset.
        val flagsAndOffset = u16(packet, 6)
        if ((flagsAndOffset and 0x2000) != 0 || (flagsAndOffset and 0x1FFF) != 0) return null

        if ((packet[9].toInt() and 0xFF) != PROTOCOL_UDP) return null

        val udp = headerLength
        val udpLength = u16(packet, udp + 4)
        if (udpLength < UDP_HEADER || udp + udpLength > totalLength) return null

        return Datagram(
            sourceAddress = packet.copyOfRange(12, 16),
            destinationAddress = packet.copyOfRange(16, 20),
            sourcePort = u16(packet, udp),
            destinationPort = u16(packet, udp + 2),
            payload = packet.copyOfRange(udp + UDP_HEADER, udp + udpLength),
        )
    }

    /** Builds a complete IPv4/UDP packet with valid IP and UDP checksums. */
    fun build(
        sourceAddress: ByteArray,
        destinationAddress: ByteArray,
        sourcePort: Int,
        destinationPort: Int,
        payload: ByteArray,
        identification: Int = 0,
        ttl: Int = 64,
    ): ByteArray {
        require(sourceAddress.size == 4 && destinationAddress.size == 4) { "IPv4 addresses must be 4 bytes" }
        val udpLength = UDP_HEADER + payload.size
        val totalLength = IPV4_MIN_HEADER + udpLength
        require(totalLength <= 0xFFFF) { "Packet too large: $totalLength bytes" }

        val p = ByteArray(totalLength)
        // IPv4 header
        p[0] = 0x45 // version 4, header length 5 x 4 bytes
        p[1] = 0
        put16(p, 2, totalLength)
        put16(p, 4, identification and 0xFFFF)
        put16(p, 6, 0x4000) // don't fragment
        p[8] = ttl.toByte()
        p[9] = PROTOCOL_UDP.toByte()
        sourceAddress.copyInto(p, 12)
        destinationAddress.copyInto(p, 16)
        put16(p, 10, checksum(p, 0, IPV4_MIN_HEADER))

        // UDP header + payload
        val udp = IPV4_MIN_HEADER
        put16(p, udp, sourcePort)
        put16(p, udp + 2, destinationPort)
        put16(p, udp + 4, udpLength)
        payload.copyInto(p, udp + UDP_HEADER)
        val udpSum = udpChecksum(sourceAddress, destinationAddress, p, udp, udpLength)
        put16(p, udp + 6, if (udpSum == 0) 0xFFFF else udpSum) // 0 means "no checksum" in UDP

        return p
    }

    /** Builds the reply to [query]: addresses and ports swapped, [payload] as the body. */
    fun reply(query: Datagram, payload: ByteArray, identification: Int = 0): ByteArray = build(
        sourceAddress = query.destinationAddress,
        destinationAddress = query.sourceAddress,
        sourcePort = query.destinationPort,
        destinationPort = query.sourcePort,
        payload = payload,
        identification = identification,
    )

    /** RFC 1071 one's-complement checksum. */
    fun checksum(data: ByteArray, offset: Int, length: Int, initial: Long = 0): Int {
        var sum = initial
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += u16(data, i)
            i += 2
        }
        if (i < end) sum += (data[i].toInt() and 0xFF) shl 8
        while (sum ushr 16 != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun udpChecksum(src: ByteArray, dst: ByteArray, packet: ByteArray, udpOffset: Int, udpLength: Int): Int {
        var pseudo = 0L
        pseudo += u16(src, 0) + u16(src, 2)
        pseudo += u16(dst, 0) + u16(dst, 2)
        pseudo += PROTOCOL_UDP
        pseudo += udpLength
        // The checksum field itself must be zero while summing.
        val saved0 = packet[udpOffset + 6]
        val saved1 = packet[udpOffset + 7]
        packet[udpOffset + 6] = 0
        packet[udpOffset + 7] = 0
        val result = checksum(packet, udpOffset, udpLength, pseudo)
        packet[udpOffset + 6] = saved0
        packet[udpOffset + 7] = saved1
        return result
    }

    private fun u16(b: ByteArray, i: Int): Int = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v ushr 8).toByte()
        b[i + 1] = v.toByte()
    }
}
