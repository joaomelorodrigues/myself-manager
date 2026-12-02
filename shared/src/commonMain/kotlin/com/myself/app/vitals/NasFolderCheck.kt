package com.myself.app.vitals

import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.sanitizeNasMessage
import kotlin.coroutines.cancellation.CancellationException

/**
 * The health folder as a backfill listed it, once, at the start of the run.
 * Days whose `health_<date>.json` is in [names] are not read or sent again
 * (see [com.myself.app.backfill.alreadyOnNas]).
 */
data class NasFolderCheck(
    /** File names in the folder, or null when the listing failed. */
    val names: Set<String>?,
    /** Why the listing failed. */
    val failure: String? = null,
) {
    /** Log line when the listing failed and the backfill sends every day, as it did before. */
    val note: String?
        get() = failure?.let { "Could not list the NAS first, so no day was skipped: $it" }
}

/** Lists the session's folder. A failure is returned, not thrown: the backfill then sends every day. */
suspend fun checkNasFolder(session: NasUploadSession): NasFolderCheck = try {
    NasFolderCheck(session.listNames().toSet())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    NasFolderCheck(names = null, failure = sanitizeNasMessage(e.message))
}
