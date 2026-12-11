package com.hatcorp.controldqs.status

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test
    fun `minutes and seconds under an hour`() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:59", formatDuration(59_999))
        assertEquals("12:05", formatDuration(725_000))
    }

    @Test
    fun `hours are shown once reached`() {
        assertEquals("1:02:05", formatDuration(3_725_000))
        assertEquals("27:00:00", formatDuration(97_200_000))
    }

    @Test
    fun `negative durations clamp to zero`() {
        assertEquals("0:00", formatDuration(-5_000))
    }
}
