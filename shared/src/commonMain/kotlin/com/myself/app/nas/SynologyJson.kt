package com.myself.app.nas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val lenient = Json { ignoreUnknownKeys = true }

fun parseSynologyEnvelope(body: String): SynologyEnvelope {
    val root = try {
        lenient.parseToJsonElement(body).jsonObject
    } catch (e: Exception) {
        throw SynologyProtocolException(
            "Synology returned a response that is not JSON. DSM response: ${sanitizeNasMessage(body)}",
        )
    }
    val success = root["success"]?.jsonPrimitive?.booleanOrNull ?: false
    val errorCode = root["error"]?.jsonObject?.get("code")?.jsonPrimitive?.intOrNull
    val data = root["data"]?.jsonObject
    val sid = data?.get("sid")?.jsonPrimitive?.contentOrNull
    val deviceId = data?.get("did")?.jsonPrimitive?.contentOrNull
        ?: data?.get("device_id")?.jsonPrimitive?.contentOrNull
    val services = mutableMapOf<String, SynologyService>()
    if (data != null) {
        for ((name, value) in data) {
            val obj = try {
                value.jsonObject
            } catch (_: Exception) {
                continue
            }
            val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: continue
            val maxVersion = obj["maxVersion"]?.jsonPrimitive?.intOrNull ?: continue
            val minVersion = obj["minVersion"]?.jsonPrimitive?.intOrNull ?: 1
            services[name] = SynologyService(path = path, minVersion = minVersion, maxVersion = maxVersion)
        }
    }
    return SynologyEnvelope(
        success = success,
        errorCode = errorCode,
        sid = sid,
        deviceId = deviceId?.takeIf { it.isNotBlank() },
        services = services,
    )
}

fun authFailure(
    code: Int,
    deviceTokenRejected: Boolean = false,
    rawBody: String? = null,
): SynologyException = when {
    deviceTokenRejected && (code == 403 || code == 404 || code == 406) ->
        SynologyDeviceTokenRevoked(code, withDsmBody(deviceTokenRevokedMessage(code), rawBody))
    code == 403 || code == 406 -> SynologyTwoFactorRequired(
        code,
        withDsmBody(
            "Synology needs a one-time code for this account (error $code). " +
                "Enter the current code from your authenticator app. Myself will remember this phone afterwards.",
            rawBody,
        ),
    )
    code == 404 -> SynologyOtpRejected(code, withDsmBody(otpRejectedMessage(code), rawBody))
    code == 400 -> SynologyAuthFailed(
        code,
        withDsmBody("Synology rejected the username or password (error 400).", rawBody),
    )
    code == 401 -> SynologyAuthFailed(
        code,
        withDsmBody("This Synology account is disabled (error 401).", rawBody),
    )
    code == 402 -> SynologyAuthFailed(
        code,
        withDsmBody("This Synology account is not allowed to sign in (error 402).", rawBody),
    )
    code == 407 -> SynologyAuthFailed(
        code,
        withDsmBody(
            "Synology blocked this IP address (error 407). Check DSM auto-block and the address your VPN uses.",
            rawBody,
        ),
    )
    code == 408 || code == 409 || code == 410 -> SynologyAuthFailed(
        code,
        withDsmBody(
            "Synology wants this password changed (error $code). Sign in on DSM once, then try again.",
            rawBody,
        ),
    )
    else -> SynologyAuthFailed(code, withDsmBody("Synology login failed (error $code).", rawBody))
}

fun uploadFailure(code: Int, rawBody: String? = null): SynologyUploadFailed {
    // 1800 and 1805 are permanent request problems, not "try again" server errors.
    val transient = code == 119 || code == 402 || code == 417 || code in 500..999
    val summary = when (code) {
        101 -> "Synology rejected the upload (error 101). The api, method, or version parameter was missing or invalid."
        105 -> "This Synology session does not have permission to upload (error 105)."
        400 -> "Synology rejected the upload parameters (error 400)."
        401 -> "Synology File Station reported an unknown file-operation error (error 401)."
        119 -> "Synology session expired (error 119)."
        407 -> "Synology refused this file operation (error 407). Check the account's write permission."
        408 -> "Synology could not find that folder (error 408)."
        414 -> "A file with that name already exists and was not overwritten (error 414)."
        415, 416 -> "The NAS is out of disk space or quota (error $code)."
        418, 419 -> "Synology rejected the destination path (error $code)."
        1800 -> "Synology rejected the upload because Content-Length was missing or did not match the body (error 1800)."
        1805 -> "Synology would not overwrite the existing file (error 1805)."
        else -> "Synology upload failed (error $code)."
    }
    return SynologyUploadFailed(code, withDsmBody(summary, rawBody), transient)
}

