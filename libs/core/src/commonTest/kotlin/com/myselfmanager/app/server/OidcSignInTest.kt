package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.AuthConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

class OidcSignInTest {
    @Test
    fun aSignInWithoutHttpsNeverGetsTheToken() = runTest {
        val config = AuthConfig("http://auth.example.com/realms/myself-manager", "myself-manager-app", listOf("openid"))
        val refused = assertFailsWith<ServerUnreachable> { OidcSignIn.refresh(config, "secret") }
        assertEquals("The server's sign-in must be on HTTPS, and it is at http://auth.example.com/realms/myself-manager.", refused.message)
    }

    @Test
    fun aServersClientNeverSendsAnythingWithoutHttps() = runTest {
        val asked = mutableListOf<String>()
        fun client(host: String) = HttpClient(MockEngine { asked += it.url.toString(); respond("") }) { with(ServerHttp) { configureServer(host) } }
        // As when the sign-in's own discovery names an address without it.
        assertFailsWith<IOException> { client("auth.example.com").post("http://auth.example.com/token") }
        assertEquals(emptyList(), asked)
        client("auth.example.com").post("https://auth.example.com/token")
        client("localhost").post("http://localhost:4011/token")
        assertEquals(2, asked.size)
    }

    @Test
    fun aSignInThatNamesAnAddressWithoutHttpsIsToldPlainly() = runTest {
        fun discovery(browser: String, tokens: String) = """{"authorization_endpoint":"$browser://auth.test/a","token_endpoint":"$tokens://auth.test/t"}"""
        listOf("http" to "https", "https" to "http").forEach { (browser, tokens) ->
            val asked = mutableListOf<String>()
            OidcSignIn.http = {
                HttpClient(MockEngine { asked += it.method.value; respond(discovery(browser, tokens), headers = headersOf(HttpHeaders.ContentType, "application/json")) }) {
                    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                }
            }
            try {
                val refused = assertFailsWith<ServerUnreachable> { OidcSignIn.refresh(AuthConfig("https://auth.test/$browser", "myself-manager-app", listOf("openid")), "secret") }
                assertTrue(refused.message!!.startsWith("The server's sign-in must be on HTTPS"), refused.message)
                assertEquals(listOf("GET"), asked)
            } finally {
                OidcSignIn.http = ServerHttp::signInClient
            }
        }
    }
}
