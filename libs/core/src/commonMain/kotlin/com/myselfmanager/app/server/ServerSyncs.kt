package com.myselfmanager.app.server

import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.modulesOn
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.sharelink.TYPE_SPACE
import com.myselfmanager.app.sharelink.TYPE_SPACES
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.store.SyncLogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * When the modules on the Myself Manager Server sync, beside the scheduled runs: as the app comes to the
 * front (and then live, while it stays there: what someone changes shows within a second or two),
 * a moment after the phone saves something ([saved]), and as the app goes to the back. What they
 * did is in each module's history, as "app".
 */
object ServerSyncs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val pending = mutableMapOf<String, Job>()
    private var live: Job? = null
    private var lastFront = 0L

    /** Back in front: every module syncs (at most once a minute), and the live events start. */
    fun front(context: PlatformContext) {
        val app = context.appContext
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - lastFront >= FRONT_EVERY_MS) {
            lastFront = now
            modules(app).forEach { sync(app, it) }
        }
        live?.cancel()
        live = scope.launch { listen(app) }
    }

    /** Someone signed in or the servers changed, while the app is in front: the live events follow the servers as they are now. */
    fun listenAgain(context: PlatformContext) {
        if (live == null) return
        val app = context.appContext
        live?.cancel()
        live = scope.launch { listen(app) }
    }

    /** Leaving: the live events stop, and what the phone changed goes up. */
    fun back(context: PlatformContext) {
        val app = context.appContext
        live?.cancel()
        live = null
        modules(app).filter { module -> runCatching { module.server!!.hasChanges(app) }.getOrDefault(true) }.forEach { sync(app, it) }
    }

    /** [moduleId] saved something on the phone: it syncs once the saving stops for a moment. */
    fun saved(context: PlatformContext, moduleId: String) {
        if (!ServerWiring.syncAfterSaves) return
        val app = context.appContext
        val module = modules(app).firstOrNull { it.id == moduleId } ?: return
        scope.launch {
            lock.withLock {
                pending.remove(moduleId)?.cancel()
                pending[moduleId] = scope.launch {
                    delay(SAVED_AFTER_MS)
                    run(app, module)
                }
            }
        }
    }

    /** [module] syncs now, in the background. */
    fun sync(context: PlatformContext, module: AppModule) {
        val app = context.appContext
        scope.launch { run(app, module) }
    }

    private suspend fun run(context: PlatformContext, module: AppModule) {
        val server = module.server ?: return
        val outcome = try {
            server.sendNow(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // kept where the module shows it, by withModuleServer
        } ?: return
        val at = LisbonTime.format(Clock.System.now())
        LocalHealthStore(context.filesPath).appendLog(SyncLogEntry(at, "app", outcome.success, outcome.message.trim(), module = module.id))
    }

    /**
     * The live events of each server the modules are on, while the app is in front: a space that
     * changed syncs the module that keeps it; a change to the person's spaces (an invite accepted
     * elsewhere, removed from a list) syncs the modules that share. Dropped, it connects again a
     * little later, and syncs what it may have missed.
     */
    private suspend fun listen(context: PlatformContext) {
        val servers = modules(context).groupBy { context.serverSettings().get(it.id) }.filterKeys { it.isSet }
        val jobs = servers.map { (settings, modules) -> scope.launch { follow(context, settings, modules) } }
        try {
            jobs.forEach { it.join() }
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    private suspend fun follow(context: PlatformContext, settings: ServerSettings, modules: List<AppModule>) {
        var wait = RETRY_FIRST_MS
        var again = false
        while (true) {
            val accounts = context.serverAccounts()
            if (accounts.account(settings.address)?.signedIn != true) return
            // Back after a drop: what changed meanwhile.
            if (again) modules.forEach { sync(context, it) }
            again = true
            try {
                clientFor(settings, accounts).events().collect { event ->
                    wait = RETRY_FIRST_MS
                    when (event.type) {
                        TYPE_SPACE -> modules.filter { module -> event.spaceId in module.server!!.follows(context) }.forEach { sync(context, it) }
                        TYPE_SPACES -> modules.filter { it.server?.sharing != null }.forEach { sync(context, it) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SignInNeeded) {
                return
            } catch (_: Exception) {
                // Out of reach (offline) or dropped: try again later.
            }
            delay(wait)
            wait = (wait * 2).coerceAtMost(RETRY_MAX_MS)
        }
    }

    private fun modules(context: PlatformContext): List<AppModule> = context.modulesOn().filter { it.server != null }

    private const val FRONT_EVERY_MS = 60_000L
    private const val SAVED_AFTER_MS = 2_000L
    private const val RETRY_FIRST_MS = 5_000L
    private const val RETRY_MAX_MS = 120_000L
}
