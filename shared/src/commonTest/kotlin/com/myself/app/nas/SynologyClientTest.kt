package com.myself.app.nas

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class SynologyClientTest {
    @Test
    fun loginUploadAndLogoutUseSidOverwriteAndCreateParents() {
        val server = MockWebServer()
        val seen = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                seen += "${request.method} $path\n$body"
                assertFalse(path.contains("passwd"))
                assertFalse(path.contains("password"))
                return when {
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
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val base = server.url("/").toString().removeSuffix("/")
            val client = SynologyClient(base, OkHttpClient())
            val results = client.uploadAll(
                username = "alex",
                password = "s3cret",
                destinationFolder = "/MyHealth/Samsung Health",
                files = listOf(NamedBytes("health_2026-10-21.json", """{"steps": 1400}""".toByteArray())),
            )
            assertEquals(1, results.results.size)
            assertTrue(results.results.single().success)
            assertEquals(null, results.stopped)
            assertTrue(seen.any { it.contains("method=login") && it.contains("account=alex") && it.contains("passwd=s3cret") })
            assertTrue(seen.any { it.contains("method=logout") })
            assertEquals("query, login, create folder, upload, logout", 5, seen.size)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun twoFactorResponseDoesNotUpload() {
        val calls = CopyOnWriteArrayList<String>()
        val server = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":403}}""",
        )
        server.start()
        try {
            val error = runCatching {
                client(server).testConnection("alex", "s3cret")
            }.exceptionOrNull()
            assertTrue(error is SynologyTwoFactorRequired)
            assertFalse(error is SynologyDeviceTokenRevoked)
            assertTrue(error!!.message!!.contains("one-time code"))
            assertTrue(calls.none { it.contains("method=upload") || it.contains("name=\"overwrite\"") })
            assertTrue(calls.none { it.contains("method=logout") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun otpLoginRemembersDeviceAndLaterLoginSkipsTheCode() {
        var loginCount = 0
        val calls = CopyOnWriteArrayList<String>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                calls += "${request.method} $path\n$body"
                assertFalse(path.contains("passwd"))
                assertFalse(path.contains("otp_code"))
                assertFalse(path.contains("device_id"))
                return when {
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
                    else -> MockResponse().setResponseCode(500).setBody(path)
                }
            }
        }
        server.start()
        try {
            val synology = client(server)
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
                files = listOf(NamedBytes("health_2026-10-21.json", "{}".toByteArray())),
                deviceId = did,
            )
            assertTrue(batch.results.single().success)
            assertEquals("DID-PHONE", batch.deviceId)
            assertEquals(null, batch.stopped)
            assertEquals(3, loginCount)
            assertTrue(calls.none { it.contains("method=upload") && it.contains("otp_code=") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun revokedDeviceTokenAsksForANewOtpAndDoesNotUpload() {
        val calls = CopyOnWriteArrayList<String>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                calls += "$path\n$body"
                return when {
                    path.contains("query.cgi") -> json(infoJson())
                    body.contains("method=login") -> {
                        assertTrue(body.contains("device_id=OLD-TOKEN"))
                        assertFalse(body.contains("otp_code="))
                        json("""{"success":false,"error":{"code":403}}""")
                    }
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        server.start()
        try {
            val error = runCatching {
                client(server).uploadAll(
                    username = "alex",
                    password = "s3cret",
                    destinationFolder = "/data",
                    files = listOf(NamedBytes("a.json", "{}".toByteArray())),
                    deviceId = "OLD-TOKEN",
                )
            }.exceptionOrNull()
            assertTrue(error is SynologyDeviceTokenRevoked)
            assertTrue(error is SynologyTwoFactorRequired)
            assertTrue(error!!.message!!.contains("revoked"))
            assertTrue(error.message!!.contains("one-time code"))
            assertTrue(calls.none { it.contains("name=\"overwrite\"") })
            assertTrue(calls.none { it.contains("method=logout") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun rejectedOtpDoesNotUpload() {
        val calls = CopyOnWriteArrayList<String>()
        val server = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":404}}""",
        )
        server.start()
        try {
            val error = runCatching {
                client(server).testConnection("alex", "s3cret", otpCode = "000000")
            }.exceptionOrNull()
            assertTrue(error is SynologyOtpRejected)
            assertTrue(error!!.message!!.contains("one-time code"))
            assertTrue(calls.none { it.contains("name=\"overwrite\"") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun badPasswordIsReportedAndNotRetriedAsUpload() {
        val calls = CopyOnWriteArrayList<String>()
        val server = scripted(
            calls,
            query = infoJson(),
            login = """{"success":false,"error":{"code":400}}""",
        )
        server.start()
        try {
            val error = runCatching {
                client(server).uploadAll("alex", "nope", "/data", listOf(NamedBytes("a.json", "{}".toByteArray())))
            }.exceptionOrNull()
            assertTrue(error is SynologyAuthFailed)
            assertTrue(error!!.message!!.contains("password"))
            assertTrue(calls.none { it.contains("method=upload") || it.contains("name=\"overwrite\"") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun uploadErrorIsParsedAndLogoutStillRuns() {
        val calls = CopyOnWriteArrayList<String>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                calls += "$path\n$body"
                return when {
                    path.contains("query.cgi") -> json(infoJson())
                    body.contains("method=login") -> json("""{"success":true,"data":{"sid":"SID9"}}""")
                    isCreate(path, body) -> json("""{"success":true}""")
                    path.contains("method=upload") -> json("""{"success":false,"error":{"code":408}}""")
                    path.contains("method=logout") -> json("""{"success":true}""")
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        server.start()
        try {
            val batch = client(server).uploadAll(
                "alex",
                "s3cret",
                "/MyHealth/Samsung Health",
                listOf(NamedBytes("health_2026-10-20.json", "{}".toByteArray())),
            )
            assertEquals(1, batch.results.size)
            assertFalse(batch.results.single().success)
            assertTrue(batch.results.single().error!!.contains("could not find that folder"))
            assertTrue(batch.results.single().error!!.contains("DSM response:"))
            assertTrue(batch.results.single().error!!.contains("408"))
            assertFalse(batch.results.single().transient)
            assertTrue(calls.any { it.contains("method=logout") })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun queryFailureFallsBackToEntryCgi() {
        val calls = CopyOnWriteArrayList<String>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                calls += "$path\n$body"
                return when {
                    path.contains("query.cgi") -> MockResponse().setResponseCode(500)
                    path.contains("entry.cgi") && body.contains("method=login") ->
                        json("""{"success":true,"data":{"sid":"FALLBACK"}}""")
                    path.contains("method=logout") -> json("""{"success":true}""")
                    else -> MockResponse().setResponseCode(404).setBody(path)
                }
            }
        }
        server.start()
        try {
            client(server).testConnection("alex", "s3cret")
            assertTrue(calls.any { it.contains("/webapi/entry.cgi") && it.contains("method=login") })
        } finally {
            server.shutdown()
        }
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
    fun normalizesBaseUrlAndRefusesOtherHosts() {
        assertEquals("https://nas.example:5001", normalizeNasBaseUrl("https://nas.example:5001/"))
        assertEquals("https://nas.example:5001", normalizeNasBaseUrl("https://nas.example:5001/webapi"))
        val server = MockWebServer()
        server.start()
        try {
            val locked = NasHttp.client("https://nas.example:5001", trustSelfSigned = true)
            val request = okhttp3.Request.Builder().url(server.url("/webapi/query.cgi")).build()
            val error = runCatching { locked.newCall(request).execute() }.exceptionOrNull()
            assertTrue(error is java.io.IOException)
            assertTrue(error!!.message!!.contains("nas.example"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun unreachableNasIsReportedWithoutThrowingAwayTheMessage() {
        val server = MockWebServer()
        server.start()
        val base = server.url("/").toString().removeSuffix("/")
        server.shutdown()
        val error = runCatching {
            SynologyClient(base, OkHttpClient()).testConnection("alex", "s3cret")
        }.exceptionOrNull()
        assertTrue(error is SynologyUnreachable)
        assertTrue(error!!.message!!.contains("OpenVPN"))
    }

    @Test
    fun uploadRequestMatchesDsm7ShapeAndCreatesTheFolder() {
        val server = MockWebServer()
        var createUrl = ""
        var createBody = ""
        var uploadUrl = ""
        var uploadType = ""
        var uploadLength = ""
        var uploadEncoding: String? = null
        var uploadExpect: String? = null
        var uploadContentEncoding: String? = null
        var uploadAccept: String? = null
        var uploadBody = ""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when {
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
                        uploadType = request.getHeader("Content-Type").orEmpty()
                        uploadLength = request.getHeader("Content-Length").orEmpty()
                        uploadEncoding = request.getHeader("Transfer-Encoding")
                        uploadExpect = request.getHeader("Expect")
                        uploadContentEncoding = request.getHeader("Content-Encoding")
                        uploadAccept = request.getHeader("Accept-Encoding")
                        uploadBody = body
                        json("""{"success":true}""")
                    }
                    path.contains("method=logout") -> json("""{"success":true}""")
                    else -> MockResponse().setResponseCode(500).setBody(path)
                }
            }
        }
        server.start()
        try {
            val batch = client(server).uploadAll(
                username = "alex",
                password = "s3cret",
                destinationFolder = "/MyHealth/Samsung Health",
                files = listOf(NamedBytes("health_2026-10-21.json", """{"steps":1}""".toByteArray())),
            )
            assertTrue(batch.results.single().success)
            assertTrue(createUrl.contains("/webapi/entry.cgi"))
            assertTrue(createUrl.contains("api=SYNO.FileStation.CreateFolder"))
            assertTrue(createUrl.contains("version=2"))
            assertTrue(createUrl.contains("method=create"))
            assertTrue(createUrl.contains("_sid=SID123"))
            val createdBody = java.net.URLDecoder.decode(createBody, Charsets.UTF_8)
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
            assertTrue(uploadLength.isNotBlank() && uploadLength.toLong() > 0)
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
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun queryFailureFallsBackToEntryCgiVersion2() {
        val server = MockWebServer()
        var uploadUrl: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when {
                    path.contains("query.cgi") -> MockResponse().setResponseCode(500)
                    body.contains("method=login") -> json("""{"success":true,"data":{"sid":"FALL"}}""")
                    isCreate(path, body) -> json("""{"success":true}""")
                    path.contains("method=upload") -> {
                        uploadUrl = path
                        json("""{"success":true}""")
                    }
                    path.contains("method=logout") -> json("""{"success":true}""")
                    else -> MockResponse().setResponseCode(404).setBody(path)
                }
            }
        }
        server.start()
        try {
            client(server).uploadAll(
                "alex",
                "s3cret",
                "/data",
                listOf(NamedBytes("health_2026-10-21.json", "{}".toByteArray())),
            )
            val url = uploadUrl ?: error("no upload")
            assertTrue(url.contains("/webapi/entry.cgi"))
            assertTrue(url.contains("version=2"))
            assertTrue(url.contains("method=upload"))
            assertTrue(url.contains("api=SYNO.FileStation.Upload"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun upload401OnReportedVersion3RetriesVersion2WithTheBareDsmBody() {
        val server = MockWebServer()
        val uploadPaths = CopyOnWriteArrayList<String>()
        val uploadBodies = CopyOnWriteArrayList<String>()
        val phoneBody = """{"error":{"code":401},"success":false}"""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when {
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
                    else -> MockResponse().setResponseCode(500).setBody(path)
                }
            }
        }
        server.start()
        try {
            val batch = client(server).uploadAll(
                "alex",
                "s3cret",
                "/MyHealth/Samsung Health",
                listOf(NamedBytes("health_2026-10-21.json", "{}".toByteArray())),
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
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun upload401RetriesVersion3WithOverwriteWordAndKeepsBothBodies() {
        val server = MockWebServer()
        val uploadPaths = CopyOnWriteArrayList<String>()
        val uploadBodies = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when {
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
                    else -> MockResponse().setResponseCode(500).setBody(path)
                }
            }
        }
        server.start()
        try {
            val batch = client(server).uploadAll(
                "alex",
                "s3cret",
                "/MyHealth/Samsung Health",
                listOf(NamedBytes("health_2026-10-21.json", "{}".toByteArray())),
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
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun upload400ThenVersion3Succeeds() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when {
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
                    else -> MockResponse().setResponseCode(500).setBody(path)
                }
            }
        }
        server.start()
        try {
            val batch = client(server).uploadAll(
                "alex",
                "s3cret",
                "/data",
                listOf(NamedBytes("health_2026-10-21.json", "{}".toByteArray())),
            )
            assertTrue(batch.results.single().success)
        } finally {
            server.shutdown()
        }
    }

    private fun partNames(body: String): List<String> =
        Regex("""(?<!file)name="([^"]+)"""").findAll(body).map { it.groupValues[1] }.toList()

    private fun partValue(body: String, name: String): String? =
        Regex("name=\"$name\"(?:\r\n[^\r\n]+)*\r\n\r\n([^\r\n]*)").find(body)?.groupValues?.get(1)

    private fun isCreate(path: String, body: String): Boolean =
        path.contains("SYNO.FileStation.CreateFolder") || body.contains("SYNO.FileStation.CreateFolder")

    private fun client(server: MockWebServer): SynologyClient {
        val base = server.url("/").toString().removeSuffix("/")
        return SynologyClient(base, OkHttpClient())
    }

    private fun scripted(
        calls: MutableList<String>,
        query: String,
        login: String,
    ): MockWebServer {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                calls += "$path\n$body"
                return when {
                    path.contains("query.cgi") -> json(query)
                    body.contains("method=login") -> json(login)
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        return server
    }

    private fun infoJson() =
        """{"success":true,"data":{"SYNO.API.Auth":{"maxVersion":6,"minVersion":1,"path":"entry.cgi"},"SYNO.FileStation.Upload":{"maxVersion":2,"minVersion":2,"path":"entry.cgi"}}}"""

    private fun json(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)
}
