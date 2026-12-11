package com.hatcorp.controldqs.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DnsMessagesTest {

    @Test
    fun `query has the expected wire format`() {
        val q = DnsMessages.query(0xBEEF, "controld.com")
        // header (12) + 8"controld" + 3"com" + 0 + type + class
        assertEquals(12 + 1 + 8 + 1 + 3 + 1 + 4, q.size)
        val h = DnsMessages.header(q)!!
        assertEquals(0xBEEF, h.id)
        assertFalse(h.isResponse)
        assertEquals(0, h.rcode)
        assertEquals("controld.com", DnsMessages.questionName(q))
    }

    @Test
    fun `trailing dot is ignored`() {
        assertEquals("example.org", DnsMessages.questionName(DnsMessages.query(1, "example.org.")))
    }

    @Test
    fun `header reads response flags and rcode`() {
        val reply = DnsMessages.query(7, "x.test").copyOf().apply {
            this[2] = 0x81.toByte() // QR=1, RD=1
            this[3] = 0x83.toByte() // RA=1, RCODE=3 (NXDOMAIN)
            this[7] = 2 // ANCOUNT=2
        }
        val h = DnsMessages.header(reply)!!
        assertEquals(true, h.isResponse)
        assertEquals(3, h.rcode)
        assertEquals(2, h.answerCount)
    }

    @Test
    fun `short or malformed messages`() {
        assertNull(DnsMessages.header(ByteArray(5)))
        assertNull(DnsMessages.questionName(ByteArray(12)))
        assertNull(DnsMessages.questionName(ByteArray(12) + byteArrayOf(40, 1, 2)))
    }

    /** Builds a reply to [name] with [rcode] and one answer per entry of [rdatas] (compressed owner name). */
    private fun reply(name: String, type: Int, rcode: Int, rdatas: List<ByteArray>): ByteArray {
        val q = DnsMessages.query(9, name, type)
        val out = java.io.ByteArrayOutputStream()
        out.write(q)
        val bytes = out.toByteArray()
        bytes[2] = 0x81.toByte()
        bytes[3] = (0x80 or rcode).toByte()
        bytes[7] = rdatas.size.toByte()
        val tail = java.io.ByteArrayOutputStream()
        for (rd in rdatas) {
            tail.write(byteArrayOf(0xC0.toByte(), 12)) // pointer to the question name
            tail.write(byteArrayOf(0, type.toByte(), 0, 1, 0, 0, 0, 60, 0, rd.size.toByte()))
            tail.write(rd)
        }
        return bytes + tail.toByteArray()
    }

    @Test
    fun `answers reads records behind a compressed name`() {
        val r = reply("ads.example", DnsMessages.TYPE_A, 0, listOf(byteArrayOf(1, 2, 3, 4), byteArrayOf(5, 6, 7, 8)))
        val answers = DnsMessages.answers(r)
        assertEquals(2, answers.size)
        assertEquals(DnsMessages.TYPE_A, answers[1].type)
        assertEquals(listOf<Byte>(5, 6, 7, 8), answers[1].data.toList())
        assertEquals(DnsMessages.TYPE_A, DnsMessages.questionType(r))
    }

    @Test
    fun `zero address is classified as blocked`() {
        val r = reply("ads.example", DnsMessages.TYPE_A, 0, listOf(ByteArray(4)))
        assertEquals(DnsMessages.Outcome.Blocked, DnsMessages.classify(r))
        val r6 = reply("ads.example", DnsMessages.TYPE_AAAA, 0, listOf(ByteArray(16)))
        assertEquals(DnsMessages.Outcome.Blocked, DnsMessages.classify(r6))
    }

    @Test
    fun `real address is allowed and empty answer is allowed`() {
        assertEquals(
            DnsMessages.Outcome.Allowed,
            DnsMessages.classify(reply("ok.example", DnsMessages.TYPE_A, 0, listOf(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)))),
        )
        assertEquals(DnsMessages.Outcome.Allowed, DnsMessages.classify(reply("ok.example", DnsMessages.TYPE_A, 0, emptyList())))
    }

    @Test
    fun `rcodes map to outcomes`() {
        assertEquals(DnsMessages.Outcome.Blocked, DnsMessages.classify(reply("x.example", 1, DnsMessages.RCODE_REFUSED, emptyList())))
        assertEquals(DnsMessages.Outcome.NotFound, DnsMessages.classify(reply("x.example", 1, DnsMessages.RCODE_NXDOMAIN, emptyList())))
        assertEquals(DnsMessages.Outcome.Failed, DnsMessages.classify(reply("x.example", 1, DnsMessages.RCODE_SERVFAIL, emptyList())))
        assertEquals(DnsMessages.Outcome.Failed, DnsMessages.classify(null))
    }

    @Test
    fun `truncated reply yields no answers`() {
        val r = reply("ads.example", DnsMessages.TYPE_A, 0, listOf(byteArrayOf(1, 2, 3, 4)))
        assertEquals(0, DnsMessages.answers(r.copyOf(r.size - 3)).size)
    }
}
