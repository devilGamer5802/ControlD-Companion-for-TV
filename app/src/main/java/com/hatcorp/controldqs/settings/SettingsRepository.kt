package com.hatcorp.controldqs.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hatcorp.controldqs.engine.CtrldEngine
import com.hatcorp.controldqs.engine.UpstreamProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Everything the app remembers between launches. Stored on-device only (backups are disabled). */
data class AppSettings(
    val resolverId: String? = null,
    val clientName: String? = null,
    val protocol: UpstreamProtocol = UpstreamProtocol.DOH3,
    /** True while the user wants the VPN on; used to reconnect after a reboot or an app update. */
    val wantsConnected: Boolean = false,
    /** Reconnect automatically when the TV starts up (if the VPN was on). */
    val startOnBoot: Boolean = true,
) {
    /** The ctrld settings, or null if no Resolver ID has been saved yet. */
    fun toEngineConfig(): CtrldEngine.Config? =
        resolverId?.let { CtrldEngine.Config(it, clientName, protocol) }
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            resolverId = prefs[RESOLVER_ID]?.takeIf { it.isNotBlank() },
            clientName = prefs[CLIENT_NAME]?.takeIf { it.isNotBlank() },
            protocol = prefs[PROTOCOL]
                ?.let { runCatching { UpstreamProtocol.valueOf(it) }.getOrNull() }
                ?: UpstreamProtocol.DOH3,
            wantsConnected = prefs[WANTS_CONNECTED] ?: false,
            startOnBoot = prefs[START_ON_BOOT] ?: true,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    /** Saves the resolver the user just configured. */
    suspend fun saveConnection(config: CtrldEngine.Config) {
        store.edit { prefs ->
            prefs[RESOLVER_ID] = config.resolverId
            if (config.clientName.isNullOrBlank()) prefs.remove(CLIENT_NAME) else prefs[CLIENT_NAME] = config.clientName
            prefs[PROTOCOL] = config.protocol.name
        }
    }

    suspend fun setProtocol(protocol: UpstreamProtocol) {
        store.edit { it[PROTOCOL] = protocol.name }
    }

    suspend fun setWantsConnected(value: Boolean) {
        store.edit { it[WANTS_CONNECTED] = value }
    }

    suspend fun setStartOnBoot(value: Boolean) {
        store.edit { it[START_ON_BOOT] = value }
    }

    private companion object {
        val RESOLVER_ID = stringPreferencesKey("resolver_id")
        val CLIENT_NAME = stringPreferencesKey("client_name")
        val PROTOCOL = stringPreferencesKey("protocol")
        val WANTS_CONNECTED = booleanPreferencesKey("wants_connected")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
    }
}
