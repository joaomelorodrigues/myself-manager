package com.myselfmanager.server

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** The sign-in accounts at the identity provider, as far as the server touches them: a person deleting their own. */
fun interface Accounts {
    /** Deletes the account of [userId] (the tokens' subject). One that is gone already is fine. */
    fun delete(userId: String)
}

/** What the server signs in to Keycloak with to delete accounts: its own client, and where the realm's admin API is. */
data class KeycloakConfig(val realmUrl: String, val clientId: String, val secret: String) {
    override fun toString() = "KeycloakConfig(realmUrl=$realmUrl, clientId=$clientId)"
}

/** Keycloak's admin API, as the realm's client `myself-manager-api`, which may only manage users. */
class KeycloakAccounts(private val config: KeycloakConfig) : Accounts {
    private val http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    override fun delete(userId: String) {
        val answer = send(
            HttpRequest.newBuilder(URI("${config.realmUrl.replace("/realms/", "/admin/realms/")}/users/${enc(userId)}"))
                .header("Authorization", "Bearer ${token()}")
                .DELETE(),
        )
        if (answer.statusCode() !in listOf(204, 404)) refused("deleting an account", answer)
    }

    private fun token(): String {
        val answer = send(
            HttpRequest.newBuilder(URI("${config.realmUrl}/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        "grant_type=client_credentials&client_id=${enc(config.clientId)}&client_secret=${enc(config.secret)}",
                    ),
                ),
        )
        if (answer.statusCode() != 200) refused("signing in", answer)
        return wire.parseToJsonElement(answer.body()).jsonObject.getValue("access_token").jsonPrimitive.content
    }

    private fun send(request: HttpRequest.Builder): HttpResponse<String> =
        http.send(request.timeout(TIMEOUT).build(), HttpResponse.BodyHandlers.ofString())

    private fun refused(what: String, answer: HttpResponse<String>): Nothing = error("Keycloak refused $what: ${answer.statusCode()}")

    private fun enc(text: String) = URLEncoder.encode(text, Charsets.UTF_8)

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(15)
    }
}

/** For a server that wasn't given a way to delete accounts ([Config.keycloak]). */
val noAccounts = Accounts {
    throw ApiException(HttpStatusCode.NotImplemented, "no_accounts", "This server can't delete accounts. Ask whoever runs it.")
}
