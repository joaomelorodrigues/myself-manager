package com.myselfmanager.app.server

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.securePreferences
import com.myselfmanager.app.sharelink.AuthConfig
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/**
 * Who is signed in on one Myself Manager Server ([server], its address), and the tokens that say so.
 * The [refreshToken] is an offline one: the syncs in the background keep working for months
 * without a sign-in. Null [refreshToken] and [accessToken]: the sign-in ran out (or was ended
 * elsewhere), and the person signs in again; who they were is kept to say so.
 */
@Serializable
data class ServerAccount(
    val server: String,
    val userId: String,
    val username: String,
    val name: String,
    val issuer: String,
    val clientId: String,
    val scopes: List<String> = emptyList(),
    val refreshToken: String? = null,
    val accessToken: String? = null,
    /** When [accessToken] stops working (epoch milliseconds). */
    val accessUntil: Long = 0,
    val idToken: String? = null,
) {
    val signedIn: Boolean get() = refreshToken != null || accessToken != null

    /** "Alex" (or "alex" when the account has no name). */
    val label: String get() = name.ifBlank { username }

    val authConfig: AuthConfig get() = AuthConfig(issuer, clientId, scopes)
}

/** What a sign-in or a refresh gives. [expiresIn] in seconds. */
data class Tokens(val access: String, val refresh: String?, val idToken: String?, val expiresIn: Int?)

/** The sign-in provider (Keycloak) as the app uses it: [OidcSignIn] in the app, a fake in tests. */
interface SignInProvider {
    /**
     * The sign-in in the system browser, at [config]'s issuer; [create] opens it on a new account. Throws
     * [SignInCancelled] when the person closes it, [ServerUnreachable] when the issuer doesn't answer.
     */
    suspend fun signIn(config: AuthConfig, create: Boolean = false): Tokens

    /** New tokens for [refreshToken]; [SignInNeeded] when the issuer no longer takes it. */
    suspend fun refresh(config: AuthConfig, refreshToken: String): Tokens

    /** Ends the session at the issuer as far as it can; never throws. */
    suspend fun signOut(config: AuthConfig, refreshToken: String)
}

/**
 * The accounts on each Myself Manager Server, kept encrypted on the phone (the Android keystore, the
 * iPhone keychain). They are the server's, not a module's: every module on the same server uses
 * the one sign-in. A token about to run out is renewed before it is given ([token]).
 */
class ServerAccounts(
    private val prefs: Prefs,
    private val provider: SignInProvider,
    private val http: (address: String) -> HttpClient = ServerHttp::client,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** Who is (or was) signed in on [server]; null when no one ever was. */
    fun account(server: String): ServerAccount? =
        prefs.getString(KEY + server, null)?.let { runCatching { json.decodeFromString(ServerAccount.serializer(), it) }.getOrNull() }

    /**
     * Signs in on [server] in the system browser and keeps the account: the server tells where
     * its sign-in is ([ServerClient.authConfig]) and who that is ([ServerClient.me]).
     */
    suspend fun signIn(server: String, create: Boolean = false): ServerAccount {
        val open = ServerClient(server, http(server)) { throw SignInNeeded() }
        val config = open.authConfig()
        val tokens = provider.signIn(config, create)
        val me = ServerClient(server, http(server)) { tokens.access }.me()
        val account = ServerAccount(
            server = server,
            userId = me.id,
            username = me.username,
            name = me.name,
            issuer = config.issuer,
            clientId = config.clientId,
            scopes = config.scopes,
        ).withTokens(tokens)
        save(account)
        return account
    }

    /**
     * An access token for [server] that works for a while yet, renewed with the refresh token when
     * it is about to run out or when [renew] (the server just refused the last one). Throws
     * [SignInNeeded] when no one is signed in or the issuer no longer takes the refresh token (the
     * account then says so), [ServerUnreachable] when the issuer doesn't answer.
     */
    suspend fun token(server: String, renew: Boolean = false): String = lock.withLock {
        val account = account(server) ?: throw SignInNeeded("Sign in to the server first.")
        val access = account.accessToken
        if (!renew && access != null && account.accessUntil - now() > MARGIN_MS) return@withLock access
        val refresh = account.refreshToken ?: throw SignInNeeded()
        val tokens = try {
            provider.refresh(account.authConfig, refresh)
        } catch (e: SignInNeeded) {
            save(account.copy(refreshToken = null, accessToken = null, accessUntil = 0))
            throw e
        }
        val renewed = account.withTokens(tokens)
        save(renewed)
        tokens.access
    }

    /** Signs out of [server]: the session ends at the issuer (when it answers) and the account goes. */
    suspend fun signOut(server: String) {
        val account = account(server) ?: return
        account.refreshToken?.let { provider.signOut(account.authConfig, it) }
        prefs.edit().remove(KEY + server).commit()
        _changes.update { it + 1 }
    }

    /** Deletes the account on [server], with what only it had there. What is on the phone stays. Nothing changes when it throws. */
    suspend fun deleteAccount(server: String) {
        ServerClient(server, http(server)) { renew -> token(server, renew) }.deleteAccount()
        signOut(server)
    }

    private fun ServerAccount.withTokens(tokens: Tokens) = copy(
        accessToken = tokens.access,
        refreshToken = tokens.refresh ?: refreshToken,
        idToken = tokens.idToken ?: idToken,
        accessUntil = now() + (tokens.expiresIn ?: DEFAULT_LIFE_S) * 1000L,
    )

    private fun save(account: ServerAccount) {
        prefs.edit().putString(KEY + account.server, json.encodeToString(ServerAccount.serializer(), account)).commit()
        _changes.update { it + 1 }
    }

    companion object {
        const val FILE = "server_accounts"
        private const val KEY = "account_"

        /** A token with less than this left is renewed before it is used. */
        private const val MARGIN_MS = 30_000L

        /** When the issuer doesn't say how long a token lasts. */
        private const val DEFAULT_LIFE_S = 60

        private val json = Json { ignoreUnknownKeys = true }
        private val lock = Mutex()
        private val _changes = MutableStateFlow(0)

        /** Ticks whenever an account signs in, out, or runs out: what the settings show follows. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

/** The phone's accounts on the Myself Manager Servers, signed in through the system browser. */
fun PlatformContext.serverAccounts(): ServerAccounts = ServerWiring.accounts(this)

/**
 * What the app's server parts are made of: the HTTP clients and the accounts. The app uses these;
 * a test puts in a fake server and accounts in memory (the phone's keystore isn't there).
 */
object ServerWiring {
    private val appHttp: (String) -> HttpClient = ServerHttp::client
    private val appAccounts: (PlatformContext) -> ServerAccounts = { context ->
        ServerAccounts(context.securePreferences(ServerAccounts.FILE), OidcSignIn, http = { address -> http(address) })
    }

    var http: (address: String) -> HttpClient = appHttp
    var accounts: (PlatformContext) -> ServerAccounts = appAccounts

    /** A save syncs a moment later by itself ([ServerSyncs.saved]); a test that syncs when it says turns it off. */
    var syncAfterSaves: Boolean = true

    /** Back to the app's own. */
    fun reset() {
        http = appHttp
        accounts = appAccounts
        syncAfterSaves = true
    }
}
