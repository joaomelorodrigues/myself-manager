package com.myself.app.server

import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleData
import com.myself.app.modules.ModuleSync
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblems
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.Prefs
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.platform.systemFileSystem
import com.myself.app.sharelink.KIND_PERSONAL
import com.myself.app.sharelink.Space
import com.myself.app.sync.SyncOutcome
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * What a module keeps on the Myself Server and does in a sync. Its data is in spaces there: the
 * person's own (one per module), and, for a module that shares ([sharing]), each part shared with
 * others (a list, a household). Its server and the sign-in are in its settings' Server group
 * ([ModuleServerSettings]); a module with no server keeps everything on the phone.
 */
interface ModuleServer : ModuleSync {
    override val alerts: String get() = "When syncing with the server needs you"

    /** The phone has something the server hasn't yet: synced as the app goes to the back. */
    fun hasChanges(context: PlatformContext): Boolean = true

    /** The spaces it keeps on the phone: a change to one of them on the server syncs it at once. */
    fun follows(context: PlatformContext): Set<String> = emptySet()

    /** How it shares a part of itself with others; null when it keeps only the person's own. */
    val sharing: ModuleSharing? get() = null
}

/**
 * How a module shares a part of itself (a list, the household's Meal Planner): its spaces of
 * [kind] beside the person's own, each kept on the phone as the module likes ([source]).
 */
interface ModuleSharing {
    /** The kind of space it shares: `list`, `household`. */
    val kind: String

    /** What one is called in the sheets: "list", "household". */
    val noun: String

    /** The shared spaces the phone keeps now, by id. */
    fun kept(context: PlatformContext): Set<String>

    /** [space] as entries on the phone: one it didn't keep yet (joined here or on another phone) is made. */
    fun source(context: PlatformContext, space: Space): EntrySource

    /** [spaceId] is no longer there for the person (they left or were removed, or it stopped being shared): it goes from the phone. */
    fun gone(context: PlatformContext, spaceId: String)

    /** The module's page opens on [spaceId], just joined. */
    fun open(spaceId: String) {}

    /**
     * What [spaceId] is called on the phone now (a list renamed), when it differs from its title on
     * the server: an owner's sync renames it there, for the invites and the share page.
     */
    fun title(context: PlatformContext, spaceId: String): String? = null

    /** Why the person can't join another now (Meal Planner is in one household at a time); null when they can. */
    fun cantJoin(context: PlatformContext): String? = null
}

/**
 * The person's session with [module]'s server: what a sync, a share or a join does there.
 * [personalSpace] is their own space for the module, asked for once and remembered.
 */
class ServerSession internal constructor(
    val client: ServerClient,
    val account: ServerAccount,
    private val spaces: Prefs,
) {
    suspend fun personalSpace(moduleId: String): String {
        val key = personalKey(account, moduleId)
        spaces.getString(key, null)?.let { return it }
        val id = client.personalSpace(moduleId).id
        spaces.edit().putString(key, id).commit()
        return id
    }
}

private fun personalKey(account: ServerAccount, moduleId: String) = "personal|${account.server}|${account.userId}|$moduleId"

/** [module]'s own space on its server, when the phone already knows it (the live events follow it). */
fun PlatformContext.knownPersonalSpace(module: AppModule): String? {
    val settings = serverSettings().get(module.id).takeIf { it.isSet } ?: return null
    val account = serverAccounts().account(settings.address) ?: return null
    return preferences(SPACES_FILE).getString(personalKey(account, module.id), null)
}

private const val SPACES_FILE = "server_spaces"

/** Where [module] keeps what the phone and the server last agreed on, a file per space. */
internal fun PlatformContext.spaceStates(module: AppModule) = FileSpaceStates(systemFileSystem, filesPath / "server" / module.id)

/** [spaceId] is no longer [module]'s on this phone (left, or no longer shared): what it agreed on goes. */
fun PlatformContext.forgetSpace(module: AppModule, spaceId: String) = spaceStates(module).remove(spaceId)

/** [module]'s client for its server, signed in; null when it has no server or no one is signed in there. */
fun PlatformContext.serverClient(module: AppModule): ServerClient? = serverClient(module.id)

/** [serverClient] for the module with [moduleId]. */
fun PlatformContext.serverClient(moduleId: String): ServerClient? {
    val settings = serverSettings().get(moduleId).takeIf { it.isSet } ?: return null
    val accounts = serverAccounts()
    if (accounts.account(settings.address)?.signedIn != true) return null
    return clientFor(settings, accounts)
}

internal fun clientFor(settings: ServerSettings, accounts: ServerAccounts) =
    ServerClient(settings.address, ServerWiring.http(settings.address, settings.trustSelfSigned)) { renew ->
        accounts.token(settings.address, settings.trustSelfSigned, renew)
    }

/**
 * Runs [block] in a session with [module]'s server. Null, without touching it, when the module is
 * off or has no server, or no one is signed in there (then its card says to sign in).
 *
 * It keeps each failure where the module shows it (as for the NAS): out of reach or signed out
 * as the connection's, anything the server refused as the module's own; then throws it. A [block]
 * that returns clears both and marks when the module last synced.
 */
