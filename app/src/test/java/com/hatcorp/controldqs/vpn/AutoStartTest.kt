package com.hatcorp.controldqs.vpn

import com.hatcorp.controldqs.settings.AppSettings
import com.hatcorp.controldqs.vpn.AutoStart.Trigger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoStartTest {
    private val wasOn = AppSettings(resolverId = "x-hagezi-ultimate", wantsConnected = true, startOnBoot = true)

    @Test
    fun `reconnects after boot when it was on`() {
        assertTrue(AutoStart.shouldConnect(Trigger.Boot, wasOn, vpnPermissionGranted = true))
    }

    @Test
    fun `stays off when the user had disconnected`() {
        assertFalse(AutoStart.shouldConnect(Trigger.Boot, wasOn.copy(wantsConnected = false), true))
        assertFalse(AutoStart.shouldConnect(Trigger.AppUpdated, wasOn.copy(wantsConnected = false), true))
    }

    @Test
    fun `start on boot switch only affects boot`() {
        val noBoot = wasOn.copy(startOnBoot = false)
        assertFalse(AutoStart.shouldConnect(Trigger.Boot, noBoot, true))
        assertTrue(AutoStart.shouldConnect(Trigger.AppUpdated, noBoot, true))
    }

    @Test
    fun `needs vpn permission and a resolver`() {
        assertFalse(AutoStart.shouldConnect(Trigger.Boot, wasOn, vpnPermissionGranted = false))
        assertFalse(AutoStart.shouldConnect(Trigger.Boot, wasOn.copy(resolverId = null), true))
    }

    @Test
    fun `only system broadcasts are triggers`() {
        assertTrue(AutoStart.triggerFor("android.intent.action.BOOT_COMPLETED") == Trigger.Boot)
        assertTrue(AutoStart.triggerFor("android.intent.action.MY_PACKAGE_REPLACED") == Trigger.AppUpdated)
        assertTrue(AutoStart.triggerFor("android.intent.action.QUICKBOOT_POWERON") == null)
    }
}
