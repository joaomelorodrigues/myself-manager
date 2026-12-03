package com.myself.app.testing

import com.myself.app.backfill.EarliestScan
import com.myself.app.export.HealthDayDocument
import com.myself.app.export.HealthDayInputs
import com.myself.app.export.LisbonTime
import com.myself.app.export.OriginInput
import com.myself.app.export.StepsInput
import com.myself.app.export.buildHealthDay
import com.myself.app.health.HealthAccess
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthStoreStatus
import com.myself.app.nas.SynologyClient
import com.myself.app.platform.plusSeconds
import com.myself.app.settings.NasSettings
import com.myself.app.sync.NasProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Instant

const val FAKE_NAS_URL = "http://nas.test:5000"

/**
 * One Synology File Station folder behind Ktor's MockEngine: API info, login, folder
 * create, paged List (`offset`/`limit`, with `total`), Upload and logout. It keeps the
 * file names, so a test can start with days already on the NAS.
 */
class FakeNas(
    names: Collection<String> = emptyList(),
    private val folders: List<String> = emptyList(),
    var login: String = """{"success":true,"data":{"sid":"SID1","did":"DID-PHONE"}}""",
    /** When set, every List call answers with this body. */
    var listError: String? = null,
) {
    val files: MutableSet<String> = linkedSetOf<String>().apply { addAll(names) }
    val uploads = mutableListOf<String>()
    val logins = mutableListOf<String>()
    /** (offset, limit) of each List call. */
    val listings = mutableListOf<Pair<Int, Int>>()
    var logouts = 0
        private set

    fun client(): SynologyClient = SynologyClient(
        FAKE_NAS_URL,
        HttpClient(MockEngine { request -> handle(this, request) }),
    )

    private suspend fun handle(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData {
        val path = request.url.encodedPathAndQuery
        val body = request.body.toByteArray().decodeToString()
        return when {
            path.contains("query.cgi") -> scope.json(INFO)
            body.contains("method=login") -> {
                logins += body
                scope.json(login)
            }
            path.contains("SYNO.FileStation.CreateFolder") -> scope.json("""{"success":true}""")
            path.contains("SYNO.FileStation.List") -> list(scope, body)
            path.contains("method=upload") -> {
                val name = Regex("filename=\"([^\"]+)\"").find(body)!!.groupValues[1]
                files += name
                uploads += name
                scope.json("""{"success":true}""")
            }
            path.contains("method=logout") -> {
                logouts += 1
                scope.json("""{"success":true}""")
            }
            else -> scope.respond("", HttpStatusCode.NotFound)
        }
    }

    private fun list(scope: MockRequestHandleScope, body: String): HttpResponseData {
        val offset = Regex("(?:^|&)offset=(\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: 0
        val limit = Regex("(?:^|&)limit=(\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: 0
        listings += offset to limit
        listError?.let { return scope.json(it) }
        val entries = folders.map { """{"isdir":true,"name":"$it"}""" } +
            files.sorted().map { """{"isdir":false,"name":"$it"}""" }
        val page = entries.drop(offset).let { if (limit > 0) it.take(limit) else it }
        return scope.json(
            """{"success":true,"data":{"offset":$offset,"total":${entries.size},"files":[${page.joinToString(",")}]}}""",
        )
    }

    private fun MockRequestHandleScope.json(body: String): HttpResponseData =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private companion object {
        const val INFO =
            """{"success":true,"data":{"SYNO.API.Auth":{"maxVersion":7,"minVersion":1,"path":"entry.cgi"},""" +
                """"SYNO.FileStation.Upload":{"maxVersion":3,"minVersion":2,"path":"entry.cgi"},""" +
                """"SYNO.FileStation.List":{"maxVersion":2,"minVersion":1,"path":"entry.cgi"}}}"""
    }
}

/** A saved NAS profile in memory, like `SettingsRepository` without the encrypted file. */
class MemoryProfile(var settings: NasSettings = completeNasSettings()) : NasProfile {
    override fun get(): NasSettings = settings
    override fun updateSession(deviceId: String?, otpNeeded: Boolean) {
        settings = settings.copy(deviceId = deviceId?.takeIf { it.isNotBlank() }, otpNeeded = otpNeeded)
    }
}

fun completeNasSettings(): NasSettings = NasSettings(
    baseUrl = FAKE_NAS_URL,
    username = "alex",
    password = "s3cret",
    destinationFolder = NasSettings.DEFAULT_FOLDER,
    trustSelfSigned = true,
)

/** Health store that has steps on every day and remembers which days were read. */
class FakeHealth : HealthGateway {
    val reads = mutableListOf<LocalDate>()

    override val storeName: String = "Health Connect"
    override val recordTypeNames: List<String> = listOf("steps")
    override fun status(): HealthStoreStatus = HealthStoreStatus.AVAILABLE
    override fun historyFeatureAvailable(): Boolean = true
    override suspend fun access(): HealthAccess = HealthAccess(1, 1, dataGranted = true, backgroundGranted = true, historyGranted = true)
    override suspend fun findEarliest(floor: LocalDate): EarliestScan = EarliestScan()
    override suspend fun readTodaySteps(date: LocalDate): Long? = null
    override suspend fun readNightSleepHours(morning: LocalDate): Double? = null
    override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?): HealthDayDocument {
        reads += date
        return stepDay(date)
    }
}

/** A Lisbon day with one steps record. */
fun stepDay(date: LocalDate): HealthDayDocument {
    val origin = OriginInput(
        recordId = "r",
        sourcePackage = "com.sec.android.app.shealth",
        recordingMethod = "automatic",
        lastModified = Instant.parse("2020-01-01T00:00:00Z"),
    )
    val start = date.atStartOfDayIn(LisbonTime.zone)
    return buildHealthDay(
        date,
        Instant.parse("2026-11-12T10:00:00Z"),
        HealthDayInputs(steps = listOf(StepsInput(start, start.plusSeconds(60), 12, origin))),
    )
}
