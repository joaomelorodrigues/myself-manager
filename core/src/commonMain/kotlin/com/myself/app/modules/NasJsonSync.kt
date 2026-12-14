package com.myself.app.modules

import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.ByteString.Companion.encodeUtf8
import kotlin.time.Instant

/** One up at every change of a module's file on the NAS, by the app or by whoever edits it there. */
const val NAS_REVISION = "revision"

/** When a module's file on the NAS last changed (ISO 8601, UTC). */
const val NAS_UPDATED_AT = "updatedAt"

/** What the phone and the NAS last agreed on for one file: the NAS copy's [revision] and the content's [hash]. */
data class JsonAgreement(val revision: Int, val hash: String)

/** A module's file as the NAS has it: its content, and its [revision] and [updatedAt] (null when it carries none). */
data class NasJsonCopy<T>(val data: T, val revision: Int?, val updatedAt: Instant?)

/**
 * What one sync of a file did: what the two sides agree on now (null: as before), the NAS's
 * content for the phone to [take] (null: the phone keeps its own), and what to say about it
 * (null: nothing happened).
 */
data class JsonSyncResult<T>(
    val agreement: JsonAgreement?,
    val take: T? = null,
    val message: String? = null,
    val success: Boolean = true,
    val retry: Boolean = false,
)

/**
 * A module's file on the NAS: its own fields with [NAS_REVISION] and [NAS_UPDATED_AT] first,
 * laid out to be read and edited by hand. It is read strictly: a field the module does not know
 * (a typo) makes the copy unreadable rather than quietly dropped.
 */
class NasJsonCodec<T>(private val serializer: KSerializer<T>) {
    fun encode(data: T, revision: Int, updatedAt: Instant): String {
        val fields = compact.encodeToJsonElement(serializer, data).jsonObject
        val copy = buildJsonObject {
            put(NAS_REVISION, revision)
            put(NAS_UPDATED_AT, updatedAt.toString())
            fields.forEach { (key, value) -> if (key != NAS_REVISION && key != NAS_UPDATED_AT) put(key, value) }
        }
        return pretty.encodeToString(JsonObject.serializer(), copy)
    }

    /** Null when it is not this module's file: not JSON, or a field it does not know. */
    fun decode(text: String): NasJsonCopy<T>? = runCatching {
        val copy = strict.parseToJsonElement(text).jsonObject
        val revision = copy[NAS_REVISION]?.jsonPrimitive?.intOrNull
        val updatedAt = copy[NAS_UPDATED_AT]?.jsonPrimitive?.contentOrNull?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val data = strict.decodeFromJsonElement(serializer, JsonObject(copy - NAS_REVISION - NAS_UPDATED_AT))
        NasJsonCopy(data, revision, updatedAt)
    }.getOrNull()

    /** The content's fingerprint, whatever its layout. */
    fun hash(data: T): String = compact.encodeToString(serializer, data).encodeUtf8().sha1().hex()

    private companion object {
        val compact = Json { encodeDefaults = true }
        val strict = Json { encodeDefaults = true; ignoreUnknownKeys = false }
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }
    }
}

/**
 * One sync of the file [name] in [session]'s folder, between the phone's [local] copy (last changed
 * [localChangedAt]) and the NAS's, given what they last [agreed] on:
 * - only the phone changed it (or the NAS has none): the phone's goes up, one revision on;
 * - only the NAS changed it (by hand, or an assistant): the phone takes it;
 * - both changed: the newer wins, and the other stays beside it on the NAS as `<name>.conflict-<when>.json`.
 *
 * A NAS copy the module cannot read is kept aside as `<name>.invalid-<when>.json`, and the phone's
 * goes up in its place; an emptied one never empties the phone. Nothing is written on the phone:
 * the caller takes [JsonSyncResult.take].
 */
