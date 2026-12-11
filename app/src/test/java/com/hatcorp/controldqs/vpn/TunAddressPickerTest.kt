package com.hatcorp.controldqs.vpn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunAddressPickerTest {

    @Test
    fun `first candidate when nothing clashes`() {
        val a = TunAddressPicker.pick(listOf("192.168.1.20" to 24, "127.0.0.1" to 8))
        assertEquals("10.111.222.1", a.interfaceAddress)
        assertEquals("10.111.222.2", a.dnsServer)
    }

    @Test
    fun `skips a candidate the TV is already on`() {
        val a = TunAddressPicker.pick(listOf("10.111.222.50" to 24))
        assertEquals("172.29.222.2", a.dnsServer)
    }

    @Test
    fun `a wide network covers several candidates`() {
        // A 10.0.0.0/8 LAN clashes with both 10.x candidates.
        val a = TunAddressPicker.pick(listOf("10.0.0.5" to 8, "172.29.0.1" to 16))
        assertEquals("192.168.222.2", a.dnsServer)
    }

    @Test
    fun `overlap maths`() {
        val net = TunAddressPicker.toInt("10.111.222.0")
        assertTrue(TunAddressPicker.overlaps(net, 24, TunAddressPicker.toInt("10.111.222.9"), 32))
        assertTrue(TunAddressPicker.overlaps(net, 24, TunAddressPicker.toInt("10.0.0.1"), 8))
        assertFalse(TunAddressPicker.overlaps(net, 24, TunAddressPicker.toInt("10.111.223.1"), 24))
        assertTrue(TunAddressPicker.overlaps(net, 24, 0, 0)) // a default route overlaps everything
    }

    @Test
    fun `toBytes`() {
        assertArrayEquals(byteArrayOf(10, 111, 222.toByte(), 2), TunAddressPicker.toBytes("10.111.222.2"))
    }
}
