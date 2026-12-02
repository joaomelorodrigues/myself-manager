package com.myself.app.nas

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SynologyClientTest {
    @Test
    fun loginUploadAndLogoutUseSidOverwriteAndCreateParents() = runTest {
        val seen = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            seen += "${request.method} $path\n$body"
            assertFalse(path.contains("passwd"))
            assertFalse(path.contains("password"))
            when {
                path.contains("query.cgi") -> json(
                    """
                    {"success":true,"data":{
                      "SYNO.API.Auth":{"maxVersion":7,"minVersion":1,"path":"entry.cgi"},
                      "SYNO.FileStation.Upload":{"maxVersion":3,"minVersion":2,"path":"entry.cgi"}
                    }}
                    """.trimIndent(),
                )
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID123"}}""")
                isCreate(path, body) -> json("""{"success":true,"data":{"folders":[{"path":"/MyHealth/Samsung Health"}]}}""")
                path.contains("method=upload") -> {
                    assertTrue(path.contains("version=3"))
                    assertFalse(path.contains("version=2"))
                    assertTrue(path.contains("api=SYNO.FileStation.Upload"))
                    assertTrue(path.contains("method=upload"))
                    assertTrue(path.contains("_sid=SID123"))
                    assertFalse(path.contains("path="))
                    assertFalse(body.contains("name=\"api\""))
                    assertFalse(body.contains("name=\"_sid\""))
                    assertEquals(listOf("path", "create_parents", "overwrite", "file"), partNames(body))
                    assertEquals("overwrite", partValue(body, "overwrite"))
                    assertEquals("true", partValue(body, "create_parents"))
                    assertEquals("/MyHealth/Samsung Health", partValue(body, "path"))
                    assertTrue(body.contains("filename=\"health_2026-10-21.json\""))
                    assertTrue(body.contains("\"steps\": 1400"))
                    assertFalse(body.contains("Samsung%20Health"))
                    json("""{"success":true}""")
                }
                path.contains("method=logout") -> {
                    assertTrue(path.contains("_sid=SID123"))
                    json("""{"success":true}""")
                }
                else -> status(404)
            }
        }
        val results = client.uploadAll(
            username = "alex",
            password = "s3cret",
            destinationFolder = "/MyHealth/Samsung Health",
            files = listOf(NamedBytes("health_2026-10-21.json", """{"steps": 1400}""".encodeToByteArray())),
        )
        assertEquals(1, results.results.size)
        assertTrue(results.results.single().success)
        assertEquals(null, results.stopped)
        assertTrue(seen.any { it.contains("method=login") && it.contains("account=alex") && it.contains("passwd=s3cret") })
        assertTrue(seen.any { it.contains("method=logout") })
        assertEquals(5, seen.size, "query, login, create folder, upload, logout")
    }

    @Test
    fun twoFactorResponseDoesNotUpload() = runTest {
        val calls = mutableListOf<String>()
        val client = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":403}}""",
        )
        val error = runCatching {
            client.testConnection("alex", "s3cret")
        }.exceptionOrNull()
        assertTrue(error is SynologyTwoFactorRequired)
        assertFalse(error is SynologyDeviceTokenRevoked)
        assertTrue(error!!.message!!.contains("one-time code"))
        assertTrue(calls.none { it.contains("method=upload") || it.contains("name=\"overwrite\"") })
        assertTrue(calls.none { it.contains("method=logout") })
    }

    @Test
    fun otpLoginRemembersDeviceAndLaterLoginSkipsTheCode() = runTest {
        var loginCount = 0
        val calls = mutableListOf<String>()
        val synology = synology { request ->
            val path = request.path
            val body = request.body
            calls += "${request.method} $path\n$body"
            assertFalse(path.contains("passwd"))
            assertFalse(path.contains("otp_code"))
            assertFalse(path.contains("device_id"))
            when {
                path.contains("query.cgi") -> json(infoJson())
                isCreate(path, body) -> json("""{"success":true}""")
                body.contains("method=login") -> {
                    loginCount += 1
                    when (loginCount) {
                        1 -> {
                            assertFalse(body.contains("otp_code="))
                            assertTrue(body.contains("enable_device_token=yes"))
                            assertTrue(body.contains("device_name=Myself"))
                            json("""{"success":false,"error":{"code":403}}""")
                        }
                        2 -> {
                            assertTrue(body.contains("otp_code=654321"))
                            assertTrue(body.contains("enable_device_token=yes"))
                            assertTrue(body.contains("device_name=Myself"))
                            assertFalse(body.contains("device_id="))
                            assertTrue(body.contains("passwd=s3cret"))
                            json("""{"success":true,"data":{"sid":"SIDOTP","did":"DID-PHONE"}}""")
                        }
                        else -> {
                            assertTrue(body.contains("device_id=DID-PHONE"))
                            assertTrue(body.contains("enable_device_token=yes"))
                            assertTrue(body.contains("device_name=Myself"))
                            assertFalse(body.contains("otp_code="))
                            json("""{"success":true,"data":{"sid":"SID2","did":"DID-PHONE"}}""")
                        }
                    }
                }
                body.contains("name=\"overwrite\"") -> {
                    assertTrue(path.contains("_sid=SID2"))
                    json("""{"success":true}""")
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val first = runCatching { synology.testConnection("alex", "s3cret") }.exceptionOrNull()
        assertTrue(first is SynologyTwoFactorRequired)
        assertFalse(first is SynologyDeviceTokenRevoked)
        assertTrue(first!!.message!!.contains("one-time code"))

        val did = synology.testConnection("alex", "s3cret", otpCode = "654321")
        assertEquals("DID-PHONE", did)

        val batch = synology.uploadAll(
            username = "alex",
            password = "s3cret",
            destinationFolder = "/MyHealth/Samsung Health",
            files = listOf(NamedBytes("health_2026-10-21.json", "{}".encodeToByteArray())),
            deviceId = did,
        )
        assertTrue(batch.results.single().success)
        assertEquals("DID-PHONE", batch.deviceId)
        assertEquals(null, batch.stopped)
        assertEquals(3, loginCount)
        assertTrue(calls.none { it.contains("method=upload") && it.contains("otp_code=") })
    }

    @Test
    fun revokedDeviceTokenAsksForANewOtpAndDoesNotUpload() = runTest {
        val calls = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            calls += "$path\n$body"
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> {
                    assertTrue(body.contains("device_id=OLD-TOKEN"))
                    assertFalse(body.contains("otp_code="))
                    json("""{"success":false,"error":{"code":403}}""")
                }
                else -> status(500)
            }
        }
        val error = runCatching {
            client.uploadAll(
                username = "alex",
                password = "s3cret",
                destinationFolder = "/data",
                files = listOf(NamedBytes("a.json", "{}".encodeToByteArray())),
                deviceId = "OLD-TOKEN",
            )
        }.exceptionOrNull()
        assertTrue(error is SynologyDeviceTokenRevoked)
        assertTrue(error is SynologyTwoFactorRequired)
        assertTrue(error!!.message!!.contains("revoked"))
        assertTrue(error.message!!.contains("one-time code"))
        assertTrue(calls.none { it.contains("name=\"overwrite\"") })
        assertTrue(calls.none { it.contains("method=logout") })
    }

    @Test
    fun rejectedOtpDoesNotUpload() = runTest {
        val calls = mutableListOf<String>()
        val client = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":404}}""",
        )
        val error = runCatching {
            client.testConnection("alex", "s3cret", otpCode = "000000")
        }.exceptionOrNull()
        assertTrue(error is SynologyOtpRejected)
        assertTrue(error!!.message!!.contains("one-time code"))
        assertTrue(calls.none { it.contains("name=\"overwrite\"") })
    }

    @Test
    fun badPasswordIsReportedAndNotRetriedAsUpload() = runTest {
        val calls = mutableListOf<String>()
        val client = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":400}}""",
        )
        val error = runCatching {
            client.uploadAll("alex", "nope", "/data", listOf(NamedBytes("a.json", "{}".encodeToByteArray())))
        }.exceptionOrNull()
        assertTrue(error is SynologyAuthFailed)
        assertTrue(error!!.message!!.contains("password"))
        assertTrue(calls.none { it.contains("method=upload") || it.contains("name=\"overwrite\"") })
    }

    @Test
    fun uploadErrorIsParsedAndLogoutStillRuns() = runTest {
        val calls = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            calls += "$path\n$body"
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID9"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("method=upload") -> json("""{"success":false,"error":{"code":408}}""")
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500)
            }
        }
        val batch = client.uploadAll(
            "alex",
            "s3cret",
            "/MyHealth/Samsung Health",
            listOf(NamedBytes("health_2026-10-20.json", "{}".encodeToByteArray())),
        )
        assertEquals(1, batch.results.size)
        assertFalse(batch.results.single().success)
        assertTrue(batch.results.single().error!!.contains("could not find that folder"))
        assertTrue(batch.results.single().error!!.contains("DSM response:"))
        assertTrue(batch.results.single().error!!.contains("408"))
        assertFalse(batch.results.single().transient)
        assertTrue(calls.any { it.contains("method=logout") })
    }

    @Test
    fun queryFailureFallsBackToEntryCgi() = runTest {
        val calls = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            calls += "$path\n$body"
            when {
                path.contains("query.cgi") -> status(500)
                path.contains("entry.cgi") && body.contains("method=login") ->
                    json("""{"success":true,"data":{"sid":"FALLBACK"}}""")
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(404, path)
            }
        }
        client.testConnection("alex", "s3cret")
        assertTrue(calls.any { it.contains("/webapi/entry.cgi") && it.contains("method=login") })
    }

    @Test
    fun parsesAuthAndUploadServiceInfo() {
        val envelope = parseSynologyEnvelope(
            """
            {"success":true,"data":{
              "SYNO.API.Auth":{"maxVersion":7,"minVersion":1,"path":"auth.cgi"},
              "SYNO.FileStation.Upload":{"maxVersion":2,"minVersion":2,"path":"entry.cgi"},
              "sid":"not-a-service"
            }}
            """.trimIndent(),
        )
        val apis = discoverApis(envelope)
        assertEquals("auth.cgi", apis.authPath)
        assertEquals(7, apis.authVersion)
        assertEquals("entry.cgi", apis.uploadPath)
        assertEquals(2, apis.uploadVersion)
        assertEquals("entry.cgi", apis.createFolderPath)
        assertEquals(2, apis.createFolderVersion)
        val parentAndLeaf = splitDestination("/MyHealth/Samsung Health")
        assertEquals("/MyHealth", parentAndLeaf.first)
        assertEquals("Samsung Health", parentAndLeaf.second)
        assertEquals("/" to "data", splitDestination("/data"))
        val newer = SynologyService(path = "entry.cgi", minVersion = 3, maxVersion = 3)
        assertEquals(3, preferredVersion(newer, preferred = 2))
        val offered = SynologyService(path = "entry.cgi", minVersion = 2, maxVersion = 3)
        assertEquals(2, preferredVersion(offered, preferred = 2))
        val raw = """{"success":false,"error":{"code":101},"diag":"missing-api"}"""
        val missing = uploadFailure(101, raw)
        assertFalse(missing.transient)
        assertTrue(missing.message!!.contains("api, method, or version"))
        assertTrue(missing.message!!.contains("missing-api"))
        assertTrue(uploadFailure(105).message!!.contains("permission"))
        assertTrue(uploadFailure(1800).message!!.contains("Content-Length"))
        assertTrue(uploadFailure(1805).message!!.contains("overwrite"))
        assertFalse(uploadFailure(1805).transient)
        assertTrue(authFailure(406) is SynologyTwoFactorRequired)
        assertTrue(authFailure(403, deviceTokenRejected = true) is SynologyDeviceTokenRevoked)
        assertTrue(authFailure(404) is SynologyOtpRejected)
        val withDevice = parseSynologyEnvelope("""{"success":true,"data":{"sid":"S","did":"D"}}""")
        assertEquals("D", withDevice.deviceId)
        assertTrue(uploadFailure(119).transient)
        assertFalse(uploadFailure(414).transient)
        val reported = SynologyService(path = "entry.cgi", minVersion = 2, maxVersion = 3)
        assertEquals(3, uploadCallVersion(reported))
        assertEquals("overwrite", overwriteValue(3))
        assertEquals("true", overwriteValue(2))
        assertEquals(2, uploadCallVersion(null))
        val phone = parseSynologyEnvelope("""{"error":{"code":401},"success":false}""")
        assertFalse(phone.success)
        assertEquals(401, phone.errorCode)
        val bare = uploadFailure(401, """{"error":{"code":401},"success":false}""")
        assertFalse(bare.transient)
        assertTrue(bare.message!!.contains("unknown file-operation error"))
        assertTrue(bare.message!!.contains("""{"error":{"code":401},"success":false}"""))
    }

    @Test
    fun normalizesBaseUrlAndRefusesOtherHosts() = runTest {
        assertEquals("https://nas.example:5001", normalizeNasBaseUrl("https://nas.example:5001/"))
        assertEquals("https://nas.example:5001", normalizeNasBaseUrl("https://nas.example:5001/webapi"))
        val locked = NasHttp.client("https://nas.example:5001", trustSelfSigned = true)
        // Nothing listens on port 9: had the request been sent, the error would not name the NAS host.
        val error = runCatching { locked.get("http://127.0.0.1:9/webapi/query.cgi") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertTrue(error!!.message!!.contains("nas.example"))
    }

    @Test
    fun urlChecksKeepTheOldUriRules() {
        fun problem(raw: String): String? =
            runCatching { normalizeNasBaseUrl(raw) }.exceptionOrNull()?.message

        assertEquals(null, problem("http://192.168.1.10:5000"))
        assertEquals(null, problem("https://nas.local:5001/"))
        assertEquals(null, problem("https://[fe80::1]:5001"))
        assertEquals("[fe80::1]", nasHost("https://[fe80::1]:5001"))
        assertEquals("NAS.example", nasHost("https://NAS.example:5001/webapi"))
        assertEquals("NAS URL is not valid.", problem("http://nas local:5000"))
        assertEquals("NAS URL is not valid.", problem("192.168.1.10:5000"))
        assertEquals("NAS URL must start with http:// or https://.", problem("nas.local"))
        assertEquals("NAS URL must start with http:// or https://.", problem("nas.local:5000"))
        assertEquals("NAS URL must start with http:// or https://.", problem("ftp://nas.local"))
        assertEquals("NAS URL needs a host.", problem("http://my_nas:5000"))
        assertEquals("NAS URL needs a host.", problem("http://nas:abc"))
        assertEquals("NAS URL needs a host.", problem("http:nas"))
        assertTrue(sameNasHost("[fe80::1]", "fe80::1"))
        assertTrue(sameNasHost("Nas.Example", "nas.example"))
        assertFalse(sameNasHost("127.0.0.1", "nas.example"))
    }

    @Test
    fun schemeTypedWithCapitalsOrSpacesIsAcceptedInLowercase() {
        // Phone keyboards capitalise the first letter: "Https://…" used to be refused.
        assertEquals("https://nas.example.com:5001", normalizeNasBaseUrl("Https://nas.example.com:5001"))
        assertEquals("http://192.168.1.10:5000", normalizeNasBaseUrl("HTTP://192.168.1.10:5000/"))
        assertEquals("https://nas.example.com:5001", normalizeNasBaseUrl("  hTTpS://nas.example.com:5001/webapi \n"))
        assertEquals("https://nas.example.com:5001", normalizeNasBaseUrl(" Https://nas.example.com:5001\t"))
        assertEquals("https://nas.example.com:5001", normalizeNasBaseUrl("https:// nas.example.com:5001"))
        assertEquals("https://nas.example.com:5001", normalizeNasBaseUrl("Https ://nas.example.com:5001"))
        // Only the scheme changes: the host keeps its letters, the path stays as typed.
        assertEquals("https://NAS.Example:5001", normalizeNasBaseUrl("HTTPS://NAS.Example:5001"))
        assertEquals("https://nas.example/Base", normalizeNasBaseUrl("Https://nas.example/Base/"))
        assertEquals("NAS.example", nasHost("Https://NAS.example:5001"))
        assertEquals("https://[fe80::1]:5001", normalizeNasBaseUrl("HTTPS://[fe80::1]:5001"))

        fun problem(raw: String): String? =
            runCatching { normalizeNasBaseUrl(raw) }.exceptionOrNull()?.message
        // Nothing else is let through.
        assertEquals("NAS URL must start with http:// or https://.", problem("Ftp://nas.local"))
        assertEquals("NAS URL must start with http:// or https://.", problem("Nas.local:5000"))
        assertEquals("NAS URL must start with http:// or https://.", problem("HTTP:nas"))
        assertEquals("NAS URL is not valid.", problem("Https://nas local:5000"))
        assertEquals("NAS URL is not valid.", problem("Https://nas.example.com :5001"))
        assertEquals("NAS URL is not valid.", problem("Ht tps://nas.example.com"))
        assertEquals("NAS URL is not valid.", problem("://nas.example.com"))
        assertEquals("NAS URL needs a host.", problem("Https://my_nas:5000"))
        assertEquals("NAS URL needs a host.", problem("HTTPS://"))
    }

    @Test
    fun unreachableNasIsReportedWithoutThrowingAwayTheMessage() = runTest {
        val client = synology { throw IOException("Connection refused") }
        val error = runCatching {
            client.testConnection("alex", "s3cret")
        }.exceptionOrNull()
        assertTrue(error is SynologyUnreachable)
        assertTrue(error!!.message!!.contains("OpenVPN"))
    }

    @Test
    fun uploadRequestMatchesDsm7ShapeAndCreatesTheFolder() = runTest {
        var createUrl = ""
        var createBody = ""
        var uploadUrl = ""
        var uploadType = ""
        var uploadLength: Long? = null
        var uploadEncoding: String? = null
        var uploadExpect: String? = null
        var uploadContentEncoding: String? = null
        var uploadAccept: String? = null
        var uploadBody = ""
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(
                    """
                    {"success":true,"data":{
                      "SYNO.API.Auth":{"maxVersion":7,"minVersion":1,"path":"entry.cgi"},
                      "SYNO.FileStation.Upload":{"maxVersion":3,"minVersion":2,"path":"entry.cgi"},
                      "SYNO.FileStation.CreateFolder":{"maxVersion":2,"minVersion":2,"path":"entry.cgi"}
                    }}
                    """.trimIndent(),
                )
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID123"}}""")
                isCreate(path, body) -> {
                    createUrl = path
                    createBody = body
                    json("""{"success":false,"error":{"code":414}}""")
                }
                path.contains("method=upload") -> {
                    uploadUrl = path
                    uploadType = request.contentType
                    uploadLength = request.contentLength
                    uploadEncoding = request.header(HttpHeaders.TransferEncoding)
                    uploadExpect = request.header(HttpHeaders.Expect)
                    uploadContentEncoding = request.header(HttpHeaders.ContentEncoding)
                    uploadAccept = request.header(HttpHeaders.AcceptEncoding)
                    uploadBody = body
                    json("""{"success":true}""")
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val batch = client.uploadAll(
            username = "alex",
            password = "s3cret",
            destinationFolder = "/MyHealth/Samsung Health",
            files = listOf(NamedBytes("health_2026-10-21.json", """{"steps":1}""".encodeToByteArray())),
        )
        assertTrue(batch.results.single().success)
        assertTrue(createUrl.contains("/webapi/entry.cgi"))
        assertTrue(createUrl.contains("api=SYNO.FileStation.CreateFolder"))
        assertTrue(createUrl.contains("version=2"))
        assertTrue(createUrl.contains("method=create"))
        assertTrue(createUrl.contains("_sid=SID123"))
        val createdBody = createBody.decodeURLQueryComponent(plusIsSpace = true)
        assertTrue(createdBody.contains("folder_path=/MyHealth"))
        assertTrue(createdBody.contains("name=Samsung Health"))
        assertTrue(createdBody.contains("force_parent=true"))

        val url = uploadUrl
        assertTrue(url.contains("/webapi/entry.cgi"))
        assertTrue(url.contains("api=SYNO.FileStation.Upload"))
        assertTrue(url.contains("version=3"))
        assertFalse(url.contains("version=2"))
        assertTrue(url.contains("method=upload"))
        assertTrue(url.contains("_sid=SID123"))
        assertFalse(url.contains("path="))
        assertFalse(url.contains("Samsung"))
        assertFalse(url.contains("passwd"))
        assertTrue(uploadType.startsWith("multipart/form-data"))
        assertFalse(uploadType.contains("charset"))
        val length = uploadLength
        assertTrue(length != null && length > 0)
        assertEquals(uploadBody.encodeToByteArray().size.toLong(), length)
        assertFalse(uploadEncoding?.contains("chunked") == true)
        assertEquals(null, uploadExpect)
        assertEquals(null, uploadContentEncoding)
        assertFalse(uploadAccept?.contains("gzip") == true)
        val body = uploadBody
        val names = Regex("""(?<!file)name="([^"]+)"""").findAll(body).map { it.groupValues[1] }.toList()
        assertEquals(listOf("path", "create_parents", "overwrite", "file"), names)
        assertEquals("file", names.last())
        assertEquals("/MyHealth/Samsung Health", partValue(body, "path"))
        assertEquals("true", partValue(body, "create_parents"))
        assertEquals("overwrite", partValue(body, "overwrite"))
        assertFalse(body.contains("Samsung%20Health"))
        assertFalse(body.contains("Samsung+Health"))
        assertFalse(body.contains("\"/MyHealth/Samsung Health\""))
        assertFalse(body.contains("mtime"))
        assertFalse(body.contains("crtime"))
        assertFalse(body.contains("atime"))
        assertFalse(body.contains("name=\"api\""))
        assertFalse(body.contains("name=\"version\""))
        assertFalse(body.contains("name=\"method\""))
        assertFalse(body.contains("name=\"_sid\""))
        assertTrue(
            body.contains(
                "Content-Disposition: form-data; name=\"file\"; filename=\"health_2026-10-21.json\"\r\n" +
                    "Content-Type: application/octet-stream\r\n",
            ),
        )
        assertFalse(body.contains("octet-stream;"))
    }

    @Test
    fun queryFailureFallsBackToEntryCgiVersion2() = runTest {
        var uploadUrl: String? = null
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> status(500)
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"FALL"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("method=upload") -> {
                    uploadUrl = path
                    json("""{"success":true}""")
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(404, path)
            }
        }
        client.uploadAll(
            "alex",
            "s3cret",
            "/data",
            listOf(NamedBytes("health_2026-10-21.json", "{}".encodeToByteArray())),
        )
        val url = uploadUrl ?: error("no upload")
        assertTrue(url.contains("/webapi/entry.cgi"))
        assertTrue(url.contains("version=2"))
        assertTrue(url.contains("method=upload"))
        assertTrue(url.contains("api=SYNO.FileStation.Upload"))
    }

    @Test
    fun upload401OnReportedVersion3RetriesVersion2WithTheBareDsmBody() = runTest {
        val uploadPaths = mutableListOf<String>()
        val uploadBodies = mutableListOf<String>()
        val phoneBody = """{"error":{"code":401},"success":false}"""
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(
                    """
                    {"success":true,"data":{
                      "SYNO.API.Auth":{"maxVersion":7,"minVersion":1,"path":"entry.cgi"},
                      "SYNO.FileStation.Upload":{"maxVersion":3,"minVersion":2,"path":"entry.cgi"}
                    }}
                    """.trimIndent(),
                )
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID123"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("method=upload") -> {
                    uploadPaths += path
                    uploadBodies += body
                    assertFalse(path.contains("path="))
                    assertEquals(listOf("path", "create_parents", "overwrite", "file"), partNames(body))
                    assertEquals("/MyHealth/Samsung Health", partValue(body, "path"))
                    assertFalse(body.contains("name=\"api\""))
                    assertFalse(body.contains("name=\"version\""))
                    assertFalse(body.contains("name=\"method\""))
                    assertFalse(body.contains("name=\"_sid\""))
                    if (path.contains("version=3")) {
                        assertEquals("overwrite", partValue(body, "overwrite"))
                        json(phoneBody)
                    } else {
                        assertTrue(path.contains("version=2"))
                        assertEquals("true", partValue(body, "overwrite"))
                        json("""{"success":false,"error":{"code":401},"try":"v2-raw"}""")
                    }
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val batch = client.uploadAll(
            "alex",
            "s3cret",
            "/MyHealth/Samsung Health",
            listOf(NamedBytes("health_2026-10-21.json", "{}".encodeToByteArray())),
        )
        assertFalse(batch.results.single().success)
        assertEquals(2, uploadPaths.size)
        assertTrue(uploadPaths[0].contains("version=3"))
        assertTrue(uploadPaths[1].contains("version=2"))
        val error = batch.results.single().error!!
        assertTrue(error.contains("unknown file-operation error"))
        assertTrue(error.contains(phoneBody))
        assertTrue(error.contains("v2-raw"))
        assertTrue(error.contains("Earlier attempt (version 3, overwrite=overwrite)"))
    }

    @Test
    fun upload401RetriesVersion3WithOverwriteWordAndKeepsBothBodies() = runTest {
        val uploadPaths = mutableListOf<String>()
        val uploadBodies = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID123"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("method=upload") -> {
                    uploadPaths += path
                    uploadBodies += body
                    if (path.contains("version=2")) {
                        json("""{"success":false,"error":{"code":401},"try":"v2-raw"}""")
                    } else {
                        json("""{"success":false,"error":{"code":401},"try":"v3-raw"}""")
                    }
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val batch = client.uploadAll(
            "alex",
            "s3cret",
            "/MyHealth/Samsung Health",
            listOf(NamedBytes("health_2026-10-21.json", "{}".encodeToByteArray())),
        )
        assertFalse(batch.results.single().success)
        assertEquals(2, uploadPaths.size)
        assertTrue(uploadPaths[0].contains("version=2"))
        assertTrue(uploadPaths[1].contains("version=3"))
        assertEquals("true", partValue(uploadBodies[0], "overwrite"))
        assertEquals("overwrite", partValue(uploadBodies[1], "overwrite"))
        assertEquals(listOf("path", "create_parents", "overwrite", "file"), partNames(uploadBodies[1]))
        val error = batch.results.single().error!!
        assertTrue(error.contains("unknown file-operation error"))
        assertTrue(error.contains("v2-raw"))
        assertTrue(error.contains("v3-raw"))
        assertTrue(error.contains("Earlier attempt"))
    }

    @Test
    fun upload400ThenVersion3Succeeds() = runTest {
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID123"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("version=2") && path.contains("method=upload") ->
                    json("""{"success":false,"error":{"code":400}}""")
                path.contains("version=3") && path.contains("method=upload") -> {
                    assertEquals("overwrite", partValue(body, "overwrite"))
                    assertEquals("/data", partValue(body, "path"))
                    json("""{"success":true}""")
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val batch = client.uploadAll(
            "alex",
            "s3cret",
            "/data",
            listOf(NamedBytes("health_2026-10-21.json", "{}".encodeToByteArray())),
        )
        assertTrue(batch.results.single().success)
    }

    @Test
    fun listNamesPagesThroughAFolderLongerThanOnePage() = runTest {
        // 2,345 day files and two sub-folders: three pages of 1,000.
        val names = (0 until 2345).map { "health_${10000 + it}.json" }
        val entries = listOf("""{"isdir":true,"name":"Arquivo"}""") +
            names.map { """{"isdir":false,"name":"$it","path":"/MyHealth/Samsung Health/$it"}""" } +
            listOf("""{"isdir":true,"name":"Zz"}""")
        val listCalls = mutableListOf<String>()
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SIDL"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("SYNO.FileStation.List") -> {
                    listCalls += body
                    assertTrue(path.contains("method=list"))
                    assertTrue(path.contains("_sid=SIDL"))
                    assertFalse(path.contains("folder_path"))
                    assertTrue(body.contains("folder_path=%2FMyHealth%2FSamsung+Health"))
                    assertTrue(body.contains("limit=1000"))
                    assertTrue(body.contains("sort_by=name"))
                    val offset = Regex("(?:^|&)offset=(\\d+)").find(body)!!.groupValues[1].toInt()
                    val page = entries.drop(offset).take(1000)
                    json(
                        """{"success":true,"data":{"offset":$offset,"total":${entries.size},""" +
                            """"files":[${page.joinToString(",")}]}}""",
                    )
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val session = client.openSession("alex", "s3cret", "/MyHealth/Samsung Health")
        val listed = try {
            session.listNames()
        } finally {
            session.close()
        }
        assertEquals(names, listed)
        assertEquals(3, listCalls.size)
        assertEquals(
            listOf("0", "1000", "2000"),
            listCalls.map { Regex("(?:^|&)offset=(\\d+)").find(it)!!.groupValues[1] },
        )
    }

    @Test
    fun listNamesStopsAfterOnePageWhenDsmSendsEverythingOrNoTotal() = runTest {
        var calls = 0
        var withTotal = true
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SIDL"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("SYNO.FileStation.List") -> {
                    calls += 1
                    val total = if (withTotal) ""","total":3""" else ""
                    // DSM ignored the limit and sent all of it; or it left total out of a short page.
                    json(
                        """{"success":true,"data":{"offset":0$total,"files":[""" +
                            """{"isdir":false,"name":"a.json"},{"isdir":false,"name":"b.json"},{"isdir":false,"name":"c.json"}]}}""",
                    )
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val session = client.openSession("alex", "s3cret", "/data")
        assertEquals(listOf("a.json", "b.json", "c.json"), session.listNames())
        assertEquals(1, calls)
        withTotal = false
        assertEquals(listOf("a.json", "b.json", "c.json"), session.listNames())
        assertEquals(2, calls)
        session.close()
    }

    @Test
    fun listingAMissingFolderIsEmptyAndOtherErrorsAreThrown() = runTest {
        var answer = """{"success":false,"error":{"code":408}}"""
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> json(infoJson())
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SIDL"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("SYNO.FileStation.List") -> json(answer)
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val session = client.openSession("alex", "s3cret", "/data")
        assertEquals(emptyList(), session.listNames())
        answer = """{"success":false,"error":{"code":105}}"""
        val error = runCatching { session.listNames() }.exceptionOrNull()
        assertTrue(error is SynologyUploadFailed, error.toString())
        session.close()
    }

    @Test
    fun foldersSubfoldersAndRenames() = runTest {
        val renames = mutableListOf<String>()
        var renameAnswer = """{"success":true,"data":{"files":[]}}"""
        val client = synology { request ->
            val path = request.path
            val body = request.body
            when {
                path.contains("query.cgi") -> {
                    assertTrue(path.contains("SYNO.FileStation.Rename"))
                    json(infoJson())
                }
                body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SIDL"}}""")
                isCreate(path, body) -> json("""{"success":true}""")
                path.contains("SYNO.FileStation.List") && body.contains("folder_path=%2FMyHealth%2FWorkouts") -> json(
                    """{"success":true,"data":{"offset":0,"total":1,"files":[{"isdir":false,"name":"w.json"}]}}""",
                )
                path.contains("SYNO.FileStation.List") -> json(
                    """{"success":true,"data":{"offset":0,"total":3,"files":[""" +
                        """{"isdir":true,"name":"Workouts"},{"isdir":true,"name":"Mind"},{"isdir":false,"name":"a.json"}]}}""",
                )
                path.contains("SYNO.FileStation.Rename") -> {
                    assertTrue(path.contains("method=rename"))
                    assertTrue(path.contains("_sid=SIDL"))
                    renames += body
                    json(renameAnswer)
                }
                path.contains("method=logout") -> json("""{"success":true}""")
                else -> status(500, path)
            }
        }
        val session = client.openSession("alex", "s3cret", "/MyHealth")
        assertEquals(listOf("Workouts", "Mind"), session.listFolders())
        assertEquals(listOf("a.json"), session.listNames())
        assertEquals(listOf("w.json"), session.listNames("Workouts"))
        session.rename("Old", "New")
        // Version 2 takes JSON arrays: path=["/MyHealth/Old"], name=["New"].
        assertTrue(renames.single().contains("path=%5B%22%2FMyHealth%2FOld%22%5D"), renames.single())
        assertTrue(renames.single().contains("name=%5B%22New%22%5D"), renames.single())
        renameAnswer = """{"success":false,"error":{"code":414}}"""
        val error = runCatching { session.rename("Workouts/w.json", "x.json") }.exceptionOrNull()
        assertTrue(error is SynologyUploadFailed, error.toString())
        session.close()
    }

    /** One request as the NAS received it: path with query, body text, and headers. */
    private class Seen(private val data: HttpRequestData, val body: String) {
        val method: String get() = data.method.value
        val path: String get() = data.url.encodedPathAndQuery
        val contentType: String get() = data.body.contentType?.toString() ?: header(HttpHeaders.ContentType).orEmpty()
        val contentLength: Long? get() = data.body.contentLength
        fun header(name: String): String? = data.headers[name] ?: data.body.headers[name]
    }

    private fun synology(handler: suspend MockRequestHandleScope.(Seen) -> HttpResponseData): SynologyClient {
        val engine = MockEngine { request ->
            handler(this, Seen(request, request.body.toByteArray().decodeToString()))
        }
        return SynologyClient(BASE, HttpClient(engine))
    }

    private fun MockRequestHandleScope.json(body: String): HttpResponseData =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.status(code: Int, body: String = ""): HttpResponseData =
        respond(body, HttpStatusCode.fromValue(code))

    private fun partNames(body: String): List<String> =
        Regex("""(?<!file)name="([^"]+)"""").findAll(body).map { it.groupValues[1] }.toList()

    private fun partValue(body: String, name: String): String? =
        Regex("name=\"$name\"(?:\r\n[^\r\n]+)*\r\n\r\n([^\r\n]*)").find(body)?.groupValues?.get(1)

    private fun isCreate(path: String, body: String): Boolean =
        path.contains("SYNO.FileStation.CreateFolder") || body.contains("SYNO.FileStation.CreateFolder")

    private fun scripted(
        calls: MutableList<String>,
        query: String,
        login: String,
    ): SynologyClient = synology { request ->
        val path = request.path
        val body = request.body
        calls += "$path\n$body"
        when {
            path.contains("query.cgi") -> json(query)
            body.contains("method=login") -> json(login)
            else -> status(500)
        }
    }

    private fun infoJson() =
        """{"success":true,"data":{"SYNO.API.Auth":{"maxVersion":6,"minVersion":1,"path":"entry.cgi"},"SYNO.FileStation.Upload":{"maxVersion":2,"minVersion":2,"path":"entry.cgi"}}}"""

    private companion object {
        const val BASE = "http://nas.test:5000"
    }
}
