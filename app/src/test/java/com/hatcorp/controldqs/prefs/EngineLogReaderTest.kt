package com.hatcorp.controldqs.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneOffset

class EngineLogReaderTest {
    private val utc = ZoneOffset.UTC

    @Test
    fun `colour codes and blank lines are removed`() {
        val text = "\u001B[32mINF\u001B[0m starting ctrld\n\n\u001B[1;31mERR\u001B[0m oops   \n"
        assertEquals(listOf("INF starting ctrld", "ERR oops"), EngineLogReader.clean(text, 10, utc))
    }

    @Test
    fun `only the last lines are kept`() {
        val text = (1..10).joinToString("\n") { "line $it" }
        assertEquals(listOf("line 9", "line 10"), EngineLogReader.clean(text, 2, utc))
    }

    @Test
    fun `ctrld json lines become readable`() {
        val line = """{"level":"info","bootstrap_ip":"76.76.2.11","time":"2026-12-11T09:37:20Z.336","time":"2026-12-11T09:37:21Z.001","message":"using bootstrap IP for upstream.0"}"""
        assertEquals(
            "09:37:20 INFO using bootstrap IP for upstream.0 bootstrap_ip=76.76.2.11",
            EngineLogReader.readable(line, utc),
        )
    }

    @Test
    fun `escapes and numbers are read`() {
        val fields = FlatJson.parse("""{"message":"a \"quoted\" A\nb","n":42,"ok":true}""")!!
        assertEquals("a \"quoted\" A\nb", fields["message"])
        assertEquals("42", fields["n"])
        assertEquals("true", fields["ok"])
    }

    @Test
    fun `non json and nested json are left alone`() {
        assertEquals("plain text", EngineLogReader.readable("plain text", utc))
        assertNull(FlatJson.parse("""{"message":"x","obj":{"a":1}}"""))
        assertEquals("{broken", EngineLogReader.readable("{broken", utc))
    }

    @Test
    fun `timestamps with and without fractions are read`() {
        val expected = java.time.Instant.parse("2026-12-11T09:37:20Z")
        assertEquals(expected, EngineLogReader.parseTime("2026-12-11T09:37:20Z.336"))
        assertEquals(expected, EngineLogReader.parseTime("2026-12-11T09:37:20.5Z"))
        assertEquals(expected, EngineLogReader.parseTime("2026-12-11T15:07:20+05:30"))
        assertNull(EngineLogReader.parseTime("yesterday"))
    }
}