suspend fun <T> withModuleServer(context: PlatformContext, module: AppModule, block: suspend (ServerSession) -> T): T? {
    if (!context.moduleSwitches().isOn(module.id)) return null
    val settings = context.serverSettings().get(module.id)
    val problems = context.nasProblems()
    if (!settings.isSet) {
        problems.clear(module.id)
        return null
    }
    val accounts = context.serverAccounts()
    val account = accounts.account(settings.address)
    if (account == null || !account.signedIn) {
        problems.setConnection(module.id, signInLine(module, account))
        return null
    }
    val session = ServerSession(clientFor(settings, accounts), account, context.preferences(SPACES_FILE))
    try {
        val result = block(session)
        problems.worked(module.id, LisbonTime.format(Clock.System.now()))
        return result
    } catch (e: CancellationException) {
        throw e
    } catch (e: SignInNeeded) {
        problems.setConnection(module.id, signInLine(module, accounts.account(settings.address)))
        throw e
    } catch (e: ServerUnreachable) {
        problems.setConnection(module.id, OUT_OF_REACH)
        throw e
    } catch (e: ServerRefused) {
        problems.set(module.id, e.message)
        throw e
    }
}

/** What a module's card says when no one is signed in on its server. */
private fun signInLine(module: AppModule, account: ServerAccount?): String =
    if (account == null) "Sign in to the server in ${module.title}'s settings to keep it there."
    else "Signed out of the server. Sign in again in ${module.title}'s settings."

/**
 * The [ModuleServer] of a module that keeps one document the person (and those it is shared with)
 * edits from any phone: Lists, Tasks, Meal Planner. Its own data ([personal]) is in the person's
 * own space; with [sharing], each shared space is too, as the module keeps it. A sync goes both
 * ways ([EntrySync]); what came from the server is announced in [ModuleData] for its page.
 */
class DocumentServer(
    private val module: () -> AppModule,
    private val personal: (PlatformContext) -> EntrySource,
    override val sharing: ModuleSharing? = null,
    /** Whether the phone changed something since the last sync, so leaving the app needn't sync when it didn't. */
    private val changed: (PlatformContext) -> Boolean = { true },
    /** Runs before each sync (a module coming from the NAS takes its last copy there first). */
    private val before: suspend (PlatformContext) -> Unit = {},
) : ModuleServer {
    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? =
        if (backfillDays != null) null else syncNow(context)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? = syncNow(context)

    override fun hasChanges(context: PlatformContext): Boolean = changed(context)

    override fun follows(context: PlatformContext): Set<String> =
        setOfNotNull(context.knownPersonalSpace(module())) + (sharing?.kept(context) ?: emptySet())

    /** One sync now, of the person's own space and of each shared one; null when nothing changed or it has no server. */
    suspend fun syncNow(context: PlatformContext): SyncOutcome? {
        val module = module()
        before(context)
        val result = withModuleServer(context, module) { session ->
            val engine = EntrySync(context.spaceStates(module))
            var total = EntrySyncResult(0, 0)
            fun add(one: EntrySyncResult) {
                total = EntrySyncResult(total.sent + one.sent, total.taken + one.taken)
            }
            val own = session.personalSpace(module.id)
            add(engine.sync(session.client, own, personal(context), canEdit = true))
            sharing?.let { shares ->
                val spaces = session.client.spaces(module.id).filter { it.kind == shares.kind && it.kind != KIND_PERSONAL }
                for (space in spaces) {
                    val one = try {
                        shares.title(context, space.id)?.takeIf { space.role.canManage && it.isNotBlank() && it != space.title }
                            ?.let { session.client.renameSpace(space.id, it) }
                        engine.sync(session.client, space.id, shares.source(context, space), space.role.canEdit)
                    } catch (e: ServerRefused) {
                        // Gone between the list and its sync: as if it weren't listed.
                        if (!e.spaceGone) throw e
                        continue
                    }
                    add(one)
                }
                val listed = spaces.map { it.id }.toSet()
                val gone = shares.kept(context) - listed
                gone.forEach { spaceId ->
                    engine.forget(spaceId)
                    shares.gone(context, spaceId)
                    total = EntrySyncResult(total.sent, total.taken + 1)
                }
                // What the module kept of them as the person's own (an owner's list) goes to their space now.
                if (gone.isNotEmpty()) add(engine.sync(session.client, own, personal(context), canEdit = true))
            }
            total
        } ?: return null
        if (result.taken > 0) ModuleData.changed(module.id)
        if (result.sent == 0 && result.taken == 0) return null
        return SyncOutcome(success = true, retry = false, message = "${module.title}: ${syncLine(result)}.")
    }
}

/** "3 changes sent, 1 taken from the server". */
internal fun syncLine(result: EntrySyncResult): String = listOfNotNull(
    result.sent.takeIf { it > 0 }?.let { "$it ${if (it == 1) "change" else "changes"} sent" },
    result.taken.takeIf { it > 0 }?.let { "$it taken from the server" },
).joinToString(", ").replaceFirstChar { it.uppercase() }
