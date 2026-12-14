package com.myself.app.vitals

import com.myself.app.backfill.NasSplit
import com.myself.app.backfill.alreadySentNote
import com.myself.app.backfill.splitByNas
import com.myself.app.export.LisbonTime
import com.myself.app.export.datesForRun
import com.myself.app.export.decodeHealthDay
import com.myself.app.export.encode
import com.myself.app.export.hasRecords
import com.myself.app.export.healthFileName
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.healthGateway
import com.myself.app.migration.NasToServer
import com.myself.app.modules.ModuleData
import com.myself.app.modules.nasProblems
import com.myself.app.nas.simpleMessage
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.preferences
import com.myself.app.platform.readText
import com.myself.app.server.ModuleServer
import com.myself.app.server.RecordQueue
import com.myself.app.server.RecordServer
import com.myself.app.server.ServerAccount
import com.myself.app.server.ServerClient
import com.myself.app.server.serverClient
import com.myself.app.sharelink.EntryChange
import com.myself.app.store.LocalHealthStore
import com.myself.app.sync.HistoryProgress
import com.myself.app.sync.SyncOutcome
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

/** Health's folder on the NAS, before the server: one `health_<day>.json` per day. */
const val HEALTH_FOLDER = "Samsung Health"

/** The food log's folder on the NAS, before the server (an assistant wrote it): one `food_<day>.json` per day. */
const val FOOD_FOLDER = "Food Log"

/** A day as Health Connect or Apple Health had it: `day/<date>`, the day's health document. */
const val ENTRY_DAY = "day"

/** What was eaten on a day: `food/<date>`, as an assistant logged it (the Food Log's file, as it was on the NAS). */
const val ENTRY_FOOD = "food"

/**
 * Health on the Myself Server. Each sync reads the recent Lisbon days (or past days, on request)
 * from Health Connect or Apple Health and sends them to the person's own space, a `day/<date>` each,
 * waiting on the phone while the server is out of reach; then it reads the food an assistant
 * logged since the last time. "All history" sends everything ([HistoryBackfillRunner]). Health's
 * page reads from the server the days the phone no longer has ([loadVitals]).
 *
 * Coming from the NAS, the days and the food log there go up once, with the days the NAS never took.
 */
object HealthServer : ModuleServer {
    /** Health Connect or Apple Health; tests give their own. */
    internal var gateway: (PlatformContext) -> HealthGateway = ::healthGateway

    val records = RecordServer(
        module = { VitalsModule },
        collections = setOf(ENTRY_DAY),
        // The phone keeps no days of its own: they are in Health Connect or Apple Health.
        all = { emptyList() },
        isEmpty = { false },
        restore = { _, _ -> 0 },
        before = { context, queue ->
            queueLeftovers(LocalHealthStore(context.filesPath), queue, LisbonTime.format(Clock.System.now()))
            NasToServer.moveRecords(context, VitalsModule, listOf(HEALTH_FOLDER, FOOD_FOLDER), queue) { _, name, text -> nasRecord(name, text) }
        },
        after = { context, session, own ->
            val days = pullFood(context, session.client, session.account, own)
            if (days > 0) ModuleData.changed(VitalsModule.id)
            days.takeIf { it > 0 }?.let { "food for ${daysText(it)} from the server" }
        },
        alerts = "When sending to the server needs you",
    )

    override val alerts: String get() = records.alerts

    override fun hasChanges(context: PlatformContext): Boolean = records.hasChanges(context)

    /** All history, from the earliest record through yesterday ([HistoryBackfillRunner]). */
    override suspend fun sendHistory(context: PlatformContext, onProgress: suspend (HistoryProgress) -> Unit): SyncOutcome =
        HistoryBackfillRunner(context).run(onProgress)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? = sync(context, "manual", null)

    /**
     * Health's part of a sync: the days for this run (today, yesterday, and [backfillDays] past
     * days when asked), read and sent, and the food logged since the last time. Nothing is read
     * while no one is signed in to its server: the days wait in Health Connect.
     */
    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? {
        val gateway = gateway(context)
        val ready = context.serverClient(VitalsModule) != null
        val run = when {
            !ready -> null
            !gateway.isAvailable() -> HealthRun(blocked = storeUnavailableMessage(gateway))
            else -> HealthDays(gateway, LocalHealthStore(context.filesPath), records.queue(context)).read(backfillDays, Clock.System.now())
        }
        val sent = records.syncNow(context)
        // After the send: a send that works clears Health's card, and these are Health's own.
        val problems = context.nasProblems()
        run?.blocked?.let { problems.set(VitalsModule.id, simpleMessage(it)) }
        if (run != null && run.blocked == null && run.notes.isNotEmpty()) {
            problems.set(VitalsModule.id, "Some ${gateway.storeName} types couldn't be read. The rest is on the server.")
        }
        val said = listOfNotNull(sent?.message?.trim(), run?.said()).filter { it.isNotBlank() }
        if (said.isEmpty()) return null
        return SyncOutcome(success = run?.blocked == null, retry = false, message = said.joinToString(" "))
    }
}

