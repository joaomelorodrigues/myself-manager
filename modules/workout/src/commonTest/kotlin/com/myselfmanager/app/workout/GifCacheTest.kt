package com.myselfmanager.app.workout

import com.myselfmanager.app.platform.exists
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.readBytes
import com.myselfmanager.app.platform.writeBytes
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GifCacheTest {
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(64) { it.toByte() }
    private val bundled = setOf("0043-qXTaZnJ.gif")
    private val requests = mutableListOf<String>()
    private val lock = SynchronizedObject()

    private fun calls(): Int = synchronized(lock) { requests.size }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    private fun cache(root: Path, answer: suspend (String) -> Pair<HttpStatusCode, ByteArray>?): GifCache {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            synchronized(lock) { requests += url }
            val (status, body) = answer(url) ?: throw IOException("No network")
            respond(body, status)
        }
        return GifCache(
            root = root,
            client = HttpClient(engine) { expectSuccess = false },
            baseUrl = "https://example.com/videos/",
            isBundled = { it in bundled },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    @Test
    fun aBundledGifPlaysFromTheAppWithoutDownloading() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { HttpStatusCode.OK to gif }
        assertEquals(GifSource.Bundled("files/gifs/0043-qXTaZnJ.gif"), cache.source("0043-qXTaZnJ.gif"))
        assertTrue(cache.isOnPhone("0043-qXTaZnJ.gif"))
        assertEquals(0, calls())
    }

    @Test
    fun anotherGifIsDownloadedOnceAndReused() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { HttpStatusCode.OK to gif }
        assertEquals(GifSource.Missing, cache.source("0001-2gPfomN.gif"))
        assertEquals(GifState.Idle, cache.currentState("0001-2gPfomN.gif"))
        val state = cache.fetch("0001-2gPfomN.gif")
        val path = root / "exercise-gifs" / "0001-2gPfomN.gif"
        assertEquals(GifState.Ready(path), state)
        assertEquals(listOf("https://example.com/videos/0001-2gPfomN.gif"), requests)
        assertTrue(gif.contentEquals(path.readBytes()))
        assertEquals(GifSource.Cached(path), cache.source("0001-2gPfomN.gif"))
        assertEquals(GifState.Ready(path), cache.currentState("0001-2gPfomN.gif"))
        // Again, and from a new cache after a restart: no second download.
        cache.fetch("0001-2gPfomN.gif")
        val restarted = cache(root) { error("no network needed") }
        assertEquals(GifState.Ready(path), restarted.fetch("0001-2gPfomN.gif"))
        assertEquals(1, calls())
    }

    @Test
    fun twoScreensAskingAtOnceShareOneDownload() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) {
            delay(50)
            HttpStatusCode.OK to gif
        }
        val results = List(4) { async { cache.fetch("0002-Hy9D21L.gif") } }.awaitAll()
        results.forEach { assertIs<GifState.Ready>(it) }
        assertEquals(1, calls())
    }

    @Test
    fun offlineLeavesNothingBehindAndSaysSo() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { null }
        assertEquals(GifState.Failed(offline = true), cache.fetch("0003-1ZFqTDN.gif"))
        assertFalse((root / "exercise-gifs" / "0003-1ZFqTDN.gif").exists())
        assertEquals(GifSource.Missing, cache.source("0003-1ZFqTDN.gif"))
        assertEquals(GifState.Failed(offline = true), cache.currentState("0003-1ZFqTDN.gif"))
        assertEquals("No connection: the animation appears once you're online.", GIF_OFFLINE_TEXT)
    }

    @Test
    fun aMissingFileOrAPageThatIsNotAGifIsRefused() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { url ->
            if (url.endsWith("0004-zzzzzzz.gif")) HttpStatusCode.NotFound to "Not found".encodeToByteArray()
            else HttpStatusCode.OK to "<html>rate limited</html>".encodeToByteArray()
        }
        assertEquals(GifState.Failed(offline = false), cache.fetch("0004-zzzzzzz.gif"))
        assertEquals(GifState.Failed(offline = false), cache.fetch("0005-yyyyyyy.gif"))
        assertFalse((root / "exercise-gifs" / "0005-yyyyyyy.gif").exists())
    }

    @Test
    fun aNameOutsideTheCacheFolderIsNeverFetched() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { HttpStatusCode.OK to gif }
        assertEquals(GifState.Failed(offline = false), cache.fetch("../workout-active.gif"))
        assertEquals(GifSource.Missing, cache.source("../../x.gif"))
        assertEquals(0, calls())
    }

    @Test
    fun aPlanIsReadyWhenEveryGifIsOnThePhone() = runTest {
        val root = useFakeFileSystem()
        (root / "exercise-gifs").mkdirs()
        (root / "exercise-gifs" / "0006-aaaaaaa.gif").writeBytes(gif)
        val cache = cache(root) { HttpStatusCode.OK to gif }
        val files = listOf("0043-qXTaZnJ.gif", "0006-aaaaaaa.gif", "0007-bbbbbbb.gif", "0007-bbbbbbb.gif", "")
        assertEquals(GifPrefetch(total = 3, ready = 2), cache.readiness(files))
        val done = cache.prefetch("my-x", files)
        assertEquals(GifPrefetch(total = 3, ready = 3), done)
        assertTrue(done.complete)
        assertFalse(done.running)
        assertEquals(done, cache.plans.value["my-x"])
        // Only the missing one was downloaded.
        assertEquals(listOf("https://example.com/videos/0007-bbbbbbb.gif"), requests)
    }

    @Test
    fun offlinePrefetchCountsWhatIsMissing() = runTest {
        val root = useFakeFileSystem()
        val cache = cache(root) { null }
        val done = cache.prefetch("my-y", listOf("0043-qXTaZnJ.gif", "0008-ccccccc.gif", "0009-ddddddd.gif"))
        assertEquals(GifPrefetch(total = 3, ready = 1, failed = 2), done)
        assertFalse(done.complete)
        assertFalse(done.running)
    }
}
