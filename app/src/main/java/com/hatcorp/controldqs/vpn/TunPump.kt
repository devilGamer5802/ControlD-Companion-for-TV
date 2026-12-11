package com.hatcorp.controldqs.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import com.hatcorp.controldqs.BuildConfig
import com.hatcorp.controldqs.net.DnsMessages
import com.hatcorp.controldqs.net.Ipv4Udp
import java.io.FileDescriptor
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Moves DNS packets between the VPN interface and ctrld.
 *
 * One reader thread polls the TUN file descriptor. Every UDP packet addressed to the virtual DNS
 * server on port 53 is handed to a small worker pool, forwarded to ctrld, and the reply is written
 * back into the TUN as an IPv4/UDP packet. Everything else is dropped (nothing else is routed here).
 *
 * Works on Android 9 too, where the TUN descriptor can't be switched to blocking mode, by using poll().
 */
class TunPump(
    tun: ParcelFileDescriptor,
    private val dnsServer: ByteArray,
    private val forwarder: DnsForwarder,
    private val onQuery: () -> Unit = {},
) {
    private val fd: FileDescriptor = tun.fileDescriptor
    private val running = AtomicBoolean(false)
    private val ipId = AtomicInteger(1)
    private val writeLock = Any()
    private var reader: Thread? = null

    private val workers = ThreadPoolExecutor(
        2, MAX_WORKERS, 30, TimeUnit.SECONDS,
        ArrayBlockingQueue(QUEUE_SIZE),
        { r -> Thread(r, "dns-worker").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy(), // under a flood, drop the oldest queries; clients retry
    )

    fun start() {
        check(running.compareAndSet(false, true)) { "already started" }
        reader = Thread(::readLoop, "tun-reader").apply { isDaemon = true; start() }
    }

    fun stop() {
        running.set(false)
        reader?.join(POLL_TIMEOUT_MS * 2L)
        reader = null
        workers.shutdownNow()
    }

    private fun readLoop() {
        val buffer = ByteArray(MTU)
        val pollFds = arrayOf(StructPollfd().apply { fd = this@TunPump.fd; events = OsConstants.POLLIN.toShort() })
        while (running.get()) {
            try {
                if (Os.poll(pollFds, POLL_TIMEOUT_MS) <= 0) continue
                val length = Os.read(fd, buffer, 0, buffer.size)
                if (length <= 0) continue
                handle(buffer.copyOf(length))
            } catch (e: ErrnoException) {
                when (e.errno) {
                    OsConstants.EAGAIN, OsConstants.EINTR -> continue
                    else -> {
                        if (running.get()) Log.w(TAG, "TUN read failed: ${e.message}")
                        break
                    }
                }
            }
        }
    }

    private fun handle(packet: ByteArray) {
        val datagram = Ipv4Udp.parse(packet) ?: return
        if (datagram.destinationPort != DNS_PORT || !datagram.destinationAddress.contentEquals(dnsServer)) return
        onQuery()
        workers.execute {
            val reply = forwarder.forward(datagram.payload)
            val outcome = DnsMessages.classify(reply)
            val name = DnsMessages.questionName(datagram.payload)
            if (name != null) {
                QueryLog.add(QueryRecord(System.currentTimeMillis(), name, DnsMessages.questionType(datagram.payload), outcome))
            }
            if (BuildConfig.DEBUG) Log.d(TAG, "$name -> $outcome")
            if (reply != null) write(Ipv4Udp.reply(datagram, reply, ipId.getAndIncrement()))
        }
    }

    private fun write(packet: ByteArray) {
        if (!running.get()) return
        synchronized(writeLock) {
            try {
                var offset = 0
                while (offset < packet.size) offset += Os.write(fd, packet, offset, packet.size - offset)
            } catch (e: ErrnoException) {
                if (running.get()) Log.w(TAG, "TUN write failed: ${e.message}")
            }
        }
    }

    private companion object {
        const val TAG = "TunPump"
        const val DNS_PORT = 53
        const val MTU = 32_767
        const val POLL_TIMEOUT_MS = 500
        const val MAX_WORKERS = 16
        const val QUEUE_SIZE = 256
    }
}
