package com.myselfmanager.app.web

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PublicWebTest {
    @Test
    fun onlyPublicHosts() {
        listOf("bbcgoodfood.com", "x.pt", "8.8.8.8", "172.32.0.1", "100.128.0.1", "bücher.de", "café.pt", "163.com", "example.xn--p1ai", "пример.рф", "例え.みんな", "उदाहरण.भारत", "[2606:4700::1111]").forEach { assertTrue(isPublicHost(it), it) }
        listOf(
            "localhost", "localhost.", "nas", "nas.local", "router.lan", "127.0.0.1", "127.1", "2130706433", "0x7f.0.0.1", "0177.0.0.1", "0.0.0.0",
            "10.0.0.1", "172.16.0.1", "192.168.0.1", "169.254.169.254", "100.64.0.1", "[::1]", "[fd00::1]", "[fe80::1]", "[::ffff:127.0.0.1]", "",
            "127.0.0.%31", "127.0.0.１", "127.0.0。1", "127.0.0.①", "x.localhos%74", "x.y。localhost", "x.ｌocalhost", "１27.0.0.1", "127.0.0.١", "x.ᴸocalhost", "x.",
        ).forEach { assertFalse(isPublicHost(it), it) }
    }

    @Test
    fun aRedirectToThePrivateNetworkIsNotFollowed() = runTest {
        val asked = mutableListOf<String>()
        val client = HttpClient(MockEngine { request ->
            asked += request.url.host
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://192.168.0.1/"))
        }) { install(PublicWebOnly) }
        assertFailsWith<NotPublic> { client.get("https://recipes.test/pie") }
        assertEquals(listOf("recipes.test"), asked)
    }
}
