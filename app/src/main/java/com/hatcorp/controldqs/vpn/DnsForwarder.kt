package com.hatcorp.controldqs.vpn

import com.hatcorp.controldqs.net.DnsMessages
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException

/** Sends one DNS message to the local ctrld proxy over UDP and waits for the answer. */
class DnsForwarder(
    private val upstream: InetSocketAddress,
    private val timeoutMs: Int = 5_000,
) {
    /** Returns the raw DNS reply, or null on timeout or error. Blocking: call from a worker thread. */
    fun forward(query: ByteArray): ByteArray? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.send(DatagramPacket(query, query.size, upstream))
            val buffer = ByteArray(MAX_DNS_UDP)
            val reply = DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            buffer.copyOf(reply.length)
        }
    }.getOrNull()

    /**
     * Polls ctrld with a real query until it answers, so the VPN only goes up once DNS works.
     * Returns false if it never answered within [totalTimeoutMs].
     */
    fun awaitReady(totalTimeoutMs: Long, isCancelled: () -> Boolean = { false }): Boolean {
        val deadline = System.currentTimeMillis() + totalTimeoutMs
        var id = 0x2A00
        while (System.currentTimeMillis() < deadline && !isCancelled()) {
            val probe = DnsMessages.query(id++, PROBE_NAME)
            val reply = runCatching {
                DatagramSocket().use { socket ->
                    socket.soTimeout = PROBE_TIMEOUT_MS
                    socket.send(DatagramPacket(probe, probe.size, upstream))
                    val buffer = ByteArray(MAX_DNS_UDP)
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    DnsMessages.header(buffer, packet.length)
                }
            }.recoverCatching { if (it is SocketTimeoutException) null else throw it }.getOrNull()
            if (reply != null && reply.isResponse) return true
            Thread.sleep(PROBE_INTERVAL_MS)
        }
        return false
    }

    companion object {
        /** Big enough for any UDP DNS reply (EDNS allows up to 64 KiB, in practice ~4 KiB). */
        const val MAX_DNS_UDP = 65_535
        private const val PROBE_NAME = "controld.com"
        private const val PROBE_TIMEOUT_MS = 1_500
        private const val PROBE_INTERVAL_MS = 500L
    }
}
