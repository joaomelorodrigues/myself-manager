package com.myself.app.modules

import com.myself.app.export.LisbonTime
import com.myself.app.nas.NasUploadSession
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.sync.SyncOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A module's data as one JSON file, on the phone and on the NAS, that either side may change: the
 * app, or someone (or an assistant) editing it on the NAS. There it carries [NAS_REVISION] and
 * [NAS_UPDATED_AT]; [syncJsonFile] says what a sync does with the two copies. What the NAS sends
 * is written on the phone and announced in [ModuleData], for the module's page to read it again.
 *
 * It syncs with the scheduled runs and the module's "Send now", and as the app comes to the front
 * and goes to the back ([NasJsonFiles]).
 */
class NasJsonFile<T>(
    private val module: () -> AppModule,
    override val folder: String,
    val name: String,
    serializer: KSerializer<T>,
    private val read: (PlatformContext) -> T,
    private val write: (PlatformContext, T) -> Unit,
    /** When the phone's copy last changed; null when it has none. */
    private val changedAt: (PlatformContext) -> Instant?,
    private val isEmpty: (T) -> Boolean,
    /** "12 recipes, the plan and the lists", for the sync's line. */
    private val describe: (T) -> String,
) : ModuleNas {
    private val codec = NasJsonCodec(serializer)
    private val lock = Mutex()

    override val alerts: String get() = "When the NAS copy can't be brought up to date"

    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? =
        if (backfillDays != null) null else syncNow(context)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? = syncNow(context)

    /** Whether the phone changed it since it last agreed with the NAS. */
    fun changedHere(context: PlatformContext): Boolean {
        val local = read(context)
        val agreed = agreement(context) ?: return !isEmpty(local)
        return codec.hash(local) != agreed.hash
    }

    /** One sync now; null when the NAS is not set up for the module, or nothing happened. */
    suspend fun syncNow(context: PlatformContext): SyncOutcome? =
        syncWith(context) { block -> withModuleNas(context, module(), folder, block) }

    /**
     * One sync in the session [open] gives (null: no NAS for it): the module's own NAS in
     * [syncNow], a folder in memory in tests.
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

/**
 * The modules' [NasJsonFile]s as the app comes and goes: back in front, what changed on the NAS
 * comes in (at most once a minute); leaving, what the phone changed goes up. What they did is in
 * the sync history, as "app".
 */
object NasJsonFiles {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastFront = 0L

    fun front(context: PlatformContext) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - lastFront < FRONT_EVERY_MS) return
        lastFront = now
        files(context).forEach { (module, file) -> run(context, module, file) }
    }

    fun back(context: PlatformContext) {
        scope.launch {
            files(context).filter { (_, file) -> runCatching { file.changedHere(context) }.getOrDefault(false) }
                .forEach { (module, file) -> run(context, module, file) }
        }
    }

    private fun files(context: PlatformContext): List<Pair<AppModule, NasJsonFile<*>>> =
        context.modulesOn().mapNotNull { module -> (module.nas as? NasJsonFile<*>)?.let { module to it } }

    private fun run(context: PlatformContext, module: AppModule, file: NasJsonFile<*>) {
        val app = context.appContext
        scope.launch {
            val outcome = try {
                file.syncNow(app)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // kept where the module shows it, by withModuleNas
            } ?: return@launch
            val at = LisbonTime.format(Clock.System.now())
            LocalHealthStore(app.filesPath).appendLog(SyncLogEntry(at, "app", outcome.success, outcome.message.trim(), module = module.id))
        }
    }

    private const val FRONT_EVERY_MS = 60_000L
}
