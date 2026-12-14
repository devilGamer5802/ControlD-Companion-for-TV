package com.hatcorp.controldqs.pairing

import com.hatcorp.controldqs.setup.ResolverInput
import java.io.IOException
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.SocketException
import java.security.SecureRandom

/**
 * A tiny web server that runs only while the "Use your phone" screen is open. It listens on the TV's
 * LAN address, on a random port, and serves [PairingHandler]. It stops itself after a successful
 * submission (or too many wrong codes); call [close] when leaving the screen.
 */
class PairingServer(
    private val address: Inet4Address,
    text: PageText,
    onReceived: (ResolverInput.Result.Valid) -> Unit,
    val token: String = newToken(),
) : AutoCloseable {

    private val socket = ServerSocket(0, BACKLOG, address)
    val port: Int = socket.localPort

    /** What the QR code holds. */
    val url: String = "http://${address.hostAddress}:$port/?t=$token"

    private val handler = PairingHandler(token, "${address.hostAddress}:$port", text, onReceived)
    private val thread = Thread(::serve, "pairing-http").apply { isDaemon = true }

    fun start(): PairingServer = apply { thread.start() }

    val isRunning: Boolean get() = !socket.isClosed

    private fun serve() {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                break // closed
            } catch (_: IOException) {
                continue
            }
            client.use { c ->
                runCatching {
                    c.soTimeout = READ_TIMEOUT_MS
                    val request = PairingHttp.readRequest(c.getInputStream())
                    val response = request?.let(handler::handle)
                        ?: PairingHttp.Response(400, "Bad Request", "")
                    PairingHttp.write(response, c.getOutputStream())
                }
            }
            if (handler.isFinished) close()
        }
    }

    override fun close() {
        runCatching { socket.close() }
    }

    companion object {
        private const val BACKLOG = 4
        private const val READ_TIMEOUT_MS = 5_000

        private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz234567"

        /**
         * 80 random bits as 16 lower-case base32 characters: short enough to type if the QR code
         * can't be scanned, and with the 10-attempt limit there's no realistic way to guess it.
         */
        fun newToken(random: SecureRandom = SecureRandom()): String {
            val bytes = ByteArray(10).also(random::nextBytes)
            val bits = StringBuilder()
            var buffer = 0
            var count = 0
            for (b in bytes) {
                buffer = (buffer shl 8) or (b.toInt() and 0xFF)
                count += 8
                while (count >= 5) {
                    bits.append(ALPHABET[(buffer shr (count - 5)) and 31])
                    count -= 5
                }
            }
            return bits.toString()
        }
    }
}
