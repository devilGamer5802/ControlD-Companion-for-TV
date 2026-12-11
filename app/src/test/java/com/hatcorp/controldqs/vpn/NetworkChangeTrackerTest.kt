package com.hatcorp.controldqs.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkChangeTrackerTest {
    @Test
    fun `first network is the one we connected on`() {
        val t = NetworkChangeTracker()
        assertFalse(t.onAvailable(100))
    }

    @Test
    fun `switching networks needs a restart`() {
        val t = NetworkChangeTracker()
        t.onAvailable(100)
        assertTrue(t.onAvailable(200)) // e.g. Wi-Fi -> Ethernet
        t.onEngineRestarted(200)
        assertFalse(t.onAvailable(200))
    }

    @Test
    fun `same network coming back after a drop needs a restart`() {
        val t = NetworkChangeTracker()
        t.onAvailable(100)
        t.onLost(100)
        assertTrue(t.onAvailable(100))
        t.onEngineRestarted(100)
        assertFalse(t.onAvailable(100))
    }

    @Test
    fun `losing some other network is ignored`() {
        val t = NetworkChangeTracker()
        t.onAvailable(100)
        t.onLost(300)
        assertFalse(t.onAvailable(100))
    }
}
