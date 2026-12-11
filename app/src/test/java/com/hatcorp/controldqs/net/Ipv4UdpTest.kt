package com.hatcorp.controldqs.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Ipv4UdpTest {

    private val client = byteArrayOf(10, 111, 222.toByte(), 1)
    private val dns = byteArrayOf(10, 111, 222.toByte(), 2)
    private val query = DnsMessages.query(0x1234, "example.com")

    private fun queryPacket() = Ipv4Udp.build(client, dns, 40_000, 53, query, identification = 7)

    @Test
    fun `build then parse round-trips`() {
        val d = Ipv4Udp.parse(queryPacket())
        assertNotNull(d)
        d!!
        assertArrayEquals(client, d.sourceAddress)
        assertArrayEquals(dns, d.destinationAddress)
        assertEquals(40_000, d.sourcePort)
        assertEquals(53, d.destinationPort)
        assertArrayEquals(query, d.payload)
    }

    @Test
    fun `ip header checksum verifies`() {
        val p = queryPacket()
        // Summing a header that already contains its checksum gives 0 (RFC 1071).
        assertEquals(0, Ipv4Udp.checksum(p, 0, 20))
    }

    @Test
    fun `udp checksum verifies with the pseudo header`() {
        val p = queryPacket()
        val udpLength = p.size - 20
        val pseudo = byteArrayOf(*client, *dns, 0, 17, (udpLength ushr 8).toByte(), udpLength.toByte())
        assertEquals(0, Ipv4Udp.checksum(pseudo + p.copyOfRange(20, p.size), 0, pseudo.size + udpLength))
    }

    @Test
    fun `reply swaps addresses and ports`() {
        val q = Ipv4Udp.parse(queryPacket())!!
        val answer = byteArrayOf(1, 2, 3, 4, 5)
        val r = Ipv4Udp.parse(Ipv4Udp.reply(q, answer))!!
        assertArrayEquals(dns, r.sourceAddress)
        assertArrayEquals(client, r.destinationAddress)
        assertEquals(53, r.sourcePort)
        assertEquals(40_000, r.destinationPort)
        assertArrayEquals(answer, r.payload)
    }

    @Test
    fun `odd-length payloads checksum correctly`() {
        val p = Ipv4Udp.build(client, dns, 1, 53, byteArrayOf(9, 9, 9))
        assertEquals(0, Ipv4Udp.checksum(p, 0, 20))
        assertNotNull(Ipv4Udp.parse(p))
    }

    @Test
    fun `parse rejects non udp, ipv6, fragments and truncation`() {
        val p = queryPacket()
        assertNull(Ipv4Udp.parse(p.copyOf().also { it[9] = 6 })) // TCP
        assertNull(Ipv4Udp.parse(p.copyOf().also { it[0] = 0x60 })) // IPv6
        assertNull(Ipv4Udp.parse(p.copyOf().also { it[6] = 0x20 })) // more fragments
        assertNull(Ipv4Udp.parse(p, length = 25)) // truncated
        assertNull(Ipv4Udp.parse(ByteArray(0)))
    }

    @Test
    fun `parse respects the given length`() {
        val p = queryPacket()
        val padded = p + ByteArray(100)
        assertArrayEquals(query, Ipv4Udp.parse(padded, p.size)!!.payload)
    }
}
