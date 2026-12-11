package com.hatcorp.controldqs.setup

import com.hatcorp.controldqs.setup.ResolverInput.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolverInputTest {

    @Test
    fun `bare resolver id is accepted and lower-cased`() {
        assertEquals(Result.Valid("abcd1234ef", null), ResolverInput.validate("  ABCD1234ef ", ""))
    }

    @Test
    fun `free resolver ids with dashes are accepted`() {
        assertEquals(Result.Valid("x-hagezi-ultimate", "TREX-ULTIMATE"), ResolverInput.validate("x-hagezi-ultimate", "TREX-ULTIMATE"))
    }

    @Test
    fun `doh link yields id and client name`() {
        val parsed = ResolverInput.parse("https://dns.controld.com/abcd1234/living-room-tv")
        assertEquals("abcd1234", parsed?.resolverId)
        assertEquals("living-room-tv", parsed?.clientName)
    }

    @Test
    fun `free doh link is accepted`() {
        assertEquals("x-hagezi-ultimate", ResolverInput.parse("https://freedns.controld.com/x-hagezi-ultimate")?.resolverId)
    }

    @Test
    fun `typed client name wins over the one in the link`() {
        assertEquals(
            Result.Valid("abcd1234", "Bedroom-TV"),
            ResolverInput.validate("https://dns.controld.com/abcd1234/living-room-tv", "Bedroom TV"),
        )
    }

    @Test
    fun `ctrld one-liner argument is understood`() {
        assertEquals("abcd1234", ResolverInput.parse("sh -c 'sh -s -- --cd abcd1234'")?.resolverId)
        assertEquals("abcd1234", ResolverInput.parse("--cd=abcd1234")?.resolverId)
    }

    @Test
    fun `links to other hosts are rejected`() {
        assertNull(ResolverInput.parse("https://dns.example.com/abcd1234"))
        assertEquals(Result.InvalidResolverId, ResolverInput.validate("https://evil.test/abcd", ""))
    }

    @Test
    fun `empty and malformed ids`() {
        assertEquals(Result.Empty, ResolverInput.validate("   ", "tv"))
        assertEquals(Result.InvalidResolverId, ResolverInput.validate("abc def", ""))
        assertEquals(Result.InvalidResolverId, ResolverInput.validate("-abcd", ""))
        assertFalse(ResolverInput.isValidResolverId("abcd_1234"))
        assertTrue(ResolverInput.isValidResolverId("p2"))
    }

    @Test
    fun `client names are sanitised to a hostname-like label`() {
        assertEquals("Living-Room-TV", ResolverInput.sanitiseClientName(" Living  Room_TV! "))
        assertEquals("", ResolverInput.sanitiseClientName("!!!"))
        assertEquals(ResolverInput.MAX_CLIENT_NAME, ResolverInput.sanitiseClientName("a".repeat(100)).length)
    }
}
