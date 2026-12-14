package com.myself.app.server

import com.myself.app.sharelink.AUTH_REDIRECT
import com.myself.app.sharelink.AuthConfig
import io.ktor.http.HttpStatusCode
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

    override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean): Tokens = oidc {
        val client = client(config, trustSelfSigned)
        // The browser is opened from the app's screen, on its thread.
        withContext(Dispatchers.Main) {
            val flow = authFlowFactory().createAuthFlow(client)
            flow.getAccessToken(configureAuthUrl = { parameters.append("prompt", "login") }).toTokens()
        }
    }

    override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean): Tokens = oidc {
        client(config, trustSelfSigned).refreshToken(refreshToken).toTokens()
    }

    override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {
        try {
            // Revoking the offline token ends its session at the provider.
            client(config, trustSelfSigned).revokeToken(refreshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Out of reach: the token is forgotten on the phone all the same.
        }
    }

    /** One client for each provider, which reads where its endpoints are once. */
    private suspend fun client(config: AuthConfig, trustSelfSigned: Boolean): OpenIdConnectClient = lock.withLock {
        val key = "${config.issuer}|${config.clientId}|$trustSelfSigned"
        clients[key]?.let { return@withLock it }
        val settings = OpenIdConnectClientConfig(discoveryUri = config.issuer.trimEnd('/') + "/.well-known/openid-configuration").apply {
            clientId = config.clientId
            scope = config.scopes.joinToString(" ")
            redirectUri = AUTH_REDIRECT
            codeChallengeMethod = CodeChallengeMethod.S256
        }
        val client = DefaultOpenIdConnectClient(ServerHttp.signInClient(config.issuer, trustSelfSigned), settings)
        client.discover()
        clients[key] = client
        client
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
        throw ServerUnreachable("The sign-in can't be reached. Check the VPN, then try again.", e)
    } catch (e: ServerException) {
        throw e
    } catch (e: Exception) {
        throw ServerUnreachable("The sign-in can't be reached. Check the VPN, then try again.", e)
    }

    private fun AccessTokenResponse.toTokens() = Tokens(access_token, refresh_token, id_token, expires_in)
}

/**
 * The platform's browser sign-in. Android: the one the activity registered at its start
 * ([com.myself.app.server.registerServerSignIn]); iOS: an authentication session.
 */
internal expect fun authFlowFactory(): CodeAuthFlowFactory