suspend fun <T> syncJsonFile(
    session: NasUploadSession,
    name: String,
    codec: NasJsonCodec<T>,
    local: T,
    localChangedAt: Instant?,
    agreed: JsonAgreement?,
    now: Instant,
    isEmpty: (T) -> Boolean,
    describe: (T) -> String,
): JsonSyncResult<T> {
    val text = if (name in session.listNames()) session.download(name) else null
    val localHash = codec.hash(local)

    suspend fun send(revision: Int, said: (Int) -> String?): JsonSyncResult<T> {
        val sent = session.upload(NamedBytes(name, codec.encode(local, revision, now).encodeToByteArray()))
        if (!sent.success) {
            return JsonSyncResult(null, message = sent.error ?: "the NAS refused $name", success = false, retry = sent.transient)
        }
        return JsonSyncResult(JsonAgreement(revision, localHash), message = said(revision))
    }

    /** [body] beside the file, as [kind]; its name, or null when the NAS refused it. */
    suspend fun keepAside(kind: String, body: String): String? {
        val aside = asideName(name, kind, now)
        return aside.takeIf { session.upload(NamedBytes(aside, body.encodeToByteArray())).success }
    }

    fun refused(what: String) = JsonSyncResult<T>(null, message = "the NAS refused $what, so nothing changed", success = false, retry = true)

    val sentLine = { revision: Int -> "Revision $revision sent: ${describe(local)}." }
    val start = agreed?.revision ?: 0
    if (text == null) return if (isEmpty(local)) JsonSyncResult(agreed) else send(start + 1, sentLine)

    val remote = codec.decode(text)
    if (remote == null) {
        val aside = keepAside("invalid", text) ?: return refused("a copy of the unreadable $name")
        return send(start + 1) { "$name on the NAS couldn't be read: it is kept as $aside, and the phone's went up as revision $it." }
    }
    val remoteHash = codec.hash(remote.data)
    val top = maxOf(start, remote.revision ?: 0)
    if (remoteHash == localHash) {
        // The same on both sides. A copy sent before files had a revision gets one.
        return if (remote.revision == null) send(top + 1) { null } else JsonSyncResult(JsonAgreement(remote.revision, localHash))
    }
    if (isEmpty(remote.data) && !isEmpty(local)) {
        return send(top + 1) { "$name was empty on the NAS: the phone's went up as revision $it." }
    }
    val localChanged = agreed == null || localHash != agreed.hash
    val remoteChanged = agreed == null || remoteHash != agreed.hash
    val taken = JsonAgreement(remote.revision ?: top, remoteHash)
    return when {
        !remoteChanged -> send(top + 1, sentLine)
        !localChanged || isEmpty(local) ->
            JsonSyncResult(taken, take = remote.data, message = "Revision ${taken.revision} taken from the NAS: ${describe(remote.data)}.")
        // A copy this phone sent before files had a revision: the phone's is the one.
        agreed == null && remote.revision == null -> send(top + 1, sentLine)
        remote.updatedAt != null && (localChangedAt == null || remote.updatedAt > localChangedAt) -> {
            val aside = keepAside("conflict", codec.encode(local, top + 1, localChangedAt ?: now))
                ?: return refused("a copy of the phone's $name")
            JsonSyncResult(
                taken,
                take = remote.data,
                message = "Changed on the phone and on the NAS: the NAS's is newer and is now on the phone; the phone's is kept on the NAS as $aside.",
            )
        }
        else -> {
            val aside = keepAside("conflict", text) ?: return refused("a copy of its $name")
            send(top + 1) { "Changed on the phone and on the NAS: the phone's is newer and went up as revision $it; the NAS's is kept as $aside." }
        }
    }
}

/** `meal_planner.conflict-20261214-114200.json`, beside `meal_planner.json`. */
internal fun asideName(name: String, kind: String, at: Instant): String {
    val stamp = at.toString().take(19).filter { it.isDigit() || it == 'T' }.replace('T', '-')
    return "${name.substringBeforeLast('.')}.$kind-$stamp.${name.substringAfterLast('.', "json")}"
}
