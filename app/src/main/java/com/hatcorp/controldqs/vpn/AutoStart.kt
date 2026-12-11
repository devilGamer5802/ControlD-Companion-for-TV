package com.hatcorp.controldqs.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import androidx.core.content.ContextCompat
import com.hatcorp.controldqs.settings.AppSettings
import com.hatcorp.controldqs.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** When to bring the VPN back without the user opening the app. */
object AutoStart {
    enum class Trigger {
        /** The TV finished starting up. */
        Boot,

        /** This app was just updated (an update stops the running VPN). */
        AppUpdated,
    }

    /**
     * Reconnect only if the user had the VPN on, a resolver is saved, and Android still lets us run a
     * VPN (another VPN app may have taken over). After a reboot the "Start on boot" switch also applies;
     * after an update we always restore what was running.
     */
    fun shouldConnect(trigger: Trigger, settings: AppSettings, vpnPermissionGranted: Boolean): Boolean =
        vpnPermissionGranted &&
            settings.wantsConnected &&
            settings.resolverId != null &&
            (trigger == Trigger.AppUpdated || settings.startOnBoot)

    fun triggerFor(action: String?): Trigger? = when (action) {
        Intent.ACTION_BOOT_COMPLETED -> Trigger.Boot
        Intent.ACTION_MY_PACKAGE_REPLACED -> Trigger.AppUpdated
        else -> null
    }
}

/** Receives BOOT_COMPLETED and MY_PACKAGE_REPLACED (both sent only by the system). */
class AutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = AutoStart.triggerFor(intent.action) ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(app).current()
                // prepare() returns null when the user has already allowed this app's VPN.
                val permitted = VpnService.prepare(app) == null
                if (AutoStart.shouldConnect(trigger, settings, permitted)) {
                    Log.i(TAG, "$trigger: reconnecting to ${settings.resolverId}")
                    ContextCompat.startForegroundService(app, DnsVpnService.connectSavedIntent(app))
                } else {
                    Log.i(TAG, "$trigger: not reconnecting (wanted=${settings.wantsConnected}, onBoot=${settings.startOnBoot}, permitted=$permitted)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "auto-start failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "AutoStart"
    }
}
