package com.myself.app.nas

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
    suspend fun upload(file: NamedBytes): UploadOneResult
    suspend fun listNames(): List<String>

    /** [download] takes a path below the session folder too: `Workouts/workout_2026-11-25_A.json`. */
    suspend fun download(name: String): String

    /** The files in [subfolder] of the session folder. A folder that is not there lists as empty. */
    suspend fun listNames(subfolder: String): List<String> =
        if (subfolder.isEmpty()) listNames() else throw UnsupportedOperationException("listNames(subfolder)")

    /** The folders directly in the session folder. */
    suspend fun listFolders(): List<String> = throw UnsupportedOperationException("listFolders")

    /** Renames [path] (below the session folder) to [newName], in the same folder. Throws when the NAS refuses. */
    suspend fun rename(path: String, newName: String): Unit = throw UnsupportedOperationException("rename")

    /** Logs out. Runs to the end even when the calling coroutine is cancelled. */
    suspend fun close()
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
    val renamePath: String = "entry.cgi",
    val renameVersion: Int = 2,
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
