package com.myselfmanager.app.workout

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.length
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.plainHttpClient
import com.myselfmanager.app.platform.renameTo
import com.myselfmanager.app.platform.writeBytes
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Path

/*
 * Exercise animations on demand. About 180 GIFs ship with the app (files/gifs/); the other
 * exercises of the catalogue have only a 180×180 thumbnail. Their GIF is downloaded from the
 * dataset on GitHub the first time it is shown (or when a plan of yours that uses it is saved or
 * started) and kept under filesDir/exercise-gifs, so the workout works without internet after that.
 */

/** Where an exercise GIF plays from. */
sealed interface GifSource {
    /** Ships with the app: `files/gifs/<name>`. */
    data class Bundled(val resourcePath: String) : GifSource

    /** Downloaded before, on the phone. */
    data class Cached(val path: Path) : GifSource

    /** Not on the phone yet. */
    data object Missing : GifSource
}

/** What the screen shows for an animation that is not bundled. */
sealed interface GifState {
    data object Idle : GifState
    data object Loading : GifState
    data class Ready(val path: Path) : GifState

    /** [offline]: no connection (or it timed out). Otherwise the server did not have the file. */
    data class Failed(val offline: Boolean) : GifState
}

/** Downloads for a plan: [ready] of [total] GIFs are on the phone, [failed] could not be fetched this time. */
data class GifPrefetch(val total: Int, val ready: Int, val failed: Int = 0) {
    val running: Boolean get() = ready + failed < total
    val complete: Boolean get() = total > 0 && ready >= total
}

const val GIF_OFFLINE_TEXT = "No connection: the animation appears once you're online."
const val GIF_UNAVAILABLE_TEXT = "This animation isn't available."

private val SAFE_GIF_NAME = Regex("^[0-9A-Za-z_-]+\\.gif$")

