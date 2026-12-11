package com.hatcorp.controldqs.pairing

import com.hatcorp.controldqs.setup.ResolverInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder

class PairingTest {
    private val text = PageText(
        title = "T", intro = "I", resolverLabel = "R", resolverHint = "RH", clientLabel = "C", clientHint = "CH",
        send = "Send", errorEmpty = "EMPTY", errorInvalid = "INVALID", doneTitle = "DONE", doneBody = "DB",
        expiredTitle = "EXPIRED", expiredBody = "EB",
    )
    private val host = "192.168.1.42:41235"

    private fun request(method: String, target: String, body: String = "", hostHeader: String = host) =
        PairingHttp.Request(
            method, target.substringBefore('?'), PairingHttp.decodeForm(target.substringAfter('?', "")),
            mapOf("host" to hostHeader), body,
        )

    private fun form(vararg pairs: Pair<String, String>) =
        pairs.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }

    // ------------------------------------------------------------- HTTP parsing

    @Test
    fun `reads a form post`() {
        val raw = "POST / HTTP/1.1\r\nHost: $host\r\nContent-Type: application/x-www-form-urlencoded\r\n" +
            "Content-Length: 23\r\n\r\nt=abc&resolver=p2&x=%2F"
        val req = PairingHttp.readRequest(ByteArrayInputStream(raw.toByteArray()))!!
        assertEquals("POST", req.method)
        assertEquals("/", req.path)
        assertEquals(host, req.headers["host"])
        assertEquals(mapOf("t" to "abc", "resolver" to "p2", "x" to "/"), PairingHttp.decodeForm(req.body))
    }

    @Test
    fun `rejects oversized or malformed requests`() {
        val huge = "GET / HTTP/1.1\r\nX: " + "a".repeat(PairingHttp.MAX_HEADER_BYTES) + "\r\n\r\n"
        assertNull(PairingHttp.readRequest(ByteArrayInputStream(huge.toByteArray())))
        val bigBody = "POST / HTTP/1.1\r\nContent-Length: ${PairingHttp.MAX_BODY_BYTES + 1}\r\n\r\n"
        assertNull(PairingHttp.readRequest(ByteArrayInputStream(bigBody.toByteArray())))
        assertNull(PairingHttp.readRequest(ByteArrayInputStream("NONSENSE\r\n\r\n".toByteArray())))
        assertNull(PairingHttp.readRequest(ByteArrayInputStream("GET / HTTP/1.1\r\nHost: x".toByteArray())))
    }

    @Test
    fun `responses carry strict security headers`() {
        val out = ByteArrayOutputStream()
        PairingHttp.write(PairingHttp.Response(200, "OK", "hi"), out)
        val text = out.toString("UTF-8")
        assertTrue(text.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue("default-src 'none'" in text)
        assertTrue("Cache-Control: no-store" in text)
        assertTrue(text.endsWith("\r\n\r\nhi"))
    }

    @Test
    fun `html is escaped`() {
        assertEquals("&lt;script&gt;&quot;a&#39;&amp;", PairingHttp.escape("<script>\"a'&"))
    }

    // ------------------------------------------------------------- handler

    @Test
    fun `form needs the code`() {
        val h = PairingHandler("secretcode", host, text) {}
        assertEquals(200, h.handle(request("GET", "/?t=secretcode")).status)
        assertEquals(403, h.handle(request("GET", "/?t=wrong")).status)
        assertEquals(403, h.handle(request("GET", "/")).status)
        assertEquals(404, h.handle(request("GET", "/favicon.ico")).status)
    }

    @Test
    fun `other hosts are refused`() {
        val h = PairingHandler("secretcode", host, text) {}
        assertEquals(400, h.handle(request("GET", "/?t=secretcode", hostHeader = "evil.example")).status)
    }

    @Test
    fun `valid submission is delivered once`() {
        var received: ResolverInput.Result.Valid? = null
        val h = PairingHandler("secretcode", host, text) { received = it }
        val res = h.handle(
            request("POST", "/", form("t" to "secretcode", "resolver" to "https://dns.controld.com/abcd1234/living-room", "client" to "")),
        )
        assertEquals(200, res.status)
        assertTrue("DONE" in res.body)
        assertEquals("abcd1234", received?.resolverId)
        assertEquals("living-room", received?.clientName)
        assertTrue(h.isFinished)
        assertEquals(410, h.handle(request("GET", "/?t=secretcode")).status)
    }

    @Test
    fun `invalid submission shows the form again with the error and the typed text escaped`() {
        var received = false
        val h = PairingHandler("secretcode", host, text) { received = true }
        val res = h.handle(request("POST", "/", form("t" to "secretcode", "resolver" to "<b>nope!</b>")))
        assertEquals(200, res.status)
        assertTrue("INVALID" in res.body)
        assertTrue("&lt;b&gt;nope!&lt;/b&gt;" in res.body)
        assertFalse("<b>nope" in res.body)
        assertFalse(received)
        assertFalse(h.isFinished)
        assertTrue("EMPTY" in h.handle(request("POST", "/", form("t" to "secretcode", "resolver" to " "))).body)
    }

    @Test
    fun `too many wrong codes end the session`() {
        val h = PairingHandler("secretcode", host, text) {}
        repeat(PairingHandler.MAX_BAD_TOKENS) { h.handle(request("GET", "/?t=guess$it")) }
        assertTrue(h.isFinished)
        assertEquals(410, h.handle(request("GET", "/?t=secretcode")).status)
    }

    @Test
    fun `codes are 16 base32 characters and differ`() {
        val a = PairingServer.newToken()
        val b = PairingServer.newToken()
        assertTrue(Regex("^[a-z2-7]{16}$").matches(a))
        assertNotEquals(a, b)
    }

    // ------------------------------------------------------------- real socket, end to end

    @Test
    fun `server serves the form and stops after a submission`() {
        var received: ResolverInput.Result.Valid? = null
        val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
        val server = PairingServer(loopback, text, onReceived = { received = it }).start()
        try {
            val get = URL(server.url).openConnection() as HttpURLConnection
            assertEquals(200, get.responseCode)
            assertTrue("name=\"resolver\"" in get.inputStream.bufferedReader().readText())

            val post = URL("http://127.0.0.1:${server.port}/").openConnection() as HttpURLConnection
            post.requestMethod = "POST"
            post.doOutput = true
            post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            post.outputStream.use { it.write(form("t" to server.token, "resolver" to "x-hagezi-ultimate", "client" to "Lounge TV").toByteArray()) }
            assertEquals(200, post.responseCode)
            assertEquals("x-hagezi-ultimate", received?.resolverId)
            assertEquals("Lounge-TV", received?.clientName)

            Thread.sleep(200)
            assertFalse(server.isRunning)
            assertTrue(runCatching { Socket("127.0.0.1", server.port).close() }.isFailure)
        } finally {
            server.close()
        }
    }
}
