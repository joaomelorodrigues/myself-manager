package com.myselfmanager.app.server

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The Myself Manager Server a module keeps its data on: its [address] (`https://api.example.com`). Each
 * module has its own; the account is the server's ([ServerAccounts]), so one sign-in serves every
 * module on the same server.
 */
data class ServerSettings(val address: String = "") {
    val isSet: Boolean get() = address.isNotBlank()
}

/** The server the app offers to whoever doesn't run one. */
const val CLOUD_ADDRESS = "https://api.myselfmanager.com"
const val CLOUD_NAME = "Myself Manager Cloud"

/** Each module's server, by module id. Nothing secret: the tokens are in [ServerAccounts]. */
class ServerSettingsStore(private val prefs: Prefs) {
    fun get(moduleId: String): ServerSettings = ServerSettings(address = prefs.getString(ADDRESS + moduleId, null).orEmpty())

    fun save(moduleId: String, settings: ServerSettings) {
        val editor = prefs.edit()
        if (settings.isSet) editor.putString(ADDRESS + moduleId, settings.address) else editor.remove(ADDRESS + moduleId)
        // What an older version kept: whether to trust a server's own certificate. It is gone.
        editor.remove(OLD_TRUST + moduleId).commit()
        _changes.update { it + 1 }
    }

    /** The servers [ids] are on (only those that have one), by module id. */
    fun of(ids: Collection<String>): Map<String, ServerSettings> = ids.associateWith(::get).filterValues { it.isSet }

    companion object {
        const val FILE = "module_server"
        private const val ADDRESS = "address_"
        private const val OLD_TRUST = "trust_"
        private val _changes = MutableStateFlow(0)

        /** Ticks whenever a module's server changes, for the settings that show it. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

fun PlatformContext.serverSettings(): ServerSettingsStore = ServerSettingsStore(preferences(ServerSettingsStore.FILE))