/** What one run read: the days queued, what couldn't be read, and why nothing was (no access). */
internal data class HealthRun(
    val queued: List<LocalDate> = emptyList(),
    val notes: List<String> = emptyList(),
    val skippedEmpty: Int = 0,
    val alreadySent: Int = 0,
    val blocked: String? = null,
) {
    /** In a few words, after what was sent; null for a run that has nothing to add. */
    fun said(): String? {
        blocked?.let { return it }
        val parts = listOfNotNull(
            queued.takeIf { it.isNotEmpty() }?.let { "Read ${daysText(it.size)}: ${it.joinToString(", ")}." },
            notes.takeIf { it.isNotEmpty() }?.let { "Read notes: ${it.joinToString("; ")}." },
            skippedEmpty.takeIf { it > 0 }?.let { "Skipped ${daysText(it)} without data." },
            alreadySent.takeIf { it > 0 }?.let(::alreadySentNote),
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}

/**
 * Reads the Lisbon days of one run from [gateway] and queues each for the server ([queue]); the
 * ledger in [store] marks each as handed over. Past days already handed over are left alone, but
 * not today or yesterday, which may still change.
 */
internal class HealthDays(
    private val gateway: HealthGateway,
    private val store: LocalHealthStore,
    private val queue: RecordQueue,
) {
    suspend fun read(backfillDays: Int?, now: Instant): HealthRun {
        val at = LisbonTime.format(now)
        val today = LisbonTime.today(now)
        val pending = store.pendingDates()
        val dates = datesForRun(today, pending, backfillDays)
        val split = if (backfillDays != null) splitByNas(dates, sentNames(store), today, pending) else NasSplit(dates, emptyList())
        val queued = mutableListOf<LocalDate>()
        val notes = mutableListOf<String>()
        var skipped = 0
        for (date in split.toRead) {
            try {
                val document = gateway.readDay(date, now)
                if (backfillDays != null && !document.records.hasRecords()) {
                    skipped += 1
                    continue
                }
                val body = document.encode()
                queue.add(listOf(dayEntry(date, body)))
                store.markUploaded(date, at, body.length.toLong())
                queued += date
                if (document.readErrors.isNotEmpty()) notes += "$date (${document.readErrors.joinToString { it.type }})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: HealthPermissionException) {
                if (e.blocksSync && queued.isEmpty()) return HealthRun(blocked = e.message ?: "${gateway.storeName} permission denied.")
                val message = e.message ?: "Could not read $date"
                store.markReadFailed(date, at, message)
                notes += "$date: $message"
            } catch (e: Exception) {
                val message = simpleMessage(e.message)
                store.markReadFailed(date, at, message)
                notes += "$date: $message"
            }
        }
        return HealthRun(queued, notes, skipped, split.onNas.size)
    }
}

/** The days handed over to the server already (or to the NAS before it), as the NAS named their files. */
internal fun sentNames(store: LocalHealthStore): Set<String> =
    store.readLedger().days
        .filterValues { it.status == LocalHealthStore.STATUS_UPLOADED }
        .keys
        .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        .map(::healthFileName)
        .toSet()

/** A day as it goes to the server. */
internal fun dayEntry(date: LocalDate, body: String): EntryChange =
    EntryChange(ENTRY_DAY, date.toString(), Json.parseToJsonElement(body))

/**
 * The days the NAS never took, kept on the phone as files: they go to the server instead, and the
 * files go. What can't be read is left out.
 */
internal suspend fun queueLeftovers(store: LocalHealthStore, queue: RecordQueue, at: String) {
    for (date in store.pendingDates()) {
        val file = store.existingFile(date) ?: continue
        val body = runCatching { file.readText() }.getOrNull()
        if (body != null && runCatching { decodeHealthDay(body) }.isSuccess) {
            queue.add(listOf(dayEntry(date, body)))
            store.markUploaded(date, at, body.length.toLong())
        }
        store.deleteDayFile(date)
    }
}

/** A file of Health's on the NAS as records: a day (`health_<date>.json`) or a day's food (`food_<date>.json`); none for any other. */
internal fun nasRecord(name: String, text: String): List<EntryChange> {
    val (collection, prefix) = when {
        name.startsWith("health_") -> ENTRY_DAY to "health_"
        name.startsWith("food_") -> ENTRY_FOOD to "food_"
        else -> return emptyList()
    }
    val date = runCatching { LocalDate.parse(name.removePrefix(prefix).removeSuffix(".json")) }.getOrNull() ?: return emptyList()
    if (collection == ENTRY_DAY && runCatching { decodeHealthDay(text) }.isFailure) return emptyList()
    val data = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
    return listOf(EntryChange(collection, date.toString(), data))
}

/**
 * The days' food an assistant logged in [own] since the last look, kept for Health's page (a
 * `food_<date>.json` each, as the NAS had them); how many days changed.
 */
internal suspend fun pullFood(context: PlatformContext, client: ServerClient, account: ServerAccount, own: String): Int {
    val prefs = context.preferences(FOOD_SEQ_FILE)
    val key = "${account.server}|${account.userId}|$own"
    var since = prefs.getLong(key, 0L)
    val cache = VitalsCache(context.filesPath)
    var count = 0
    while (true) {
        val page = client.pull(own, since, collections = setOf(ENTRY_FOOD))
        for (entry in page.entries) {
            val date = runCatching { LocalDate.parse(entry.id) }.getOrNull() ?: continue
            val data = entry.data
            if (entry.deleted || data == null) cache.delete(foodFileName(date)) else cache.write(foodFileName(date), data.toString())
            count += 1
        }
        since = page.seq
        prefs.edit().putLong(key, since).commit()
        if (!page.more) return count
    }
}

/** Where the food was last read up to, per account and space. */
private const val FOOD_SEQ_FILE = "health_food"

private fun daysText(days: Int) = if (days == 1) "1 day" else "$days days"

/**
 * Why a sync cannot read health data. The Android text is unchanged; on iOS it names
 * Apple Health. Both still contain "not available", which the alerts look for.
 */
internal fun storeUnavailableMessage(gateway: HealthGateway, android: String = HEALTH_CONNECT_MISSING): String =
    if (isIos) "${gateway.storeName} is not available on this device." else android

private const val HEALTH_CONNECT_MISSING =
    "Health Connect is not available. Install or update it, then in Samsung Health turn on Settings → Health Connect sync."
