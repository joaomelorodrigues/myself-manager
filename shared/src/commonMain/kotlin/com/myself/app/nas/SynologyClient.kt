package com.myself.app.nas

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent
import io.ktor.http.formUrlEncode
import io.ktor.http.isSuccess
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * Synology File Station upload: query API info, login for a sid, multipart
 * upload with overwrite and create_parents, then logout.
 *
 * A 2FA account is signed in once with [otpCode], `enable_device_token=yes`,
 * and device name [SYNOLOGY_DEVICE_NAME]. Later calls pass the returned `did`
 * as [deviceId] and do not send another code.
 */
class SynologyClient(
    baseUrl: String,
    private val http: HttpClient,
) {
    private val base = normalizeNasBaseUrl(baseUrl)

    /**
     * @return the device id DSM issued or echoed, or null when the account
     * did not return one.
     */
    suspend fun testConnection(
        username: String,
        password: String,
        deviceId: String? = null,
        otpCode: String? = null,
        deviceName: String = SYNOLOGY_DEVICE_NAME,
    ): String? {
        val apis = discover()
        val session = login(apis, username, password, deviceId, otpCode, deviceName)
        logout(apis, session.sid)
        return session.deviceId
    }

    suspend fun uploadAll(
        username: String,
        password: String,
        destinationFolder: String,
        files: List<NamedBytes>,
        deviceId: String? = null,
        otpCode: String? = null,
        deviceName: String = SYNOLOGY_DEVICE_NAME,
    ): UploadBatch {
        if (files.isEmpty()) return UploadBatch(emptyList())
        val session = openSession(username, password, destinationFolder, deviceId, otpCode, deviceName)
        try {
            return session.uploadEach(files)
        } finally {
            session.close()
        }
    }

    /**
     * One File Station login for many uploads. Call [NasUploadSession.upload]
     * for each file, then [NasUploadSession.close]. A session expiry (119)
     * logs in again with the saved device id.
     */
    suspend fun openSession(
        username: String,
        password: String,
        destinationFolder: String,
        deviceId: String? = null,
        otpCode: String? = null,
        deviceName: String = SYNOLOGY_DEVICE_NAME,
    ): NasUploadSession {
        val folder = destinationFolder.trim().removeSuffix("/").ifBlank {
            throw IllegalArgumentException("Destination folder is empty.")
        }
        if (!folder.startsWith("/")) {
            throw IllegalArgumentException("Destination folder must be an absolute path.")
        }
        val apis = discover()
        var auth = login(apis, username, password, deviceId, otpCode, deviceName)
        val prepared = prepareFolder(apis, auth.sid, folder)
        val folderNote = if (prepared.expired) {
            auth = relogin(apis, username, password, auth, otpCode, deviceName)
            val again = prepareFolder(apis, auth.sid, folder)
            if (again.expired) throw uploadFailure(119, again.rawBody)
            again.note
        } else {
            prepared.note
        }
        return LiveSession(apis, auth, username, password, folder, otpCode, folderNote, deviceName)
    }

    private inner class LiveSession(
        private val apis: DiscoveredApis,
        private var auth: Session,
        private val username: String,
        private val password: String,
        private val folder: String,
        private val otpCode: String?,
        private val folderNote: String?,
        private val deviceName: String,
    ) : NasUploadSession {
        override val deviceId: String? get() = auth.deviceId
        private var closed = false

        override suspend fun upload(file: NamedBytes): UploadOneResult {
            check(!closed) { "NAS session is closed." }
            try {
                val uploaded = uploadOnce(apis, auth.sid, folder, file)
                if (uploaded.stored) return UploadOneResult(file.fileName, success = true)
                auth = relogin(apis, username, password, auth, otpCode, deviceName)
                prepareFolder(apis, auth.sid, folder)
                val retried = uploadOnce(apis, auth.sid, folder, file)
                if (!retried.stored) {
                    return UploadOneResult(
                        fileName = file.fileName,
                        success = false,
                        error = note(
                            "Synology session expired and a second login did not help.",
                            retried.rawBody,
                            folderNote,
                        ),
                        transient = true,
                    )
                }
                return UploadOneResult(file.fileName, success = true)
            } catch (e: SynologyUploadFailed) {
                return UploadOneResult(
                    fileName = file.fileName,
                    success = false,
                    error = note(e.message ?: "Upload failed", null, folderNote),
                    transient = e.transient,
                )
            }
        }

        /**
         * Every file name in the folder. File Station answers in pages of
         * [LIST_PAGE_SIZE] (`offset`/`limit`, sorted by name), and a folder with
         * years of daily files is far longer than one page, so this keeps asking
         * until `total` is reached or a page comes back empty.
         */
        override suspend fun listNames(): List<String> = listAll(folder).names

        override suspend fun listNames(subfolder: String): List<String> = listAll(below(subfolder)).names

        override suspend fun listFolders(): List<String> = listAll(folder).folders

        private suspend fun listAll(path: String): ListedPage {
            check(!closed) { "NAS session is closed." }
            val names = mutableListOf<String>()
            val folders = mutableListOf<String>()
            var offset = 0
            for (page in 0 until LIST_MAX_PAGES) {
                val listed = parseListedPage(listPage(path, offset))
                names += listed.names
                folders += listed.folders
                offset += listed.entries
                val total = listed.total
                val more = listed.entries > 0 &&
                    if (total != null) offset < total else listed.entries >= LIST_PAGE_SIZE
                if (!more) break
            }
            return ListedPage(names, entries = offset, total = offset, folders = folders)
        }

        /** [relative] below the session folder, as an absolute NAS path. */
        private fun below(relative: String): String {
            val clean = relative.trim('/')
            return if (clean.isEmpty()) folder else "$folder/$clean"
        }

        /**
         * SYNO.FileStation.Rename: one entry, in its own folder. Version 2 takes the path and the
         * name as JSON arrays; version 1 as plain text. An expired session signs in again once.
         */
        override suspend fun rename(path: String, newName: String) {
            check(!closed) { "NAS session is closed." }
            var body = renameOnce(below(path), newName)
            var envelope = parseSynologyEnvelope(body)
            if (!envelope.success && envelope.errorCode == 119) {
                auth = relogin(apis, username, password, auth, otpCode, deviceName)
                body = renameOnce(below(path), newName)
                envelope = parseSynologyEnvelope(body)
            }
            if (!envelope.success) throw uploadFailure(envelope.errorCode ?: -1, body)
        }

        private suspend fun renameOnce(path: String, newName: String): String {
            val version = apis.renameVersion
            fun arg(value: String) = if (version >= 2) JsonArray(listOf(JsonPrimitive(value))).toString() else value
            return execute(
                HttpMethod.Post,
                apis.renamePath,
                query = listOf(
                    "api" to "SYNO.FileStation.Rename",
                    "version" to version.toString(),
                    "method" to "rename",
                    "_sid" to auth.sid,
                ),
                form = listOf(
                    "api" to "SYNO.FileStation.Rename",
                    "version" to version.toString(),
                    "method" to "rename",
                    "path" to arg(path),
                    "name" to arg(newName),
                ),
            )
        }

        private suspend fun listPage(path: String, offset: Int): String {
            val version = apis.listVersion.toString()
            return execute(
                HttpMethod.Post,
                apis.listPath,
                query = listOf(
                    "api" to "SYNO.FileStation.List",
                    "version" to version,
                    "method" to "list",
                    "_sid" to auth.sid,
                ),
                form = listOf(
                    "api" to "SYNO.FileStation.List",
                    "version" to version,
                    "method" to "list",
                    "folder_path" to path,
                    "offset" to offset.toString(),
                    "limit" to LIST_PAGE_SIZE.toString(),
                    "sort_by" to "name",
                    "sort_direction" to "asc",
                ),
            )
        }

        override suspend fun download(name: String): String {
            check(!closed) { "NAS session is closed." }
            val path = "$folder/$name"
            val version = apis.downloadVersion.toString()
            // api, version, method and _sid stay on the query string. The path,
            // including the space in "Samsung Health", goes in the form body
            // the same way CreateFolder sends folder_path. Putting that path
            // on the query string comes back as "file not found".
            val query = listOf(
                "api" to "SYNO.FileStation.Download",
                "version" to version,
                "method" to "download",
                "_sid" to auth.sid,
            )
            val body = execute(
                HttpMethod.Post,
                apis.downloadPath,
                query = query,
                form = listOf("path" to path, "mode" to "download"),
            )
            if (!isFailedDownload(body)) return body
            val second = execute(
                HttpMethod.Get,
                apis.downloadPath,
                query = query + listOf("path" to path, "mode" to "download"),
            )
            if (isFailedDownload(second)) {
                val envelope = parseSynologyEnvelope(second)
                throw uploadFailure(envelope.errorCode ?: -1, second)
            }
            return second
        }

        override suspend fun close() {
            if (closed) return
            closed = true
            // A cancelled sync still signs out, as the blocking client used to.
            withContext(NonCancellable) { logout(apis, auth.sid) }
        }
    }

    private suspend fun relogin(
        apis: DiscoveredApis,
        username: String,
        password: String,
        session: Session,
        otpCode: String?,
        deviceName: String,
    ): Session = login(
        apis,
        username,
        password,
        deviceId = session.deviceId,
        otpCode = if (session.deviceId != null) null else otpCode,
        deviceName = deviceName,
    )

    private suspend fun discover(): DiscoveredApis {
        return try {
            val body = execute(
                HttpMethod.Get,
                "query.cgi",
                query = listOf(
                    "api" to "SYNO.API.Info",
                    "version" to "1",
                    "method" to "query",
                    "query" to "SYNO.API.Auth,SYNO.FileStation.Upload,SYNO.FileStation.CreateFolder,SYNO.FileStation.List,SYNO.FileStation.Download,SYNO.FileStation.Rename",
                ),
            )
            val envelope = parseSynologyEnvelope(body)
            if (!envelope.success) discoverApis(null) else discoverApis(envelope)
        } catch (_: SynologyUnreachable) {
            discoverApis(null)
        } catch (_: SynologyProtocolException) {
            discoverApis(null)
        }
    }

    private suspend fun login(
        apis: DiscoveredApis,
        username: String,
        password: String,
        deviceId: String?,
        otpCode: String?,
        deviceName: String,
    ): Session {
        val form = mutableListOf(
            "api" to "SYNO.API.Auth",
            "version" to apis.authVersion.toString(),
            "method" to "login",
            "account" to username,
            "passwd" to password,
            "session" to "FileStation",
            "format" to "sid",
            "enable_device_token" to "yes",
            "device_name" to deviceName.ifBlank { SYNOLOGY_DEVICE_NAME },
        )
        if (!deviceId.isNullOrBlank()) {
            form += "device_id" to deviceId
        }
        if (!otpCode.isNullOrBlank()) {
            form += "otp_code" to otpCode
        }
        val body = execute(HttpMethod.Post, apis.authPath, form = form)
        val envelope = parseSynologyEnvelope(body)
        if (!envelope.success) {
            throw authFailure(
                code = envelope.errorCode ?: -1,
                deviceTokenRejected = !deviceId.isNullOrBlank() && otpCode.isNullOrBlank(),
                rawBody = body,
            )
        }
        val sid = envelope.sid
        if (sid.isNullOrBlank()) {
            throw SynologyProtocolException("Synology login succeeded but did not return a session id.")
        }
        val issued = envelope.deviceId?.takeIf { it.isNotBlank() }
            ?: deviceId?.takeIf { it.isNotBlank() }
        return Session(sid, issued)
    }

    private data class Session(val sid: String, val deviceId: String?)

    /**
     * SYNO.FileStation.CreateFolder. An existing folder is success.
     * Other DSM errors are kept as a note and the upload still runs, because
     * Upload also sends create_parents.
     */
    private suspend fun prepareFolder(apis: DiscoveredApis, sid: String, folder: String): FolderPrep {
        val (parent, leaf) = splitDestination(folder)
        val version = apis.createFolderVersion.toString()
        val body = execute(
            HttpMethod.Post,
            apis.createFolderPath,
            query = listOf(
                "api" to "SYNO.FileStation.CreateFolder",
                "version" to version,
                "method" to "create",
                "_sid" to sid,
            ),
            form = listOf(
                "api" to "SYNO.FileStation.CreateFolder",
                "version" to version,
                "method" to "create",
                "folder_path" to parent,
                "name" to leaf,
                "force_parent" to "true",
            ),
        )
        val envelope = try {
            parseSynologyEnvelope(body)
        } catch (e: SynologyProtocolException) {
            return FolderPrep(expired = false, note = e.message, rawBody = body)
        }
        if (envelope.success || folderAlreadyExists(envelope.errorCode, body)) {
            return FolderPrep(expired = false, note = null, rawBody = body)
        }
        val code = envelope.errorCode ?: -1
        if (code == 119) return FolderPrep(expired = true, note = null, rawBody = body)
        return FolderPrep(
            expired = false,
            note = uploadFailure(code, body).message,
            rawBody = body,
        )
    }

    private data class FolderPrep(val expired: Boolean, val note: String?, val rawBody: String?)

    /**
     * api, version, method, and _sid are query-string only. The multipart body
     * is path, create_parents, overwrite, then the file. overwrite matches the
     * version: "true" for 2, "overwrite" for 3. A bare 400/401 retries the other pair.
     */
    private suspend fun uploadOnce(
        apis: DiscoveredApis,
        sid: String,
        folder: String,
        file: NamedBytes,
    ): UploadAttempt {
        val primary = apis.uploadVersion
        val first = postUpload(apis, sid, folder, file, primary, overwriteValue(primary))
        if (first.stored || first.code == 119) {
            return UploadAttempt(stored = first.stored, rawBody = first.rawBody)
        }
        if (first.code != 400 && first.code != 401) {
            throw uploadFailure(first.code, first.rawBody)
        }
        val alternate = if (primary >= 3) 2 else 3
        val second = postUpload(apis, sid, folder, file, alternate, overwriteValue(alternate))
        if (second.stored || second.code == 119) {
            return UploadAttempt(stored = second.stored, rawBody = second.rawBody)
        }
        val later = uploadFailure(second.code, second.rawBody)
        throw SynologyUploadFailed(
            code = second.code,
            message = later.message + " Earlier attempt (version ${first.version}, overwrite=${first.overwrite}): " +
                sanitizeNasMessage(first.rawBody),
            transient = later.transient,
        )
    }

    private suspend fun postUpload(
        apis: DiscoveredApis,
        sid: String,
        folder: String,
        file: NamedBytes,
        version: Int,
        overwrite: String,
    ): UploadPost {
        val payload = uploadForm(folder, overwrite, file)
        val contentType = payload.contentType.toString()
        if (contentType.contains("charset", ignoreCase = true)) {
            throw SynologyProtocolException("Upload content type included a charset, which DSM 7 rejects: $contentType")
        }
        val body = execute(
            HttpMethod.Post,
            apis.uploadPath,
            query = listOf(
                "api" to "SYNO.FileStation.Upload",
                "version" to version.toString(),
                "method" to "upload",
                "_sid" to sid,
            ),
        ) {
            // No gzip either way, no Expect: 100-continue, and a fixed Content-Length
            // (the body is one byte array, so it is never sent chunked).
            header(HttpHeaders.AcceptEncoding, "identity")
            headers.remove(HttpHeaders.Expect)
            headers.remove(HttpHeaders.ContentEncoding)
            if (headers[HttpHeaders.Expect] != null || headers[HttpHeaders.ContentEncoding] != null) {
                throw SynologyProtocolException("Upload request must not use Expect or gzip.")
            }
            setBody(payload)
        }
        val envelope = try {
            parseSynologyEnvelope(body)
        } catch (e: SynologyProtocolException) {
            throw SynologyUploadFailed(-1, e.message ?: "Upload response was not JSON.", transient = false)
        }
        val code = envelope.errorCode ?: if (envelope.success) 0 else -1
        return UploadPost(
            stored = envelope.success,
            code = code,
            rawBody = body,
            version = version,
            overwrite = overwrite,
        )
    }

    private data class UploadPost(
        val stored: Boolean,
        val code: Int,
        val rawBody: String,
        val version: Int,
        val overwrite: String,
    )

    private data class UploadAttempt(val stored: Boolean, val rawBody: String?)

    /**
     * Multipart body with exactly four parts, in order. The path value is the
     * raw folder string (spaces stay spaces). No api, version, method, _sid,
     * mtime, crtime, or atime parts, and no per-part Content-Length.
     */
    private fun uploadForm(folder: String, overwrite: String, file: NamedBytes): ByteArrayContent {
        val boundary = "HealthSyncBoundary"
        val head = buildString {
            append(textPart(boundary, "path", folder))
            append(textPart(boundary, "create_parents", "true"))
            append(textPart(boundary, "overwrite", overwrite))
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"file\"; filename=\"")
            append(file.fileName)
            append("\"\r\n")
            append("Content-Type: application/octet-stream\r\n\r\n")
        }.encodeToByteArray()
        val tail = "\r\n--$boundary--\r\n".encodeToByteArray()
        val payload = ByteArray(head.size + file.bytes.size + tail.size)
        head.copyInto(payload)
        file.bytes.copyInto(payload, destinationOffset = head.size)
        tail.copyInto(payload, destinationOffset = head.size + file.bytes.size)
        return ByteArrayContent(payload, ContentType.parse("multipart/form-data; boundary=$boundary"))
    }

    private fun textPart(boundary: String, name: String, value: String): String =
        "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"

    private fun note(message: String, rawBody: String?, folderNote: String?): String {
        val withBody = if (rawBody.isNullOrBlank() || message.contains("DSM response:")) {
            message
        } else {
            "$message DSM response: ${sanitizeNasMessage(rawBody)}"
        }
        return if (folderNote.isNullOrBlank() || withBody.contains(folderNote)) {
            withBody
        } else {
            "$withBody Folder create: $folderNote"
        }
    }

    private suspend fun logout(apis: DiscoveredApis, sid: String) {
        try {
            execute(
                HttpMethod.Get,
                apis.authPath,
                query = listOf(
                    "api" to "SYNO.API.Auth",
                    "version" to "1",
                    "method" to "logout",
                    "session" to "FileStation",
                    "_sid" to sid,
                ),
            )
        } catch (e: Exception) {
            // A failed logout must not hide a successful upload or the original error.
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    private fun isFailedDownload(body: String): Boolean {
        val trimmed = body.trimStart()
        return trimmed.startsWith("{") && trimmed.contains("\"success\":false")
    }

    /**
     * One request to `<base>/webapi/<cgi>`. [query] goes on the URL in order and
     * [form] (when set) is sent as `application/x-www-form-urlencoded` without a
     * charset, like OkHttp's FormBody. A network failure (including a refused host)
     * becomes [SynologyUnreachable]; an HTTP error with an empty body too.
     */
    private suspend fun execute(
        method: HttpMethod,
        cgi: String,
        query: List<Pair<String, String>> = emptyList(),
        form: List<Pair<String, String>>? = null,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): String {
        val (status, text) = try {
            val response = http.request {
                this.method = method
                url("$base/webapi/${cgi.trimStart('/')}")
                for ((name, value) in query) url.parameters.append(name, value)
                if (form != null) setBody(TextContent(form.formUrlEncode(), ContentType.Application.FormUrlEncoded))
                configure()
            }
            response.status to response.bodyAsText()
        } catch (e: IOException) {
            throw SynologyUnreachable(
                "Could not reach the NAS at $base. It is only available on home Wi-Fi or while OpenVPN is connected.",
                e,
            )
        }
        if (!status.isSuccess() && text.isBlank()) {
            throw SynologyUnreachable("NAS returned HTTP ${status.value} with an empty body.")
        }
        return text
    }
}

/**
 * Uploads [files] in order on an open session and stops at the first NAS error, as
 * [SynologyClient.uploadAll] does. The session stays open; the caller closes it.
 */
suspend fun NasUploadSession.uploadEach(files: List<NamedBytes>): UploadBatch {
    val results = mutableListOf<UploadOneResult>()
    for (file in files) {
        try {
            results += upload(file)
        } catch (e: SynologyException) {
            results += UploadOneResult(
                fileName = file.fileName,
                success = false,
                error = e.message ?: "Upload failed",
                transient = e is SynologyUnreachable,
            )
            return UploadBatch(results.toList(), stopped = e, deviceId = deviceId)
        }
    }
    return UploadBatch(results.toList(), deviceId = deviceId)
}

/** Entries asked for per File Station List call. */
internal const val LIST_PAGE_SIZE = 1000

/** Stops a listing that never ends (a NAS that ignores `offset`). */
private const val LIST_MAX_PAGES = 1000
