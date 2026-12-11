package com.hatcorp.controldqs.net

import java.io.ByteArrayOutputStream

/** Tiny helpers for the few DNS bits the app needs: building a probe query and reading a reply header. */
object DnsMessages {

    const val TYPE_A = 1
    const val CLASS_IN = 1

    /** Builds a standard recursive query for [name] (e.g. "controld.com"). */
    fun query(id: Int, name: String, type: Int = TYPE_A): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }
        u16(id and 0xFFFF)
        u16(0x0100) // standard query, recursion desired
        u16(1) // QDCOUNT
        u16(0) // ANCOUNT
        u16(0) // NSCOUNT
        u16(0) // ARCOUNT
        name.trimEnd('.').split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            require(bytes.size in 1..63) { "Bad DNS label: $label" }
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
        u16(type)
        u16(CLASS_IN)
        return out.toByteArray()
    }

    /** Header fields of a DNS message, or null if it is too short to be one. */
    data class Header(val id: Int, val isResponse: Boolean, val rcode: Int, val answerCount: Int)

    fun header(message: ByteArray, length: Int = message.size): Header? {
        if (length < 12) return null
        fun u16(i: Int) = ((message[i].toInt() and 0xFF) shl 8) or (message[i + 1].toInt() and 0xFF)
        val flags = u16(2)
        return Header(
            id = u16(0),
            isResponse = (flags and 0x8000) != 0,
            rcode = flags and 0x000F,
            answerCount = u16(6),
        )
    }

    /** Reads the first question name, for debug logging. Returns null if the message is malformed. */
    fun questionName(message: ByteArray): String? {
        if (message.size < 13) return null
        val labels = mutableListOf<String>()
        var i = 12
        while (i < message.size) {
            val len = message[i].toInt() and 0xFF
            if (len == 0) return labels.joinToString(".")
            if (len > 63 || i + 1 + len > message.size) return null // compression isn't used in questions
            labels += String(message, i + 1, len, Charsets.US_ASCII)
            i += 1 + len
        }
        return null
    }
}
