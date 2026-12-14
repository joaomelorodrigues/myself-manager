package com.myself.app.server

import com.myself.app.platform.PlatformContext
import com.myself.app.platform.Prefs
import com.myself.app.platform.preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The Myself Server a module keeps its data on: its [address] (`http://192.168.1.10:4010`) and
 * whether to trust its certificate when it has one of its own. Each module has its own; the account
 * is the server's ([ServerAccounts]), so one sign-in serves every module on the same server.
 */
data class ServerSettings(val address: String = "", val trustSelfSigned: Boolean = false) {
    val isSet: Boolean get() = address.isNotBlank()
}

/** Each module's server, by module id. Nothing secret: the tokens are in [ServerAccounts]. */
class ServerSettingsStore(private val prefs: Prefs) {
    fun get(moduleId: String): ServerSettings = ServerSettings(
        address = prefs.getString(ADDRESS + moduleId, null).orEmpty(),
        trustSelfSigned = prefs.getBoolean(TRUST + moduleId, false),
    )

    fun save(moduleId: String, settings: ServerSettings) {
        val editor = prefs.edit()
        if (settings.isSet) editor.putString(ADDRESS + moduleId, settings.address) else editor.remove(ADDRESS + moduleId)
        editor.putBoolean(TRUST + moduleId, settings.trustSelfSigned).commit()
        _changes.update { it + 1 }
    }

    /** The servers [ids] are on (only those that have one), by module id. */
    fun of(ids: Collection<String>): Map<String, ServerSettings> = ids.associateWith(::get).filterValues { it.isSet }

    companion object {
        const val FILE = "module_server"
        private const val ADDRESS = "address_"
        private const val TRUST = "trust_"
        private val _changes = MutableStateFlow(0)

        /** Ticks whenever a module's server changes, for the settings that show it. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

fun PlatformContext.serverSettings(): ServerSettingsStore = ServerSettingsStore(preferences(ServerSettingsStore.FILE))
