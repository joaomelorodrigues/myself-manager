package com.myselfmanager.app.web

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The cache of pictures from the web: what it asks the sites for, and when. */
class WebImagesTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    private val asked = mutableListOf<String>()

    /** A site that is always busy. */
    private val busy = HttpClient(
        MockEngine { request ->
            asked += request.url.toString()
            respond("<html>Busy</html>", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "text/html"))
        },
    ) { expectSuccess = false }

    @Test
    fun aPictureThatFailedWaitsTwoMinutesBeforeTryingAgain() = runTest {
        val root = useFakeFileSystem()
        var clock = 1_000_000L
        val images = WebImageCache(root / "list-covers", busy, maxSide = 600, memorySize = 48, now = { clock })
        val url = "https://covers.test/dune.jpg"
        assertNull(images.load(url))
        assertNull(images.load(url))
        assertEquals(1, asked.size)
        clock += 119_000
        assertNull(images.load(url))
        assertEquals(1, asked.size)
        clock += 2_000
        assertNull(images.load(url))
        assertEquals(2, asked.size)
    }

    @Test
    fun theOtherAddressIsTriedWhenThePictureFails() = runTest {
        val root = useFakeFileSystem()
        val images = WebImageCache(root / "list-covers", busy, maxSide = 600, memorySize = 48)
        assertNull(images.load("https://covers.test/dune.jpg", alt = "https://other.test/dune.jpg"))
        assertEquals(listOf("https://covers.test/dune.jpg", "https://other.test/dune.jpg"), asked)
    }
}
