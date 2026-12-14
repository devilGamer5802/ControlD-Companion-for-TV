package com.hatcorp.controldqs.pairing

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

/**
 * Just enough HTTP/1.1 for the one-page phone form: one request per connection, small limits,
 * no keep-alive. Kept free of Android classes so it can be unit-tested on the JVM.
 */
internal object PairingHttp {
    const val MAX_HEADER_BYTES = 8 * 1024
    const val MAX_BODY_BYTES = 4 * 1024

    data class Request(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        /** Header names are lower-case. */
        val headers: Map<String, String>,
        val body: String,
    )

    data class Response(val status: Int, val reason: String, val body: String)

    /** Reads one request, or returns null if it is malformed or over the size limits. */
    fun readRequest(input: InputStream): Request? {
        val head = ByteArrayOutputStream()
        var matched = 0 // progress through "\r\n\r\n"
        while (matched < 4) {
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            if (head.size() > MAX_HEADER_BYTES) return null
            matched = when {
                b == '\r'.code && (matched == 0 || matched == 2) -> matched + 1
                b == '\n'.code && (matched == 1 || matched == 3) -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
        }
        val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n")
        val requestLine = lines.first().split(' ')
        if (requestLine.size != 3 || !requestLine[2].startsWith("HTTP/1.")) return null
        val (method, target) = requestLine

        val headers = lines.drop(1)
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) null else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
            }
            .toMap()

        val length = headers["content-length"]?.let { it.toIntOrNull() ?: return null } ?: 0
        if (length < 0 || length > MAX_BODY_BYTES) return null
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) return null
            read += n
        }

        return Request(
            method = method,
            path = target.substringBefore('?'),
            query = decodeForm(target.substringAfter('?', "")),
            headers = headers,
            body = String(body, Charsets.UTF_8),
        )
    }

    /** Decodes `a=1&b=two` (as sent by an HTML form). Malformed pairs are skipped. */
    fun decodeForm(text: String): Map<String, String> =
        text.split('&')
            .filter { it.isNotEmpty() }
            .mapNotNull { pair ->
                runCatching {
                    URLDecoder.decode(pair.substringBefore('='), "UTF-8") to
                        URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
                }.getOrNull()
            }
            .toMap()

    fun write(response: Response, out: OutputStream) {
        val body = response.body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            append("HTTP/1.1 ${response.status} ${response.reason}\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            // Nothing is loaded from anywhere: inline styles only, and the form posts back here.
            append("Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'\r\n")
            append("\r\n")
        }
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
