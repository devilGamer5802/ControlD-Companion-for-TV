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
}
