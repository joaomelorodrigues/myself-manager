package com.myself.app.nas

import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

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
    private val http: OkHttpClient,
) {
    private val base = normalizeNasBaseUrl(baseUrl)

    /**
     * @return the device id DSM issued or echoed, or null when the account
     * did not return one.
     */
    fun testConnection(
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

    fun uploadAll(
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
        val results = mutableListOf<UploadOneResult>()
        try {
            for (file in files) {
                try {
                    results += session.upload(file)
                } catch (e: SynologyException) {
                    results += UploadOneResult(
                        fileName = file.fileName,
                        success = false,
                        error = e.message ?: "Upload failed",
                        transient = e is SynologyUnreachable,
                    )
                    return UploadBatch(results.toList(), stopped = e, deviceId = session.deviceId)
                }
            }
        } finally {
            session.close()
        }
        return UploadBatch(results.toList(), deviceId = session.deviceId)
    }

    /**
     * One File Station login for many uploads. Call [NasUploadSession.upload]
     * for each file, then [NasUploadSession.close]. A session expiry (119)
     * logs in again with the saved device id.
     */
    fun openSession(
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

        override fun upload(file: NamedBytes): UploadOneResult {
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

        override fun listNames(): List<String> {
            check(!closed) { "NAS session is closed." }
            val version = apis.listVersion.toString()
            val form = FormBody.Builder()
                .add("api", "SYNO.FileStation.List")
                .add("version", version)
                .add("method", "list")
                .add("folder_path", folder)
                .build()
            val url = "$base/webapi/${apis.listPath.trimStart('/')}".toHttpUrl().newBuilder()
                .addQueryParameter("api", "SYNO.FileStation.List")
                .addQueryParameter("version", version)
                .addQueryParameter("method", "list")
                .addQueryParameter("_sid", auth.sid)
                .build()
            val body = execute(Request.Builder().url(url).post(form).build())
            return parseListedNames(body)
        }

        override fun download(name: String): String {
            check(!closed) { "NAS session is closed." }
            val path = "$folder/$name"
            val version = apis.downloadVersion.toString()
            // api, version, method and _sid stay on the query string. The path,
            // including the space in "Samsung Health", goes in the form body
            // the same way CreateFolder sends folder_path. Putting that path
            // on the query string comes back as "file not found".
            val url = "$base/webapi/${apis.downloadPath.trimStart('/')}".toHttpUrl().newBuilder()
                .addQueryParameter("api", "SYNO.FileStation.Download")
                .addQueryParameter("version", version)
                .addQueryParameter("method", "download")
                .addQueryParameter("_sid", auth.sid)
                .build()
            val form = FormBody.Builder().add("path", path).add("mode", "download").build()
            val body = execute(Request.Builder().url(url).post(form).build())
            if (!isFailedDownload(body)) return body
            val fallback = url.newBuilder()
                .addQueryParameter("path", path)
                .addQueryParameter("mode", "download")
                .build()
            val second = execute(Request.Builder().url(fallback).get().build())
            if (isFailedDownload(second)) {
                val envelope = parseSynologyEnvelope(second)
                throw uploadFailure(envelope.errorCode ?: -1, second)
            }
            return second
        }

        override fun close() {
            if (closed) return
            closed = true
            logout(apis, auth.sid)
        }
    }

    private fun relogin(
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

    private fun discover(): DiscoveredApis {
        val url = "$base/webapi/query.cgi".toHttpUrl().newBuilder()
            .addQueryParameter("api", "SYNO.API.Info")
            .addQueryParameter("version", "1")
            .addQueryParameter("method", "query")
            .addQueryParameter(
                "query",
                "SYNO.API.Auth,SYNO.FileStation.Upload,SYNO.FileStation.CreateFolder,SYNO.FileStation.List,SYNO.FileStation.Download",
            )
            .build()
        return try {
            val body = execute(Request.Builder().url(url).get().build())
            val envelope = parseSynologyEnvelope(body)
            if (!envelope.success) discoverApis(null) else discoverApis(envelope)
        } catch (_: SynologyUnreachable) {
            discoverApis(null)
        } catch (_: SynologyProtocolException) {
            discoverApis(null)
        }
    }

    private fun login(
        apis: DiscoveredApis,
        username: String,
        password: String,
        deviceId: String?,
        otpCode: String?,
        deviceName: String,
    ): Session {
        val form = FormBody.Builder()
            .add("api", "SYNO.API.Auth")
            .add("version", apis.authVersion.toString())
            .add("method", "login")
            .add("account", username)
            .add("passwd", password)
            .add("session", "FileStation")
            .add("format", "sid")
            .add("enable_device_token", "yes")
            .add("device_name", deviceName.ifBlank { SYNOLOGY_DEVICE_NAME })
        if (!deviceId.isNullOrBlank()) {
            form.add("device_id", deviceId)
        }
        if (!otpCode.isNullOrBlank()) {
            form.add("otp_code", otpCode)
        }
        val url = "$base/webapi/${apis.authPath.trimStart('/')}"
        val body = execute(Request.Builder().url(url).post(form.build()).build())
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
    private fun prepareFolder(apis: DiscoveredApis, sid: String, folder: String): FolderPrep {
        val (parent, leaf) = splitDestination(folder)
        val version = apis.createFolderVersion.toString()
        val form = FormBody.Builder()
            .add("api", "SYNO.FileStation.CreateFolder")
            .add("version", version)
            .add("method", "create")
            .add("folder_path", parent)
            .add("name", leaf)
            .add("force_parent", "true")
            .build()
        val url = "$base/webapi/${apis.createFolderPath.trimStart('/')}".toHttpUrl().newBuilder()
            .addQueryParameter("api", "SYNO.FileStation.CreateFolder")
            .addQueryParameter("version", version)
            .addQueryParameter("method", "create")
            .addQueryParameter("_sid", sid)
            .build()
        val body = execute(Request.Builder().url(url).post(form).build())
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
    private fun uploadOnce(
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

    private fun postUpload(
        apis: DiscoveredApis,
        sid: String,
        folder: String,
        file: NamedBytes,
        version: Int,
        overwrite: String,
    ): UploadPost {
        val payload = uploadForm(folder, overwrite, file)
        val url = "$base/webapi/${apis.uploadPath.trimStart('/')}".toHttpUrl().newBuilder()
            .addQueryParameter("api", "SYNO.FileStation.Upload")
            .addQueryParameter("version", version.toString())
            .addQueryParameter("method", "upload")
            .addQueryParameter("_sid", sid)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .removeHeader("Expect")
            .removeHeader("Content-Encoding")
            .post(payload)
            .build()
        val contentType = request.body?.contentType()?.toString().orEmpty()
        if (contentType.contains("charset", ignoreCase = true)) {
            throw SynologyProtocolException("Upload content type included a charset, which DSM 7 rejects: $contentType")
        }
        if (request.header("Expect") != null || request.header("Content-Encoding") != null) {
            throw SynologyProtocolException("Upload request must not use Expect or gzip.")
        }
        val body = execute(request)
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
    private fun uploadForm(folder: String, overwrite: String, file: NamedBytes): okhttp3.RequestBody {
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
        }.toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val payload = ByteArray(head.size + file.bytes.size + tail.size)
        head.copyInto(payload)
        file.bytes.copyInto(payload, destinationOffset = head.size)
        tail.copyInto(payload, destinationOffset = head.size + file.bytes.size)
        return payload.toRequestBody("multipart/form-data; boundary=$boundary".toMediaType())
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

    private fun logout(apis: DiscoveredApis, sid: String) {
        try {
            val url = "$base/webapi/${apis.authPath.trimStart('/')}".toHttpUrl().newBuilder()
                .addQueryParameter("api", "SYNO.API.Auth")
                .addQueryParameter("version", "1")
                .addQueryParameter("method", "logout")
                .addQueryParameter("session", "FileStation")
                .addQueryParameter("_sid", sid)
                .build()
            execute(Request.Builder().url(url).get().build())
        } catch (_: Exception) {
            // A failed logout must not hide a successful upload or the original error.
        }
    }

    private fun isFailedDownload(body: String): Boolean {
        val trimmed = body.trimStart()
        return trimmed.startsWith("{") && trimmed.contains("\"success\":false")
    }

    private fun execute(request: Request): String {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw SynologyUnreachable(
                "Could not reach the NAS at $base. It is only available on home Wi-Fi or while OpenVPN is connected.",
                e,
            )
        }
        response.use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful && text.isBlank()) {
                throw SynologyUnreachable("NAS returned HTTP ${it.code} with an empty body.")
            }
            return text
        }
    }
}
