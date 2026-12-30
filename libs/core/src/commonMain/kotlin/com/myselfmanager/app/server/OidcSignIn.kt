package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.AUTH_REDIRECT
import com.myselfmanager.app.sharelink.AuthConfig
import io.ktor.client.HttpClient
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.publicvalue.multiplatform.oidc.DefaultOpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectClientConfig
import org.publicvalue.multiplatform.oidc.OpenIdConnectException
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.types.CodeChallengeMethod
import org.publicvalue.multiplatform.oidc.types.remote.AccessTokenResponse
import kotlin.coroutines.cancellation.CancellationException

/**
 * The sign-in with the server's OIDC provider (Keycloak): the system browser (a Custom Tab on
 * Android, an authentication session on the iPhone) with PKCE, back to the app at
 * [AUTH_REDIRECT]. Each sign-in asks for the password (`prompt=login`), so it is always clear
 * who signs in; the provider's page also lets someone create an account.
 */
object OidcSignIn : SignInProvider {
    private val lock = Mutex()
    private val clients = mutableMapOf<String, OpenIdConnectClient>()

    /** The client for an issuer; a test gives its own. */
    internal var http: (issuer: String) -> HttpClient = ServerHttp::signInClient

    override suspend fun signIn(config: AuthConfig, create: Boolean): Tokens = oidc {
        val client = client(config)
        // The browser is opened from the app's screen, on its thread.
        withContext(Dispatchers.Main) {
            val flow = authFlowFactory().createAuthFlow(client)
            flow.getAccessToken(configureAuthUrl = { parameters.append("prompt", if (create) "create" else "login") }).toTokens()
        }
    }

    override suspend fun refresh(config: AuthConfig, refreshToken: String): Tokens = oidc {
        client(config).refreshToken(refreshToken).toTokens()
    }

    override suspend fun signOut(config: AuthConfig, refreshToken: String) {
        try {
            // Revoking the offline token ends its session at the provider.
            client(config).revokeToken(refreshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Out of reach: the token is forgotten on the phone all the same.
        }
    }

    /** One client for each provider, which reads where its endpoints are once. */
    private suspend fun client(config: AuthConfig): OpenIdConnectClient = lock.withLock {
        val key = "${config.issuer}|${config.clientId}"
        clients[key]?.let { return@withLock it }
        // The server says where its sign-in is, and the sign-in where the browser opens it and the tokens
        // go: all held to HTTPS, as the server is. The client refuses anything else too, but can't say why.
        requireSecure(config.issuer)
        val settings = OpenIdConnectClientConfig(discoveryUri = config.issuer.trimEnd('/') + "/.well-known/openid-configuration").apply {
            clientId = config.clientId
            scope = config.scopes.joinToString(" ")
            redirectUri = AUTH_REDIRECT
            codeChallengeMethod = CodeChallengeMethod.S256
        }
        val client = DefaultOpenIdConnectClient(http(config.issuer), settings)
        client.discover()
        client.config.endpoints?.run { listOfNotNull(authorizationEndpoint, tokenEndpoint).forEach(::requireSecure) }
        clients[key] = client
        client
    }

    private fun requireSecure(address: String) {
        if (!isSecure(Url(address))) throw ServerUnreachable("The server's sign-in must be on HTTPS, and it is at $address.")
    }

    /** The provider's failures as the server's: closed, signed out, out of reach. */
    private suspend fun <T> oidc(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: OpenIdConnectException.AuthenticationCancelled) {
        throw SignInCancelled()
    } catch (e: OpenIdConnectException.UnsuccessfulTokenRequest) {
        // invalid_grant: the refresh token ran out, or the session was ended elsewhere.
        if (e.statusCode == HttpStatusCode.BadRequest || e.statusCode == HttpStatusCode.Unauthorized) throw SignInNeeded()
        throw ServerUnreachable("The sign-in failed: ${e.errorResponse?.error_description ?: e.statusCode.description}.", e)
    } catch (e: OpenIdConnectException.AuthenticationFailure) {
        throw SignInNeeded("The sign-in didn't finish: ${e.message}")
    } catch (e: OpenIdConnectException) {
        throw ServerUnreachable("The sign-in can't be reached. Check the connection, then try again.", e)
    } catch (e: ServerException) {
        throw e
    } catch (e: Exception) {
        throw ServerUnreachable("The sign-in can't be reached. Check the connection, then try again.", e)
    }

    private fun AccessTokenResponse.toTokens() = Tokens(access_token, refresh_token, id_token, expires_in)
}

/**
 * The platform's browser sign-in. Android: the one the activity registered at its start
 * ([com.myselfmanager.app.server.registerServerSignIn]); iOS: an authentication session.
 */
internal expect fun authFlowFactory(): CodeAuthFlowFactory
