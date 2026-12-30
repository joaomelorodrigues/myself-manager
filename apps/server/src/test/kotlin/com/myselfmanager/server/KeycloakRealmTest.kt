package com.myselfmanager.server

import com.myselfmanager.app.sharelink.Me
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.MountableFile
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The realm in `keycloak/myself-manager-realm.json`, in a real Keycloak: the app's client signs in the way
 * the app does (authorization code with PKCE, back to myselfmanager://auth/callback), and the server takes
 * the token it gets.
 */
class KeycloakRealmTest {
    @Test
    fun theAppsSignInGivesATokenTheServerTakes() {
        val keycloak = GenericContainer("quay.io/keycloak/keycloak:26.8.2")
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of("keycloak/myself-manager-realm.json")), "/opt/keycloak/data/import/myself-manager-realm.json")
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
            .withEnv("SITE_URL", "https://example.com")
            .withEnv("KEYCLOAK_API_SECRET", "a-secret-for-the-test")
            .withCommand("start-dev", "--import-realm")
            .withExposedPorts(8080)
            .waitingFor(Wait.forHttp("/realms/myself-manager").forPort(8080).withStartupTimeout(java.time.Duration.ofMinutes(4)))
        keycloak.use {
            it.start()
            // Java's cookie store refuses cookies for a host without a dot ("localhost").
            val host = if (it.host == "localhost") "127.0.0.1" else it.host
            val base = "http://$host:${it.getMappedPort(8080)}"
            val issuer = "$base/realms/myself-manager"
            addUser(base, "joao", "Joao Rodrigues", "a-good-password")
            val token = signIn(issuer, "joao", "a-good-password")

            TestServer.reset()
            val config = TestServer.config().copy(oidcIssuer = issuer, oidcJwksUrl = "$issuer/protocol/openid-connect/certs")
            val services = Services(config, Store(TestServer.db), FolderMediaStore(Files.createTempDirectory("media")), EventHub(), issuerKeys(config), KeycloakAccounts(KeycloakConfig(issuer, "myself-manager-api", "a-secret-for-the-test")))
            testApplication {
                application { myselfManagerServer(services) }
                val client = createClient { install(ContentNegotiation) { json(wire) } }
                val me = client.get("/me") { bearerAuth(token) }.body<Me>()
                assertEquals("joao", me.username)
                assertEquals("Joao Rodrigues", me.name)

                assertEquals(HttpStatusCode.NoContent, client.delete("/me") { bearerAuth(token) }.status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/me") { bearerAuth(token) }.status)
                val again = runCatching { signIn(issuer, "joao", "a-good-password") }
                assertTrue(again.isFailure, "The account is gone from Keycloak too")
            }
        }
    }

    private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()

    /** The browser's cookies, by name: Java's cookie store loses Keycloak's on a local address. */
    private val cookies = LinkedHashMap<String, String>()

    private fun HttpRequest.Builder.withCookies(): HttpRequest.Builder =
        if (cookies.isEmpty()) this else header("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })

    private fun <T> HttpResponse<T>.keepCookies(): HttpResponse<T> = also { response ->
        response.headers().allValues("Set-Cookie").forEach { line ->
            val pair = line.substringBefore(';')
            val value = pair.substringAfter('=', "")
            if (value.isEmpty() || line.contains("Max-Age=0")) cookies.remove(pair.substringBefore('=')) else cookies[pair.substringBefore('=')] = value
        }
    }

    private fun addUser(base: String, username: String, name: String, password: String) {
        val admin = form("$base/realms/master/protocol/openid-connect/token", "grant_type" to "password", "client_id" to "admin-cli", "username" to "admin", "password" to "admin")
        val adminToken = Json.parseToJsonElement(admin.body()).let { (it as JsonObject)["access_token"]!!.jsonPrimitive.content }
        val (first, last) = name.split(' ', limit = 2)
        val user = """{"username":"$username","enabled":true,"firstName":"$first","lastName":"$last","email":"$username@example.invalid","emailVerified":true,
            "credentials":[{"type":"password","value":"$password","temporary":false}]}"""
        val response = http.send(
            HttpRequest.newBuilder(URI("$base/admin/realms/myself-manager/users"))
                .header("Authorization", "Bearer $adminToken")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(user)).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(201, response.statusCode(), response.body())
    }

    /** The browser's part of the app's sign-in: the login form, then the code for a token. */
    private fun signIn(issuer: String, username: String, password: String): String {
        val verifier = ByteArray(32).also(SecureRandom()::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val authorize = "$issuer/protocol/openid-connect/auth?client_id=myself-manager-app&response_type=code&scope=openid%20profile%20offline_access" +
            "&redirect_uri=${enc("myselfmanager://auth/callback")}&code_challenge=$challenge&code_challenge_method=S256&state=s"
        val page = http.send(HttpRequest.newBuilder(URI(authorize)).GET().build(), HttpResponse.BodyHandlers.ofString()).keepCookies()
        val action = Regex("""action="([^"]+)"""").find(page.body())!!.groupValues[1].replace("&amp;", "&")
        val login = form(action, "username" to username, "password" to password)
        // The first time, what the server keeps is said and accepted.
        val terms = login.headers().firstValue("Location").orElse(null)?.takeIf { "required-action" in it }
            ?.let { http.send(HttpRequest.newBuilder(URI(it)).withCookies().GET().build(), HttpResponse.BodyHandlers.ofString()).keepCookies() }
        val back = if (terms == null) login else {
            assertTrue("https://example.com/privacy.html" in terms.body(), terms.body())
            form(Regex("""action="([^"]+)"""").find(terms.body())!!.groupValues[1].replace("&amp;", "&"), "accept" to "")
        }
        val location = back.headers().firstValue("Location").orElse(null)
            ?: error("No way back after signing in (${back.statusCode()})")
        assertTrue(location.startsWith("myselfmanager://auth/callback?"), location)
        val code = location.substringAfter('?').split('&').map { it.split('=', limit = 2) }.first { it[0] == "code" }[1].let { URLDecoder.decode(it, Charsets.UTF_8) }
        val token = form(
            "$issuer/protocol/openid-connect/token",
            "grant_type" to "authorization_code",
            "client_id" to "myself-manager-app",
            "code" to code,
            "redirect_uri" to "myselfmanager://auth/callback",
            "code_verifier" to verifier,
        )
        assertEquals(200, token.statusCode(), token.body())
        val body = Json.parseToJsonElement(token.body()) as JsonObject
        assertTrue("offline_access" in body["scope"]!!.jsonPrimitive.content)
        return body["access_token"]!!.jsonPrimitive.content
    }

    private fun form(url: String, vararg fields: Pair<String, String>): HttpResponse<String> = http.send(
        HttpRequest.newBuilder(URI(url))
            .withCookies()
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(fields.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }))
            .build(),
        HttpResponse.BodyHandlers.ofString(),
    ).keepCookies()

    private fun enc(text: String) = URLEncoder.encode(text, Charsets.UTF_8)
}
