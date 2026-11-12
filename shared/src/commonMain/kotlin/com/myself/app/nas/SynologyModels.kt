package com.myself.app.nas

import java.net.URI

data class NamedBytes(
    val fileName: String,
    val bytes: ByteArray,
)

data class UploadOneResult(
    val fileName: String,
    val success: Boolean,
    val error: String? = null,
    val transient: Boolean = false,
)

/** One File Station login shared by many uploads. Close it when the run ends. */
interface NasUploadSession {
    val deviceId: String?
    fun upload(file: NamedBytes): UploadOneResult
    fun listNames(): List<String>
    fun download(name: String): String
    fun close()
}

data class UploadBatch(
    val results: List<UploadOneResult>,
    val stopped: SynologyException? = null,
    /** Device id to persist. Present after a login that remembered this phone. */
    val deviceId: String? = null,
)

data class SynologyService(
    val path: String,
    val minVersion: Int,
    val maxVersion: Int,
)

data class SynologyEnvelope(
    val success: Boolean,
    val errorCode: Int?,
    val sid: String?,
    val deviceId: String?,
    val services: Map<String, SynologyService>,
)

/** Sent as device_name when asking DSM to remember this phone. */
const val SYNOLOGY_DEVICE_NAME = "Myself"

data class DiscoveredApis(
    val authPath: String,
    val authVersion: Int,
    val uploadPath: String,
    val uploadVersion: Int,
    val createFolderPath: String,
    val createFolderVersion: Int,
    val listPath: String = "entry.cgi",
    val listVersion: Int = 2,
    val downloadPath: String = "entry.cgi",
    val downloadVersion: Int = 2,
)

sealed class SynologyException(message: String, cause: Throwable? = null) : Exception(message, cause)

open class SynologyTwoFactorRequired(val code: Int, message: String) : SynologyException(message)

/**
 * Login included a saved device id and DSM still asked for a one-time code.
 * The token was removed in DSM, or it never belonged to this account.
 */
class SynologyDeviceTokenRevoked(
    code: Int,
    message: String = deviceTokenRevokedMessage(code),
) : SynologyTwoFactorRequired(code, message)

class SynologyOtpRejected(
    val code: Int,
    message: String = otpRejectedMessage(code),
) : SynologyException(message)

fun deviceTokenRevokedMessage(code: Int): String =
    "Synology revoked the saved device token for Myself (error $code). " +
        "Open Myself and enter a new one-time code. Scheduled sync waits until you do."

fun otpRejectedMessage(code: Int): String =
    "Synology rejected that one-time code (error $code). Wait for a new code and try again."

class SynologyAuthFailed(val code: Int, message: String) : SynologyException(message)

class SynologyProtocolException(message: String) : SynologyException(message)

class SynologyUnreachable(message: String, cause: Throwable? = null) : SynologyException(message, cause)

class SynologyUploadFailed(
    val code: Int,
    message: String,
    val transient: Boolean,
) : SynologyException(message)

fun normalizeNasBaseUrl(raw: String): String {
    val trimmed = raw.trim().removeSuffix("/")
    val withoutApi = if (trimmed.endsWith("/webapi")) trimmed.removeSuffix("/webapi") else trimmed
    val uri = try {
        URI(withoutApi)
    } catch (e: Exception) {
        throw IllegalArgumentException("NAS URL is not valid.", e)
    }
    if (uri.scheme != "http" && uri.scheme != "https") {
        throw IllegalArgumentException("NAS URL must start with http:// or https://.")
    }
    if (uri.host.isNullOrBlank()) {
        throw IllegalArgumentException("NAS URL needs a host.")
    }
    return withoutApi
}

fun nasHost(baseUrl: String): String = URI(normalizeNasBaseUrl(baseUrl)).host

fun sanitizeNasMessage(message: String?): String {
    if (message.isNullOrBlank()) return "Unknown error"
    return message
        .replace(Regex("(?i)passwd=[^&\\s]*"), "passwd=***")
        .replace(Regex("(?i)password=[^&\\s]*"), "password=***")
        .replace(Regex("(?i)otp_code=[^&\\s]*"), "otp_code=***")
        .replace(Regex("(?i)device_id=[^&\\s]*"), "device_id=***")
        .replace(Regex("_sid=[^&\\s]*"), "_sid=***")
        .take(2000)
}