class GifCache(
    root: Path,
    private val client: HttpClient,
    private val baseUrl: String = DATASET_MEDIA_BASE,
    private val isBundled: (String) -> Boolean = ::hasGifAsset,
    /** Runs downloads that must finish even after the screen that asked has gone. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    val dir: Path = root / GIF_CACHE_FOLDER
    private val lock = SynchronizedObject()
    private val inflight = HashMap<String, Deferred<GifState>>()
    private val states = MutableStateFlow<Map<String, GifState>>(emptyMap())
    private val _plans = MutableStateFlow<Map<String, GifPrefetch>>(emptyMap())

    /** Prefetch progress per plan id, for the "ready to train offline" line. */
    val plans: StateFlow<Map<String, GifPrefetch>> = _plans.asStateFlow()

    /** The downloaded file for [fileName], if it is on the phone. */
    fun cachedFile(fileName: String): Path? {
        if (!SAFE_GIF_NAME.matches(fileName)) return null
        val file = dir / fileName
        return file.takeIf { it.isFile && it.length() > 0 }
    }

    /** Bundled first, then a downloaded copy. */
    fun source(fileName: String): GifSource = when {
        isBundled(fileName) -> GifSource.Bundled(gifResourcePath(fileName))
        else -> cachedFile(fileName)?.let { GifSource.Cached(it) } ?: GifSource.Missing
    }

    fun isOnPhone(fileName: String): Boolean = source(fileName) !is GifSource.Missing

    /** The state right now, without waiting: Ready when the file is already on the phone. */
    fun currentState(fileName: String): GifState =
        states.value[fileName]?.takeIf { it !is GifState.Idle }
            ?: cachedFile(fileName)?.let { GifState.Ready(it) }
            ?: GifState.Idle

    fun state(fileName: String): Flow<GifState> =
        states.map { it[fileName] ?: cachedFile(fileName)?.let { path -> GifState.Ready(path) } ?: GifState.Idle }.distinctUntilChanged()

    /**
     * Downloads [fileName] unless it is already on the phone, and returns the outcome. Two callers
     * asking for the same file share one download; the download finishes even if the caller leaves.
     */
    suspend fun fetch(fileName: String): GifState {
        cachedFile(fileName)?.let { path ->
            setState(fileName, GifState.Ready(path))
            return GifState.Ready(path)
        }
        if (!SAFE_GIF_NAME.matches(fileName)) return GifState.Failed(offline = false).also { setState(fileName, it) }
        val job = synchronized(lock) {
            inflight[fileName] ?: scope.async { download(fileName) }.also { inflight[fileName] = it }
        }
        return try {
            job.await()
        } finally {
            synchronized(lock) { if (inflight[fileName] === job && job.isCompleted) inflight.remove(fileName) }
        }
    }

    private suspend fun download(fileName: String): GifState {
        setState(fileName, GifState.Loading)
        val outcome = try {
            val response = client.get(baseUrl + fileName)
            val bytes = response.bodyAsBytes()
            if (response.status.value != 200 || !looksLikeGif(bytes)) {
                GifState.Failed(offline = false)
            } else {
                dir.mkdirs()
                val target = dir / fileName
                val tmp = dir / "$fileName.part"
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) {
                    target.writeBytes(bytes)
                    tmp.delete()
                }
                GifState.Ready(target)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            setState(fileName, GifState.Idle)
            throw e
        } catch (_: Throwable) {
            GifState.Failed(offline = true)
        }
        setState(fileName, outcome)
        synchronized(lock) { inflight.remove(fileName) }
        return outcome
    }

    /**
     * Makes sure every GIF of a plan is on the phone, a few at a time, reporting progress under
     * [planId] in [plans]. Bundled and already downloaded GIFs count as ready straight away.
     */
    suspend fun prefetch(planId: String, files: List<String>): GifPrefetch {
        val names = files.filter { it.isNotBlank() }.distinct()
        val missing = names.filter { !isOnPhone(it) }
        var progress = GifPrefetch(total = names.size, ready = names.size - missing.size)
        _plans.update { it + (planId to progress) }
        if (missing.isEmpty()) return progress
        val gate = Semaphore(3)
        val progressLock = SynchronizedObject()
        coroutineScopeAll(missing) { name ->
            val outcome = gate.withPermit { fetch(name) }
            val next = synchronized(progressLock) {
                progress = if (outcome is GifState.Ready) progress.copy(ready = progress.ready + 1) else progress.copy(failed = progress.failed + 1)
                progress
            }
            _plans.update { it + (planId to next) }
        }
        return progress
    }

    /** Starts [prefetch] in [scope], so it carries on while you use the rest of the app. */
    fun prefetchInBackground(planId: String, files: List<String>) {
        val running = _plans.value[planId]?.running == true
        if (running) return
        scope.launch { prefetch(planId, files) }
    }

    /** What [prefetch] would report now, without downloading. */
    fun readiness(files: List<String>): GifPrefetch {
        val names = files.filter { it.isNotBlank() }.distinct()
        return GifPrefetch(total = names.size, ready = names.count { isOnPhone(it) })
    }

    private suspend fun coroutineScopeAll(names: List<String>, block: suspend (String) -> Unit) {
        kotlinx.coroutines.coroutineScope {
            names.map { name -> async { block(name) } }.awaitAll()
        }
    }

    private fun setState(fileName: String, state: GifState) {
        states.update { it + (fileName to state) }
    }

    companion object {
        const val GIF_CACHE_FOLDER = "exercise-gifs"

        /** A GIF starts with "GIF87a" or "GIF89a". */
        fun looksLikeGif(bytes: ByteArray): Boolean =
            bytes.size > 16 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
    }
}

/** The app's one [GifCache], for the phone's files folder. Tests can [install] their own. */
object ExerciseGifs {
    private val lock = SynchronizedObject()
    private var cache: GifCache? = null

    fun cache(context: PlatformContext): GifCache = synchronized(lock) {
        cache ?: GifCache(
            root = context.filesPath,
            client = plainHttpClient {
                expectSuccess = false
                install(HttpTimeout) {
                    connectTimeoutMillis = 10_000
                    socketTimeoutMillis = 20_000
                    requestTimeoutMillis = 60_000
                }
            },
        ).also { cache = it }
    }

    fun install(replacement: GifCache?) {
        synchronized(lock) { cache = replacement }
    }
}
