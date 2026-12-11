package com.hatcorp.controldqs.net

import java.io.ByteArrayOutputStream

/** Tiny helpers for the few DNS bits the app needs: building a probe query and reading a reply header. */
object DnsMessages {

    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val CLASS_IN = 1

    const val RCODE_NOERROR = 0
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3
    const val RCODE_REFUSED = 5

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

    /** One resource record from the answer section. [data] is the raw RDATA. */
    class Answer(val type: Int, val data: ByteArray)

    /**
     * Reads the answer section, or returns an empty list if the message is malformed.
     * Handles name compression; only what's needed to inspect A/AAAA answers.
     */
    fun answers(message: ByteArray): List<Answer> {
        val header = header(message) ?: return emptyList()
        fun u16(i: Int) = ((message[i].toInt() and 0xFF) shl 8) or (message[i + 1].toInt() and 0xFF)

        /** Returns the offset just past a (possibly compressed) name, or -1 if malformed. */
        fun skipName(start: Int): Int {
            var i = start
            while (i < message.size) {
                val len = message[i].toInt() and 0xFF
                when {
                    len == 0 -> return i + 1
                    len and 0xC0 == 0xC0 -> return if (i + 1 < message.size) i + 2 else -1 // pointer ends the name
                    len > 63 -> return -1
                    else -> i += 1 + len
                }
            }
            return -1
        }

        var offset = 12
        val questions = u16(4)
        repeat(questions) {
            offset = skipName(offset)
            if (offset < 0 || offset + 4 > message.size) return emptyList()
            offset += 4 // QTYPE + QCLASS
        }
        val result = ArrayList<Answer>(header.answerCount)
        repeat(header.answerCount) {
            offset = skipName(offset)
            if (offset < 0 || offset + 10 > message.size) return result
            val type = u16(offset)
            val rdLength = u16(offset + 8)
            val rdStart = offset + 10
            if (rdStart + rdLength > message.size) return result
            result += Answer(type, message.copyOfRange(rdStart, rdStart + rdLength))
            offset = rdStart + rdLength
        }
        return result
    }

    enum class Outcome { Allowed, Blocked, NotFound, Failed }

    /**
     * How Control D answered. Blocked domains get 0.0.0.0 / :: by default (or REFUSED if the
     * user picked that block mode in the dashboard); NXDOMAIN is reported separately because
     * it also happens for domains that simply don't exist.
     */
    fun classify(reply: ByteArray?): Outcome {
        if (reply == null) return Outcome.Failed
        val header = header(reply) ?: return Outcome.Failed
        return when (header.rcode) {
            RCODE_REFUSED -> Outcome.Blocked
            RCODE_NXDOMAIN -> Outcome.NotFound
            RCODE_NOERROR -> {
                val addresses = answers(reply).filter { it.type == TYPE_A || it.type == TYPE_AAAA }
                if (addresses.isNotEmpty() && addresses.all { a -> a.data.all { it.toInt() == 0 } }) {
                    Outcome.Blocked
                } else {
                    Outcome.Allowed
                }
            }
            else -> Outcome.Failed
        }
    }

    /** The QTYPE of the first question (1 = A, 28 = AAAA...), or -1. */
    fun questionType(message: ByteArray): Int {
        if (message.size < 13) return -1
        var i = 12
        while (i < message.size) {
            val len = message[i].toInt() and 0xFF
            if (len == 0) {
                return if (i + 2 < message.size) ((message[i + 1].toInt() and 0xFF) shl 8) or (message[i + 2].toInt() and 0xFF) else -1
            }
            if (len > 63) return -1
            i += 1 + len
        }
        return -1
    }
}