/** True when CreateFolder is reporting that the leaf directory is already there. */
fun folderAlreadyExists(code: Int?, body: String): Boolean {
    if (code == 414) return true
    return body.contains("already exist", ignoreCase = true)
}

fun discoverApis(envelope: SynologyEnvelope?): DiscoveredApis {
    val auth = envelope?.services?.get("SYNO.API.Auth")
    val upload = envelope?.services?.get("SYNO.FileStation.Upload")
    val create = envelope?.services?.get("SYNO.FileStation.CreateFolder")
    val list = envelope?.services?.get("SYNO.FileStation.List")
    val download = envelope?.services?.get("SYNO.FileStation.Download")
    val rename = envelope?.services?.get("SYNO.FileStation.Rename")
    val authVersion = ((auth?.maxVersion ?: 6).coerceAtMost(7)).coerceAtLeast(3)
    return DiscoveredApis(
        authPath = cgiPath(auth),
        authVersion = authVersion,
        uploadPath = cgiPath(upload),
        uploadVersion = uploadCallVersion(upload),
        createFolderPath = cgiPath(create),
        createFolderVersion = preferredVersion(create, preferred = 2),
        listPath = cgiPath(list),
        listVersion = preferredVersion(list, preferred = 2),
        downloadPath = cgiPath(download),
        downloadVersion = preferredVersion(download, preferred = 2),
        renamePath = cgiPath(rename),
        renameVersion = preferredVersion(rename, preferred = 2),
    )
}

fun parseListedNames(body: String): List<String> = parseListedPage(body).names

/**
 * One page of SYNO.FileStation.List.
 *
 * @property names file names on this page (folders left out).
 * @property entries how many entries the page had, folders included, to move `offset` on.
 * @property total entries in the whole folder, when DSM reports it.
 * @property folders folder names on this page.
 */
data class ListedPage(
    val names: List<String>,
    val entries: Int,
    val total: Int?,
    val folders: List<String> = emptyList(),
)

fun parseListedPage(body: String): ListedPage {
    val envelope = parseSynologyEnvelope(body)
    if (!envelope.success) {
        if (envelope.errorCode == 408 || folderAlreadyExists(envelope.errorCode, body)) {
            return ListedPage(emptyList(), entries = 0, total = 0)
        }
        throw uploadFailure(envelope.errorCode ?: -1, body)
    }
    val data = lenient.parseToJsonElement(body).jsonObject["data"] as? JsonObject
    val total = (data?.get("total") as? JsonPrimitive)?.intOrNull
    val files = data?.get("files") as? JsonArray
        ?: return ListedPage(emptyList(), entries = 0, total = total)
    val names = mutableListOf<String>()
    val folders = mutableListOf<String>()
    files.forEach { element ->
        val obj = element as? JsonObject ?: return@forEach
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
        if (obj["isdir"]?.jsonPrimitive?.booleanOrNull == true) folders += name else names += name
    }
    return ListedPage(names, entries = files.size, total = total, folders = folders)
}

fun splitDestination(folder: String): Pair<String, String> {
    val trimmed = folder.trim().removeSuffix("/")
    val slash = trimmed.lastIndexOf('/')
    if (slash <= 0) return "/" to trimmed.removePrefix("/")
    return trimmed.substring(0, slash) to trimmed.substring(slash + 1)
}

/**
 * File Station Upload version we will call. DSM 7 reports maxVersion 3; that
 * call must use overwrite=overwrite. Version 2 uses overwrite=true. Sending
 * the other value comes back as error 401 with no per-file errors array.
 */
fun uploadCallVersion(service: SynologyService?): Int {
    val max = service?.maxVersion ?: return 2
    return max.coerceIn(2, 3)
}

/** overwrite multipart value for the Upload version actually sent. */
fun overwriteValue(version: Int): String = if (version >= 3) "overwrite" else "true"

/**
 * Version to call when a preferred number is in the reported range.
 * CreateFolder prefers 2. Upload uses [uploadCallVersion] instead.
 */
fun preferredVersion(service: SynologyService?, preferred: Int): Int {
    if (service == null) return preferred
    if (preferred in service.minVersion..service.maxVersion) return preferred
    return service.maxVersion.coerceAtLeast(preferred)
}

private fun cgiPath(service: SynologyService?): String {
    val path = service?.path?.trim()?.trimStart('/')?.ifBlank { null } ?: return "entry.cgi"
    return path
}

private fun withDsmBody(summary: String, rawBody: String?): String {
    if (rawBody.isNullOrBlank()) return summary
    return "$summary DSM response: ${sanitizeNasMessage(rawBody)}"
}
