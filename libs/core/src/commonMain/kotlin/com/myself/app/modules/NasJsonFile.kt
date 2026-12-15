package com.myself.app.modules

import com.myself.app.nas.NasUploadSession
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences
import com.myself.app.sync.SyncOutcome
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A module's data as one JSON file, on the phone and on the NAS, as it was kept before the Myself
 * Server: either side may have changed it (the app, or someone or an assistant editing it on the
 * NAS). There it carries [NAS_REVISION] and [NAS_UPDATED_AT]; [syncJsonFile] says what a sync does
 * with the two copies. [com.myself.app.migration.NasToServer] syncs it one last time
 * ([syncWith]); what the NAS sends is written on the phone and announced in [ModuleData], for the
 * module's page to read it again.
 */
class NasJsonFile<T>(
    private val module: () -> AppModule,
    val folder: String,
    val name: String,
    serializer: KSerializer<T>,
    private val read: (PlatformContext) -> T,
    private val write: (PlatformContext, T) -> Unit,
    /** When the phone's copy last changed; null when it has none. */
    private val changedAt: (PlatformContext) -> Instant?,
    private val isEmpty: (T) -> Boolean,
    /** "12 recipes, the plan and the lists", for the sync's line. */
    private val describe: (T) -> String,
) {
    private val codec = NasJsonCodec(serializer)
    private val lock = Mutex()

    /**
     * One sync in the session [open] gives (null: no NAS for it): the module's own NAS, or a folder
     * in memory in tests.
     */
    suspend fun syncWith(
        context: PlatformContext,
        now: Instant = Clock.System.now(),
        open: suspend (suspend (NasUploadSession) -> JsonSyncResult<T>) -> JsonSyncResult<T>?,
    ): SyncOutcome? = lock.withLock {
        val module = module()
        val local = read(context)
        val result = open { session ->
            syncJsonFile(session, name, codec, local, changedAt(context), agreement(context), now, isEmpty, describe)
        } ?: return@withLock null
        if (!result.success) {
            context.nasProblems().set(module.id, "The copy on the NAS isn't up to date. ${nasProblemLine(result.message)}")
            return@withLock SyncOutcome(success = false, retry = result.retry, message = "${module.title}: ${result.message}.")
        }
        val taken = result.take
        if (taken != null) {
            // Changed on the phone while this ran: the next sync sees both.
            if (codec.hash(read(context)) != codec.hash(local)) return@withLock null
            write(context, taken)
            ModuleData.changed(module.id)
        }
        result.agreement?.let { save(context, it) }
        result.message?.let { SyncOutcome(success = true, retry = false, message = it) }
    }

    private fun agreement(context: PlatformContext): JsonAgreement? {
        val text = context.preferences(PREFS).getString(module().id, null) ?: return null
        val revision = text.substringBefore(':').toIntOrNull() ?: return null
        return JsonAgreement(revision, text.substringAfter(':'))
    }

    private fun save(context: PlatformContext, agreement: JsonAgreement) {
        context.preferences(PREFS).edit().putString(module().id, "${agreement.revision}:${agreement.hash}").apply()
    }

    private companion object {
        const val PREFS = "nas_json"
    }
}

/** Data changed under the modules' pages (taken from the NAS): the module's id, for its page to read it again. */
object ModuleData {
    private val flow = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val changes: SharedFlow<String> = flow.asSharedFlow()

    fun changed(moduleId: String) {
        flow.tryEmit(moduleId)
    }
}
